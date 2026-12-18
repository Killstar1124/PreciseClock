package com.preciseclock.lh.time

import java.io.Reader

/**
 * 时间源能给到的精度档位。
 *
 * 只靠 HTTP 响应头 `Date` 取时间的源，那个头只有秒级精度（没有毫秒位），
 * 再怎么补偿、多采样几次，误差下界也是 ±500ms；界面上要如实标出来，
 * 否则用户会以为选了「银行源」就比别的准。
 */
enum class TimePrecision {
    /** 毫秒级：NTP 四时间戳、正则抠出的毫秒时间戳、以及不联网的系统时间 */
    Exact,

    /** 秒级：只能用响应头的 Date，天生 ±500ms */
    Second,
}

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

    /**
     * 判断一个源的精度档位。
     *
     * 只要有办法拿到毫秒时间戳（NTP 报文、正则命中的毫秒数）就算精确；
     * 全都拿不到、只能退回 `Date` 头的，就是秒级。
     */
    internal fun precisionOf(isSystem: Boolean, isNtp: Boolean, hasRegex: Boolean): TimePrecision =
        if (isSystem || isNtp || hasRegex) TimePrecision.Exact else TimePrecision.Second

    /**
     * 测得的原始偏移：**不含任何延迟补偿**。
     *
     * [receivedWallMs] 必须是**收到响应头**那一刻的墙钟，不能是读完 body 之后：
     * body 下载耗时不属于网络往返，混进来会把 rtt 撑大。
     *
     * 服务器报的时间戳对应「请求到达服务器」那一刻，而这里用「收到响应」的本机时刻作基准，
     * 因此原始值会比真实偏移慢约 rtt/2，差值由 [effectiveOffset] 视开关补回。
     * 补偿只应叠加一次——这是曾经出过 bug 的地方：本函数以前直接返回含 rtt/2 的结果，
     * 调用方又按开关加了一次，默认开关开着时每个 HTTP 源都快出 rtt/2。
     */
    internal fun measuredOffset(serverMs: Long, receivedWallMs: Long): Long =
        serverMs - receivedWallMs

    /** 半程补偿后的正确偏移（供测试与推导核对，不参与运行时计算）。 */
    internal fun compensatedOffset(
        measuredOffsetMs: Long,
        rttMs: Long
    ): Long = measuredOffsetMs + rttMs / 2

    /**
     * 额外偏移 = 用户手动修正 + 可选的半程补偿。
     *
     * [manualOffsetMs] 是设置里的「自定义时差」，不是同步测得的偏移；
     * 后者存在 Clock.offsetMs 里，与本函数返回值相加后才是 Clock.now 用的总修正。
     *
     * NTP 的四时间戳算法已内含往返校正，再补一次就是重复补偿，故 NTP 源恒不叠加。
     */
    internal fun effectiveOffset(
        manualOffsetMs: Long,
        rttMs: Long,
        compensateHalfRtt: Boolean,
        isNtp: Boolean
    ): Long = manualOffsetMs + if (compensateHalfRtt && !isNtp) rttMs / 2 else 0L

    /**
     * 旧格式校准值换算：旧版本存的 offset 含半程补偿，新格式不含。
     *
     * 换算 = 旧值 - rtt/2。只对旧格式数据执行一次，执行后立即打上格式标记落库，
     * 否则每次启动都会再减一次，偏移越改越偏。
     */
    internal fun migrateLegacyOffset(legacyOffsetMs: Long, rttMs: Long): Long =
        legacyOffsetMs - rttMs / 2

    /**
     * 锚定后的当前时间：`锚点校正时间 + (当前单调时钟 - 锚点单调时钟)`。
     *
     * 为什么不用 `System.currentTimeMillis() + 偏移`：系统时钟会被 NTP/运营商/用户改动，
     * 一旦在两次同步之间跳变，偏移就会被二次叠加，显示的时间会突然跳几十到几百毫秒。
     * 单调时钟（elapsedRealtime）不受这些影响，只在每次重新校准时重新锚定一次。
     */
    internal fun anchoredNow(
        anchorCorrectedMs: Long,
        anchorElapsedMs: Long,
        elapsedNowMs: Long
    ): Long = anchorCorrectedMs + (elapsedNowMs - anchorElapsedMs)

    /** 距下一个整秒边界的毫秒数，用于把刷新对齐到秒跳变（0 表示正好在边界）。 */
    internal fun msUntilNextSecond(nowMs: Long): Long {
        val rem = nowMs % 1000L
        val r = if (rem < 0) rem + 1000L else rem
        return if (r == 0L) 0L else 1000L - r
    }

    /** 是否已同步过且已过期；`lastSyncAt <= 0` 表示没有校准，交由界面另走「尚无校准」提示。 */
    internal fun isCalibrationStale(
        lastSyncAt: Long,
        nowMs: Long,
        staleAfterMs: Long = STALE_CALIBRATION_MS
    ): Boolean = lastSyncAt > 0L && nowMs - lastSyncAt >= staleAfterMs

    /**
     * 失败红是否仍在时效内。超过校准时效的失败要让位给「过期黄」，
     * 否则一次失败后 lastError 长期不清，红点永久压制黄点（悬浮窗米粒状态点）。
     */
    internal fun errorStillFresh(lastErrorAt: Long, nowMs: Long): Boolean =
        lastErrorAt > 0L && !isCalibrationStale(lastErrorAt, nowMs)

    /**
     * 汇总一次同步中成功的样本：保留 RTT 最低的样本作为偏移结果，
     * 同时报告所有成功样本的偏移、RTT 波动范围。偏移范围大说明路径/服务器时间不稳定。
     */
    internal fun stabilityOf(samples: List<Pair<Long, Long>>): SampleStability {
        require(samples.isNotEmpty())
        val offsets = samples.map { it.first }
        val rtts = samples.map { it.second }
        return SampleStability(
            offsetRangeMs = offsets.maxOrNull()!! - offsets.minOrNull()!!,
            rttRangeMs = rtts.maxOrNull()!! - rtts.minOrNull()!!,
            count = samples.size
        )
    }

    /** RTT 最低的有效样本：延迟排队最少，作为本轮校准偏移。 */
    internal fun bestSample(samples: List<Pair<Long, Long>>): Pair<Long, Long>? =
        samples.minByOrNull { it.second }

    /** 无有效样本时给零范围、零数量，避免旧的质量指标被误显示成最新结果。 */
    internal fun stabilityOrEmpty(samples: List<Pair<Long, Long>>): SampleStability =
        if (samples.isEmpty()) SampleStability(0L, 0L, 0) else stabilityOf(samples)

    /** 悬浮窗米粒状态点档位：校时中白闪、失败红、过期黄、正常隐藏。 */
    internal enum class DotState { Hidden, Syncing, Failed, Stale }

    /**
     * 判定状态点档位。优先级：校时中 > 失败 > 过期 > 隐藏。
     * 与悬浮窗 updateSyncDot 共用同一套规则，便于单测。
     */
    internal fun dotState(
        syncing: Boolean,
        hasError: Boolean,
        lastSyncAt: Long,
        nowMs: Long
    ): DotState = when {
        syncing -> DotState.Syncing
        hasError -> DotState.Failed
        lastSyncAt > 0L && isCalibrationStale(lastSyncAt, nowMs) -> DotState.Stale
        else -> DotState.Hidden
    }

    /**
     * 同一轮样本的偏移范围仅代表「这几次测量是否一致」，不等于绝对准确度。
     * 阈值为经验展示档位：≤10ms 稳定，≤30ms 一般，>30ms 波动；
     * 少于 3 个成功样本时明确标成样本少，不用少量数据过度承诺。
     */
    internal fun syncQuality(stability: SampleStability, targetSamples: Int): SyncQuality = when {
        stability.count <= 0 -> SyncQuality.Unknown
        stability.count < minOf(3, targetSamples) -> SyncQuality.FewSamples
        stability.offsetRangeMs <= 10L -> SyncQuality.Stable
        stability.offsetRangeMs <= 30L -> SyncQuality.Fair
        else -> SyncQuality.Unstable
    }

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
