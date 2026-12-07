package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

// 浮钮尺寸/边距的档位：滑杆按固定步进取整，避免出现 53dp 这种怪值
private const val FAB_SIZE_MIN = 44
private const val FAB_SIZE_MAX = 72
private const val FAB_SIZE_STEP = 4
private const val FAB_MARGIN_MIN = 12
private const val FAB_MARGIN_MAX = 64
private const val FAB_MARGIN_STEP = 4
private const val FAB_ICON_SCALE_MIN = 30
private const val FAB_ICON_SCALE_MAX = 70

/**
 * 二级页：启动浮钮。
 * 只管首页那颗钮本身长什么样、要不要出现；关掉后首页回到「列表里一行启动悬浮窗」的旧入口。
 */
@Composable
fun FabPage(
    prefs: Prefs,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    // 页面标题已经是「启动浮钮」，分组标题不再重复它，改用与内容对应的「按钮外观」「位置」
    val tAppearance = stringResource(R.string.group_fab_appearance)
    val tPosition = stringResource(R.string.group_fab_pos)
    val tLook = stringResource(R.string.group_fab_look)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        // 顶部独立预览区：和下方设置分组分开，改参数这里立即跟着变形
        previewHero {
            GlassLaunchButton(
                backdrop = null,
                blurEnabled = false,
                onClick = {},
                buttonSize = prefs.fabSize.dp,
                buttonWidth = (prefs.fabSize + prefs.fabPad * 2).dp,
                shape = fabShape(prefs.fabCorner),
                active = false,
                surfaceAlpha = prefs.fabOpacity / 100f,
                glass = false,
            ) {
                FabButtonIcon(
                    icon = prefs.fabIcon,
                    tint = fabTintColor(prefs.fabTint, MiuixTheme.colorScheme.primary),
                    heightDp = prefs.fabSize.dp,
                    scale = prefs.fabIconScale / 46f,
                    running = false,
                    runningDesc = stringResource(R.string.home_launch_running),
                    idleDesc = stringResource(R.string.home_launch_title),
                    clockDesc = stringResource(R.string.route_fab),
                )
            }
        }
        groupTitle(tAppearance)
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.fab_show_title),
                summary = stringResource(R.string.fab_show_summary),
                checked = prefs.fabEnabled,
                startAction = { LeadingIcon(AppIcons.play) },
                onCheckedChange = { prefs.fabEnabled = it }
            )
            SliderPreference(
                value = prefs.fabCorner.toFloat(),
                onValueChange = { v -> prefs.fabCorner = v.roundToInt().coerceIn(0, 50) },
                title = stringResource(R.string.fab_corner_title),
                // 没横向拉伸时满圆角是正圆；拉开后满圆角是两端半圆的胶囊
                summary = if (prefs.fabPad == 0) {
                    stringResource(R.string.fab_corner_summary)
                } else {
                    stringResource(R.string.fab_corner_summary_pill)
                },
                valueText = "${prefs.fabCorner}%",
                startAction = { LeadingIcon(AppIcons.layout) },
                enabled = prefs.fabEnabled,
                valueRange = 0f..50f,
                steps = 9,
                showKeyPoints = false
            )
            SliderPreference(
                value = prefs.fabPad.toFloat(),
                onValueChange = { v -> prefs.fabPad = v.roundToInt().coerceIn(0, 48) },
                title = stringResource(R.string.fab_pad_title),
                summary = stringResource(R.string.fab_pad_summary),
                valueText = if (prefs.fabPad == 0) stringResource(R.string.fab_pad_square)
                else "+${prefs.fabPad}dp",
                startAction = { LeadingIcon(AppIcons.move) },
                enabled = prefs.fabEnabled,
                valueRange = 0f..48f,
                steps = 11,
                showKeyPoints = false
            )
            SliderPreference(
                value = (prefs.fabSize - FAB_SIZE_MIN).toFloat(),
                onValueChange = { v ->
                    prefs.fabSize = (FAB_SIZE_MIN + v.roundToInt()).coerceIn(FAB_SIZE_MIN, FAB_SIZE_MAX)
                },
                title = stringResource(R.string.fab_size_title),
                summary = stringResource(R.string.fab_size_summary),
                valueText = "${prefs.fabSize}dp",
                startAction = { LeadingIcon(AppIcons.textScale) },
                enabled = prefs.fabEnabled,
                valueRange = 0f..(FAB_SIZE_MAX - FAB_SIZE_MIN).toFloat(),
                steps = (FAB_SIZE_MAX - FAB_SIZE_MIN) / FAB_SIZE_STEP - 1,
                showKeyPoints = false
            )
        }

        groupTitle(tLook)
        groupCard {
            OverlayDropdownPreference(
                title = stringResource(R.string.fab_icon_title),
                summary = listOf(
                    stringResource(R.string.fab_icon_playstop),
                    stringResource(R.string.fab_icon_clock),
                    stringResource(R.string.fab_icon_dot)
                )[listOf("playstop", "clock", "dot").indexOf(prefs.fabIcon).coerceAtLeast(0)],
                startAction = { LeadingIcon(AppIcons.type) },
                items = listOf(
                    stringResource(R.string.fab_icon_playstop),
                    stringResource(R.string.fab_icon_clock),
                    stringResource(R.string.fab_icon_dot)
                ),
                selectedIndex = listOf("playstop", "clock", "dot").indexOf(prefs.fabIcon).coerceAtLeast(0),
                enabled = prefs.fabEnabled,
                onSelectedIndexChange = {
                    prefs.fabIcon = listOf("playstop", "clock", "dot")[it.coerceIn(0, 2)]
                }
            )
            SliderPreference(
                value = prefs.fabIconScale.toFloat(),
                onValueChange = { v ->
                    prefs.fabIconScale = v.roundToInt().coerceIn(FAB_ICON_SCALE_MIN, FAB_ICON_SCALE_MAX)
                },
                title = stringResource(R.string.fab_icon_size_title),
                summary = stringResource(R.string.fab_icon_size_summary),
                valueText = "${prefs.fabIconScale}%",
                startAction = { LeadingIcon(AppIcons.textScale) },
                enabled = prefs.fabEnabled,
                valueRange = FAB_ICON_SCALE_MIN.toFloat()..FAB_ICON_SCALE_MAX.toFloat(),
                steps = (FAB_ICON_SCALE_MAX - FAB_ICON_SCALE_MIN) / 5 - 1,
                showKeyPoints = false
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.fab_tint_title),
                summary = listOf(
                    stringResource(R.string.fab_tint_theme),
                    stringResource(R.string.fab_tint_white),
                    stringResource(R.string.fab_tint_ink)
                )[listOf("theme", "white", "ink").indexOf(prefs.fabTint).coerceAtLeast(0)],
                startAction = { LeadingIcon(AppIcons.palette) },
                items = listOf(
                    stringResource(R.string.fab_tint_theme),
                    stringResource(R.string.fab_tint_white),
                    stringResource(R.string.fab_tint_ink)
                ),
                selectedIndex = listOf("theme", "white", "ink").indexOf(prefs.fabTint).coerceAtLeast(0),
                enabled = prefs.fabEnabled,
                onSelectedIndexChange = {
                    prefs.fabTint = listOf("theme", "white", "ink")[it.coerceIn(0, 2)]
                }
            )
            SliderPreference(
                value = (prefs.fabOpacity - 40).toFloat(),
                onValueChange = { v -> prefs.fabOpacity = (40 + v.roundToInt()).coerceIn(40, 100) },
                title = stringResource(R.string.fab_opacity_title),
                summary = stringResource(R.string.fab_opacity_summary),
                valueText = "${prefs.fabOpacity}%",
                startAction = { LeadingIcon(AppIcons.layers) },
                enabled = prefs.fabEnabled,
                valueRange = 0f..60f,
                steps = 5,
                showKeyPoints = false
            )
            SwitchPreference(
                title = stringResource(R.string.fab_glass_title),
                summary = stringResource(R.string.fab_glass_summary),
                checked = prefs.fabGlass,
                enabled = prefs.fabEnabled,
                startAction = { LeadingIcon(AppIcons.blinds) },
                onCheckedChange = { prefs.fabGlass = it }
            )
        }

        groupTitle(tPosition)
        groupCard {
            SliderPreference(
                value = (prefs.fabMarginEnd - FAB_MARGIN_MIN).toFloat(),
                onValueChange = { v ->
                    prefs.fabMarginEnd =
                        (FAB_MARGIN_MIN + v.roundToInt()).coerceIn(FAB_MARGIN_MIN, FAB_MARGIN_MAX)
                },
                title = stringResource(R.string.fab_margin_title),
                summary = stringResource(R.string.fab_margin_summary),
                valueText = "${prefs.fabMarginEnd}dp",
                startAction = { LeadingIcon(AppIcons.move) },
                enabled = prefs.fabEnabled,
                valueRange = 0f..(FAB_MARGIN_MAX - FAB_MARGIN_MIN).toFloat(),
                steps = (FAB_MARGIN_MAX - FAB_MARGIN_MIN) / FAB_MARGIN_STEP - 1,
                showKeyPoints = false
            )
        }
    }
}
