package com.preciseclock.lh.ui

// 统一外观入口：页面不再各自直接读 MiuixTheme，而是按当前界面风格取值。
// Material 风格读 M3 色板 / 字体，Miuix 风格读 Miuix 色板 / 字体，
// 避免同一套页面在 Material 模式下仍混入 Miuix 的配色与字号。

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 页面通用配色：只暴露业务页面实际用到的字段，两种风格的取值在此归一。 */
data class AppColors(
    val surface: Color,
    val onSurface: Color,
    val onSurfaceVariantSummary: Color,
    val onSurfaceVariantActions: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val error: Color,
    val surfaceContainer: Color,
    val outline: Color,
)

/** 页面通用字体：Miuix 的字号体系与 M3 一一对应，按风格取对应样式。 */
data class AppTextStyles(
    val title1: TextStyle,
    val title3: TextStyle,
    val title4: TextStyle,
    val body1: TextStyle,
    val body2: TextStyle,
    val footnote1: TextStyle,
    val footnote2: TextStyle,
    val subtitle: TextStyle,
)

/** 按当前界面风格取配色。直接读取当前 CompositionLocal，确保 Mount/壁纸切换后立即刷新。 */
@Composable
fun appColors(): AppColors {
    val material = LocalUiStyle.current == "material"
    val md = MaterialTheme.colorScheme
    val mx = MiuixTheme.colorScheme
    return buildColors(material, md, mx)
}

private fun buildColors(
    material: Boolean,
    md: androidx.compose.material3.ColorScheme,
    mx: top.yukonga.miuix.kmp.theme.Colors,
): AppColors {
    return if (material) {
        val cs = md
        AppColors(
            surface = cs.surface,
            onSurface = cs.onSurface,
            // M3 没有 Miuix 的 Summary/Actions 分级，统一落到 onSurfaceVariant
            onSurfaceVariantSummary = cs.onSurfaceVariant,
            onSurfaceVariantActions = cs.onSurfaceVariant,
            primary = cs.primary,
            onPrimary = cs.onPrimary,
            primaryContainer = cs.primaryContainer,
            onPrimaryContainer = cs.onPrimaryContainer,
            error = cs.error,
            surfaceContainer = cs.surfaceContainer,
            outline = cs.outline,
        )
    } else {
        val cs = mx
        AppColors(
            surface = cs.surface,
            onSurface = cs.onSurface,
            onSurfaceVariantSummary = cs.onSurfaceVariantSummary,
            onSurfaceVariantActions = cs.onSurfaceVariantActions,
            primary = cs.primary,
            onPrimary = cs.onPrimary,
            // Miuix 无 Material 的 primaryContainer 语义，用 primary 的低透明度派生容器色。
            primaryContainer = cs.primary.copy(alpha = 0.16f),
            onPrimaryContainer = cs.primary,
            error = cs.error,
            surfaceContainer = cs.surfaceContainer,
            outline = cs.outline,
        )
    }
}

/** 按当前界面风格取字体；同样复用实例。 */
@Composable
fun appTextStyles(): AppTextStyles {
    val material = LocalUiStyle.current == "material"
    val md = MaterialTheme.typography
    val mx = MiuixTheme.textStyles
    return remember(material, md, mx) { buildTextStyles(material, md, mx) }
}

private fun buildTextStyles(
    material: Boolean,
    md: androidx.compose.material3.Typography,
    mx: top.yukonga.miuix.kmp.theme.TextStyles,
): AppTextStyles {
    return if (material) {
        val t = md
        AppTextStyles(
            title1 = t.headlineMedium,
            title3 = t.titleMedium,
            title4 = t.titleSmall,
            body1 = t.bodyLarge,
            body2 = t.bodyMedium,
            footnote1 = t.bodySmall,
            footnote2 = t.labelSmall,
            subtitle = t.bodyMedium,
        )
    } else {
        val t = mx
        AppTextStyles(
            title1 = t.title1,
            title3 = t.title3,
            title4 = t.title4,
            body1 = t.body1,
            body2 = t.body2,
            footnote1 = t.footnote1,
            footnote2 = t.footnote2,
            subtitle = t.subtitle,
        )
    }
}
