package com.zhangxi.mypens.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 数据仓库：数据存 filesDir 下的 pens.json，照片存 filesDir 下的 photos 目录。
 * pens.json 里同时保存整库版本号与删除墓碑，供多端同步比较新旧。
 * 进程内单例，UI 与 ContentProvider 共用同一份状态。
 */
class PenRepository private constructor(private val context: Context) {

    private val stateFile = File(context.filesDir, "pens.json")
    private val inkFile = File(context.filesDir, "inks.json")
    private val nibFile = File(context.filesDir, "nibs.json")
    private val backupFile = File(context.filesDir, "pens.preimport.json")
    private val historyFile = File(context.filesDir, "history.json")
    private val photoDir = File(context.filesDir, "photos").apply { mkdirs() }

    private val _pens = MutableStateFlow<List<Pen>>(emptyList())
    val pens: StateFlow<List<Pen>> = _pens.asStateFlow()

    /** 独立的墨水收藏 */
    private val _inks = MutableStateFlow<List<Ink>>(emptyList())
    val inks: StateFlow<List<Ink>> = _inks.asStateFlow()

    /** 金尖档案：每枚金尖单独一条（金量 / 粗细 / 写感 / 照片） */
    private val _nibs = MutableStateFlow<List<GoldNib>>(emptyList())
    val nibs: StateFlow<List<GoldNib>> = _nibs.asStateFlow()

    /** 每条记录的变更历史：id → 最近的 PenChange（新的在后） */
    private val history = HashMap<String, MutableList<PenChange>>()

    /** 已删除记录的墓碑：不展示，但参与同步，保证别的设备也能删掉 */
    private val tombstones = mutableListOf<Pen>()

    /** 已删除墨水的墓碑 */
    private val inkTombstones = mutableListOf<Ink>()

    /** 已删除金尖档案的墓碑 */
    private val nibTombstones = mutableListOf<GoldNib>()

    private var _version = 0L

    @Volatile
    private var loaded = false
    private val loadMutex = kotlinx.coroutines.sync.Mutex()

    /** 写锁：UI、ContentProvider、本机 HTTP 接口共用，避免并发写入互相覆盖 */
    private val writeMutex = Mutex()

    /** 整库版本号，越大越新 */
    val version: Long get() = _version

    /** 删除墓碑数量，供 /meta 展示 */
    val deletedCount: Int get() = tombstones.size

    /** 首次访问时加载；UI 与 Provider 都走这里，避免重复读盘 */
    suspend fun ensureLoaded() {
        if (loaded) return
        loadMutex.withLock {
            if (!loaded) load()
        }
    }

    fun photoFile(name: String): File = File(photoDir, name)

    fun localPhotoFiles(): List<File> = photoDir.listFiles()?.toList() ?: emptyList()

    /** 当前展示记录用到的照片名（含墨水收藏、金尖档案，避免同步/清理时误删） */
    fun photoNamesInUse(): Set<String> =
        (_pens.value.mapNotNull { it.photo } + _inks.value.mapNotNull { it.photo } +
            _nibs.value.mapNotNull { it.photo }).toSet()

    /** 同步快照：展示记录 + 删除墓碑 */
    fun recordsSnapshot(): List<Pen> = _pens.value + tombstones

    /** 墨水同步快照：收藏 + 删除墓碑 */
    fun inkSnapshot(): List<Ink> = _inks.value + inkTombstones

    /** 笔尖档案同步快照：档案 + 删除墓碑 */
    fun nibSnapshot(): List<GoldNib> = _nibs.value + nibTombstones

    private fun newPhotoFile(): File =
        File(photoDir, UUID.randomUUID().toString().substring(0, 12) + ".jpg")

    private fun now(): Long = System.currentTimeMillis()

    private fun bumpVersion() {
        _version = max(now(), _version + 1)
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        val parsed = if (stateFile.exists()) runCatching {
            parseState(stateFile.readText())
        }.getOrNull() else null

        if (parsed != null) {
            _version = parsed.version
            tombstones.clear()
            tombstones.addAll(parsed.tombstones)
            _pens.value = normalize(parsed.records)
            loadHistory()
            loadInks()
            loadNibs()
            saveNow()
            loaded = true
            return@withContext
        }

        // 首次启动：空库，由用户手动添加或从电脑端同步获得记录
        _pens.value = emptyList()
        _version = 0L
        loadHistory()
        loadInks()
        loadNibs()
        saveNow()
        loaded = true
    }

    private data class ParsedState(
        val version: Long,
        val records: List<Pen>,
        val tombstones: List<Pen>
    )

    /** 兼容旧格式（纯数组）与新格式（version + records + tombstones） */
    private fun parseState(text: String): ParsedState {
        if (text.trimStart().startsWith("[")) {
            val arr = JSONArray(text)
            return ParsedState(0L, readArray(arr), emptyList())
        }
        val root = JSONObject(text)
        return ParsedState(
            version = root.optLong("version", 0L),
            records = readArray(root.optJSONArray("records") ?: JSONArray()),
            tombstones = readArray(root.optJSONArray("tombstones") ?: JSONArray())
        )
    }

    private fun readArray(arr: JSONArray): List<Pen> =
        (0 until arr.length()).map { Pen.fromJson(arr.getJSONObject(it)) }

    /** 与网页版 normalizePens 一致：清掉笔尖材质多余空格，补齐大类 */
    private fun normalize(list: List<Pen>): List<Pen> = list.map { p ->
        val mat = p.nibMat.replace(Regex("""[\s\u3000]+"""), "")
        val cat = p.nibCat.ifBlank { NibRules.catOf(mat) }
        if (mat == p.nibMat && cat == p.nibCat) p else p.copy(nibMat = mat, nibCat = cat)
    }

    suspend fun persist() = withContext(Dispatchers.IO) { saveNow() }

    // ---------------- 变更历史 ----------------

    /** 每条记录保留的变更条数上限 */
    private val historyLimit: Int get() = HISTORY_PER_PEN

