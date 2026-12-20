package com.zhangxi.mypens.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException
import java.text.Collator
import java.util.Locale
import java.util.UUID

/**
 * 供手机内其他 App / Agent 读写的 ContentProvider。
 *
 * content://com.zhangxi.mypens.provider/pens             全部钢笔
 * content://com.zhangxi.mypens.provider/pens/<id>        单支钢笔
 * content://com.zhangxi.mypens.provider/photos/<文件名>   照片（openFile 读取）
 * content://com.zhangxi.mypens.provider/meta             版本 / 数量等元信息
 *
 * 写入会走同一套数据仓库（含版本号与删除墓碑），并立即尝试与电脑同步。
 */
class PenProvider : ContentProvider() {

    private lateinit var repo: PenRepository
    private lateinit var sync: SyncManager
    private var authority: String = AUTHORITY
    private lateinit var matcher: UriMatcher
    private lateinit var baseUri: Uri

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        authority = ctx.packageName + ".provider"
        baseUri = Uri.parse("content://$authority")
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, PATH_PENS, MATCH_PENS)
            addURI(authority, "$PATH_PENS/*", MATCH_PEN)
            addURI(authority, "$PATH_PHOTOS/*", MATCH_PHOTO)
            addURI(authority, PATH_META, MATCH_META)
        }
        repo = PenRepository.get(ctx)
        sync = SyncManager.get(ctx, repo)
        return true
    }

    private fun ensured(): PenRepository {
        runBlocking(Dispatchers.IO) { repo.ensureLoaded() }
        return repo
    }

    /** 只允许本应用、root、shell(adb) 访问，避免任意 App 读到或删掉数据 */
    private fun requireCaller() {
        val uid = Binder.getCallingUid()
        if (uid == Process.myUid() || uid == 0 || uid == 2000) return
        throw SecurityException("拒绝访问：仅允许本应用与 adb shell（uid=$uid）")
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        requireCaller()
        val cols = (projection?.toList() ?: COLUMNS.toList()).toTypedArray()
        val args = selectionArgs?.map { it }?.toTypedArray()

        return when (matcher.match(uri)) {
            MATCH_META -> {
                val r = ensured()
                MatrixCursor(arrayOf("version", "count", "updatedAt")).apply {
                    addRow(arrayOf<Any?>(r.version, r.pens.value.size, System.currentTimeMillis()))
                }
            }

            MATCH_PEN -> {
                val id = uri.lastPathSegment.orEmpty()
                val pen = ensured().pens.value.firstOrNull { it.id == id }
                    ?.takeIf { matches(it, selection, args) }
                cursorOf(cols, listOfNotNull(pen), uri)
            }

            MATCH_PENS -> {
                val list = ensured().pens.value
                    .filter { matches(it, selection, args) }
                    .sortedWith(comparatorFor(sortOrder))
                cursorOf(cols, list, uri)
            }

            else -> throw IllegalArgumentException("不支持查询：$uri")
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        requireCaller()
        if (matcher.match(uri) != MATCH_PENS) throw IllegalArgumentException("请向 /pens 插入")
        val v = values ?: ContentValues()
        val brand = v.getAsString("brand").orEmpty().trim()
        val model = v.getAsString("model").orEmpty().trim()
        if (brand.isEmpty() && model.isEmpty()) {
            throw IllegalArgumentException("品牌与型号至少填一个")
        }
        val mat = v.getAsString("nibMat").orEmpty().trim()
        val id = v.getAsString("id")?.trim().takeUnless { it.isNullOrEmpty() }
            ?: UUID.randomUUID().toString()

        val inkParts = when {
            v.containsKey("inkBrand") || v.containsKey("inkModel") ->
                v.getAsString("inkBrand").orEmpty().trim() to v.getAsString("inkModel").orEmpty().trim()
            else -> InkRules.split(v.getAsString("ink").orEmpty())
        }

        val pen = Pen(
            id = id,
            brand = brand,
            model = model,
            nib = v.getAsString("nib").orEmpty(),
            nibMat = mat,
            nibCat = v.getAsString("nibCat").orEmpty().ifBlank { NibRules.catOf(mat) },
            inkBrand = inkParts.first,
            inkModel = inkParts.second,
            inkColor = v.getAsString("inkColor").orEmpty(),
            status = v.getAsString("status").orEmpty().ifBlank { "使用中" },
            date = v.getAsString("date").orEmpty(),
            price = v.getAsString("price").orEmpty(),
            feel = v.getAsString("feel").orEmpty(),
            note = v.getAsString("note").orEmpty(),
            photo = v.getAsString("photo").orEmpty().ifBlank { null },
            favorite = v.getAsBoolean("favorite") ?: false
        )

        val r = ensured()
        runBlocking(Dispatchers.IO) { r.upsert(pen) }
        notify(uri)
        scheduleSync()
        return Uri.withAppendedPath(baseUri, "$PATH_PENS/${pen.id}")
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        requireCaller()
        val v = values ?: return 0
        val args = selectionArgs?.map { it }?.toTypedArray()
        val targets = when (matcher.match(uri)) {
            MATCH_PEN -> {
                val id = uri.lastPathSegment.orEmpty()
                listOfNotNull(ensured().pens.value.firstOrNull { it.id == id })
            }
            MATCH_PENS -> ensured().pens.value.filter { matches(it, selection, args) }
            else -> throw IllegalArgumentException("不支持更新：$uri")
        }
        if (targets.isEmpty()) return 0

        val r = ensured()
        runBlocking(Dispatchers.IO) {
            targets.forEach { old ->
                val mat = v.getAsString("nibMat")?.trim() ?: old.nibMat
                val cat = v.getAsString("nibCat")
                    ?: if (v.containsKey("nibMat")) NibRules.catOf(mat)
                    else old.nibCat.ifBlank { NibRules.catOf(mat) }
                val photo = if (v.containsKey("photo")) {
                    v.getAsString("photo").orEmpty().ifBlank { null }
                } else old.photo
                r.upsert(
                    old.copy(
                        brand = v.getAsString("brand") ?: old.brand,
                        model = v.getAsString("model") ?: old.model,
                        nib = v.getAsString("nib") ?: old.nib,
                        nibMat = mat,
                        nibCat = cat,
                        inkBrand = v.getAsString("inkBrand") ?: inkFromLegacy(v)?.first ?: old.inkBrand,
                        inkModel = v.getAsString("inkModel") ?: inkFromLegacy(v)?.second ?: old.inkModel,
                        inkColor = v.getAsString("inkColor") ?: old.inkColor,
                        status = v.getAsString("status") ?: old.status,
                        date = v.getAsString("date") ?: old.date,
                        price = v.getAsString("price") ?: old.price,
                        feel = v.getAsString("feel") ?: old.feel,
                        note = v.getAsString("note") ?: old.note,
                        photo = photo,
                        favorite = v.getAsBoolean("favorite") ?: old.favorite
                    )
                )
            }
        }
        notify(uri)
        scheduleSync()
        return targets.size
    }

    /** 老调用方只传一个 ink 字段时拆成品牌与型号 */
    private fun inkFromLegacy(v: ContentValues): Pair<String, String>? {
        if (!v.containsKey("ink")) return null
        return InkRules.split(v.getAsString("ink").orEmpty())
    }

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        requireCaller()
        val args = selectionArgs?.map { it }?.toTypedArray()
        val targets = when (matcher.match(uri)) {
            MATCH_PEN -> {
                val id = uri.lastPathSegment.orEmpty()
                listOfNotNull(ensured().pens.value.firstOrNull { it.id == id })
            }
            MATCH_PENS -> ensured().pens.value.filter { matches(it, selection, args) }
            else -> throw IllegalArgumentException("不支持删除：$uri")
        }
        if (targets.isEmpty()) return 0
        runBlocking(Dispatchers.IO) {
            targets.forEach { repo.delete(it.id) }
        }
        notify(uri)
        scheduleSync()
        return targets.size
    }

    override fun getType(uri: Uri): String = when (matcher.match(uri)) {
        MATCH_PENS -> "vnd.android.cursor.dir/vnd.mypens.pen"
        MATCH_PEN -> "vnd.android.cursor.item/vnd.mypens.pen"
        MATCH_PHOTO -> "image/jpeg"
        MATCH_META -> "vnd.android.cursor.item/vnd.mypens.meta"
        else -> "vnd.android.cursor.item/unknown"
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        requireCaller()
        if (matcher.match(uri) != MATCH_PHOTO) {
            throw FileNotFoundException("只支持读取照片：$uri")
        }
        val name = uri.lastPathSegment.orEmpty()
        if (name.contains("..") || name.contains('/') || name.contains('\\')) {
            throw FileNotFoundException("非法文件名")
        }
        val file = File(File(context!!.filesDir, "photos"), name)
        if (!file.exists()) throw FileNotFoundException("照片不存在：$name")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /** call("sync") 立即与电脑同步，返回 message */
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        requireCaller()
        val out = Bundle()
        if (method == "sync") {
            val msg = runBlocking(Dispatchers.IO) { sync.syncNow() }
            out.putString("message", msg)
            out.putBoolean("ok", !msg.startsWith("同步失败"))
        } else {
            out.putString("error", "未知方法：$method")
        }
        return out
    }

    // ---------------- 内部工具 ----------------

    private fun notify(uri: Uri) {
        context?.contentResolver?.notifyChange(uri, null)
    }

    private fun scheduleSync() {
        sync.scheduleSync()
    }

    private fun cursorOf(cols: Array<String>, pens: List<Pen>, uri: Uri): Cursor {
        val cursor = MatrixCursor(cols)
        pens.forEach { p ->
            cursor.addRow(cols.map { col -> columnValue(p, col) }.toTypedArray())
        }
        context?.contentResolver?.let { cursor.setNotificationUri(it, uri) }
        return cursor
    }

    private fun columnValue(p: Pen, col: String): Any? = when (col) {
        "_id", "id" -> p.id
        "brand" -> p.brand
        "model" -> p.model
        "nib" -> p.nib
        "nibMat" -> p.nibMat
        "nibCat" -> p.nibCat
        "inkBrand" -> p.inkBrand
        "inkModel" -> p.inkModel
        "inkColor" -> p.inkColor
        "ink" -> p.inkName
        "status" -> p.status
        "date" -> p.date
        "price" -> p.price
        "priceCents" -> p.priceCents
        "feel" -> p.feel
        "note" -> p.note
        "photo" -> p.photo
        "favorite" -> if (p.favorite) 1 else 0
        "updatedAt" -> p.updatedAt
        "nibText" -> p.nibText
        "displayName" -> p.displayName
        else -> null
    }

    /** 支持 "列 = ?" 与 "列 = '值'" 两种写法，可用 AND 连接 */
    private fun matches(p: Pen, selection: String?, args: Array<String>?): Boolean {
        if (selection.isNullOrBlank()) return true
        val values = args ?: emptyArray()
        var index = 0
        val clauses = selection.split(Regex("""\s+(?i:AND)\s+"""))
        for (raw in clauses) {
            val m = Regex("""^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(\?|'[^']*'|"[^"]*"|[^\s]+)\s*$""")
                .matchEntire(raw) ?: return false
            val col = m.groupValues[1]
            val token = m.groupValues[2]
            var expect = when {
                token == "?" -> values.getOrNull(index++) ?: return false
                token.startsWith("'") -> token.trim('\'')
                token.startsWith("\"") -> token.trim('"')
                else -> token
            }
            if (col == "favorite") {
                expect = when (expect.lowercase(Locale.ROOT)) {
                    "true", "1" -> "1"
                    "false", "0" -> "0"
                    else -> expect
                }
            }
            val actual = columnValue(p, col)?.toString() ?: ""
            if (actual != expect) return false
        }
        return true
    }

    private fun comparatorFor(sortOrder: String?): Comparator<Pen> {
        val text = sortOrder?.trim().orEmpty()
        if (text.isEmpty()) return compareBy { it.brand }
        val desc = text.endsWith("DESC", ignoreCase = true)
        val col = text.substringBefore(' ').trim()
        val collator = Collator.getInstance(Locale.CHINA)
        val cmp = Comparator<Pen> { a, b ->
            val c = when (col) {
                "updatedAt" -> a.updatedAt.compareTo(b.updatedAt)
                "favorite" -> (if (a.favorite) 1 else 0).compareTo(if (b.favorite) 1 else 0)
                "price" -> priceNum(a.price).compareTo(priceNum(b.price))
                else -> collator.compare(
                    columnValue(a, col)?.toString() ?: "",
                    columnValue(b, col)?.toString() ?: ""
                )
            }
            if (desc) -c else c
        }
        return cmp
    }

    private companion object {
        const val AUTHORITY = "com.zhangxi.mypens.provider"
        const val PATH_PENS = "pens"
        const val PATH_PHOTOS = "photos"
        const val PATH_META = "meta"

        val COLUMNS = arrayOf(
            "_id", "id", "brand", "model", "nib", "nibMat", "nibCat",
            "ink", "inkBrand", "inkModel", "inkColor", "status", "date", "price", "priceCents",
            "feel", "note", "photo", "favorite", "updatedAt"
        )

        private const val MATCH_PENS = 1
        private const val MATCH_PEN = 2
        private const val MATCH_PHOTO = 3
        private const val MATCH_META = 4

    }
}
