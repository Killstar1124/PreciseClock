package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 服务端时间戳长度归一化：10 位秒级补毫秒，13 位毫秒原样保留。
 */
class ClockTest {

    @Test
    fun tenDigitSeconds_areScaledToMillis() {
        // 1700000000 是秒级时间戳
        assertEquals(1_700_000_000_000L, Clock.normalizeEpochMs(1_700_000_000L))
    }

    @Test
    fun thirteenDigitMillis_keptAsIs() {
        assertEquals(1_700_000_000_123L, Clock.normalizeEpochMs(1_700_000_000_123L))
    }

    @Test
    fun smallValues_areTreatedAsSeconds() {
        // 极小的相对值也按秒级口径 ×1000，与解析路径保持一致
        assertEquals(5_000L, Clock.normalizeEpochMs(5L))
    }
}
