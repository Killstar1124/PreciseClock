package com.preciseclock.lh.time

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Doze 期间保底校时。
 *
 * AutoSync 的协程 delay 在深度 Doze 下会被冻结，进程被杀后连动态注册的 SCREEN_ON 也没了，
 * 息屏几小时可能一次都同步不到，"精确校时"就名不副实。这里用一颗
 * setAndAllowWhileIdle 的闹钟兜底：即使 Doze / 进程被杀，系统仍会唤醒本 receiver 补一次同步。
 *
 * 亮屏补同步由 AutoSync 里动态注册的 SCREEN_ON 负责（进程活着时更快），
 * 本 receiver 只做定时兜底，避免亮屏时两条路径各触发一次。
 */
class AutoSyncReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_IDLE_SYNC) return
        val app = ctx.applicationContext
        val pending = goAsync()
        RECEIVER_SCOPE.launch {
            try {
                // goAsync 给 receiver 的宽限期约 10s；网络慢/进程回收时若 finish 迟到会 ANR。
                // 用超时把同步限制在 9s 内，到点直接放弃、照常重排并 finish。
                withTimeoutOrNull(9_000L) {
                    // 自动同步关闭时不做后台补同步，尊重设置
                    val prefs = com.preciseclock.lh.data.Prefs.get(app)
                    if (prefs.autoIntervalSec > 0) {
                        Clock.applyPrefs(prefs)
                        Clock.sync(Sources.byId(prefs.sourceId))
                    } else {
                        cancel(app)
                    }
                }
            } catch (_: Exception) {
            } finally {
                // 只有设置仍开启时才重排；关闭后撤销旧闹钟，避免永久无效唤醒。
                val enabled = runCatching { com.preciseclock.lh.data.Prefs.get(app).autoIntervalSec > 0 }.getOrDefault(false)
                runCatching { if (enabled) scheduleNext(app) else cancel(app) }
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_IDLE_SYNC = "com.preciseclock.lh.action.IDLE_SYNC"
        private const val REQ_ID = 2001
        /** idle 闹钟间隔：只作 Doze 兜底，比常规同步间隔长，避免多耗电。 */
        private const val IDLE_INTERVAL_MS = 15 * 60 * 1000L
        private val RECEIVER_SCOPE = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun idleIntent(ctx: Context): PendingIntent {
            val i = Intent(ctx, AutoSyncReceiver::class.java).setAction(ACTION_IDLE_SYNC)
            val flag = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(ctx, REQ_ID, i, flag)
        }

        /** 排一颗允许在 Doze 下触发的闹钟；间隔到了就补一次同步。 */
        fun scheduleNext(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intervalSec = runCatching { com.preciseclock.lh.data.Prefs.get(ctx).autoIntervalSec }
                .getOrDefault(0)
            if (intervalSec <= 0) {
                cancel(ctx)
                return
            }
            val delayMs = minOf(intervalSec * 1000L, IDLE_INTERVAL_MS)
            val trigger = System.currentTimeMillis() + delayMs
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, idleIntent(ctx))
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, trigger, idleIntent(ctx))
                }
            }
        }

        fun cancel(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            runCatching { am.cancel(idleIntent(ctx)) }
        }
    }
}
