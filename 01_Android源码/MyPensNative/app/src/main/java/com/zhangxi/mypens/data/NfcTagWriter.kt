package com.zhangxi.mypens.data

import android.app.Activity
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Build

/**
 * 把 penapp://sync?d=<设备ID> 写进 NFC 标签。
 *
 * 用前台 ReaderMode 而不是 enableForegroundDispatch：ReaderMode 在
 * Android 4.4+ 全平台可用，且不会因为系统弹「用哪个 App 处理标签」打断写入。
 */
object NfcTagWriter {

    fun uriFor(deviceId: String) = "penapp://sync?d=$deviceId"

    private var adapter: NfcAdapter? = null
    private var callback: NfcAdapter.ReaderCallback? = null

    /** 写入结果通过 [done] 回到主线程 */
    fun write(activity: Activity, deviceId: String, done: (String) -> Unit) {
        val nfc = NfcAdapter.getDefaultAdapter(activity)
        if (nfc == null) {
            done("这台手机没有 NFC，无法写标签")
            return
        }
        if (!nfc.isEnabled) {
            done("NFC 没打开，请先在系统设置里开启")
            return
        }
        stop(activity)

        val uri = uriFor(deviceId)
        val cb = object : NfcAdapter.ReaderCallback {
            override fun onTagDiscovered(tag: Tag) {
                val text = runCatching {
                    val ndef = Ndef.get(tag) ?: return@runCatching "这个标签不支持 NDEF，请换 NTAG213/215/216"
                    val msg = NdefMessage(arrayOf(NdefRecord.createUri(uri)))
                    ndef.connect()
                    try {
                        ndef.writeNdefMessage(msg)
                        "已写入标签：$uri"
                    } finally {
                        runCatching { ndef.close() }
                    }
                }.getOrElse { "写入失败：${it.message ?: it.javaClass.simpleName}" }

                activity.runOnUiThread {
                    stop(activity)
                    done(text)
                }
            }
        }
        adapter = nfc
        callback = cb

        var flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B
        flags = flags or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            flags = flags or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        }
        nfc.enableReaderMode(activity, cb, flags, null)
    }

    fun stop(activity: Activity) {
        val nfc = adapter ?: return
        callback?.let { runCatching { nfc.disableReaderMode(activity) } }
        adapter = null
        callback = null
    }
}
