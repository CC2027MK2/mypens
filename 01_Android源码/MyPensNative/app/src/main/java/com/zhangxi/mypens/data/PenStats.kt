package com.zhangxi.mypens.data

import kotlin.math.roundToLong

/**
 * 统计口径：只统计未删除的记录（[pens] 本身已是可见列表，墓碑不在其中）。
 * 所有金额按分计算，避免浮点误差累积。
 */
data class PenStats(
    val count: Int,
    val totalCents: Long,
    val avgCents: Long,
    val medianCents: Long,
    val brandRows: List<Bucket>,
    val nibCatRows: List<Bucket>,
    val statusRows: List<Bucket>,
    val inkRows: List<Bucket>,
    val topPrice: List<Pen>
) {
    /** 一个分组统计：名称 + 支数 + 金额（分） */
    data class Bucket(
        val name: String,
        val count: Int,
        val cents: Long
    ) {
        val amountText: String
            get() = "¥" + String.format(java.util.Locale.CHINA, "%,.2f", cents / 100.0)
    }

    val totalText: String
        get() = "¥" + String.format(java.util.Locale.CHINA, "%,.2f", totalCents / 100.0)

    val avgText: String
        get() = "¥" + String.format(java.util.Locale.CHINA, "%,.2f", avgCents / 100.0)

    val medianText: String
        get() = "¥" + String.format(java.util.Locale.CHINA, "%,.2f", medianCents / 100.0)

    companion object {

        val EMPTY = PenStats(
            0, 0, 0, 0, emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
        )

        /** 价格分桶：与需求文档第五节的区间一致 */
        val PRICE_BUCKETS = listOf(
            "≥ 500 元" to (500_00L..Long.MAX_VALUE),
            "200–499 元" to (200_00L..499_99L),
            "50–199 元" to (50_00L..199_99L),
            "< 50 元" to (0L..49_99L)
        )

        fun of(pens: List<Pen>, topN: Int = 10): PenStats {
            if (pens.isEmpty()) return EMPTY

            val centsList = pens.map { (priceNum(it.price) * 100).roundToLong() }
            val total = centsList.sum()
            val avg = total / pens.size
            val sorted = centsList.sorted()
            val mid = sorted.size / 2
            val median = if (sorted.size % 2 == 1) sorted[mid]
            else (sorted[mid - 1] + sorted[mid]) / 2

            fun bucket(keyOf: (Pen) -> String, fallback: String): List<Bucket> {
                val map = LinkedHashMap<String, Pair<Int, Long>>()
                pens.forEach { p ->
                    val k = keyOf(p).trim().ifBlank { fallback }
                    val cur = map[k] ?: (0 to 0L)
                    val cents = (priceNum(p.price) * 100).roundToLong()
                    map[k] = (cur.first + 1) to (cur.second + cents)
                }
                return map.entries
                    .map { Bucket(it.key, it.value.first, it.value.second) }
                    .sortedWith(compareByDescending<Bucket> { it.count }.thenByDescending { it.cents })
            }

            return PenStats(
                count = pens.size,
                totalCents = total,
                avgCents = avg,
                medianCents = median,
                brandRows = bucket({ it.brand }, "未知品牌"),
                nibCatRows = bucket(
                    { it.nibCat.ifBlank { NibRules.catOf(it.nibMat) } }, "未分类"
                ),
                statusRows = bucket({ it.status }, "未标记"),
                inkRows = bucket({ it.inkName }, "未上墨"),
                topPrice = pens.sortedByDescending { priceNum(it.price) }.take(topN)
            )
        }
    }
}

/** 价格区间的支数分布，供柱状图用 */
fun priceBucketRows(pens: List<Pen>): List<Pair<String, Int>> =
    PenStats.PRICE_BUCKETS.map { (label, range) ->
        label to pens.count { (priceNum(it.price) * 100).roundToLong() in range }
    }