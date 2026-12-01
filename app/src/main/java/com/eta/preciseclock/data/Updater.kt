package com.eta.preciseclock.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 检查更新：读 GitHub Releases 的最新一条。
 * 不下载、不安装，只把「有新版本 + 发布页链接」交回给界面，由用户点开自己装。
 */
object Updater {

    private const val OWNER = "Killstar1124"
    private const val REPO = "PreciseClock"

    data class Release(
        val tag: String,
        val name: String,
        val pageUrl: String,
        val notes: String
    )

    suspend fun latest(): Result<Release> = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://api.github.com/repos/$OWNER/$REPO/releases/latest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PreciseClock-Updater")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext Result.failure(
                    IllegalStateException(if (code == 404) "仓库还没有发布 Release" else "HTTP $code")
                )
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(body)
            val tag = json.optString("tag_name").ifBlank { "latest" }
            val name = json.optString("name").ifBlank { tag }
            val pageUrl = json.optString("html_url")
            val notes = json.optString("body").take(600)
            Result.success(Release(tag, name, pageUrl, notes))
        } catch (e: Exception) {
            Log.w("PreciseClock", "update check fail: ${e.message}")
            Result.failure(e)
        }
    }

    /** 把 "v1.10" / "1.10" 这类 tag 归一成可比较的数字串 */
    fun numeric(tag: String): String = tag.trim().removePrefix("v").removePrefix("V")

    /** a 比 b 新则返回 true */
    fun isNewer(a: String, b: String): Boolean {
        val pa = numeric(a).split('.', '-').mapNotNull { it.toIntOrNull() }
        val pb = numeric(b).split('.', '-').mapNotNull { it.toIntOrNull() }
        if (pa.isEmpty() || pb.isEmpty()) return false
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
