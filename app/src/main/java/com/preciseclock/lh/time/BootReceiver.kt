package com.preciseclock.lh.time

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.preciseclock.lh.MainActivity
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs

/**
 * 闹钟失效后的重建。
 *
 * 系统闹钟不会跨重启保留，应用更新（MY_PACKAGE_REPLACED）和改系统时间也会让已排的闹钟失效。
 * 这些时机都把当前激活事件重新排一遍；不排就等于「重启后事件再也不提醒」。
 *
 * 另外：开机 / 应用更新后进程是死的，悬浮窗和超级岛前台服务都起不来。Android 14+ 不允许
 * 开机直接拉起特殊用途前台服务，所以这里只发一条低优先级提示通知，点一下进应用恢复，
 * 不再尝试后台自启服务（那条路在高版本上直接被系统拦掉）。
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val RECOVER_CHANNEL = "clock_recover"
        private const val RECOVER_NOTIFY_ID = 1003

        /** 应用正常打开后把这条提示收掉 */
        fun dismissRecoverHint(ctx: Context) {
            runCatching {
                ctx.getSystemService(NotificationManager::class.java)
                    ?.cancel(RECOVER_NOTIFY_ID)
            }
        }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            // 系统改时间发的是 "android.intent.action.TIME_SET"，与 Manifest 注册的一致。
            // 之前写的 ACTION_TIME_CHANGED 是另一个 action，receiver 被唤起却匹配不到分支，
            // 改时间后闹钟不重排、锚点不重算。用字面量以兼容低版本 SDK。
            "android.intent.action.TIME_SET",
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                // 系统时间被改（NTP 自动校正、用户手动改、换时区）：
                // 已排闹钟要重排，时钟锚点也要重算，否则显示会一直走旧锚点算出的时间。
                Clock.onSystemTimeChanged(ctx.applicationContext)
                ReminderAlarms.reschedule(ctx.applicationContext)
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                // 系统闹钟不跨重启：先清掉 snooze 僵尸清单，再重排主提醒。
                ReminderAlarms.clearSnoozeOnBoot(ctx.applicationContext)
                ReminderAlarms.reschedule(ctx.applicationContext)
                runCatching { postRecoverHint(ctx.applicationContext) }
                    .onFailure { com.preciseclock.lh.CrashReporter.note(ctx, "boot/recover", it) }
            }
        }
    }

    /**
     * 开机/更新后进程是死的，这里只发一条提示；改时间那条路径不该反复打扰，
     * 所以提示只在真正「恢复」的两个时机发。
     */

    private fun postRecoverHint(ctx: Context) {
        val prefs = Prefs.get(ctx)
        // 总开关关着，或者悬浮窗和岛都没开，就没必要提示
        if (!prefs.overlayOn || ((!prefs.overlayWindow || prefs.overlayWindowDismissed) && !prefs.islandOn)) return

        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                RECOVER_CHANNEL,
                ctx.getString(R.string.recover_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
            nm.createNotificationChannel(channel)
        }

        val openApp = Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pi = PendingIntent.getActivity(
            ctx, 0, openApp,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(ctx, RECOVER_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setContentTitle(ctx.getString(R.string.recover_title))
            .setContentText(ctx.getString(R.string.recover_text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setShowWhen(false)
            .setPriority(Notification.PRIORITY_LOW)
            .build()
        nm.notify(RECOVER_NOTIFY_ID, notification)
    }
}
