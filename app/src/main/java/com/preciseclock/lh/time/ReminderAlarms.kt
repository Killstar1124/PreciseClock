package com.preciseclock.lh.time

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.content.edit
import androidx.core.net.toUri
import com.preciseclock.lh.data.ClockEvent
import com.preciseclock.lh.data.Events
import com.preciseclock.lh.data.Prefs

/**
 * 到点提醒的闹钟排程。
 *
 * 之前提醒靠进程内每秒轮询（Application 上的协程），进程一旦被系统回收就彻底不响。
 * 现在改成系统精确闹钟：到点由 [ReminderReceiver] 拉起进程发通知，
 * 与进程是否活着无关；开机、应用更新、改系统时间后由 [BootReceiver] 重建。
 *
 * 1.35 起改成「一条事件一颗闹钟」：较早的版本只给当前倒计时那一条排程，其余事件到点不会响。
 * 同一个 requestCode + 同一个 Intent（component + action）视为同一颗闹钟，重排前先 cancel，避免堆叠。
 */
object ReminderAlarms {

    /** 1.34 及之前是全局独占的一颗闹钟；升级后先清掉它，免得旧槽位和新的一套并存 */
    private const val REQ_LEGACY_REMIND = 4001
    /** 提醒 / 稍后提醒各占一个固定 requestCode；事件身份靠 Intent 的 data Uri 区分（见下） */
    private const val REQ_REMIND_BASE = 5_000
    private const val REQ_SNOOZE_BASE = 200_000

    const val ACTION_REMIND = "com.preciseclock.lh.action.EVENT_REMIND"
    const val ACTION_SNOOZE = "com.preciseclock.lh.action.EVENT_SNOOZE"
    const val ACTION_SNOOZE_FIRE = "com.preciseclock.lh.action.EVENT_SNOOZE_FIRE"

    const val EXTRA_EVENT_ID = "event_id"
    const val EXTRA_MINUTES = "snooze_minutes"

    /**
     * 这颗闹钟为「哪一次到点」而排。事件可能因为冷启动补课被顺延到下一周期，
     * 只有带上原始时刻，[EventReminder.fire] 才能分清该发「还有 N 分钟」还是「已到点」。
     */
    const val EXTRA_DUE_AT = "due_at"

    /** 没有精确闹钟权限时的兜底窗口：到点后一分钟内必定触发。 */
    private const val INEXACT_WINDOW_MS = 60_000L

    /**
     * 已排闹钟清单，单独存一份。
     *
     * 闹钟身份由事件 id 派生，事件删掉之后 id 就不在 [Events.all] 里了；
     * 只按当前事件遍历的取消逻辑会漏掉它，那颗闹钟要等到点自己触发才消失，
     * 到点时还会把进程拉起来、发一条本该不存在的提醒。
     */
    private const val ALARM_PREFS = "precise_clock_alarms"
    private const val KEY_SCHEDULED = "scheduled_ids"
    private const val KEY_SNOOZE = "snooze_ids"

    /**
     * 这条事件下一次该响的时刻：
     * 有提前量就先在「目标 - 提前量」响一次，到点再响一次；两者都已过去则没有可排的。
     */
    fun nextTrigger(event: ClockEvent, now: Long): Long? {
        val advance = Events.remindAt(event)
        return when {
            advance > now -> advance
            event.targetMillis > now -> event.targetMillis
            else -> null
        }
    }

