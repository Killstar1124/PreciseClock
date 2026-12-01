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
 *
 * 优先走 REST API（能拿到发布说明）；匿名 API 有每小时 60 次的限额，
 * 手机运营商 NAT 出口常被共享打满，遇到 403/429 就回退到网页重定向
 * （/releases/latest 会 302 到最新 tag 页，不占 API 额度）。
 */
object Updater {

    private const val OWNER = "Killstar1124"
    private const val REPO = "PreciseClock"
    private const val UA = "PreciseClock-Updater"

    data class Release(
        val tag: String,
        val name: String,
        val pageUrl: String,
        val notes: String
    )

    suspend fun latest(): Result<Release> = withContext(Dispatchers.IO) {
        val api = runCatching { apiLatest() }
        api.getOrNull()?.let { return@withContext it }

        // API 不可用（限流 / 网络异常等）时走网页重定向兜底
        runCatching { webLatest() }.getOrElse { e ->
            Log.w("PreciseClock", "update check fail: ${e.message}")
            Result.failure(e)
        }
    }

    private fun apiLatest(): Result<Release> {
        val url = URL("https://api.github.com/repos/$OWNER/$REPO/releases/latest")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", UA)
        }
        val code = conn.responseCode
        if (code == 404) {
            conn.disconnect()
            return Result.failure(IllegalStateException("仓库还没有发布 Release"))
        }
        if (code == 403 || code == 429) {
            conn.disconnect()
            // 限流：交给网页兜底，不当成最终失败
            throw IllegalStateException("API rate limited ($code)")
        }
        if (code !in 200..299) {
            conn.disconnect()
            return Result.failure(IllegalStateException("HTTP $code"))
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = JSONObject(body)
        val tag = json.optString("tag_name").ifBlank { "latest" }
        val name = json.optString("name").ifBlank { tag }
        val pageUrl = json.optString("html_url").ifBlank {
            "https://github.com/$OWNER/$REPO/releases/latest"
        }
        val notes = json.optString("body").take(600)
        return Result.success(Release(tag, name, pageUrl, notes))
    }

    private fun webLatest(): Result<Release> {
        val conn = (URL("https://github.com/$OWNER/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("User-Agent", UA)
        }
        val code = conn.responseCode
        val loc = conn.getHeaderField("Location")
        conn.disconnect()

        if (code == 404) {
            return Result.failure(IllegalStateException("仓库还没有发布 Release"))
        }
        if (loc.isNullOrBlank()) {
            return Result.failure(IllegalStateException("HTTP $code"))
        }
        // Location 形如 https://github.com/.../releases/tag/v1.25
        val tag = loc.substringAfterLast("/tag/").ifBlank { "latest" }
        return Result.success(
            Release(
                tag = tag,
                name = tag,
                pageUrl = loc,
                notes = ""
            )
        )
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
