package com.zhangxi.mypens.ui

import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.InkRules
import com.zhangxi.mypens.data.NibRules
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.priceNum
import java.text.Collator
import java.util.Locale

// ============================ 排序 / 过滤 ============================

/** 智能排序的评分：最爱 > 使用中 > 近期上墨 > 近期更新 */
private const val SCORE_FAV = 1000L
private const val SCORE_IN_USE = 100L
private const val SCORE_RECENT_INKED = 60L
private const val SCORE_RECENT_UPDATED = 20L

object SmartSort {
    /**
     * 综合评分，分档保证「最爱」永远在「使用中」之前，同档内比较时间新鲜度：
     * - 最爱：+1000
     * - 使用中：+100
     * - 60 天内上墨过：+60（按剩余天数线性衰减到 0）
     * - 30 天内更新过：+20
     */
    fun score(pen: Pen, now: Long = System.currentTimeMillis()): Long {
        var s = 0L
        if (pen.favorite) s += SCORE_FAV
        if (pen.status == "使用中") s += SCORE_IN_USE
        val inked = parseDateMillis(pen.inkedDate)
        if (inked != null) {
            val ageDays = ((now - inked) / 86_400_000L).coerceAtLeast(0)
            if (ageDays < 60) s += (SCORE_RECENT_INKED * (60 - ageDays) / 60)
        }
        if (pen.updatedAt > 0) {
            val ageDays = ((now - pen.updatedAt) / 86_400_000L).coerceAtLeast(0)
            if (ageDays < 30) s += (SCORE_RECENT_UPDATED * (30 - ageDays) / 30)
        }
        return s
    }
}

private fun parseDateMillis(date: String): Long? {
    val d = date.trim()
    if (d.length < 10) return null
    return dateToMillis(d.substring(0, 10))
}

data class PenGroup(val title: String, val pens: List<Pen>)

/** 常见笔尖粗细，按由细到粗排列；自定义值排在后面 */
private val NIB_SIZE_ORDER = listOf(
    "XXF", "EEF", "XF", "EF", "03F", "F", "MF", "M", "FM",
    "B", "BB", "BBB", "1.0", "1.1", "STUB", "X"
)

private fun nibSizeRank(raw: String): Int {
    val key = raw.trim().uppercase(Locale.ROOT).replace(" ", "")
    if (key.isEmpty()) return 999
    return NIB_SIZE_ORDER.indexOf(key).let { if (it < 0) 500 else it }
}

private fun nibCatOf(p: Pen): String =
    p.nibCat.trim().ifBlank { NibRules.catOf(p.nibMat) }.trim()

private fun nibMatTitle(p: Pen): String {
    val cat = nibCatOf(p)
    return if (cat.isEmpty() && p.nibMat.isBlank()) "未标注笔尖"
    else NibRules.display(cat, p.nibMat).ifBlank { "未标注笔尖" }
}

private fun nibCatRank(p: Pen): Int = when (nibCatOf(p)) {
    "金尖" -> 0
    "钢尖" -> 1
    "" -> 3
    else -> 2
}

private fun priceBucket(p: Pen): String {
    val v = priceNum(p.price)
    if (v <= 0.0) return "未标价"
    return when {
        v < 50 -> "¥0–50"
        v < 100 -> "¥50–100"
        v < 300 -> "¥100–300"
        v < 1000 -> "¥300–1000"
        else -> "¥1000 以上"
    }
}

private fun groupTitle(p: Pen, sortMode: String): String = when (sortMode) {
    "brand" -> p.brand.trim().ifBlank { "未标品牌" }
    "ink" -> p.inkName.trim().ifBlank { InkRules.NO_INK }
    "nibmat" -> nibMatTitle(p)
    "nib" -> p.nib.trim().uppercase(Locale.ROOT).ifBlank { "未标粗细" }
    "price" -> priceBucket(p)
    else -> ""
}

fun buildGroups(pens: List<Pen>, sortMode: String): List<PenGroup> {
    if (sortMode !in GROUPED_SORTS) return emptyList()
    val map = LinkedHashMap<String, MutableList<Pen>>()
    pens.forEach { p -> map.getOrPut(groupTitle(p, sortMode)) { mutableListOf() }.add(p) }
    return map.map { (title, list) -> PenGroup(title, list) }
}

