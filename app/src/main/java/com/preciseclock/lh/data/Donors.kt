package com.preciseclock.lh.data

// 捐赠名单：唯一数据源是仓库 donors.json，每次进入页面自动拉取最新。
// 不做任何硬编码名单；拉取成功写入磁盘缓存，失败时读上次成功拉取的真实缓存，
// 从没有过缓存才返回空（界面提示加载失败）。显示的永远是真实拉取过的数据。

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.time.LocalDate
import java.net.HttpURLConnection
import java.net.URL

data class Donor(
    val name: String,
    val message: String,
    val amount: String,
    val date: String,
)

@android.annotation.SuppressLint("StaticFieldLeak")
object Donors {

    /** 捐赠名单数据源：仓库根目录 donors.json，多镜像依次尝试，任一成功即用。 */
    private val REMOTE_URLS = listOf(
        "https://gh-proxy.com/https://raw.githubusercontent.com/Killstar1124/PreciseClock/main/donors.json",
        "https://fastly.jsdelivr.net/gh/Killstar1124/PreciseClock@main/donors.json",
        "https://gcore.jsdelivr.net/gh/Killstar1124/PreciseClock@main/donors.json",
        "https://ghproxy.net/https://raw.githubusercontent.com/Killstar1124/PreciseClock/main/donors.json",
        "https://raw.githubusercontent.com/Killstar1124/PreciseClock/main/donors.json",
        "https://cdn.jsdelivr.net/gh/Killstar1124/PreciseClock@main/donors.json",
    )

    private const val PREFS = "precise_clock_donors"
    private const val KEY_CACHE = "cache_json"
    private const val KEY_LAST_REFRESH_DATE = "last_refresh_date"

    private var appCtx: Context? = null

    /** 当前名单，UI 订阅它只读显示。 */
    private val _list = MutableStateFlow<List<Donor>>(emptyList())
    val list: StateFlow<List<Donor>> = _list

    /** 进程启动时传入上下文，并从磁盘缓存恢复名单供页面立即显示。 */
    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        _list.value = loadCache()
    }

    /**
     * 每天首次打开 App 时刷新一次：跨天则拉取最新并写缓存，同一天直接跳过。
     * 由 Application.onCreate 调用（异步），页面只订阅 [list]。
     */
    suspend fun refreshIfNewDay() = withContext(Dispatchers.IO) {
        val ctx = appCtx ?: return@withContext
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        if (sp.getString(KEY_LAST_REFRESH_DATE, null) == today) return@withContext
        // 走到这里说明今天还没刷新过：尝试拉取。
        for (url in REMOTE_URLS) {
            val parsed = runCatching { fetchOne(url) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                saveCache(parsed)
                _list.value = parsed
                sp.edit { putString(KEY_LAST_REFRESH_DATE, today) }
                return@withContext
            }
        }
        // 全部失败：缓存保持原样，且今天不标记成功——下次打开 App 还会再试。
    }

    private fun fetchOne(url: String): List<Donor> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        val body = try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
        return parse(body)
    }

    /** 解析 JSON 数组为名单；服务端按展示顺序（新在前）给出，这里保持原顺序不倒序。 */
    private fun parse(body: String): List<Donor> {
        val arr = JSONArray(body)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Donor(
                name = o.optString("name").trim(),
                message = o.optString("message").trim(),
                amount = o.optString("amount").trim(),
                date = o.optString("date").trim(),
            )
        }
    }

    private fun saveCache(list: List<Donor>) {
        val ctx = appCtx ?: return
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(org.json.JSONObject().apply {
                put("name", d.name); put("message", d.message)
                put("amount", d.amount); put("date", d.date)
            })
        }
        runCatching {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
                putString(KEY_CACHE, arr.toString())
            }
        }
    }

    private fun loadCache(): List<Donor> {
        val ctx = appCtx ?: return emptyList()
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CACHE, null) ?: return emptyList()
        return runCatching { parse(raw) }.getOrElse {
            Log.w("Donors", "cache parse fail: ${it.message}")
            emptyList()
        }
    }
}
