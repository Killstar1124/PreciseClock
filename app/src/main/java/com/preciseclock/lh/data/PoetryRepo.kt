package com.preciseclock.lh.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 一言数据源：按返回 JSON 的字段自动识别来源，支持三种公开接口，
 * 任意自定义地址只要返回这三类结构之一即可，无需在 UI 里选类型。
 *
 *  1) 今日诗词 v2（默认）GET https://v2.jinrishici.com/one.json
 *     status=="success" -> data.content，出处 data.origin.{title,author,dynasty}
 *     token 首次下发、后续带上可命中缓存；仅进程内缓存。
 *  2) 今日诗词 v1 GET https://v1.jinrishici.com/all.json
 *     content + origin(字符串) + author + category
 *  3) Hitokoto 一言 GET https://v1.hitokoto.cn/
 *     hitokoto + from + from_who
 */
object PoetryRepo {

    data class Poem(
        val content: String,
        val title: String? = null,
        val author: String? = null,
        val dynasty: String? = null,
    ) {
        /** 卡片上显示的出处，如「唐代 · 韩偓 · 已凉」 */
        val origin: String?
            get() = listOfNotNull(dynasty, author, title)
                .filter { it.isNotBlank() }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(" · ")
    }

    private const val DEFAULT_API = "https://v2.jinrishici.com/one.json"
    private const val CLIENT = "browser-sdk/1.2"
    @Volatile
    private var token: String? = null

    /** 常用公开一言接口，供设置页快捷选择。 */
    data class ApiPreset(val name: String, val url: String)
    val PRESETS = listOf(
        ApiPreset("今日诗词 v2", "https://v2.jinrishici.com/one.json"),
        ApiPreset("今日诗词 v1", "https://v1.jinrishici.com/all.json"),
        ApiPreset("一言 Hitokoto", "https://v1.hitokoto.cn/"),
        ApiPreset("一言·文学", "https://v1.hitokoto.cn/?c=d"),
        ApiPreset("一言·诗词", "https://v1.hitokoto.cn/?c=i"),
    )

    /**
     * 拉取一句一言。apiBase 为空时用默认地址；失败返回 null，由调用方回退本地。
     * 仅今日诗词 v2 地址附带 client / token 参数，其它源直连。
     */
    suspend fun fetch(apiBase: String = DEFAULT_API): Poem? = withContext(Dispatchers.IO) {
        try {
            // 只有今日诗词 v2 认 client / token 参数，别的源带上反而可能被拒。
            val isV2 = apiBase.contains("v2.jinrishici.com") || apiBase == DEFAULT_API
            var url = apiBase
            if (isV2) {
                val sep = if (apiBase.contains("?")) "&" else "?"
                url += "${sep}client=$CLIENT"
                val t = token
                if (!t.isNullOrBlank()) url += "&X-User-Token=$t"
            }
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "PreciseClock/2.51 (yiyan)")
            }
            // try/finally 保证任何异常（网络中断、非 2xx 时 inputStream 抛错）都断开连接；
            // 先判 code 再读流，避免非 200 响应体直接抛异常被外层 catch 吞成"unknown"。
            val body = try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    Log.w("PoetryRepo", "fetch http $code")
                    return@withContext null
                }
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val json = JSONObject(body)

            // 按字段识别来源，逐一尝试。
            parseV2(json)?.let { return@withContext it }
            parseV1(json)?.let { return@withContext it }
            parseHitokoto(json)?.let { return@withContext it }
            Log.w("PoetryRepo", "fetch unknown schema: ${body.take(120)}")
            null
        } catch (e: Exception) {
            Log.w("PoetryRepo", "fetch fail: ${e.message}")
            null
        }
    }

    /** 今日诗词 v2：status=success + data.content + data.origin{}。 */
    internal fun parseV2(json: JSONObject): Poem? {
        if (json.optString("status") != "success") return null
        json.optString("token").takeIf { it.isNotBlank() }?.let { token = it }
        val data = json.optJSONObject("data") ?: return null
        val content = data.optString("content").trim()
        if (content.isEmpty()) return null
        val origin = data.optJSONObject("origin")
        return Poem(
            content = content,
            title = origin?.optString("title")?.trim(),
            author = origin?.optString("author")?.trim(),
            dynasty = origin?.optString("dynasty")?.trim(),
        )
    }

    /** 今日诗词 v1：顶层 content + origin(字符串) + author。 */
    internal fun parseV1(json: JSONObject): Poem? {
        val content = json.optString("content").trim()
        if (content.isEmpty()) return null
        val origin = json.optString("origin").trim().takeIf { it.isNotEmpty() }
        val author = json.optString("author").trim().takeIf { it.isNotEmpty() }
        // v1 的 origin 本身已是「蝶恋花·又到绿杨曾折处」这类标题，塞进 title 即可。
        if (origin == null && author == null) return null
        return Poem(content = content, title = origin, author = author)
    }

    /** Hitokoto：hitokoto + from + from_who。 */
    internal fun parseHitokoto(json: JSONObject): Poem? {
        val content = json.optString("hitokoto").trim()
        if (content.isEmpty()) return null
        val from = json.optString("from").trim().takeIf { it.isNotEmpty() }
        val fromWho = json.optString("from_who").trim().takeIf { it.isNotEmpty() }
        // 出处拼成「from_who · from」，避免和诗词的「朝代·作者·标题」混淆时缺字段。
        val author = listOfNotNull(fromWho, from).joinToString(" · ").takeIf { it.isNotEmpty() }
        return Poem(content = content, author = author)
    }

    /**
     * 本地兜底：从内置诗句随机取一句。
     * 传入 [exclude] 时排除上一句，避免连点「换一句」抽到同一句看起来没反应。
     */
    fun local(exclude: String? = null): Poem {
        val pool = if (exclude == null || QuotesData.list.size <= 1) {
            QuotesData.list
        } else {
            QuotesData.list.filter { it != exclude }.ifEmpty { QuotesData.list }
        }
        return Poem(content = pool.random())
    }
}
