package com.preciseclock.lh.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
// MD3 代理：Material 风格下渲染 Material 3 组件，Miuix 风格下透传原组件
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import com.preciseclock.lh.ui.MDropdownPreference as OverlayDropdownPreference
import com.preciseclock.lh.ui.MSliderPreference as SliderPreference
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
    onOpenPoetry: () -> Unit,
    onLanguageChanged: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    // 两套页面结构不同（LazyColumn vs Column+verticalScroll），无法共用滚动状态对象；
    // 按风格各自把「滚动索引/偏移」记在 rememberSaveable（基元类型，重组和切风格都不丢），
    // 切到另一套再切回来时按保存值原位恢复（痛点 22）。
    // 这些 remember 必须放在 early return 之前，否则条件分支跨越调用会破坏 Compose 的 slot 结构。
    var savedMiuixIndex by rememberSaveable { mutableStateOf(0) }
    var savedMiuixOffset by rememberSaveable { mutableStateOf(0) }
    var savedMaterialScroll by rememberSaveable { mutableStateOf(0f) }

    // Material（Mount）与 tiann/KernelSU 一样走独立的纯 M3 分段卡片页面；
    // Miuix 保持原来的实现，两套完全隔离互不影响。
    if (LocalUiStyle.current == "material") {
        SettingsPageMaterial(
            prefs, onOpenBackup, onOpenPoetry, onLanguageChanged, contentPadding,
            initialScroll = savedMaterialScroll,
            onScrollChanged = { savedMaterialScroll = it }
        )
        return
    }
    val miuixListState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedMiuixIndex,
        initialFirstVisibleItemScrollOffset = savedMiuixOffset
    )
    // 离开（重组到 Material 分支）前把最后位置写回保存状态，回来时据此重建 LazyListState。
    // 用 snapshotFlow 观察，避免在组合中直读 @FrequentlyChangingValue（lint FrequentlyChangingValue）。
    LaunchedEffect(miuixListState) {
        snapshotFlow { miuixListState.firstVisibleItemIndex to miuixListState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (index, offset) ->
                savedMiuixIndex = index
                savedMiuixOffset = offset
            }
    }
    val ctx = LocalContext.current
    val scheme = appColors()
    val styles = appTextStyles()
    val isMaterial = false
    val themeLabels = listOf(
        stringResource(R.string.theme_system),
        stringResource(R.string.theme_light),
        stringResource(R.string.theme_dark)
    )
    val uiStyleLabels = listOf(
        stringResource(R.string.settings_ui_style_miuix),
        stringResource(R.string.settings_ui_style_material)
    )
    // KSU Monet 高级配色：强调色 / 色彩主题 / 色彩风格（开启壁纸取色后才显示）
    val accentValues = listOf(0, 0xFF8AADF4.toInt(), 0xFF3B7DF5.toInt(), 0xFF9C27B0.toInt(),
        0xFF00897B.toInt(), 0xFFE65100.toInt(), 0xFFC62828.toInt())
    val accentLabels = listOf(
        stringResource(R.string.settings_accent_default),
        stringResource(R.string.settings_accent_blue),
        stringResource(R.string.settings_accent_sky),
        stringResource(R.string.settings_accent_purple),
        stringResource(R.string.settings_accent_teal),
        stringResource(R.string.settings_accent_orange),
        stringResource(R.string.settings_accent_red),
    )
    val specLabels = listOf("2025", "2021")
    val paletteKeys = listOf("tonalSpot", "vibrant", "expressive", "neutral", "monochrome")
    val paletteLabels = listOf(
        stringResource(R.string.settings_palette_tonal),
        stringResource(R.string.settings_palette_vibrant),
        stringResource(R.string.settings_palette_expressive),
        stringResource(R.string.settings_palette_neutral),
        stringResource(R.string.settings_palette_monochrome),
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

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior, listState = miuixListState) {
        groupTitle(tAppearance)
        groupCard {
            OverlayDropdownPreference(
                title = stringResource(R.string.settings_appearance_mode_title),
                summary = stringResource(R.string.settings_appearance_mode_summary),
                startAction = { LeadingIcon(AppIcons.sun) },
                items = themeLabels,
                selectedIndex = THEME_KEYS.indexOf(prefs.themeMode).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.themeMode = THEME_KEYS[it] }
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.settings_ui_style_title),
                summary = stringResource(R.string.settings_ui_style_summary),
                startAction = { LeadingIcon(AppIcons.layout) },
                items = uiStyleLabels,
                selectedIndex = if (prefs.uiStyle == "material") 1 else 0,
                onSelectedIndexChange = { prefs.uiStyle = if (it == 1) "material" else "miuix" }
            )
            // KSU 的层级：Mount 主题开关下面展开四个主题选项
            SwitchPreference(
                title = stringResource(R.string.settings_wallpaper_color_title),
                summary = stringResource(R.string.settings_wallpaper_color_summary),
                checked = prefs.monet,
                startAction = { LeadingIcon(AppIcons.palette) },
                onCheckedChange = { prefs.monet = it }
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = prefs.monet,
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(
                    expandFrom = Alignment.Top
                ),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(
                    shrinkTowards = Alignment.Top
                )
            ) {
                Column {
                    SwitchPreference(
                        title = stringResource(R.string.settings_amoled_title),
                        summary = stringResource(R.string.settings_amoled_summary),
                        checked = prefs.amoled,
                        startAction = { LeadingIcon(AppIcons.brightness) },
                        onCheckedChange = { prefs.amoled = it }
                    )
                    OverlayDropdownPreference(
                        title = stringResource(R.string.settings_accent_title),
                        summary = stringResource(R.string.settings_accent_summary),
                        startAction = { LeadingIcon(AppIcons.palette) },
                        items = accentLabels,
                        selectedIndex = accentValues.indexOf(prefs.accentSeed).coerceAtLeast(0),
                        onSelectedIndexChange = { prefs.accentSeed = accentValues[it] }
                    )
                    OverlayDropdownPreference(
                        title = stringResource(R.string.settings_color_spec_title),
                        summary = stringResource(R.string.settings_color_spec_summary),
                        startAction = { LeadingIcon(AppIcons.tune) },
                        items = specLabels,
                        selectedIndex = specLabels.indexOf(prefs.colorSpec).coerceAtLeast(0),
                        onSelectedIndexChange = { prefs.colorSpec = specLabels[it] }
                    )
                    OverlayDropdownPreference(
                        title = stringResource(R.string.settings_palette_title),
                        summary = stringResource(R.string.settings_palette_summary),
                        startAction = { LeadingIcon(AppIcons.palette) },
                        items = paletteLabels,
                        selectedIndex = paletteKeys.indexOf(prefs.paletteStyle).coerceAtLeast(0),
                        onSelectedIndexChange = { prefs.paletteStyle = paletteKeys[it] }
                    )
                }
            }
            OverlayDropdownPreference(
                title = stringResource(R.string.settings_wallpaper_style_title),
                summary = stringResource(R.string.settings_wallpaper_style_summary),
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
                    com.preciseclock.lh.LocaleHelper.pushToSystem(ctx, prefs.appLang)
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

        // KSU 的 Material 模式是独立体系：不显示 Miuix 专属的底栏调节项（浮动底栏 / 玻璃 / 模糊）。
        if (!isMaterial) {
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
        }

        groupTitle(tData)
        groupCard {
            // 自动更新开关已合并到关于页的检查更新处（痛点 26），这里不再重复。
            ArrowPreference(
                title = stringResource(R.string.home_poetry_title),
                summary = stringResource(R.string.home_poetry_summary),
                startAction = { LeadingIcon(AppIcons.notes) },
                onClick = onOpenPoetry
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
