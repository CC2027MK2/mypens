package com.zhangxi.mypens.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import com.zhangxi.mypens.AgentForegroundService
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

/**
 * 只监听 127.0.0.1 的本机 HTTP 接口，供手机内的 Agent 直接读写钢笔数据。
 *
 * 与 UI / ContentProvider 共用同一个 PenRepository 和同一把写锁，
 * 写入后沿用 2.5 秒防抖同步。
 * 接口开启时由 AgentForegroundService 持有进程（常驻低优先级通知），
 * 退到后台 / 锁屏仍可访问；关闭开关或划掉最近任务即停止监听。
 *
 * 配置存在 SharedPreferences("agent")：port / token / enabled。
 */
object AgentHttpServer {

    const val DEFAULT_PORT = 18766

    private const val TAG = "AgentHttpServer"
    private const val MAX_BODY = 1024 * 1024
    private const val JSON_TYPE = "application/json; charset=utf-8"

    private val ALLOWED_STATUS = setOf("使用中", "已落灰", "已损坏")
    private val DATE_RE = Regex("""^\d{4}-\d{2}-\d{2}$""")

    private val lock = Any()
    private var serverSocket: ServerSocket? = null
    private var appContext: Context? = null
    private var repo: PenRepository? = null
    private var sync: SyncManager? = null

    private val startedAt = System.currentTimeMillis()

    // ---------------- 配置 ----------------

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("agent", Context.MODE_PRIVATE)

    fun port(context: Context): Int = prefs(context).getInt("port", DEFAULT_PORT)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean("enabled", true)

    /** 是否校验 X-Pen-Token；关掉后任意本机请求都放行 */
    fun tokenCheck(context: Context): Boolean = prefs(context).getBoolean("tokenCheck", true)

    fun setTokenCheck(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("tokenCheck", on).apply()
    }

    /** 当前是否真的要求带 token */
    fun tokenRequired(context: Context): Boolean =
        tokenCheck(context) && token(context).isNotEmpty()

    /** 鉴权 token；首次读取时生成并保存。空串表示不校验 */
    fun token(context: Context): String {
        val p = prefs(context)
        p.getString("token", null)?.let { return it }
        val created = newToken()
        p.edit().putString("token", created).apply()
        return created
    }

    fun resetToken(context: Context): String {
        val created = newToken()
        prefs(context).edit().putString("token", created).apply()
        return created
    }

