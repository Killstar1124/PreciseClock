package com.eta.preciseclock.time

import android.content.Context
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.RuntimeState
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
 * - 间隔或时间源一变，立刻重启循环并先同步一次
 * - 上一次同步没结束不会重入
 */
object AutoSync {

    private var scope: CoroutineScope? = null
    private var job: Job? = null

    @Volatile
    private var syncing = false

    /** 上一次生效的 interval / sourceId，用于判断是否需要重启循环 */
    private var appliedInterval = -1
    private var appliedSource: String? = null

    /** 连续失败次数：用于指数退避；一次成功即复位 */
    private var failures = 0

    fun start(ctx: Context) {
        if (scope != null) return
        val app = ctx.applicationContext
        val prefs = Prefs.get(app)
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = s

        // 监听配置变化：每次 revision 变化就检查一遍，需要时重启循环
        s.launch {
            prefs.revision.collect {
                applyIfChanged(prefs, force = false)
            }
        }
        s.launch {
            applyIfChanged(prefs, force = true)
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

        // 换了时间源要立刻生效：先切到该源（用它上次的校准结果），再同步刷新
        if (sourceChanged || force) Clock.select(source)

        job?.cancel()
        job = null
        // 重启循环时复位退避：换源/改间隔是一次新的尝试，别沿用旧源攒下的失败计数
        failures = 0
        val s = scope ?: return

        if (interval <= 0) {
            // 自动同步关闭时，换源仍然同步一次，否则显示的还是旧源的校准结果
            if (sourceChanged || force) s.launch { syncOnce(prefs) }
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
        if (syncing) return null
        syncing = true
        return try {
            Clock.applyPrefs(prefs)
            Clock.sync(Sources.byId(prefs.sourceId)).ok
        } catch (_: Exception) {
            false
        } finally {
            syncing = false
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        scope?.cancel()
        scope = null
        RuntimeState.autoSyncEnabled = false
    }
}