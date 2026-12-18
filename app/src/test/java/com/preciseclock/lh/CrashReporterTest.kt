package com.preciseclock.lh

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 崩溃日志截断：超长时按字符边界切，不能切出 U+FFFD 乱码。 */
class CrashReporterTest {

    @Test
    fun shortTextUntouched() {
        val s = "崩溃于中文 123"
        assertTrue(CrashReporter.capSize(s).startsWith(s))
        assertFalse(CrashReporter.capSize(s).contains("截断"))
    }

    @Test
    fun longChineseTextHasNoReplacementChar() {
        // 每字符 3 字节，构造远超 256KB 的中文串，截断处必须落在完整码点上。
        val long = "崩".repeat(100_000)
        val capped = CrashReporter.capSize(long)
        assertFalse("截断结果不应含 U+FFFD 替换字符", capped.contains('\uFFFD'))
        assertTrue(capped.contains("截断"))
    }

    @Test
    fun longAsciiTextCapped() {
        val capped = CrashReporter.capSize("a".repeat(400_000))
        assertTrue(capped.contains("截断"))
        assertTrue(capped.length < 400_000)
    }
}
