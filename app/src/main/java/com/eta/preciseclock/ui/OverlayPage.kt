package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * 显示页（总览）：两条纯箭头入口，分别进「悬浮窗」「超级岛」二级页；
 * 时间格式、时间源、延迟、常亮等共用项留在本页。
 */
@Composable
fun OverlayPage(
    prefs: Prefs,
    onOpenWindow: () -> Unit,
    onOpenIsland: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    var showFormatDialog by remember { mutableStateOf(false) }
    val tWindow = stringResource(R.string.group_window)
    val tIsland = stringResource(R.string.group_island)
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
        groupTitle(tWindow)
        groupCard {
            ArrowPreference(
                title = stringResource(R.string.route_overlay_window),
                summary = stringResource(R.string.overlay_window_summary),
                startAction = { LeadingIcon(AppIcons.appWindow) },
                onClick = onOpenWindow
            )
        }

        groupTitle(tIsland)
        groupCard {
            ArrowPreference(
                title = stringResource(R.string.route_island),
                summary = stringResource(R.string.overlay_island_summary),
                startAction = { LeadingIcon(AppIcons.timer) },
                onClick = onOpenIsland
            )
        }

        groupTitle(tContent)
        groupCard {
            ArrowPreference(
                title = stringResource(R.string.overlay_format_title),
                summary = stringResource(R.string.overlay_format_summary, prefs.format),
                startAction = { LeadingIcon(AppIcons.calendarClock) },
                onClick = { showFormatDialog = true }
            )
            SwitchPreference(
                title = stringResource(R.string.overlay_show_source_title),
                summary = stringResource(R.string.overlay_show_source_summary),
                checked = prefs.showSourceName,
                startAction = { LeadingIcon(AppIcons.replyAll) },
                onCheckedChange = { prefs.showSourceName = it }
            )
            SwitchPreference(
                title = stringResource(R.string.overlay_show_rtt_title),
                summary = stringResource(R.string.overlay_show_rtt_summary),
                checked = prefs.showRtt,
                startAction = { LeadingIcon(AppIcons.gauge) },
                onCheckedChange = { prefs.showRtt = it }
            )
        }

        groupTitle(tScreen)
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.overlay_keep_on_title),
                summary = stringResource(R.string.overlay_keep_on_summary),
                checked = prefs.keepScreenOn,
                startAction = { LeadingIcon(AppIcons.brightness) },
                onCheckedChange = { prefs.keepScreenOn = it }
            )
        }
    }

    if (showFormatDialog) {
        InputDialog(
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
}
