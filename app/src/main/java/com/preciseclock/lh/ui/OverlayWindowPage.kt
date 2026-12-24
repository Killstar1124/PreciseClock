package com.preciseclock.lh.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.overlay.OverlayController
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MDropdownPreference as DropdownPreference
import com.preciseclock.lh.ui.MSliderPreference as SliderPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 二级页：悬浮窗。自己的启停开关 + 权限、外观、交互、位置。
 */
@Composable
fun OverlayWindowPage(
    prefs: Prefs,
    onOpenAppearance: () -> Unit,
    overlayPermitted: Boolean,
    onRequestOverlay: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val scheme = appColors()
    val styles = appTextStyles()
    val tWindow = stringResource(R.string.group_window)
    val tAppearance = stringResource(R.string.group_appearance)
    val tInteraction = stringResource(R.string.group_interaction)
    val tPosition = stringResource(R.string.group_position)
    val deletePosLabels = listOf(
        stringResource(R.string.delete_pos_0),
        stringResource(R.string.delete_pos_1),
        stringResource(R.string.delete_pos_2),
    )

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle(tWindow)
        groupCardRows(
            {
            SwitchPreference(
                title = stringResource(R.string.window_enable_title),
                summary = stringResource(R.string.overlay_window_summary),
                checked = prefs.overlayWindow,
                startAction = { LeadingIcon(AppIcons.appWindow) },
                onCheckedChange = { on ->
                    prefs.overlayWindow = on
                    if (on) prefs.overlayWindowDismissed = false
                    if (on && !overlayPermitted) {
                        onRequestOverlay()
                    } else {
                        OverlayController.apply(ctx)
                    }
                }
            )

            },
            {
            ArrowPreference(
                title = stringResource(R.string.window_permission_title),
                summary = if (overlayPermitted) stringResource(R.string.window_permission_granted)
                else stringResource(R.string.window_permission_denied),
                startAction = { LeadingIcon(AppIcons.lock) },
                endActions = {
                    Text(
                        text = if (overlayPermitted) stringResource(R.string.window_permission_granted)
                        else stringResource(R.string.window_permission_open),
                        style = styles.body2,
                        color = if (overlayPermitted) scheme.onSurfaceVariantSummary else scheme.error,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                },
                onClick = { if (!overlayPermitted) onRequestOverlay() }
            )
            },
        )

        groupTitle(tAppearance)
        groupCard {
            ArrowPreference(
                title = stringResource(R.string.route_appearance),
                summary = when (prefs.overlayStyle) {
                    "pill" -> stringResource(R.string.window_style_pill, prefs.fontSize)
                    "dot" -> stringResource(R.string.window_style_dot, prefs.fontSize)
                    else -> stringResource(R.string.window_style_glass, prefs.fontSize)
                },
                startAction = { LeadingIcon(AppIcons.palette) },
                onClick = onOpenAppearance
            )
        }

        groupTitle(tInteraction)
        groupCardRows(
            {
            SwitchPreference(
                title = stringResource(R.string.window_pierce_title),
                summary = stringResource(R.string.window_pierce_summary),
                checked = prefs.pierceMode,
                startAction = { LeadingIcon(AppIcons.layers) },
                onCheckedChange = { on ->
                    prefs.pierceMode = on
                    OverlayController.apply(ctx)
                }
            )
            },
            {
            SwitchPreference(
                title = stringResource(R.string.window_click_title),
                summary = stringResource(R.string.window_click_summary),
                checked = prefs.clickToApp,
                startAction = { LeadingIcon(AppIcons.openApp) },
                onCheckedChange = { prefs.clickToApp = it }
            )
            },
            {
            SwitchPreference(
                title = stringResource(R.string.overlay_drag_delete_title),
                summary = stringResource(R.string.overlay_drag_delete_summary),
                checked = prefs.dragToDelete,
                startAction = { LeadingIcon(AppIcons.close) },
                onCheckedChange = { prefs.dragToDelete = it }
            )
            },
            {
                DropdownPreference(
                    title = stringResource(R.string.delete_pos_title),
                    summary = stringResource(R.string.delete_pos_summary),
                    startAction = { LeadingIcon(AppIcons.move) },
                    items = deletePosLabels,
                    selectedIndex = prefs.deleteTargetPos,
                    onSelectedIndexChange = { prefs.deleteTargetPos = it }
                )
            },
            {
                SliderPreference(
                    title = stringResource(R.string.shatter_count_title),
                    summary = stringResource(R.string.shatter_count_summary),
                    value = prefs.shatterCount.toFloat(),
                    onValueChange = { prefs.shatterCount = it.toInt() },
                    valueText = "${prefs.shatterCount}",
                    startAction = { LeadingIcon(AppIcons.layers) },
                    valueRange = 24f..96f,
                    steps = 11,
                    showKeyPoints = false,
                )
            },
            {
                SliderPreference(
                    title = stringResource(R.string.shatter_speed_title),
                    summary = stringResource(R.string.shatter_speed_summary),
                    value = prefs.shatterSpeed.toFloat(),
                    onValueChange = { prefs.shatterSpeed = it.toInt() },
                    valueText = "${prefs.shatterSpeed}%",
                    startAction = { LeadingIcon(AppIcons.refresh) },
                    valueRange = 50f..200f,
                    steps = 14,
                    showKeyPoints = false,
                )
            },
            {
                SliderPreference(
                    title = stringResource(R.string.shatter_duration_title),
                    summary = stringResource(R.string.shatter_duration_summary),
                    value = prefs.shatterDuration.toFloat(),
                    onValueChange = { prefs.shatterDuration = it.toInt() },
                    valueText = "${prefs.shatterDuration}ms",
                    startAction = { LeadingIcon(AppIcons.timer) },
                    valueRange = 300f..1200f,
                    steps = 8,
                    showKeyPoints = false,
                )
            },
            {
                SliderPreference(
                    title = stringResource(R.string.delete_snap_title),
                    summary = stringResource(R.string.delete_snap_summary),
                    value = prefs.deleteSnapScale.toFloat(),
                    onValueChange = { prefs.deleteSnapScale = it.toInt() },
                    valueText = "${prefs.deleteSnapScale}%",
                    startAction = { LeadingIcon(AppIcons.tune) },
                    valueRange = 120f..240f,
                    steps = 11,
                    showKeyPoints = false,
                )
            },
        )

        groupTitle(tPosition)
        groupCardRows(
            {
            SwitchPreference(
                title = stringResource(R.string.window_lock_title),
                summary = if (prefs.lockPosition) stringResource(R.string.window_lock_on)
                else stringResource(R.string.window_lock_off),
                checked = prefs.lockPosition,
                startAction = { LeadingIcon(AppIcons.lock) },
                onCheckedChange = { on ->
                    prefs.lockPosition = on
                    OverlayController.apply(ctx)
                }
            )
            },
            {
            SwitchPreference(
                title = stringResource(R.string.window_remember_title),
                summary = stringResource(R.string.window_remember_summary),
                checked = prefs.rememberPosition,
                startAction = { LeadingIcon(AppIcons.bookmark) },
                onCheckedChange = { prefs.rememberPosition = it }
            )
            },
            {
            ArrowPreference(
                title = stringResource(R.string.overlay_reset_pos_title),
                summary = stringResource(R.string.overlay_reset_pos_summary),
                startAction = { LeadingIcon(AppIcons.move) },
                onClick = {
                    // 默认坐标与「显示总览 → 重置悬浮窗位置」共用同一处常量。
                    prefs.posX = Prefs.DEFAULT_POS_X
                    prefs.posY = Prefs.DEFAULT_POS_Y
                    // 已挂载的窗口不会因为改 prefs 自己挪位，这里明确要求按新坐标重摆
                    OverlayController.apply(ctx, reposition = true)
                }
            )
            },
        )
    }
}
