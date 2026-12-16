package com.preciseclock.lh.ui

import android.content.Context
import android.widget.Toast
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.overlay.OverlayController

/**
 * 首页启动开关只控制「当前是否启动显示服务」；悬浮窗/超级岛各自的功能开关保留原值。
 *
 * 首页右下角浮钮、以及浮钮关掉后「操作」组里的那一行，都只是这颗逻辑的两个外观，
 * 所以行为必须共用这一份实现。
 *
 * 运行中：停止当前显示服务，人留在应用里。
 * 未运行：只启动已启用的显示通道，但**留在应用里**——不自动 moveTaskToBack，
 *   避免「点一下整个 App 消失、像闪退」的惊吓。
 * 未运行且无权限：只引导授权，不预写开关；授权结果由 MainActivity 的回调决定
 *   是否真正开启，拒绝则开关保持关闭，杜绝「假开启」。
 */
fun toggleOverlayFromApp(
    ctx: Context,
    prefs: Prefs,
    overlayPermitted: Boolean,
    onRequestOverlay: () -> Unit,
) {
    val runningNow = isOverlayEffectivelyRunning(prefs, overlayPermitted)
    if (runningNow) {
        OverlayController.hide(ctx)
        Toast.makeText(ctx, R.string.home_launch_closed, Toast.LENGTH_SHORT).show()
        return
    }

    val hasOverlayChannel = prefs.overlayWindow
    val hasAnyChannel = hasOverlayChannel || prefs.islandOn
    if (!hasAnyChannel) {
        Toast.makeText(ctx, R.string.home_launch_no_channel, Toast.LENGTH_SHORT).show()
        return
    }

    if (hasOverlayChannel && !overlayPermitted && !prefs.islandOn) {
        // 关键修复：不再先写 overlayOn=true。只发起授权请求，
        // MainActivity 的回调里依据真实结果决定是否开启（见 overlayStartPending）。
        onRequestOverlay()
        return
    }

    // 仅切换运行状态，绝不改动「显示 → 悬浮窗 / 超级岛」的功能开关。
    openOverlayNow(ctx, prefs)
}

/** 当前是否启用了至少一个可运行的显示通道，并且总运行开关已打开。 */
fun isOverlayEffectivelyRunning(prefs: Prefs, overlayPermitted: Boolean): Boolean =
    prefs.overlayOn && (prefs.islandOn || (prefs.overlayWindow && !prefs.overlayWindowDismissed && overlayPermitted))

/** 启动当前已启用的显示通道；不擅自开启悬浮窗或超级岛功能开关。 */
fun openOverlayNow(ctx: Context, prefs: Prefs) {
    if (!prefs.overlayWindow && !prefs.islandOn) {
        Toast.makeText(ctx, R.string.home_launch_no_channel, Toast.LENGTH_SHORT).show()
        return
    }
    if (prefs.overlayWindow && !overlayPermissionGranted(ctx) && !prefs.islandOn) {
        return
    }
    prefs.overlayOn = true
    prefs.overlayWindowDismissed = false
    OverlayController.show(ctx)
    Toast.makeText(ctx, R.string.home_launch_opened, Toast.LENGTH_SHORT).show()
}

private fun overlayPermissionGranted(ctx: Context): Boolean =
    android.provider.Settings.canDrawOverlays(ctx)
