package com.zhangxi.mypens.data

import org.json.JSONObject
import java.security.MessageDigest
/**
 * 一瓶墨水的某一瓶购入记录：同型号墨水的第 2、3 瓶都追加在这里。
 */
data class InkPurchase(
    val date: String = "",
    val price: String = ""
) {
    val isEmpty: Boolean get() = date.isBlank() && price.isBlank()

    fun toJson(): JSONObject = JSONObject().apply {
        put("date", date)
        put("price", price)
    }

    companion object {
        fun fromJson(o: JSONObject): InkPurchase = InkPurchase(
            date = normalizedPenDate(o.optString("date"), allowPartial = false).orEmpty(),
            price = o.optString("price")
        )
    }
}

/**
 * 一瓶墨水：独立收藏，钢笔编辑时直接从收藏里选用。
 * [purchases] 记录每一瓶的购入时间与价格，第一条就是首瓶；
 * [date] / [price] 保留为第一瓶的快照，供旧版本 App 读取。
 * [photo] 存在 filesDir/photos 下，和钢笔照片共用一套同步。
 */
data class Ink(
    val id: String,
    val brand: String = "",
    val model: String = "",
    val color: String = "",
    val capacity: String = "",
    val photo: String? = null,
    val date: String = "",
    val price: String = "",
    val purchases: List<InkPurchase> = emptyList(),
    val updatedAt: Long = 0L,
    val deleted: Boolean = false
) {
    /** 全部购入记录；没有 purchases 的老数据按 date/price 视作第一瓶 */
    val allPurchases: List<InkPurchase>
        get() = if (purchases.isEmpty()) {
            listOf(InkPurchase(date, price))
        } else {
            purchases
        }

    /** 瓶数：只统计填了日期或价格的 */
    val bottleCount: Int
        get() = allPurchases.count { !it.isEmpty }.coerceAtLeast(1)

    val latestPurchase: InkPurchase
        get() = allPurchases.lastOrNull() ?: InkPurchase()

    /** 最近一瓶的价格，列表里优先展示 */
    val latestPrice: String
        get() = latestPurchase.price.ifBlank { price }

    val displayName: String
        get() = listOf(brand.trim(), model.trim()).filter { it.isNotBlank() }
            .joinToString(" ").ifBlank { "未命名墨水" }

    /** 容量展示值：默认单位 ml，旧数据没写单位时自动补上 */
    val capacityText: String
        get() {
            val c = capacity.trim()
            return when {
                c.isBlank() -> ""
                c.endsWith("ml", ignoreCase = true) -> c
                else -> c + "ml"
            }
        }

    /** 容量输入框里的数字部分（不含 ml） */
    val capacityNumber: String
        get() = capacity.trim().let {
            if (it.endsWith("ml", ignoreCase = true)) it.dropLast(2).trim() else it
        }

    /** 列表副标题：颜色 · 容量 · 价格 · 购入时间，多瓶时带瓶数 */
    val detailText: String
        get() = listOf(
            color.trim(),
            capacityText,
            if (bottleCount > 1) "第 $bottleCount 瓶" else "",
            latestPrice.trim(),
            latestPurchase.date.trim()
        ).filter { it.isNotBlank() }.joinToString(" · ")

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("brand", brand)
        put("model", model)
        put("color", color)
        put("capacity", capacity)
        put("photo", photo ?: "")
        put("date", date)
        put("price", price)
        put("purchases", org.json.JSONArray().also { arr ->
            allPurchases.forEach { arr.put(it.toJson()) }
        })
        put("updatedAt", updatedAt)
        put("deleted", deleted)
    }

    companion object {
        /**
         * 按内容生成的固定 id：两台手机从旧钢笔数据自动导入同一瓶墨水时能对上，
         * 避免首次同步后出现重复。
         */
        fun stableId(brand: String, model: String, color: String): String {
            val key = listOf(brand, model, color)
                .joinToString("|") { it.trim().lowercase() }
            val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
            return "ink_" + digest.take(8).joinToString("") { "%02x".format(it) }
        }

        /** 内容指纹：品牌 + 型号 + 颜色，用于同步去重 */
        fun contentKey(brand: String, model: String, color: String): String =
            listOf(brand, model, color).joinToString("|") { it.trim().lowercase() }

        fun fromJson(o: JSONObject): Ink {
            val rawPurchases = o.optJSONArray("purchases")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { InkPurchase.fromJson(it) }
                }
            }.orEmpty()
            // 老数据没有 purchases：把单独的 date/price 当成第一瓶
            val purchases = rawPurchases.ifEmpty {
                listOf(
                    InkPurchase(
                        date = normalizedPenDate(o.optString("date"), allowPartial = false).orEmpty(),
                        price = o.optString("price")
                    )
                )
            }
            val first = purchases.first()
            return Ink(
                id = o.optString("id"),
                brand = o.optString("brand"),
                model = o.optString("model"),
                color = o.optString("color"),
                capacity = o.optString("capacity"),
                photo = o.optString("photo").ifBlank { null },
                date = first.date,
                price = first.price,
                purchases = purchases,
                updatedAt = o.optLong("updatedAt", 0L),
                deleted = o.optBoolean("deleted")
            )
        }
    }
}
