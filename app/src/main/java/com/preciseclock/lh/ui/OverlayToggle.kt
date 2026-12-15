package com.preciseclock.lh.ui

import android.content.Context
import android.widget.Toast
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.overlay.OverlayController

/**
 * 从应用内开/关悬浮窗的唯一入口。
 *
 * 首页右下角浮钮、以及浮钮关掉后「操作」组里的那一行，都只是这颗逻辑的两个外观，
 * 所以行为必须共用这一份实现。
 *
 * 运行中：关窗，人留在应用里（给一条 Toast，否则界面没有任何变化）。
 * 未运行且有权限：建窗，但**留在应用里**——不再自动 moveTaskToBack，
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
    // 状态一律现读，不用调用方渲染时的快照：悬浮窗被 ✕ 或岛被通知栏关掉时，
    // 只改 overlayWindow/islandOn，总开关 overlayOn 仍是 true。这里必须把两者算进去，
    // 否则浮钮会显示"运行中"却没有任何窗口，点一下还只是把总开关关掉。
    val runningNow = isOverlayEffectivelyRunning(prefs, overlayPermitted)
    if (runningNow) {
        OverlayController.hide(ctx)
        Toast.makeText(ctx, R.string.home_launch_closed, Toast.LENGTH_SHORT).show()
        return
    }

    if (!overlayPermitted) {
        // 关键修复：不再先写 overlayOn=true。只发起授权请求，
        // MainActivity 的回调里依据真实结果决定是否开启（见 overlayStartPending）。
        onRequestOverlay()
        return
    }

    // 有权限：现在才写开关并建窗。openOverlayNow 会写 overlayOn=true 和 overlayWindow=true，
    // 所以即使两个显示开关都被关掉（✕ 关窗 / 岛被停），点浮钮也能重新拉起悬浮窗。
    openOverlayNow(ctx, prefs)
}

/** 当前是否真的有窗口在显示：总开关 + 权限 + 至少一个显示通道。 */
fun isOverlayEffectivelyRunning(prefs: Prefs, overlayPermitted: Boolean): Boolean =
    prefs.overlayOn && (prefs.overlayWindow || prefs.islandOn) && overlayPermitted

/** 真正开启悬浮窗：写开关、建窗、给出可见反馈。留在应用内，不强制退后台。 */
fun openOverlayNow(ctx: Context, prefs: Prefs) {
    prefs.overlayOn = true
    prefs.overlayWindow = true
    OverlayController.show(ctx)
    Toast.makeText(ctx, R.string.home_launch_opened, Toast.LENGTH_SHORT).show()
}
