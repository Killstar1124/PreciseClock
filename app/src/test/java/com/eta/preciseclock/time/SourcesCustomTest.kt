package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 自定义时间源的校验与归一化（纯逻辑，不依赖 Context / JSON）：
 * 坏条目丢弃、id 兜底去重、正则空白归空。
 */
class SourcesCustomTest {

    @Test
    fun validEntry_keepsIdNameUrlAndRegex() {
        val out = Sources.normalizeCustomSources(
            listOf(
                Sources.RawCustomSource("我的源", "https://example.com", "\"t\"(\\d+)", "abc")
            )
        )
        assertEquals(1, out.size)
        val ep = out.single()
        assertEquals("custom_abc", ep.id)
        assertEquals("我的源", ep.label)
        assertEquals("https://example.com", ep.url)
        assertEquals("\"t\"(\\d+)", ep.regex)
        assertEquals(true, ep.custom)
    }

    @Test
    fun blankNameOrUrl_isDropped() {
        val out = Sources.normalizeCustomSources(
            listOf(
                Sources.RawCustomSource("", "https://a.com", null, "x"),
                Sources.RawCustomSource("  ", "https://a.com", null, "y"),
                Sources.RawCustomSource("有名", "", null, "z"),
                Sources.RawCustomSource("有名", "   ", null, "w")
            )
        )
        assertEquals(0, out.size)
    }

    @Test
    fun blankRegex_becomesNull() {
        val out = Sources.normalizeCustomSources(
            listOf(Sources.RawCustomSource("源", "https://a.com", "   ", "r"))
        )
        assertNull(out.single().regex)
    }

    @Test
    fun missingId_getsFallbackAndIsPrefixed() {
        val out = Sources.normalizeCustomSources(
            listOf(Sources.RawCustomSource("源", "https://a.com", null, "")),
            fallbackId = { "xyz" }
        )
        assertEquals("custom_xyz", out.single().id)
    }

    @Test
    fun duplicateBlankIds_getDistinctSuffixes() {
        val seq = mutableListOf("a", "a", "a")
        val out = Sources.normalizeCustomSources(
            listOf(
                Sources.RawCustomSource("甲", "https://a.com", null, null),
                Sources.RawCustomSource("乙", "https://b.com", null, null),
                Sources.RawCustomSource("丙", "https://c.com", null, null)
            ),
            fallbackId = { seq.removeAt(0) }
        )
        assertEquals(listOf("custom_a", "custom_a_1", "custom_a_2"), out.map { it.id })
    }

    @Test
    fun fieldsAreTrimmed() {
        val out = Sources.normalizeCustomSources(
            listOf(Sources.RawCustomSource("  名  ", "  https://a.com  ", null, "  id  "))
        )
        val ep = out.single()
        assertEquals("名", ep.label)
        assertEquals("https://a.com", ep.url)
        assertEquals("custom_id", ep.id)
    }
}
