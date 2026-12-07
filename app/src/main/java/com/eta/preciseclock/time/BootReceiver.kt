package com.eta.preciseclock.time

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.eta.preciseclock.MainActivity
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs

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
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                ReminderAlarms.reschedule(ctx.applicationContext)
                runCatching { postRecoverHint(ctx.applicationContext) }
                    .onFailure { com.eta.preciseclock.CrashReporter.note(ctx, "boot/recover", it) }
            }
        }
    }

    private fun postRecoverHint(ctx: Context) {
        val prefs = Prefs.get(ctx)
        // 总开关关着，或者悬浮窗和岛都没开，就没必要提示
        if (!prefs.overlayOn || (!prefs.overlayWindow && !prefs.islandOn)) return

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
