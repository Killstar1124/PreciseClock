package com.preciseclock.lh.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/** 当前界面风格，外壳与各共享组件据此切换外观。 */
val LocalUiStyle = staticCompositionLocalOf { "miuix" }

// ── KSU（KernelSU Next）主题色：Catppuccin 配色 ──
private val Primary = Color(0xFF8AADF4)        // Catppuccin Blue
private val PrimaryLight = Color(0xFFB7BDF8)   // Lavender
private val SecondaryLight = Color(0xFFA6DA95) // Green
private val PrimaryDark = Color(0xFF7DC4E4)    // Sky
private val SecondaryDark = Color(0xFFF5BDE6)  // Pink
private val AmoledBlack = Color(0xFF000000)
private val DarkGrey = Color(0xFF363A4F)

private val KsuDarkScheme = darkColorScheme(
    primary = Primary,
    secondary = PrimaryDark,
    tertiary = SecondaryDark,
)
private val KsuLightScheme = lightColorScheme(
    primary = Primary,
    secondary = PrimaryLight,
    tertiary = SecondaryLight,
)

/** KSU 的 Color.blend：按比例混合两色，用于把表面色压向纯黑。 */
private fun Color.blend(other: Color, ratio: Float): Color {
    val inv = 1f - ratio
    return Color(
        red = red * inv + other.red * ratio,
        green = green * inv + other.green * ratio,
        blue = blue * inv + other.blue * ratio,
        alpha = alpha,
    )
}

/**
 * 按 KSU 的规则生成 Material 3 色板：
 * AMOLED + 深色 + 动态色 → 动态色板把 background/surface 系列 blend 到纯黑；
 * 动态色 → 系统壁纸色；AMOLED + 深色 → 静态色板 blend 到纯黑；否则静态明暗色板。
 */
private fun ksuColorScheme(
    ctx: android.content.Context,
    dark: Boolean,
    monet: Boolean,
    amoled: Boolean,
): ColorScheme {
    val dynamicOk = monet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return when {
        amoled && dark && dynamicOk -> {
            val d = dynamicDarkColorScheme(ctx)
            d.copy(
                background = AmoledBlack,
                surface = AmoledBlack,
                surfaceVariant = d.surfaceVariant.blend(AmoledBlack, 0.6f),
                surfaceContainer = d.surfaceContainer.blend(AmoledBlack, 0.6f),
                surfaceContainerLow = d.surfaceContainerLow.blend(AmoledBlack, 0.6f),
                surfaceContainerLowest = d.surfaceContainerLowest.blend(AmoledBlack, 0.6f),
                surfaceContainerHigh = d.surfaceContainerHigh.blend(AmoledBlack, 0.6f),
                surfaceContainerHighest = d.surfaceContainerHighest.blend(AmoledBlack, 0.6f),
            )
        }
        dynamicOk -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        amoled && dark -> KsuDarkScheme.copy(
            background = AmoledBlack,
            surface = AmoledBlack,
            surfaceVariant = DarkGrey.blend(AmoledBlack, 0.8f),
            surfaceContainer = DarkGrey.blend(AmoledBlack, 0.8f),
            surfaceContainerLow = DarkGrey.blend(AmoledBlack, 0.8f),
            surfaceContainerLowest = DarkGrey.blend(AmoledBlack, 0.8f),
            surfaceContainerHigh = DarkGrey.blend(AmoledBlack, 0.8f),
            surfaceContainerHighest = DarkGrey.blend(AmoledBlack, 0.8f),
        )
        dark -> KsuDarkScheme
        else -> KsuLightScheme
    }
}

/**
 * 统一主题入口。
 *
 * - uiStyle = miuix：原 MiuiX 主题（HyperOS 风格）；
 * - uiStyle = material：外层 MaterialTheme 用 KSU 同款配色（Catppuccin / Monet / AMOLED），
 *   内层仍提供 MiuixTheme，让业务页面组件共用；壳层（顶栏/底栏）走 Material。
 */
