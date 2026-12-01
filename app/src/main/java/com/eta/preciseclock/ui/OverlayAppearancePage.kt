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
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.OverlayController
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference

internal val BG_PRESETS = listOf(
    "深灰" to Color(0xCC1F1F1F),
    "纯黑" to Color(0xCC000000),
    "白色" to Color(0xE6FFFFFF),
    "蓝色" to Color(0xCC3B7DF5),
    "绿色" to Color(0xCC32D74B)
)

internal val FG_PRESETS = listOf(
    "白色" to Color(0xFFFFFFFF),
    "黑色" to Color(0xFF000000),
    "蓝色" to Color(0xFF3B7DF5),
    "橙色" to Color(0xFFFF9F0A),
    "绿色" to Color(0xFF32D74B)
)

@Composable
fun OverlayAppearancePage(
    prefs: Prefs,
    fontMessage: String = "",
    onPickFont: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    var showFontSheet by remember { mutableStateOf(false) }
    var fontSheetMessage by remember { mutableStateOf("") }

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle("样式")
        groupCard {
            OverlayDropdownPreference(
                title = "悬浮窗样式",
                summary = when (prefs.overlayStyle) {
                    "pill" -> "透明穿透胶囊：不挡点击，只有时间和一圈淡边"
                    "dot" -> "点阵数字：5×7 点阵，毫秒单独缩排"
                    else -> "深色玻璃胶囊：白字胶囊，可拖动"
                },
                startAction = { LeadingIcon(AppIcons.layout) },
                items = listOf("透明穿透胶囊", "深色玻璃胶囊", "点阵数字"),
                selectedIndex = when (prefs.overlayStyle) {
                    "pill" -> 0
                    "dot" -> 2
                    else -> 1
                },
                onSelectedIndexChange = { i ->
                    prefs.overlayStyle = listOf("pill", "glass", "dot")[i]
                    if (prefs.overlayOn) OverlayController.apply(ctx)
                }
            )
            OverlayDropdownPreference(
                title = "背景颜色",
                summary = "三种样式共用：胶囊底色与透明度",
                startAction = { LeadingIcon(AppIcons.paintBucket) },
                items = BG_PRESETS.map { it.first },
                selectedIndex = BG_PRESETS.indexOfFirst { it.second.toArgb() == prefs.bgColor }
                    .coerceAtLeast(0),
                onSelectedIndexChange = {
                    prefs.bgColor = BG_PRESETS[it].second.toArgb()
                    if (prefs.overlayOn) OverlayController.apply(ctx)
                }
            )
            OverlayDropdownPreference(
                title = "文字颜色",
                summary = "时间文字与点阵点的颜色",
                startAction = { LeadingIcon(AppIcons.type) },
                items = FG_PRESETS.map { it.first },
                selectedIndex = FG_PRESETS.indexOfFirst { it.second.toArgb() == prefs.textColor }
                    .coerceAtLeast(0),
                onSelectedIndexChange = {
                    prefs.textColor = FG_PRESETS[it].second.toArgb()
                    if (prefs.overlayOn) OverlayController.apply(ctx)
                }
            )
        }

        groupTitle("字体")
        groupCard {
            SliderPreference(
                value = prefs.fontSize.toFloat(),
                onValueChange = { prefs.fontSize = it.toInt() },
                title = "文字大小",
                summary = "只影响悬浮窗，超级岛的排版由系统决定",
                valueText = "${prefs.fontSize}sp",
                startAction = { LeadingIcon(AppIcons.textScale) },
                valueRange = 12f..40f,
                steps = 27
            )
            val fontIds = if (prefs.customFontFile.isNotBlank()) CLOCK_FONT_IDS else CLOCK_FONT_IDS.take(4)
            val fontLabels = if (prefs.customFontFile.isNotBlank()) CLOCK_FONT_LABELS else CLOCK_FONT_LABELS.take(4)
            OverlayDropdownPreference(
                title = "字体类型",
                summary = if (prefs.clockFont == "custom" && prefs.customFontFile.isNotBlank()) {
                    "当前自定义字体：${prefs.customFontFile.removePrefix("clock_custom_")}"
                } else "与首页时钟同步：系统默认、无衬线、衬线或等宽",
                startAction = { LeadingIcon(AppIcons.type) },
                items = fontLabels,
                selectedIndex = fontIds.indexOf(prefs.clockFont).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.clockFont = fontIds.getOrElse(it) { "system" } }
            )
            OverlayDropdownPreference(
                title = "字体粗细",
                summary = "与首页时钟同步",
                startAction = { LeadingIcon(AppIcons.bold) },
                items = CLOCK_WEIGHT_LABELS,
                selectedIndex = CLOCK_WEIGHT_IDS.indexOf(prefs.clockWeight).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.clockWeight = CLOCK_WEIGHT_IDS.getOrElse(it) { "normal" } }
            )
            ArrowPreference(
                title = "导入字体",
                summary = if (prefs.customFontFile.isBlank()) "粘贴字体路径或选择 TTF/OTF 文件"
                else "已导入：${prefs.customFontFile.removePrefix("clock_custom_")} · 点击更换",
                startAction = { LeadingIcon(AppIcons.fileDown) },
                onClick = { showFontSheet = true }
            )
        }
    }

    FontImportDialog(
        show = showFontSheet,
        prefs = prefs,
        message = fontSheetMessage.ifBlank { fontMessage },
        onBrowse = onPickFont,
        onImported = {
            fontSheetMessage = "字体已导入"
            showFontSheet = false
        },
        onDismiss = {
            showFontSheet = false
            fontSheetMessage = ""
        }
    )
}
