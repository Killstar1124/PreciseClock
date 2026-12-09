package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val LANG_KEYS = listOf("", "zh", "en")

/**
 * 设置页：主题、配色、底栏、顶栏、缩放、备份都直接在这里调，
 * 不再套一层「主题」二级页（省掉一次多余的跳转）。
 * 校时相关（时间源、同步参数）统一在时间页 → 时间源管理里，不在此重复。
 */
@Composable
fun SettingsPage(
    prefs: Prefs,
    onOpenBackup: () -> Unit,
    onLanguageChanged: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val themeLabels = listOf(
        stringResource(R.string.theme_system),
        stringResource(R.string.theme_light),
        stringResource(R.string.theme_dark)
    )
    val languageLabels = listOf(
        stringResource(R.string.language_system),
        stringResource(R.string.language_zh),
        stringResource(R.string.language_en)
    )
    val wallpaperLabels = listOf(
        stringResource(R.string.wallpaper_theme),
        stringResource(R.string.wallpaper_gray),
        stringResource(R.string.wallpaper_dark),
        stringResource(R.string.wallpaper_gradient)
    )
    val tAppearance = stringResource(R.string.group_appearance)
    val tBar = stringResource(R.string.group_bar)
    val tData = stringResource(R.string.group_data)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle(tAppearance)
        groupCard {
            OverlayDropdownPreference(
                title = stringResource(R.string.settings_theme_title),
                summary = stringResource(R.string.settings_theme_summary),
                startAction = { LeadingIcon(AppIcons.sun) },
                items = themeLabels,
                selectedIndex = THEME_KEYS.indexOf(prefs.themeMode).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.themeMode = THEME_KEYS[it] }
            )
            SwitchPreference(
                title = stringResource(R.string.settings_mount_title),
                summary = stringResource(R.string.settings_mount_summary),
                checked = prefs.monet,
                startAction = { LeadingIcon(AppIcons.palette) },
                onCheckedChange = { prefs.monet = it }
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.settings_wallpaper_title),
                summary = stringResource(R.string.settings_wallpaper_summary),
                startAction = { LeadingIcon(AppIcons.image) },
                items = wallpaperLabels,
                selectedIndex = WALLPAPER_KEYS.indexOf(prefs.wallpaper).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.wallpaper = WALLPAPER_KEYS[it] }
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.language_title),
                summary = stringResource(R.string.language_summary),
                startAction = { LeadingIcon(AppIcons.translate) },
                items = languageLabels,
                selectedIndex = LANG_KEYS.indexOf(prefs.appLang).coerceAtLeast(0),
                onSelectedIndexChange = {
                    prefs.appLang = LANG_KEYS[it]
                    // 同步给系统「应用 → 语言」，两处入口不打架
                    com.eta.preciseclock.LocaleHelper.pushToSystem(ctx, prefs.appLang)
                    onLanguageChanged()
                }
            )
            val scaleIdx = scaleIndexOf(prefs.uiScale)
            SliderPreference(
                value = scaleIdx.toFloat(),
                onValueChange = { v ->
                    val i = v.roundToInt().coerceIn(0, UI_SCALES.lastIndex)
                    prefs.uiScale = UI_SCALES[i]
                },
                title = stringResource(R.string.settings_scale_title),
                summary = stringResource(R.string.settings_scale_summary),
                valueText = "${(UI_SCALES[scaleIdx] * 100).roundToInt()}%",
                startAction = { LeadingIcon(AppIcons.textScale) },
                valueRange = 0f..UI_SCALES.lastIndex.toFloat(),
                steps = UI_SCALES.size - 2,
                showKeyPoints = false
            )
        }

        groupTitle(tBar)
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.settings_floating_bar_title),
                summary = stringResource(R.string.settings_floating_bar_summary),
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
                    title = stringResource(R.string.settings_glass_title),
                    summary = stringResource(R.string.settings_glass_summary),
                    checked = prefs.glassBar,
                    startAction = { LeadingIcon(AppIcons.layers) },
                    onCheckedChange = { prefs.glassBar = it }
                )
            }
            SwitchPreference(
                title = stringResource(R.string.settings_blur_title),
                summary = stringResource(R.string.settings_blur_summary),
                checked = prefs.blurEnabled,
                startAction = { LeadingIcon(AppIcons.blinds) },
                onCheckedChange = { prefs.blurEnabled = it }
            )
        }

        groupTitle(tData)
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.settings_auto_update_title),
                summary = stringResource(R.string.settings_auto_update_summary),
                checked = prefs.autoCheckUpdate,
                startAction = { LeadingIcon(AppIcons.refresh) },
                onCheckedChange = { prefs.autoCheckUpdate = it }
            )
            ArrowPreference(
                title = stringResource(R.string.route_backup),
                summary = stringResource(R.string.settings_backup_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = onOpenBackup
            )
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                val themeLabelRes = when (prefs.themeMode) {
                    "light" -> R.string.theme_light
                    "dark" -> R.string.theme_dark
                    else -> R.string.theme_system
                }
                Text(
                    // 开了 Mount 主题时多显示一段后缀：用完整格式串而不是拼接，
                    // 中英文都能各自安排词序（以前把「 · Mount」写死在代码里，中文界面也冒出英文）
                    text = stringResource(
                        if (prefs.monet) R.string.settings_current_theme_mount
                        else R.string.settings_current_theme,
                        stringResource(themeLabelRes)
                    ),
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }
    }
}
