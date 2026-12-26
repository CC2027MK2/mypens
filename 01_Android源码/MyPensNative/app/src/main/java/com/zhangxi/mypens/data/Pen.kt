package com.zhangxi.mypens.data

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 一支钢笔。字段与原网页版 localStorage 中的结构一一对应，
 * 保证导入 / 导出 JSON 与原 App 完全兼容。
 */
data class Pen(
    val id: String,
    val brand: String = "",
    val model: String = "",
    val nib: String = "",          // 笔尖粗细：EF / F / 03F ...
    val nibMat: String = "",       // 笔尖材质原始值：钢尖 / 14K金尖 / 钢尖（半句）
    val nibCat: String = "",       // 笔尖大类：金尖 / 钢尖
    val nibArchiveId: String = "", // 金尖对应的笔尖档案 id（钢尖为空）
    val inkBrand: String = "",     // 墨水品牌：鸵鸟 / 百利金 / 金豪
    val inkModel: String = "",     // 墨水型号：905 / 4001 / 彩墨
    val inkColor: String = "",
    val status: String = "使用中",  // 使用中 / 已落灰 / 已损坏
    val date: String = "",         // yyyy-MM-dd
    val price: String = "",        // 已格式化为 ¥12.34
    val feel: String = "",         // 书写手感
    val note: String = "",         // 备注：与 feel / nibMat 分开，旧数据缺失时按空串
    val photo: String? = null,     // filesDir/photos 下的文件名
    val favorite: Boolean = false,
    val updatedAt: Long = 0L,      // 最后修改时间，用于多端同步比较新旧
    val deleted: Boolean = false,  // 删除墓碑，向后加入的设备同步删除动作
    val inkedDate: String = "",
    val manufactureDate: String = "",
    val inkCount: Int = 0          // 上墨次数：每用完一管墨点一次「上墨 +1」
) {
    val displayName: String
        get() = (if (brand.isNotBlank()) "$brand " else "") + model.ifBlank { "未命名" }

    val nibText: String
        get() = listOf(nib, NibRules.display(nibCat, nibMat))
            .filter { it.isNotBlank() }
            .joinToString(" ")

    /** 墨水完整名称：品牌 + 型号，旧数据只有 ink 时由 InkRules 拆分 */
    val inkName: String
        get() = listOf(inkBrand, inkModel).filter { it.isNotBlank() }.joinToString(" ")

    /** 墨水一行展示：品牌 型号 · 颜色 */
    val inkText: String
        get() = listOf(inkName, inkColor).filter { it.isNotBlank() }.joinToString(" · ")

    /** 价格的分单位整数，供 Agent 排序 / 统计；由 price 字符串实时换算，不额外落盘 */
    val priceCents: Int
        get() = (priceNum(price) * 100).roundToInt()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("brand", brand)
        put("model", model)
        put("nib", nib)
        put("nibMat", nibMat)
        put("nibCat", nibCat)
        put("nibArchiveId", nibArchiveId)
        put("inkBrand", inkBrand)
        put("inkModel", inkModel)
        // 同时写一份合并值，旧版本 App 同步后仍能显示墨水
        put("ink", inkName)
        put("inkColor", inkColor)
        put("status", status)
        put("date", date)
        put("inkedDate", inkedDate)
        put("manufactureDate", manufactureDate)
        put("inkCount", inkCount)
        put("price", price)
        put("feel", feel)
        put("note", note)
        put("photo", photo ?: "")
        put("favorite", favorite)
        put("updatedAt", updatedAt)
        put("deleted", deleted)
    }

    companion object {
        fun fromJson(o: JSONObject): Pen {
            val hasSplit = o.optString("inkBrand").isNotBlank() || o.optString("inkModel").isNotBlank()
            val parts = if (hasSplit) {
                o.optString("inkBrand") to o.optString("inkModel")
            } else {
                InkRules.split(o.optString("ink"))
            }
            return Pen(
                id = o.optString("id"),
                brand = o.optString("brand"),
                model = o.optString("model"),
                nib = o.optString("nib"),
                nibMat = o.optString("nibMat"),
                nibCat = o.optString("nibCat"),
                nibArchiveId = o.optString("nibArchiveId"),
                inkBrand = parts.first,
                inkModel = parts.second,
                inkColor = o.optString("inkColor"),
                status = o.optString("status").ifBlank { "使用中" },
                date = o.optString("date"),
                price = o.optString("price"),
                feel = o.optString("feel"),
                note = o.optString("note"),
                photo = o.optString("photo").ifBlank { null },
                favorite = o.optBoolean("favorite"),
                updatedAt = o.optLong("updatedAt", 0L),
                deleted = o.optBoolean("deleted"),
                inkedDate = normalizedPenDate(o.opt("inkedDate") as? String ?: "", allowPartial = false).orEmpty(),
                manufactureDate = normalizedPenDate(o.opt("manufactureDate") as? String ?: "", allowPartial = true).orEmpty(),
                inkCount = o.optInt("inkCount", 0).coerceAtLeast(0)
            )
        }
    }
}

