package com.eta.preciseclock.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新检查的版本比较护栏。
 *
 * 之前按 '.' 和 '-' 一刀切再取数字，预发布号会被当成额外段：
 * 「1.34-rc03」被解析成 1.34.3，比 1.34 还「新」，会导致 rc 包覆盖正式版提示。
 */
class UpdaterTest {

    @Test
    fun newerByMajor() {
        assertTrue(Updater.isNewer("1.35", "1.34"))
        assertTrue(Updater.isNewer("2.0", "1.99"))
    }

    @Test
    fun equalIsNotNewer() {
        assertFalse(Updater.isNewer("1.34", "1.34"))
        assertFalse(Updater.isNewer("v1.34", "1.34"))
    }

    @Test
    fun olderIsNotNewer() {
        assertFalse(Updater.isNewer("1.33", "1.34"))
        assertFalse(Updater.isNewer("1.9", "1.34"))
    }

    @Test
    fun prereleaseIsOlderThanSameRelease() {
        assertFalse(Updater.isNewer("1.34-rc03", "1.34"))
        assertTrue(Updater.isNewer("1.34", "1.34-rc03"))
    }

    @Test
    fun prereleaseOrderBySequence() {
        assertTrue(Updater.isNewer("1.34-rc05", "1.34-rc03"))
        assertFalse(Updater.isNewer("1.34-rc03", "1.34-rc05"))
        // 数字段更大的预发布仍然更新
        assertTrue(Updater.isNewer("1.35-rc01", "1.34"))
    }

    @Test
    fun garbageDoesNotThrow() {
        assertFalse(Updater.isNewer("", "1.34"))
        assertFalse(Updater.isNewer("abc", "1.34"))
    }

    @Test
    fun numericStripsPrefix() {
        assertTrue(Updater.numeric("v1.34") == "1.34")
        assertTrue(Updater.numeric("  V1.34 ") == "1.34")
    }

    @Test
    fun truncatePlainText() {
        assertEquals("abc", Updater.truncateJsonText("abcdef", 3))
        assertEquals("abcdef", Updater.truncateJsonText("abcdef", 600))
    }

    @Test
    fun truncateDoesNotSplitEmojiSurrogatePair() {
        // 😀 是 U+1F600，占两个 UTF-16 位；切到第 4 位时高代理落在末尾，必须回退一位。
        val s = "abc😀def"
        val out = Updater.truncateJsonText(s, 4)
        assertEquals("abc", out)
        assertFalse(out.lastOrNull()?.let { java.lang.Character.isHighSurrogate(it) } == true)
    }

    @Test
    fun truncateKeepsCjkChars() {
        val out = Updater.truncateJsonText("时间源校准完成", 4)
        assertEquals("时间源校", out)
    }
}