@Composable
fun AppTheme(
    mode: String,
    monet: Boolean = false,
    uiScale: Float = 1f,
    uiStyle: String = "miuix",
    amoled: Boolean = false,
    accentSeed: Int = 0,
    colorSpec: String = "2025",
    paletteStyle: String = "tonalSpot",
    content: @Composable () -> Unit
) {
    val ctx = LocalContext.current
    val material = uiStyle == "material"
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }

    // Miuix 配色：Monet 时跟随壁纸，否则按明暗。AMOLED 只在 Material 风格生效（Miuix 无对应开关）。
    val schemeMode = when {
        monet && mode == "light" -> ColorSchemeMode.MonetLight
        monet && mode == "dark" -> ColorSchemeMode.MonetDark
        monet -> ColorSchemeMode.MonetSystem
        mode == "light" -> ColorSchemeMode.Light
        mode == "dark" -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.System
    }
    // KSU 的 Monet 高级配色：打开壁纸取色后，可用强调色 / 色彩主题（标准）/ 色彩风格
    // 三个参数定制生成的配色；这些通过 Miuix ThemeController 传入。
    val spec = if (colorSpec == "2021")
        top.yukonga.miuix.kmp.theme.ThemeColorSpec.Spec2021
    else top.yukonga.miuix.kmp.theme.ThemeColorSpec.Spec2025
    val palette = when (paletteStyle) {
        "vibrant" -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.Vibrant
        "expressive" -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.Expressive
        "neutral" -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.Neutral
        "monochrome" -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.Monochrome
        "rainbow" -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.Rainbow
        "fruitSalad" -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.FruitSalad
        "fidelity" -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.Fidelity
        "content" -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.Content
        else -> top.yukonga.miuix.kmp.theme.ThemePaletteStyle.TonalSpot
    }
    val customize = monet && (accentSeed != 0 || colorSpec != "2025" || paletteStyle != "tonalSpot")
    val controller = remember(schemeMode, accentSeed, colorSpec, paletteStyle, monet) {
        if (customize) {
            val base = ThemeController(schemeMode)
            ThemeController(
                schemeMode,
                base.lightColors,
                base.darkColors,
                if (accentSeed != 0) Color(accentSeed) else base.keyColor,
                spec,
                palette,
                null,
            )
        } else ThemeController(schemeMode)
    }

    val md3Colors: ColorScheme = remember(
        monet, dark, amoled, accentSeed, colorSpec, paletteStyle
    ) {
        val scheme = ksuColorScheme(ctx, dark, monet, amoled)
        if (monet && accentSeed != 0) {
            // 用户选了强调色：覆盖 primary 系列（本 compose 版本无 seed→完整色板 API）。
            // 容器色必须是实色：以前用 alpha 压出来的 primaryContainer 是半透明的，
            // FAB、卡片这类「容器」一叠上去就透成背景色，图标看起来孤零零换了形状。
            val seed = Color(accentSeed)
            val container = if (dark) seed.blend(Color.White, 0.16f) else seed.blend(Color.White, 0.78f)
            fun onColor(c: Color): Color =
                if (c.luminance() > 0.5f) Color(0xFF1B1B1B) else Color.White
            scheme.copy(
                primary = seed,
                onPrimary = onColor(seed),
                primaryContainer = container,
                onPrimaryContainer = onColor(container),
            )
        } else scheme
    }

    val base = LocalDensity.current
    val scaled = remember(base, uiScale) {
        Density(density = base.density * uiScale, fontScale = base.fontScale)
    }

    val body = @Composable {
        CompositionLocalProvider(LocalUiStyle provides uiStyle, LocalDensity provides scaled) {
            content()
        }
    }

    if (material) {
        // Material（Mount）：用 KSU 同款 MaterialExpressiveTheme + materialkolor 动态色板，
        // 不再用普通 MaterialTheme + 手写静态色板（那是观感差很多的根因）。
        com.preciseclock.lh.ui.theme.KsuMaterialTheme(
            dark = dark,
            amoled = amoled,
            seed = accentSeed,
            paletteKey = paletteStyle,
            spec2025 = colorSpec != "2021",
        ) {
            // 页面里仍有 Miuix 组件（弹窗宿主等），它们的默认文字色取自 Miuix 的
            // LocalContentColor；同步成 M3 的 onSurface，避免一页两套底色。
            CompositionLocalProvider(
                top.yukonga.miuix.kmp.theme.LocalContentColor provides MaterialTheme.colorScheme.onSurface
            ) {
                MiuixTheme(controller = controller) { body() }
            }
        }
    } else {
        MiuixTheme(controller = controller) { body() }
    }
}
