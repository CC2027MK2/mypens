package com.zhangxi.mypens.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 一条字段变更记录。只记录用户真正关心的字段，避免历史文件无限膨胀。
 *
 * 来源 [source] 取值：
 *  - `user`   手动编辑
 *  - `agent`  本机 Agent 接口
 *  - `sync`   同步合并带过来的远端值
 *  - `undo`   撤销产生（撤销本身也留痕，便于再撤销回去）
 */
data class PenChange(
    val at: Long,
    val field: String,
    val before: String,
    val after: String,
    val source: String = "user"
) {
    /** 字段的中文名，UI 与导出共用 */
    val fieldLabel: String
        get() = FIELD_LABEL[this.field] ?: this.field

    fun toJson(): JSONObject = JSONObject().apply {
        put("at", at)
        put("field", field)
        put("before", before)
        put("after", after)
        put("source", source)
    }

    companion object {
        /** 参与历史记录的字段，与需求文档 P0-2 一致 */
        val TRACKED = listOf(
            "price", "nibMat", "nibCat", "inkBrand", "inkModel", "inkColor",
            "feel", "note", "status", "inkCount", "inkedDate"
        )

        val FIELD_LABEL = mapOf(
            "price" to "价格",
            "nibMat" to "笔尖材质",
            "nibCat" to "笔尖大类",
            "inkBrand" to "墨水品牌",
            "inkModel" to "墨水型号",
            "inkColor" to "墨水颜色",
            "feel" to "书写手感",
            "note" to "备注",
            "status" to "状态",
            "inkCount" to "上墨次数",
            "inkedDate" to "上墨时间"
        )

        const val SOURCE_USER = "user"
        const val SOURCE_AGENT = "agent"
        const val SOURCE_SYNC = "sync"
        const val SOURCE_UNDO = "undo"

        fun fromJson(o: JSONObject): PenChange = PenChange(
            at = o.optLong("at", 0L),
            field = o.optString("field"),
            before = o.optString("before"),
            after = o.optString("after"),
            source = o.optString("source").ifBlank { SOURCE_USER }
        )

        fun listFromJson(arr: JSONArray?): List<PenChange> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { fromJson(it) }
            }
        }

        /** 比对两条记录，产出发生变化的字段列表 */
        fun diff(before: Pen, after: Pen, at: Long, source: String): List<PenChange> {
            val out = ArrayList<PenChange>(4)
            fun add(field: String, a: String, b: String) {
                val x = a.trim()
                val y = b.trim()
                if (x == y) return
                out.add(PenChange(at, field, x, y, source))
            }
            add("price", before.price, after.price)
            add("nibMat", before.nibMat, after.nibMat)
            add("nibCat", before.nibCat, after.nibCat)
            add("inkBrand", before.inkBrand, after.inkBrand)
            add("inkModel", before.inkModel, after.inkModel)
            add("inkColor", before.inkColor, after.inkColor)
            add("feel", before.feel, after.feel)
            add("note", before.note, after.note)
            add("status", before.status, after.status)
            add("inkCount", before.inkCount.toString(), after.inkCount.toString())
            add("inkedDate", before.inkedDate, after.inkedDate)
            return out
        }
    }
}