    private fun loadHistory() {
        history.clear()
        if (!historyFile.exists()) return
        runCatching {
            val root = JSONObject(historyFile.readText())
            root.keys().forEach { id ->
                val arr = root.optJSONArray(id) ?: return@forEach
                val list = PenChange.listFromJson(arr).toMutableList()
                if (list.isNotEmpty()) history[id] = list
            }
        }
    }

    private fun saveHistory() {
        val root = JSONObject()
        history.forEach { (id, list) ->
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            root.put(id, arr)
        }
        val tmp = File(context.filesDir, "history.json.tmp")
        runCatching {
            tmp.writeText(root.toString())
            if (historyFile.exists()) historyFile.delete()
            tmp.renameTo(historyFile)
        }
    }

    /** 某条记录的历史，最新在前 */
    fun historyOf(id: String): List<PenChange> =
        history[id]?.asReversed()?.toList() ?: emptyList()

    /** 把一批变更写入历史，超过上限时丢最旧的 */
    private fun recordChanges(id: String, changes: List<PenChange>) {
        if (changes.isEmpty()) return
        val list = history.getOrPut(id) { mutableListOf() }
        list.addAll(changes)
        while (list.size > historyLimit) list.removeAt(0)
    }

    /**
     * 撤销某条记录最近一次「可撤销」的字段变更。
     * 撤销本身也写一条 source=undo 的历史，保证可再撤销。
     * @return 撤销后的记录；没有可撤销内容时返回 null
     */
    suspend fun undoLastChange(id: String): Pen? = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val changes = history[id] ?: return@withLock null
            if (changes.isEmpty()) return@withLock null
            val current = _pens.value.firstOrNull { it.id == id } ?: return@withLock null

            // 从后往前找一组「同一时刻」的变更，整体回滚
            val lastAt = changes.last().at
            val group = changes.filter { it.at == lastAt }
            var restored = current
            group.forEach { c ->
                restored = applyField(restored, c.field, c.before)
            }
            if (restored == current) return@withLock null

            val stamp = now()
            val revertLogs = group.map { c ->
                PenChange(stamp, c.field, c.after, c.before, PenChange.SOURCE_UNDO)
            }
            changes.removeAll { it.at == lastAt }
            recordChanges(id, revertLogs)

