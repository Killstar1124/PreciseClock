package com.preciseclock.lh.ui

// KernelSU（tiann/KernelSU）主题页外观部分的 1:1 移植。
// 上游有两套完全不同的页面：
//   - ColorPaletteScreenMiuix：GlassTopAppBar + 横版 2:1 预览卡 + 下拉配色；
//   - ColorPaletteScreenMaterial：LargeFlexibleTopAppBar + 整机比例预览卡 + 色板按钮横排 + 4 段模式按钮。
// 这里各自独立实现，不共用一套自适应代码。KSU 特有的导航手势/模块行数不搬；
// 页面缩放已按上游 ColorPaletteScreen 的无极调节补齐（0.8–1.1 连续滑块 + 关键点吸附）。
// 两套页面都自带顶栏，作为独立 NavDisplay entry 渲染（见 MainActivity 的 route == AppRoute.Theme）。

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness1
import androidx.compose.material.icons.filled.Brightness3
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.ui.material.SegmentedColumn
import com.preciseclock.lh.ui.material.SegmentedDropdownItem
import com.preciseclock.lh.ui.material.SegmentedSwitchItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState as rememberMiuixTopAppBarState
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

// ── 与 KSU 一致的强调色选项（Colors.kt keyColorOptions，末位是樱粉）──
private val KEY_COLOR_OPTIONS = listOf(
    0xFFF44336, 0xFFE91E63, 0xFF9C27B0, 0xFF673AB7, 0xFF3F51B5,
    0xFF2196F3, 0xFF00BCD4, 0xFF009688, 0xFF4FAF50, 0xFFFFEB3B,
    0xFFFFC107, 0xFFFF9800, 0xFF795548, 0xFF607D8F, 0xFFFF9CA8,
).map { it.toInt() }

private val PALETTE_KEYS = listOf(
    "tonalSpot", "vibrant", "expressive", "neutral", "rainbow",
    "fruitSalad", "fidelity", "content", "monochrome",
)

/** 入口分发：按界面风格渲染两套完全不同的主题页。 */
@Composable
fun ThemePageHost(prefs: Prefs, onBack: () -> Unit, onHome: () -> Unit) {
    if (LocalUiStyle.current == "material") ThemePageMaterial(prefs, onBack, onHome) else ThemePageMiuix(prefs, onBack, onHome)
}

private fun paletteLabelRes(key: String): Int = when (key) {
    "vibrant" -> R.string.settings_palette_vibrant
    "expressive" -> R.string.settings_palette_expressive
    "neutral" -> R.string.settings_palette_neutral
    "rainbow" -> R.string.settings_palette_rainbow
    "fruitSalad" -> R.string.settings_palette_fruit
    "fidelity" -> R.string.settings_palette_fidelity
    "content" -> R.string.settings_palette_content
    "monochrome" -> R.string.settings_palette_monochrome
    else -> R.string.settings_palette_tonal
}

@Composable
private fun paletteLabelStrings(): List<String> = PALETTE_KEYS.map { stringResource(paletteLabelRes(it)) }

@Composable
private fun isDarkMode(prefs: Prefs): Boolean = when (prefs.themeMode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
}

// ══════════════════════ Miuix 主题页（对应 ColorPaletteScreenMiuix）════════════════════

