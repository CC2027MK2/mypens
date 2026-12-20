package com.zhangxi.mypens.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 跨网段发现：扫描电脑端 BLE 广播，从 ManufacturerData 里取出 IP 与端口。
 *
 * 电脑端每 20 秒重建一次广播，载荷格式见 ble_announcer.py：
 *   [0..1]   magic "PN"
 *   [2..17]  设备 ID（16 个 ASCII 字符）
 *   [18..21] IPv4
 *   [22..23] 端口（大端）
 * 共 24 字节，不含时间戳（31 字节 AD 上限内塞不下），新鲜度靠扫描时机判断。
 *
 * BLE 只负责告诉手机「电脑现在在哪个地址」，同步本身仍走局域网 HTTP。
 */
object BleDiscovery {

    private const val TAG = "BleDiscovery"
    private const val COMPANY_ID = 0xFFFE

    data class Found(val url: String, val deviceId: String)

    /** 当前环境是否可能扫到广播 */
    fun supported(context: Context): Boolean {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) return false
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return false
        return mgr.adapter?.isEnabled == true
    }

    /** 扫描权限是否已授予（Android 12+ 用 BLUETOOTH_SCAN） */
    fun hasPermission(context: Context): Boolean {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return perms.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * 扫描一次，最多等 [timeoutMs]。
     * [expectDeviceId] 非空时只接受同一台电脑的广播。
     */
    @SuppressLint("MissingPermission")
    fun discover(context: Context, timeoutMs: Long = 6000, expectDeviceId: String? = null): Found? {
        if (!supported(context)) {
            Log.i(TAG, "跳过：设备不支持 BLE 或蓝牙未开")
            return null
        }
        if (!hasPermission(context)) {
            Log.i(TAG, "跳过：缺少扫描权限")
            return null
        }
        val adapter: BluetoothAdapter =
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
                ?: return null
        val scanner = adapter.bluetoothLeScanner ?: return null
        Log.i(TAG, "开始扫描，expect=${expectDeviceId ?: "-"}")

        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<Found>(1)
        var scanned = 0
        var total = 0
        val cidCounts = HashMap<Int, Int>()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, item: ScanResult) {
                total++
                val record = item.scanRecord ?: return
                record.manufacturerSpecificData?.let { arr ->
                    for (i in 0 until arr.size()) {
                        val id = arr.keyAt(i)
                        cidCounts[id] = (cidCounts[id] ?: 0) + 1
                    }
                }
                val data = record.getManufacturerSpecificData(COMPANY_ID) ?: return
                scanned++
                Log.i(TAG, "收到厂商数据 ${data.size}B：${data.joinToString("") { b -> "%02x".format(b) }}")
                if (holder[0] != null) return
                parse(data, expectDeviceId)?.let {
                    Log.i(TAG, "命中：${it.url} id=${it.deviceId}")
                    holder[0] = it
                    latch.countDown()
                } ?: Log.i(TAG, "数据不符合格式或已过期")
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                results?.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, it) }
            }

            override fun onScanFailed(errorCode: Int) {
                Log.w(TAG, "BLE 扫描失败：$errorCode")
                latch.countDown()
            }
        }.let { cb ->
            // 不设过滤条件：厂商数据过滤在部分机型上不可靠，改在回调里判断
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            runCatching {
                scanner.startScan(null, settings, cb)
            }.onFailure {
                Log.w(TAG, "启动扫描失败：${it.message}")
                return null
            }
            cb
        }

        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        runCatching { scanner.stopScan(callback) }
        Log.i(
            TAG,
            "扫描结束，命中=${holder[0]?.url ?: "无"}，总共广播=$total，0xFFFE=$scanned，" +
                "厂商ID分布=${cidCounts.entries.sortedBy { it.key }.joinToString { "0x%04X×%d".format(it.key, it.value) }}"
        )
        return holder[0]
    }

    /** 解析厂商数据；格式不对或已过期返回 null */
    internal fun parse(data: ByteArray, expectDeviceId: String?): Found? {
        if (data.size < 24) return null
        if (data[0] != 'P'.code.toByte() || data[1] != 'N'.code.toByte()) return null
        val deviceId = String(data, 2, 16, Charsets.US_ASCII)
        if (expectDeviceId != null && !deviceId.equals(expectDeviceId, ignoreCase = true)) return null

        val ip = "${data[18].toInt() and 0xFF}.${data[19].toInt() and 0xFF}." +
            "${data[20].toInt() and 0xFF}.${data[21].toInt() and 0xFF}"
        if (ip == "0.0.0.0") return null
        val port = ((data[22].toInt() and 0xFF) shl 8) or (data[23].toInt() and 0xFF)
        if (port <= 0) return null

        return Found("http://$ip:$port", deviceId)
    }
}