/** 模糊匹配：包含 → 中文子序列 → 中文 1 错字（两字词要求首字相同） */
private fun fuzzyHit(rawText: String, keyword: String): Boolean {
    val text = rawText.lowercase(Locale.CHINA)
    if (text.isBlank()) return false
    if (text.contains(keyword)) return true
    if (text.length > 24) return false
    if (keyword.none { it.isCjk() }) return false
    if (keyword.length >= 2 && isSubsequence(keyword, text)) return true
    if (keyword.length !in 2..8) return false
    val sameHead = keyword.length == 2
    if (nearMatch(text, keyword, 1, sameHead)) return true
    val tightText = text.replace(" ", "")
    val tightKeyword = keyword.replace(" ", "")
    if (tightText == text && tightKeyword == keyword) return false
    return nearMatch(tightText, tightKeyword, 1, sameHead)
}

private fun Char.isCjk(): Boolean = code in 0x4E00..0x9FFF

private fun isSubsequence(keyword: String, text: String): Boolean {
    var i = 0
    for (ch in text) {
        if (i >= keyword.length) break
        if (ch == keyword[i]) i++
    }
    return i == keyword.length
}

private fun nearMatch(text: String, keyword: String, limit: Int, sameHead: Boolean): Boolean {
    val len = keyword.length
    if (text.length < len) return false
    for (start in 0..text.length - len) {
        val window = text.substring(start, start + len)
        if (sameHead && window[0] != keyword[0]) continue
        if (editDistanceWithin(keyword, window, limit)) return true
    }
    if (len > text.length && !sameHead && editDistanceWithin(keyword, text, limit)) return true
    return false
}

private fun editDistanceWithin(a: String, b: String, limit: Int): Boolean {
    if (kotlin.math.abs(a.length - b.length) > limit) return false
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val cur = IntArray(b.length + 1)
        cur[0] = i
        var rowMin = cur[0]
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            if (cur[j] < rowMin) rowMin = cur[j]
        }
        if (rowMin > limit) return false
        prev = cur
    }
    return prev[b.length] <= limit
}

/** 搜索命中的字段集合，供高亮与「为什么命中」提示 */
enum class HitField(val label: String) {
    BRAND("品牌"), MODEL("型号"), NIB("笔尖"), INK("墨水"), STATUS("状态"), NOTE("感受/备注"), DATE("日期")
}

fun hitFields(p: Pen, tokens: List<String>): List<HitField> {
    if (tokens.isEmpty()) return emptyList()
    val groups: List<Pair<HitField, List<String>>> = listOf(
        HitField.BRAND to listOf(p.brand),
        HitField.MODEL to listOf(p.model),
        HitField.NIB to listOf(p.nib, p.nibMat, p.nibCat, NibRules.display(p.nibCat, p.nibMat)),
        HitField.INK to listOf(p.inkName, p.inkBrand, p.inkModel, p.inkColor),
        HitField.STATUS to listOf(p.status),
        HitField.NOTE to listOf(p.feel, p.note),
        HitField.DATE to listOf(p.date, p.inkedDate, p.manufactureDate)
    )
    return groups.filter { (_, fields) -> tokens.any { kw -> fields.any { fuzzyHit(it, kw) } } }.map { it.first }
}

/** 把关键词在原文中的命中片段找出来，用于文本高亮 */
fun highlightRanges(text: String, tokens: List<String>): List<IntRange> {
    if (tokens.isEmpty() || text.isEmpty()) return emptyList()
    val lower = text.lowercase(Locale.CHINA)
    val out = ArrayList<IntRange>()
    tokens.forEach { kw ->
        if (kw.isEmpty()) return@forEach
        var from = 0
        while (true) {
            val idx = lower.indexOf(kw, from)
            if (idx < 0) break
            out.add(idx until idx + kw.length)
            from = idx + kw.length
        }
    }
    return out
}

