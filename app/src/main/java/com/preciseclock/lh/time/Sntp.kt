package com.preciseclock.lh.time

import android.os.SystemClock
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.Random

/**
 * 极简 SNTP 客户端（RFC 4330 客户端侧）。
 *
 * 只做一件事：问服务器「现在几点」，并按 (t2 - t1 + t3 - t4) / 2 算出本机与服务器的偏移。
 * UDP 123 端口，48 字节报文；不依赖任何第三方库。
 * 报文构造与校验在 [SyncSupport] 里，便于纯 JVM 单测。
 */
object Sntp {

    // nonce 只用于区分本次请求/回包，不需密码学强度；SecureRandom 在部分机型首次
    // 取随机数会阻塞，逐帧校时时开销明显。轻量 Random 足够满足"非零一次性标识"。
    private val random = Random()

    /**
     * 在一轮采样里复用同一个 socket：5 次采样本来就是串行请求，靠 nonce 匹配回包，
     * 复用 socket 不改变正确性，却省掉 5 次建链/端口分配。
     * [owned] 表示 socket 是否由本函数创建并负责关闭。
     */
    fun query(
        host: String,
        timeoutMs: Int = 3000,
        sharedSocket: DatagramSocket? = null
    ): Pair<Long, Long>? {
        var socket = sharedSocket
        return try {
            if (socket == null) socket = DatagramSocket().apply { soTimeout = timeoutMs }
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
            // 共享 socket 由调用方在一轮采样结束后统一关闭，这里不能提前关。
            if (sharedSocket == null) runCatching { socket?.close() }
        }
    }

    /**
     * 串行查询多个主机；复用同一 socket，末尾统一关闭。
     * [gapMs] 保留相邻采样的间隔，避免多次请求挤进同一无线突发队列失去抗抖动意义。
     */
    fun queryBatch(
        hosts: List<String>,
        timeoutMs: Int = 3000,
        gapMs: Long = 0L
    ): List<Pair<String, Pair<Long, Long>>> {
        val socket = runCatching { DatagramSocket().apply { soTimeout = timeoutMs } }.getOrNull()
            ?: return emptyList()
        val out = ArrayList<Pair<String, Pair<Long, Long>>>(hosts.size)
        try {
            hosts.forEachIndexed { index, host ->
                query(host, timeoutMs, socket)?.let { out += host to it }
                if (gapMs > 0 && index < hosts.size - 1) Thread.sleep(gapMs)
            }
        } catch (_: Exception) {
        } finally {
            runCatching { socket.close() }
        }
        return out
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
