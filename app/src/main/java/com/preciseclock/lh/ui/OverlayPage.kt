package com.preciseclock.lh.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.overlay.OverlayService
import com.preciseclock.lh.time.ReminderAlarms
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import androidx.core.net.toUri


/**
 * 显示页（总览）：两条纯箭头入口分别进「悬浮窗」「超级岛」二级页，另有一组后台保活；
 * 时间格式、显示内容、延迟、常亮等共用项留在本页。
 */
// 引导加电池白名单是悬浮时钟的后台常驻前提，lint 的 Play 政策提示在此不适用
@android.annotation.SuppressLint("BatteryLife")
@Composable
fun OverlayPage(
    prefs: Prefs,
    onOpenWindow: () -> Unit,
    onOpenIsland: () -> Unit,
    onOpenFab: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    var showFormatDialog by remember { mutableStateOf(false) }
    // 跳去系统权限页回来后刷新一次白名单状态，不然界面还停留在旧结论上。
    var permTick by remember { mutableIntStateOf(0) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { permTick++ }
    val batteryOk = remember(permTick) { ReminderAlarms.batteryUnrestricted(ctx) }
    val tMode = stringResource(R.string.group_display_mode)
    val tSurvival = stringResource(R.string.group_survival)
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
            {
            SwitchPreference(
                title = stringResource(R.string.overlay_long_press_sync_title),
                summary = stringResource(R.string.overlay_long_press_sync_summary),
                checked = prefs.longPressSync,
                startAction = { LeadingIcon(AppIcons.refresh) },
                onCheckedChange = { prefs.longPressSync = it }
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

        // 后台保活是维护类配置，沉到本页最后，不和显示载体、显示内容混在一起。
        // 引导用户加电池白名单是悬浮时钟的必需环节，lint 的 Play 政策提示在此不适用。
        groupTitle(tSurvival)
        groupCardRows(
            {
            ArrowPreference(
                title = stringResource(R.string.about_battery_title),
                summary = if (batteryOk) stringResource(R.string.about_battery_on)
                else stringResource(R.string.about_battery_off),
                startAction = { LeadingIcon(AppIcons.brightness) },
                onClick = {
                    val direct = runCatching {
                        permLauncher.launch(
                            // 悬浮时钟要在后台常驻，白名单是运行所需，不是可选优化
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                .setData("package:${ctx.packageName}".toUri())
                        )
                    }.isSuccess
                    if (!direct) runCatching {
                        permLauncher.launch(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        )
                    }
                }
            )
            },
            {
            ArrowPreference(
                title = stringResource(R.string.about_autostart_title),
                summary = stringResource(R.string.about_autostart_summary),
                startAction = { LeadingIcon(AppIcons.settings) },
                onClick = {
                    runCatching {
                        permLauncher.launch(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                .setData(Uri.fromParts("package", ctx.packageName, null))
                        )
                    }
                }
            )
            },
        )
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
