package com.eta.preciseclock.time

import java.io.Reader

/**
 * 校时链路里与 Android 无关的纯逻辑：NTP 报文构造与校验、限量读流、校准时效判定。
 *
 * 单独放在这里是为了能在纯 JVM 上直接单测——`Sntp` / `Clock` 依赖 SystemClock、Context 等
 * Android 类型，放在它们内部就只能靠真机验证。
 */
internal object SyncSupport {

    /** 校准被认为过期的年龄阈值：6 小时。 */
    internal const val STALE_CALIBRATION_MS = 6 * 60 * 60 * 1000L

    /**
     * 服务端返回的时间戳归一化：10 位秒级（小于 10^10）补成毫秒，13 位毫秒原样返回。
     */
    internal fun normalizeEpochMs(raw: Long): Long =
        if (raw < 10_000_000_000L) raw * 1000 else raw

    /** 是否已同步过且已过期；`lastSyncAt <= 0` 表示没有校准，交由界面另走「尚无校准」提示。 */
    internal fun isCalibrationStale(
        lastSyncAt: Long,
        nowMs: Long,
        staleAfterMs: Long = STALE_CALIBRATION_MS
    ): Boolean = lastSyncAt > 0L && nowMs - lastSyncAt >= staleAfterMs

    /**
     * 构造 48 字节客户端请求：VN=4、Mode=3，并把 8 字节 nonce 填进 transmit 字段。
     * 服务器会把这 8 字节原样回显到 originate，用来确认「这个包是回给本次请求的」。
     */
    internal fun makeRequest(transmitToken: ByteArray): ByteArray {
        require(transmitToken.size == 8) { "token must be 8 bytes" }
        // 全 0 的 originate 与「服务器没回显」无法区分，构造阶段就拦掉
        require(transmitToken.any { it.toInt() != 0 }) { "token must be non-zero" }
        return ByteArray(48).apply {
            this[0] = ((4 shl 3) or 3).toByte()
            transmitToken.copyInto(this, destinationOffset = 40)
        }
    }

    /**
     * 校验单播服务器应答：长度、来源、LI/版本/模式、层级，以及 originate 是否回显本次 nonce。
     * 任一条不满足即丢弃，调用方不要拿它当本次结果。
     */
    internal fun validResponse(
        buffer: ByteArray,
        length: Int,
        sourceMatches: Boolean,
        requestToken: ByteArray
    ): Boolean {
        if (length < 48 || buffer.size < 48 || !sourceMatches || requestToken.size != 8) return false
        val first = buffer[0].toInt() and 0xFF
        val li = (first ushr 6) and 0x03
        val version = (first ushr 3) and 0x07
        val mode = first and 0x07
        val stratum = buffer[1].toInt() and 0xFF
        // LI=3 服务器自身未同步；VN 只认 3/4；只认 server 应答；stratum 0 是 kiss-o'-death
        if (li == 3 || version !in 3..4 || mode != 4 || stratum !in 1..15) return false
        return requestToken.indices.all { buffer[24 + it] == requestToken[it] }
    }

    /**
     * 只读到 [maxChars] 为止，绝不把整段响应读进内存。
     * 校时只需要响应前部的时间戳，遇到超大页面（首页 HTML 之类）也不会爆内存。
     */
    internal fun readLimited(reader: Reader, maxChars: Int): String {
        require(maxChars >= 0) { "maxChars must be >= 0" }
        if (maxChars == 0) return ""
        val out = StringBuilder(minOf(maxChars, 4096))
        val buffer = CharArray(minOf(maxChars, 4096).coerceAtLeast(1))
        while (out.length < maxChars) {
            val count = reader.read(buffer, 0, minOf(buffer.size, maxChars - out.length))
            if (count < 0) break
            if (count == 0) continue
            out.append(buffer, 0, count)
        }
        return out.toString()
    }
}
