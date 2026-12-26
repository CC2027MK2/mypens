package com.zhangxi.mypens.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.util.UUID

/** 同步失败的原因分类，供 UI 给出对应的排查建议 */
enum class SyncErrorKind {
    NONE,          // 没有错误
    NO_ADDRESS,    // 还没填电脑地址
    BAD_ADDRESS,   // 地址格式错误
    TIMEOUT,       // 连接超时：电脑可能不在线 / 跨网段
    REFUSED,       // 端口拒绝：服务可能没启动
    DNS,           // 域名解析失败
    HTTP_ERROR,    // 服务返回非 200
    OTHER          // 其它网络异常
}

data class SyncState(
    val serverUrl: String = "",
    val auto: Boolean = true,
    val running: Boolean = false,
    val lastSyncAt: Long = 0L,
    val message: String = "",
    val serverCount: Int = -1,
    val ok: Boolean = true,
    val errorKind: SyncErrorKind = SyncErrorKind.NONE,
    /** 自动重试的截止时间戳（毫秒）；0 表示没有排队中的重试 */
    val retryAt: Long = 0L,
    /** 离线期间积累的待推送改动条数 */
    val pendingCount: Int = 0
)

/** 一次同步的结果，供本机 HTTP 接口回显 */
data class SyncOutcome(
    val ok: Boolean,
    val message: String,
    val downloadedPhotos: Int = 0,
    val uploadedPhotos: Int = 0,
    val version: Long = 0L,
    val count: Int = 0
)

/**
 * 局域网同步：把本机整库（含删除墓碑）发给电脑上的同步服务，
 * 服务端逐条按 updatedAt 合并后返回权威版本，本地再补齐缺少的照片。
 */
