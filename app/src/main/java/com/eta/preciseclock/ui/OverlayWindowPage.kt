package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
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
    val tWindow = stringResource(R.string.group_window)
    val tAppearance = stringResource(R.string.group_appearance)
    val tInteraction = stringResource(R.string.group_interaction)
    val tPosition = stringResource(R.string.group_position)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle(tWindow)
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.window_enable_title),
                summary = stringResource(R.string.overlay_window_summary),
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

        groupTitle(tAppearance)
        groupCard {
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
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.window_close_title),
                summary = if (prefs.overlayStyle == "pill")
                    stringResource(R.string.window_close_pill_summary)
                else stringResource(R.string.window_close_summary),
                checked = prefs.showCloseButton,
                startAction = { LeadingIcon(AppIcons.close) },
                onCheckedChange = { prefs.showCloseButton = it }
            )
            SwitchPreference(
                title = stringResource(R.string.window_click_title),
                summary = stringResource(R.string.window_click_summary),
                checked = prefs.clickToApp,
                startAction = { LeadingIcon(AppIcons.openApp) },
                onCheckedChange = { prefs.clickToApp = it }
            )
        }

        groupTitle(tPosition)
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.window_lock_title),
                summary = if (prefs.lockPosition) stringResource(R.string.window_lock_on)
                else stringResource(R.string.window_lock_off),
                checked = prefs.lockPosition,
                startAction = { LeadingIcon(AppIcons.lock) },
                onCheckedChange = { on ->
                    prefs.lockPosition = on
                    if (on) prefs.overlayMoving = false
                    OverlayController.apply(ctx)
                }
            )
            SwitchPreference(
                title = stringResource(R.string.window_move_title),
                summary = if (prefs.overlayMoving) stringResource(R.string.window_move_on)
                else stringResource(R.string.window_move_off),
                checked = prefs.overlayMoving,
                startAction = { LeadingIcon(AppIcons.move) },
                onCheckedChange = { on ->
                    prefs.overlayMoving = on
                    if (on) prefs.lockPosition = false
                    OverlayController.apply(ctx)
                }
            )
            SwitchPreference(
                title = stringResource(R.string.window_remember_title),
                summary = stringResource(R.string.window_remember_summary),
                checked = prefs.rememberPosition,
                startAction = { LeadingIcon(AppIcons.bookmark) },
                onCheckedChange = { prefs.rememberPosition = it }
            )
            ArrowPreference(
                title = stringResource(R.string.window_reset_title),
                summary = stringResource(R.string.window_reset_summary),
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
