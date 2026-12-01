package com.eta.preciseclock.time

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一个可校时的时间源。regex 用于从响应体里抠毫秒时间戳，抠不到就退化用 Date 响应头。 */
data class TimeEndpoint(
    val id: String,
    val label: String,
    val url: String,
    val regex: String? = null,
    /** 自定义源标记，会在 UI 上区分 */
    val custom: Boolean = false,
    /** 非空表示这是一个 NTP 源，走 UDP 123，而不是 HTTP */
    val ntpHost: String? = null
)

object Sources {

    val SYSTEM = TimeEndpoint("system", "系统", "", null)

    /** 内置源 */
    val BUILTIN: List<TimeEndpoint> = listOf(
        TimeEndpoint(
            "taobao", "淘宝",
            "https://acs.m.taobao.com/gw/mtop.common.getTimestamp/",
            "\"t\"\\s*:\\s*\"?(\\d{10,13})"
        ),
        TimeEndpoint(
            "jd", "京东",
            // 原来的 a.jd.com/ajax/queryServerData.html 已 302 到错误页，Date 头还带缓存，
            // 会算出几分钟的偏差；首页的 Date 头是实时的。
            "https://www.jd.com/"
        ),
        TimeEndpoint(
            "pdd", "拼多多",
            "http://api.pinduoduo.com/api/server/_stm",
            "\"(?:server_time|time)\"\\s*:\\s*\"?(\\d{10,13})"
        ),
        TimeEndpoint("unionpay", "云闪付", "https://www.95516.com/"),
        TimeEndpoint("citic", "中信银行", "https://etrade.citicbank.com/"),
        TimeEndpoint("boc", "中国银行", "https://www.boc.cn/"),
        TimeEndpoint("ntp_aliyun", "阿里云 NTP", "ntp.aliyun.com", ntpHost = "ntp.aliyun.com"),
        TimeEndpoint("ntp_tencent", "腾讯 NTP", "ntp.tencent.com", ntpHost = "ntp.tencent.com"),
        TimeEndpoint("ntp_ntsc", "国家授时中心", "ntp.ntsc.ac.cn", ntpHost = "ntp.ntsc.ac.cn")
    )

    /** 用户自定义的源，持久化在 SharedPreferences 里 */
    private var customCache: List<TimeEndpoint> = emptyList()

