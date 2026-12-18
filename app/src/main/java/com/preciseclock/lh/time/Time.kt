package com.preciseclock.lh.time

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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

/**
 * 这个源实际能给到的精度。用于在时间源列表里如实标注「秒级精度」：
 * 只靠 `Date` 响应头的源天生 ±500ms，界面不说明会被当成和 NTP 一样准。
 */
val TimeEndpoint.precision: TimePrecision
    get() = SyncSupport.precisionOf(
        isSystem = id == Sources.SYSTEM.id,
        isNtp = ntpHost != null,
        hasRegex = regex != null
    )

object Sources {

    val SYSTEM = TimeEndpoint(
        "system", "系统", "", null, labelRes = com.preciseclock.lh.R.string.src_system
    )

    /** 内置源 */
    val BUILTIN: List<TimeEndpoint> = listOf(
        TimeEndpoint(
            "taobao", "淘宝",
            "https://acs.m.taobao.com/gw/mtop.common.getTimestamp/",
            "\"t\"\\s*:\\s*\"?(\\d{10,13})",
            labelRes = com.preciseclock.lh.R.string.src_taobao
        ),
        TimeEndpoint(
            "jd", "京东",
            // 原来的 a.jd.com/ajax/queryServerData.html 已 302 到错误页，Date 头还带缓存，
            // 会算出几分钟的偏差；首页的 Date 头是实时的。
            "https://www.jd.com/",
            labelRes = com.preciseclock.lh.R.string.src_jd
        ),
        TimeEndpoint(
            "pdd", "拼多多",
            "http://api.pinduoduo.com/api/server/_stm",
            "\"(?:server_time|time)\"\\s*:\\s*\"?(\\d{10,13})",
            labelRes = com.preciseclock.lh.R.string.src_pdd
        ),
        TimeEndpoint(
            "unionpay", "云闪付", "https://www.95516.com/",
            labelRes = com.preciseclock.lh.R.string.src_unionpay
        ),
        TimeEndpoint(
            "citic", "中信银行", "https://etrade.citicbank.com/",
            labelRes = com.preciseclock.lh.R.string.src_citic
        ),
        TimeEndpoint(
            "boc", "中国银行", "https://www.boc.cn/",
            labelRes = com.preciseclock.lh.R.string.src_boc
        ),
        TimeEndpoint(
            "ntp_aliyun", "阿里云 NTP", "ntp.aliyun.com",
            ntpHost = "ntp.aliyun.com",
            labelRes = com.preciseclock.lh.R.string.src_aliyun_ntp
        ),
        TimeEndpoint(
            "ntp_tencent", "腾讯 NTP", "ntp.tencent.com",
            ntpHost = "ntp.tencent.com",
            labelRes = com.preciseclock.lh.R.string.src_tencent_ntp
        ),
        TimeEndpoint(
            "ntp_ntsc", "国家授时中心", "ntp.ntsc.ac.cn",
            ntpHost = "ntp.ntsc.ac.cn",
            labelRes = com.preciseclock.lh.R.string.src_ntsc_ntp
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

    /** 按 NTP 主机名反查内置源，用于把备用源校准记到它自己的名下。 */
    fun byNtpHost(host: String): TimeEndpoint? =
        BUILTIN.firstOrNull { it.ntpHost.equals(host, ignoreCase = true) }

    private const val PREFS = "precise_clock_sources"
    private const val KEY = "custom_sources"
    private const val KEY_ORDER = "source_order"
    private const val KEY_HIDDEN = "source_hidden"
}

/** 同步失败的归类原因；文案在界面层按当前语言取，避免这里写死中文。 */
enum class SyncFailure(val labelRes: Int) {
    NtpNoResponse(com.preciseclock.lh.R.string.sync_fail_ntp),
    /** 地址是 http 明文，被系统网络安全策略拦下（只有内置拼多多接口留了例外） */
    CleartextBlocked(com.preciseclock.lh.R.string.sync_fail_cleartext),
    ParseFailed(com.preciseclock.lh.R.string.sync_fail_parse),
    NoTimeInResponse(com.preciseclock.lh.R.string.sync_fail_no_time),
    ConnectFailed(com.preciseclock.lh.R.string.sync_fail_connect),
    Timeout(com.preciseclock.lh.R.string.sync_fail_timeout),
    NoNetwork(com.preciseclock.lh.R.string.sync_fail_no_network),
    Unknown(com.preciseclock.lh.R.string.sync_fail_unknown),
}

data class SyncResult(
    val ok: Boolean,
    val offsetMs: Long,
    val rttMs: Long,
    val label: String,
    val message: String,
    val failure: SyncFailure? = null
)

/** 一条已完成的校时记录；只在本机保存，最多保留最近 20 条。 */
data class SyncHistoryEntry(
    val at: Long,
    val sourceId: String,
    val sourceLabel: String,
    val success: Boolean,
    val offsetMs: Long,
    val rttMs: Long,
    val offsetRangeMs: Long,
    val sampleCount: Int,
    val quality: SyncQuality,
    val failure: SyncFailure? = null
)

/**
 * 全局时钟：now = 系统时间 + offset。
 * 单次同步采样 3 次，取网络延迟最小的那次，减小抖动。
 */
enum class SourceHealth { Unknown, Healthy, Degraded, Unhealthy }

@android.annotation.SuppressLint("StaticFieldLeak")
object Clock {

    private const val SYNC_HISTORY_PREFS = "precise_clock_sync_history"
    private const val SYNC_HISTORY_KEY = "entries"
    private const val MAX_SYNC_HISTORY = 20
    private val syncHistory = ArrayDeque<SyncHistoryEntry>()

    /** 最近校时记录，最新在前。 */
    val recentSyncHistory: List<SyncHistoryEntry>
        get() = synchronized(syncHistory) { syncHistory.toList() }

    private fun loadSyncHistory(ctx: Context) {
        val raw = ctx.getSharedPreferences(SYNC_HISTORY_PREFS, Context.MODE_PRIVATE)
            .getString(SYNC_HISTORY_KEY, null) ?: return
        val loaded = runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val quality = runCatching { SyncQuality.valueOf(item.optString("quality")) }
                    .getOrDefault(SyncQuality.Unknown)
                val failure = runCatching { SyncFailure.valueOf(item.optString("failure")) }.getOrNull()
                SyncHistoryEntry(
                    at = item.optLong("at"),
                    sourceId = item.optString("sourceId"),
                    sourceLabel = item.optString("sourceLabel"),
                    success = item.optBoolean("success"),
                    offsetMs = item.optLong("offsetMs"),
                    rttMs = item.optLong("rttMs"),
                    offsetRangeMs = item.optLong("offsetRangeMs"),
                    sampleCount = item.optInt("sampleCount"),
                    quality = quality,
                    failure = failure
                ).takeIf { it.at > 0L && it.sourceId.isNotBlank() }
            }.take(MAX_SYNC_HISTORY)
        }.getOrDefault(emptyList())
        synchronized(syncHistory) {
            syncHistory.clear()
            syncHistory.addAll(loaded)
        }
    }

