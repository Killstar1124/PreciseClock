package com.eta.preciseclock.time

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.LinkedHashMap
import java.util.Locale
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 一个可校时的时间源。regex 用于从响应体里抠毫秒时间戳，抠不到就退化用 Date 响应头。 */
data class TimeEndpoint(
    val id: String,
    val label: String,
    val url: String,
    val regex: String? = null,
    /** 自定义源标记，会在 UI 上区分 */
    val custom: Boolean = false,
    /** 非空表示这是一个 NTP 源，走 UDP 123，而不是 HTTP */
    val ntpHost: String? = null,
    /** 内置源的名字走字符串资源，按当前语言显示；自定义源没有它，直接用 [label] */
    val labelRes: Int? = null
)

/** 按当前语言取这个源的显示名。 */
fun TimeEndpoint.labelText(ctx: Context): String = labelRes?.let { ctx.getString(it) } ?: label

object Sources {

    val SYSTEM = TimeEndpoint(
        "system", "系统", "", null, labelRes = com.eta.preciseclock.R.string.src_system
    )

    /** 内置源 */
    val BUILTIN: List<TimeEndpoint> = listOf(
        TimeEndpoint(
            "taobao", "淘宝",
            "https://acs.m.taobao.com/gw/mtop.common.getTimestamp/",
            "\"t\"\\s*:\\s*\"?(\\d{10,13})",
            labelRes = com.eta.preciseclock.R.string.src_taobao
        ),
        TimeEndpoint(
            "jd", "京东",
            // 原来的 a.jd.com/ajax/queryServerData.html 已 302 到错误页，Date 头还带缓存，
            // 会算出几分钟的偏差；首页的 Date 头是实时的。
            "https://www.jd.com/",
            labelRes = com.eta.preciseclock.R.string.src_jd
        ),
        TimeEndpoint(
            "pdd", "拼多多",
            "http://api.pinduoduo.com/api/server/_stm",
            "\"(?:server_time|time)\"\\s*:\\s*\"?(\\d{10,13})",
            labelRes = com.eta.preciseclock.R.string.src_pdd
        ),
        TimeEndpoint(
            "unionpay", "云闪付", "https://www.95516.com/",
            labelRes = com.eta.preciseclock.R.string.src_unionpay
        ),
        TimeEndpoint(
            "citic", "中信银行", "https://etrade.citicbank.com/",
            labelRes = com.eta.preciseclock.R.string.src_citic
        ),
        TimeEndpoint(
            "boc", "中国银行", "https://www.boc.cn/",
            labelRes = com.eta.preciseclock.R.string.src_boc
        ),
        TimeEndpoint(
            "ntp_aliyun", "阿里云 NTP", "ntp.aliyun.com",
            ntpHost = "ntp.aliyun.com",
            labelRes = com.eta.preciseclock.R.string.src_aliyun_ntp
        ),
        TimeEndpoint(
            "ntp_tencent", "腾讯 NTP", "ntp.tencent.com",
            ntpHost = "ntp.tencent.com",
            labelRes = com.eta.preciseclock.R.string.src_tencent_ntp
        ),
        TimeEndpoint(
            "ntp_ntsc", "国家授时中心", "ntp.ntsc.ac.cn",
            ntpHost = "ntp.ntsc.ac.cn",
            labelRes = com.eta.preciseclock.R.string.src_ntsc_ntp
        )
    )

    /** 用户自定义源，持久化在 SharedPreferences 里 */
    private var customCache: List<TimeEndpoint> = emptyList()

    /** 待校验的自定义源原始字段（与 org.json 解耦，便于在纯 JVM 下单测）。 */
    internal data class RawCustomSource(
        val name: String,
        val url: String,
        val regex: String?,
        val id: String?
    )