    /** 按当前事件列表重排：没开提醒时只取消；开着就为每条未结束的事件各排一颗。 */
    fun reschedule(ctx: Context) {
        val app = ctx.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return

        // 只清主提醒，保留本次进程内已排的 snooze：延后闹钟是按「稍后提醒」那一刻的
        // 绝对时刻排的，不随事件重排而移动；snooze 响过由 forgetSnooze 从清单摘除。
        // 注意：系统闹钟不跨重启，开机时由 clearSnoozeOnBoot 清掉这份清单，避免僵尸 id。
        cancelScheduled(app, am, cancelSnooze = false)
        if (!Prefs.get(app).eventRemind) return

        // 痛点 21：闹钟的系统触发时刻 = 事件目标校准时刻 - 当前 offset，
        // 让 AlarmManager（系统墙钟）与倒计时/Clock.now（校准后）使用同一时间基准。
        val now = Clock.systemToCorrected(System.currentTimeMillis())
        // 每条未结束的事件都排：不再只跟"当前倒计时"那一条走，其余事件到点同样要提醒
        val scheduled = LinkedHashSet<String>()
        Events.upcoming(now).forEach { event ->
            val at = nextTrigger(event, now) ?: return@forEach
            // nextTrigger 只会返回 > now 的时刻，无需再对 <= now 兜底（原 SOON_MS 分支不可达）。
            val fireAt = Clock.correctedToSystem(at)
            // 只记真的排成功的：排失败（权限被撤、系统拒绝）的 id 留在清单里，
            // 下次重排会去 cancel 一颗并不存在的闹钟，清单也会越攒越脏
            if (schedule(app, am, event.id, fireAt, event.targetMillis)) scheduled += event.id
        }
        saveScheduled(app, scheduled)
    }

    /**
     * 开机/应用更新后清掉 snooze 清单。
     * 系统闹钟不跨重启，之前点的「稍后提醒」到点不会再响；清单若留着就是僵尸 id，
     * 之后重排会反复 cancel 一颗不存在的闹钟。这里直接清空（承认 snooze 不跨重启）。
     */
    fun clearSnoozeOnBoot(ctx: Context) {
        val app = ctx.applicationContext
        saveSnooze(app, emptySet())
    }

    /** 删除/取消某条事件时，连它已排的稍后提醒一起撤掉，避免白跑一次流程。 */
    fun cancelSnoozeFor(ctx: Context, eventId: String?) {
        if (eventId.isNullOrBlank()) return
        val app = ctx.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        runCatching { am.cancel(snoozePending(app, eventId)) }
        forgetSnooze(app, eventId)
    }

    /** 只取消不重排（关闭提醒开关、或事件数据被整体替换时用）。 */
    fun cancel(ctx: Context) {
        val app = ctx.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        cancelScheduled(app, am, cancelSnooze = true)
    }

    /** 通知上的「稍后提醒」：minutes 分钟后为同一条事件再响一次，不动事件本身。 */
    fun snooze(ctx: Context, eventId: String?, minutes: Int) {
        if (eventId.isNullOrBlank()) return
        val app = ctx.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        // 稍后提醒也是相对「校准后的现在」推 N 分钟，得到校准域时刻，
        // 再折算回系统墙钟——AlarmManager 只认系统时刻，不能直接喂校准域值。
        val atCorrected = Clock.systemToCorrected(System.currentTimeMillis()) +
            minutes.coerceIn(1, 24 * 60) * 60_000L
        val at = Clock.correctedToSystem(atCorrected)
        val pi = snoozePending(app, eventId)
        runCatching { am.cancel(pi) }
        val ok = runCatching {
            if (canScheduleExact(app)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setWindow(AlarmManager.RTC_WAKEUP, at, INEXACT_WINDOW_MS, pi)
            }
        }.isSuccess
        if (ok) saveSnooze(app, storedSnooze(app) + eventId)
    }

    /**
     * 延后提醒已经响过：把这条从清单里摘掉。
     * 不摘也能工作（下次重排会统一清空），但清单会一直挂着已经响完的 id，排查时看不出真实状态。
     */
    fun forgetSnooze(ctx: Context, eventId: String?) {
        if (eventId.isNullOrBlank()) return
        val app = ctx.applicationContext
        val ids = storedSnooze(app)
        if (eventId in ids) saveSnooze(app, ids - eventId)
    }

    /**
     * 当前能否排精确闹钟。
     * Android 12 起 setExactAndAllowWhileIdle 需要「闹钟与提醒」权限；
     * 声明了 USE_EXACT_ALARM 的 33+ 设备默认就有，但国产 ROM 的省电策略仍可能回收，故界面要能读到这个结果做引导。
     */
    fun canScheduleExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    /** 是否被列入了电池优化豁免（未豁免时部分 ROM 会在深度休眠里压掉闹钟）。 */
    fun batteryUnrestricted(ctx: Context): Boolean {
        val pm = ctx.getSystemService(PowerManager::class.java) ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(true)
    }