fun sortAndFilter(pens: List<Pen>, query: String, sortMode: String, reversed: Boolean = false): List<Pen> {
    // 多个关键词用空格分隔，要求每个都能命中（可以落在不同字段上）
    val tokens = query.trim().lowercase(Locale.CHINA).split(Regex("\\s+")).filter { it.isNotBlank() }
    val collator = Collator.getInstance(Locale.CHINA)

    val filtered = if (tokens.isEmpty()) pens else pens.filter { p ->
        val fields = listOf(
            p.brand, p.model, p.nib, p.nibMat, p.nibCat,
            NibRules.display(p.nibCat, p.nibMat),
            p.inkName, p.inkBrand, p.inkModel, p.inkColor, p.status, p.date, p.price, p.feel,
            p.note, p.inkedDate, p.manufactureDate
        )
        tokens.all { kw -> fields.any { fuzzyHit(it, kw) } }
    }

    val byName = Comparator<Pen> { a, b ->
        var c = collator.compare(a.brand, b.brand)
        if (c == 0) c = collator.compare(a.model, b.model)
        c
    }

    return when (sortMode) {
        "smart" -> filtered.sortedWith(Comparator { a, b ->
            val diff = SmartSort.score(b).compareTo(SmartSort.score(a))
            if (diff != 0) diff else b.date.compareTo(a.date)
        })

        "brand" -> filtered.sortedWith(Comparator { a, b ->
            val aBlank = a.brand.isBlank()
            val bBlank = b.brand.isBlank()
            if (aBlank != bBlank) {
                if (aBlank) 1 else -1
            } else byName.compare(a, b)
        })

        "ink" -> filtered.sortedWith(Comparator { a, b ->
            val aEmpty = a.inkName.isBlank() || a.inkBrand == InkRules.NO_INK
            val bEmpty = b.inkName.isBlank() || b.inkBrand == InkRules.NO_INK
            if (aEmpty != bEmpty) {
                if (aEmpty) 1 else -1
            } else {
                var c = collator.compare(a.inkBrand, b.inkBrand)
                if (c == 0) c = collator.compare(a.inkModel, b.inkModel)
                if (c == 0) c = byName.compare(a, b)
                c
            }
        })

        "nibmat" -> filtered.sortedWith(Comparator { a, b ->
            val ar = nibCatRank(a)
            val br = nibCatRank(b)
            if (ar != br) ar - br
            else {
                var c = collator.compare(nibMatTitle(a), nibMatTitle(b))
                if (c == 0) c = byName.compare(a, b)
                c
            }
        })

        "nib" -> filtered.sortedWith(Comparator { a, b ->
            val ar = nibSizeRank(a.nib)
            val br = nibSizeRank(b.nib)
            if (ar != br) ar - br
            else {
                var c = collator.compare(a.nib, b.nib)
                if (c == 0) c = byName.compare(a, b)
                c
            }
        })

        "price" -> filtered.sortedWith(Comparator { a, b ->
            val av = priceNum(a.price)
            val bv = priceNum(b.price)
            val c = av.compareTo(bv)
            if (c != 0) c else byName.compare(a, b)
        })

        "fav" -> filtered.sortedWith(Comparator { a, b ->
            if (a.favorite != b.favorite) {
                if (a.favorite) -1 else 1
            } else {
                b.date.compareTo(a.date)
            }
        })

        // 已上墨的排在前头（首页「在用」指标点击后用）
        "inked" -> filtered.sortedWith(Comparator { a, b ->
            val aInked = a.inkName.isNotBlank() && a.inkBrand != InkRules.NO_INK
            val bInked = b.inkName.isNotBlank() && b.inkBrand != InkRules.NO_INK
            if (aInked != bInked) {
                if (aInked) -1 else 1
            } else {
                val c = b.inkedDate.compareTo(a.inkedDate)
                if (c != 0) c else byName.compare(a, b)
            }
        })

        // 已落灰的排在前头
        "idle" -> filtered.sortedWith(Comparator { a, b ->
            val aIdle = a.status == "已落灰"
            val bIdle = b.status == "已落灰"
            if (aIdle != bIdle) {
                if (aIdle) -1 else 1
            } else {
                b.date.compareTo(a.date)
            }
        })

        // 有照片的排在前头
        "photo" -> filtered.sortedWith(Comparator { a, b ->
            val ap = !a.photo.isNullOrBlank()
            val bp = !b.photo.isNullOrBlank()
            if (ap != bp) {
                if (ap) -1 else 1
            } else {
                byName.compare(a, b)
            }
        })

        // 上墨次数多的排在前头
        "inkcount" -> filtered.sortedWith(Comparator { a, b ->
            val c = b.inkCount.compareTo(a.inkCount)
            if (c != 0) c else byName.compare(a, b)
        })

        "inkedDate" -> filtered.sortedByDescending { it.inkedDate.ifBlank { "" } }

        "manufactureDate" -> filtered.sortedByDescending { pen ->
            val date = pen.manufactureDate.ifBlank { "" }
            when (date.length) {
                4 -> "$date-01-01"
                7 -> "$date-01"
                else -> date
            }
        }

        else -> filtered.sortedByDescending { it.date }
    }.let { if (reversed) it.asReversed() else it }
}

