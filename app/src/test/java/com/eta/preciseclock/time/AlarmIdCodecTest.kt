package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 已排闹钟清单的编码：删除事件后要靠这张清单把闹钟收回来，
 * 所以「存进去再读出来必须一模一样」是硬要求——尤其是备份导入来的古怪 id。
 */
class AlarmIdCodecTest {

    @Test
    fun roundTrip_keepsPlainIds() {
        val ids = listOf("evt_1700000000000_abc123", "evt_1700000001000_def456")
        assertEquals(ids.toSet(), AlarmIdCodec.decode(AlarmIdCodec.encode(ids)))
    }

    @Test
    fun emptyList_encodesToEmptyAndDecodesToEmpty() {
        assertEquals("", AlarmIdCodec.encode(emptyList()))
        assertTrue(AlarmIdCodec.decode("").isEmpty())
        assertTrue(AlarmIdCodec.decode(null).isEmpty())
    }

    @Test
    fun newlineInId_survivesRoundTrip() {
        // 备份里的事件 id 是任意字符串，含换行时不能被当成两条
        val ids = listOf("evt\nwith\nnewlines")
        assertEquals(ids.toSet(), AlarmIdCodec.decode(AlarmIdCodec.encode(ids)))
    }

    @Test
    fun backslashInId_survivesRoundTrip() {
        val ids = listOf("evt\\with\\backslash", "evt\\n looksLikeEscape")
        assertEquals(ids.toSet(), AlarmIdCodec.decode(AlarmIdCodec.encode(ids)))
    }

    @Test
    fun duplicateIds_collapse() {
        val ids = listOf("dup", "dup", "other")
        assertEquals(setOf("dup", "other"), AlarmIdCodec.decode(AlarmIdCodec.encode(ids)))
    }

    @Test
    fun emptyIdIsDropped() {
        // 空 id 会解出一条空行，读回来时必须被忽略，否则清单里会多一个永远对不上的条目
        assertEquals(setOf("real"), AlarmIdCodec.decode(AlarmIdCodec.encode(listOf("", "real"))))
    }

    @Test
    fun decode_skipsBlankLines() {
        assertEquals(setOf("a", "b"), AlarmIdCodec.decode("a\n\nb\n"))
    }

    @Test
    fun decode_keepsUnknownEscapeLiteral() {
        // 存储被手改过（\t 之类）时原样保留，不能让整张清单解码失败
        assertEquals(setOf("x\\ty"), AlarmIdCodec.decode("x\\ty"))
    }
}