            val stamped = restored.copy(updatedAt = stamp)
            val list = _pens.value.toMutableList()
            val index = list.indexOfFirst { it.id == id }
            if (index >= 0) list[index] = stamped
            _pens.value = list
            bumpVersion()
            saveNow()
            saveHistory()
            stamped
        }
    }

    /** 按字段名把值写回记录 */
    private fun applyField(p: Pen, field: String, value: String): Pen = when (field) {
        "price" -> p.copy(price = value)
        "nibMat" -> p.copy(nibMat = value)
        "nibCat" -> p.copy(nibCat = value)
        "inkBrand" -> p.copy(inkBrand = value)
        "inkModel" -> p.copy(inkModel = value)
        "inkColor" -> p.copy(inkColor = value)
        "feel" -> p.copy(feel = value)
        "note" -> p.copy(note = value)
        "status" -> p.copy(status = value)
        "inkCount" -> p.copy(inkCount = value.toIntOrNull()?.coerceAtLeast(0) ?: p.inkCount)
        "inkedDate" -> p.copy(inkedDate = value)
        else -> p
    }

    private fun saveNow() {
        val root = JSONObject()
        val arr = JSONArray()
        _pens.value.forEach { arr.put(it.toJson()) }
        val tombs = JSONArray()
        tombstones.forEach { tombs.put(it.toJson()) }
        root.put("version", _version)
        root.put("records", arr)
        root.put("tombstones", tombs)
        root.put("updatedAt", now())

        val tmp = File(context.filesDir, "pens.json.tmp")
        tmp.writeText(root.toString())
        if (stateFile.exists()) stateFile.delete()
        tmp.renameTo(stateFile)
    }

    // ---------------- 墨水收藏 ----------------

    private fun loadInks() {
        _inks.value = emptyList()
        inkTombstones.clear()

        if (inkFile.exists()) {
            val parsed = runCatching {
                val root = JSONObject(inkFile.readText())
                val arr = root.optJSONArray("inks") ?: JSONArray()
                val tombs = root.optJSONArray("tombstones") ?: JSONArray()
                (0 until arr.length()).map { Ink.fromJson(arr.getJSONObject(it)) } to
                    (0 until tombs.length()).map { Ink.fromJson(tombs.getJSONObject(it)) }
            }.getOrNull()
            if (parsed != null) {
                _inks.value = parsed.first
                inkTombstones.addAll(parsed.second)
                return
            }
        }

        // 首次升级：把已有钢笔里用过的墨水并入收藏。
        // id 按内容生成，两台手机各自升级后也能对上同一条。
        val map = LinkedHashMap<String, Ink>()
        _pens.value.forEach { p ->
            val brand = p.inkBrand.trim()
            if (brand.isBlank() || brand == InkRules.NO_INK) return@forEach
            val model = p.inkModel.trim()
            val color = p.inkColor.trim().takeUnless { it == InkRules.NO_COLOR }.orEmpty()
            val id = Ink.stableId(brand, model, color)
            map.getOrPut(id) {
                Ink(id = id, brand = brand, model = model, color = color, updatedAt = INK_MIGRATION_STAMP)
            }
        }
        _inks.value = map.values.toList()
        saveInksNow()
    }

    private fun saveInksNow() {
        val root = JSONObject()
        val arr = JSONArray()
        _inks.value.forEach { arr.put(it.toJson()) }
        val tombs = JSONArray()
        inkTombstones.forEach { tombs.put(it.toJson()) }
        root.put("inks", arr)
        root.put("tombstones", tombs)
        root.put("updatedAt", now())

        val tmp = File(context.filesDir, "inks.json.tmp")
        runCatching {
            tmp.writeText(root.toString())
            if (inkFile.exists()) inkFile.delete()
            tmp.renameTo(inkFile)
        }
    }

    suspend fun upsertInk(ink: Ink) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val stamp = now()
            val stamped = ink.copy(updatedAt = stamp, deleted = false)
            val list = _inks.value.toMutableList()
            val index = list.indexOfFirst { it.id == stamped.id }
            if (index >= 0) list[index] = stamped else list.add(stamped)
            inkTombstones.removeAll { it.id == stamped.id }
            _inks.value = list
            saveInksNow()
        }
    }

    suspend fun deleteInk(id: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val target = _inks.value.firstOrNull { it.id == id }
            _inks.value = _inks.value.filterNot { it.id == id }
            if (target != null) {
                inkTombstones.removeAll { it.id == id }
                inkTombstones.add(target.copy(updatedAt = now(), deleted = true))
                target.photo?.let { runCatching { File(photoDir, it).delete() } }
            }
            saveInksNow()
        }
    }

    /** 钢笔保存时顺带把用到的墨水补进收藏，避免收藏里缺条目 */
    private fun ensureInkExists(pen: Pen) {
        val brand = pen.inkBrand.trim()
        if (brand.isBlank() || brand == InkRules.NO_INK) return
        val model = pen.inkModel.trim()
        val color = pen.inkColor.trim().takeUnless { it == InkRules.NO_COLOR }.orEmpty()
        val key = Ink.contentKey(brand, model, color)
        if (_inks.value.any { Ink.contentKey(it.brand, it.model, it.color) == key }) return
        val id = Ink.stableId(brand, model, color)
        val list = _inks.value.toMutableList()
        list.add(Ink(id = id, brand = brand, model = model, color = color, updatedAt = now()))
        inkTombstones.removeAll { it.id == id }
        _inks.value = list
        saveInksNow()
    }

    /**
     * 应用服务器合并后的墨水收藏：按 id 与内容双重对齐，时间新的赢。
     * [missingFields] 记录远端原始 JSON 缺失的键（如旧客户端没有 capacity），
     * 缺失时沿用本地值，避免被旧版本覆盖清空。
     */
    suspend fun applyRemoteInks(
        remote: List<Ink>,
        missingFields: Map<String, Set<String>> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val localAll = (_inks.value + inkTombstones).associateBy { it.id }.toMutableMap()
            val byContent = localAll.values
                .associateBy { Ink.contentKey(it.brand, it.model, it.color) }
                .toMutableMap()
            var changed = false

            remote.filter { it.id.isNotBlank() }.forEach { r ->
                val hitId = if (localAll.containsKey(r.id)) r.id else {
                    byContent[Ink.contentKey(r.brand, r.model, r.color)]?.id
                }
                val cur = hitId?.let { localAll[it] }
                if (cur == null || r.updatedAt >= cur.updatedAt) {
                    val id = hitId ?: r.id
                    var accepted = r.copy(id = id)
                    val missing = missingFields[r.id].orEmpty()
                    if (cur != null) {
                        if ("capacity" in missing) accepted = accepted.copy(capacity = cur.capacity)
                        if ("purchases" in missing) {
                            accepted = accepted.copy(
                                date = cur.date,
                                price = cur.price,
                                purchases = cur.purchases
                            )
                        }
                    }
                    localAll[id] = accepted
                    byContent[Ink.contentKey(accepted.brand, accepted.model, accepted.color)] = accepted
                    if (accepted.deleted) {
                        accepted.photo?.let { runCatching { File(photoDir, it).delete() } }
                        cur?.photo?.takeIf { it != accepted.photo }
                            ?.let { runCatching { File(photoDir, it).delete() } }
                    }
                    changed = true
                }
            }

            if (changed) {
                _inks.value = localAll.values.filter { !it.deleted }
                inkTombstones.clear()
                inkTombstones.addAll(localAll.values.filter { it.deleted })
                saveInksNow()
            }
        }
    }

    /**
     * 合并电脑端返回的笔尖档案：逐条按 updatedAt 取新，规则与钢笔、墨水一致。
     * [missingFields] 记录远端原始 JSON 缺失的键，缺失时沿用本地值。
     */
    suspend fun applyRemoteNibs(
        remote: List<GoldNib>,
        missingFields: Map<String, Set<String>> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val localAll = (_nibs.value + nibTombstones).associateBy { it.id }.toMutableMap()
            val byContent = localAll.values
                .associateBy { nibContentKey(it) }
                .toMutableMap()
            var changed = false

            remote.filter { it.id.isNotBlank() }.forEach { r ->
                val hitId = if (localAll.containsKey(r.id)) r.id else {
                    byContent[nibContentKey(r)]?.id
                }
                val cur = hitId?.let { localAll[it] }
                if (cur == null || r.updatedAt >= cur.updatedAt) {
                    val id = hitId ?: r.id
                    var accepted = r.copy(id = id)
                    val missing = missingFields[r.id].orEmpty()
                    if (cur != null && missing.isNotEmpty()) {
                        accepted = accepted.copy(
                            name = if ("name" in missing) cur.name else accepted.name,
                            karat = if ("karat" in missing) cur.karat else accepted.karat,
                            size = if ("size" in missing) cur.size else accepted.size,
                            feel = if ("feel" in missing) cur.feel else accepted.feel,
                            photo = if ("photo" in missing) cur.photo else accepted.photo
                        )
                    }
                    localAll[id] = accepted
                    byContent[nibContentKey(accepted)] = accepted
                    if (accepted.deleted) {
                        accepted.photo?.let { runCatching { File(photoDir, it).delete() } }
                        cur?.photo?.takeIf { it != accepted.photo }
                            ?.let { runCatching { File(photoDir, it).delete() } }
                    }
                    changed = true
                }
            }

            if (changed) {
                _nibs.value = localAll.values.filter { !it.deleted }
                nibTombstones.clear()
                nibTombstones.addAll(localAll.values.filter { it.deleted })
                saveNibsNow()
            }
        }
    }

    /** 笔尖档案内容指纹：名称 + 金量 + 粗细（与电脑端 nib_key 一致） */
    private fun nibContentKey(g: GoldNib): String =
        listOf(g.name, g.karat, g.size).joinToString("|") { it.trim().lowercase() }

    // ---------------- 金尖档案 ----------------

    private fun loadNibs() {
        _nibs.value = emptyList()
        nibTombstones.clear()

        if (nibFile.exists()) {
            val parsed = runCatching {
                val root = JSONObject(nibFile.readText())
                val arr = root.optJSONArray("nibs") ?: JSONArray()
                val tombs = root.optJSONArray("tombstones") ?: JSONArray()
                (0 until arr.length()).map { GoldNib.fromJson(arr.getJSONObject(it)) } to
                    (0 until tombs.length()).map { GoldNib.fromJson(tombs.getJSONObject(it)) }
            }.getOrNull()
            if (parsed != null) {
                _nibs.value = parsed.first
                nibTombstones.addAll(parsed.second)
                relinkGoldPens()
                return
            }
        }

        // 首次升级：给已有金尖钢笔各建一份档案（按 品牌 + 金量 + 粗细 去重），
        // 并把老钢笔按 id 关联到对应档案上，之后编辑时可自动带入资料
        migrateGoldNibsFromPens()
        relinkGoldPens()
    }

    /** 金尖钢笔还没关联档案时补上：优先同名品牌，其次同金量 + 粗细 */
    private fun relinkGoldPens() {
        val nibs = _nibs.value
        if (nibs.isEmpty()) return
        var changed = false
        val next = _pens.value.map { p ->
            val cat = p.nibCat.ifBlank { NibRules.catOf(p.nibMat) }
            if (cat != "金尖" || p.nibArchiveId.isNotBlank()) return@map p
            val k = NibRules.karatOf(p.nibMat, p.nibCat)
            val size = p.nib.trim()
            val candidates = nibs.filter { g ->
                (g.karat.isBlank() || k.isBlank() || g.karat.equals(k, ignoreCase = true)) &&
                    (g.size.isBlank() || size.isBlank() || g.size.trim().equals(size, ignoreCase = true))
            }
            val hit = candidates.firstOrNull { g ->
                p.brand.isNotBlank() && g.name.contains(p.brand.trim(), ignoreCase = true)
            } ?: candidates.firstOrNull()
            if (hit != null) {
                changed = true
                // 抬起时间戳，下次同步把 nibArchiveId 一起带上服务器
                p.copy(nibArchiveId = hit.id, updatedAt = now())
            } else p
        }
        if (changed) _pens.value = next
    }

    private fun migrateGoldNibsFromPens() {
        val map = LinkedHashMap<String, GoldNib>()
        _pens.value.forEach { p ->
            val cat = p.nibCat.ifBlank { NibRules.catOf(p.nibMat) }
            if (cat != "金尖") return@forEach
            val karat = NibRules.karatOf(p.nibMat, p.nibCat)
            val size = p.nib.trim()
            val key = listOf(NibRules.normKey(p.brand), karat, NibRules.normKey(size)).joinToString("|")
            val cur = map[key]
            if (cur == null) {
                val brand = p.brand.trim()
                val name = when {
                    brand.isNotBlank() && karat.isNotBlank() -> "$brand $karat"
                    brand.isNotBlank() -> "$brand 金尖"
                    karat.isNotBlank() -> "$karat 金尖"
                    size.isNotBlank() -> "金尖 $size"
                    else -> "金尖"
                }
                map[key] = GoldNib(
                    id = GoldNib.stableId(p.brand, karat, size),
                    name = name,
                    karat = karat,
                    size = size,
                    feel = p.feel.trim(),
                    updatedAt = NIB_MIGRATION_STAMP
                )
            } else if (cur.feel.isBlank() && p.feel.isNotBlank()) {
                map[key] = cur.copy(feel = p.feel.trim())
            }
        }
        if (map.isNotEmpty()) {
            _pens.value = _pens.value.map { p ->
                val cat = p.nibCat.ifBlank { NibRules.catOf(p.nibMat) }
                if (cat == "金尖" && p.nibArchiveId.isBlank()) {
                    val karat = NibRules.karatOf(p.nibMat, p.nibCat)
                    val key = listOf(NibRules.normKey(p.brand), karat, NibRules.normKey(p.nib)).joinToString("|")
                    map[key]?.let { hit -> p.copy(nibArchiveId = hit.id, updatedAt = now()) } ?: p
                } else p
            }
        }
        _nibs.value = map.values.toList()
        saveNibsNow()
    }

    private fun saveNibsNow() {
        val root = JSONObject()
        val arr = JSONArray()
        _nibs.value.forEach { arr.put(it.toJson()) }
        val tombs = JSONArray()
        nibTombstones.forEach { tombs.put(it.toJson()) }
        root.put("nibs", arr)
        root.put("tombstones", tombs)
        root.put("updatedAt", now())

        val tmp = File(context.filesDir, "nibs.json.tmp")
        runCatching {
            tmp.writeText(root.toString())
            if (nibFile.exists()) nibFile.delete()
            tmp.renameTo(nibFile)
        }
    }

    suspend fun upsertNib(nib: GoldNib) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val stamp = now()
            val stamped = nib.copy(updatedAt = stamp, deleted = false)
            val list = _nibs.value.toMutableList()
            val index = list.indexOfFirst { it.id == stamped.id }
            if (index >= 0) list[index] = stamped else list.add(stamped)
            nibTombstones.removeAll { it.id == stamped.id }
            _nibs.value = list
            saveNibsNow()
        }
    }

    suspend fun deleteNib(id: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val target = _nibs.value.firstOrNull { it.id == id }
            _nibs.value = _nibs.value.filterNot { it.id == id }
            if (target != null) {
                nibTombstones.removeAll { it.id == id }
                nibTombstones.add(target.copy(updatedAt = now(), deleted = true))
                val photo = target.photo
                if (photo != null) {
                    val stillUsed = _pens.value.any { it.photo == photo } ||
                        _inks.value.any { it.photo == photo } ||
                        _nibs.value.any { it.photo == photo }
                    if (!stillUsed) runCatching { File(photoDir, photo).delete() }
                }
            }
            saveNibsNow()
        }
    }

    suspend fun upsert(pen: Pen, source: String = PenChange.SOURCE_USER) =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val prev = _pens.value.firstOrNull { it.id == pen.id }
                val stamp = now()
                val stamped = pen.copy(updatedAt = stamp, deleted = false)
                val list = _pens.value.toMutableList()
                val index = list.indexOfFirst { it.id == stamped.id }
                if (index >= 0) list[index] = stamped else list.add(stamped)
                tombstones.removeAll { it.id == stamped.id }
                _pens.value = list

                prev?.let { recordChanges(stamped.id, PenChange.diff(it, stamped, stamp, source)) }
                ensureInkExists(stamped)
                bumpVersion()
                saveNow()
                if (prev != null) saveHistory()
            }
        }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val target = _pens.value.firstOrNull { it.id == id }
            _pens.value = _pens.value.filterNot { it.id == id }
            if (target != null) {
                tombstones.removeAll { it.id == id }
                tombstones.add(
                    target.copy(updatedAt = now(), deleted = true, favorite = false)
                )
                target.photo?.let { runCatching { File(photoDir, it).delete() } }
                history.remove(id)
                saveHistory()
            }
            bumpVersion()
            saveNow()
        }
    }

    /** 清洗后重上同一种墨水（未更换墨水）：把上墨时间重置为今天；写入同 stamp 历史可撤销；日期已是今天时不产生无意义记录 */
    suspend fun resetInkedDate(id: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val prev = _pens.value.firstOrNull { it.id == id } ?: return@withLock
            val today = todayString()
            if (prev.inkedDate.trim() == today) return@withLock
            val stamp = now()
            val next = prev.copy(inkedDate = today, updatedAt = stamp)
            _pens.value = _pens.value.map { if (it.id == id) next else it }
            recordChanges(id, PenChange.diff(prev, next, stamp, PenChange.SOURCE_USER))
            bumpVersion()
            saveNow()
            saveHistory()
        }
    }

    /** 清洗后不上墨：改为已落灰，清空墨水与上墨时间 */
    suspend fun markAsIdle(id: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val prev = _pens.value.firstOrNull { it.id == id }
            val next = _pens.value.map {
                if (it.id == id) it.copy(
                    status = "已落灰",
                    inkBrand = InkRules.NO_INK,
                    inkModel = "",
                    inkColor = InkRules.NO_COLOR,
                    inkedDate = "",
                    updatedAt = now()
                ) else it
            }
            _pens.value = next
            bumpVersion()
            saveNow()
            prev?.let { before ->
                next.firstOrNull { it.id == id }?.let { after ->
                    recordChanges(id, PenChange.diff(before, after, after.updatedAt, PenChange.SOURCE_USER))
                    saveHistory()
                }
            }
        }
    }

    suspend fun toggleFavorite(id: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            _pens.value = _pens.value.map {
                if (it.id == id) it.copy(favorite = !it.favorite, updatedAt = now()) else it
            }
            bumpVersion()
            saveNow()
        }
    }

    /** 清洗后更换墨水：直接写入新墨水与上墨时间，已落灰按选墨规则变为使用中；写进历史，可撤销 */
    suspend fun replaceInk(id: String, ink: Ink) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val prev = _pens.value.firstOrNull { it.id == id } ?: return@withLock
            val stamp = now()
            val next = prev.copy(
                inkBrand = ink.brand,
                inkModel = ink.model,
                inkColor = ink.color,
                inkedDate = todayString(),
                status = InkRules.statusAfterInkSelected(prev.status, ink.brand),
                updatedAt = stamp
            )
            _pens.value = _pens.value.map { if (it.id == id) next else it }
            recordChanges(id, PenChange.diff(prev, next, stamp, PenChange.SOURCE_USER))
            ensureInkExists(next)
            bumpVersion()
            saveNow()
            saveHistory()
        }
    }

    /** 上墨计数器：每用完一管墨点一次，记一次上墨；写进历史，可撤销 */
    suspend fun addInkCount(id: String, delta: Int = 1) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val prev = _pens.value.firstOrNull { it.id == id } ?: return@withLock
            val stamp = now()
            val next = prev.copy(
                inkCount = (prev.inkCount + delta).coerceAtLeast(0),
                inkedDate = todayString(),
                updatedAt = stamp
            )
            _pens.value = _pens.value.map { if (it.id == id) next else it }
            recordChanges(id, PenChange.diff(prev, next, stamp, PenChange.SOURCE_USER))
            bumpVersion()
            saveNow()
            saveHistory()
        }
    }

    fun deletePhoto(name: String) {
        runCatching { File(photoDir, name).delete() }
    }

    /**
     * 应用服务器合并后的整库：逐条按 updatedAt 取新，处理删除墓碑。
     * [missingDateFields] 按远端 id 记录原始 JSON 缺失的日期键；显式空串不算缺失。
     * 返回本机缺少、需要下载的照片名。
     */
    suspend fun applyRemote(
        remote: List<Pen>,
        remoteVersion: Long,
        missingDateFields: Map<String, Set<String>> = emptyMap()
    ): Set<String> =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val localAll = (_pens.value + tombstones).associateBy { it.id }
                val incoming = remote.filter { it.id.isNotBlank() }.associateBy { it.id }
                val incomingByKey = incoming.values.associateBy { contentKey(it) }

                // 老安装里同一条笔 id 不同：服务器已按内容归一，这里丢掉本地重复项
                val base = localAll.filter { (id, p) ->
                    val twin = incomingByKey[contentKey(p)]
                    twin == null || twin.id == id || twin.updatedAt < p.updatedAt
                }
                val replacedByRemoteId = localAll.values.filter { it.id !in base }
                    .groupBy { incomingByKey.getValue(contentKey(it)).id }
                val merged = LinkedHashMap<String, Pen>()
                base.forEach { (id, p) -> merged[id] = p }

                incoming.forEach { (id, r) ->
                    val cur = merged[id]
                    // 时间相同也采用服务器那份，让两端的照片命名尽快收敛
                    if (cur == null || r.updatedAt >= cur.updatedAt) {
                        val missing = missingDateFields[id].orEmpty()
                        val localDates = cur ?: replacedByRemoteId[id]?.singleOrNull()
                        val accepted = if (localDates != null && missing.isNotEmpty()) {
                            r.copy(
                                inkedDate = if ("inkedDate" in missing) localDates.inkedDate else r.inkedDate,
                                manufactureDate = if ("manufactureDate" in missing) {
                                    localDates.manufactureDate
                                } else r.manufactureDate,
                                // 旧客户端 / 旧服务端不认识上墨次数、金尖档案关联，缺失时沿用本机值
                                inkCount = if ("inkCount" in missing) localDates.inkCount else r.inkCount,
                                nibArchiveId = if ("nibArchiveId" in missing) {
                                    localDates.nibArchiveId
                                } else r.nibArchiveId
                            )
                        } else r
                        if (cur != null && !r.deleted) {
                            recordChanges(id, PenChange.diff(cur, accepted, r.updatedAt, PenChange.SOURCE_SYNC))
                        }
                        merged[id] = accepted
                        // 远端删除：把本机照片也删掉
                        if (r.deleted) r.photo?.let { runCatching { File(photoDir, it).delete() } }
                    }
                }

                val visible = merged.values.filter { !it.deleted }
                val tombs = merged.values.filter { it.deleted }

                _pens.value = normalize(visible)
                tombstones.clear()
                tombstones.addAll(tombs)
                _version = max(_version, remoteVersion)
                saveNow()
                saveHistory()

                visible.mapNotNull { it.photo }.filter { !File(photoDir, it).exists() }.toSet()
            }
        }

    /** 内容指纹：兼容老安装里同一条笔 id 不同 */
    private fun contentKey(p: Pen): String =
        listOf(p.brand, p.model, p.date, p.price, p.nib, p.nibMat)
            .joinToString("|") { it.trim() }

    /** 同步后清掉没有记录引用的照片，避免两端各留一份重复照片 */
    suspend fun cleanupUnusedPhotos(): Int = withContext(Dispatchers.IO) {
        val keep = photoNamesInUse()
        var removed = 0
        photoDir.listFiles()?.forEach { file ->
            if (file.name !in keep && runCatching { file.delete() }.getOrDefault(false)) {
                removed++
            }
        }
        removed
    }

    /** 服务器版本号比本地旧时，仅更新版本号（一般不会出现） */
    suspend fun adoptVersion(remoteVersion: Long) = withContext(Dispatchers.IO) {
        if (remoteVersion > _version) {
            _version = remoteVersion
            saveNow()
        }
    }

    // ---------------- 备注迁移（P0-3） ----------------

    /** 一条待迁移记录：原文、判定理由、迁移后的材质与备注 */
    data class NoteMigration(
        val id: String,
        val name: String,
        val rawMat: String,
        val newMat: String,
        val note: String,
        val reason: String
    )

    private val materialOnly = Regex("""^(?:金尖|钢尖)?\s*\d*\s*K?\s*(?:金尖|钢尖)?$""", RegexOption.IGNORE_CASE)
    private val materialWords = listOf("钢尖", "金尖", "钛尖", "铱", "K金", "14K", "12K", "18K", "21K")

    /**
     * 找出 `nibMat` 明显不是材质而是备注的记录。
     * 判定：含「互换 / 改 / 磨 / 湖 / 山 / 换」等描述词，且去掉材质词之后仍有剩余内容。
     * 只做识别，不动数据；由 UI 弹窗确认后再调 [applyNoteMigration]。
     */
    fun findNoteMigrations(): List<NoteMigration> {
        val out = ArrayList<NoteMigration>()
        _pens.value.forEach { p ->
            val raw = p.nibMat.trim()
            if (raw.isEmpty()) return@forEach
            val cat = p.nibCat.ifBlank { NibRules.catOf(raw) }
            val note = NibRules.noteLabel(raw, cat)
            // 已经能从材质里解析出「备注」语义的，说明这段就该是备注
            val looksLikeNote = note.isNotEmpty() && !materialOnly.matches(note) && (
                note.contains("互换") || note.contains("换") || note.contains("改") ||
                    note.contains("磨") || note.contains("湖") || note.contains("山") ||
                    note.contains("半句") || note.length > 6
                )
            if (!looksLikeNote) return@forEach
            val newMat = if (cat.isNotBlank()) {
                // 金尖 14K 这类，保留 K 数；其余收敛成大类
                val k = Regex("""(\d+\s*K)""").find(raw)?.groupValues?.get(1)
                if (cat == "金尖" && k != null) "$k 金尖" else cat
            } else cat
            out.add(
                NoteMigration(
                    id = p.id,
                    name = p.displayName,
                    rawMat = raw,
                    newMat = newMat,
                    note = note,
                    reason = "「$raw」像是备注，不是笔尖材质"
                )
            )
        }
        return out
    }

    /** 应用迁移：材质收敛、备注落到 note，原文不丢（原材质并入备注） */
    suspend fun applyNoteMigration(items: List<NoteMigration>): Int = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext 0
        writeMutex.withLock {
            val stamp = now()
            val byId = items.associateBy { it.id }
            val list = _pens.value.toMutableList()
            var changed = 0
            for (i in list.indices) {
                val p = list[i]
                val m = byId[p.id] ?: continue
                val mergedNote = listOf(p.note.trim(), m.note.trim())
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString("；")
                val next = p.copy(
                    nibMat = m.newMat,
                    nibCat = p.nibCat.ifBlank { NibRules.catOf(m.newMat) },
                    note = mergedNote,
                    updatedAt = stamp
                )
                if (next == p) continue
                recordChanges(p.id, PenChange.diff(p, next, stamp, PenChange.SOURCE_USER))
                list[i] = next
                changed++
            }
            if (changed > 0) {
                _pens.value = list
                bumpVersion()
                saveNow()
                saveHistory()
            }
            changed
        }
    }

    /** 选择图片：按最长边 1280 压缩为 JPEG（白底），返回文件名 */
    suspend fun importPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        val src = decode(uri) ?: return@withContext null
        val scale = minOf(1f, 1280f / max(src.width, src.height))
        val w = max(1, (src.width * scale).roundToInt())
        val h = max(1, (src.height * scale).roundToInt())
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(src, w, h, true) else src

        // 透明底转 JPEG 会变黑，先铺白底
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, 0f, 0f, null)

        val file = newPhotoFile()
        FileOutputStream(file).use { out.compress(Bitmap.CompressFormat.JPEG, 80, it) }

        if (scaled !== src) scaled.recycle()
        src.recycle()
        out.recycle()
        file.name
    }

    private fun decode(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2560) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull() ?: return null

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        if (orientation == ExifInterface.ORIENTATION_NORMAL ||
            orientation == ExifInterface.ORIENTATION_UNDEFINED
        ) return bmp

        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f); m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f); m.postScale(-1f, 1f)
            }
        }
        val fixed = runCatching {
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }.getOrDefault(bmp)
        if (fixed !== bmp) bmp.recycle()
        return fixed
    }

    /** 导出为与原 App 一致的 JSON（含 base64 图片） */
    suspend fun exportTo(uri: Uri): Int = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        _pens.value.forEach { p ->
            val photoText = p.photo?.let { name ->
                runCatching {
                    "data:image/jpeg;base64," +
                        Base64.encodeToString(photoFile(name).readBytes(), Base64.NO_WRAP)
                }.getOrDefault("")
            } ?: ""
            val o = JSONObject()
            o.put("品牌", p.brand)
            o.put("型号", p.model)
            o.put("笔尖粗细", p.nib)
            o.put("笔尖材质", p.nibMat)
            o.put("笔尖大类", p.nibCat.ifBlank { NibRules.catOf(p.nibMat) })
            o.put("墨水品牌", p.inkBrand)
            o.put("墨水型号", p.inkModel)
            // 合并成一个「墨水」字段，让旧版本 App 也能读到
            o.put("墨水", p.inkName)
            o.put("墨水颜色", p.inkColor)
            o.put("状态", p.status)
            o.put("购入时间", p.date)
            o.put("上墨时间", p.inkedDate)
            o.put("生产日期", p.manufactureDate)
            o.put("上墨次数", p.inkCount)
            o.put("价格（元）", p.price)
            o.put("使用感受", p.feel)
            o.put("备注", p.note)
            o.put("图片", photoText)
            arr.put(o)
        }
        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("无法写入所选位置")
        stream.use { it.write(arr.toString(2).toByteArray(Charsets.UTF_8)) }
        _pens.value.size
    }

    /**
     * 导出 CSV（UTF-8 带 BOM，Excel 直接打开不乱码）。
     * [pens] 由调用方按当前筛选条件传入；字段与列表一致。
     */
    suspend fun exportCsv(uri: Uri, pens: List<Pen>): Int = withContext(Dispatchers.IO) {
        val header = listOf(
            "品牌", "型号", "笔尖粗细", "笔尖大类", "笔尖材质", "墨水品牌", "墨水型号", "墨水颜色",
            "状态", "购入时间", "价格（元）", "使用感受", "备注", "最爱", "图片文件",
            "上墨时间", "生产日期", "上墨次数"
        )
        fun esc(v: String): String {
            val s = v.trim()
            if (s.contains(',') || s.contains('"') || s.contains('\n') || s.contains('\r')) {
                return "\"" + s.replace("\"", "\"\"") + "\""
            }
            return s
        }
        val sb = StringBuilder()
        sb.append('\uFEFF') // BOM
        sb.append(header.joinToString(",")).append("\r\n")
        pens.forEach { p ->
            val row = listOf(
                p.brand, p.model, p.nib,
                p.nibCat.ifBlank { NibRules.catOf(p.nibMat) },
                p.nibMat, p.inkBrand, p.inkModel, p.inkColor, p.status, p.date, p.price,
                p.feel, p.note,
                if (p.favorite) "是" else "",
                p.photo.orEmpty(), p.inkedDate, p.manufactureDate, p.inkCount.toString()
            )
            sb.append(row.joinToString(",") { esc(it) }).append("\r\n")
        }
        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("无法写入所选位置")
        stream.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
        pens.size
    }

    /**
     * 导入备份文件：自动识别两种格式
     * - 电脑端同步服务的压缩备份（含 data/library.json 与 data/photos/）
     * - 旧版 JSON 数组导出
     * 两者都是整体替换，返回可直接展示的结果说明。
     */
    suspend fun importFrom(uri: Uri): String = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取所选文件")
        if (bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            importBackupZip(bytes)
        } else {
            importLegacyJson(bytes.toString(Charsets.UTF_8))
        }
    }

    private fun safePhotoName(raw: String): String? {
        val name = raw.replace('\\', '/').substringAfterLast('/')
        if (name.isEmpty() || name == "." || name == ".." || name.contains("..")) return null
        if (!Regex("""^[A-Za-z0-9][A-Za-z0-9._-]{0,80}$""").matches(name)) return null
        val lower = name.lowercase()
        if (!lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".png") && !lower.endsWith(".webp")) return null
        return name
    }

    /** 导入电脑端压缩备份：记录、墓碑、墨水与照片整体替换 */
    private suspend fun importBackupZip(zipBytes: ByteArray): String {
        var libraryText: String? = null
        val photos = HashMap<String, ByteArray>()
        // 先扫一遍拿到 library.json，Photos 可能出现在它前面或后面，所以顺序收集
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) continue
                val path = entry.name.replace('\\', '/').trimStart('/')
                when {
                    path == "data/library.json" || path == "library.json" ->
                        libraryText = zis.readBytes().toString(Charsets.UTF_8).removePrefix("﻿")
                    path.startsWith("data/photos/") ->
                        safePhotoName(path.removePrefix("data/photos/"))?.let { n ->
                            if (photos.size < 5000) photos[n] = zis.readBytes()
                        }
                }
            }
        }
        val libJson = libraryText ?: throw IllegalStateException("压缩包里没有 data/library.json")
        val root = JSONObject(libJson)
        val recArr = root.optJSONArray("records") ?: throw IllegalStateException("library.json 缺少 records")
        val inkArr = root.optJSONArray("inks") ?: JSONArray()
        if (recArr.length() == 0 && inkArr.length() == 0) throw IllegalStateException("备份里没有记录")

        val visiblePens = ArrayList<Pen>()
        val deadPens = ArrayList<Pen>()
        val referenced = HashSet<String>()
        for (i in 0 until recArr.length()) {
            val p = Pen.fromJson(recArr.getJSONObject(i)).let { it.copy(deleted = false) }
            if (recArr.getJSONObject(i).optBoolean("deleted")) deadPens.add(p.copy(deleted = true))
            else {
                visiblePens.add(p)
                p.photo?.let { referenced.add(it) }
            }
        }
        val visibleInks = ArrayList<Ink>()
        val deadInks = ArrayList<Ink>()
        for (i in 0 until inkArr.length()) {
            val o = inkArr.getJSONObject(i)
            val ink = Ink.fromJson(o).let { it.copy(deleted = false) }
            if (o.optBoolean("deleted")) deadInks.add(ink.copy(deleted = true))
            else {
                visibleInks.add(ink)
                ink.photo?.let { referenced.add(it) }
            }
        }

        // 导入前留一份旧数据兜底
        if (stateFile.exists()) runCatching { stateFile.copyTo(backupFile, overwrite = true) }

        val keep = HashSet<String>()
        photos.forEach { (name, data) ->
            if (name in referenced) {
                runCatching { File(photoDir, name).writeBytes(data) }.onSuccess { keep.add(name) }
            }
        }
        val next = normalize(visiblePens)
        _pens.value = next
        relinkGoldPens()
        tombstones.clear()
        tombstones.addAll(deadPens)
        _inks.value = visibleInks
        inkTombstones.clear()
        inkTombstones.addAll(deadInks)
        history.clear()
        _version = max(now(), root.optLong("version", 0L))
        saveNow()
        saveInksNow()
        saveHistory()

        // 清掉不再被引用的旧照片，避免备份文件越导越大（笔尖档案的照片保留）
        val nibPhotos = _nibs.value.mapNotNull { it.photo }.toSet()
        photoDir.listFiles()?.forEach { file ->
            if (file.name !in keep && file.name !in referenced && file.name !in nibPhotos) {
                runCatching { file.delete() }
            }
        }
        return "已导入 ${next.size} 支钢笔、${visibleInks.size} 瓶墨水"
    }

    /** 旧版 JSON 数组导出：整体替换，保留原「最爱」标记。 */
    private suspend fun importLegacyJson(text: String): String {
        val arr = JSONArray(text)
        if (arr.length() == 0) throw IllegalStateException("备份不是有效列表")
        val first = arr.getJSONObject(0)
        if (!first.has("品牌") || !first.has("型号") || !first.has("笔尖材质")) {
            throw IllegalStateException("备份字段不匹配（需含 品牌/型号/笔尖材质）")
        }

        // 导入前留一份旧数据兜底
        if (stateFile.exists()) runCatching { stateFile.copyTo(backupFile, overwrite = true) }

        val local = _pens.value
        val favKeys = local.filter { it.favorite }
            .map { it.brand + "|" + it.model }
            .toSet()
        val stamp = now()
        val next = ArrayList<Pen>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val brand = o.optString("品牌")
            val model = o.optString("型号")
            val inkedDate = (o.opt("上墨时间") as? String)?.let { normalizedPenDate(it, allowPartial = false) }
            val manufactureDate = (o.opt("生产日期") as? String)?.let { normalizedPenDate(it, allowPartial = true) }
            val inkBrandField = o.optString("墨水品牌")
            val inkModelField = o.optString("墨水型号")
            val inkParts = if (inkBrandField.isNotBlank() || inkModelField.isNotBlank()) {
                inkBrandField to inkModelField
            } else {
                InkRules.split(o.optString("墨水"))
            }
            val mat = o.optString("笔尖材质").replace(Regex("""[\s\u3000]+"""), "")
            val img = o.optString("图片")
            val photo: String? = if (img.startsWith("data:image")) {
                runCatching {
                    val bytes = Base64.decode(img.substringAfter(','), Base64.DEFAULT)
                    val f = newPhotoFile()
                    f.writeBytes(bytes)
                    f.name
                }.getOrNull()
            } else null
            next.add(
                Pen(
                    id = UUID.randomUUID().toString(),
                    brand = brand,
                    model = model,
                    nib = o.optString("笔尖粗细"),
                    nibMat = mat,
                    nibCat = o.optString("笔尖大类").ifBlank { NibRules.catOf(mat) },
                    inkBrand = inkParts.first,
                    inkModel = inkParts.second,
                    inkColor = o.optString("墨水颜色"),
                    status = o.optString("状态"),
                    date = o.optString("购入时间"),
                    price = o.optString("价格（元）"),
                    feel = o.optString("使用感受"),
                    note = o.optString("备注"),
                    photo = photo,
                    favorite = (brand + "|" + model) in favKeys,
                    updatedAt = stamp,
                    inkedDate = inkedDate.orEmpty(),
                    manufactureDate = manufactureDate.orEmpty(),
                    inkCount = o.optInt("上墨次数", 0).coerceAtLeast(0)
                )
            )
        }
        _pens.value = next
        relinkGoldPens()
        tombstones.clear()
        bumpVersion()
        saveNow()

        // 清掉不再被引用的旧照片，避免备份文件越导越大（笔尖档案的照片保留）
        val keep = next.mapNotNull { it.photo }.toSet() + _nibs.value.mapNotNull { it.photo }.toSet()
        photoDir.listFiles()?.forEach { file ->
            if (file.name !in keep) runCatching { file.delete() }
        }
        return "已导入 ${next.size} 条记录"
    }

    companion object {
        /** 每条记录保留的变更历史条数 */
        private const val HISTORY_PER_PEN = 10

        /** 从旧钢笔数据导入墨水时的统一时间戳 */
        private const val INK_MIGRATION_STAMP = 1_700_000_000_000L

        /** 从旧金尖钢笔生成笔尖档案时的统一时间戳 */
        private const val NIB_MIGRATION_STAMP = 1_700_000_000_000L

        @Volatile
        private var instance: PenRepository? = null

        /** 进程内单例：Activity / ViewModel / ContentProvider 共用 */
        fun get(context: Context): PenRepository =
            instance ?: synchronized(this) {
                instance ?: PenRepository(context.applicationContext).also { instance = it }
            }
    }
}
