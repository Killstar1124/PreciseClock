package com.eta.preciseclock.time

import android.os.SystemClock
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.SecureRandom

/**
 * 极简 SNTP 客户端（RFC 4330 客户端侧）。
 *
 * 只做一件事：问服务器「现在几点」，并按 (t2 - t1 + t3 - t4) / 2 算出本机与服务器的偏移。
 * UDP 123 端口，48 字节报文；不依赖任何第三方库。
 * 报文构造与校验在 [SyncSupport] 里，便于纯 JVM 单测。
 */
object Sntp {

    private val random = SecureRandom()

    /** 返回「服务器时间 - 本机时间」的偏移量，失败返回 null。 */
    fun query(host: String, timeoutMs: Int = 3000): Pair<Long, Long>? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket().apply { soTimeout = timeoutMs }
            val address = InetAddress.getByName(host)
            val token = ByteArray(8).also { bytes ->
                do { random.nextBytes(bytes) } while (bytes.all { it.toInt() == 0 })
            }
            val request = SyncSupport.makeRequest(token)
            // RTT 必须使用单调时钟；系统墙上时间可能在请求期间被改动。
            val t1Elapsed = SystemClock.elapsedRealtime()
            val t1Wall = System.currentTimeMillis()
            socket.send(DatagramPacket(request, request.size, address, 123))

            val buffer = ByteArray(48)
            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)
            val t4Elapsed = SystemClock.elapsedRealtime()
            val t4Wall = t1Wall + (t4Elapsed - t1Elapsed)

            // 检查 NTP 回包身份、版本、层级及本次请求 nonce，过滤迟到/伪造/非单播应答。
            if (!SyncSupport.validResponse(
                    buffer, response.length,
                    response.address == address && response.port == 123,
                    token
                )) return null

            // 取 originate(24..31) / receive(32..39) / transmit(40..47) 三个时间戳
            val t2 = readTimestamp(buffer, 32)
            val t3 = readTimestamp(buffer, 40)
            if (t2 == 0L || t3 == 0L) return null

            val offset = ((t2 - t1Wall) + (t3 - t4Wall)) / 2
            val rtt = (t4Elapsed - t1Elapsed) - (t3 - t2)
            if (rtt < 0L || rtt > timeoutMs.toLong() + 500L) return null
            offset to rtt
        } catch (e: Exception) {
            android.util.Log.w("PreciseClock", "sntp $host fail: ${e.message}")
            null
        } finally {
            runCatching { socket?.close() }
        }
    }

    /** NTP 时间戳（1900 起算的 64 位定点数）→ 毫秒。 */
    private fun readTimestamp(buf: ByteArray, offset: Int): Long {
        val seconds = ((buf[offset].toLong() and 0xFF) shl 24) or
            ((buf[offset + 1].toLong() and 0xFF) shl 16) or
            ((buf[offset + 2].toLong() and 0xFF) shl 8) or
            (buf[offset + 3].toLong() and 0xFF)
        val fraction = ((buf[offset + 4].toLong() and 0xFF) shl 24) or
            ((buf[offset + 5].toLong() and 0xFF) shl 16) or
            ((buf[offset + 6].toLong() and 0xFF) shl 8) or
            (buf[offset + 7].toLong() and 0xFF)
        if (seconds == 0L && fraction == 0L) return 0L
        // 1900-01-01 到 1970-01-01 相差 2208988800 秒
        val epochSeconds = seconds - 2_208_988_800L
        return epochSec2Ms(epochSeconds, fraction)
    }

    private fun epochSec2Ms(seconds: Long, fraction: Long): Long =
        seconds * 1000L + (fraction * 1000L) / 0x1_0000_0000L
}