    private fun appendSyncHistory(entry: SyncHistoryEntry) {
        synchronized(syncHistory) {
            syncHistory.addFirst(entry)
            while (syncHistory.size > MAX_SYNC_HISTORY) syncHistory.removeLast()
            val array = JSONArray()
            syncHistory.forEach { item ->
                array.put(JSONObject().apply {
                    put("at", item.at)
                    put("sourceId", item.sourceId)
                    put("sourceLabel", item.sourceLabel)
                    put("success", item.success)
                    put("offsetMs", item.offsetMs)
                    put("rttMs", item.rttMs)
                    put("offsetRangeMs", item.offsetRangeMs)
                    put("sampleCount", item.sampleCount)
                    put("quality", item.quality.name)
                    put("failure", item.failure?.name ?: "")
                })
            }
            appCtx?.getSharedPreferences(SYNC_HISTORY_PREFS, Context.MODE_PRIVATE)
                ?.edit { putString(SYNC_HISTORY_KEY, array.toString()) }
        }
        bump()
    }

    /**
     * 每个源各自的校准结果，互不干扰：id -> 偏移 / 往返延迟 / 校准时刻。
     * sync 在 IO 线程写、select / forget / load 在主线程读写，必须用并发容器，
     * 普通 HashMap 在并发扩容时可能丢条目甚至死循环。
     */
    private val offsets = ConcurrentHashMap<String, Long>()
    private val rtts = ConcurrentHashMap<String, Long>()
    private val syncedAt = ConcurrentHashMap<String, Long>()
    /** 每个时间源的健康状态：连续失败次数与最近失败时间。 */
    private val failureCounts = ConcurrentHashMap<String, Int>()
    private val lastFailureAt = ConcurrentHashMap<String, Long>()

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

    /** 最近一轮成功样本的偏移波动范围（max - min），仅诊断展示，不参与时钟计算。 */
    @Volatile
    var syncOffsetRangeMs: Long = 0L
        private set

    /** 最近一轮成功样本的 RTT 波动范围（max - min）。 */
    @Volatile
    var syncRttRangeMs: Long = 0L
        private set

    /** 最近一轮成功样本数；小于目标采样数时 UI 可提醒结果稳定性有限。 */
    @Volatile
    var syncSampleCount: Int = 0
        private set

    /** 最近一轮质量档位；仅反映样本一致性，不代表绝对准确度。 */
    @Volatile
    var syncQuality: SyncQuality = SyncQuality.Unknown
        private set

    @Volatile
    var lastSyncAt: Long = 0L
        private set

    @Volatile
    var lastError: String = ""
        private set

    /**
     * 最近一次失败发生的时刻（校正域，与 lastSyncAt/界面 now 同域）。
     * 用于让「失败红」在超过校准时效后让位给「过期黄」——
     * 否则一次失败后 lastError 长期不清，红点永久压制过期黄点。
     */
    @Volatile
    var lastErrorAt: Long = 0L
        private set

