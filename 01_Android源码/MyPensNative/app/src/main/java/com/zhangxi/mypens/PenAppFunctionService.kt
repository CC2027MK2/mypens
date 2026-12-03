package com.zhangxi.mypens

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.zhangxi.mypens.data.AgentHttpServer
import com.zhangxi.mypens.data.InkRules
import com.zhangxi.mypens.data.NibRules
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.PenRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 供系统 / 超级小爱通过 AppFunctions 调用的能力入口。
 *
 * 函数体优先复用 App 自己的本机 HTTP 接口（127.0.0.1），
 * 接口被用户关闭时回退到同一 PenRepository，保证 Agent 始终能读到数据。
 * KSP 会生成具体服务类 PenAppFunctionService 与 assets 下的 schema。
 */
@RequiresApi(36)
@AppFunctionServiceEntryPoint(
    serviceName = "PenAppFunctionService",
    appFunctionXmlFileName = "pen_app_function_service"
)
abstract class BasePenAppFunctionService : AppFunctionService() {

    /**
     * 列出用户的全部钢笔收藏。
     *
     * 返回每支钢笔的品牌、型号、使用状态、墨水、笔尖、价格、备注和是否最爱。
     * 已删除的钢笔不会出现。当用户询问「我有哪些钢笔」「某品牌有几支」
     * 「多少支在使用中」「最贵的是哪支」时调用本函数。
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listPens(): PenList = withContext(Dispatchers.IO) {
        val items = runCatching { fetchViaLocalApi() }
            .getOrElse { fetchFromRepository() }
        PenList(total = items.size, items = items)
    }

    /**
     * 新增一支钢笔到收藏。
     *
     * 品牌和型号至少填一个。状态只能是「使用中」「已落灰」「已损坏」，默认使用中。
     * 日期格式 yyyy-MM-dd，价格可写「58」或「¥58.00」。
     * 当用户说「帮我加一支笔」「记一下我买了…」时调用。
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun createPen(draft: PenDraft): PenActionResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            putIfNotNull("brand", draft.brand)
            putIfNotNull("model", draft.model)
            draft.ink?.let { full ->
                // 对外仍是一个「墨水」字符串，写入时拆成品牌与型号
                val (b, m) = InkRules.split(full)
                put("inkBrand", b)
                put("inkModel", m)
            }
            putIfNotNull("nib", draft.nib)
            putIfNotNull("nibMat", draft.nibMaterial)
            putIfNotNull("status", draft.status)
            putIfNotNull("price", draft.price)
            putIfNotNull("date", draft.date)
            putIfNotNull("feel", draft.note)
            draft.favorite?.let { put("favorite", it) }
        }
        runCatching {
            val data = request("POST", "/pens", body.toString()).getJSONObject("data")
            PenActionResult(ok = true, id = data.optString("id"), message = "已添加")
        }.getOrElse { e ->
            PenActionResult(ok = false, id = "", message = e.message ?: "添加失败")
        }
    }

    /**
     * 修改已有钢笔的字段，只传需要改的项，未传的保持原样。
     * 需要先通过 listPens 拿到钢笔 id。
     * 当用户说「把某支笔的状态改成已落灰」「改一下价格」时调用。
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun updatePen(update: PenUpdate): PenActionResult =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                putIfNotNull("brand", update.brand)
                putIfNotNull("model", update.model)
                update.ink?.let { full ->
                    val (b, m) = InkRules.split(full)
                    put("inkBrand", b)
                    put("inkModel", m)
                }
                putIfNotNull("nib", update.nib)
                putIfNotNull("nibMat", update.nibMaterial)
                putIfNotNull("status", update.status)
                putIfNotNull("price", update.price)
                putIfNotNull("date", update.date)
                putIfNotNull("feel", update.note)
                update.favorite?.let { put("favorite", it) }
            }
            if (body.length() == 0) {
                return@withContext PenActionResult(false, update.penId, "没有需要修改的字段")
            }
            runCatching {
                request("PATCH", "/pens/${update.penId}", body.toString())
                PenActionResult(ok = true, id = update.penId, message = "已修改")
            }.getOrElse { e ->
                PenActionResult(ok = false, id = update.penId, message = e.message ?: "修改失败")
            }
        }

    /**
     * 删除一支钢笔（软删除，参与多端同步）。
     * 需要先通过 listPens 拿到钢笔 id，执行前应向用户确认。
     * 当用户明确说「删掉某支笔」时调用。
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun deletePen(penId: String): PenActionResult = withContext(Dispatchers.IO) {
        runCatching {
            request("DELETE", "/pens/$penId", null)
            PenActionResult(ok = true, id = penId, message = "已删除")
        }.getOrElse { e ->
            PenActionResult(ok = false, id = penId, message = e.message ?: "删除失败")
        }
    }

    /**
     * 立即与电脑端同步一次钢笔数据。
     * 当用户说「同步一下」「把数据传到电脑」时调用；未配置电脑端地址时会返回错误。
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun syncNow(): SyncResult = withContext(Dispatchers.IO) {
        runCatching {
            val data = request("POST", "/sync", "{}").getJSONObject("data")
            SyncResult(
                state = data.optString("state"),
                message = data.optString("message"),
                count = data.optInt("count")
            )
        }.getOrElse { e ->
            SyncResult(state = "error", message = e.message ?: "同步失败", count = 0)
        }
    }

    // ---------------- 数据来源 ----------------

    /** 统一的接口调用：带上本机令牌，校验 ok 字段，返回完整响应 JSON */
    private fun request(method: String, path: String, body: String?): JSONObject {
        val ctx = applicationContext
        val port = AgentHttpServer.port(ctx)
        val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 5000
            conn.readTimeout = 30000
            conn.setRequestProperty("X-Pen-Token", AgentHttpServer.token(ctx))
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw IllegalStateException("本机接口返回格式异常（$code）")
            if (!json.optBoolean("ok", false)) {
                val msg = json.optJSONObject("error")?.optString("message").orEmpty()
                throw IllegalStateException(msg.ifBlank { "本机接口返回 $code" })
            }
            return json
        } finally {
            conn.disconnect()
        }
    }

    private fun JSONObject.putIfNotNull(key: String, value: String?) {
        if (value != null) put(key, value)
    }

    /** 复用 App 现有的本机 HTTP 接口，鉴权与字段格式完全一致 */
    private fun fetchViaLocalApi(): List<PenItem> {
        val arr = request("GET", "/pens?limit=1000", null)
            .getJSONObject("data").getJSONArray("items")
        val list = ArrayList<PenItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                PenItem(
                    id = o.optString("id"),
                    brand = o.optString("brand"),
                    model = o.optString("model"),
                    status = o.optString("status"),
                    ink = o.optString("ink"),
                    nib = listOf(o.optString("nib"), o.optString("nibMat"))
                        .filter { it.isNotBlank() }.joinToString(" "),
                    price = o.optString("price"),
                    note = o.optString("feel"),
                    favorite = o.optBoolean("favorite")
                )
            )
        }
        return list
    }

    /** 接口开关被关掉时的兜底：直接读同一个仓库 */
    private suspend fun fetchFromRepository(): List<PenItem> {
        val repo = PenRepository.get(applicationContext)
        repo.ensureLoaded()
        return repo.pens.value.map { p ->
            PenItem(
                id = p.id,
                brand = p.brand,
                model = p.model,
                status = p.status,
                ink = p.inkName,
                nib = p.nibText.ifBlank { NibRules.display(p.nibCat, p.nibMat) },
                price = p.price,
                note = p.feel,
                favorite = p.favorite
            )
        }
    }
}

