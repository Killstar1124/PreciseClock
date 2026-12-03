package com.eta.preciseclock.time

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.net.toUri
import com.eta.preciseclock.data.ClockEvent
import com.eta.preciseclock.data.Events
import com.eta.preciseclock.data.Prefs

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

    const val ACTION_REMIND = "com.eta.preciseclock.action.EVENT_REMIND"
    const val ACTION_SNOOZE = "com.eta.preciseclock.action.EVENT_SNOOZE"
    const val ACTION_SNOOZE_FIRE = "com.eta.preciseclock.action.EVENT_SNOOZE_FIRE"

    const val EXTRA_EVENT_ID = "event_id"
    const val EXTRA_MINUTES = "snooze_minutes"

    /**
     * 这颗闹钟为「哪一次到点」而排。事件可能因为冷启动补课被顺延到下一周期，
     * 只有带上原始时刻，[EventReminder.fire] 才能分清该发「还有 N 分钟」还是「已到点」。
     */
    const val EXTRA_DUE_AT = "due_at"

    /** 没有精确闹钟权限时的兜底窗口：到点后一分钟内必定触发。 */
    private const val INEXACT_WINDOW_MS = 60_000L

    /** 提前量已经落在过去、但目标还在未来时，立刻补响一次，别让这次提醒彻底错过。 */
    private const val SOON_MS = 3_000L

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

        // 先无条件清掉所有已排的：下面无论排不排，旧的那些都不能留着
        cancelScheduled(app, am)
        if (!Prefs.get(app).eventRemind) return

        val now = System.currentTimeMillis()
        // 每条未结束的事件都排：不再只跟"当前倒计时"那一条走，其余事件到点同样要提醒
        Events.upcoming(now).forEach { event ->
            val at = nextTrigger(event, now) ?: return@forEach
            val fireAt = if (at <= now) now + SOON_MS else at
            schedule(app, am, event.id, fireAt, event.targetMillis)
        }
    }

    /** 只取消不重排（关闭提醒开关、或事件数据被整体替换时用）。 */
    fun cancel(ctx: Context) {
        val app = ctx.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        cancelScheduled(app, am)
    }

    /** 通知上的「稍后提醒」：minutes 分钟后为同一条事件再响一次，不动事件本身。 */
    fun snooze(ctx: Context, eventId: String?, minutes: Int) {
        if (eventId.isNullOrBlank()) return
        val app = ctx.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val at = System.currentTimeMillis() + minutes.coerceIn(1, 24 * 60) * 60_000L
        val pi = snoozePending(app, eventId)
        runCatching { am.cancel(pi) }
        runCatching {
            if (canScheduleExact(app)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setWindow(AlarmManager.RTC_WAKEUP, at, INEXACT_WINDOW_MS, pi)
            }
        }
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

    private fun schedule(app: Context, am: AlarmManager, eventId: String, fireAt: Long, dueAt: Long) {
        val pi = remindPending(app, eventId, dueAt)
        runCatching {
            if (canScheduleExact(app)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi)
            } else {
                // 用户没授予「闹钟与提醒」权限：退化为窗口闹钟，仍会响，只是可能有几十秒偏差
                am.setWindow(AlarmManager.RTC_WAKEUP, fireAt, INEXACT_WINDOW_MS, pi)
            }
        }
    }

    /**
     * 取消所有已知槽位。
     * 事件删掉之后 id 就不在列表里了，那种残留闹钟不在这里清；它响的时候 [EventReminder.fire] 找不到事件，
     * 只会安静地重排一次，不会弹任何东西。
     */
    private fun cancelScheduled(app: Context, am: AlarmManager) {
        runCatching { am.cancel(legacyPending(app)) }
        Events.all().forEach { event ->
            runCatching { am.cancel(remindPending(app, event.id, 0L)) }
            runCatching { am.cancel(snoozePending(app, event.id)) }
        }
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