    /** 最近一次失败的归类原因，界面层据此取本地化文案。 */
    @Volatile
    var lastFailure: SyncFailure? = null
        private set

    /**
     * 最近一次失败属于哪个源。UI 只在它等于当前源时显示红字：
     * 换源后旧源的错误不能挂在新源名下（痛点 15）。
     */
    @Volatile
    var lastErrorSourceId: String? = null
        private set

    /** 最近一次成功是否用到了备用源（NTP 主源无样本时），供 UI 标注。 */
    @Volatile
    var usedFallback: Boolean = false
        private set

    /** 当前选中源连续失败次数；用于列表显示健康度提示。 */
    @Volatile
    var currentFailureCount: Int = 0
        private set

    /** 当前源健康度：0 正常/未知，1-2 不稳定，3+ 不可用。 */
    fun sourceHealth(id: String): SourceHealth {
        val failures = failureCounts[id] ?: 0
        return when {
            failures >= 3 -> SourceHealth.Unhealthy
            failures > 0 -> SourceHealth.Degraded
            syncedAt[id] != null -> SourceHealth.Healthy
            else -> SourceHealth.Unknown
        }
    }

    /**
     * 当前源是不是 NTP。
     * NTP 协议里 offset 本身已经是「四时间戳」算出来的、含往返校正的差值，
     * 再叠 rtt/2 就是补偿两次，会偏几十毫秒，所以延迟补偿只对 HTTP 源加。
     */
    @Volatile
    var currentIsNtp: Boolean = false
        private set

    /** 当前显示源的精度档位：秒级源只取到 Date 头，误差约 ±500ms，界面需如实标注。 */
    @Volatile
    var currentPrecision: TimePrecision = TimePrecision.Exact
        private set

    /** 来自设置页的额外修正：自定义时差 + 可选的半程延迟补偿 */
    @Volatile
    var extraMs: Long = 0L
        private set

    /** 设置里选中的手动修正量与补偿开关；同步后 rtt 变了要据此重算 [extraMs] */
    private var prefCustomOffsetMs: Long = 0L
    private var prefCompensate: Boolean = false

    /**
     * 同步结果版本号。
     * Clock 是普通 object，字段变化不会触发 Compose 重组；
     * UI 读一下这个值就能在每次同步（含自动同步）后即时刷新。
     */
    var version by mutableIntStateOf(0)
        private set

