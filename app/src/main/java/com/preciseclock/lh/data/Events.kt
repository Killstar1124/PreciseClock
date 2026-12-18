package com.preciseclock.lh.data

import android.content.Context
import androidx.core.content.edit
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.ReminderAlarms
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * 一个倒计时事件：标题 + 目标时刻（epoch 毫秒，按本机时区解析）。
 * repeat 为 none 时是一次性事件；daily / weekday / weekly / monthly 到点后自动顺延下一周期。
 * leadMinutes 是提醒提前量：0 表示正好在目标时刻提醒。
 */
data class ClockEvent(
    val id: String,
    val title: String,
    val targetMillis: Long,
    val active: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val repeat: String = "none",
    val leadMinutes: Int = 0,
    /** 月度重复的原始日号（1-31），短月顺延时用它 clamp 到月末，下月才回原日号。0 = 未记录，回退用 target 的日号。 */
    val monthAnchorDay: Int = 0
)

object Events {

    private const val PREFS = "precise_clock_events"
    private const val KEY = "events"

    const val REPEAT_NONE = "none"
    const val REPEAT_DAILY = "daily"
    /** 工作日：周一到周五，到点后跳过周末推到下一个工作日 */
    const val REPEAT_WEEKDAY = "weekday"
    const val REPEAT_WEEKLY = "weekly"
    const val REPEAT_MONTHLY = "monthly"

    /** 重复周期白名单：备份里的脏值（拼错、旧版本残留）一律回落到一次性，避免被当成 daily 顺延。 */
    fun normalizeRepeat(raw: String?): String = when (raw?.trim()?.lowercase(Locale.ROOT)) {
        REPEAT_DAILY -> REPEAT_DAILY
        REPEAT_WEEKDAY -> REPEAT_WEEKDAY
        REPEAT_WEEKLY -> REPEAT_WEEKLY
        REPEAT_MONTHLY -> REPEAT_MONTHLY
        else -> REPEAT_NONE
    }

    /** 提醒提前量上限：一天。备份里的超大值/负值一律钳到合法区间。 */
    internal const val MAX_LEAD_MINUTES = 1440

    internal fun clampLead(raw: Int): Int = raw.coerceIn(0, MAX_LEAD_MINUTES)

    /** 目标时刻合法上限：约 2243 年，超出视为坏数据丢弃 */
    private const val MAX_TARGET = 8_640_000_000_000L

    /** 目标时刻是否可用；本地存储和备份导入共用同一把尺子，纯函数供单测调用。 */
    internal fun isValidTarget(target: Long): Boolean = target > 0L && target <= MAX_TARGET

    private var cache: List<ClockEvent> = emptyList()

