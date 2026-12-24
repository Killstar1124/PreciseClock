package com.preciseclock.lh.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.overlay.OverlayService
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference


/**
 * 显示页（总览）：两条纯箭头入口分别进「悬浮窗」「超级岛」二级页；
 * 时间格式、显示内容、延迟、常亮等共用项留在本页。后台保活已移到设置页「运行」组。
 */
// 引导加电池白名单是悬浮时钟的后台常驻前提，lint 的 Play 政策提示在此不适用
@android.annotation.SuppressLint("BatteryLife")
@Composable
fun OverlayPage(
    prefs: Prefs,
    onOpenWindow: () -> Unit,
    onOpenIsland: () -> Unit,
    onOpenFab: () -> Unit,
    onOpenVisual: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    var showFormatDialog by remember { mutableStateOf(false) }
    val tMode = stringResource(R.string.group_display_mode)
    val tContent = stringResource(R.string.group_content)
    val tScreen = stringResource(R.string.group_screen)
    val fmtPresets = listOf(
        stringResource(R.string.fmt_preset_hms) to "HH:mm:ss",
        stringResource(R.string.fmt_preset_ms) to "HH:mm:ss.SSS",
        stringResource(R.string.fmt_preset_12h) to "hh:mm:ss a",
        stringResource(R.string.fmt_preset_hm) to "HH:mm",
        stringResource(R.string.fmt_preset_date) to "yyyy-MM-dd HH:mm:ss"
    )

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        // 三种显示载体是同一类选择，并列在一个组里，避免三个单行分组把页面切碎
        groupTitle(tMode)
        groupCardRows(
            {
                ArrowPreference(
                    title = stringResource(R.string.route_overlay_window),
                    summary = stringResource(R.string.overlay_window_summary),
                    startAction = { LeadingIcon(AppIcons.appWindow) },
                    onClick = onOpenWindow
                )
            },
            {
                ArrowPreference(
                    title = stringResource(R.string.route_island),
                    summary = stringResource(R.string.overlay_island_summary),
                    startAction = { LeadingIcon(AppIcons.timer) },
                    onClick = onOpenIsland
                )
            },
            {
                ArrowPreference(
                    title = stringResource(R.string.route_visual_custom),
                    summary = stringResource(R.string.visual_custom_summary),
                    startAction = { LeadingIcon(AppIcons.worldClock) },
                    onClick = onOpenVisual
                )
            },
            {
                ArrowPreference(
                    title = stringResource(R.string.route_fab),
                    summary = if (prefs.fabEnabled) stringResource(R.string.route_fab_summary_on)
                    else stringResource(R.string.route_fab_summary_off),
                    startAction = { LeadingIcon(AppIcons.play) },
                    onClick = onOpenFab
                )
            },
        )

        groupTitle(tContent)
        groupCardRows(
            {
            ArrowPreference(
                title = stringResource(R.string.overlay_format_title),
                summary = stringResource(R.string.overlay_format_summary, prefs.format),
                startAction = { LeadingIcon(AppIcons.calendarClock) },
                onClick = { showFormatDialog = true }
            )
            },
            {
            SwitchPreference(
                title = stringResource(R.string.overlay_show_source_title),
                summary = stringResource(R.string.overlay_show_source_summary),
                checked = prefs.showSourceName,
                startAction = { LeadingIcon(AppIcons.replyAll) },
                onCheckedChange = { prefs.showSourceName = it }
            )
            },
            {
            SwitchPreference(
                title = stringResource(R.string.overlay_show_rtt_title),
                summary = stringResource(R.string.overlay_show_rtt_summary),
                checked = prefs.showRtt,
                startAction = { LeadingIcon(AppIcons.gauge) },
                onCheckedChange = { prefs.showRtt = it }
            )
            },
        )

        groupTitle(tScreen)
        groupCardRows(
            {
            SwitchPreference(
                title = stringResource(R.string.overlay_keep_on_title),
                summary = stringResource(R.string.overlay_keep_on_summary),
                checked = prefs.keepScreenOn,
                startAction = { LeadingIcon(AppIcons.brightness) },
                onCheckedChange = { prefs.keepScreenOn = it }
            )
            },
            {
            ArrowPreference(
                title = stringResource(R.string.overlay_reset_pos_title),
                summary = stringResource(R.string.overlay_reset_pos_summary),
                startAction = { LeadingIcon(AppIcons.move) },
                onClick = {
                    // 与「悬浮窗 → 重置位置」共用同一个默认坐标，避免两处默认值漂移。
                    prefs.posX = Prefs.DEFAULT_POS_X
                    prefs.posY = Prefs.DEFAULT_POS_Y
                    runCatching {
                        OverlayService.start(ctx, reposition = true)
                    }
                }
            )
            },
        )
        // 后台保活（电池优化 / 自启动）已移到设置页的「运行」组。
    }

    InputDialog(
        show = showFormatDialog,
        title = stringResource(R.string.overlay_format_title),
        initial = prefs.format,
        label = "HH:mm:ss.SSS",
        summary = stringResource(R.string.fmt_summary),
        presets = fmtPresets,
        onDismiss = { showFormatDialog = false },
        onConfirm = { text ->
            prefs.format = text.ifBlank { "HH:mm:ss.SSS" }
            true
        }
    )
}
