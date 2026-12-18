package com.preciseclock.lh.ui.theme

// 照 tiann/KernelSU 的 Material 主题系统移植：materialkolor 动态色板 +
// MaterialExpressiveTheme + MotionScheme.expressive() + 色彩过渡动画。
// 之前用普通 MaterialTheme + 手写静态色板，观感与 KSU 差很多，根就在这里。

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowInsetsControllerCompat
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant

/** 与 KernelSU / miuix ThemePaletteStyle 完整对齐的 9 种色彩风格。 */
enum class KsuPaletteStyle {
    TonalSpot, Neutral, Vibrant, Expressive, Rainbow, FruitSalad, Fidelity, Content, Monochrome;

    companion object {
        fun fromKey(key: String): KsuPaletteStyle = when (key) {
            "vibrant" -> Vibrant
            "expressive" -> Expressive
            "neutral" -> Neutral
            "monochrome" -> Monochrome
            "rainbow" -> Rainbow
            "fruitSalad" -> FruitSalad
            "fidelity" -> Fidelity
            "content" -> Content
            else -> TonalSpot
        }
    }

    val supportsSpec2025: Boolean
        get() = this == TonalSpot || this == Neutral || this == Vibrant || this == Expressive
}

private fun ColorSpec.SpecVersion.effectiveFor(style: KsuPaletteStyle): ColorSpec.SpecVersion =
    if (this == ColorSpec.SpecVersion.SPEC_2025 && !style.supportsSpec2025)
        ColorSpec.SpecVersion.SPEC_2021
    else this

private fun createDynamicScheme(
    seedColor: Color,
    isDark: Boolean,
    style: KsuPaletteStyle,
    spec: ColorSpec.SpecVersion,
): DynamicScheme {
    return when (style) {
        KsuPaletteStyle.Neutral -> SchemeNeutral(seedArgb(seedColor), isDark, 0.0, spec)
        KsuPaletteStyle.TonalSpot -> SchemeTonalSpot(seedArgb(seedColor), isDark, 0.0, spec)
        KsuPaletteStyle.Vibrant -> SchemeVibrant(seedArgb(seedColor), isDark, 0.0, spec)
        KsuPaletteStyle.Expressive -> SchemeExpressive(seedArgb(seedColor), isDark, 0.0, spec)
        KsuPaletteStyle.Rainbow -> SchemeRainbow(seedArgb(seedColor), isDark, 0.0, spec)
        KsuPaletteStyle.FruitSalad -> SchemeFruitSalad(seedArgb(seedColor), isDark, 0.0, spec)
        KsuPaletteStyle.Fidelity -> SchemeFidelity(seedArgb(seedColor), isDark, 0.0, spec)
        KsuPaletteStyle.Content -> SchemeContent(seedArgb(seedColor), isDark, 0.0, spec)
        KsuPaletteStyle.Monochrome -> SchemeMonochrome(seedArgb(seedColor), isDark, 0.0, spec)
    }
}

private fun seedArgb(c: Color) = listOf(Hct.fromInt(c.toArgb()))

private fun ColorScheme.amoledBackground(amoled: Boolean): ColorScheme =
    if (!amoled) this else copy(
        background = Color.Black, onBackground = Color.White,
        surface = Color.Black, onSurface = Color.White,
        surfaceDim = Color.Black, surfaceBright = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color.Black,
        surfaceContainer = Color.Black, surfaceContainerHigh = Color.Black,
        surfaceContainerHighest = Color.Black,
    )

/** 按 KSU 的方式构建完整 M3 色板（所有槽位取自 materialkolor 的 DynamicScheme）。 */
private fun buildKsuColorScheme(
    seedColor: Color,
    isDark: Boolean,
    isAmoled: Boolean,
    style: KsuPaletteStyle,
    spec: ColorSpec.SpecVersion,
): ColorScheme {
    val s = createDynamicScheme(seedColor, isDark, style, spec.effectiveFor(style))
    fun c(argb: Int) = Color(argb)
    return ColorScheme(
        primary = c(s.primary), onPrimary = c(s.onPrimary),
        primaryContainer = c(s.primaryContainer), onPrimaryContainer = c(s.onPrimaryContainer),
        inversePrimary = c(s.inversePrimary),
        secondary = c(s.secondary), onSecondary = c(s.onSecondary),
        secondaryContainer = c(s.secondaryContainer), onSecondaryContainer = c(s.onSecondaryContainer),
        tertiary = c(s.tertiary), onTertiary = c(s.onTertiary),
        tertiaryContainer = c(s.tertiaryContainer), onTertiaryContainer = c(s.onTertiaryContainer),
        background = c(s.background), onBackground = c(s.onBackground),
        surface = c(s.surface), onSurface = c(s.onSurface),
        surfaceVariant = c(s.surfaceVariant), onSurfaceVariant = c(s.onSurfaceVariant),
        surfaceTint = c(s.surfaceTint),
        inverseSurface = c(s.inverseSurface), inverseOnSurface = c(s.inverseOnSurface),
        error = c(s.error), onError = c(s.onError),
        errorContainer = c(s.errorContainer), onErrorContainer = c(s.onErrorContainer),
        outline = c(s.outline), outlineVariant = c(s.outlineVariant), scrim = c(s.scrim),
        surfaceBright = c(s.surfaceBright), surfaceDim = c(s.surfaceDim),
        surfaceContainer = c(s.surfaceContainer), surfaceContainerHigh = c(s.surfaceContainerHigh),
        surfaceContainerHighest = c(s.surfaceContainerHighest),
        surfaceContainerLow = c(s.surfaceContainerLow), surfaceContainerLowest = c(s.surfaceContainerLowest),
        primaryFixed = c(s.primaryFixed), primaryFixedDim = c(s.primaryFixedDim),
        onPrimaryFixed = c(s.onPrimaryFixed), onPrimaryFixedVariant = c(s.onPrimaryFixedVariant),
        secondaryFixed = c(s.secondaryFixed), secondaryFixedDim = c(s.secondaryFixedDim),
        onSecondaryFixed = c(s.onSecondaryFixed), onSecondaryFixedVariant = c(s.onSecondaryFixedVariant),
        tertiaryFixed = c(s.tertiaryFixed), tertiaryFixedDim = c(s.tertiaryFixedDim),
        onTertiaryFixed = c(s.onTertiaryFixed), onTertiaryFixedVariant = c(s.onTertiaryFixedVariant),
    ).amoledBackground(isAmoled)
}

