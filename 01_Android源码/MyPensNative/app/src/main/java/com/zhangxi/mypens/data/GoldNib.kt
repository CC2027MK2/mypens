package com.zhangxi.mypens.data

import org.json.JSONObject
import java.security.MessageDigest

/**
 * 金尖档案：把一枚金尖单独建档（金量 / 粗细 / 写感 / 照片）。
 * 新建或编辑金尖钢笔时直接从档案里选，相关资料自动带入钢笔。
 * [photo] 存在 filesDir/photos 下，和钢笔、墨水照片共用一套目录。
 */
data class GoldNib(
    val id: String,
    val name: String = "",      // 名称 / 型号，如「写乐 21K 大型尖」
    val karat: String = "",     // 金量（K 金数）：10K / 12K / 14K / 18K / 21K
    val size: String = "",      // 粗细：EF / F / M / B ...
    val feel: String = "",      // 写感
    val photo: String? = null,  // 笔尖照片：filesDir/photos 下的文件名
    val updatedAt: Long = 0L,
    val deleted: Boolean = false
) {
    /** 列表、菜单里显示的名字：没填名称时用「金量 + 粗细」兜底 */
    val displayName: String
        get() = name.trim().ifBlank {
            listOf(karat.trim(), size.trim()).filter { it.isNotBlank() }.joinToString(" ")
                .ifBlank { "未命名金尖" }
        }

    /** 规格一行：14K · F */
    val specText: String
        get() = listOf(karat.trim(), size.trim()).filter { it.isNotBlank() }.joinToString(" · ")

    /** 选择菜单里的副标题：规格 + 写感摘要 */
    val menuMeta: String
        get() = listOf(specText, feel.replace(Regex("""\s+"""), " ").trim().take(18))
            .filter { it.isNotBlank() }.joinToString(" · ")

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("karat", karat)
        put("size", size)
        put("feel", feel)
        put("photo", photo ?: "")
        put("updatedAt", updatedAt)
        put("deleted", deleted)
    }

    companion object {
        fun fromJson(o: JSONObject): GoldNib = GoldNib(
            id = o.optString("id"),
            name = o.optString("name"),
            karat = o.optString("karat"),
            size = o.optString("size"),
            feel = o.optString("feel"),
            photo = o.optString("photo").ifBlank { null },
            updatedAt = o.optLong("updatedAt", 0L),
            deleted = o.optBoolean("deleted")
        )

        /** 首次从已有金尖钢笔生成档案时用的固定 id，避免重复生成 */
        fun stableId(brand: String, karat: String, size: String): String {
            val key = listOf(brand, karat, size).joinToString("|") { it.trim().lowercase() }
            val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
            return "nib_" + digest.take(8).joinToString("") { "%02x".format(it) }
        }
    }
}

/** 列表排序：金量高的在前，再按粗细、名称 */
fun sortedGoldNibs(nibs: List<GoldNib>): List<GoldNib> = nibs.sortedWith(
    compareByDescending<GoldNib> { it.karat.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        .thenBy { it.karat.uppercase() }
        .thenBy { it.size.uppercase() }
        .thenBy { it.name }
)

/** 给一支钢笔找对应的金尖档案：先按存的 id，老数据再按金量 + 粗细匹配 */
fun findNibForPen(nibs: List<GoldNib>, pen: Pen): GoldNib? {
    nibs.firstOrNull { it.id == pen.nibArchiveId }?.let { return it }
    val cat = pen.nibCat.ifBlank { NibRules.catOf(pen.nibMat) }
    if (cat != "金尖") return null
    val k = NibRules.karatOf(pen.nibMat, pen.nibCat)
    val candidates = nibs.filter { g ->
        (g.karat.isBlank() || k.isBlank() || g.karat.equals(k, ignoreCase = true)) &&
            (g.size.isBlank() || pen.nib.isBlank() || g.size.trim().equals(pen.nib.trim(), ignoreCase = true))
    }
    return candidates.firstOrNull { g ->
        pen.brand.isNotBlank() && g.name.contains(pen.brand.trim(), ignoreCase = true)
    } ?: candidates.firstOrNull()
}