    /**
     * 进程启动 / 进页面时读回；解析失败回退空列表，不崩。
     *
     * [normalize] 表示读回后是否立即做过期归一化：
     * - Application 首启时 Events.load 先于 Clock.init，此刻 offset 还没读回，不能归一化
     *   （事件目标存的是校准域时刻，用系统墙钟比较会误清/误顺延），传 false，
     *   等 Clock.init 之后由 [normalizeAfterClock] 用校准基准补做一次；
     * - Activity  onCreate / 运行期调用时 Clock 已初始化，传 true（默认），直接用 Clock.now。
     */
    fun load(ctx: Context, normalize: Boolean = true) {
        val raw = sp(ctx).getString(KEY, null) ?: return
        val parsed = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val target = o.optLong("target", 0L)
                if (!isValidTarget(target)) return@mapNotNull null
                ClockEvent(
                    id = o.optString("id").ifBlank { "evt_$target" },
                    title = o.optString("title").ifBlank { "" },
                    targetMillis = target,
                    active = o.optBoolean("active", false),
                    createdAt = o.optLong("created", System.currentTimeMillis()),
                    repeat = normalizeRepeat(o.optString("repeat", REPEAT_NONE)),
                    leadMinutes = clampLead(o.optInt("lead", 0)),
                    monthAnchorDay = o.optInt("anchor", dayOfMonth(target))
                )
            }
        }.getOrDefault(emptyList())
        if (!normalize) {
            cache = parsed
            return
        }
        // Clock 已初始化：事件目标是校准域时刻，用同样校准域的 Clock.now 比较。
        val normalized = normalizeOnLoad(parsed, Clock.now)
        cache = normalized
        if (normalized != parsed) persist(ctx, cache)
    }

    /** Clock.init 之后调用：用校准域基准对首启读入的事件补做一次过期归一化。 */
    fun normalizeAfterClock(ctx: Context) {
        val normalized = normalizeOnLoad(cache, Clock.now)
        if (normalized != cache) {
            cache = normalized
            persist(ctx, cache)
        }
    }

    /**
     * 读回时的归一化（纯函数，便于单测）：
     * - 一次性事件过期 → 取消激活（已结束）；
     * - 重复事件整个周期都过去了（关机 / 进程被系统停掉）→ 顺延到下一个未来周期，**保留激活**。
     *   这里若清激活，闹钟把进程拉起来那一刻重排就排不出下一颗，提醒链会永久断掉。
     */
    internal fun normalizeOnLoad(list: List<ClockEvent>, now: Long): List<ClockEvent> = list.map { e ->
        when {
            !e.active || e.targetMillis > now -> e
            e.repeat != REPEAT_NONE ->
                e.copy(targetMillis = nextOccurrence(e.targetMillis, e.repeat, now, e.monthAnchorDay))
            else -> e.copy(active = false)
        }
    }

    /**
     * 到点之后这条重复事件的新目标：按「被触发的那一次到点」顺延到下一个未来时刻；
     * 如果传进来的基准已经是未来时刻就直接沿用（防止重复调用一次跳两格）。纯函数，便于单测。
     */
    internal fun nextAfterDue(base: Long, repeat: String, now: Long, monthAnchorDay: Int = 0): Long =
        if (base > now) base else nextOccurrence(base, repeat, now, monthAnchorDay)

    fun all(): List<ClockEvent> = cache

    /** 未过期，按目标时刻从近到远。 */
    fun upcoming(now: Long): List<ClockEvent> =
        cache.filter { it.targetMillis > now }.sortedBy { it.targetMillis }

    /** 已结束，按目标时刻从近到远（最近结束的排前）。 */
    fun ended(now: Long): List<ClockEvent> =
        cache.filter { it.targetMillis <= now }.sortedByDescending { it.targetMillis }

    /** 当前展示的那条倒计时：必须仍是未过期的；过期后自动失效，界面退回当前时间。 */
    fun active(now: Long): ClockEvent? =
        cache.firstOrNull { it.active && it.targetMillis > now }

    fun add(
        ctx: Context,
        title: String,
        targetMillis: Long,
        repeat: String = REPEAT_NONE,
        leadMinutes: Int = 0
    ): ClockEvent {
        val event = ClockEvent(
            // 同一毫秒内连续建两条会撞 id，加一小段随机后缀；时间前缀留着方便按创建序排查
            id = "evt_" + System.currentTimeMillis() + "_" +
                java.util.UUID.randomUUID().toString().replace("-", "").take(6),
            title = title.trim().ifBlank { ctx.getString(com.preciseclock.lh.R.string.event_default_title) },
            // 和 load/导入 同一把尺子：越界时刻钳到合法区间，别让非法值落库
            targetMillis = targetMillis.coerceIn(1L, MAX_TARGET),
            repeat = normalizeRepeat(repeat),
            leadMinutes = clampLead(leadMinutes),
            monthAnchorDay = dayOfMonth(targetMillis)
        )
        save(ctx, cache + event)
        return event
    }

    fun update(
        ctx: Context,
        id: String,
        title: String,
        targetMillis: Long,
        repeat: String = REPEAT_NONE,
        leadMinutes: Int = 0
    ) {
        val future = targetMillis > Clock.systemToCorrected(System.currentTimeMillis())
        save(ctx, cache.map { e ->
            if (e.id != id) e
            // 改到过去时刻就不再保持激活；改回未来才保留原激活态
            else e.copy(
                title = title.trim().ifBlank { e.title },
                // 与 add/load 同一把尺子：别让非法时刻落库、到 load 才被丢弃。
                targetMillis = targetMillis.coerceIn(1L, MAX_TARGET),
                repeat = normalizeRepeat(repeat),
                leadMinutes = clampLead(leadMinutes),
                // 用户改了目标日就更新月度锚点；读到的是 clamp 后的时刻，取它的日号。
                monthAnchorDay = dayOfMonth(targetMillis.coerceIn(1L, MAX_TARGET)),
                active = e.active && future
            )
        })
    }

    fun remove(ctx: Context, id: String) {
        // 删除事件时连它已排的稍后提醒一起撤掉，否则到点会白跑一次流程、snooze 清单残留。
        ReminderAlarms.cancelSnoozeFor(ctx, id)
        save(ctx, cache.filterNot { it.id == id })
    }

    /** 把某条设为当前倒计时；全局只保留一条 active。 */
    fun activate(ctx: Context, id: String) {
        save(ctx, cache.map { it.copy(active = it.id == id) })
    }

    fun deactivate(ctx: Context, id: String) {
        save(ctx, cache.map { if (it.id == id) it.copy(active = false) else it })
    }

    /** 刚到期的当前倒计时：active 且目标时刻已过；供到点提醒检测。 */
    fun dueActive(now: Long): ClockEvent? =
        cache.firstOrNull { it.active && it.targetMillis <= now }

    /** 到点处理：重复事件顺延到下一个未来周期并保持激活；一次性事件取消激活。返回是否为重复事件。 */
    fun onDue(ctx: Context, id: String, fromMillis: Long = -1L): Boolean {
        val event = cache.firstOrNull { it.id == id } ?: return false
        val repeating = event.repeat != REPEAT_NONE
        // 与闹钟排程/倒计时统一基准（痛点 21）：运行期顺延判断用校准后的现在。
        val now = Clock.systemToCorrected(System.currentTimeMillis())
        // fromMillis 是"这次闹钟为哪一次到点排的"：冷启动时 load() 可能已经把目标顺延到下一周期，
        // 按原始时刻顺延才不会一次跳过两个周期；已经是未来时刻就直接沿用（防重复调用再跳一格）。
        val base = if (fromMillis > 0L) fromMillis else event.targetMillis
        val nextTarget = nextAfterDue(base, event.repeat, now, event.monthAnchorDay)
        save(ctx, cache.map { e ->
            if (e.id != id) e
            else if (repeating) e.copy(targetMillis = nextTarget, active = true)
            else e.copy(active = false)
        })
        return repeating
    }

    /** 清空全部已结束事件。 */
    fun clearEnded(ctx: Context, now: Long) {
        save(ctx, cache.filter { it.targetMillis > now })
    }

    /** 「恢复默认设置」用：连事件一起清空，内存缓存与存储同时清掉，并撤掉所有已排的闹钟。 */
    fun clearAll(ctx: Context) {
        cache = emptyList()
        sp(ctx).edit { remove(KEY) }
        ReminderAlarms.cancel(ctx)
    }

    /**
     * 顺延一周期；若错过多个周期，一直加到未来时刻。纯函数，供单测直接调用。
     * 工作日会把落在周六、周日的目标推到下一个工作日；每月按自然月推（31 号遇到短月落到月末）。
     */
    internal fun nextOccurrence(
        target: Long,
        repeat: String,
        now: Long,
        monthAnchorDay: Int = 0,
    ): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = target
        if (repeat == REPEAT_MONTHLY) {
            // 月度必须用原始锚点日重算每个月的目标日，不能从上次结果递推：
            // 1/31 递推会得到 2/28→3/28→…永久停在 28。用锚点日则 2/28、3/31 正确回位。
            // anchorDay<=0 时回退用 target 自己的日号（老备份/单测兼容）。
            val anchor = if (monthAnchorDay in 1..31) monthAnchorDay
                         else cal.get(Calendar.DAY_OF_MONTH)
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val minute = cal.get(Calendar.MINUTE)
            val second = cal.get(Calendar.SECOND)
            val ms = cal.get(Calendar.MILLISECOND)
            do {
                cal.add(Calendar.MONTH, 1)
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.set(Calendar.DAY_OF_MONTH, anchor.coerceAtMost(maxDay))
                cal.set(Calendar.HOUR_OF_DAY, hour)
                cal.set(Calendar.MINUTE, minute)
                cal.set(Calendar.SECOND, second)
                cal.set(Calendar.MILLISECOND, ms)
            } while (cal.timeInMillis <= now)
            return cal.timeInMillis
        }
        val field = when (repeat) {
            REPEAT_WEEKLY -> Calendar.WEEK_OF_YEAR
            else -> Calendar.DAY_OF_YEAR
        }
        do {
            cal.add(field, 1)
            if (repeat == REPEAT_WEEKDAY) {
                while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                    cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                ) {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                }
            }
        } while (cal.timeInMillis <= now)
        return cal.timeInMillis
    }

    /** 这条事件该在什么时候叫醒用户：目标时刻减去提前量。 */
    fun remindAt(event: ClockEvent): Long = event.targetMillis - event.leadMinutes * 60_000L

    /** 从 epoch 毫秒取本机时区的日号，作为月度重复的锚点。 */
    private fun dayOfMonth(millis: Long): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.DAY_OF_MONTH)

    private fun save(ctx: Context, list: List<ClockEvent>) {
        cache = list
        persist(ctx, list)
        // 任何一次增删改都可能改变「下一条要响的事件」，统一在这里重排精确闹钟，
        // 免得每个调用点各自记得（漏掉一处就是到点不响）。
        ReminderAlarms.reschedule(ctx)
    }

    /** 只写回本地，不动内存缓存（load 归一化后用）。 */
    private fun persist(ctx: Context, list: List<ClockEvent>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("target", e.targetMillis)
                    put("active", e.active)
                    put("created", e.createdAt)
                    put("repeat", e.repeat)
                    put("lead", e.leadMinutes)
                    if (e.monthAnchorDay > 0) put("anchor", e.monthAnchorDay)
                }
            )
        }
        sp(ctx).edit { putString(KEY, arr.toString()) }
    }

    // ---------------- 备份导出 / 导入 ----------------

    /** 导出成备份 JSON 里的数组字符串；空列表返回空串，不占位。 */
    fun exportJson(): String {
        if (cache.isEmpty()) return ""
        val arr = JSONArray()
        cache.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("target", e.targetMillis)
                    put("active", e.active)
                    put("created", e.createdAt)
                    put("repeat", e.repeat)
                    put("lead", e.leadMinutes)
                    if (e.monthAnchorDay > 0) put("anchor", e.monthAnchorDay)
                }
            )
        }
        return arr.toString()
    }

    /** 从备份 JSON 数组字符串恢复；按 id 合并：同 id 覆盖、新 id 追加，备份里没有的现有事件保留；格式不对就不动当前列表。 */
    fun restoreJson(ctx: Context, raw: String) {
        if (raw.isBlank()) return
        val incoming = runCatching {
            val arr = JSONArray(raw)
            // 幂等合并：备份里带 id 的条目按 id 覆盖本地同名项（保留 id），
            // 只有「缺 id」或「备份内部自身重复 id」时才分配新 id。
            // 旧实现把撞本地 id 的也改名，导致重复导入同一备份每次都追加副本、列表不断膨胀。
            val localIds = HashSet(cache.map { it.id })
            val assignedIds = HashSet<String>()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val target = o.optLong("target", 0L)
                if (!isValidTarget(target)) return@mapNotNull null
                val rawId = o.optString("id")
                var id = rawId.ifBlank {
                    "evt_${target}_" +
                        java.util.UUID.randomUUID().toString().replace("-", "").take(6)
                }
                // 备份内部重复 id（含两条缺 id 恰好同名的极端情况）才需要改名；
                // 与本地撞 id 不改名，交给下面的 byId 覆盖，保证重复导入幂等。
                if (id in assignedIds) {
                    var n = 1
                    while ("${id}_$n" in localIds || "${id}_$n" in assignedIds) n++
                    id = "${id}_$n"
                }
                assignedIds += id
                ClockEvent(
                    id = id,
                    title = o.optString("title").ifBlank { "" },
                    targetMillis = target,
                    active = o.optBoolean("active", false),
                    createdAt = o.optLong("created", System.currentTimeMillis()),
                    repeat = normalizeRepeat(o.optString("repeat", REPEAT_NONE)),
                    leadMinutes = clampLead(o.optInt("lead", 0)),
                    monthAnchorDay = o.optInt("anchor", dayOfMonth(target))
                )
            }
        }.getOrDefault(null) ?: return

        val byId = incoming.associateBy { it.id }
        val merged = cache.map { byId[it.id] ?: it }.toMutableList()
        incoming.filterNot { inc -> cache.any { it.id == inc.id } }.let { merged.addAll(it) }

        // 归一化与 load 共用一套规则：一次性过期取消激活，重复事件过期顺延到下一周期并保留激活。
        // 之前这里自己写了一份「过期一律清激活」，从备份恢复一条已过期的重复事件后提醒链会永久断掉。
        // 归一化基准必须是校准域（事件目标存的是校准域时刻），与倒计时/闹钟同源。
        val normalized = normalizeOnLoad(merged, Clock.systemToCorrected(System.currentTimeMillis()))

        // 全局只保留一条激活项：多条 active 时取最先到点的那条。
        val keepId = normalized.filter { it.active }.minByOrNull { it.targetMillis }?.id
        val dedup = normalized.map { e ->
            if (e.active && e.id != keepId) e.copy(active = false) else e
        }
        save(ctx, dedup)
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------------- 倒计时文本 ----------------

    /**
     * 剩余时长：不足一天 `HH:mm:ss`；超过一天 `D天 HH:mm:ss`。
     * 调用方先判断是否已结束；这里只负责正数差的格式化。
     */
    fun countdownText(targetMillis: Long, now: Long): String {
        var diff = targetMillis - now
        if (diff <= 0L) return "00:00:00"
        val day = diff / 86_400_000L
        diff %= 86_400_000L
        val hour = diff / 3_600_000L
        diff %= 3_600_000L
        val minute = diff / 60_000L
        diff %= 60_000L
        val second = diff / 1_000L
        val hms = String.format(Locale.US, "%02d:%02d:%02d", hour, minute, second)
        return if (day > 0) "$day $hms" else hms
    }
}
