package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

/**
 * 服务端时间戳长度归一化：10 位秒级补毫秒，13 位毫秒原样保留。
 */
class ClockTest {

    @Test
    fun tenDigitSeconds_areScaledToMillis() {
        // 1700000000 是秒级时间戳
        assertEquals(1_700_000_000_000L, SyncSupport.normalizeEpochMs(1_700_000_000L))
    }

    @Test
    fun thirteenDigitMillis_keptAsIs() {
        assertEquals(1_700_000_000_123L, SyncSupport.normalizeEpochMs(1_700_000_000_123L))
    }

    @Test
    fun smallValues_areTreatedAsSeconds() {
        // 极小的相对值也按秒级口径 ×1000，与解析路径保持一致
        assertEquals(5_000L, SyncSupport.normalizeEpochMs(5L))
    }

    // ---------- 响应读取上限 ----------

    @Test
    fun readLimited_stopsAtMaxChars() {
        val body = "x".repeat(10_000)
        val read = SyncSupport.readLimited(StringReader(body), 4096)
        assertEquals(4096, read.length)
    }

    @Test
    fun readLimited_keepsShortBodyIntact() {
        val body = "{\"t\":\"1700000000123\"}"
        assertEquals(body, SyncSupport.readLimited(StringReader(body), 4096))
    }

    @Test
    fun readLimited_handlesEmptyStream() {
        assertEquals("", SyncSupport.readLimited(StringReader(""), 4096))
    }

    // ---------- 校准新鲜度 ----------

    @Test
    fun calibration_withinWindow_isFresh() {
        val now = 1_800_000_000_000L
        assertFalse(SyncSupport.isCalibrationStale(now - 60_000L, now))
    }

    @Test
    fun calibration_olderThanSixHours_isStale() {
        val now = 1_800_000_000_000L
        assertTrue(SyncSupport.isCalibrationStale(now - SyncSupport.STALE_CALIBRATION_MS, now))
    }

    @Test
    fun calibration_neverSynced_isNotStaleButUnknown() {
        // 0 表示「没有校准记录」，由 UI 走另一条提示，不当成过期
        assertFalse(SyncSupport.isCalibrationStale(0L, 1_800_000_000_000L))
    }
}