    /** 是否正在校时；悬浮窗用它显示米粒大小的校时状态点。 */
    var syncing by mutableStateOf(false)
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
        loadSyncHistory(ctx.applicationContext)
        load()
        select(selectedId)
        // 必须在 select 之后读设置：补偿开关等要影响 extraMs，
        // 而 select() 里的 recomputeExtra() 用的还是初值。
        // 少了这一步，应用刚启动到第一次同步之间，显示的是未补偿的时间（慢半个 RTT）。
        runCatching { applyPrefs(com.preciseclock.lh.data.Prefs.get(ctx)) }
        // 启动时锚点为空，now 会走「系统时钟 + 偏移」的兜底分支；
        // 这里显式建一次锚点，让之后改设置时能按差值平移，而不是每次都用系统时钟重算。
        reanchorFromSystem()
    }

    /** 切换显示的源：立刻用它上次的校准结果，不必等下一次同步。 */
    fun select(id: String) {
        // id 可能来自老备份或已被删除的自定义源：byId 找不到会兜底系统时间，
        // currentId 必须存命中后的真实 id，不能挂在一个查不到的 id 上还取它的残留校准。
        val real = Sources.byId(id)
        currentId = real.id
        offsetMs = offsets[real.id] ?: 0L
        rttMs = rtts[real.id] ?: 0L
        // 样本波动来自最近一轮探测，不随历史 offset 跨源复用。
        syncOffsetRangeMs = 0L
        syncRttRangeMs = 0L
        syncSampleCount = 0
        syncQuality = SyncQuality.Unknown
        usedFallback = false
        // 痛点 15/17：换源那一刻旧源的错误与失败归类一起清掉，
        // 即使自动同步已关闭、不会立刻联网刷新，也不会留下过期红字。
        clearCurrentError()
        lastSyncAt = syncedAt[real.id] ?: 0L
        currentIsNtp = real.ntpHost != null
        currentPrecision = real.precision
        recomputeExtra()
        // 换源后 offsetMs 已切到新源旧校准值，必须立刻用当前系统基准重建锚点；
        // 只做差值平移会把旧源的锚点带过去，新源时间会跳到旧源偏移上。
        reanchorFromSystem()
        bump()
    }

    /** 清掉当前显示的错误状态（换源 / 当前源同步成功时调用）。 */
    private fun clearCurrentError() {
        lastError = ""
        lastErrorAt = 0L
        lastFailure = null
        lastErrorSourceId = null
    }

    /** 记录一次失败，并标记它属于哪个源；UI 按 sourceId 决定是否显示。 */
    private fun recordFailure(id: String, message: String, failure: SyncFailure) {
        if (id == currentId) {
            lastError = message
            lastErrorAt = now
            lastFailure = failure
            lastErrorSourceId = id
        }
    }

    /**
     * 系统时间被改动后调用（NTP 自动校正、用户手动改、换时区）。
     *
     * 这里**故意不重建锚点**：锚点存的是「某个单调时刻对应的真实时间」，
     * 与系统时钟后来怎么跳无关，显示本来就该保持不变。
     * 若这里按系统时钟重算，会把那段跳变一起算进锚点，显示立刻就错了。
     *
     * 只重算一次额外偏移（补偿开关等设置可能被改），锚点按差值平移。
     */
    fun onSystemTimeChanged(ctx: Context) {
        runCatching { applyPrefs(com.preciseclock.lh.data.Prefs.get(ctx)) }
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
            applyCalib(parsed)
            // applyCalib 在遇到旧格式时已把换算后的结果落库；
            // 这里再存一次，确保新格式的备份导入后也立刻带上格式标记。
            save()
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

    /**
     * 三张表一起换：偏移 / RTT / 校准时刻。
     *
     * 顺带做一次格式迁移：旧版本把「含半程补偿的偏移」存进了 offset，
     * 而新语义下 offset 存的是不含补偿的原始值，直接沿用会让显示又快了半个 RTT。
     * 这里按标记把旧数据换算过来并落回存储，只做一次。
     */
    private fun applyCalib(t: Calibration) {
        offsets.clear(); offsets.putAll(t.offset)
        rtts.clear(); rtts.putAll(t.rtt)
        syncedAt.clear(); syncedAt.putAll(t.at)
        if (t.legacy) {
            // 旧值含补偿 → 减去半程 RTT，还原成不含补偿的原始偏移。
            // system 源的 rtt 恒为 0，减 0 无害。
            rtts.forEach { (id, rtt) ->
                offsets[id] = SyncSupport.migrateLegacyOffset(offsets[id] ?: 0L, rtt)
            }
            // 立刻落库并打上新格式标记；不落库的话下次启动会再换算一遍，偏移就越改越偏。
            // save() 在 appCtx 为空时会直接 return，此时宁可留下原子性风险也不能重复换算，
            // 因此调用方（load / importCalib）都必须保证 appCtx 已就绪。
            save()
        }
    }

    private class Calibration(
        val offset: Map<String, Long>,
        val rtt: Map<String, Long>,
        val at: Map<String, Long>,
        /** 旧格式：offset 里含半程补偿，需要换算 */
        val legacy: Boolean = false
    )

    /**
     * 解析校准 JSON；结构不对返回 null，调用方据此拒绝整份备份。
     *
     * 带 [CALIB_FORMAT_KEY] 的是新格式（offset 不含补偿）；
     * 不带的是旧格式（offset 含补偿），解析时打上 legacy 标记。
     */
    private fun parseCalib(raw: String): Calibration? = runCatching {
        val obj = JSONObject(raw)
        val legacy = !obj.has(CALIB_FORMAT_KEY)
        val offset = HashMap<String, Long>()
        val rtt = HashMap<String, Long>()
        val at = HashMap<String, Long>()
        obj.keys().forEach { id ->
            if (id == CALIB_FORMAT_KEY) return@forEach
            val o = obj.optJSONObject(id) ?: return@forEach
            offset[id] = o.optLong("offset", 0L)
            rtt[id] = o.optLong("rtt", 0L)
            at[id] = o.optLong("at", 0L)
        }
        Calibration(offset, rtt, at, legacy)
    }.getOrNull()

    private fun saveJson(): String {
        val obj = JSONObject()
        obj.put(CALIB_FORMAT_KEY, CALIB_FORMAT_V2)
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

    private fun markSourceSuccess(id: String) {
        failureCounts.remove(id)
        lastFailureAt.remove(id)
        if (id == currentId) currentFailureCount = 0
    }

    private fun markSourceFailure(id: String) {
        val count = (failureCounts[id] ?: 0) + 1
        failureCounts[id] = count
        lastFailureAt[id] = System.currentTimeMillis()
        if (id == currentId) currentFailureCount = count
    }

    private fun save() {
        val ctx = appCtx ?: return
        ctx.getSharedPreferences(CALIB_PREFS, Context.MODE_PRIVATE)
            .edit { putString(CALIB_KEY, saveJson()) }
    }

    private const val CALIB_PREFS = "precise_clock_calibration"
    private const val CALIB_KEY = "offsets"

    /** 校准数据格式标记：存在即为新格式（offset 不含半程补偿）。 */
    private const val CALIB_FORMAT_KEY = "__format"
    private const val CALIB_FORMAT_V2 = 2
    private const val HTTP_BODY_LIMIT = 4096
    internal const val SYNC_SAMPLE_COUNT = 5
    internal const val MIN_QUALITY_SAMPLES = 3
    internal const val SYNC_SAMPLE_GAP_MS = 40L

    /** Milliseconds since the last successful sync; null means this source has no calibration. */
    fun calibrationAgeMs(nowMs: Long = System.currentTimeMillis()): Long? {
        val at = lastSyncAt
        return if (at <= 0L) null else (nowMs - at).coerceAtLeast(0L)
    }

    /** True when the selected offset is old enough to warrant a freshness hint. */
    fun calibrationIsStale(nowMs: Long = System.currentTimeMillis()): Boolean =
        SyncSupport.isCalibrationStale(lastSyncAt, nowMs)

    /**
     * 锚点：重新校准那一刻的「校正后时间」与当时的单调时钟读数。
     *
     * 显示时间 = 锚点校正时间 + (当前单调时钟 - 锚点单调时钟)，
     * 这样系统时钟被 NTP/运营商/用户改动时，显示不会跟着跳。
     * 只在「真正用网络校准过」的源上锚定；系统时间源直接跟系统走。
     *
     * 锚点必须整体原子替换：如果拆成两个 @Volatile 字段，读线程可能读到
     * 「新的校正时间 + 旧的单调时钟」，算出来的时间会突然偏掉一大截。
     */
    private class Anchor(val correctedMs: Long, val elapsedMs: Long)

    @Volatile
    private var anchor: Anchor? = null

    val now: Long
        get() = nowAt(SystemClock.elapsedRealtime())

    /**
     * 当前总校准量 = 原始偏移 + 额外补偿/手动修正。
     * 这是"静态基准"值：系统时间被改动后，它不再等于 now 与系统墙钟的真实差值。
     * correctedToSystem/systemToCorrected 会优先用锚点动态推算当前偏差，
     * 这里只作为无锚点时的回退值，以及外部读取基准偏移用（痛点 21）。
     */
    val totalOffsetMs: Long
        get() = offsetMs + extraMs

    /**
     * 当前"校准域 - 系统墙钟"的实际偏差，与 [now] 同源。
     *
     * 有锚点时：用 now（锚点 + 单调钟）减去同一刻的系统墙钟，得到的就是显示/判定正在用的
     * 偏差——系统时间被 NTP/用户改动后它会跟着变，闹钟折算因此不会和 Clock.now 错位。
     * 无锚点（系统时间源 / 尚未校准）时回退静态 [totalOffsetMs]，此时 now 本身也是按静态偏移算的，
     * 两条路径天然一致。
     */
    private fun currentTotalOffsetMs(): Long {
        if (anchor == null) return totalOffsetMs
        // now() 与这里的偏差用同一次单调采样，避免两次 elapsedRealtime 之间又跳变
        val elapsed = SystemClock.elapsedRealtime()
        return nowAt(elapsed) - System.currentTimeMillis()
    }

    /**
     * 校准时刻 -> 系统墙钟时刻（AlarmManager 用 RTC_WAKEUP，必须以 System.currentTimeMillis 为基准）。
     * 逆运算：system = corrected - 当前实际偏差；源的 offset 在两次同步之间不变，折算误差在毫秒级。
     */
    fun correctedToSystem(correctedMs: Long): Long = correctedMs - currentTotalOffsetMs()

    /** 系统墙钟时刻 -> 校准时刻（闹钟触发后判定「是否到点」用同一把尺子）。 */
    fun systemToCorrected(systemMs: Long): Long = systemMs + currentTotalOffsetMs()

    /**
     * 以指定的单调时刻为基准计算当前校正时间。
     *
     * [now] 是回调执行那一刻读的 elapsedRealtime，比帧的呈现时刻晚几毫秒。悬浮窗帧回调
     * 拿到的是 vsync 的 frameTimeNanos，用它换算成 elapsed 传入这里，显示时间就对齐到
     * 帧呈现时刻，消除「回调执行 → 帧上屏」之间的渲染滞后——抢购时盯着毫秒对抢，这几毫秒
     * 累积起来就是按早了/按晚了。
     */
    fun nowAt(elapsedMs: Long): Long {
        val a = anchor
        if (a == null) {
            // 还没锚定（进程刚起、或选的是系统时间源）：按系统时钟 + 偏移算
            return System.currentTimeMillis() + offsetMs + extraMs
        }
        return SyncSupport.anchoredNow(
            anchorCorrectedMs = a.correctedMs,
            anchorElapsedMs = a.elapsedMs,
            elapsedNowMs = elapsedMs
        )
    }

    /**
     * 用「当前系统时钟 + 偏移」重建锚点。
     *
     * 只能在校准结果**刚刚测得**时调用：此时 offset 与当前系统时钟是同一基准，
     * 相加才等于真实时间。若在系统时钟被改动过之后调用，会把那段跳变一起算进锚点，
     * 显示就跟着错了——这是这里必须区分「刚测完」与「只是改了设置」的原因。
     */
    private fun reanchorFromSystem() {
        anchor = if (currentId == Sources.SYSTEM.id) {
            // 系统时间源不做锚定：用户就是要看系统时间，系统改时间它就该跟着变
            null
        } else {
            Anchor(
                correctedMs = System.currentTimeMillis() + offsetMs + extraMs,
                elapsedMs = SystemClock.elapsedRealtime()
            )
        }
    }

    /**
     * 偏移变化时按差值平移锚点，而不是拿系统时钟重算。
     *
     * 锚点里的 correctedMs 是「某个单调时刻对应的真实时间」，与系统时钟后来的跳变无关；
     * 只要把偏移的变化量加到这个真值上，显示就会按预期移动，且不会被系统改时间污染。
     */
    private fun shiftAnchorBy(deltaMs: Long) {
        if (deltaMs == 0L) return
        val a = anchor ?: return
        anchor = Anchor(a.correctedMs + deltaMs, a.elapsedMs)
    }

    /** 抠到的时间戳若是 10 位秒级（小于 10^10）补成毫秒；已是 13 位毫秒则原样返回。 */
    internal fun normalizeEpochMs(raw: Long): Long = SyncSupport.normalizeEpochMs(raw)

    /**
     * 每次配置变化后调用，把设置里的修正量同步进时钟。
     *
     * [offsetMs] 存的是不含补偿的原始偏移；半程补偿只在这里按开关叠加一次，
     * 与 offsetMs 相加后得到 Clock.now 用的总修正。
     */
    fun applyPrefs(prefs: com.preciseclock.lh.data.Prefs) {
        prefCustomOffsetMs = prefs.customOffsetMs.toLong()
        prefCompensate = prefs.compensateDelay
        recomputeExtra()
    }

    /**
     * 由「手动修正 + 半程补偿」重算额外偏移。
     * rttMs 会在每次同步后变化，而补偿量依赖 rtt，所以同步成功、切换源之后都要重算一次，
     * 否则会一直沿用上一次的 rtt 算出补偿值。
     */
    private fun recomputeExtra() {
        val oldTotal = offsetMs + extraMs
        extraMs = SyncSupport.effectiveOffset(
            manualOffsetMs = prefCustomOffsetMs,
            rttMs = rttMs,
            compensateHalfRtt = prefCompensate,
            isNtp = currentIsNtp
        )
        // 按差值平移锚点：这里可能只是改了设置，offset 仍是旧基准测的，
        // 拿系统时钟重算会把期间的系统改时间一起算进去
        shiftAnchorBy((offsetMs + extraMs) - oldTotal)
    }

    /** 完整校时：5 次采样取最优，手动/自动同步都走这里。 */
    suspend fun sync(endpoint: TimeEndpoint): SyncResult {
        syncing = true
        return try {
            syncMutex.withLock { syncLocked(endpoint, SYNC_SAMPLE_COUNT) }
        } finally {
            syncing = false
        }
    }

    /**
     * 快速校时：只采样 1 次，拿到就用，用于「打开即抢」时尽快得到新校准。
     * 与完整校时共用同一把锁，不会并发写坏状态。
     */
    suspend fun quickSync(endpoint: TimeEndpoint): SyncResult {
        syncing = true
        return try {
            syncMutex.withLock { syncLocked(endpoint, 1) }
        } finally {
            syncing = false
        }
    }

    private suspend fun syncLocked(
        endpoint: TimeEndpoint,
        sampleCount: Int
    ): SyncResult = withContext(Dispatchers.IO) {
        if (endpoint.id == Sources.SYSTEM.id) {
            val at = System.currentTimeMillis()
            offsets[endpoint.id] = 0L
            rtts[endpoint.id] = 0L
            syncedAt[endpoint.id] = at
            if (endpoint.id == currentId) {
                offsetMs = 0L
                rttMs = 0L
                 lastSyncAt = at
                 clearCurrentError()
                 recomputeExtra()
                // 刚测完：偏移与当前系统时钟同一基准，重算锚点才是对的
                reanchorFromSystem()
            }
            save()
            appendSyncHistory(SyncHistoryEntry(
                at = at, sourceId = endpoint.id, sourceLabel = endpoint.label,
                success = true, offsetMs = 0L, rttMs = 0L, offsetRangeMs = 0L,
                sampleCount = 1, quality = SyncQuality.Stable
            ))
            bump()
            return@withContext SyncResult(true, 0L, 0L, endpoint.label, "")
        }

        // NTP 源：主源优先。主源有效样本达到质量阈值时，只用主源的 offset 中位数；
        // 主源不足时才用备用源补齐，避免 RTT 排序把备用服务器样本误写成主源结果。
        if (endpoint.ntpHost != null) {
            data class NtpSample(val offset: Long, val rtt: Long, val host: String)
            val samples = ArrayList<NtpSample>(sampleCount * 3)
            fun queryHost(host: String, count: Int) {
                Sntp.queryBatch(List(count) { host }, gapMs = SYNC_SAMPLE_GAP_MS)
                    .forEach { (_, pair) -> samples += NtpSample(pair.first, pair.second, host) }
            }

            queryHost(endpoint.ntpHost, sampleCount)
            val primary = samples.filter { it.host == endpoint.ntpHost }
            val backups = listOf("ntp.aliyun.com", "ntp.tencent.com", "ntp.ntsc.ac.cn")
                .filter { it != endpoint.ntpHost }
            if (primary.size < MIN_QUALITY_SAMPLES) {
                var need = (MIN_QUALITY_SAMPLES - primary.size).coerceAtMost(2)
                for (host in backups) {
                    if (need <= 0) break
                    val before = samples.size
                    queryHost(host, need)
                    need -= samples.size - before
                }
            }

            if (samples.isEmpty()) {
                markSourceFailure(endpoint.id)
                appendSyncHistory(SyncHistoryEntry(
                    at = System.currentTimeMillis(), sourceId = endpoint.id,
                    sourceLabel = endpoint.label, success = false, offsetMs = offsetMs,
                    rttMs = rttMs, offsetRangeMs = 0L, sampleCount = 0,
                    quality = SyncQuality.Unknown, failure = SyncFailure.NtpNoResponse
                ))
                if (endpoint.id == currentId) {
                    recordFailure(endpoint.id, "NTP no response", SyncFailure.NtpNoResponse)
                    syncOffsetRangeMs = 0L
                    syncRttRangeMs = 0L
                    syncSampleCount = 0
                    syncQuality = SyncQuality.Unknown
                }
                bump()
                return@withContext SyncResult(false, offsetMs, rttMs, endpoint.label, "NTP no response", SyncFailure.NtpNoResponse)
            }

            val primaryUsable = primary.size >= MIN_QUALITY_SAMPLES
            val pool = if (primaryUsable) primary else samples
            val sortedOffsets = pool.sortedBy { it.offset }
            val median = sortedOffsets[sortedOffsets.size / 2]
            val medianRtt = pool.map { it.rtt }.sorted()[pool.size / 2]
            val stability = SyncSupport.stabilityOrEmpty(pool.map { it.offset to it.rtt })
            val at = System.currentTimeMillis()
            // 主源达到阈值就记主源；只有主源完全没有样本时才切到真实备用源。
            val hitEndpoint = if (primary.isEmpty()) {
                Sources.byNtpHost(median.host) ?: endpoint
            } else endpoint
            offsets[hitEndpoint.id] = median.offset
            rtts[hitEndpoint.id] = medianRtt
            syncedAt[hitEndpoint.id] = at
            markSourceSuccess(hitEndpoint.id)
            if (endpoint.id == currentId) {
                if (hitEndpoint.id != endpoint.id) select(hitEndpoint.id)
                offsetMs = median.offset
                rttMs = medianRtt
                syncOffsetRangeMs = stability.offsetRangeMs
                syncRttRangeMs = stability.rttRangeMs
                syncSampleCount = stability.count
                syncQuality = SyncSupport.syncQuality(stability, SYNC_SAMPLE_COUNT)
                usedFallback = hitEndpoint.id != endpoint.id || (!primaryUsable && primary.isNotEmpty())
                lastSyncAt = at
                clearCurrentError()
                recomputeExtra()
                reanchorFromSystem()
            }
            save()
            appendSyncHistory(SyncHistoryEntry(
                at = at, sourceId = hitEndpoint.id, sourceLabel = hitEndpoint.label,
                success = true, offsetMs = median.offset, rttMs = medianRtt,
                offsetRangeMs = stability.offsetRangeMs, sampleCount = stability.count,
                quality = SyncSupport.syncQuality(stability, SYNC_SAMPLE_COUNT)
            ))
            bump()
            val note = if (!primaryUsable && primary.isNotEmpty()) {
                "Primary samples low; fallback-assisted"
            } else if (hitEndpoint.id != endpoint.id) {
                "Fallback ${median.host}"
            } else ""
            if (endpoint.id != currentId) usedFallback = false
            return@withContext SyncResult(true, median.offset, medianRtt, hitEndpoint.label, note)
        }

        // 明文 HTTP 自 1.33 起被网络安全策略全局禁止（只有内置拼多多接口例外）。
        // 老用户的自定义源或备份导入里可能还留着 http 地址，这里直接给出可读原因，
        // 而不是让它在几秒超时后报一句含糊的「连接失败」。
        if (endpoint.url.startsWith("http://", ignoreCase = true) && endpoint.id != "pdd") {
            markSourceFailure(endpoint.id)
            recordFailure(endpoint.id, "cleartext blocked", SyncFailure.CleartextBlocked)
            appendSyncHistory(SyncHistoryEntry(
                at = System.currentTimeMillis(), sourceId = endpoint.id,
                sourceLabel = endpoint.label, success = false, offsetMs = offsetMs,
                rttMs = rttMs, offsetRangeMs = 0L, sampleCount = 0,
                quality = SyncQuality.Unknown, failure = SyncFailure.CleartextBlocked
            ))
            bump()
            return@withContext SyncResult(
                false, offsetMs, rttMs, endpoint.label, "cleartext blocked", SyncFailure.CleartextBlocked
            )
        }

        val samples = ArrayList<Pair<Long, Long>>(sampleCount)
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

                // 时间点必须打在「收到响应头」这一刻：body 下载耗时不属于网络往返，
                // 算进 rtt 会让 rtt/2 把显示时间往后推（首页 HTML 动辄几百毫秒）。
                val t1Elapsed = SystemClock.elapsedRealtime()
                val t1Wall = t0Wall + (t1Elapsed - t0Elapsed)

                // 没有正则的源只靠 Date 头取时间，body 没有任何用处：不读，省流量也省时间
                var body = ""
                if (endpoint.regex != null) {
                    try {
                        body = c.inputStream.bufferedReader().use {
                            SyncSupport.readLimited(it, HTTP_BODY_LIMIT)
                        }
                    } catch (_: Exception) {
                        // 有些源会返回 4xx，但 Date 头依然可用
                    }
                }

                when (val outcome = parseOutcome(endpoint, body, dateHeader)) {
                    is ParseOutcome.Ok -> {
                        val server = outcome.ms
                        val rtt = t1Elapsed - t0Elapsed
                        val offset = SyncSupport.measuredOffset(server, t1Wall)

                        val sample = offset to rtt
                        samples += sample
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

        repeat(sampleCount) { index ->
            attempt()?.let { error = it }
            // 相邻请求留一点间隔，减少同一无线突发队列对所有样本的共同影响；
            // 最后一次后不等待，失败路径已有下面的错误返回。
            if (index < sampleCount - 1) kotlinx.coroutines.delay(SYNC_SAMPLE_GAP_MS)
        }

        if (!found) {
            markSourceFailure(endpoint.id)
            val reason = parseFailure ?: netFailure ?: SyncFailure.ConnectFailed
            appendSyncHistory(SyncHistoryEntry(
                at = System.currentTimeMillis(), sourceId = endpoint.id,
                sourceLabel = endpoint.label, success = false, offsetMs = offsetMs,
                rttMs = rttMs, offsetRangeMs = 0L, sampleCount = 0,
                quality = SyncQuality.Unknown, failure = reason
            ))
            if (endpoint.id == currentId) {
                recordFailure(endpoint.id, error.ifBlank { "sync failed" }, reason)
                syncOffsetRangeMs = 0L
                syncRttRangeMs = 0L
                syncSampleCount = 0
                syncQuality = SyncQuality.Unknown
            }
            bump()
            android.util.Log.w("PreciseClock", "sync fail ${endpoint.label}: ${error.ifBlank { "sync failed" }}")
            return@withContext SyncResult(
                false, offsetMs, rttMs, endpoint.label, error.ifBlank { "sync failed" }, reason
            )
        }

        val at = System.currentTimeMillis()
        val stability = SyncSupport.stabilityOf(samples)
        offsets[endpoint.id] = bestOffset
        rtts[endpoint.id] = bestRtt
        syncedAt[endpoint.id] = at
        markSourceSuccess(endpoint.id)
        if (endpoint.id == currentId) {
            offsetMs = bestOffset
            rttMs = bestRtt
            syncOffsetRangeMs = stability.offsetRangeMs
            syncRttRangeMs = stability.rttRangeMs
            syncSampleCount = stability.count
            syncQuality = SyncSupport.syncQuality(stability, SYNC_SAMPLE_COUNT)
            usedFallback = false
            lastSyncAt = at
            clearCurrentError()
            recomputeExtra()
            reanchorFromSystem()
        }
        save()
        appendSyncHistory(SyncHistoryEntry(
            at = at, sourceId = endpoint.id, sourceLabel = endpoint.label,
            success = true, offsetMs = bestOffset, rttMs = bestRtt,
            offsetRangeMs = stability.offsetRangeMs, sampleCount = stability.count,
            quality = SyncSupport.syncQuality(stability, SYNC_SAMPLE_COUNT)
        ))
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

    /** 编译后的正则缓存：同一个自定义源的正则不变，避免每次采样都重编译。 */
    private val regexCache = ConcurrentHashMap<String, Regex?>()

    private fun parseOutcome(endpoint: TimeEndpoint, body: String, dateHeader: Long): ParseOutcome {
        endpoint.regex?.let { pattern ->
            val regex = regexCache.getOrPut(pattern) { runCatching { Regex(pattern) }.getOrNull() }
            val m = regex?.let { runCatching { it.find(body) }.getOrNull() }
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
     * SimpleDateFormat 既昂贵又非线程安全。原来用全局 LRU + synchronized 串行化，
     * 悬浮窗逐帧格式化时每次都要抢同一把锁。改为 ThreadLocal：每个线程持有自己的
     * 实例，无锁、无竞争；格式或语言变化时只重建当前线程的实例。
     */
    private val localFormat = ThreadLocal<Pair<String, SimpleDateFormat>>()

    fun format(ms: Long, pattern: String): String {
        // 跟随应用内所选语言；未显式选择时回落系统默认。不依赖 Locale.setDefault 的进程级改写。
        val loc = com.preciseclock.lh.LocaleHelper.appLocale ?: Locale.getDefault()
        val pat = pattern.ifBlank { FALLBACK }
        val key = pat + "|" + loc.toLanguageTag()
        var held = localFormat.get()
        if (held == null || held.first != key) {
            val fmt = runCatching { SimpleDateFormat(pat, loc) }
                .getOrElse { SimpleDateFormat(FALLBACK, loc) }
            held = key to fmt
            localFormat.set(held)
        }
        return held.second.format(Date(ms))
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
