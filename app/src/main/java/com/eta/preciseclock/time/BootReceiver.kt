package com.eta.preciseclock.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 闹钟失效后的重建。
 *
 * 系统闹钟不会跨重启保留，应用更新（MY_PACKAGE_REPLACED）和改系统时间也会让已排的闹钟失效。
 * 这些时机都把当前激活事件重新排一遍；不排就等于「重启后事件再也不提醒」。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> ReminderAlarms.reschedule(ctx.applicationContext)
        }
    }
}
