package com.eta.preciseclock.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 精确闹钟到点回调。
 *
 * 进程可能根本没在跑，系统会为这个广播把进程拉起来，所以这里不依赖任何常驻状态。
 * 注意不要在这里再调 Events.load()：Application.onCreate 在接收广播前已经执行过，
 * 而 load() 会把「目标时刻已过」的激活标记清掉，重复调用反而会让本次提醒取不到事件。
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        val eventId = intent.getStringExtra(ReminderAlarms.EXTRA_EVENT_ID)
        when (intent.action) {
            ReminderAlarms.ACTION_REMIND ->
                EventReminder.fire(
                    app,
                    eventId,
                    dueAt = intent.getLongExtra(ReminderAlarms.EXTRA_DUE_AT, 0L)
                )

            // 通知上的「稍后提醒」按钮：只排一颗延后的闹钟，不改变事件状态
            ReminderAlarms.ACTION_SNOOZE ->
                ReminderAlarms.snooze(
                    app,
                    eventId,
                    intent.getIntExtra(ReminderAlarms.EXTRA_MINUTES, 5)
                )

            // 延后到了：再响一次，同样不动事件状态
            ReminderAlarms.ACTION_SNOOZE_FIRE ->
                EventReminder.fire(app, eventId, snoozed = true)
        }
    }
}