    private fun newToken(): String =
        UUID.randomUUID().toString().replace("-", "").take(16)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("enabled", on).apply()
        if (on) {
            start(context)
            AgentForegroundService.start(context)
        } else {
            stop()
            AgentForegroundService.stop(context)
        }
    }

    fun setPort(context: Context, value: Int) {
        prefs(context).edit().putInt("port", value).apply()
        restart(context)
        // 同步刷新通知文案里的端口
        if (enabled(context)) AgentForegroundService.start(context)
    }

    // ---------------- 生命周期 ----------------

    fun start(context: Context) {
        val ctx = context.applicationContext
        synchronized(lock) {
            appContext = ctx
            repo = PenRepository.get(ctx)
            sync = SyncManager.get(ctx, repo!!)
            // 提前生成 token，保证 UI 里看到的值就是本次进程生效的值
            token(ctx)
        }
        // 绑定端口放到后台线程，避免 Application.onCreate 里做网络操作
        Thread({ bindAndAccept() }, "pen-agent-http").apply {
            isDaemon = true
            start()
        }
    }

    private fun bindAndAccept() {
        val socket = synchronized(lock) {
            val ctx = appContext ?: return
            if (serverSocket != null) return
            if (!enabled(ctx)) return
            val p = port(ctx)
            try {
                ServerSocket(p, 50, InetAddress.getByName("127.0.0.1")).also {
                    serverSocket = it
                    Log.i(TAG, "已监听 127.0.0.1:$p")
                }
            } catch (e: Exception) {
                Log.w(TAG, "端口 $p 启动失败：${e.message}")
                return
            }
        }
        acceptLoop(socket)
    }

    fun stop() {
        synchronized(lock) {
            runCatching { serverSocket?.close() }
            serverSocket = null
        }
    }

    fun restart(context: Context) {
        stop()
        start(context)
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (e: SocketException) {
                break
            } catch (e: Exception) {
                Log.w(TAG, "accept 失败：${e.message}")
                continue
            }
            Thread({ handle(client) }, "pen-agent-conn").apply {
                isDaemon = true
                start()
            }
        }
    }

    // ---------------- 请求处理 ----------------

    private data class Resp(
        val code: Int,
        val body: ByteArray,
        val contentType: String = JSON_TYPE
    )

    private data class Request(
        val method: String,
        val path: String,
        val params: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    )

    private fun handle(socket: Socket) {
        socket.use { s ->
            val output = BufferedOutputStream(s.getOutputStream())
            try {
                s.soTimeout = 15000
                val input = BufferedInputStream(s.getInputStream())
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 3) {
                    send(output, error(400, "BAD_REQUEST", "请求行不合法"))
                    return
                }
                val method = parts[0].uppercase(Locale.ROOT)
                val target = parts[1]

                var contentLength = 0
                val headers = HashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx <= 0) continue
                    val name = line.substring(0, idx).trim().lowercase(Locale.ROOT)
                    headers[name] = line.substring(idx + 1).trim()
                    if (name == "content-length") contentLength = headers[name]!!.toIntOrNull() ?: 0
                }

                if (contentLength > MAX_BODY) {
                    send(output, error(413, "PAYLOAD_TOO_LARGE", "请求体超过 1 MB"))
                    return
                }
                val bodyBytes = readBody(input, contentLength)
                val body = bodyBytes.toString(Charsets.UTF_8)

                val path = target.substringBefore('?')
                val query = target.substringAfter('?', "")
                val req = Request(method, path, parseQuery(query), headers, body)

                // token 校验：开启校验且 token 非空时必须带一致的 X-Pen-Token
                val expected = appContext?.let { token(it) }.orEmpty()
                val needToken = appContext?.let { tokenRequired(it) } ?: false
                if (needToken && req.headers["x-pen-token"] != expected) {
                    send(output, error(401, "UNAUTHORIZED", "X-Pen-Token 缺失或无效"))
                    return
                }

                send(output, route(req))
            } catch (e: Exception) {
                Log.w(TAG, "请求处理失败：${e.message}")
                runCatching { send(output, error(500, "INTERNAL", e.message ?: "内部错误")) }
            }
        }
    }

    private fun route(req: Request): Resp {
        val ctx = appContext ?: return error(500, "INTERNAL", "服务未初始化")
        val r = repo ?: return error(500, "INTERNAL", "数据仓库未初始化")
        runBlocking { r.ensureLoaded() }

        val seg = req.path.split('/').filter { it.isNotEmpty() }
        if (seg.isEmpty()) return help(ctx)

        return when (seg[0]) {
            "health" -> if (req.method != "GET") methodNotAllowed()
                else ok(JSONObject().apply {
                    put("service", "mypens")
                    put("port", port(ctx))
                    put("uptimeSec", (System.currentTimeMillis() - startedAt) / 1000)
                    put("version", r.version)
                    put("count", r.pens.value.size)
                    put("tokenRequired", tokenRequired(ctx))
                })

            "meta" -> if (req.method != "GET") methodNotAllowed() else meta(ctx, r)

            "pens" -> when {
                seg.size == 1 && req.method == "GET" -> listPens(r, req)
                seg.size == 1 && req.method == "POST" -> createPen(ctx, r, req.body)
                seg.size == 2 && seg[1] == "bulk" && req.method == "POST" -> bulk(ctx, r, req.body)
                seg.size == 2 && req.method == "GET" -> getPen(r, seg[1])
                seg.size == 2 && req.method == "PATCH" -> patchPen(ctx, r, seg[1], req.body)
                seg.size == 2 && req.method == "DELETE" -> deletePen(ctx, r, seg[1])
                else -> error(404, "NOT_FOUND", "未知路径：${req.path}")
            }

            "photos" -> if (seg.size == 2 && req.method == "GET") photo(ctx, r, seg[1])
                else if (req.method != "GET") methodNotAllowed()
                else error(404, "NOT_FOUND", "照片不存在")

            "sync" -> if (req.method == "POST") doSync(ctx) else methodNotAllowed()

            else -> error(404, "NOT_FOUND", "未知路径：${req.path}")
        }
    }

    // ---------------- 端点实现 ----------------

    private fun help(ctx: Context): Resp = ok(JSONObject().apply {
        put("service", "mypens")
        put("port", port(ctx))
        put("endpoints", JSONArray(listOf(
            "GET /health", "GET /meta", "GET /pens", "GET /pens/{id}",
            "POST /pens", "PATCH /pens/{id}", "DELETE /pens/{id}",
            "POST /pens/bulk", "GET /photos/{name}", "POST /sync"
        )))
    })

    private fun meta(ctx: Context, r: PenRepository): Resp {
        val st = sync?.state?.value
        val state = when {
            st == null || st.serverUrl.isBlank() -> "disabled"
            st.running -> "syncing"
            !st.ok -> "error"
            else -> "idle"
        }
        return ok(JSONObject().apply {
            put("version", r.version)
            put("count", r.pens.value.size)
            put("deletedCount", r.deletedCount)
            put("photoCount", r.localPhotoFiles().size)
            put("lastSyncAt", st?.lastSyncAt ?: 0L)
            put("syncState", state)
            put("syncTarget", st?.serverUrl.orEmpty())
            put("port", port(ctx))
            put("tokenRequired", tokenRequired(ctx))
            put("uptimeSec", (System.currentTimeMillis() - startedAt) / 1000)
        })
    }

    private fun listPens(r: PenRepository, req: Request): Resp {
        val p = req.params
        var list = r.pens.value
        if (p["includeDeleted"] == "1" || p["includeDeleted"] == "true") {
            list = list + r.recordsSnapshot().filter { it.deleted }
        }
        p["status"]?.takeIf { it.isNotBlank() }?.let { v -> list = list.filter { it.status == v } }
        p["brand"]?.takeIf { it.isNotBlank() }?.let { v -> list = list.filter { it.brand.contains(v) } }
        p["ink"]?.takeIf { it.isNotBlank() }?.let { v -> list = list.filter { it.inkName.contains(v) } }
        p["favorite"]?.takeIf { it.isNotBlank() }?.let { v ->
            val want = v == "1" || v.equals("true", true)
            list = list.filter { it.favorite == want }
        }

        val sorted = when (p["orderBy"]) {
            "date" -> list.sortedWith(compareBy { it.date })
            "brand" -> list.sortedWith(compareBy { it.brand })
            "price" -> list.sortedBy { it.priceCents }
            else -> list.sortedByDescending { it.updatedAt }
        }
        val total = sorted.size
        val offset = (p["offset"]?.toIntOrNull() ?: 0).coerceAtLeast(0)
        val limit = (p["limit"]?.toIntOrNull() ?: 200).coerceIn(1, 1000)
        val page = sorted.drop(offset).take(limit)

        return ok(JSONObject().apply {
            put("count", page.size)
            put("total", total)
            put("items", JSONArray().also { arr -> page.forEach { arr.put(penJson(it)) } })
        })
    }

    private fun getPen(r: PenRepository, id: String): Resp {
        val pen = r.pens.value.firstOrNull { it.id == id }
            ?: return error(404, "NOT_FOUND", "记录不存在")
        return ok(penJson(pen))
    }

    private fun createPen(ctx: Context, r: PenRepository, body: String): Resp {
        val obj = parseObject(body) ?: return error(400, "INVALID_ARGUMENT", "请求体不是合法 JSON 对象")
        val pen = buildPen(obj, r.pens.value, null) ?: return invalid(obj)
        runBlocking { r.upsert(pen) }
        changed(ctx)
        return ok(JSONObject().apply {
            put("id", pen.id)
            put("version", r.version)
        })
    }

    private fun patchPen(ctx: Context, r: PenRepository, id: String, body: String): Resp {
        val old = r.pens.value.firstOrNull { it.id == id }
            ?: return error(404, "NOT_FOUND", "记录不存在")
        val obj = parseObject(body) ?: return error(400, "INVALID_ARGUMENT", "请求体不是合法 JSON 对象")
        val next = buildPen(obj, r.pens.value, old) ?: return invalid(obj)
        runBlocking { r.upsert(next) }
        changed(ctx)
        return ok(JSONObject().apply {
            put("id", next.id)
            put("version", r.version)
        })
    }

    private fun deletePen(ctx: Context, r: PenRepository, id: String): Resp {
        if (r.pens.value.none { it.id == id }) return error(404, "NOT_FOUND", "记录不存在")
        runBlocking { r.delete(id) }
        changed(ctx)
        return ok(JSONObject().apply {
            put("id", id)
            put("deleted", true)
            put("version", r.version)
        })
    }

    private fun bulk(ctx: Context, r: PenRepository, body: String): Resp {
        val root = parseObject(body) ?: return error(400, "INVALID_ARGUMENT", "请求体不是合法 JSON 对象")
        val items = root.optJSONArray("items")
            ?: return error(400, "INVALID_ARGUMENT", "缺少 items 数组")
        if (items.length() == 0) return error(400, "INVALID_ARGUMENT", "items 不能为空")

        var created = 0
        var failed = 0
        val errors = JSONArray()
        val working = r.pens.value.toMutableList()

        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i)
            val pen = o?.let { buildPen(it, working, null) }
            if (pen == null) {
                failed++
                errors.put(JSONObject().apply {
                    put("index", i)
                    put("message", if (o == null) "不是 JSON 对象" else checkMessage(o))
                })
                continue
            }
            runBlocking { r.upsert(pen) }
            working.removeAll { it.id == pen.id }
            working.add(pen)
            created++
        }
        if (created > 0) changed(ctx)
        return ok(JSONObject().apply {
            put("created", created)
            put("failed", failed)
            put("errors", errors)
            put("version", r.version)
        })
    }

    private fun doSync(ctx: Context): Resp {
        val s = sync ?: return error(500, "INTERNAL", "同步模块未初始化")
        val outcome = runBlocking { s.syncOnce() }
        val st = s.state.value
        return ok(JSONObject().apply {
            put("state", if (outcome.ok) "ok" else "error")
            put("message", outcome.message)
            put("pulled", outcome.downloadedPhotos)
            put("pushed", outcome.uploadedPhotos)
            put("version", repo?.version ?: 0L)
            put("count", outcome.count)
            put("serverUrl", st.serverUrl)
        })
    }

    private fun photo(ctx: Context, r: PenRepository, rawName: String): Resp {
        val name = decode(rawName)
        if (name.contains("..") || name.contains('/') || name.contains('\\')) {
            return error(400, "INVALID_ARGUMENT", "非法文件名")
        }
        val file = r.photoFile(name)
        if (!file.exists()) return error(404, "NOT_FOUND", "照片不存在")
        return Resp(200, file.readBytes(), "image/jpeg")
    }

    // ---------------- 数据转换与校验 ----------------

    private fun penJson(p: Pen): JSONObject = p.toJson().apply {
        // 对外保留合并后的 ink 字段，兼容既有 Agent / 小爱调用
        put("ink", p.inkName)
        put("priceCents", p.priceCents)
    }

    /**
     * 从请求体构造 Pen。
     * @param old 为 null 表示新建；否则只覆盖请求体里出现的字段。
     * @return 校验失败返回 null，原因见 [checkMessage]
     */
    private fun buildPen(o: JSONObject, existing: List<Pen>, old: Pen?): Pen? {
        if (old == null) {
            val brand = optStr(o, "brand").orEmpty().trim()
            val model = optStr(o, "model").orEmpty().trim()
            if (brand.isEmpty() && model.isEmpty()) return null
        }

        if (o.has("status")) {
            val s = optStr(o, "status").orEmpty()
            if (s.isNotBlank() && s !in ALLOWED_STATUS) return null
        }
        if (o.has("date")) {
            val d = optStr(o, "date").orEmpty()
            if (d.isNotBlank() && !validDate(d)) return null
        }

        if (old == null) {
            val mat = optStr(o, "nibMat").orEmpty().trim()
            val inkParts = readInk(o)
            return Pen(
                id = optStr(o, "id")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: UUID.randomUUID().toString(),
                brand = optStr(o, "brand").orEmpty().trim(),
                model = optStr(o, "model").orEmpty().trim(),
                nib = optStr(o, "nib").orEmpty(),
                nibMat = mat,
                nibCat = optStr(o, "nibCat").orEmpty().ifBlank { NibRules.catOf(mat) },
                inkBrand = inkParts.first,
                inkModel = inkParts.second,
                inkColor = optStr(o, "inkColor").orEmpty(),
                status = optStr(o, "status").orEmpty().ifBlank { "使用中" },
                date = optStr(o, "date").orEmpty(),
                price = priceText(o),
                feel = optStr(o, "feel").orEmpty(),
                note = optStr(o, "note").orEmpty(),
                photo = optStr(o, "photo").orEmpty().ifBlank { null },
                favorite = optBool(o, "favorite") ?: false
            )
        }

        var next: Pen = old
        optStr(o, "brand")?.let { next = next.copy(brand = it.trim()) }
        optStr(o, "model")?.let { next = next.copy(model = it.trim()) }
        optStr(o, "nib")?.let { next = next.copy(nib = it) }
        if (o.has("nibMat")) {
            val mat = optStr(o, "nibMat").orEmpty().trim()
            val cat = optStr(o, "nibCat")?.takeIf { it.isNotBlank() } ?: NibRules.catOf(mat)
            next = next.copy(nibMat = mat, nibCat = cat)
        } else {
            optStr(o, "nibCat")?.takeIf { it.isNotBlank() }?.let { next = next.copy(nibCat = it) }
        }
        if (o.has("inkBrand") || o.has("inkModel") || o.has("ink")) {
            val parts = readInk(o)
            next = next.copy(inkBrand = parts.first, inkModel = parts.second)
        }
        optStr(o, "inkColor")?.let { next = next.copy(inkColor = it) }
        optStr(o, "status")?.takeIf { it.isNotBlank() }?.let { next = next.copy(status = it) }
        optStr(o, "date")?.let { next = next.copy(date = it) }
        if (o.has("price")) next = next.copy(price = priceText(o))
        optStr(o, "feel")?.let { next = next.copy(feel = it) }
        optStr(o, "note")?.let { next = next.copy(note = it) }
        if (o.has("photo")) {
            next = next.copy(photo = optStr(o, "photo").orEmpty().ifBlank { null })
        }
        optBool(o, "favorite")?.let { next = next.copy(favorite = it) }

        if (next.brand.isBlank() && next.model.isBlank()) return null
        return next
    }

    /** 读取墨水：优先三个新字段，退回归并为单个 ink 字符串 */
    private fun readInk(o: JSONObject): Pair<String, String> {
        if (o.has("inkBrand") || o.has("inkModel")) {
            return optStr(o, "inkBrand").orEmpty().trim() to optStr(o, "inkModel").orEmpty().trim()
        }
        return InkRules.split(optStr(o, "ink").orEmpty())
    }

    /** 说明 buildPen 为 null 的具体原因 */
    private fun checkMessage(o: JSONObject): String {
        val brand = optStr(o, "brand").orEmpty().trim()
        val model = optStr(o, "model").orEmpty().trim()
        if (brand.isEmpty() && model.isEmpty()) return "品牌与型号至少填一个"
        if (o.has("status")) {
            val s = optStr(o, "status").orEmpty()
            if (s.isNotBlank() && s !in ALLOWED_STATUS) return "status 不是合法值：$s"
        }
        if (o.has("date")) {
            val d = optStr(o, "date").orEmpty()
            if (d.isNotBlank() && !validDate(d)) return "date 需为 YYYY-MM-DD：$d"
        }
        return "参数不合法"
    }

    private fun invalid(o: JSONObject): Resp =
        error(400, "INVALID_ARGUMENT", checkMessage(o))

    private fun validDate(text: String): Boolean {
        if (!DATE_RE.matches(text)) return false
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply { isLenient = false }
        return runCatching { fmt.parse(text) }.getOrNull() != null
    }

    private fun priceText(o: JSONObject): String {
        if (!o.has("price") || o.isNull("price")) return ""
        return when (val v = o.opt("price")) {
            is Number -> String.format(Locale.CHINA, "¥%.2f", v.toDouble())
            else -> v?.toString().orEmpty()
        }
    }

    private fun optStr(o: JSONObject, key: String): String? =
        if (o.has(key) && !o.isNull(key)) o.get(key).toString() else null

    private fun optBool(o: JSONObject, key: String): Boolean? {
        if (!o.has(key) || o.isNull(key)) return null
        return when (val v = o.opt(key)) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            else -> v?.toString()?.let { it == "1" || it.equals("true", true) }
        }
    }

    // ---------------- HTTP 工具 ----------------

    private fun ok(data: JSONObject): Resp = Resp(200, JSONObject().apply {
        put("ok", true)
        put("data", data)
    }.toString().toByteArray(Charsets.UTF_8))

    private fun error(code: Int, name: String, message: String): Resp =
        Resp(code, JSONObject().apply {
            put("ok", false)
            put("error", JSONObject().apply {
                put("code", name)
                put("message", message)
            })
        }.toString().toByteArray(Charsets.UTF_8))

    private fun methodNotAllowed(): Resp = error(405, "METHOD_NOT_ALLOWED", "不支持的请求方法")

    private fun parseObject(body: String): JSONObject? = runCatching { JSONObject(body) }.getOrNull()

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = HashMap<String, String>()
        query.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val k = decode(pair.substringBefore('='))
            val v = decode(pair.substringAfter('=', ""))
            map[k] = v
        }
        return map
    }

    private fun decode(text: String): String =
        runCatching { URLDecoder.decode(text, "UTF-8") }.getOrDefault(text)

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    private fun readBody(input: InputStream, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val buf = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(buf, read, length - read)
            if (n <= 0) break
            read += n
        }
        return if (read == length) buf else buf.copyOf(read)
    }

    private fun send(output: OutputStream, resp: Resp) {
        val head = "HTTP/1.1 ${resp.code} ${reason(resp.code)}\r\n" +
            "Content-Type: ${resp.contentType}\r\n" +
            "Content-Length: ${resp.body.size}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray(Charsets.UTF_8))
        output.write(resp.body)
        output.flush()
    }

    private fun reason(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        413 -> "Payload Too Large"
        500 -> "Internal Server Error"
        else -> "OK"
    }

    /** 写入后刷新 UI 观察者并触发防抖同步 */
    private fun changed(ctx: Context, debounce: Boolean = true) {
        runCatching {
            ctx.contentResolver.notifyChange(
                Uri.parse("content://com.zhangxi.mypens.provider/pens"), null
            )
        }
        if (debounce) sync?.scheduleSync()
    }
}
