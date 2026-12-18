package com.preciseclock.lh.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 一言三来源解析：用真实返回样例验证字段适配，避免"换了地址其实回退本地"。 */
class PoetryRepoTest {

    @Test
    fun parsesJinrishiciV2() {
        val json = JSONObject(
            """{"data":{"content":"千里黄云白日曛，北风吹雁雪纷纷。","origin":{"title":"别董大二首","dynasty":"唐代","author":"高适"}},"status":"success","token":"abc"}"""
        )
        val poem = PoetryRepo.parseV2(json)!!
        assertEquals("千里黄云白日曛，北风吹雁雪纷纷。", poem.content)
        assertEquals("唐代 · 高适 · 别董大二首", poem.origin)
    }

    @Test
    fun parsesJinrishiciV1() {
        val json = JSONObject(
            """{"content":"明日客程还几许，沾衣况是新寒雨。","origin":"蝶恋花·又到绿杨曾折处","author":"纳兰性德","category":"古诗文"}"""
        )
        val poem = PoetryRepo.parseV1(json)!!
        assertEquals("明日客程还几许，沾衣况是新寒雨。", poem.content)
        assertEquals("蝶恋花·又到绿杨曾折处", poem.title)
        assertEquals("纳兰性德", poem.author)
    }

    @Test
    fun parsesHitokoto() {
        val json = JSONObject(
            """{"hitokoto":"宇宙中的原子并不会湮灭，而我们，也终究会在一起。","from":"Lawrence Krauss","from_who":"Lawrence Krauss"}"""
        )
        val poem = PoetryRepo.parseHitokoto(json)!!
        assertEquals("宇宙中的原子并不会湮灭，而我们，也终究会在一起。", poem.content)
        assertTrue(poem.origin!!.contains("Lawrence Krauss"))
    }

    @Test
    fun hitokotoWithoutFromStillYieldsContent() {
        val json = JSONObject("""{"hitokoto":"实室有正弦，虚室有余闲。","from":"网络","from_who":null}""")
        val poem = PoetryRepo.parseHitokoto(json)!!
        assertEquals("实室有正弦，虚室有余闲。", poem.content)
    }

    @Test
    fun v2RejectsNonSuccess() {
        val json = JSONObject("""{"status":"error","errMessage":"bad"}""")
        assertNull(PoetryRepo.parseV2(json))
    }

    @Test
    fun localExcludesPrevious() {
        val first = PoetryRepo.local()
        // 连抽 30 次都不应再抽到刚给过的那句（内置池远大于 1）。
        repeat(30) {
            assertNotEquals(first.content, PoetryRepo.local(exclude = first.content).content)
        }
    }
}
