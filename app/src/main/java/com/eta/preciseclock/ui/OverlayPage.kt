package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle("悬浮窗")
        groupCard {
            ArrowPreference(
                title = "悬浮窗",
                summary = "浮在其它应用上面，可拖动、可锁定位置",
                startAction = { LeadingIcon(AppIcons.appWindow) },
                onClick = onOpenWindow
            )
        }

        groupTitle("超级岛")
        groupCard {
            ArrowPreference(
                title = "超级岛",
                summary = "离开本应用后，把时间挂到状态栏的岛上",
                startAction = { LeadingIcon(AppIcons.timer) },
                onClick = onOpenIsland
            )
        }

        groupTitle("显示内容")
        groupCard {
            ArrowPreference(
                title = "时间格式",
                summary = "当前 ${prefs.format} · 超级岛只显示到秒",
                startAction = { LeadingIcon(AppIcons.calendarClock) },
                onClick = { showFormatDialog = true }
            )
            SwitchPreference(
                title = "显示时间源",
                summary = "在时间下方标出正在用的源",
                checked = prefs.showSourceName,
                onCheckedChange = { prefs.showSourceName = it }
            )
            SwitchPreference(
                title = "显示网络延迟",
                summary = "在时间下方标出本次往返延迟",
                checked = prefs.showRtt,
                onCheckedChange = { prefs.showRtt = it }
            )
        }

        groupTitle("屏幕")
        groupCard {
            SwitchPreference(
                title = "保持常亮",
                summary = "显示期间不让屏幕自动熄灭",
                checked = prefs.keepScreenOn,
                onCheckedChange = { prefs.keepScreenOn = it }
            )
        }
    }

    if (showFormatDialog) {
        InputDialog(
            title = "时间格式",
            initial = prefs.format,
            label = "HH:mm:ss.SSS",
            summary = "用 SimpleDateFormat 语法，例如 HH:mm:ss.SSS。超级岛会自动省略毫秒。",
            onDismiss = { showFormatDialog = false },
            onConfirm = { text ->
                prefs.format = text.ifBlank { "HH:mm:ss.SSS" }
                true
            }
        )
    }
}
