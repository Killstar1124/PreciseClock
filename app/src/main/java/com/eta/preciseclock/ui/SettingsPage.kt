package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.data.Prefs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 设置页：主题、配色、底栏、顶栏、缩放、备份都直接在这里调，
 * 不再套一层「主题」二级页（省掉一次多余的跳转）。
 * 校时相关（时间源、同步参数）统一在时间页 → 时间源管理里，不在此重复。
 */
@Composable
fun SettingsPage(
    prefs: Prefs,
    onOpenBackup: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle("外观")
        groupCard {
            OverlayDropdownPreference(
                title = "主题",
                summary = "浅色 / 深色 / 跟随系统",
                startAction = { LeadingIcon(AppIcons.sun) },
                items = THEME_MODES,
                selectedIndex = THEME_KEYS.indexOf(prefs.themeMode).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.themeMode = THEME_KEYS[it] }
            )
            SwitchPreference(
                title = "取色主题",
                summary = "用壁纸里的颜色生成界面配色",
                checked = prefs.monet,
                startAction = { LeadingIcon(AppIcons.palette) },
                onCheckedChange = { prefs.monet = it }
            )
            OverlayDropdownPreference(
                title = "页面背景样式",
                summary = "只改应用里的页面底色，不影响悬浮窗",
                startAction = { LeadingIcon(AppIcons.image) },
                items = WALLPAPERS,
                selectedIndex = WALLPAPERS.indexOf(wallpaperLabel(prefs.wallpaper)).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.wallpaper = wallpaperKey(WALLPAPERS[it]) }
            )
            val scaleIdx = scaleIndexOf(prefs.uiScale)
            SliderPreference(
                value = scaleIdx.toFloat(),
                onValueChange = { v ->
                    val i = v.roundToInt().coerceIn(0, UI_SCALES.lastIndex)
                    prefs.uiScale = UI_SCALES[i].first
                },
                title = "界面缩放",
                summary = "觉得太大可以调小，1 格 5%",
                valueText = "${(UI_SCALES[scaleIdx].first * 100).roundToInt()}%",
                startAction = { LeadingIcon(AppIcons.zoomOut) },
                valueRange = 0f..UI_SCALES.lastIndex.toFloat(),
                steps = UI_SCALES.size - 2,
                showKeyPoints = true,
                keyPoints = UI_SCALES.indices.map { it.toFloat() }
            )
        }

        groupTitle("顶栏与底栏")
        groupCard {
            SwitchPreference(
                title = "悬浮底栏",
                summary = "底栏浮在内容上方，带玻璃质感",
                checked = prefs.floatingBar,
                startAction = { LeadingIcon(AppIcons.layout) },
                onCheckedChange = { prefs.floatingBar = it }
            )
            // 和系统设置一样：悬浮底栏关掉，下面这条整行收起（带展开/收起动画，不是直接消失）
            androidx.compose.animation.AnimatedVisibility(
                visible = prefs.floatingBar,
                enter = androidx.compose.animation.fadeIn(
                    animationSpec = androidx.compose.animation.core.tween(180)
                ) + androidx.compose.animation.expandVertically(
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 220,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                    ),
                    expandFrom = Alignment.Top
                ),
                exit = androidx.compose.animation.fadeOut(
                    animationSpec = androidx.compose.animation.core.tween(140)
                ) + androidx.compose.animation.shrinkVertically(
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 200,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                    ),
                    shrinkTowards = Alignment.Top
                )
            ) {
                SwitchPreference(
                    title = "液态玻璃",
                    summary = "底栏的液态玻璃折射效果",
                    checked = prefs.glassBar,
                    startAction = { LeadingIcon(AppIcons.layers) },
                    onCheckedChange = { prefs.glassBar = it }
                )
            }
            SwitchPreference(
                title = "模糊效果",
                summary = "顶栏和底栏的毛玻璃，关掉后两处都变成实心底色",
                checked = prefs.blurEnabled,
                startAction = { LeadingIcon(AppIcons.blinds) },
                onCheckedChange = { prefs.blurEnabled = it }
            )
        }

        groupTitle("数据")
        groupCard {
            ArrowPreference(
                title = "备份与恢复",
                summary = "导出成一段文本，或从文本恢复",
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = onOpenBackup
            )
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                Text(
                    text = "当前主题：${themeLabel(prefs.themeMode)}" +
                        if (prefs.monet) " · Monet" else "",
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }
    }
}

internal fun themeLabel(mode: String): String = when (mode) {
    "light" -> "浅色"
    "dark" -> "深色"
    else -> "跟随系统"
}
