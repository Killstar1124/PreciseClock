package com.eta.preciseclock.ui

// 悬浮窗的「外观与样式」二级页：样式、字号、字体、背景色、文字色集中在一处。
// 之前这些散在「展示方式」「字体」「颜色」三个组里，改一个样式要来回翻两屏。

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.OverlayController
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference

internal val BG_PRESETS = listOf(
    Color(0xCC1F1F1F),
    Color(0xCC000000),
    Color(0xE6FFFFFF),
    Color(0xCC3B7DF5),
    Color(0xCC32D74B)
)

internal val FG_PRESETS = listOf(
    Color(0xFFFFFFFF),
    Color(0xFF000000),
    Color(0xFF3B7DF5),
    Color(0xFFFF9F0A),
    Color(0xFF32D74B)
)

private val STYLE_KEYS = listOf("pill", "glass", "dot")

@Composable
fun OverlayAppearancePage(
    prefs: Prefs,
    fontMessage: FontResult? = null,
    onPickFont: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    var showFontSheet by remember { mutableStateOf(false) }
    var fontSheetMessage by remember { mutableStateOf<FontResult?>(null) }
    val tStyle = stringResource(R.string.group_style)
    val tFont = stringResource(R.string.group_font)
    val styleLabels = listOf(
        stringResource(R.string.overlay_style_pill),
        stringResource(R.string.overlay_style_glass),
        stringResource(R.string.overlay_style_dot)
    )
    val bgLabels = listOf(
        stringResource(R.string.color_dark_gray),
        stringResource(R.string.color_black),
        stringResource(R.string.color_white),
        stringResource(R.string.color_blue),
        stringResource(R.string.color_green)
    )
    val fgLabels = listOf(
        stringResource(R.string.color_white),
        stringResource(R.string.color_black),
        stringResource(R.string.color_blue),
        stringResource(R.string.color_orange),
        stringResource(R.string.color_green)
    )
    val fontLabelsAll = listOf(
        stringResource(R.string.font_system),
        stringResource(R.string.font_sans),
        stringResource(R.string.font_serif),
        stringResource(R.string.font_mono),
        stringResource(R.string.font_custom)
    )
    val weightLabels = listOf(
        stringResource(R.string.weight_normal),
        stringResource(R.string.weight_medium),
        stringResource(R.string.weight_bold)
    )

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle(tStyle)
        groupCard {
            OverlayDropdownPreference(
                title = stringResource(R.string.appearance_style_title),
                summary = when (prefs.overlayStyle) {
                    "pill" -> stringResource(R.string.appearance_style_pill_summary)
                    "dot" -> stringResource(R.string.appearance_style_dot_summary)
                    else -> stringResource(R.string.appearance_style_glass_summary)
                },
                startAction = { LeadingIcon(AppIcons.layout) },
                items = styleLabels,
                selectedIndex = when (prefs.overlayStyle) {
                    "pill" -> 0
                    "dot" -> 2
                    else -> 1
                },
                onSelectedIndexChange = { i ->
                    prefs.overlayStyle = STYLE_KEYS[i]
                    if (prefs.overlayOn) OverlayController.apply(ctx)
                }
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.appearance_bg_title),
                summary = stringResource(R.string.appearance_bg_summary),
                startAction = { LeadingIcon(AppIcons.paintBucket) },
                items = bgLabels,
                selectedIndex = BG_PRESETS.indexOfFirst { it.toArgb() == prefs.bgColor }
                    .coerceAtLeast(0),
                onSelectedIndexChange = {
                    prefs.bgColor = BG_PRESETS[it].toArgb()
                    if (prefs.overlayOn) OverlayController.apply(ctx)
                }
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.appearance_fg_title),
                summary = stringResource(R.string.appearance_fg_summary),
                startAction = { LeadingIcon(AppIcons.type) },
                items = fgLabels,
                selectedIndex = FG_PRESETS.indexOfFirst { it.toArgb() == prefs.textColor }
                    .coerceAtLeast(0),
                onSelectedIndexChange = {
                    prefs.textColor = FG_PRESETS[it].toArgb()
                    if (prefs.overlayOn) OverlayController.apply(ctx)
                }
            )
        }

        groupTitle(tFont)
        groupCard {
            SliderPreference(
                value = prefs.fontSize.toFloat(),
                onValueChange = { prefs.fontSize = it.toInt() },
                title = stringResource(R.string.appearance_size_title),
                summary = stringResource(R.string.appearance_size_summary),
                valueText = "${prefs.fontSize}sp",
                startAction = { LeadingIcon(AppIcons.textScale) },
                valueRange = 12f..40f,
                steps = 27
            )
            val fontIds = if (prefs.customFontFile.isNotBlank()) CLOCK_FONT_IDS else CLOCK_FONT_IDS.take(4)
            val fontLabels = if (prefs.customFontFile.isNotBlank()) fontLabelsAll else fontLabelsAll.take(4)
            OverlayDropdownPreference(
                title = stringResource(R.string.appearance_font_title),
                summary = if (prefs.clockFont == "custom" && prefs.customFontFile.isNotBlank()) {
                    stringResource(R.string.appearance_font_custom, prefs.customFontFile.removePrefix("clock_custom_"))
                } else stringResource(R.string.appearance_font_sync),
                startAction = { LeadingIcon(AppIcons.type) },
                items = fontLabels,
                selectedIndex = fontIds.indexOf(prefs.clockFont).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.clockFont = fontIds.getOrElse(it) { "system" } }
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.appearance_weight_title),
                summary = stringResource(R.string.appearance_weight_summary),
                startAction = { LeadingIcon(AppIcons.bold) },
                items = weightLabels,
                selectedIndex = CLOCK_WEIGHT_IDS.indexOf(prefs.clockWeight).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.clockWeight = CLOCK_WEIGHT_IDS.getOrElse(it) { "normal" } }
            )
            ArrowPreference(
                title = stringResource(R.string.appearance_import_title),
                summary = if (prefs.customFontFile.isBlank()) stringResource(R.string.appearance_import_blank)
                else stringResource(R.string.appearance_import_done, prefs.customFontFile.removePrefix("clock_custom_")),
                startAction = { LeadingIcon(AppIcons.fileDown) },
                onClick = { showFontSheet = true }
            )
        }
    }

    FontImportDialog(
        show = showFontSheet,
        prefs = prefs,
        message = fontSheetMessage ?: fontMessage,
        onBrowse = onPickFont,
        onImported = {
            showFontSheet = false
            fontSheetMessage = null
        },
        onDismiss = {
            showFontSheet = false
            fontSheetMessage = null
        }
    )
}
