package com.zhangxi.mypens.data

import java.util.Locale

/** 一条统计排行：名称、数量、可选的补充说明 */
data class CountRow(val name: String, val count: Int, val extra: String = "")

/**
 * 收藏统计模型：全部围绕「使用习惯 / 结构分布 / 时间陪伴」展开，
 * 不再以价格为中心。
 */
data class PenStats(
    val count: Int,
    val inUse: Int,
    val idle: Int,
    val broken: Int,
    val inked: Int,
    val uninked: Int,
    val fav: Int,
    val brandCount: Int,
    val brandRows: List<CountRow>,
    val nibCatRows: List<CountRow>,
    val nibMatRows: List<CountRow>,
    val nibSizeRows: List<CountRow>,
    val statusRows: List<CountRow>,
    val inkBrandRows: List<CountRow>,
    val inkColorRows: List<CountRow>,
    val yearRows: List<CountRow>,
    val inkCountRows: List<CountRow>,
    val totalInkCount: Int,
    val lastInked: String,
    val daysSinceLastInk: Int?,
    val avgInkedDays: Int?,
    val staleInked: Int,
    val withPhoto: Int,
    val withNote: Int,
    val withFeel: Int,
    val withDate: Int,
    val spanDays: Int?,
    val earliestDate: String,
    val inkTotal: Int,
    val inkBrandCount: Int,
    val inkColorCount: Int,
    val inkCapacityMl: Double,
    val inkMultiBottle: Int,
    val inkWithPhoto: Int,
    val inkCollectionBrandRows: List<CountRow>,
    val inkCollectionColorRows: List<CountRow>,
    val inkYearRows: List<CountRow>,
    val inkTopBottle: List<CountRow>,
    val completeness: List<CountRow>
) {
    val inkedRate: Int get() = if (count == 0) 0 else Math.round(inked * 100f / count)
    val inUseRate: Int get() = if (count == 0) 0 else Math.round(inUse * 100f / count)

    companion object {
        val EMPTY = PenStats(
            0, 0, 0, 0, 0, 0, 0, 0, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), 0, "", null, null, 0,
            0, 0, 0, 0, null, "", 0, 0, 0, 0.0, 0, 0,
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
        )

        private fun normalize(s: String): String = s.trim().lowercase(Locale.CHINA)

        private fun rowsFrom(map: Map<String, Int>, topN: Int): List<CountRow> =
            map.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(topN).map { CountRow(it.key, it.value) }

        fun of(pens: List<Pen>, inks: List<Ink> = emptyList(), topN: Int = 10, today: String = todayString()): PenStats {
            if (pens.isEmpty() && inks.isEmpty()) return EMPTY

            val statusMap = LinkedHashMap<String, Int>()
            val brandMap = LinkedHashMap<String, Int>()
            val nibCatMap = LinkedHashMap<String, Int>()
            val nibMatMap = LinkedHashMap<String, Int>()
            val nibSizeMap = LinkedHashMap<String, Int>()
            val inkBrandMap = LinkedHashMap<String, Int>()
            val inkColorMap = LinkedHashMap<String, Int>()
            val yearMap = LinkedHashMap<String, Int>()
            val inkCountList = ArrayList<Pen>()

            var inUse = 0; var idle = 0; var broken = 0
            var inked = 0; var fav = 0
            var totalInkCount = 0
            var withPhoto = 0; var withNote = 0; var withFeel = 0; var withDate = 0
            var lastInked = ""
            var avgDaysSum = 0L; var avgDaysN = 0
            var staleInked = 0
            var earliest = ""

            pens.forEach { p ->
                val status = p.status.trim().ifBlank { "未标注" }
                statusMap[status] = (statusMap[status] ?: 0) + 1
                when (status) {
                    "使用中" -> inUse++
                    "已落灰" -> idle++
                    "已损坏" -> broken++
                }
                val brand = p.brand.trim().ifBlank { "未标品牌" }
                brandMap[brand] = (brandMap[brand] ?: 0) + 1

                val cat = p.nibCat.trim().ifBlank { NibRules.catOf(p.nibMat) }.trim().ifBlank { "未标注" }
                nibCatMap[cat] = (nibCatMap[cat] ?: 0) + 1
                val mat = NibRules.display(cat, p.nibMat).trim().ifBlank { "未标注" }
                nibMatMap[mat] = (nibMatMap[mat] ?: 0) + 1
                val nib = p.nib.trim().uppercase(Locale.ROOT).ifBlank { "未标粗细" }
                nibSizeMap[nib] = (nibSizeMap[nib] ?: 0) + 1

                val hasInk = p.inkBrand.isNotBlank() && p.inkBrand != InkRules.NO_INK
                if (hasInk) {
                    inked++
                    val ib = if (p.inkBrand == InkRules.NO_INK) "未上墨" else p.inkBrand.trim()
                    inkBrandMap[ib] = (inkBrandMap[ib] ?: 0) + 1
                }
                val color = p.inkColor.trim().ifBlank { InkRules.NO_COLOR }
                if (color != InkRules.NO_COLOR && color.isNotBlank()) {
                    inkColorMap[color] = (inkColorMap[color] ?: 0) + 1
                }

                if (p.favorite) fav++
                totalInkCount += p.inkCount.coerceAtLeast(0)
                if (p.inkCount > 0) inkCountList.add(p)

                val photo = p.photo?.trim().orEmpty()
                if (photo.isNotEmpty()) withPhoto++
                if (p.note.trim().isNotEmpty()) withNote++
                if (p.feel.trim().isNotEmpty()) withFeel++
                val d10 = p.date.trim()
                if (d10.length >= 4) {
                    withDate++
                    val year = d10.substring(0, 4)
                    yearMap[year] = (yearMap[year] ?: 0) + 1
                    if (earliest.isEmpty() || d10 < earliest) earliest = d10
                }

                if (p.inkedDate.trim().length >= 10) {
                    val inkedDay = p.inkedDate.trim().substring(0, 10)
                    if (inkedDay > lastInked) lastInked = inkedDay
                    daysSince(inkedDay)?.let { d ->
                        if (d >= 0) { avgDaysSum += d; avgDaysN++ }
                        if (status == "使用中" && d > 90) staleInked++
                    }
                }
            }

            // 墨水收藏
            val inkBrandMap2 = LinkedHashMap<String, Int>()
            val inkColorMap2 = LinkedHashMap<String, Int>()
            val inkYearMap = LinkedHashMap<String, Int>()
            var inkCapacity = 0.0
            var inkMulti = 0
            var inkWithPhoto2 = 0
            inks.forEach { ink ->
                val b = ink.brand.trim().ifBlank { "未标品牌" }
                inkBrandMap2[b] = (inkBrandMap2[b] ?: 0) + 1
                val c = ink.color.trim().ifBlank { InkRules.NO_COLOR }
                inkColorMap2[c] = (inkColorMap2[c] ?: 0) + 1
                ink.capacityNumber.toDoubleOrNull()?.let { if (it > 0) inkCapacity += it }
                if (ink.bottleCount > 1) inkMulti++
                if (ink.photo?.trim().isNullOrEmpty().not()) inkWithPhoto2++
                val y = ink.latestPurchase.date.trim()
                if (y.length >= 4) {
                    val year = y.substring(0, 4)
                    inkYearMap[year] = (inkYearMap[year] ?: 0) + 1
                }
            }

            val inkCountRows = inkCountList
                .sortedWith(compareByDescending<Pen> { it.inkCount }.thenByDescending { it.updatedAt })
                .take(topN)
                .map { CountRow(it.displayName, it.inkCount, it.inkName.takeIf { n -> n.isNotBlank() && n != InkRules.NO_INK }.orEmpty()) }

            val yearRows = yearMap.entries
                .sortedByDescending { it.key }
                .map { CountRow(it.key, it.value) }

            val inkTopBottle = inks.sortedWith(compareByDescending<Ink> { it.bottleCount }.thenBy { it.displayName })
                .filter { it.bottleCount > 1 }
                .take(topN)
                .map { CountRow(it.displayName, it.bottleCount, it.color) }

            val completeness = listOf(
                CountRow("未放照片", pens.size - withPhoto),
                CountRow("无购入日期", pens.size - withDate),
                CountRow("在用但未上墨", pens.count { it.status == "使用中" && (it.inkBrand.isBlank() || it.inkBrand == InkRules.NO_INK) }),
                CountRow("长期未换墨", staleInked),
                CountRow("无使用感受", pens.size - withFeel),
                CountRow("无备注", pens.size - withNote)
            ).filter { it.count > 0 }

            val spanDays = if (earliest.length >= 10) daysSince(earliest.substring(0, 10)) else null

            return PenStats(
                count = pens.size,
                inUse = inUse,
                idle = idle,
                broken = broken,
                inked = inked,
                uninked = pens.size - inked,
                fav = fav,
                brandCount = brandMap.size,
                brandRows = rowsFrom(brandMap, topN),
                nibCatRows = rowsFrom(nibCatMap, topN),
                nibMatRows = rowsFrom(nibMatMap, topN),
                nibSizeRows = rowsFrom(nibSizeMap, topN),
                statusRows = rowsFrom(statusMap, topN),
                inkBrandRows = rowsFrom(inkBrandMap, topN),
                inkColorRows = rowsFrom(inkColorMap, topN),
                yearRows = yearRows,
                inkCountRows = inkCountRows,
                totalInkCount = totalInkCount,
                lastInked = lastInked,
                daysSinceLastInk = if (lastInked.length >= 10) daysSince(lastInked.substring(0, 10)) else null,
                avgInkedDays = if (avgDaysN > 0) (avgDaysSum / avgDaysN).toInt() else null,
                staleInked = staleInked,
                withPhoto = withPhoto,
                withNote = withNote,
                withFeel = withFeel,
                withDate = withDate,
                spanDays = spanDays,
                earliestDate = earliest,
                inkTotal = inks.sumOf { it.bottleCount },
                inkBrandCount = inkBrandMap2.size,
                inkColorCount = inkColorMap2.size,
                inkCapacityMl = inkCapacity,
                inkMultiBottle = inkMulti,
                inkWithPhoto = inkWithPhoto2,
                inkCollectionBrandRows = rowsFrom(inkBrandMap2, topN),
                inkCollectionColorRows = rowsFrom(inkColorMap2, topN),
                inkYearRows = inkYearMap.entries.sortedByDescending { it.key }.map { CountRow(it.key, it.value) },
                inkTopBottle = inkTopBottle,
                completeness = completeness
            )
        }
    }
}
