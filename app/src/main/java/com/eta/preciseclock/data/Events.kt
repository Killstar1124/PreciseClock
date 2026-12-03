package com.eta.preciseclock.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * 一个倒计时事件：标题 + 目标时刻（epoch 毫秒，按本机时区解析）。
 * repeat 为 none 时是一次性事件；daily / weekly 到点后自动顺延下一周期。
 */
data class ClockEvent(
    val id: String,
    val title: String,
    val targetMillis: Long,
    val active: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val repeat: String = "none"
)

object Events {

    private const val PREFS = "precise_clock_events"
    private const val KEY = "events"

    const val REPEAT_NONE = "none"
    const val REPEAT_DAILY = "daily"
    const val REPEAT_WEEKLY = "weekly"

    /** 目标时刻合法上限：约 2243 年，超出视为坏数据丢弃 */
    private const val MAX_TARGET = 8_640_000_000_000L

    private var cache: List<ClockEvent> = emptyList()

    /** 进程启动 / 进页面时读回；解析失败回退空列表，不崩。过期事件的激活标志一并清掉并落库。 */
    fun load(ctx: Context) {
        val raw = sp(ctx).getString(KEY, null) ?: return
        val parsed = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val target = o.optLong("target", 0L)
                if (target <= 0L || target > MAX_TARGET) return@mapNotNull null
                ClockEvent(
                    id = o.optString("id").ifBlank { "evt_$target" },
                    title = o.optString("title").ifBlank { "" },
                    targetMillis = target,
                    active = o.optBoolean("active", false),
                    createdAt = o.optLong("created", System.currentTimeMillis()),
                    repeat = o.optString("repeat", REPEAT_NONE).ifBlank { REPEAT_NONE }
                )
            }
        }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        val changed = parsed.any { it.active && it.targetMillis <= now }
        cache = if (changed) parsed.map {
            if (it.active && it.targetMillis <= now) it.copy(active = false) else it
        } else parsed
        if (changed) persist(ctx, cache)
    }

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

    fun add(ctx: Context, title: String, targetMillis: Long, repeat: String = REPEAT_NONE): ClockEvent {
        val event = ClockEvent(
            id = "evt_" + System.currentTimeMillis(),
            title = title.trim().ifBlank { ctx.getString(com.eta.preciseclock.R.string.event_default_title) },
            targetMillis = targetMillis,
            repeat = repeat
        )
        save(ctx, cache + event)
        return event
    }

    fun update(ctx: Context, id: String, title: String, targetMillis: Long, repeat: String = REPEAT_NONE) {
        val future = targetMillis > System.currentTimeMillis()
        save(ctx, cache.map { e ->
            if (e.id != id) e
            // 改到过去时刻就不再保持激活；改回未来才保留原激活态
            else e.copy(
                title = title.trim().ifBlank { e.title },
                targetMillis = targetMillis,
                repeat = repeat,
                active = e.active && future
            )
        })
    }

    fun remove(ctx: Context, id: String) {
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
    fun onDue(ctx: Context, id: String): Boolean {
        val event = cache.firstOrNull { it.id == id } ?: return false
        val repeating = event.repeat != REPEAT_NONE
        save(ctx, cache.map { e ->
            if (e.id != id) e
            else if (repeating) e.copy(targetMillis = nextOccurrence(e.targetMillis, e.repeat, System.currentTimeMillis()))
            else e.copy(active = false)
        })
        return repeating
    }

    /** 清空全部已结束事件。 */
    fun clearEnded(ctx: Context, now: Long) {
        save(ctx, cache.filter { it.targetMillis > now })
    }

    /** 顺延一周期；若错过多个周期，一直加到未来时刻。 */
    private fun nextOccurrence(target: Long, repeat: String, now: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = target
        val field = if (repeat == REPEAT_WEEKLY) Calendar.WEEK_OF_YEAR else Calendar.DAY_OF_YEAR
        do {
            cal.add(field, 1)
        } while (cal.timeInMillis <= now)
        return cal.timeInMillis
    }

    private fun save(ctx: Context, list: List<ClockEvent>) {
        cache = list
        persist(ctx, list)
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
                }
            )
        }
        sp(ctx).edit().putString(KEY, arr.toString()).apply()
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
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val target = o.optLong("target", 0L)
                if (target <= 0L || target > MAX_TARGET) return@mapNotNull null
                ClockEvent(
                    id = o.optString("id").ifBlank { "evt_$target" },
                    title = o.optString("title").ifBlank { "" },
                    targetMillis = target,
                    active = o.optBoolean("active", false),
                    createdAt = o.optLong("created", System.currentTimeMillis()),
                    repeat = o.optString("repeat", REPEAT_NONE).ifBlank { REPEAT_NONE }
                )
            }
        }.getOrDefault(null) ?: return

        val byId = incoming.associateBy { it.id }
        val merged = cache.map { byId[it.id] ?: it }.toMutableList()
        incoming.filterNot { inc -> cache.any { it.id == inc.id } }.let { merged.addAll(it) }

        // 全局只保留一条未过期的激活项；多条 active 时取最先遇到的一条。
        val now = System.currentTimeMillis()
        var keptActive = false
        val dedup = merged.map { e ->
            when {
                !e.active -> e
                e.targetMillis <= now -> e.copy(active = false)
                !keptActive -> { keptActive = true; e }
                else -> e.copy(active = false)
            }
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