@Composable
private fun ThemePageMiuix(prefs: Prefs, onBack: () -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    var showScaleInput by remember { mutableStateOf(false) }
    val scrollBehavior = MiuixScrollBehavior(rememberMiuixTopAppBarState())
    val enableBlur = prefs.blurEnabled && Build.VERSION.SDK_INT >= 33
    val backdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    val dark = isDarkMode(prefs)
    val accent = MiuixTheme.colorScheme.primary
    // KSU 原版：明暗两张预览卡共用同一条蓝色渐变底，只靠面板/线条的淡色区分明暗。
    val previewGradient = remember { Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))) }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                backdrop = if (enableBlur) backdrop else null,
                progressiveBlur = true,
                expandable = true,
                title = stringResource(R.string.settings_theme),
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                        top.yukonga.miuix.kmp.basic.Icon(
                            modifier = Modifier.size(28.dp).graphicsLayer { if (rtl) scaleX = -1f },
                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                },
                // 右上角「回首页」：与其它二级页一致，深层入口一键回到四个平级页。
                actions = {
                    GlassIconButton(onClick = onHome) {
                        top.yukonga.miuix.kmp.basic.Icon(
                            imageVector = AppIcons.layout,
                            contentDescription = stringResource(R.string.nav_home),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        popupHost = {},
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                // 顶栏玻璃要采到页面内容：把这份 backdrop 挂到列表上（其它二级页同款）。
                .then(if (enableBlur) Modifier.layerBackdrop(backdrop) else Modifier)
                .scrollEndHaptic()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = inner,
        ) {
            // 明暗预览卡（KSU: ThemeModePreviews，2:1 横版、weight 均分）
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 12.dp)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MiuixThemePreview(
                        title = stringResource(R.string.theme_light),
                        dark = false, selected = !dark, prefs = prefs, accent = accent,
                        gradient = previewGradient,
                        onClick = { prefs.themeMode = "light" },
                        modifier = Modifier.weight(1f),
                    )
                    MiuixThemePreview(
                        title = stringResource(R.string.theme_dark),
                        dark = true, selected = dark, prefs = prefs, accent = accent,
                        gradient = previewGradient,
                        onClick = { prefs.themeMode = "dark" },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            // 主题设置卡
            item {
                top.yukonga.miuix.kmp.basic.Card(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                ) {
                    MSwitchPreference(
                        title = stringResource(R.string.theme_system),
                        checked = prefs.themeMode == "system",
                        startAction = { LeadingIcon(AppIcons.sun) },
                        onCheckedChange = { follow ->
                            prefs.themeMode = if (follow) "system" else if (dark) "dark" else "light"
                        }
                    )
                    MSwitchPreference(
                        title = stringResource(R.string.settings_wallpaper_color_title),
                        summary = stringResource(R.string.settings_wallpaper_color_summary),
                        checked = prefs.monet,
                        startAction = { LeadingIcon(AppIcons.palette) },
                        onCheckedChange = { prefs.monet = it }
                    )
                    AnimatedVisibility(visible = prefs.monet) {
                        Column {
                            val colorItems = listOf(stringResource(R.string.settings_accent_default)) +
                                listOf(
                                    R.string.color_red, R.string.color_pink, R.string.color_purple,
                                    R.string.color_deep_purple, R.string.color_indigo, R.string.color_blue,
                                    R.string.color_cyan, R.string.color_teal, R.string.color_green,
                                    R.string.color_yellow, R.string.color_amber, R.string.color_orange,
                                    R.string.color_brown, R.string.color_blue_grey, R.string.color_sakura,
                                ).map { stringResource(it) }
                            val colorValues = listOf(0) + KEY_COLOR_OPTIONS
                            MDropdownPreference(
                                title = stringResource(R.string.settings_accent_title),
                                items = colorItems,
                                selectedIndex = colorValues.indexOf(prefs.accentSeed).coerceAtLeast(0),
                                startAction = { LeadingIcon(AppIcons.palette) },
                                onSelectedIndexChange = { prefs.accentSeed = colorValues[it] }
                            )
                            MDropdownPreference(
                                title = stringResource(R.string.settings_palette_title),
                                items = paletteLabelStrings(),
                                selectedIndex = PALETTE_KEYS.indexOf(prefs.paletteStyle).coerceAtLeast(0),
                                startAction = { LeadingIcon(AppIcons.palette) },
                                onSelectedIndexChange = { prefs.paletteStyle = PALETTE_KEYS[it] }
                            )
                            MDropdownPreference(
                                title = stringResource(R.string.settings_color_spec_title),
                                items = listOf("2025", "2021"),
                                selectedIndex = if (prefs.colorSpec == "2021") 1 else 0,
                                startAction = { LeadingIcon(AppIcons.tune) },
                                onSelectedIndexChange = { prefs.colorSpec = if (it == 1) "2021" else "2025" }
                            )
                            MSwitchPreference(
                                title = stringResource(R.string.settings_amoled_title),
                                summary = stringResource(R.string.settings_amoled_summary),
                                checked = prefs.amoled,
                                startAction = { LeadingIcon(AppIcons.brightness) },
                                onCheckedChange = { prefs.amoled = it }
                            )
                        }
                    }
                }
            }
            // 界面组（KSU: settings_theme_group_interface）——我们有的：模糊、页面缩放
            item { MSmallTitle(stringResource(R.string.settings_theme_group_interface)) }
            item {
                top.yukonga.miuix.kmp.basic.Card(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                ) {
                    MSwitchPreference(
                        title = stringResource(R.string.settings_blur_title),
                        summary = stringResource(R.string.settings_blur_summary),
                        checked = prefs.blurEnabled,
                        startAction = { LeadingIcon(AppIcons.blinds) },
                        onCheckedChange = { prefs.blurEnabled = it }
                    )
                    // 对齐上游 KSU：整行 ArrowPreference 点击弹输入框，行下方滑块无极调节。
                    var sliderValue by remember(prefs.uiScale) { mutableStateOf(prefs.uiScale) }
                    MArrowPreference(
                        title = stringResource(R.string.settings_scale_title),
                        summary = stringResource(R.string.settings_scale_summary),
                        endActions = {
                            Text(
                                text = "${sliderValue.times(100).toInt()}%",
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            )
                        },
                        onClick = { showScaleInput = true },
                        holdDownState = showScaleInput,
                        startAction = { LeadingIcon(AppIcons.textScale) },
                        bottomAction = {
                            top.yukonga.miuix.kmp.basic.Slider(
                                value = sliderValue,
                                onValueChange = { sliderValue = it },
                                onValueChangeFinished = { prefs.uiScale = sliderValue },
                                valueRange = UI_SCALE_MIN..UI_SCALE_MAX,
                                showKeyPoints = true,
                                keyPoints = UI_SCALE_KEY_POINTS,
                            )
                        },
                    )
                }
            }
            // 导航组（KSU: settings_theme_group_navigation）——底栏样式、三种手势
            item { MSmallTitle(stringResource(R.string.settings_theme_group_navigation)) }
            item {
                top.yukonga.miuix.kmp.basic.Card(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                ) {
                    MDropdownPreference(
                        title = stringResource(R.string.settings_nav_style_title),
                        items = listOf(
                            stringResource(R.string.settings_nav_style_default),
                            stringResource(R.string.settings_nav_style_ios),
                        ),
                        selectedIndex = if (prefs.floatingBar) 1 else 0,
                        startAction = { LeadingIcon(AppIcons.layout) },
                        onSelectedIndexChange = { prefs.floatingBar = it == 1 }
                    )
                    MSwitchPreference(
                        title = stringResource(R.string.settings_enable_predictive_back),
                        summary = stringResource(R.string.settings_enable_predictive_back_summary),
                        checked = prefs.enablePredictiveBack,
                        enabled = Build.VERSION.SDK_INT >= 33,
                        startAction = { LeadingIcon(AppIcons.back) },
                        onCheckedChange = { prefs.enablePredictiveBack = it; applyPredictiveBack(context, it) }
                    )
                    MSwitchPreference(
                        title = stringResource(R.string.settings_enable_swipe_dismiss),
                        summary = stringResource(R.string.settings_enable_swipe_dismiss_summary),
                        checked = prefs.enableSwipeDismiss,
                        startAction = { LeadingIcon(AppIcons.back) },
                        onCheckedChange = { prefs.enableSwipeDismiss = it }
                    )
                    MDropdownPreference(
                        title = stringResource(R.string.settings_pager_gesture_mode),
                        items = listOf(
                            stringResource(R.string.settings_pager_gesture_native),
                            stringResource(R.string.settings_pager_gesture_cross_axis),
                        ),
                        selectedIndex = prefs.pagerInterceptionMode,
                        startAction = { LeadingIcon(AppIcons.layout) },
                        onSelectedIndexChange = { prefs.pagerInterceptionMode = it }
                    )
                }
            }
        }
        // 界面缩放：点击百分比可精确输入（对齐上游 KSU 的 ScaleDialog）
        InputDialog(
            show = showScaleInput,
            title = stringResource(R.string.settings_scale_title),
            initial = (prefs.uiScale * 100).roundToInt().toString(),
            label = stringResource(R.string.settings_scale_input_label),
            summary = "80% - 110%",
            onDismiss = { showScaleInput = false },
            onConfirm = { text ->
                val pct = text.trim().toIntOrNull()
                if (pct == null) false else {
                    prefs.uiScale = (pct.coerceIn(80, 110) / 100f)
                    true
                }
            }
        )
    }
}

