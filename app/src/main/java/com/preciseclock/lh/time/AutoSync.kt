package com.preciseclock.lh.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.overlay.RuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 进程级自动同步。
 *
 * 之前它写在 TimePage 的 LaunchedEffect 里，只在停留在「时间」页时才跑，
 * 切页签 / 进二级页 / 退后台就中断，表现就是「自动同步没用」。
 * 现在挂在 Application 上，只要进程活着就按间隔同步。
 *
 * - 自动同步间隔为 0（关闭）时完全不发起网络请求，仅在启动时 select 到所选源
 * - 间隔>0 时，进程启动或间隔/时间源变化都立刻重启循环并先同步一次
 * - 上一次同步没结束不会重入
 */
object AutoSync {

    private var scope: CoroutineScope? = null
    private var job: Job? = null

    // compareAndSet 保证 check-then-set 原子：SCREEN_ON 补同步与循环同步并发时只会有一个进入。
    private val syncing = java.util.concurrent.atomic.AtomicBoolean(false)

    /** 上一次生效的 interval / sourceId，用于判断是否需要重启循环 */
    private var appliedInterval = -1
    private var appliedSource: String? = null

    /** 连续失败次数：用于指数退避；一次成功即复位 */
    private var failures = 0

    /** 上次成功同步的单调时刻，用于亮屏补同步判断（Doze 期间 delay 会被冻结）。 */
    @Volatile
    private var lastSuccessElapsedMs = 0L

    private var screenReceiver: BroadcastReceiver? = null

    fun start(ctx: Context) {
        if (scope != null) return
        val app = ctx.applicationContext
        appContext = app
        val prefs = Prefs.get(app)
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = s

        // Doze 兜底闹钟：进程被杀 / 深度休眠时协程与动态广播都失效，靠系统闹钟补一次同步。
        // receiver 触发后会自己重排下一颗；这里只在进程起来时确保它存在。
        if (prefs.autoIntervalSec > 0) {
            runCatching { AutoSyncReceiver.scheduleNext(app) }
        }

        // 深度 Doze 下协程 delay 会被冻结，息屏几小时可能一次同步都没跑。
        // 动态注册 SCREEN_ON：亮屏时若距上次成功已超过一个同步间隔，立即补一次。
        // 进程被杀则由进程启动同步兜底，无需静态注册。
        runCatching {
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    if (intent.action != Intent.ACTION_SCREEN_ON) return
                    val intervalMs = prefs.autoIntervalSec * 1000L
                    if (intervalMs <= 0) return // 自动同步关闭，不补
                    val elapsed = android.os.SystemClock.elapsedRealtime()
                    if (elapsed - lastSuccessElapsedMs >= intervalMs) {
                        s.launch { syncOnce(prefs) }
                    }
                }
            }
            app.registerReceiver(r, IntentFilter(Intent.ACTION_SCREEN_ON))
            screenReceiver = r
        }.onFailure { android.util.Log.w("AutoSync", "register SCREEN_ON failed", it) }

        // 同一协程里先完成启动同步配置，再开始监听设置，避免 revision 的初始值
        // 与 force 启动调用并发竞争、重复取消刚创建的同步任务。
        s.launch {
            applyIfChanged(prefs, force = true)
            prefs.revision.collect {
                applyIfChanged(prefs, force = false)
            }
        }
    }

    private fun applyIfChanged(prefs: Prefs, force: Boolean) {
        val interval = prefs.autoIntervalSec
        val source = prefs.sourceId
        RuntimeState.autoSyncEnabled = interval > 0
        val sourceChanged = source != appliedSource

        if (!force && interval == appliedInterval && !sourceChanged) return

        appliedInterval = interval
        appliedSource = source
        // 设置变化立即同步闹钟：关闭时撤销旧闹钟，修改间隔时按新间隔重排。
        appContext?.let { app ->
            runCatching {
                if (interval > 0) AutoSyncReceiver.scheduleNext(app)
                else AutoSyncReceiver.cancel(app)
            }
        }

        // 换了时间源要立刻生效：select 会切到新源上次的校准结果，并清掉旧源的错误/质量标记。
        // 关闭自动同步时不再额外联网刷新（见下方 interval<=0 分支），尊重「关闭」语义；
        // 新源若还没校准过，界面会按 lastSyncAt=0 显示「尚无校准 · 显示系统时间」，不残留旧源数据。
        if (sourceChanged || force) Clock.select(source)

        job?.cancel()
        job = null
        // 重启循环时复位退避：换源/改间隔是一次新的尝试，别沿用旧源攒下的失败计数
        failures = 0
        val s = scope ?: return

        if (interval <= 0) {
            // 自动同步关闭 = 完全不发起网络请求（痛点 17）。换源只做 select 重置显示：
            // 新源已有历史校准就显示它，没有就显示「未同步/系统时间」，绝不残留旧源数据。
            return
        }

        job = s.launch {
            // 改了设置先同步一次；null（重入）不动退避计数
            when (syncOnce(prefs)) {
                true -> failures = 0
                false -> failures++
                null -> {}
            }
            while (isActive) {
                delay(nextDelay(interval))
                if (!isActive) break
                // 设置中途被改短/关掉时，下一轮 applyIfChanged 会重启或取消
                when (syncOnce(prefs)) {
                    true -> failures = 0
                    false -> failures++
                    null -> {}
                }
            }
        }
    }

    /**
     * 失败指数退避：连续失败时间隔按 base·2^n 拉长，封顶 5 分钟；成功后复位回正常间隔。
     * 避免主源不可用时仍按固定频率反复撞请求。
     */
    private fun nextDelay(intervalSec: Int): Long {
        val base = intervalSec * 1000L
        if (failures == 0) return base
        val step = 1L shl failures.coerceIn(1, 4)
        return minOf(base * step, 300_000L)
    }

    /**
     * 单次同步。重入（上一次还没跑完）时返回 null 表示「本次没得到结论」：
     * 以前这里直接 return true，会被当成一次成功把退避计数清零，
     * 主源持续失败时退避就被反复打断，变成固定频率撞请求。
     */
    private suspend fun syncOnce(prefs: Prefs): Boolean? {
        if (!syncing.compareAndSet(false, true)) return null
        return try {
            Clock.applyPrefs(prefs)
            val ok = Clock.sync(Sources.byId(prefs.sourceId)).ok
            if (ok) lastSuccessElapsedMs = android.os.SystemClock.elapsedRealtime()
            ok
        } catch (_: Exception) {
            false
        } finally {
            syncing.set(false)
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        screenReceiver?.let { runCatching { appContext?.unregisterReceiver(it) } }
        screenReceiver = null
        appContext?.let { runCatching { AutoSyncReceiver.cancel(it) } }
        scope?.cancel()
        scope = null
        RuntimeState.autoSyncEnabled = false
    }

    private var appContext: Context? = null
}