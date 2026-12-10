package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 时间源的精度档位判定。
 *
 * 只靠响应头 `Date` 的源天生只有秒级精度（那个头没有毫秒位），
 * 界面要据此标注，否则用户会以为「银行源」和 NTP 一样准。
 */
class TimePrecisionTest {

    @Test
    fun ntpSource_isExact() {
        // NTP 报文里的时间戳带小数部分，是毫秒级的
        assertEquals(TimePrecision.Exact, SyncSupport.precisionOf(isSystem = false, isNtp = true, hasRegex = false))
    }

    @Test
    fun systemSource_isExact() {
        // 不联网，直接用本机时钟
        assertEquals(TimePrecision.Exact, SyncSupport.precisionOf(isSystem = true, isNtp = false, hasRegex = false))
    }

    @Test
    fun httpSourceWithRegex_isExact() {
        // 正则可以抠出 13 位毫秒时间戳
        assertEquals(TimePrecision.Exact, SyncSupport.precisionOf(isSystem = false, isNtp = false, hasRegex = true))
    }

    @Test
    fun httpSourceWithoutRegex_isSecondPrecision() {
        // 只能退到 Date 头：京东、云闪付、中行这些内置源属于这一类
        assertEquals(TimePrecision.Second, SyncSupport.precisionOf(isSystem = false, isNtp = false, hasRegex = false))
    }

    @Test
    fun ntpWins_overMissingRegex() {
        // NTP 源本来就没有正则，不能因此被判成秒级
        assertEquals(TimePrecision.Exact, SyncSupport.precisionOf(isSystem = false, isNtp = true, hasRegex = false))
    }
}
