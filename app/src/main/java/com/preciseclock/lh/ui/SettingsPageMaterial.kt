package com.preciseclock.lh.ui

// Material（Mount）风格设置页：照 tiann/KernelSU 的 SettingsMaterial.kt 实现，
// 使用其 Segmented 分段卡片组件体系（ExpressiveSwitch / 行尾箭头 / 分段圆角）。
// 与 Miuix 设置页完全独立，互不影响。

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.LocaleHelper
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.ui.material.SegmentedColumn
import com.preciseclock.lh.ui.material.SegmentedDropdownItem
import com.preciseclock.lh.ui.material.SegmentedListItem
import com.preciseclock.lh.ui.material.SegmentedSwitchItem
import top.yukonga.miuix.kmp.basic.ScrollBehavior

private val LANG_KEYS = listOf("", "zh", "en")

/** Material 风格设置页：与 KSU 的 SettingsMaterial 同构的分段卡片布局。 */
@Composable
fun SettingsPageMaterial(
    prefs: Prefs,
    onOpenBackup: () -> Unit,
    onOpenPoetry: () -> Unit,
    onLanguageChanged: () -> Unit,
    contentPadding: PaddingValues,
    /** 切风格前的滚动偏移，回来时原位恢复（痛点 22）。默认 0 保持其它调用方不变。 */
    initialScroll: Float = 0f,
    onScrollChanged: (Float) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scrollState = rememberScrollState()
    // 离开（重组到 Miuix 分支 / 销毁）时把最后偏移写回外部保存状态。
    DisposableEffect(Unit) {
        onDispose { onScrollChanged(scrollState.value.toFloat()) }
    }
    // 首帧布局完成、拿到真实 maxValue 后再滚回保存位置；避免 initial 超出范围被夹掉。
    LaunchedEffect(scrollState.maxValue) {
        if (scrollState.maxValue > 0 && initialScroll > 0f && scrollState.value == 0) {
            scrollState.scrollTo(initialScroll.toInt().coerceAtMost(scrollState.maxValue))
        }
    }
    val themeLabels = listOf(
        stringResource(R.string.theme_system),
        stringResource(R.string.theme_light),
        stringResource(R.string.theme_dark),
    )
    val uiStyleLabels = listOf(
        stringResource(R.string.settings_ui_style_miuix),
        stringResource(R.string.settings_ui_style_material),
    )
    val accentValues = listOf(
        0, 0xFF8AADF4.toInt(), 0xFF3B7DF5.toInt(), 0xFF9C27B0.toInt(),
        0xFF00897B.toInt(), 0xFFE65100.toInt(), 0xFFC62828.toInt(),
    )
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
        stringResource(R.string.language_en),
    )
    val wallpaperLabels = listOf(
        stringResource(R.string.wallpaper_theme),
        stringResource(R.string.wallpaper_gray),
        stringResource(R.string.wallpaper_dark),
        stringResource(R.string.wallpaper_gradient),
    )

    // 与 KSU SettingsMaterial 一致：Column 挂折叠顶栏的 nestedScroll，上滑时大标题收起居中。
    val scrollBehavior = LocalMaterialScrollBehavior.current
    Column(
        modifier = Modifier
            .then(if (scrollBehavior != null) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier)
            // 用外部保存的 ScrollState，切回 Material 时原位恢复（痛点 22）。
            .verticalScroll(scrollState)
            .padding(top = contentPadding.calculateTopPadding())
            .padding(bottom = contentPadding.calculateBottomPadding()),
    ) {
        // 外观：主题 / 界面风格 / Mount 主题（下面按需展开配色选项）
        SegmentedColumn(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
            content = buildList {
                add {
                    SegmentedDropdownItem(
                        icon = AppIcons.sun,
                        title = stringResource(R.string.settings_appearance_mode_title),
                        summary = stringResource(R.string.settings_appearance_mode_summary),
                        items = themeLabels,
                        selectedIndex = THEME_KEYS.indexOf(prefs.themeMode).coerceAtLeast(0),
                        onItemSelected = { prefs.themeMode = THEME_KEYS[it] },
                    )
                }
                add {
                    SegmentedDropdownItem(
                        icon = AppIcons.layout,
                        title = stringResource(R.string.settings_ui_style_title),
                        summary = stringResource(R.string.settings_ui_style_summary),
                        items = uiStyleLabels,
                        selectedIndex = if (prefs.uiStyle == "material") 1 else 0,
                        onItemSelected = { prefs.uiStyle = if (it == 1) "material" else "miuix" },
                    )
                }
                add {
                    SegmentedSwitchItem(
                        icon = AppIcons.palette,
                        title = stringResource(R.string.settings_wallpaper_color_title),
                        summary = stringResource(R.string.settings_wallpaper_color_summary),
                        checked = prefs.monet,
                        onCheckedChange = { prefs.monet = it },
                    )
                }
                if (prefs.monet) {
                    add {
                        SegmentedSwitchItem(
                            icon = AppIcons.brightness,
                            title = stringResource(R.string.settings_amoled_title),
                            summary = stringResource(R.string.settings_amoled_summary),
                            checked = prefs.amoled,
                            onCheckedChange = { prefs.amoled = it },
                        )
                    }
                    add {
                        SegmentedDropdownItem(
                            icon = AppIcons.palette,
                            title = stringResource(R.string.settings_accent_title),
                            summary = stringResource(R.string.settings_accent_summary),
                            items = accentLabels,
                            selectedIndex = accentValues.indexOf(prefs.accentSeed).coerceAtLeast(0),
                            onItemSelected = { prefs.accentSeed = accentValues[it] },
                        )
                    }
                    add {
                        SegmentedDropdownItem(
                            icon = AppIcons.tune,
                            title = stringResource(R.string.settings_color_spec_title),
                            summary = stringResource(R.string.settings_color_spec_summary),
                            items = specLabels,
                            selectedIndex = specLabels.indexOf(prefs.colorSpec).coerceAtLeast(0),
                            onItemSelected = { prefs.colorSpec = specLabels[it] },
                        )
                    }
                    add {
                        SegmentedDropdownItem(
                            icon = AppIcons.palette,
                            title = stringResource(R.string.settings_palette_title),
                            summary = stringResource(R.string.settings_palette_summary),
                            items = paletteLabels,
                            selectedIndex = paletteKeys.indexOf(prefs.paletteStyle).coerceAtLeast(0),
                            onItemSelected = { prefs.paletteStyle = paletteKeys[it] },
                        )
                    }
                }
                add {
                    SegmentedDropdownItem(
                        icon = AppIcons.image,
                        title = stringResource(R.string.settings_wallpaper_style_title),
                        summary = stringResource(R.string.settings_wallpaper_style_summary),
                        items = wallpaperLabels,
                        selectedIndex = WALLPAPER_KEYS.indexOf(prefs.wallpaper).coerceAtLeast(0),
                        onItemSelected = { prefs.wallpaper = WALLPAPER_KEYS[it] },
                    )
                }
                add {
                    SegmentedDropdownItem(
                        icon = AppIcons.translate,
                        title = stringResource(R.string.language_title),
                        summary = stringResource(R.string.language_summary),
                        items = languageLabels,
                        selectedIndex = LANG_KEYS.indexOf(prefs.appLang).coerceAtLeast(0),
                        onItemSelected = {
                            prefs.appLang = LANG_KEYS[it]
                            LocaleHelper.pushToSystem(ctx, prefs.appLang)
                            onLanguageChanged()
                        },
                    )
                }
                // 界面缩放：KSU 没有对应项，用分段下拉承载我们的独有档位设置
                add {
                    val scaleIdx = scaleIndexOf(prefs.uiScale)
                    SegmentedDropdownItem(
                        icon = AppIcons.textScale,
                        title = stringResource(R.string.settings_scale_title),
                        summary = stringResource(R.string.settings_scale_summary),
                        items = UI_SCALES.map { "${(it * 100).toInt()}%" },
                        selectedIndex = scaleIdx,
                        onItemSelected = { prefs.uiScale = UI_SCALES[it] },
                    )
                }
            },
        )

        // 数据与更新
        SegmentedColumn(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
            // 自动更新开关已合并到关于页的检查更新处（痛点 26），这里不再重复。
            content = listOf(
                {
                    SegmentedListItem(
                        onClick = onOpenPoetry,
                        headlineContent = {
                            Text(
                                stringResource(R.string.home_poetry_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        supportingContent = { Text(stringResource(R.string.home_poetry_summary)) },
                        leadingContent = { Icon(AppIcons.notes, null) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                },
                {
                    SegmentedListItem(
                        onClick = onOpenBackup,
                        headlineContent = {
                            Text(
                                stringResource(R.string.route_backup),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        supportingContent = { Text(stringResource(R.string.settings_backup_summary)) },
                        leadingContent = { Icon(AppIcons.database, null) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                },
            ),
        )
    }
}
