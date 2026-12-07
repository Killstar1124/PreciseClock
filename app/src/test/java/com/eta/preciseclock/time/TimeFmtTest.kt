package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 格式化器的纯逻辑护栏：毫秒段是否保留、空格式回退、相对时长分级。
 * 不依赖设备，跑在 JVM 上即可回归。
 */
class TimeFmtTest {

    private val fixedMs = 1_700_000_000_123L

    @Test
    fun format_millis_keepsThreeDigitSegment() {
        val out = TimeFmt.format(fixedMs, "HH:mm:ss.SSS")
        assertTrue("毫秒格式应输出 时:分:秒.毫秒，实际：$out",
            out.matches(Regex("\\d{2}:\\d{2}:\\d{2}\\.\\d{3}")))
    }

    @Test
    fun format_blankPattern_fallsBackToDefaultWithMillis() {
        val out = TimeFmt.format(fixedMs, "")
        assertTrue("空格式应回退到默认的毫秒格式，实际：$out",
            out.matches(Regex("\\d{2}:\\d{2}:\\d{2}\\.\\d{3}")))
    }

    @Test
    fun format_secondsOnly_dropsDot() {
        val out = TimeFmt.format(fixedMs, "HH:mm:ss")
        assertTrue("秒级格式不应带小数点，实际：$out", out.matches(Regex("\\d{2}:\\d{2}:\\d{2}")))
        assertTrue(!out.contains('.'))
    }

    @Test
    fun signed_zero_isPlainMs() {
        assertEquals("0ms", TimeFmt.signed(0L))
    }

    @Test
    fun signed_millisecondsKeepSign() {
        assertEquals("+500ms", TimeFmt.signed(500L))
        assertEquals("-500ms", TimeFmt.signed(-500L))
    }

    @Test
    fun signed_belowMinuteUsesSeconds() {
        assertEquals("+1.50s", TimeFmt.signed(1_500L))
        assertEquals("-1.50s", TimeFmt.signed(-1_500L))
    }

    @Test
    fun signed_atOrAboveMinuteUsesMinutes() {
        assertEquals("+1.50min", TimeFmt.signed(90_000L))
        assertEquals("-1.50min", TimeFmt.signed(-90_000L))
    }
}