    /**
     * 纯逻辑：校验条目并归一化为 [TimeEndpoint]。名字/地址为空的丢弃；
     * 缺 id 时用 [fallbackId] 兜底，同批内去重。不碰 Context 与 JSON。
     */
    internal fun normalizeCustomSources(
        raw: List<RawCustomSource>,
        fallbackId: () -> String = {
            java.util.UUID.randomUUID().toString().replace("-", "").take(6)
        }
    ): List<TimeEndpoint> {
        val seen = HashSet<String>()
        return raw.mapNotNull { r ->
            val name = r.name.trim()
            val url = r.url.trim()
            if (name.isBlank() || url.isBlank()) return@mapNotNull null
            var suffix = r.id?.trim().orEmpty()
            if (suffix.isBlank()) {
                // 缺 id 用随机短后缀，不用名字哈希：不同名字可能哈希碰撞，
                // 跨备份导入时会挤掉同名/同哈希的已有源。
                val base = fallbackId()
                suffix = base
                var n = 1
                while (suffix in seen) suffix = "${base}_${n++}"
            }
            seen += suffix
            TimeEndpoint(
                id = "custom_$suffix",
                label = name,
                url = url,
                regex = r.regex?.takeIf { it.isNotBlank() },
                custom = true
            )
        }
    }

