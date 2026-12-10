package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锚定单调时钟与整秒边界。
 *
 * 这两个都直接决定「看着准不准」：
 * - 显示时间如果直接取 System.currentTimeMillis()，系统校时或用户改时间时会被二次叠加、突然跳；
 * - 跳秒如果按系统时钟对齐，系统钟偏 300ms 时秒数就会早/晚 300ms 跳。
 */
class AnchoredClockTest {

    /** 锚点之后，时间按单调时钟匀速前进，与墙上时钟无关。 */
    @Test
    fun anchoredNow_advances_with_monotonic_clock() {
        // 锚定时刻：校正后 5000ms，单调时钟 1000ms
        val a = SyncSupport.anchoredNow(5000L, 1000L, 1250L)
        assertEquals(5250L, a)
    }

    /** 单调时钟没走，时间就不该变——这是锚定的意义。 */
    @Test
    fun anchoredNow_isStable_when_elapsed_unchanged() {
        assertEquals(5000L, SyncSupport.anchoredNow(5000L, 1000L, 1000L))
    }

    /**
     * 关键：系统时钟跳变不影响结果。
     * anchoredNow 的入参里根本没有墙钟，所以系统改时间时显示不会跳。
     */
    @Test
    fun anchoredNow_ignores_wallClockJumps() {
        // 同样的锚点与单调时钟，无论系统时间怎么变，算出来都一样
        val before = SyncSupport.anchoredNow(10_000L, 2_000L, 3_000L)
        val after = SyncSupport.anchoredNow(10_000L, 2_000L, 3_000L)
        assertEquals(before, after)
        assertEquals(11_000L, before)
    }

    /** 长时间运行也不会漂：10 分钟后只取决于单调时钟差值。 */
    @Test
    fun anchoredNow_staysExact_afterLongRun() {
        val tenMinutes = 10 * 60 * 1000L
        assertEquals(
            1_000_000L + tenMinutes,
            SyncSupport.anchoredNow(1_000_000L, 5_000L, 5_000L + tenMinutes)
        )
    }

    // ---------- 整秒边界 ----------

    @Test
    fun nextSecond_atBoundary_isZero() {
        assertEquals(0L, SyncSupport.msUntilNextSecond(1_700_000_000_000L))
    }

    @Test
    fun nextSecond_midSecond_returnsRemainder() {
        // 整秒后 250ms → 还差 750ms 到下一个整秒
        assertEquals(750L, SyncSupport.msUntilNextSecond(1_700_000_000_250L))
    }

    @Test
    fun nextSecond_neverReturnsFullSecond() {
        // 差 1ms 时结果应是 1，而不是 1000（否则会漏掉整整一秒的跳变）
        assertEquals(1L, SyncSupport.msUntilNextSecond(1_700_000_000_999L))
    }

    @Test
    fun nextSecond_isAlwaysInRange() {
        for (offset in 0L until 1000L step 37L) {
            val v = SyncSupport.msUntilNextSecond(1_700_000_000_000L + offset)
            assertTrue("offset=$offset -> $v", v in 0L..999L)
        }
    }

    /** 负时间戳也不能算出负数延迟。 */
    @Test
    fun nextSecond_handlesNegativeEpoch() {
        val v = SyncSupport.msUntilNextSecond(-250L)
        assertTrue("got $v", v in 0L..999L)
    }
}