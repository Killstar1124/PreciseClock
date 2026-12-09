package com.eta.preciseclock.ui

import android.app.Activity
import android.content.Context
import android.widget.Toast
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.AppGate
import com.eta.preciseclock.overlay.OverlayController

/**
 * 从应用内开/关悬浮窗的唯一入口。
 *
 * 首页右下角浮钮、以及浮钮关掉后「操作」组里的那一行，都只是这颗逻辑的两个外观，
 * 所以行为必须共用这一份实现：以前两处各写一遍，改了一边忘了另一边就会出现
 * 「图标是方块、点下去却退出应用」这类不一致。
 *
 * 运行中：关窗，人留在应用里（给一条 Toast，否则界面没有任何变化）。
 * 未运行：写开关、摘掉前台标记、建窗并退到后台；没有权限则先引导授权。
 */
fun toggleOverlayFromApp(
    ctx: Context,
    prefs: Prefs,
    overlayPermitted: Boolean,
    onRequestOverlay: () -> Unit,
) {
    // 状态一律现读，不用调用方渲染时的快照：悬浮窗被 ✕ 或系统停掉时快照会滞后。
    val runningNow = prefs.overlayOn && overlayPermitted
    if (runningNow) {
        OverlayController.hide(ctx)
        Toast.makeText(ctx, R.string.home_launch_closed, Toast.LENGTH_SHORT).show()
        return
    }

    prefs.overlayOn = true
    if (!overlayPermitted) {
        onRequestOverlay()
        return
    }
    prefs.overlayWindow = true
    // 关键：保持前台状态先 show 一次，让岛服务在 AppGate.visible=true 时被拉起。
    // 以前这里先把 visible 设成 false，导致 apply 里的岛启动分支被跳过，
    // 点 Fab 退出后岛服务根本没跑，只能再次进应用才启动。
    OverlayController.show(ctx)
    // 再切到后台可见性并立刻同步悬浮窗，走和手势退出一致的 onStop 刷新路径。
    AppGate.visible = false
    com.eta.preciseclock.overlay.OverlayService.syncGateNow()
    com.eta.preciseclock.overlay.IslandService.refreshGate()
    (ctx as? Activity)?.moveTaskToBack(true)
}
