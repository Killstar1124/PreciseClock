package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.OverlayController
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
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
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle("悬浮窗")
        groupCard {
            SwitchPreference(
                title = "启用悬浮窗",
                summary = "浮在其它应用上面，可拖动、可锁定位置",
                checked = prefs.overlayWindow,
                startAction = { LeadingIcon(AppIcons.appWindow) },
                onCheckedChange = { on ->
                    prefs.overlayWindow = on
                    if (on && !overlayPermitted) {
                        onRequestOverlay()
                    } else {
                        OverlayController.apply(ctx)
                    }
                }
            )
        }

        groupTitle("外观")
        groupCard {
            ArrowPreference(
                title = "悬浮窗权限",
                summary = if (overlayPermitted) "已授权" else "不开就用不了悬浮窗",
                startAction = { LeadingIcon(AppIcons.lock) },
                endActions = {
                    Text(
                        text = if (overlayPermitted) "已授权" else "去开启",
                        style = styles.body2,
                        color = if (overlayPermitted) scheme.onSurfaceVariantSummary else scheme.error,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                },
                onClick = { if (!overlayPermitted) onRequestOverlay() }
            )
            ArrowPreference(
                title = "外观与样式",
                summary = when (prefs.overlayStyle) {
                    "pill" -> "透明穿透胶囊 · ${prefs.fontSize}sp"
                    "dot" -> "点阵数字 · ${prefs.fontSize}sp"
                    else -> "深色玻璃胶囊 · ${prefs.fontSize}sp"
                },
                startAction = { LeadingIcon(AppIcons.palette) },
                onClick = onOpenAppearance
            )
        }

        groupTitle("交互")
        groupCard {
            SwitchPreference(
                title = "显示关闭按钮",
                summary = if (prefs.overlayStyle == "pill")
                    "透明穿透时胶囊点不中，由胶囊右侧的 ✕ 负责关闭"
                else "在时间右边显示 ✕，点一下即关闭",
                checked = prefs.showCloseButton,
                onCheckedChange = { prefs.showCloseButton = it }
            )
            SwitchPreference(
                title = "点击打开应用",
                summary = "点悬浮窗回到本应用",
                checked = prefs.clickToApp,
                onCheckedChange = { prefs.clickToApp = it }
            )
        }

        groupTitle("位置")
        groupCard {
            SwitchPreference(
                title = "锁定位置",
                summary = if (prefs.lockPosition) "已锁定，拖不动" else "固定当前位置，避免误拖",
                checked = prefs.lockPosition,
                onCheckedChange = { on ->
                    prefs.lockPosition = on
                    if (on) prefs.overlayMoving = false
                    OverlayController.apply(ctx)
                }
            )
            SwitchPreference(
                title = "移动模式",
                summary = if (prefs.overlayMoving) "可拖动，金色描边提示；锁定位置已自动关闭"
                else "透明穿透样式平时点不中，要挪位置时打开",
                checked = prefs.overlayMoving,
                onCheckedChange = { on ->
                    prefs.overlayMoving = on
                    if (on) prefs.lockPosition = false
                    OverlayController.apply(ctx)
                }
            )
            SwitchPreference(
                title = "记住位置",
                summary = "下次显示时回到上次的位置",
                checked = prefs.rememberPosition,
                onCheckedChange = { prefs.rememberPosition = it }
            )
            ArrowPreference(
                title = "重置位置",
                summary = "回到屏幕左上方的默认点",
                startAction = { LeadingIcon(AppIcons.move) },
                onClick = {
                    prefs.posX = 40
                    prefs.posY = 300
                    OverlayController.apply(ctx)
                }
            )
        }
    }
}