/** KSU 的 Card + selectable + Canvas 主题预览（照搬 ColorPaletteScreenMiuix.kt）。 */
@Composable
private fun MiuixThemePreview(
    title: String, dark: Boolean, selected: Boolean, prefs: Prefs,
    accent: Color, gradient: Brush, onClick: () -> Unit, modifier: Modifier = Modifier,
) {
    val cs = MiuixTheme.colorScheme
    // 预览卡必须固定对应各自的明/暗，不能跟随当前全局主题——否则点浅色后
    // 深色卡也跟着变浅，反复点就「看不出区别」。用一份固定明暗的 ThemeController 取各自色板。
    val fixedColors = remember(dark) {
        top.yukonga.miuix.kmp.theme.ThemeController(
            if (dark) top.yukonga.miuix.kmp.theme.ColorSchemeMode.Dark
            else top.yukonga.miuix.kmp.theme.ColorSchemeMode.Light
        ).let { if (dark) it.darkColors else it.lightColors }
    }
    // KSU previewMonetColors：开启壁纸取色时用对应明暗的固定配色，否则 null 走固定渐变。
    val colors: PreviewColors? = if (prefs.monet) PreviewColors(
        background = if (dark && prefs.amoled) Color.Black else fixedColors.background,
        secondaryContainerVariant = fixedColors.secondaryContainerVariant,
        onSecondaryContainerVariant = fixedColors.onSecondaryContainerVariant,
        surfaceContainer = fixedColors.surfaceContainer,
        onSurfaceContainer = fixedColors.onSurfaceContainer,
    ) else null
    Column(
        modifier = modifier.selectable(
            selected = selected, interactionSource = null, indication = null,
            role = Role.RadioButton, onClick = onClick,
        ),
    ) {
        androidx.compose.material3.Card(
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            shape = RoundedCornerShape(26.dp),
        ) {
            // KSU 原版：constant 3dp squircle 边框——选中 accent / 未选中透明，
            // 与预览卡共用一条连续曲率轮廓，不会与内部图像重叠。
            MiuixIllustration(
                dark = dark, colors = colors,
                gradient = gradient,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .squircleBorder(3.dp, if (selected) accent else Color.Transparent, 26.dp)
                    .padding(6.dp),
            )
        }
        MiuixText(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = if (selected) accent else cs.onSurfaceSecondary,
            style = MiuixTheme.textStyles.body2,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

private data class PreviewColors(
    val background: Color,
    val secondaryContainerVariant: Color,
    val onSecondaryContainerVariant: Color,
    val surfaceContainer: Color,
    val onSurfaceContainer: Color,
)

/** 1:1 照搬 KSU ThemeModeIllustration：680 坐标系、两块面板 + 每块两条文字线。 */
@Composable
private fun MiuixIllustration(
    dark: Boolean, colors: PreviewColors?, gradient: Brush, modifier: Modifier,
) {
    val panelColor = if (dark) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.2f)
    val lineColor = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
    Canvas(modifier = modifier.squircleClip(20.dp)) {
        if (colors == null) drawRect(brush = gradient)
        else drawRect(color = colors.background)

        val illustrationWidth = size.width // 窄屏：KSU 的 wide=false 时 1f
        val start = (size.width - illustrationWidth) / 2f
        val unitX = illustrationWidth / 680f
        val unitY = size.height / 680f
        val cornerUnit = minOf(unitX, unitY)
        repeat(2) { panel ->
            val top = 148f + 208f * panel
            val containerColor = if (panel == 0) colors?.secondaryContainerVariant else colors?.surfaceContainer
            val contentColor = if (panel == 0) colors?.onSecondaryContainerVariant else colors?.onSurfaceContainer
            drawRoundRect(
                color = containerColor ?: panelColor,
                topLeft = Offset(start + 48f * unitX, top * unitY),
                size = Size(584f * unitX, 176f * unitY),
                cornerRadius = CornerRadius(44f * cornerUnit),
            )
            repeat(2) { line ->
                drawRoundRect(
                    color = contentColor ?: lineColor,
                    topLeft = Offset(start + 112f * unitX, (top + 52f + 48f * line) * unitY),
                    size = Size((if (line == 0) 460f else 312f) * unitX, 24f * unitY),
                    cornerRadius = CornerRadius(12f * cornerUnit),
                )
            }
        }
    }
}

// ══════════════════════ Material 主题页（对应 ColorPaletteScreenMaterial）════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePageMaterial(prefs: Prefs, onBack: () -> Unit, onHome: () -> Unit) {
    var showScaleInput by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val dark = isDarkMode(prefs)
    val amoled = prefs.amoled && dark
    val spec = if (prefs.colorSpec == "2021") ColorSpec.SpecVersion.SPEC_2021 else ColorSpec.SpecVersion.SPEC_2025

    androidx.compose.material3.Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            MaterialTopBar(
                title = stringResource(R.string.settings_theme),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                // 右上角「回首页」：与其它 MD3 二级页一致的标准 M3 按钮。
                actions = {
                    androidx.compose.material3.IconButton(onClick = onHome) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Filled.Home,
                            contentDescription = stringResource(R.string.nav_home),
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        // 预计算 16 个色板按钮的配色（KSU: swatches LaunchedEffect）
        var swatches by remember { mutableStateOf<Map<Int, ButtonPalette>>(emptyMap()) }
        val context = LocalContext.current
        val defaultSeed = remember(context, dark) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (if (dark) androidx.compose.material3.dynamicDarkColorScheme(context)
                else androidx.compose.material3.dynamicLightColorScheme(context)).primary
            } else {
                // API<31 没有 Monet 动态色，回退到项目 KSU 蓝作为色板种子。
                Color(0xFF8AADF4)
            }
        }
        LaunchedEffect(defaultSeed, dark, amoled, prefs.paletteStyle, spec) {
            swatches = withContext(Dispatchers.Default) {
                coroutineScope {
                    val seeds = listOf(0 to defaultSeed) + KEY_COLOR_OPTIONS.map { it to Color(it) }
                    seeds.map { (key, seed) ->
                        async { key to computeButtonPalette(seed, dark, amoled, prefs.paletteStyle, spec) }
                    }.awaitAll().toMap()
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).nestedScroll(scrollBehavior.nestedScrollConnection),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            item { MaterialPreviewCard() }
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item { ColorButton(swatches[0], prefs.accentSeed == 0) { prefs.accentSeed = 0 } }
                    items(KEY_COLOR_OPTIONS, key = { it }) { color ->
                        ColorButton(swatches[color], prefs.accentSeed == color) { prefs.accentSeed = color }
                    }
                }
            }
            // 4 段模式按钮：系统 / 浅色 / 深色 / 纯黑
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    val modes = listOf("system" to Icons.Filled.Brightness4, "light" to Icons.Filled.Brightness7,
                        "dark" to Icons.Filled.Brightness3, "amoled" to Icons.Filled.Brightness1)
                    modes.forEachIndexed { index, (key, icon) ->
                        val checked = if (key == "amoled") prefs.themeMode == "dark" && prefs.amoled
                        else prefs.themeMode == key && !(key == "dark" && prefs.amoled)
                        androidx.compose.material3.ToggleButton(
                            checked = checked,
                            onCheckedChange = { on ->
                                if (!on) return@ToggleButton
                                when (key) {
                                    "system" -> { prefs.themeMode = "system" }
                                    "light" -> { prefs.themeMode = "light" }
                                    "dark" -> { prefs.themeMode = "dark"; prefs.amoled = false }
                                    "amoled" -> { prefs.themeMode = "dark"; prefs.amoled = true }
                                }
                            },
                            modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                            shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                        ) { Icon(icon, null) }
                    }
                }
            }
            // 色彩风格 / 色彩规范
            item {
                SegmentedColumn(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    content = listOf(
                        {
                            SegmentedDropdownItem(
                                icon = AppIcons.palette,
                                title = stringResource(R.string.settings_palette_title),
                                items = paletteLabelStrings(),
                                selectedIndex = PALETTE_KEYS.indexOf(prefs.paletteStyle).coerceAtLeast(0),
                                onItemSelected = { prefs.paletteStyle = PALETTE_KEYS[it] },
                            )
                        },
                        {
                            SegmentedDropdownItem(
                                icon = AppIcons.tune,
                                title = stringResource(R.string.settings_color_spec_title),
                                items = listOf("2025", "2021"),
                                selectedIndex = if (prefs.colorSpec == "2021") 1 else 0,
                                onItemSelected = { prefs.colorSpec = if (it == 1) "2021" else "2025" },
                            )
                        },
                    ),
                )
            }
             // 导航：MD3 风格底栏固定为规范 ShortNavigationBar（无 iOS/OS4/模糊选项），
             // 只保留三种手势（KSU Material 主题页同组）
             item {
                 SegmentedColumn(
                     modifier = Modifier.padding(horizontal = 16.dp),
                     content = listOf(
                         {
                             SegmentedSwitchItem(
                                 icon = AppIcons.back,
                                 title = stringResource(R.string.settings_enable_predictive_back),
                                summary = stringResource(R.string.settings_enable_predictive_back_summary),
                                checked = prefs.enablePredictiveBack,
                                enabled = Build.VERSION.SDK_INT >= 33,
                                onCheckedChange = { prefs.enablePredictiveBack = it; applyPredictiveBack(context, it) },
                            )
                        },
                        {
                            SegmentedSwitchItem(
                                icon = AppIcons.back,
                                title = stringResource(R.string.settings_enable_swipe_dismiss),
                                summary = stringResource(R.string.settings_enable_swipe_dismiss_summary),
                                checked = prefs.enableSwipeDismiss,
                                onCheckedChange = { prefs.enableSwipeDismiss = it },
                            )
                        },
                        {
                            SegmentedDropdownItem(
                                icon = AppIcons.layout,
                                title = stringResource(R.string.settings_pager_gesture_mode),
                                items = listOf(
                                    stringResource(R.string.settings_pager_gesture_native),
                                    stringResource(R.string.settings_pager_gesture_cross_axis),
                                ),
                                selectedIndex = prefs.pagerInterceptionMode,
                                onItemSelected = { prefs.pagerInterceptionMode = it },
                            )
                        },
                     ),
                 )
             }
             // 页面缩放（KSU Material 主题页：手势之后、模块行数之前的 page scale 滑块）
             item {
                 MSliderPreference(
                     value = prefs.uiScale,
                     onValueChange = { v -> prefs.uiScale = v },
                     title = stringResource(R.string.settings_scale_title),
                     summary = stringResource(R.string.settings_scale_summary),
                     valueText = "${(prefs.uiScale * 100).roundToInt()}%",
                     onValueTextClick = { showScaleInput = true },
                     startAction = { LeadingIcon(AppIcons.textScale) },
                     valueRange = UI_SCALE_MIN..UI_SCALE_MAX,
                     steps = 0,
                     showKeyPoints = true,
                     keyPoints = UI_SCALE_KEY_POINTS,
                     modifier = Modifier.padding(horizontal = 16.dp),
                 )
             }
            item { Spacer(Modifier.height(16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) }
        }
        // 界面缩放：点击百分比可精确输入（对齐上游 KSU 的 ScaleDialog）
        InputDialog(
            show = showScaleInput,
            title = stringResource(R.string.settings_scale_title),
            initial = (prefs.uiScale * 100).roundToInt().toString(),
            label = stringResource(R.string.settings_scale_input_label),
            summary = "80% - 110%",
            onDismiss = { showScaleInput = false },
            onConfirm = { text ->
                val pct = text.trim().toIntOrNull()
                if (pct == null) false else {
                    prefs.uiScale = (pct.coerceIn(80, 110) / 100f)
                    true
                }
            }
        )
    }
}