class SyncManager private constructor(
    private val context: Context,
    private val repo: PenRepository
) {

    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        SyncState(
            serverUrl = prefs.getString("serverUrl", "") ?: "",
            auto = prefs.getBoolean("auto", true),
            lastSyncAt = prefs.getLong("lastSyncAt", 0L)
        )
    )
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var debounceJob: Job? = null

    /** 写操作后延迟合并触发一次同步；UI、Provider、本机 HTTP 接口共用同一防抖。
     *  离线期间的改动靠 pendingCount 计数提示，恢复连接后由重试/自动循环推送 */
    fun scheduleSync(delayMs: Long = 2500) {
        _state.update { it.copy(pendingCount = it.pendingCount + 1) }
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(delayMs)
            val st = _state.value
            if (st.auto && st.serverUrl.isNotBlank() && !st.running) syncOnce()
        }
    }

    fun setServer(raw: String) {
        val url = normalizeUrl(raw)
        prefs.edit().putString("serverUrl", url).apply()
        _state.update { it.copy(serverUrl = url) }
    }

    fun setAuto(enabled: Boolean) {
        prefs.edit().putBoolean("auto", enabled).apply()
        _state.update { it.copy(auto = enabled) }
    }

    private fun deviceId(): String =
        prefs.getString("deviceId", null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString("deviceId", it).apply() }

    private val deviceName: String
        get() = prefs.getString("deviceName", null)
            ?: Build.MODEL.also { prefs.edit().putString("deviceName", it).apply() }

    /** 没写端口时补默认 8765 */
    private fun normalizeUrl(raw: String): String {
        var s = raw.trim()
        if (s.isEmpty()) return ""
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
        s = s.trimEnd('/')
        val afterScheme = s.substringAfter("://")
        val hostPart = afterScheme.substringBefore('/')
        if (!hostPart.contains(':')) s += ":$DEFAULT_PORT"
        return s
    }

    suspend fun syncNow(): String = syncOnce().message

    /** 手动触发一次局域网发现，找到后直接替换同步地址 */
    suspend fun autoDiscover(): ServerDiscovery.Found? = withContext(Dispatchers.IO) {
        // 同网段先试 UDP，最快
        ServerDiscovery.discover()?.let {
            setServer(it.url)
            return@withContext it
        }
        // 跨网段只能靠电脑的 BLE 广播
        val ble = BleDiscovery.discover(context, timeoutMs = 6000, expectDeviceId = pairedDeviceId())
        if (ble != null) {
            setServer(ble.url)
            return@withContext ServerDiscovery.Found(ble.url, "电脑", -1)
        }
        null
    }

    /** 只用 BLE 广播发现（跨网段场景） */
    suspend fun discoverViaBle(): String = withContext(Dispatchers.IO) {
        if (!BleDiscovery.supported(context)) return@withContext "这台手机不支持蓝牙 LE 或蓝牙未开启"
        if (!BleDiscovery.hasPermission(context)) return@withContext "缺少蓝牙扫描权限，请在系统设置里允许"
        val found = BleDiscovery.discover(context, timeoutMs = 8000, expectDeviceId = pairedDeviceId())
            ?: return@withContext "没扫到电脑的蓝牙广播，请确认电脑端服务在运行、蓝牙已打开"
        setServer(found.url)
        "已通过蓝牙找到电脑：${found.url}"
    }

    /** 标签里写过的电脑设备 ID，用于只接受同一台电脑的 BLE 广播 */
    fun pairedDeviceId(): String? = prefs.getString("deviceIdPaired", null)

    fun setPairedDeviceId(id: String) {
        prefs.edit().putString("deviceIdPaired", id).apply()
    }

    /** 读电脑 /api/info，拿到它的设备 ID（写 NFC 标签要用） */
    suspend fun fetchServerDeviceId(): String? = withContext(Dispatchers.IO) {
        val url = _state.value.serverUrl
        if (url.isBlank()) return@withContext null
        runCatching {
            val conn = open("$url/api/info", "GET")
            try {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(text).optString("deviceId").takeIf { it.length == 16 }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /** 碰 NFC 标签：记下电脑设备 ID，并立刻尝试一次发现 + 同步 */
    suspend fun onNfcTag(deviceIdFromTag: String?): String = withContext(Dispatchers.IO) {
        if (!deviceIdFromTag.isNullOrBlank()) setPairedDeviceId(deviceIdFromTag)
        val url = ServerDiscovery.discover()?.url
            ?: BleDiscovery.discover(context, timeoutMs = 6000, expectDeviceId = pairedDeviceId())?.url
        if (url != null) {
            setServer(url)
            return@withContext syncOnce().message
        }
        "已识别标签，但没找到电脑，请确认电脑端服务在运行"
    }

    suspend fun syncOnce(): SyncOutcome = withContext(Dispatchers.IO) {
        val url = _state.value.serverUrl
        if (url.isBlank()) return@withContext finish(
            "还没有设置电脑地址", ok = false, count = _state.value.serverCount,
            kind = SyncErrorKind.NO_ADDRESS
        )
        if (_state.value.running) return@withContext SyncOutcome(
            ok = false, message = "正在同步中…", count = _state.value.serverCount
        )

        _state.update { it.copy(running = true, retryAt = 0L) }
        try {
            try {
                performSync(url)
            } catch (e: Exception) {
                // 电脑换了 IP：先试同网段 UDP，再试跨网段 BLE，找到新地址就重试
                val found = if (isIpv4Host(url)) ServerDiscovery.discover() else null
                val bleFound = if (found == null) {
                    BleDiscovery.discover(context, timeoutMs = 6000, expectDeviceId = pairedDeviceId())
                        ?.let { ServerDiscovery.Found(it.url, "电脑", -1) }
                } else null
                val alt = found ?: bleFound
                if (alt != null && alt.url != url) {
                    setServer(alt.url)
                    performSync(alt.url)
                } else {
                    throw e
                }
            }
        } catch (e: Exception) {
            val kind = classify(e)
            finish(
                "同步失败：" + describe(e, kind),
                ok = false,
                count = _state.value.serverCount,
                kind = kind
            )
        } finally {
            _state.update { it.copy(running = false) }
        }
    }

    /** 按异常类型把失败归类，供 UI 给出排查建议 */
    private fun classify(e: Exception): SyncErrorKind = when {
        e is MalformedURLException || e.message?.contains("illegal", true) == true ->
            SyncErrorKind.BAD_ADDRESS
        e is UnknownHostException -> SyncErrorKind.DNS
        e is SocketTimeoutException -> SyncErrorKind.TIMEOUT
        e is ConnectException -> SyncErrorKind.REFUSED
        e is IllegalStateException && e.message?.startsWith("服务器返回") == true ->
            SyncErrorKind.HTTP_ERROR
        else -> SyncErrorKind.OTHER
    }

    /** 失败说明：把底层异常翻成用户能懂的话 */
    private fun describe(e: Exception, kind: SyncErrorKind): String = when (kind) {
        SyncErrorKind.NO_ADDRESS -> "还没有设置电脑地址"
        SyncErrorKind.BAD_ADDRESS -> "电脑地址格式不对，检查一下 IP 和端口"
        SyncErrorKind.DNS -> "找不到这个主机名，检查地址拼写"
        SyncErrorKind.TIMEOUT -> "连接超时，电脑可能不在线或不在同一网络"
        SyncErrorKind.REFUSED -> "端口拒绝连接，电脑端同步服务可能没启动"
        SyncErrorKind.HTTP_ERROR -> e.message ?: "服务返回异常"
        else -> e.message ?: "网络异常"
    }

    /** 各类失败对应的排查建议文案 */
    fun advice(kind: SyncErrorKind): String = when (kind) {
        SyncErrorKind.NO_ADDRESS -> "在上方填入电脑地址，或点「自动发现电脑」"
        SyncErrorKind.BAD_ADDRESS -> "地址形如 192.168.1.10:18765，端口默认 18765"
        SyncErrorKind.DNS -> "暂不支持域名，请直接填电脑的局域网 IP"
        SyncErrorKind.TIMEOUT ->
            "检查：① 电脑开机且已打开同步服务 ② 手机与电脑连的是同一个 Wi-Fi（跨网段时试试「蓝牙发现电脑」）"
        SyncErrorKind.REFUSED ->
            "电脑端服务可能没启动：看右下角托盘图标是否为绿色，或点「重启服务」"
        SyncErrorKind.HTTP_ERROR -> "电脑端返回错误，查看电脑端 sync.log"
        else -> "稍后重试，或检查手机网络后点「立即同步」"
    }

    /** 失败后的自动重试安排：先 30 秒，连续失败再翻倍，最多 5 分钟 */
    private fun scheduleRetry() {
        val st = _state.value
        if (!st.auto || st.serverUrl.isBlank()) return
        retryCount = (retryCount + 1).coerceAtMost(10)
        val backoff = listOf(30_000L, 60_000L, 120_000L, 300_000L)
            .getOrElse(minOf(retryCount - 1, 3)) { 300_000L }
        retryJob?.cancel()
        retryJob = scope.launch {
            _state.update { it.copy(retryAt = System.currentTimeMillis() + backoff) }
            delay(backoff)
            _state.update { it.copy(retryAt = 0L) }
            if (_state.value.auto && _state.value.serverUrl.isNotBlank() && !_state.value.running) {
                syncOnce()
            }
        }
    }

    private var retryJob: Job? = null
    private var retryCount = 0

    private suspend fun performSync(url: String): SyncOutcome {
        val local = repo.recordsSnapshot()
        val payload = JSONObject().apply {
            put("deviceId", deviceId())
            put("deviceName", deviceName)
            put("records", JSONArray().also { arr -> local.forEach { arr.put(it.toJson()) } })
            put("inks", JSONArray().also { arr -> repo.inkSnapshot().forEach { arr.put(it.toJson()) } })
            put("nibs", JSONArray().also { arr -> repo.nibSnapshot().forEach { arr.put(it.toJson()) } })
        }
        val resp = postJson("$url/api/sync", payload.toString())
        val version = resp.optLong("version", 0L)
        val recordsArr = resp.optJSONArray("records") ?: JSONArray()
        val missingDateFields = mutableMapOf<String, Set<String>>()
        val merged = (0 until recordsArr.length()).map { index ->
            val record = recordsArr.getJSONObject(index)
            val pen = Pen.fromJson(record)
            val missing = setOf("inkedDate", "manufactureDate", "inkCount", "nibArchiveId").filterNot(record::has).toSet()
            if (missing.isNotEmpty()) missingDateFields[pen.id] = missing
            pen
        }
        repo.applyRemote(merged, version, missingDateFields)

        // 只有服务端明确返回 inks 时才合并，旧服务端不会清空本地收藏
        resp.optJSONArray("inks")?.let { arr ->
            val missingInkFields = mutableMapOf<String, Set<String>>()
            val list = (0 until arr.length()).map { index ->
                val record = arr.getJSONObject(index)
                val ink = Ink.fromJson(record)
                val missing = setOf("capacity", "purchases").filterNot(record::has).toSet()
                if (missing.isNotEmpty()) missingInkFields[ink.id] = missing
                ink
            }
            repo.applyRemoteInks(list, missingInkFields)
        }

        // 只有服务端明确返回 nibs（新版电脑端）时才合并，旧服务端不会清空本地笔尖档案
        resp.optJSONArray("nibs")?.let { arr ->
            val missingNibFields = mutableMapOf<String, Set<String>>()
            val list = (0 until arr.length()).map { index ->
                val record = arr.getJSONObject(index)
                val nib = GoldNib.fromJson(record)
                val missing = setOf("name", "karat", "size", "feel", "photo").filterNot(record::has).toSet()
                if (missing.isNotEmpty()) missingNibFields[nib.id] = missing
                nib
            }
            repo.applyRemoteNibs(list, missingNibFields)
        }

        val serverPhotos = resp.optJSONArray("photos")?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        } ?: emptySet()

        var downloaded = 0
        var uploaded = 0

        repo.photoNamesInUse().forEach { name ->
            val file = repo.photoFile(name)
            if (!file.exists() && name in serverPhotos) {
                if (download("$url/api/photo/$name", file)) downloaded++
            }
        }
        repo.photoNamesInUse().forEach { name ->
            val file = repo.photoFile(name)
            if (file.exists() && name !in serverPhotos) {
                if (upload("$url/api/photo/$name", file)) uploaded++
            }
        }
        repo.cleanupUnusedPhotos()

        val count = repo.pens.value.size
        val tail = buildString {
            if (downloaded > 0) append("，下载照片 $downloaded 张")
            if (uploaded > 0) append("，上传照片 $uploaded 张")
        }
        val outcome = finish("已同步 · 共 $count 支$tail", ok = true, count = count)
        return outcome.copy(
            downloadedPhotos = downloaded,
            uploadedPhotos = uploaded,
            version = repo.version
        )
    }

    private fun isIpv4Host(url: String): Boolean {
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
        return Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(host)
    }

    private fun finish(
        msg: String,
        ok: Boolean,
        count: Int,
        kind: SyncErrorKind = SyncErrorKind.NONE
    ): SyncOutcome {
        val ts = if (ok) System.currentTimeMillis() else _state.value.lastSyncAt
        if (ok) {
            prefs.edit().putLong("lastSyncAt", ts).apply()
            retryCount = 0
        }
        _state.update {
            it.copy(
                message = msg,
                ok = ok,
                serverCount = count,
                lastSyncAt = ts,
                errorKind = kind
            )
        }
        // 失败后安排自动重试；成功则清掉队列里的重试
        if (ok) {
            retryJob?.cancel()
            _state.update { it.copy(retryAt = 0L, pendingCount = 0) }
        } else {
            scheduleRetry()
        }
        return SyncOutcome(ok = ok, message = msg, count = count)
    }

    private fun open(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 4000
            readTimeout = 20000
            useCaches = false
        }

    private fun postJson(url: String, body: String): JSONObject {
        val conn = open(url, "POST")
        return try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("服务器返回 $code")
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun download(url: String, dest: File): Boolean {
        val conn = open(url, "GET")
        return try {
            if (conn.responseCode !in 200..299) return false
            val tmp = File(dest.parentFile, dest.name + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
            true
        } catch (e: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }

    private fun upload(url: String, file: File): Boolean {
        val conn = open(url, "PUT")
        return try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "image/jpeg")
            conn.setFixedLengthStreamingMode(file.length())
            conn.outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
            conn.responseCode in 200..299
        } catch (e: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val DEFAULT_PORT = 18765

        @Volatile
        private var instance: SyncManager? = null

        fun get(context: Context, repo: PenRepository): SyncManager =
            instance ?: synchronized(this) {
                instance ?: SyncManager(context.applicationContext, repo)
                    .also { instance = it }
            }
    }
}