    fun loadCustom(ctx: Context) {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY, null) ?: return
        customCache = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = o.optString("name").ifBlank { return@mapNotNull null }
                val url = o.optString("url").ifBlank { return@mapNotNull null }
                TimeEndpoint(
                    id = "custom_" + o.optString("id", name.hashCode().toString()),
                    label = name,
                    url = url,
                    regex = o.optString("regex").ifBlank { null },
                    custom = true
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustom(ctx: Context, list: List<TimeEndpoint>) {
        customCache = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().apply {
                    put("id", it.id.removePrefix("custom_"))
                    put("name", it.label)
                    put("url", it.url)
                    put("regex", it.regex ?: "")
                }
            )
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    val custom: List<TimeEndpoint>
        get() = customCache

    /** 自定义源上移 / 下移一位；顺序即弹窗里的显示顺序，随保存持久化。 */
    fun moveCustom(ctx: Context, id: String, up: Boolean): Boolean {
        val list = customCache.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return false
        val to = if (up) from - 1 else from + 1
        if (to !in list.indices) return false
        list.add(to, list.removeAt(from))
        saveCustom(ctx, list)
        return true
    }

    /** 删除一个自定义源；如果它正是当前选中的源，调用方需回落到系统时间。 */
    fun removeCustom(ctx: Context, id: String): Boolean {
        val list = customCache.filterNot { it.id == id }
        if (list.size == customCache.size) return false
        saveCustom(ctx, list)
        return true
    }

    /** 系统 + 内置 + 自定义 */
    val ALL: List<TimeEndpoint>
        get() = listOf(SYSTEM) + BUILTIN + customCache

    // ---------------- 顺序与隐藏（持久化在本模块自己的 SharedPreferences） ----------------

    private fun orderPrefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 保存的顺序：ids；空表示还没动过 */
    private fun savedIds(ctx: Context): List<String> {
        val raw = orderPrefs(ctx).getString(KEY_ORDER, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun saveIds(ctx: Context, ids: List<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        orderPrefs(ctx).edit().putString(KEY_ORDER, arr.toString()).apply()
    }

    /**
     * 界面上真正要显示的时间源（按用户排好的顺序）：
     * 顺序表里出现过但已不存在的 id 会被丢弃；后来新增的自定义源自动补到末尾。
     */
    fun visible(ctx: Context): List<TimeEndpoint> {
        val all = ALL
        val byId = all.associateBy { it.id }
        val ids = savedIds(ctx)
        val ordered = if (ids.isEmpty()) all else {
            ids.mapNotNull { byId[it] } + all.filter { it.id !in ids }
        }
        // 「系统」是其它源的基准（offset 恒为 0、不发请求），永远排第一，不参与排序
        return listOf(SYSTEM) + ordered.filterNot { it.id == SYSTEM.id }
    }

    /** 拖拽排序：把第 from 个可见源搬到第 to 位 */
    fun moveTo(ctx: Context, from: Int, to: Int): Boolean {
        if (from == 0 || to == 0) return false // 第 0 位是「系统」，锁定位置
        val list = visible(ctx).toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return false
        list.add(to, list.removeAt(from))
        saveIds(ctx, list.map { it.id })
        return true
    }

    /** 拖拽排序（跨屏版）：按 id 搬，id 为 draggingId 的源落到 targetId 的位置 */
    fun moveIdTo(ctx: Context, draggingId: String, targetId: String): Boolean {
        if (draggingId == SYSTEM.id || targetId == SYSTEM.id) return false
        val list = visible(ctx).toMutableList()
        val from = list.indexOfFirst { it.id == draggingId }
        val to = list.indexOfFirst { it.id == targetId }
        if (from <= 0 || to <= 0 || from == to) return false
        list.add(to, list.removeAt(from))
        saveIds(ctx, list.map { it.id })
        return true
    }

    /** 从列表里移掉一个源；自定义源同时从存储里删除 */
    fun hide(ctx: Context, id: String): Boolean {
        if (id == SYSTEM.id) return false // 系统时间是最后兜底，不允许移除
        val list = visible(ctx).toMutableList()
        val removed = list.removeAll { it.id == id }
        if (!removed) return false
        saveIds(ctx, list.map { it.id })
        if (customCache.any { it.id == id }) removeCustom(ctx, id)
        return true
    }

    fun byId(id: String): TimeEndpoint = ALL.firstOrNull { it.id == id } ?: SYSTEM

    private const val PREFS = "precise_clock_sources"
    private const val KEY = "custom_sources"
    private const val KEY_ORDER = "source_order"
}

data class SyncResult(
    val ok: Boolean,
    val offsetMs: Long,
    val rttMs: Long,
    val label: String,
    val message: String
)

/**
 * 全局时钟：now = 系统时间 + offset。
 * 单次同步采样 3 次，取网络延迟最小的那次，减小抖动。
 */
object Clock {

    /** 每个源各自的校准结果，互不干扰：id -> 偏移 / 往返延迟 / 校准时刻 */
    private val offsets = HashMap<String, Long>()
    private val rtts = HashMap<String, Long>()
    private val syncedAt = HashMap<String, Long>()

    /** 当前用于显示的源（由设置里的时间源决定） */
    @Volatile
    var currentId: String = Sources.SYSTEM.id
        private set

    @Volatile
    var offsetMs: Long = 0L
        private set

    @Volatile
    var rttMs: Long = 0L
        private set

    @Volatile
    var lastSyncAt: Long = 0L
        private set

    @Volatile
    var label: String = "系统"
        private set

    @Volatile
    var lastError: String = ""
        private set

    /**
     * 当前源是不是 NTP。
     * NTP 协议里 offset 本身已经是「四时间戳」算出来的、含往返校正的差值，
     * 再叠 rtt/2 就是补偿两次，会偏几十毫秒，所以延迟补偿只对 HTTP 源加。
     */
    @Volatile
    var currentIsNtp: Boolean = false
        private set

    /** 来自设置页的额外修正：自定义时差 + 可选的半程延迟补偿 */
    @Volatile
    var extraMs: Long = 0L
        private set

    /**
     * 同步结果版本号。
     * Clock 是普通 object，字段变化不会触发 Compose 重组；
     * UI 读一下这个值就能在每次同步（含自动同步）后即时刷新。
     */
    var version by mutableIntStateOf(0)
        private set

    private fun bump() {
        version++
    }

    private var appCtx: Context? = null

    /**
     * 进程启动时调用：读回各源上次的校准结果，并切到设置里选中的源。
     * 这样重启后第一帧就是「所选源的时间」，不用等第一次同步。
     */
    fun init(ctx: Context, selectedId: String) {
        appCtx = ctx.applicationContext
        load()
        select(selectedId)
    }

    /** 切换显示的源：立刻用它上次的校准结果，不必等下一次同步 */
    fun select(id: String) {
        currentId = id
        offsetMs = offsets[id] ?: 0L
        rttMs = rtts[id] ?: 0L
        lastSyncAt = syncedAt[id] ?: 0L
        label = Sources.byId(id).label
        currentIsNtp = Sources.byId(id).ntpHost != null
        bump()
    }

    /** 删掉某个源的校准记录（自定义源被移除时调用，避免残留数据跟着备份走） */
    fun forget(id: String) {
        if (offsets.remove(id) != null || syncedAt.remove(id) != null) {
            rtts.remove(id)
            save()
            bump()
        }
    }

    /** 某个源上次测得的偏移 / 延迟 / 时刻，没有校准过就返回 null */
    fun offsetOf(id: String): Long? = offsets[id]
    fun rttOf(id: String): Long? = rtts[id]
    fun syncedAtOf(id: String): Long? = syncedAt[id]

    private fun load() {
        val ctx = appCtx ?: return
        val raw = ctx.getSharedPreferences(CALIB_PREFS, Context.MODE_PRIVATE)
            .getString(CALIB_KEY, null) ?: return
        runCatching {
            val obj = JSONObject(raw)
            obj.keys().forEach { id ->
                val o = obj.optJSONObject(id) ?: return@forEach
                offsets[id] = o.optLong("offset", 0L)
                rtts[id] = o.optLong("rtt", 0L)
                syncedAt[id] = o.optLong("at", 0L)
            }
        }
    }

    private fun save() {
        val ctx = appCtx ?: return
        val obj = JSONObject()
        offsets.keys.forEach { id ->
            obj.put(
                id,
                JSONObject().apply {
                    put("offset", offsets[id] ?: 0L)
                    put("rtt", rtts[id] ?: 0L)
                    put("at", syncedAt[id] ?: 0L)
                }
            )
        }
        ctx.getSharedPreferences(CALIB_PREFS, Context.MODE_PRIVATE)
            .edit().putString(CALIB_KEY, obj.toString()).apply()
    }

    private const val CALIB_PREFS = "precise_clock_calibration"
    private const val CALIB_KEY = "offsets"

    val now: Long
        get() = System.currentTimeMillis() + offsetMs + extraMs

    /** 每次配置变化后调用，把设置里的修正量同步进时钟。 */
    fun applyPrefs(prefs: com.eta.preciseclock.data.Prefs) {
        var extra = prefs.customOffsetMs.toLong()
        // NTP 已经自带了往返校正，只有 HTTP 源才需要补半程
        if (prefs.compensateDelay && !currentIsNtp) extra += rttMs / 2
        extraMs = extra
    }

    suspend fun sync(endpoint: TimeEndpoint): SyncResult = withContext(Dispatchers.IO) {
        if (endpoint.id == currentId) label = endpoint.label

        if (endpoint.id == Sources.SYSTEM.id) {
            val at = System.currentTimeMillis()
            offsets[endpoint.id] = 0L
            rtts[endpoint.id] = 0L
            syncedAt[endpoint.id] = at
            if (endpoint.id == currentId) {
                offsetMs = 0L
                rttMs = 0L
                lastSyncAt = at
            }
            lastError = ""
            save()
            bump()
            return@withContext SyncResult(true, 0L, 0L, endpoint.label, "")
        }

        // NTP 源：UDP 直接对表，采样 3 次取延迟最小的一次；主源全失败再依次试备用 NTP
        if (endpoint.ntpHost != null) {
            var best: Pair<Long, Long>? = null
            var fallbackHost: String? = null
            repeat(3) {
                val r = Sntp.query(endpoint.ntpHost)
                if (r != null && (best == null || r.second < (best?.second ?: Long.MAX_VALUE))) best = r
            }
            if (best == null) {
                val backups = listOf("ntp.aliyun.com", "ntp.tencent.com", "ntp.ntsc.ac.cn")
                    .filter { it != endpoint.ntpHost }
                for (h in backups) {
                    val r = Sntp.query(h)
                    if (r != null) { best = r; fallbackHost = h; break }
                }
            }
            val hit = best
            if (hit == null) {
                lastError = "NTP 服务器无响应"
                bump()
                return@withContext SyncResult(false, offsetMs, rttMs, endpoint.label, lastError)
            }
            val at = System.currentTimeMillis()
            offsets[endpoint.id] = hit.first
            rtts[endpoint.id] = hit.second
            syncedAt[endpoint.id] = at
            if (endpoint.id == currentId) {
                offsetMs = hit.first
                rttMs = hit.second
                lastSyncAt = at
            }
            lastError = ""
            save()
            bump()
            val note = if (fallbackHost != null) "备用 $fallbackHost" else ""
            return@withContext SyncResult(true, hit.first, hit.second, endpoint.label, note)
        }

        var bestOffset = 0L
        var bestRtt = Long.MAX_VALUE
        var found = false
        var error = ""

        // 单次 HTTP 采样：成功就更新最优结果，失败返回异常信息。
        fun attempt(): String? {
            return try {
                val t0 = System.currentTimeMillis()

                val conn = (URL(endpoint.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
                    useCaches = false
                }
                conn.connect()
                val dateHeader = conn.getHeaderFieldDate("Date", 0L)

                var body = ""
                try {
                    body = conn.inputStream.bufferedReader().use { it.readText() }.take(4096)
                } catch (_: Exception) {
                    // 有些源会返回 4xx，但 Date 头依然可用
                }
                conn.disconnect()

                val t1 = System.currentTimeMillis()
                val server = parseTime(endpoint, body, dateHeader)
                    ?: throw IllegalStateException("无法解析服务器时间")

                val rtt = t1 - t0
                val offset = server + rtt / 2 - t1

                if (rtt < bestRtt) {
                    bestRtt = rtt
                    bestOffset = offset
                    found = true
                }
                null
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            }
        }

        repeat(3) { attempt()?.let { error = it } }

        // 三轮都没成功：稍等片刻再补一次重试，排除瞬时网络抖动。
        if (!found) {
            kotlinx.coroutines.delay(800)
            attempt()?.let { error = it }
        }

        if (!found) {
            lastError = error.ifBlank { "同步失败" }
            bump()
            android.util.Log.w("PreciseClock", "sync fail ${endpoint.label}: $lastError")
            return@withContext SyncResult(false, offsetMs, rttMs, endpoint.label, lastError)
        }

        val at = System.currentTimeMillis()
        offsets[endpoint.id] = bestOffset
        rtts[endpoint.id] = bestRtt
        syncedAt[endpoint.id] = at
        if (endpoint.id == currentId) {
            offsetMs = bestOffset
            rttMs = bestRtt
            lastSyncAt = at
        }
        lastError = ""
        save()
        bump()
        android.util.Log.i(
            "PreciseClock",
            "sync ok ${endpoint.label} offset=${offsetMs}ms rtt=${rttMs}ms"
        )
        SyncResult(true, offsetMs, rttMs, endpoint.label, "")
    }

    private fun parseTime(endpoint: TimeEndpoint, body: String, dateHeader: Long): Long? {
        endpoint.regex?.let { pattern ->
            val m = runCatching { Regex(pattern).find(body) }.getOrNull()
            if (m != null) {
                val raw = m.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } ?: m.value
                val v = raw.toLongOrNull()
                if (v != null) return if (v < 10_000_000_000L) v * 1000 else v
            }
        }
        return dateHeader.takeIf { it > 0L }
    }

    /** 用于设置页的连通性测试，不改变当前时钟 */
    suspend fun test(endpoint: TimeEndpoint): SyncResult = withContext(Dispatchers.IO) {
        if (endpoint.id == Sources.SYSTEM.id) {
            return@withContext SyncResult(true, 0L, 0L, endpoint.label, "")
        }
        if (endpoint.ntpHost != null) {
            val hit = Sntp.query(endpoint.ntpHost)
                ?: return@withContext SyncResult(false, 0L, 0L, endpoint.label, "NTP 服务器无响应")
            return@withContext SyncResult(true, hit.first, hit.second, endpoint.label, "")
        }
        val t0 = System.currentTimeMillis()
        try {
            val conn = (URL(endpoint.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
            }
            conn.connect()
            val dateHeader = conn.getHeaderFieldDate("Date", 0L)
            var body = ""
            try {
                body = conn.inputStream.bufferedReader().use { it.readText() }.take(4096)
            } catch (_: Exception) {
            }
            conn.disconnect()
            val t1 = System.currentTimeMillis()
            val server = parseTime(endpoint, body, dateHeader)
                ?: return@withContext SyncResult(
                    false, 0, t1 - t0, endpoint.label, "响应里找不到时间"
                )
            SyncResult(true, server + (t1 - t0) / 2 - t1, t1 - t0, endpoint.label, "")
        } catch (e: Exception) {
            SyncResult(false, 0, 0, endpoint.label, e.message ?: "连接失败")
        }
    }
}

object TimeFmt {
    private const val FALLBACK = "HH:mm:ss.SSS"

    fun format(ms: Long, pattern: String): String {
        return try {
            SimpleDateFormat(pattern.ifBlank { FALLBACK }, Locale.getDefault()).format(Date(ms))
        } catch (e: Exception) {
            SimpleDateFormat(FALLBACK, Locale.getDefault()).format(Date(ms))
        }
    }

    fun signed(ms: Long): String {
        if (ms == 0L) return "0ms"
        val abs = kotlin.math.abs(ms)
        val sign = if (ms > 0) "+" else "-"
        return when {
            abs < 1000 -> "$sign${abs}ms"
            abs < 60_000 -> String.format(Locale.US, "%s%.2fs", sign, abs / 1000.0)
            else -> String.format(Locale.US, "%s%.2fmin", sign, abs / 60_000.0)
        }
    }
}