/**
 * 墨水的品牌 / 型号拆分。旧版本把两者合成一个「墨水」字段，
 * 这里按已知品牌前缀或空格外拆，认不出时整串作为品牌。
 */
object InkRules {

    /** 常见墨水品牌，按长度降序用于前缀匹配 */
    private val KNOWN_BRANDS = listOf(
        "万宝龙", "百利金", "写乐", "百乐", "白金", "派克", "奥罗拉", "威迪文",
        "戴阿米", "鲶鱼", "鸵鸟", "金豪", "晨光", "英雄", "得力", "毕加索",
        "J.Herbin", "Diamine", "Pilot", "Sailor", "Platinum", "Parker",
        "Montblanc", "Pelikan", "Waterman", "Aurora", "Noodler's"
    ).sortedByDescending { it.length }

    private val spaces = Regex("""[\s\u3000]+""")

    const val NO_INK = "未上墨"
    const val NO_COLOR = "N/A"

    /** 「鸵鸟905」→ 鸵鸟 / 905；「百利金 4001」→ 百利金 / 4001；「山居」→ 山居 / 空 */
    fun split(name: String): Pair<String, String> {
        val text = name.trim()
        if (text.isEmpty()) return "" to ""
        if (text == NO_INK) return NO_INK to ""
        if (spaces.containsMatchIn(text)) {
            val brand = text.split(spaces, limit = 2).first()
            val model = text.split(spaces, limit = 2).getOrElse(1) { "" }.trim()
            return brand to model
        }
        val known = KNOWN_BRANDS.firstOrNull { text.startsWith(it, ignoreCase = true) }
        if (known != null && text.length > known.length) {
            return text.take(known.length) to text.substring(known.length)
        }
        return text to ""
    }

    /** 展示用全名：品牌 + 型号 */
    fun join(brand: String, model: String): String =
        listOf(brand.trim(), model.trim()).filter { it.isNotBlank() }.joinToString(" ")

    /** 是否为具体墨水：品牌非空且不是「未上墨」占位 */
    fun isConcreteInk(brand: String): Boolean {
        val b = brand.trim()
        return b.isNotEmpty() && b != NO_INK
    }

    /**
     * 表单中明确选中一款具体墨水后的状态联动：
     * 仅当前状态为「已落灰」时立即改为「使用中」，其他状态保持不变。
     * 只在用户点选具体墨水时调用；清空墨水、取消/关闭选择、打开已有记录均不触发。
     */
    fun statusAfterInkSelected(currentStatus: String, inkBrand: String): String =
        if (currentStatus == "已落灰" && isConcreteInk(inkBrand)) "使用中" else currentStatus
}

/**
 * 笔尖大类 / 备注的换算规则，完全沿用网页版 v2.4 的算法。
 */
object NibRules {

    /** 金尖备注的固定选项：只从菜单里选，不再手填 */
    val GOLD_OPTIONS = listOf("10K", "12K", "14K", "18K", "21K")

    private val categoryOverride = mutableMapOf(
        "长刀研磨1.0" to "钢尖",
        "湖小山青龙EF" to "钢尖"
    )

    private val goldK = Regex("""^\d+K$""", RegexOption.IGNORE_CASE)
    private val goldHint = Regex("""金尖|\d+\s*K""", RegexOption.IGNORE_CASE)
    private val bracketed = Regex("""^(?:金尖|钢尖)[（(]([^）)]+)[）)]$""")
    private val spaces = Regex("""[\s\u3000]+""")
    private val kGoldSuffix = Regex("""(\d+\s*K)金尖$""")
    private val kValue = Regex("""(\d+\s*K)""", RegexOption.IGNORE_CASE)

