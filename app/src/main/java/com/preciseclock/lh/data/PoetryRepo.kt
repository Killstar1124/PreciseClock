package com.preciseclock.lh.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 今日诗词数据源（对齐用户给的 jinrishici v2 JS-SDK）：
 *   GET https://v2.jinrishici.com/one.json?client=browser-sdk/1.2[&X-User-Token=...]
 * 返回 data.content 为诗句，data.origin.title/author/dynasty 为出处。
 * token 首次由服务端下发，后续带上可命中服务端缓存；仅进程内缓存即可。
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

    /**
     * 拉取一句诗词。apiBase 为空时用默认地址；失败返回 null，由调用方回退本地。
     */
    suspend fun fetch(apiBase: String = DEFAULT_API): Poem? = withContext(Dispatchers.IO) {
        try {
            val sep = if (apiBase.contains("?")) "&" else "?"
            var url = "$apiBase${sep}client=$CLIENT"
            val t = token
            if (!t.isNullOrBlank()) url += "&X-User-Token=$t"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "PreciseClock/2.51 (jinrishici v2)")
            }
            val code = conn.responseCode
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            if (code != 200) {
                Log.w("PoetryRepo", "fetch http $code")
                return@withContext null
            }
            val json = JSONObject(body)
            if (json.optString("status") != "success") {
                Log.w("PoetryRepo", "fetch status=${json.optString("status")} msg=${json.optString("errMessage")}")
                return@withContext null
            }
            json.optString("token").takeIf { it.isNotBlank() }?.let { token = it }
            val data = json.optJSONObject("data") ?: return@withContext null
            val content = data.optString("content").trim()
            if (content.isEmpty()) return@withContext null
            val origin = data.optJSONObject("origin")
            Poem(
                content = content,
                title = origin?.optString("title")?.trim(),
                author = origin?.optString("author")?.trim(),
                dynasty = origin?.optString("dynasty")?.trim(),
            )
        } catch (e: Exception) {
            Log.w("PoetryRepo", "fetch fail: ${e.message}")
            null
        }
    }

    /** 本地兜底：-random 一句内置诗词。 */
    fun local(): Poem = Poem(content = QuotesData.list.random())
}