/** KSU ThemePreviewCard：整机比例（0.4 宽 × 屏幕宽高比）的浅色外壳预览，含顶栏/内容卡/底栏。 */
@Composable
private fun MaterialPreviewCard() {
    val windowSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val screenRatio = if (windowSize.height > 0) windowSize.width.toFloat() / windowSize.height else 0.5f
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.4f).aspectRatio(screenRatio),
            color = c.surfaceContainer,
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, c.outlineVariant),
        ) {
            Column {
                // top bar
                Box(
                    Modifier.height(48.dp).fillMaxWidth().background(c.surfaceContainer),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        stringResource(R.string.app_name),
                        modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurface,
                    )
                }
                // content（按预览卡自身高度决定卡片数量）
                BoxWithConstraints(Modifier.weight(1f)) {
                    val showInfo = maxHeight >= 72.dp
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Card(
                            Modifier.fillMaxWidth().height(40.dp),
                            colors = CardDefaults.cardColors(containerColor = c.secondaryContainer),
                            shape = RoundedCornerShape(8.dp), content = {},
                        )
                        if (showInfo) Card(
                            Modifier.fillMaxWidth().weight(1f),
                            colors = CardDefaults.cardColors(containerColor = c.surfaceBright),
                            shape = RoundedCornerShape(8.dp), content = {},
                        )
                    }
                }
                // bottom bar：MD3 风格下真实底栏只有一种——MD3 规范的 ShortNavigationBar，
                // 固定画四个导航图标 + 文字（时间/显示/设置/关于），第一个高亮，不受底栏样式开关影响。
                val navIcons = listOf(
                    Icons.Filled.Home, Icons.Filled.ViewCarousel,
                    Icons.Filled.Settings, Icons.Filled.Info,
                )
                val navLabels = listOf(
                    stringResource(R.string.nav_time), stringResource(R.string.nav_display),
                    stringResource(R.string.nav_settings), stringResource(R.string.nav_about),
                )
                Box(
                    Modifier.fillMaxWidth().height(52.dp).background(c.surfaceContainer),
                ) {
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        navIcons.forEachIndexed { i, ic ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(ic, null, tint = if (i == 0) c.primary else c.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp))
                                Text(navLabels[i], style = MaterialTheme.typography.labelSmall,
                                    color = if (i == 0) c.primary else c.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class ButtonPalette(
    val surfaceContainer: Color, val primaryContainer: Color,
    val tertiaryContainer: Color, val primary: Color, val onPrimary: Color,
)

private fun computeButtonPalette(
    seed: Color, isDark: Boolean, amoled: Boolean, styleKey: String, spec: ColorSpec.SpecVersion,
): ButtonPalette {
    val s = listOf(Hct.fromInt(seed.toArgb()))
    val effective = if (spec == ColorSpec.SpecVersion.SPEC_2025 && styleKey !in setOf(
            "tonalSpot", "neutral", "vibrant", "expressive")) ColorSpec.SpecVersion.SPEC_2021 else spec
    val scheme: DynamicScheme = when (styleKey) {
        "neutral" -> SchemeNeutral(s, isDark, 0.0, effective)
        "vibrant" -> SchemeVibrant(s, isDark, 0.0, effective)
        "expressive" -> SchemeExpressive(s, isDark, 0.0, effective)
        "rainbow" -> SchemeRainbow(s, isDark, 0.0, effective)
        "fruitSalad" -> SchemeFruitSalad(s, isDark, 0.0, effective)
        "fidelity" -> SchemeFidelity(s, isDark, 0.0, effective)
        "content" -> SchemeContent(s, isDark, 0.0, effective)
        "monochrome" -> SchemeMonochrome(s, isDark, 0.0, effective)
        else -> SchemeTonalSpot(s, isDark, 0.0, effective)
    }
    return ButtonPalette(
        surfaceContainer = if (amoled) Color.Black else Color(scheme.surfaceContainer),
        primaryContainer = Color(scheme.primaryContainer),
        tertiaryContainer = Color(scheme.tertiaryContainer),
        primary = Color(scheme.primary),
        onPrimary = Color(scheme.onPrimary),
    )
}

/** KSU ColorButtonMaterial：72dp 圆角色板 + 双半圆 + 选中圆环与对勾。 */
@Composable
private fun ColorButton(palette: ButtonPalette?, isSelected: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val resolved = palette ?: if (isSelected) ButtonPalette(
        MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.onPrimary,
    ) else null
    val contentAlpha by animateFloatAsState(if (resolved != null) 1f else 0f, spring())
    val progress by animateFloatAsState(if (isSelected) 1f else 0f, spring())
    val showCheck by remember { derivedStateOf { progress > 0f } }
    Box(
        Modifier.size(72.dp).clip(RoundedCornerShape(20.dp))
            .background(resolved?.surfaceContainer ?: MaterialTheme.colorScheme.surfaceContainer)
            .clickable { haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val p = resolved ?: return@Canvas
            if (contentAlpha <= 0f) return@Canvas
            val arc = 48.dp.toPx()
            val off = Offset((size.width - arc) / 2, (size.height - arc) / 2)
            drawArc(p.primaryContainer, 180f, 180f, true, off, Size(arc, arc), alpha = contentAlpha)
            drawArc(p.tertiaryContainer, 0f, 180f, true, off, Size(arc, arc), alpha = contentAlpha)
            val scale = 1f + 0.1f * progress
            if (progress < 1f) {
                drawCircle(p.primary, 10.dp.toPx() * scale * (0.8f + 0.2f * (1f - progress)), alpha = (1f - progress) * contentAlpha)
            }
            if (progress > 0f) {
                drawCircle(p.primary, 27.dp.toPx() * scale, style = Stroke(2.dp.toPx() * scale), alpha = progress * contentAlpha)
                drawCircle(p.primary, 12.dp.toPx() * scale, alpha = progress * contentAlpha)
            }
        }
        if (resolved != null && showCheck) {
            Icon(Icons.Filled.Check, null, tint = resolved.onPrimary,
                modifier = Modifier.size(16.dp).graphicsLayer {
                    val s = (1f + 0.1f * progress) * (0.8f + 0.2f * progress)
                    scaleX = s; scaleY = s; alpha = progress * contentAlpha
                })
        }
    }
}