    fun loadCustom(ctx: Context) {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY, null) ?: return
        customCache = parseCustomRaw(raw)
    }

    /** 解析自定义源原始 JSON：缺名字/地址的坏条目丢弃；id 缺失时在本批内去重兜底。 */
    private fun parseCustomRaw(raw: String): List<TimeEndpoint> = runCatching {
        val arr = JSONArray(raw)
        val raws = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            RawCustomSource(
                name = o.optString("name"),
                url = o.optString("url"),
                regex = o.optString("regex").ifBlank { null },
                id = o.optString("id", "")
            )
        }
        normalizeCustomSources(raws)
    }.getOrDefault(emptyList())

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
            .edit { putString(KEY, arr.toString()) }
    }

    // ---------------- 备份：时间源状态 ----------------

    /**
     * 导出时间源状态（自定义源 + 排列顺序）为一段 JSON。
     * 直接搬运存储里的原始串，保证备份格式与本地格式永远一致，不会各写一套解析。
     */
    fun exportState(ctx: Context): String {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return JSONObject().apply {
            sp.getString(KEY, null)?.let { put("custom", it) }
            sp.getString(KEY_ORDER, null)?.let { put("order", it) }
            sp.getString(KEY_HIDDEN, null)?.let { put("hidden", it) }
        }.toString()
    }

    /** 从备份恢复；字段缺失或格式不对就不动当前状态。 */
    fun importState(ctx: Context, raw: String?) {
        if (raw.isNullOrBlank()) return
        runCatching {
            val obj = JSONObject(raw)
            val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            sp.edit {
                // 自定义源先过一遍解析校验：合法条目才序列化写回，坏备份不污染本地存储；
                // 一条都解析不出来就保留当前本地源不动。
                obj.optString("custom", "").takeIf { it.isNotBlank() }?.let { rawCustom ->
                    val parsed = parseCustomRaw(rawCustom)
                    if (parsed.isNotEmpty()) {
                        val arr = JSONArray()
                        parsed.forEach { ep ->
                            arr.put(
                                JSONObject().apply {
                                    put("id", ep.id.removePrefix("custom_"))
                                    put("name", ep.label)
                                    put("url", ep.url)
                                    put("regex", ep.regex ?: "")
                                }
                            )
                        }
                        putString(KEY, arr.toString())
                        customCache = parsed
                    }
            }
            obj.optString("order", "").takeIf { it.isNotBlank() }?.let { putString(KEY_ORDER, it) }
            obj.optString("hidden", "").takeIf { it.isNotBlank() }?.let { putString(KEY_HIDDEN, it) }
            }
            // 备份里的隐藏集可能指向本机没有的源，落盘后顺手清一遍
            pruneHidden(ctx)
        }
    }

    val custom: List<TimeEndpoint>
        get() = customCache

    /** 删除一个自定义源；如果它正是当前选中的源，调用方需回落到系统时间。 */
    fun removeCustom(ctx: Context, id: String): Boolean {
        val list = customCache.filterNot { it.id == id }
        if (list.size == customCache.size) return false
        saveCustom(ctx, list)
        pruneHidden(ctx)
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
        orderPrefs(ctx).edit { putString(KEY_ORDER, arr.toString()) }
    }

    /**
     * 界面上真正要显示的时间源（按用户排好的顺序）：
     * 顺序表里出现过但已不存在的 id 会被丢弃；后来新增的自定义源自动补到末尾；
     * 被隐藏的内置源不进列表（见 [hidden] / [unhide]）。
     */
    fun visible(ctx: Context): List<TimeEndpoint> {
        val all = ALL
        val byId = all.associateBy { it.id }
        val hidden = hiddenIds(ctx).toSet()
        val base = all.filter { it.id !in hidden }
        val ids = savedIds(ctx)
        val ordered = if (ids.isEmpty()) base else {
            ids.mapNotNull { byId[it]?.takeIf { e -> e.id !in hidden } } +
                base.filter { it.id !in ids }
        }
        // 「系统」是其它源的基准（offset 恒为 0、不发请求），永远排第一，不参与排序
        return listOf(SYSTEM) + ordered.filterNot { it.id == SYSTEM.id }
    }

    /** 当前被隐藏的内置源（自定义源删除后不在此列）。 */
    fun hidden(ctx: Context): List<TimeEndpoint> =
        ALL.filter { it.id in hiddenIds(ctx) }

    /** 恢复一个被隐藏的内置源，回到列表末尾。 */
    fun unhide(ctx: Context, id: String) {
        saveHidden(ctx, hiddenIds(ctx).filterNot { it == id })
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

    /** 从列表里移掉一个源；自定义源同时从存储里删除，内置源记入隐藏集（可恢复）。 */
    fun hide(ctx: Context, id: String): Boolean {
        if (id == SYSTEM.id) return false // 系统时间是最后兜底，不允许移除
        if (customCache.any { it.id == id }) return removeCustom(ctx, id)
        val h = hiddenIds(ctx).toMutableList()
        if (id in h) return false
        h += id
        saveHidden(ctx, h)
        saveIds(ctx, savedIds(ctx).filterNot { it == id })
        return true
    }

    private fun hiddenIds(ctx: Context): List<String> {
        val raw = orderPrefs(ctx).getString(KEY_HIDDEN, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    /**
     * 隐藏集里剔掉已经不存在的源 id。
     * 导入旧备份时常见：备份里隐藏了某个源，本机却没这条源，id 会一直挂在存储里，
     * 界面上看不到（hidden() 按 ALL 过滤），但脏数据不清就不会掉。
     */
    private fun pruneHidden(ctx: Context) {
        val ids = hiddenIds(ctx)
        if (ids.isEmpty()) return
        val known = ALL.map { it.id }.toSet()
        val kept = ids.filter { it in known }
        if (kept.size != ids.size) saveHidden(ctx, kept)
    }

    private fun saveHidden(ctx: Context, ids: List<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        orderPrefs(ctx).edit { putString(KEY_HIDDEN, arr.toString()) }
    }

    /** 恢复默认用：清掉自定义源、排列顺序与隐藏集，内存缓存一并清空。 */
    fun resetAll(ctx: Context) {
        customCache = emptyList()
        orderPrefs(ctx).edit {
            remove(KEY)
            remove(KEY_ORDER)
            remove(KEY_HIDDEN)
        }
    }

    fun byId(id: String): TimeEndpoint = ALL.firstOrNull { it.id == id } ?: SYSTEM

    private const val PREFS = "precise_clock_sources"
    private const val KEY = "custom_sources"
    private const val KEY_ORDER = "source_order"
    private const val KEY_HIDDEN = "source_hidden"
}

/** 同步失败的归类原因；文案在界面层按当前语言取，避免这里写死中文。 */
enum class SyncFailure(val labelRes: Int) {
    NtpNoResponse(com.eta.preciseclock.R.string.sync_fail_ntp),
    /** 地址是 http 明文，被系统网络安全策略拦下（只有内置拼多多接口留了例外） */
    CleartextBlocked(com.eta.preciseclock.R.string.sync_fail_cleartext),
    ParseFailed(com.eta.preciseclock.R.string.sync_fail_parse),
    NoTimeInResponse(com.eta.preciseclock.R.string.sync_fail_no_time),
    ConnectFailed(com.eta.preciseclock.R.string.sync_fail_connect),
    Timeout(com.eta.preciseclock.R.string.sync_fail_timeout),
    NoNetwork(com.eta.preciseclock.R.string.sync_fail_no_network),
    Unknown(com.eta.preciseclock.R.string.sync_fail_unknown),
}

data class SyncResult(
    val ok: Boolean,
    val offsetMs: Long,
    val rttMs: Long,
    val label: String,
    val message: String,
    val failure: SyncFailure? = null
)

/**
 * 全局时钟：now = 系统时间 + offset。
 * 单次同步采样 3 次，取网络延迟最小的那次，减小抖动。
 */
@android.annotation.SuppressLint("StaticFieldLeak")
object Clock {

    /**
     * 每个源各自的校准结果，互不干扰：id -> 偏移 / 往返延迟 / 校准时刻。
     * sync 在 IO 线程写、select / forget / load 在主线程读写，必须用并发容器，
     * 普通 HashMap 在并发扩容时可能丢条目甚至死循环。
     */
    private val offsets = ConcurrentHashMap<String, Long>()
    private val rtts = ConcurrentHashMap<String, Long>()
    private val syncedAt = ConcurrentHashMap<String, Long>()

    /** Serializes manual and background requests, preventing out-of-order offset updates. */
    private val syncMutex = Mutex()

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
    var lastError: String = ""
        private set

    /** 最近一次失败的归类原因，界面层据此取本地化文案。 */
    @Volatile
    var lastFailure: SyncFailure? = null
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

    /** 只保存 applicationContext，进程级共享的校时上下文 */
    @SuppressLint("StaticFieldLeak")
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

    /** 切换显示的源：立刻用它上次的校准结果，不必等下一次同步。 */
    fun select(id: String) {
        // id 可能来自老备份或已被删除的自定义源：byId 找不到会兜底系统时间，
        // currentId 必须存命中后的真实 id，不能挂在一个查不到的 id 上还取它的残留校准。
        val real = Sources.byId(id)
        currentId = real.id
        offsetMs = offsets[real.id] ?: 0L
        rttMs = rtts[real.id] ?: 0L
        lastSyncAt = syncedAt[real.id] ?: 0L
        currentIsNtp = real.ntpHost != null
        bump()
    }

    /** 删掉某个源的校准记录（自定义源被移除时调用，避免残留数据跟着备份走） */
    fun forget(id: String) {
        // 三张表都要无条件清：以前只在 offsets/syncedAt 命中时才删 rtts，
        // 只在 rtts 里留了残值的 id 会一直躺着。
        val hadOffset = offsets.remove(id) != null
        val hadSynced = syncedAt.remove(id) != null
        rtts.remove(id)
        if (hadOffset || hadSynced) {
            save()
            bump()
        }
    }

    /** 导出各源的校准记录（偏移 / RTT / 校准时刻）原始 JSON。 */
    fun exportCalib(): String = saveJson()

    /** 从备份恢复校准记录：写回本地并重建内存表，当前源立刻用上恢复后的偏移。 */
    fun importCalib(ctx: Context, raw: String?) {
        if (raw.isNullOrBlank()) return
        // 先解析到临时表再落库：坏备份直接丢弃，不能先把现有校准清空、再发现解析失败，
        // 那样当前源会静默回退到 0 偏移，看起来像「校时突然不准了」。
        val parsed = parseCalib(raw) ?: return
        runCatching {
            ctx.getSharedPreferences(CALIB_PREFS, Context.MODE_PRIVATE)
                .edit { putString(CALIB_KEY, raw) }
            applyCalib(parsed)
            select(currentId)
        }
    }

    /** 恢复默认用：清空所有源的校准记录，并把显示回落到系统时间。 */
    fun clearCalib(ctx: Context) {
        offsets.clear()
        rtts.clear()
        syncedAt.clear()
        ctx.getSharedPreferences(CALIB_PREFS, Context.MODE_PRIVATE).edit { remove(CALIB_KEY) }
        select(Sources.SYSTEM.id)
    }

    private fun load() {
        val ctx = appCtx ?: return
        val raw = ctx.getSharedPreferences(CALIB_PREFS, Context.MODE_PRIVATE)
            .getString(CALIB_KEY, null) ?: return
        loadWith(ctx, raw)
    }

    private fun loadWith(ctx: Context, raw: String) {
        val parsed = parseCalib(raw) ?: return
        applyCalib(parsed)
    }

    /** 三张表一起换：偏移 / RTT / 校准时刻。 */
    private fun applyCalib(t: Calibration) {
        offsets.clear(); offsets.putAll(t.offset)
        rtts.clear(); rtts.putAll(t.rtt)
        syncedAt.clear(); syncedAt.putAll(t.at)
    }

    private class Calibration(
        val offset: Map<String, Long>,
        val rtt: Map<String, Long>,
        val at: Map<String, Long>
    )

    /** 解析校准 JSON；结构不对返回 null，调用方据此拒绝整份备份。 */
    private fun parseCalib(raw: String): Calibration? = runCatching {
        val obj = JSONObject(raw)
        val offset = HashMap<String, Long>()
        val rtt = HashMap<String, Long>()
        val at = HashMap<String, Long>()
        obj.keys().forEach { id ->
            val o = obj.optJSONObject(id) ?: return@forEach
            offset[id] = o.optLong("offset", 0L)
            rtt[id] = o.optLong("rtt", 0L)
            at[id] = o.optLong("at", 0L)
        }
        Calibration(offset, rtt, at)
    }.getOrNull()

    private fun saveJson(): String {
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
        return obj.toString()
    }

    private fun save() {
        val ctx = appCtx ?: return
        ctx.getSharedPreferences(CALIB_PREFS, Context.MODE_PRIVATE)
            .edit { putString(CALIB_KEY, saveJson()) }
    }

    private const val CALIB_PREFS = "precise_clock_calibration"
    private const val CALIB_KEY = "offsets"
    private const val HTTP_BODY_LIMIT = 4096

    /** Milliseconds since the last successful sync; null means this source has no calibration. */
    fun calibrationAgeMs(nowMs: Long = System.currentTimeMillis()): Long? {
        val at = lastSyncAt
        return if (at <= 0L) null else (nowMs - at).coerceAtLeast(0L)
    }

    /** True when the selected offset is old enough to warrant a freshness hint. */
    fun calibrationIsStale(nowMs: Long = System.currentTimeMillis()): Boolean =
        SyncSupport.isCalibrationStale(lastSyncAt, nowMs)

    val now: Long
        get() = System.currentTimeMillis() + offsetMs + extraMs

    /** 抠到的时间戳若是 10 位秒级（小于 10^10）补成毫秒；已是 13 位毫秒则原样返回。 */
    internal fun normalizeEpochMs(raw: Long): Long = SyncSupport.normalizeEpochMs(raw)

    /** 每次配置变化后调用，把设置里的修正量同步进时钟。 */
    fun applyPrefs(prefs: com.eta.preciseclock.data.Prefs) {
        var extra = prefs.customOffsetMs.toLong()
        // NTP 已经自带了往返校正，只有 HTTP 源才需要补半程
        if (prefs.compensateDelay && !currentIsNtp) extra += rttMs / 2
        extraMs = extra
    }

    /** All callers (manual and automatic) share one lock; a later selection can never be overwritten by an older request. */
    suspend fun sync(endpoint: TimeEndpoint): SyncResult = syncMutex.withLock {
        syncLocked(endpoint)
    }

    private suspend fun syncLocked(endpoint: TimeEndpoint): SyncResult = withContext(Dispatchers.IO) {
        if (endpoint.id == Sources.SYSTEM.id) {
            val at = System.currentTimeMillis()
            offsets[endpoint.id] = 0L
            rtts[endpoint.id] = 0L
            syncedAt[endpoint.id] = at
            if (endpoint.id == currentId) {
                offsetMs = 0L
                rttMs = 0L
                lastSyncAt = at
                lastError = ""
                lastFailure = null
            }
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
                if (r != null && (best == null || r.second < best.second)) best = r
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
                if (endpoint.id == currentId) {
                    lastError = "NTP no response"
                    lastFailure = SyncFailure.NtpNoResponse
                }
                bump()
                return@withContext SyncResult(
                    false, offsetMs, rttMs, endpoint.label, "NTP no response", SyncFailure.NtpNoResponse
                )
            }
            val at = System.currentTimeMillis()
            offsets[endpoint.id] = hit.first
            rtts[endpoint.id] = hit.second
            syncedAt[endpoint.id] = at
            if (endpoint.id == currentId) {
                offsetMs = hit.first
                rttMs = hit.second
                lastSyncAt = at
                lastError = ""
                lastFailure = null
            }
            save()
            bump()
            val note = if (fallbackHost != null) "Fallback $fallbackHost" else ""
            return@withContext SyncResult(true, hit.first, hit.second, endpoint.label, note)
        }

        // 明文 HTTP 自 1.33 起被网络安全策略全局禁止（只有内置拼多多接口例外）。
        // 老用户的自定义源或备份导入里可能还留着 http 地址，这里直接给出可读原因，
        // 而不是让它在几秒超时后报一句含糊的「连接失败」。
        if (endpoint.url.startsWith("http://", ignoreCase = true) && endpoint.id != "pdd") {
            if (endpoint.id == currentId) {
                lastError = "cleartext blocked"
                lastFailure = SyncFailure.CleartextBlocked
            }
            bump()
            return@withContext SyncResult(
                false, offsetMs, rttMs, endpoint.label, "cleartext blocked", SyncFailure.CleartextBlocked
            )
        }

        var bestOffset = 0L
        var bestRtt = Long.MAX_VALUE
        var found = false
        var error = ""
        // 解析类失败的归类：网络层异常仍归 ConnectFailed/超时/无网络，响应里抠不到时间另算。
        var parseFailure: SyncFailure? = null
        var netFailure: SyncFailure? = null

        // 单次 HTTP 采样：成功就更新最优结果，失败返回异常信息。
        fun attempt(): String? {
            var conn: HttpURLConnection? = null
            return try {
                // RTT 不能用墙上时间，避免系统校时/用户改时间导致测量失真。
                val t0Elapsed = SystemClock.elapsedRealtime()
                val t0Wall = System.currentTimeMillis()

                val c = (URL(endpoint.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
                    useCaches = false
                }
                conn = c
                c.connect()
                val dateHeader = c.getHeaderFieldDate("Date", 0L)

                var body = ""
                try {
                    body = c.inputStream.bufferedReader().use {
                        SyncSupport.readLimited(it, HTTP_BODY_LIMIT)
                    }
                } catch (_: Exception) {
                    // 有些源会返回 4xx，但 Date 头依然可用
                }

                val t1Elapsed = SystemClock.elapsedRealtime()
                val t1Wall = t0Wall + (t1Elapsed - t0Elapsed)
                when (val outcome = parseOutcome(endpoint, body, dateHeader)) {
                    is ParseOutcome.Ok -> {
                        val server = outcome.ms
                        val rtt = t1Elapsed - t0Elapsed
                        val offset = server + rtt / 2 - t1Wall

                        if (rtt < bestRtt) {
                            bestRtt = rtt
                            bestOffset = offset
                            found = true
                        }
                        null
                    }
                    ParseOutcome.NoTime -> {
                        parseFailure = SyncFailure.NoTimeInResponse
                        throw IllegalStateException("no time in response")
                    }
                    ParseOutcome.BadFormat -> {
                        parseFailure = SyncFailure.ParseFailed
                        throw IllegalStateException("cannot parse server time")
                    }
                }
            } catch (e: Exception) {
                // 只对 IO 异常做网络归类；解析阶段主动抛的 IllegalStateException 不归这里
                if (e is java.io.IOException) {
                    netFailure = when (e) {
                        is java.net.SocketTimeoutException -> SyncFailure.Timeout
                        is java.net.UnknownHostException -> SyncFailure.NoNetwork
                        else -> SyncFailure.ConnectFailed
                    }
                }
                e.message ?: e.javaClass.simpleName
            } finally {
                // 异常路径也要断开，否则 connect / 读流失败时连接只能等 GC 回收
                runCatching { conn?.disconnect() }
            }
        }

        repeat(3) { attempt()?.let { error = it } }

        // 三轮都没成功：稍等片刻再补一次重试，排除瞬时网络抖动。
        if (!found) {
            kotlinx.coroutines.delay(800)
            attempt()?.let { error = it }
        }

        if (!found) {
            val reason = parseFailure ?: netFailure ?: SyncFailure.ConnectFailed
            if (endpoint.id == currentId) {
                lastError = error.ifBlank { "sync failed" }
                lastFailure = reason
            }
            bump()
            android.util.Log.w("PreciseClock", "sync fail ${endpoint.label}: ${error.ifBlank { "sync failed" }}")
            return@withContext SyncResult(
                false, offsetMs, rttMs, endpoint.label, error.ifBlank { "sync failed" }, reason
            )
        }

        val at = System.currentTimeMillis()
        offsets[endpoint.id] = bestOffset
        rtts[endpoint.id] = bestRtt
        syncedAt[endpoint.id] = at
        if (endpoint.id == currentId) {
            offsetMs = bestOffset
            rttMs = bestRtt
            lastSyncAt = at
            lastError = ""
            lastFailure = null
        }
        save()
        bump()
        android.util.Log.i(
            "PreciseClock",
            "sync ok ${endpoint.label} offset=$bestOffset ms rtt=$bestRtt ms"
        )
        SyncResult(true, bestOffset, bestRtt, endpoint.label, "")
    }

    private sealed class ParseOutcome {
        data class Ok(val ms: Long) : ParseOutcome()
        /** 响应能打开，但正则没命中、Date 头也为 0，里面没有可取的时间。 */
        object NoTime : ParseOutcome()
        /** 正则命中了片段，但抠出来的内容不是合法数字。 */
        object BadFormat : ParseOutcome()
    }

    private fun parseOutcome(endpoint: TimeEndpoint, body: String, dateHeader: Long): ParseOutcome {
        endpoint.regex?.let { pattern ->
            val m = runCatching { Regex(pattern).find(body) }.getOrNull()
            if (m != null) {
                val raw = m.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } ?: m.value
                val v = raw.toLongOrNull()
                if (v != null) {
                    val ms = normalizeEpochMs(v)
                    return ParseOutcome.Ok(ms)
                }
                // 数字不可解析：Date 头也没有时才算格式坏了，否则退到 Date 头再试
                if (dateHeader <= 0L) return ParseOutcome.BadFormat
            }
        }
        return if (dateHeader > 0L) ParseOutcome.Ok(dateHeader) else ParseOutcome.NoTime
    }

}

object TimeFmt {
    private const val FALLBACK = "HH:mm:ss.SSS"

    /**
     * SimpleDateFormat 既昂贵又非线程安全，悬浮窗每帧都要格式化时间，
     * 因此按「格式 + 语言」缓存实例，同一时刻只在一处同步里复用。
     * 用带访问序的 LRU 封顶：反复改格式、切语言不会把实例无限攒下去。
     */
    private const val CACHE_MAX = 12
    private val cache = object : LinkedHashMap<String, SimpleDateFormat>(CACHE_MAX, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, SimpleDateFormat>?
        ): Boolean = size > CACHE_MAX
    }

    fun format(ms: Long, pattern: String): String {
        // 跟随应用内所选语言；未显式选择时回落系统默认。不依赖 Locale.setDefault 的进程级改写。
        val loc = com.eta.preciseclock.LocaleHelper.appLocale ?: Locale.getDefault()
        val key = (pattern.ifBlank { FALLBACK }) + "|" + loc.toLanguageTag()
        return synchronized(cache) {
            val fmt = cache.getOrPut(key) {
                runCatching { SimpleDateFormat(key.substringBefore('|'), loc) }
                    .getOrElse { SimpleDateFormat(FALLBACK, loc) }
            }
            fmt.format(Date(ms))
        }
    }

    /** 上次同步时间：当天只显示时分秒，跨天补上月日。 */
    fun lastSyncText(ms: Long): String {
        if (ms <= 0L) return "--"
        val today = Calendar.getInstance()
        val that = Calendar.getInstance().apply { timeInMillis = ms }
        val sameDay = today.get(Calendar.YEAR) == that.get(Calendar.YEAR) &&
            today.get(Calendar.DAY_OF_YEAR) == that.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) format(ms, "HH:mm:ss") else format(ms, "MM-dd HH:mm")
    }

    fun signed(ms: Long): String {        if (ms == 0L) return "0ms"
        val abs = kotlin.math.abs(ms)
        val sign = if (ms > 0) "+" else "-"
        return when {
            abs < 1000 -> "$sign${abs}ms"
            abs < 60_000 -> String.format(Locale.US, "%s%.2fs", sign, abs / 1000.0)
            else -> String.format(Locale.US, "%s%.2fmin", sign, abs / 60_000.0)
        }
    }
}
