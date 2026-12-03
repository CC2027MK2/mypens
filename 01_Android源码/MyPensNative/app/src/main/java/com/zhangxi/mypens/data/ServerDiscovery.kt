package com.zhangxi.mypens.data

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * 局域网自动发现：向各网卡的广播地址发 UDP 探测包，
 * 电脑端同步服务（pen_sync_server.py）收到后回自己的 HTTP 端口。
 * 这样电脑 IP 变化时无需手动改地址。
 */
object ServerDiscovery {

    private const val DISCOVER_PORT = 18767
    private const val REQ = "PENSYNC_DISCOVER_V1"

    data class Found(val url: String, val name: String, val count: Int)

    fun discover(timeoutMs: Int = 2000): Found? = runCatching {
        val targets = LinkedHashSet<InetAddress>()
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().forEach { nif ->
            if (!nif.isUp || nif.isLoopback) return@forEach
            nif.interfaceAddresses.forEach { ia ->
                ia.broadcast?.let { targets.add(it) }
            }
        }
        targets.add(InetAddress.getByName("255.255.255.255"))

        DatagramSocket().use { socket ->
            socket.broadcast = true
            socket.soTimeout = 400
            val data = REQ.toByteArray(Charsets.UTF_8)
            targets.forEach { addr ->
                runCatching { socket.send(DatagramPacket(data, data.size, addr, DISCOVER_PORT)) }
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(512)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buf, buf.size)
                if (!runCatching { socket.receive(packet); true }.getOrDefault(false)) continue
                val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                if (!text.startsWith("PENSYNC_SERVER")) continue
                val parts = text.trim().split(' ')
                val port = parts.getOrNull(1)?.toIntOrNull() ?: 18765
                val name = parts.getOrNull(2).orEmpty()
                val count = parts.getOrNull(3)?.toIntOrNull() ?: -1
                val host = packet.address?.hostAddress ?: continue
                val clean = host.removePrefix("::ffff:")
                return Found("http://$clean:$port", name, count)
            }
        }
        null
    }.getOrNull()
}