    /** 从笔尖材质 / 备注里抽出金量（K 金数），如「14K金尖」→「14K」；不是金尖返回空串 */
    fun karatOf(mat: String, cat: String = ""): String {
        val c = cat.ifBlank { catOf(mat) }
        if (c.isNotEmpty() && c != "金尖") return ""
        val note = noteLabel(mat, c)
        val m = kValue.find(note) ?: kValue.find(mat)
        return m?.groupValues?.get(1)?.replace(" ", "")?.uppercase(Locale.ROOT).orEmpty()
    }

    fun catOf(mat: String): String {
        val m = mat.trim()
        if (m.isEmpty()) return ""
        categoryOverride[m]?.let { return it }
        if (goldHint.containsMatchIn(m)) return "金尖"
        if (m.contains("钢尖")) return "钢尖"
        return "钢尖"
    }

    fun label(mat: String): String = mat.trim().replace(kGoldSuffix, "$1")

    /** 备注显示名：「钢尖（半句）」→「半句」，与大类同名视为无备注 */
    fun noteLabel(canon: String, cat: String): String {
        val v = label(canon)
        if (v.isEmpty()) return ""
        val c = cat.ifBlank { catOf(canon) }
        if (v == c) return ""
        bracketed.find(v)?.let { return it.groupValues[1] }
        if (c.isNotEmpty() && v.startsWith(c) && v.length > c.length + 1) return v.substring(c.length)
        return v
    }

    /** 列表 / 详情统一显示：金尖 · 14K、钢尖 · 半句、普通钢尖只显示「钢尖」 */
    fun display(nibCat: String, nibMat: String): String {
        val cat = nibCat.ifBlank { catOf(nibMat) }.trim()
        val raw = nibMat.trim()
        if (cat.isEmpty()) return raw
        val note = noteLabel(raw, cat)
        return if (note.isNotEmpty()) "$cat · $note" else cat
    }

    /** 备注自由输入 → 尽量映射回历史原值，保证导出的「笔尖材质」与 Excel 一致 */
    fun normalizeInput(cat: String, note: String, existing: List<Pen>): String {
        val c = cat.trim()
        val n = note.replace(spaces, "").trim()
        if (c.isEmpty()) return n
        if (n.isEmpty() || n == c) return c
        val hit = existing.firstOrNull { p ->
            val pc = p.nibCat.ifBlank { catOf(p.nibMat) }
            if (pc != c) false
            else {
                val raw = p.nibMat.trim()
                raw == n || noteLabel(raw, c) == n || label(raw) == n
            }
        }
        if (hit != null) return hit.nibMat.trim()
        if (c == "金尖" && goldK.matches(n)) return n + "金尖"
        if (c == "金尖" && n.endsWith("金尖")) return n
        if (!goldK.matches(n)) categoryOverride[n] = c
        return n
    }

    /** 归并键：去空格 + 大写，避免「鸵鸟905」「鸵鸟 905」被当成两种 */
    fun normKey(s: String): String = s.replace(spaces, "").uppercase(Locale.CHINA)
}

fun priceNum(text: String): Double =
    text.replace("¥", "").replace(",", "").trim().toDoubleOrNull() ?: 0.0

fun formatPrice(input: String): String {
    val n = input.replace("¥", "").replace(",", "").trim().toDoubleOrNull() ?: return ""
    return "¥" + String.format(Locale.CHINA, "%.2f", n)
}

private val penDatePattern = Regex("""[0-9]{4}(?:-[0-9]{2}(?:-[0-9]{2})?)?""")

/** 校验 ISO 日历日期。部分日期保留原有精度，空白表示未填写。 */
fun normalizedPenDate(value: String, allowPartial: Boolean): String? {
    val date = value.trim()
    if (date.isEmpty()) return ""
    if (!penDatePattern.matches(date) || (!allowPartial && date.length != 10)) return null

    val year = date.substring(0, 4).toInt()
    if (year == 0) return null
    if (date.length == 4) return date
    val month = date.substring(5, 7).toInt()
    if (month !in 1..12) return null
    if (date.length == 7) return date

    val leapYear = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    val maxDay = when (month) {
        2 -> if (leapYear) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
    return date.takeIf { date.substring(8, 10).toInt() in 1..maxDay }
}

fun daysSince(date: String): Int? {
    if (date.isBlank()) return null
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
    fmt.isLenient = false
    val t = runCatching { fmt.parse(date) }.getOrNull() ?: return null
    return ((System.currentTimeMillis() - t.time) / 86_400_000L).coerceAtLeast(0).toInt()
}

fun todayString(): String = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