/** 单支钢笔的可序列化描述：品牌、型号、状态、墨水、笔尖、价格与备注 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PenItem(
    val id: String,
    val brand: String,
    val model: String,
    val status: String,
    val ink: String,
    val nib: String,
    val price: String,
    val note: String,
    val favorite: Boolean
)

/** listPens 的返回结果：钢笔总数与明细列表 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PenList(
    val total: Int,
    val items: List<PenItem>
)

/**
 * 新增钢笔时提交的字段，全部可空。
 * brand 品牌、model 型号（两者至少一个）、ink 墨水、nib 笔尖粗细（EF/F/M 等）、
 * nibMaterial 笔尖材质（钢尖/14K金尖等）、status 状态（使用中/已落灰/已损坏）、
 * price 价格（如 58 或 ¥58.00）、date 购入日期（yyyy-MM-dd）、note 备注、favorite 是否最爱。
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PenDraft(
    val brand: String?,
    val model: String?,
    val ink: String?,
    val nib: String?,
    val nibMaterial: String?,
    val status: String?,
    val price: String?,
    val date: String?,
    val note: String?,
    val favorite: Boolean?
)

/**
 * 修改钢笔时提交的内容：penId 必填，其余字段只填需要修改的项，留空保持原样。
 * 字段含义与 PenDraft 相同。
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PenUpdate(
    val penId: String,
    val brand: String?,
    val model: String?,
    val ink: String?,
    val nib: String?,
    val nibMaterial: String?,
    val status: String?,
    val price: String?,
    val date: String?,
    val note: String?,
    val favorite: Boolean?
)

/** 增删改操作的结果：ok 是否成功、id 受影响的钢笔、message 给用户看的说明 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class PenActionResult(
    val ok: Boolean,
    val id: String,
    val message: String
)

/** 同步结果：state 状态、message 说明、count 同步后的记录数 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SyncResult(
    val state: String,
    val message: String,
    val count: Int
)
