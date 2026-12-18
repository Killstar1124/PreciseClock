package com.preciseclock.lh.time

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import com.preciseclock.lh.MainActivity
import com.preciseclock.lh.R
import com.preciseclock.lh.data.ClockEvent
import com.preciseclock.lh.data.Events
import com.preciseclock.lh.data.OpenRequest
import com.preciseclock.lh.data.Prefs

/**
 * 到点提醒的执行端。
 *
 * 由 [ReminderReceiver] 在系统闹钟到点时调用，进程是否常驻不影响。
 * 两种时机：目标还在未来 → 「即将到点」提醒，事件本身不动；目标已过 → 到点提醒，
 * 随后把事件交给 [Events.onDue]（重复事件顺延到下一周期，一次性事件取消激活）。
 *
 * 通知 id 按事件 id 派生：两条事件同时到点不会互相覆盖；点通知直接进事件页。
 * 每条通知都带 5 / 10 / 30 分钟「稍后提醒」，延后只重排一颗一次性闹钟，不改事件状态。
 */
object EventReminder {

    private const val CHANNEL_ID = "event_reminder"

    /** 通知 id 起始值；映射到其上的一段正数空间 */
    private const val NOTIFY_BASE = 2_000
    /** 通知 id 取值范围（远小于其他通知 id 段，避免冲突）。 */
    private const val NOTIFY_RANGE = 1_000_000

    /** 稍后提醒的档位（分钟） */
    private val SNOOZE_MINUTES = listOf(5, 10, 30)

    /**
     * 触发一次到点处理。
     * @param eventId 闹钟带上来的事件 id；为空时退回「按当前激活项扫描」。
     * @param snoozed 是否由「稍后提醒」触发：此时不改变事件状态，只补一次通知。
     */
    fun fire(ctx: Context, eventId: String? = null, snoozed: Boolean = false, dueAt: Long = 0L) {
        val app = ctx.applicationContext
        // 后台拉起时 applicationContext 没走过 attachBaseContext 的语言包裹；
        // 显式包一层，通知文案才跟随应用内所选语言（不再依赖 Locale.setDefault 全局改写）。
        val uiCtx = com.preciseclock.lh.LocaleHelper.wrap(app, Prefs.get(app).appLang)
        if (!Prefs.get(app).eventRemind) {
            ReminderAlarms.cancel(app)
            return
        }
        // 与闹钟排程、倒计时统一：用校准后的同一把尺子判断是否到点（痛点 21）。
        val now = Clock.systemToCorrected(System.currentTimeMillis())
        val event = if (eventId != null) {
            Events.all().firstOrNull { it.id == eventId }
        } else {
            Events.dueActive(now)
        }
        if (event == null) {
            // 事件已被删除或已处理过：排下一颗或取消，别留下空响
            ReminderAlarms.reschedule(app)
            return
        }

        if (snoozed) {
            notify(uiCtx, event, advanceMinutes = null)
            // 这颗延后闹钟已经响完，从已排清单里摘掉；留着只会在下次重排时多 cancel 一次
            ReminderAlarms.forgetSnooze(app, eventId)
            return
        }

        // 这颗闹钟是为「哪一次到点」排的：冷启动时 load() 可能已经把目标顺延到下一周期，
        // 拿闹钟带下来的原始时刻判断这次该发「还有 N 分钟」还是「已到点」，才不会误判。
        val occurrence = dueAt.takeIf { it > 0L } ?: event.targetMillis

        if (now < occurrence) {
            // 提前量提醒：目标还没到，只提示「还有多久」，事件状态交给到点那次处理
            val minutes = ((occurrence - now) / 60_000L).toInt().coerceAtLeast(1)
            notify(uiCtx, event, advanceMinutes = minutes)
            ReminderAlarms.reschedule(app)
            return
        }

        notify(uiCtx, event, advanceMinutes = null)
        Events.onDue(app, event.id, occurrence)
    }

    /** @param advanceMinutes 非空表示提前提醒（还有多少分钟），空表示已到点 */
    private fun notify(ctx: Context, event: ClockEvent, advanceMinutes: Int?) {
        createChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val title = event.title.ifBlank { ctx.getString(R.string.event_default_title) }
        val text = if (advanceMinutes != null) {
            ctx.getString(R.string.event_remind_soon_text, advanceMinutes)
        } else {
            ctx.getString(R.string.event_remind_text)
        }

        // 点通知直接落到事件页，而不是只把应用拉起来
        val open = PendingIntent.getActivity(
            ctx,
            notifyId(event.id),
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(OpenRequest.EXTRA, event.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = Notification.Builder(ctx, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setGroup(CHANNEL_ID)

        // 稍后提醒：只有「到点」那次才给，提前提醒再延后没有意义
        if (advanceMinutes == null) {
            SNOOZE_MINUTES.forEach { minutes ->
                builder.addAction(
                    Notification.Action.Builder(
                        null,
                        ctx.getString(R.string.event_remind_snooze, minutes),
                        snoozeIntent(ctx, event.id, minutes)
                    ).build()
                )
            }
        }

        runCatching { nm.notify(notifyId(event.id), builder.build()) }
    }

    private fun snoozeIntent(ctx: Context, eventId: String, minutes: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx,
            // 不用 notifyId + minutes（notifyId 可能接近 Int.MAX，加分钟会溢出成负数）。
            // data Uri 已参与身份比对，requestCode 只要稳定区分分钟档即可。
            NOTIFY_BASE + (eventId.hashCode() and 0x7FFFFFFF) % NOTIFY_RANGE + minutes,
            Intent(ctx, ReminderReceiver::class.java)
                .setAction(ReminderAlarms.ACTION_SNOOZE)
                // 与提醒闹钟同一套身份规则：data Uri 参与比对，两个事件的通知哈希
                // 万一与对方的 +5/+10/+30 撞码，也不会把「稍后提醒」排到别的事件上。
                .setData(("snooze://" + Uri.encode(eventId)).toUri())
                .putExtra(ReminderAlarms.EXTRA_EVENT_ID, eventId)
                .putExtra(ReminderAlarms.EXTRA_MINUTES, minutes),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /**
     * 每条事件独立的通知 id；同一事件重复提醒仍是同一条（覆盖而非堆叠）。
     * 把哈希正数映射到 [NOTIFY_BASE, NOTIFY_BASE+NOTIFY_RANGE) 区间：
     * 之前用 coerceAtLeast(2000) 让所有 hash<2000 的事件都塌成 2000 互相覆盖。
     */
    private fun notifyId(eventId: String): Int =
        NOTIFY_BASE + (eventId.hashCode() and 0x7FFFFFFF) % NOTIFY_RANGE

    private fun createChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID,
            ctx.getString(R.string.event_remind_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = ctx.getString(R.string.event_remind_channel_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 200, 100, 200)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }
}