    /**
     * 通知总开关是否打开。
     * Android 13 起 POST_NOTIFICATIONS 被拒之后，nm.notify 既不报错也不显示，
     * 到点提醒会彻底无声——必须能读到这个状态并在界面上给出入口。
     */
    fun canNotify(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return true
        return runCatching { nm.areNotificationsEnabled() }.getOrDefault(true)
    }

    // ---------------- 内部：排程与取消 ----------------

    private fun schedule(app: Context, am: AlarmManager, eventId: String, fireAt: Long, dueAt: Long): Boolean {
        val pi = remindPending(app, eventId, dueAt)
        return runCatching {
            if (canScheduleExact(app)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi)
            } else {
                // 用户没授予「闹钟与提醒」权限：退化为窗口闹钟，仍会响，只是可能有几十秒偏差
                am.setWindow(AlarmManager.RTC_WAKEUP, fireAt, INEXACT_WINDOW_MS, pi)
            }
        }.isSuccess
    }

    /**
     * 取消所有已知槽位：**清单里的 id ∪ 当前事件 id**。
     *
     * 只按 [Events.all] 遍历是老版本的写法，事件删掉后它就不在列表里了，
     * 那颗闹钟再也取消不到，只能等它到点自己触发；清单补上了这一块。
     *
     * [cancelSnooze] = false 时只清主提醒、保留 snooze 闹钟与清单：
     * 重排主提醒不应该顺手取消用户点过的「稍后提醒」。
     */
    private fun cancelScheduled(app: Context, am: AlarmManager, cancelSnooze: Boolean = true) {
        runCatching { am.cancel(legacyPending(app)) }
        val live = Events.all().map { it.id }
        (storedScheduled(app) + live).forEach { id ->
            runCatching { am.cancel(remindPending(app, id, 0L)) }
        }
        saveScheduled(app, emptySet())
        if (cancelSnooze) {
            (storedSnooze(app) + live).forEach { id ->
                runCatching { am.cancel(snoozePending(app, id)) }
            }
            saveSnooze(app, emptySet())
        }
    }

    // ---------------- 已排清单的读写 ----------------

    private fun alarmPrefs(app: Context) =
        app.getSharedPreferences(ALARM_PREFS, Context.MODE_PRIVATE)

    private fun storedScheduled(app: Context): Set<String> =
        AlarmIdCodec.decode(alarmPrefs(app).getString(KEY_SCHEDULED, null))

    private fun storedSnooze(app: Context): Set<String> =
        AlarmIdCodec.decode(alarmPrefs(app).getString(KEY_SNOOZE, null))

    private fun saveScheduled(app: Context, ids: Set<String>) {
        alarmPrefs(app).edit { putString(KEY_SCHEDULED, AlarmIdCodec.encode(ids)) }
    }

    private fun saveSnooze(app: Context, ids: Set<String>) {
        alarmPrefs(app).edit { putString(KEY_SNOOZE, AlarmIdCodec.encode(ids)) }
    }

    /** 旧版全局独占闹钟的身份；升级后重排前先把它清掉。 */
    private fun legacyPending(app: Context): PendingIntent =
        PendingIntent.getBroadcast(
            app,
            REQ_LEGACY_REMIND,
            Intent(app, ReminderReceiver::class.java).setAction(ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun remindPending(app: Context, eventId: String, dueAt: Long): PendingIntent =
        PendingIntent.getBroadcast(
            app,
            REQ_REMIND_BASE,
            Intent(app, ReminderReceiver::class.java)
                .setAction(ACTION_REMIND)
                // data Uri 参与 PendingIntent 身份比对（extras 不参与）：一条事件一颗闹钟，
                // 不再靠事件 id 哈希取模挤同一批 requestCode，避免不同事件同余互相覆盖。
                .setData(("remind://" + Uri.encode(eventId)).toUri())
                .putExtra(EXTRA_EVENT_ID, eventId)
                .putExtra(EXTRA_DUE_AT, dueAt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun snoozePending(app: Context, eventId: String): PendingIntent =
        PendingIntent.getBroadcast(
            app,
            REQ_SNOOZE_BASE,
            Intent(app, ReminderReceiver::class.java)
                .setAction(ACTION_SNOOZE_FIRE)
                .setData(("snooze://" + Uri.encode(eventId)).toUri())
                .putExtra(EXTRA_EVENT_ID, eventId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