/** 已上墨且使用中的笔，供首页「现在在用」横条 */
fun pensInUse(pens: List<Pen>): List<Pen> = pens
    .filter { it.status == "使用中" && it.inkBrand.isNotBlank() && it.inkBrand != InkRules.NO_INK }
    .sortedWith(compareByDescending<Pen> { it.inkedDate }.thenByDescending { it.updatedAt })

/** 与 Ink 列表相同的排序口径，供选择器与收藏页共用 */
fun sortedInks(inks: List<Ink>): List<Ink> {
    val collator = Collator.getInstance(Locale.CHINA)
    return inks.sortedWith(Comparator { a, b ->
        var c = collator.compare(a.brand, b.brand)
        if (c == 0) c = collator.compare(a.model, b.model)
        if (c == 0) c = collator.compare(a.color, b.color)
        c
    })
}

// ============================ 首页选项常量 ============================

val SORT_LABEL = mapOf(
    "smart" to "智能推荐 · 常用在前",
    "time" to "按购入时间 · 最新在前",
    "inkedDate" to "按上墨时间 · 最新在前",
    "manufactureDate" to "按生产日期 · 最新在前",
    "brand" to "按品牌排序",
    "ink" to "按墨水排序",
    "nibmat" to "按笔尖材质 · 金尖在前",
    "nib" to "按笔尖粗细 · 由细到粗",
    "price" to "按价格 · 由低到高",
    "fav" to "最爱优先",
    "inked" to "已上墨优先",
    "idle" to "已落灰优先",
    "photo" to "有照片优先",
    "inkcount" to "上墨次数 · 多在前"
)

/** 这些排序按属性分组，列表里插入小标题与分隔线 */
val GROUPED_SORTS = setOf("brand", "ink", "nibmat", "nib", "price")

/** 排序维度：key 与 SORT_LABEL / GROUPED_SORTS 一致 */
val SORT_ITEMS = listOf(
    "smart" to "智能",
    "time" to "时间",
    "inkedDate" to "上墨时间",
    "manufactureDate" to "生产日期",
    "brand" to "品牌",
    "ink" to "墨水",
    "nibmat" to "笔尖材质",
    "nib" to "粗细",
    "price" to "价格",
    "fav" to "最爱",
    "inked" to "已上墨",
    "idle" to "已落灰",
    "photo" to "有照片",
    "inkcount" to "上墨次数"
)

/** 首页视图模式 */
enum class HomeView(val key: String, val label: String) {
    LARGE_ICON("large", "大图标"),
    SMALL_ICON("small", "小图标"),
    DETAILS("details", "详细信息"),
    LIST("list", "列表");

    companion object {
        fun of(key: String?): HomeView = entries.firstOrNull { it.key == key } ?: LARGE_ICON
    }
}

const val CARD_SCALE_MIN = 0.8f
const val CARD_SCALE_MAX = 1.4f
const val CARD_SCALE_STEP = 0.1f

// ============================ 日期工具 ============================

fun dateToMillis(date: String): Long? {
    if (date.isBlank()) return null
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
        isLenient = false
    }
    return runCatching { fmt.parse(date)?.time }.getOrNull()
}

fun millisToDate(ms: Long): String {
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    return fmt.format(java.util.Date(ms))
}