@Composable
private fun ColorScheme.animateAsState(): ColorScheme {
    @Composable
    fun ac(color: Color) = animateColorAsState(color, spring(), label = "ksu_theme_color").value
    return ColorScheme(
        primary = ac(primary), onPrimary = ac(onPrimary),
        primaryContainer = ac(primaryContainer), onPrimaryContainer = ac(onPrimaryContainer),
        inversePrimary = ac(inversePrimary),
        secondary = ac(secondary), onSecondary = ac(onSecondary),
        secondaryContainer = ac(secondaryContainer), onSecondaryContainer = ac(onSecondaryContainer),
        tertiary = ac(tertiary), onTertiary = ac(onTertiary),
        tertiaryContainer = ac(tertiaryContainer), onTertiaryContainer = ac(onTertiaryContainer),
        background = ac(background), onBackground = ac(onBackground),
        surface = ac(surface), onSurface = ac(onSurface),
        surfaceVariant = ac(surfaceVariant), onSurfaceVariant = ac(onSurfaceVariant),
        surfaceTint = ac(surfaceTint), inverseSurface = ac(inverseSurface), inverseOnSurface = ac(inverseOnSurface),
        error = ac(error), onError = ac(onError), errorContainer = ac(errorContainer), onErrorContainer = ac(onErrorContainer),
        outline = ac(outline), outlineVariant = ac(outlineVariant), scrim = ac(scrim),
        surfaceBright = ac(surfaceBright), surfaceDim = ac(surfaceDim),
        surfaceContainer = ac(surfaceContainer), surfaceContainerHigh = ac(surfaceContainerHigh),
        surfaceContainerHighest = ac(surfaceContainerHighest), surfaceContainerLow = ac(surfaceContainerLow),
        surfaceContainerLowest = ac(surfaceContainerLowest),
        primaryFixed = ac(primaryFixed), primaryFixedDim = ac(primaryFixedDim),
        onPrimaryFixed = ac(onPrimaryFixed), onPrimaryFixedVariant = ac(onPrimaryFixedVariant),
        secondaryFixed = ac(secondaryFixed), secondaryFixedDim = ac(secondaryFixedDim),
        onSecondaryFixed = ac(onSecondaryFixed), onSecondaryFixedVariant = ac(onSecondaryFixedVariant),
        tertiaryFixed = ac(tertiaryFixed), tertiaryFixedDim = ac(tertiaryFixedDim),
        onTertiaryFixed = ac(onTertiaryFixed), onTertiaryFixedVariant = ac(onTertiaryFixedVariant),
    )
}

/**
 * KSU 风格 Material 主题包装。
 * @param seed 0 表示跟随壁纸动态色；非 0 为用户选的强调色
 */
@Composable
fun KsuMaterialTheme(
    dark: Boolean,
    amoled: Boolean,
    seed: Int,
    paletteKey: String,
    spec2025: Boolean,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isDark = dark
    val dynamicColor = seed == 0
    val seedColor = remember(context, seed, isDark) {
        if (dynamicColor && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val base = if (isDark)
                androidx.compose.material3.dynamicDarkColorScheme(context).primary
            else androidx.compose.material3.dynamicLightColorScheme(context).primary
            base
        } else if (dynamicColor) {
            // Android 12 以下没有壁纸取色，用 KSU 的默认蓝
            Color(0xFF8AADF4)
        } else Color(seed)
    }
    val scheme = remember(seedColor, isDark, amoled, paletteKey, spec2025) {
        buildKsuColorScheme(
            seedColor = seedColor,
            isDark = isDark,
            isAmoled = amoled,
            style = KsuPaletteStyle.fromKey(paletteKey),
            spec = if (spec2025) ColorSpec.SpecVersion.SPEC_2025 else ColorSpec.SpecVersion.SPEC_2021,
        )
    }
    LaunchedEffect(isDark) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
    MaterialExpressiveTheme(
        colorScheme = scheme.animateAsState(),
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}
