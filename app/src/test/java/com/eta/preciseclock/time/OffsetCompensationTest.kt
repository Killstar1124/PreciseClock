package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 偏移与补偿的计算。
 *
 * 这两处都出过「不报错、只是悄悄偏几十毫秒」的问题，只能靠用例钉住：
 * - rtt 混入 body 下载耗时 → 补偿量被放大；
 * - 补偿既在同步里加、又在设置开关里加 → 打开开关就重复补偿。
 *
 * 场景：本机 t0=1000 发请求，服务器在收到时自己的钟是 5000，
 * 单程 50ms、往返 100ms，本机在 1100 收到响应。
 * 正确总偏移 = 5000 + 100/2 - 1100 = 3950。
 */
class OffsetCompensationTest {

    /** 原始偏移不含补偿：服务器时间戳 - 收到时刻。 */
    @Test
    fun measuredOffset_is_plain_difference() {
        assertEquals(3900L, SyncSupport.measuredOffset(5000L, 1100L))
    }

    /** 半程补偿把原始偏移推到正确值。 */
    @Test
    fun compensatedOffset_adds_half_rtt() {
        assertEquals(3950L, SyncSupport.compensatedOffset(3900L, 100L))
    }

    /** rtt 变大时补偿量随之变大。 */
    @Test
    fun compensation_grows_by_half_of_rtt() {
        val slow = SyncSupport.compensatedOffset(3900L, 200L)
        val fast = SyncSupport.compensatedOffset(3900L, 100L)
        assertEquals(50L, slow - fast)
    }

    // ---------- 补偿只加一次 ----------

    @Test
    fun compensation_adds_half_rtt_when_enabled() {
        assertEquals(50L, SyncSupport.effectiveOffset(0L, 100L, compensateHalfRtt = true, isNtp = false))
    }

    @Test
    fun compensation_adds_nothing_when_disabled() {
        assertEquals(0L, SyncSupport.effectiveOffset(0L, 100L, compensateHalfRtt = false, isNtp = false))
    }

    /** NTP 的四时间戳算法已内含往返校正，无论开关如何都不能再叠一次。 */
    @Test
    fun compensation_never_applies_to_ntp() {
        assertEquals(0L, SyncSupport.effectiveOffset(0L, 100L, compensateHalfRtt = true, isNtp = true))
    }

    /** 用户手动修正与补偿是相加关系，互不覆盖。 */
    @Test
    fun manual_offset_is_added_on_top_of_compensation() {
        assertEquals(1050L, SyncSupport.effectiveOffset(1000L, 100L, compensateHalfRtt = true, isNtp = false))
        assertEquals(1000L, SyncSupport.effectiveOffset(1000L, 100L, compensateHalfRtt = false, isNtp = false))
    }

    @Test
    fun negative_manual_offset_works() {
        assertEquals(-950L, SyncSupport.effectiveOffset(-1000L, 100L, compensateHalfRtt = true, isNtp = false))
    }

    /**
     * 关键回归：Clock.now = 墙钟 + offsetMs + extraMs。
     * offsetMs 是原始偏移、extraMs 是手动修正 + 一次补偿，两者相加必须等于正确值 3950，
     * 而不是 4000（重复补偿的结果）。
     */
    @Test
    fun total_correction_does_not_double_count() {
        val measured = SyncSupport.measuredOffset(5000L, 1100L)                 // 3900
        val extra = SyncSupport.effectiveOffset(0L, 100L, true, isNtp = false) // 50
        assertEquals(3950L, measured + extra)
    }

    /** 关掉开关时不做补偿：总偏移就是原始测得值。 */
    @Test
    fun total_correction_without_compensation_is_plain_measured() {
        val measured = SyncSupport.measuredOffset(5000L, 1100L)
        val extra = SyncSupport.effectiveOffset(0L, 100L, false, isNtp = false)
        assertEquals(measured, measured + extra)
    }
}
