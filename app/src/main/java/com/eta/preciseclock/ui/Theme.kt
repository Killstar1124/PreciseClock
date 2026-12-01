package com.eta.preciseclock.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * 直接使用 MiuiX 自带的配色与文字样式，不自定义颜色/字号。
 * MiuiX 的默认主色就是 #3482FF，与 HyperOS 一致。
 *
 * @param mode system / light / dark
 * @param monet 是否用壁纸取色
 * @param uiScale 界面缩放，1.0 为跟随系统；用于修正高 dpi 屏上偏大的观感
 */
@Composable
fun AppTheme(
    mode: String,
    monet: Boolean = false,
    uiScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val schemeMode = when {
        monet && mode == "light" -> ColorSchemeMode.MonetLight
        monet && mode == "dark" -> ColorSchemeMode.MonetDark
        monet -> ColorSchemeMode.MonetSystem
        mode == "light" -> ColorSchemeMode.Light
        mode == "dark" -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.System
    }
    val controller = remember(schemeMode) { ThemeController(schemeMode) }

    // 只缩放密度，不动 fontScale：dp 与 sp 一起等比缩小，文字依然清晰
    val base = LocalDensity.current
    val scaled = remember(base, uiScale) {
        Density(density = base.density * uiScale, fontScale = base.fontScale)
    }

    MiuixTheme(controller = controller) {
        CompositionLocalProvider(LocalDensity provides scaled, content = content)
    }
}
