package com.eta.preciseclock.time

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.eta.preciseclock.MainActivity
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Events
import com.eta.preciseclock.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 进程级到点提醒。
 *
 * 挂在 Application 上，只要进程活着就每秒检查一次当前倒计时是否到期；
 * 到期且提醒开关打开时，发一条高重要性通知（默认提示音 + 震动），
 * 随后把事件交给 [Events.onDue]：重复事件顺延到下一周期，一次性事件取消激活。
 *
 * 局限：进程被系统回收后到点无法拉起提醒；精准闹钟（AlarmManager + 开机恢复）属后续排期。
 */
object EventReminder {

    private const val CHANNEL_ID = "event_reminder"
    private const val NOTIFY_ID = 2001

    private var scope: CoroutineScope? = null

    /** 本轮已提醒过的事件 id，防止同一秒内重复响；onDue 后即清空，不挡下一周期。 */
    @Volatile
    private var lastNotifiedId: String? = null

    fun start(ctx: Context) {
        if (scope != null) return
        val app = ctx.applicationContext
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = s
        s.launch {
            while (isActive) {
                runCatching { check(app) }
                delay(1000)
            }
        }
    }

    private fun check(ctx: Context) {
        val prefs = Prefs.get(ctx)
        if (!prefs.eventRemind) return
        val due = Events.dueActive(Clock.now) ?: return
        if (due.id == lastNotifiedId) return

        lastNotifiedId = due.id
        notify(ctx, due.title.ifBlank { ctx.getString(R.string.event_default_title) })
        Events.onDue(ctx, due.id)
        lastNotifiedId = null
    }

    private fun notify(ctx: Context, title: String) {
        createChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)

        val intent = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = Notification.Builder(ctx, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(ctx.getString(R.string.event_remind_text))
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentIntent(intent)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .build()

        nm.notify(NOTIFY_ID, notif)
    }

    private fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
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
