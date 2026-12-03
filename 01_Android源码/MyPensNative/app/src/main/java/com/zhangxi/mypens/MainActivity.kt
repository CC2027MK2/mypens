package com.zhangxi.mypens

import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.zhangxi.mypens.data.AgentHttpServer
import com.zhangxi.mypens.ui.AppRoot
import com.zhangxi.mypens.ui.MyPensTheme

class MainActivity : ComponentActivity() {

    private val vm: PenViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 接口开着就恢复监听并拉起前台服务。
        // Android 12+ 只允许前台可见时启动 FGS，所以放在 Activity 而不是 Application。
        if (AgentHttpServer.enabled(this)) {
            AgentHttpServer.start(this)
            AgentForegroundService.start(this)
        }
        setContent {
            MyPensTheme {
                AppRoot(vm)
            }
        }
        if (savedInstanceState == null) {
            intent?.let { handleIntent(it) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_OPEN_AGENT, false)) {
            vm.requestOpenAgent()
            return
        }
        // 碰 NFC 标签：penapp://sync?d=<设备ID>
        if (NfcAdapter.ACTION_NDEF_DISCOVERED == intent.action) {
            parseTagDeviceId(intent)?.let { vm.handleNfcSync(it) }
        }
    }

    /** 从 NDEF 记录里取 penapp://sync?d=... 的设备 ID */
    private fun parseTagDeviceId(intent: Intent): String? {
        val raw = intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
        if (raw == null) {
            // 少数读卡器只把 URI 放在 data 里，没有 NDEF 数组
            return intent.dataString?.let { deviceIdFromUri(it) }
        }
        raw.filterIsInstance<NdefMessage>().forEach { msg ->
            msg.records.forEach { record ->
                val uri = runCatching {
                    val payload = record.payload
                    // 首字节是 URI 前缀长度，跳过它
                    val skip = (payload.firstOrNull()?.toInt() ?: 0).coerceAtMost(payload.size)
                    String(payload, skip, payload.size - skip, Charsets.UTF_8)
                }.getOrNull() ?: return@forEach
                deviceIdFromUri(uri)?.let { return it }
            }
        }
        return null
    }

    private fun deviceIdFromUri(uri: String): String? {
        if (!uri.startsWith("penapp://sync")) return null
        val query = uri.substringAfter('?', "")
        val did = query.split('&')
            .firstOrNull { it.startsWith("d=") }
            ?.substringAfter('=')
        return did?.takeIf { it.length == 16 }
    }

    companion object {
        /** 点前台服务通知直接打开 Agent 面板 */
        const val EXTRA_OPEN_AGENT = "open_agent"
    }
}
