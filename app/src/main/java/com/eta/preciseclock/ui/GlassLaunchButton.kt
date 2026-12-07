package com.eta.preciseclock.ui

// 首页右下角启动钮：完全沿用底栏那套液态玻璃管线
// （dropShadow + drawBackdrop(vibrancy/blur/lens) + 镜面高光描边 + 按压放大），
// 只是形状收成圆形、尺寸缩到 FAB，所以折射参数按小尺度略作收敛。
//
// 纯色首页背景上折射没有内容可采样，玻璃会显得平；额外叠一层顶部到中部的
// 白色竖直渐变 + 内高光边，靠明暗把圆钮立起来，深浅主题都适用。

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.eta.preciseclock.ui.liquid.lens
import com.eta.preciseclock.ui.liquid.vibrancy
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.material.EdgeLightSource
import top.yukonga.miuix.kmp.material.EdgePeak
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 与底栏、指示器同一份镜面高光参数（旋转 -45° 的静态版本，避免传感器掉帧）。 */
private val fabStroke: EdgeStroke = EdgeStroke(
    width = 1.dp,
    bevel = 2.0.dp,
    color = Color.White.copy(alpha = 0.16f),
    primary = EdgeLightSource(
        x = 0.5f + 0.7071f,
        y = 0.7f - 0.7071f,
        z = -0.05f,
        color = Color.White,
        intensity = 1f,
    ),
    secondary = EdgeLightSource(
        x = 0.5f - 0.7071f,
        y = 0.7f + 0.7071f,
        z = -0.5f,
        color = Color.White,
        intensity = 0.4f,
    ),
    peak = EdgePeak.Axial,
)

/**
 * 底栏同款液态玻璃圆形钮。
 *
 * [backdrop] 传外壳那一层的页面捕获（与底栏采同一张纹理），
 * [blurEnabled] 关闭时退回实色 surfaceContainer 圆底，不做折射。
 * [shape] 默认正圆，也可传圆角方形；[active] 表示悬浮窗已在运行，描一圈主题色细边。
 * [buttonSize] 是钮身高度；[buttonWidth] 大于它时钮身横向拉长，配合 50% 圆角即成正胶囊。
 * [onLongPress] 长按回调（跳到外观页用）。
 */
@Composable
fun GlassLaunchButton(
    backdrop: LayerBackdrop?,
    blurEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 56.dp,
    buttonWidth: Dp = buttonSize,
    shape: Shape = CircleShape,
    active: Boolean = false,
    intensity: Float = 1f,
    surfaceAlpha: Float = 1f,
    glass: Boolean = true,
    onLongPress: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f
    // 和底栏完全一致：模糊开时 40% 的 surfaceContainer 叠在折射层上。
    // glass=false 走实色圆底（不采样背景，省一次 capture，观感更"实"）；
    // surfaceAlpha 是用户可调的不透明度，直接乘在底色 alpha 上。
    val useGlass = blurEnabled && glass
    val baseAlpha = if (useGlass) 0.4f else 0.92f
    val containerColor = scheme.surfaceContainer.copy(alpha = baseAlpha * surfaceAlpha)
    // 顶部受光、中部往下淡出的玻璃高光；浅色主题略强，深色主题压暗一点。
    val highlightBrush = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (isDark) 0.10f else 0.16f),
        0.55f to Color.White.copy(alpha = if (isDark) 0.04f else 0.06f),
        1f to Color.Transparent,
    )

    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "fabPress",
    )

    Box(
        modifier = modifier
            .size(width = buttonWidth, height = buttonSize)
            .dropShadow(
                shape = shape,
                shadow = Shadow(
                    radius = 10.dp,
                    color = Color.Black,
                    // 浅色主题用更淡的投影，避免出现灰色毛边
                    alpha = if (isDark) 0.2f else 0.1f,
                ),
            )
            .then(
                if (useGlass && backdrop != null) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            // 与底栏一致：40dp 余量保证折射层不被裁成直角
                            padding = maxOf(padding, 40.dp.toPx())
                            vibrancy()
                            blur(4.dp.toPx(), 4.dp.toPx())
                            lens(
                                refractionHeight = 24.dp.toPx() * intensity,
                                refractionAmount = 24.dp.toPx() * intensity,
                            )
                        },
                        onDrawFront = {
                            drawEdgeStroke(shape = shape, stroke = fabStroke, alpha = 0.85f)
                        },
                        layerBlock = {
                            val w = size.width.coerceAtLeast(1f)
                            val s = lerp(1f, 1f + 8.dp.toPx() / w, press)
                            scaleX = s
                            scaleY = s
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                } else {
                    Modifier.background(containerColor, shape)
                }
            )
            // 纯色底上补一层受光渐变，避免圆钮看起来像一张平白卡片；不透明度越低高光越淡
            .background(
                if (surfaceAlpha >= 1f) highlightBrush
                else Brush.verticalGradient(
                    0f to Color.White.copy(alpha = (if (isDark) 0.10f else 0.16f) * surfaceAlpha),
                    0.55f to Color.White.copy(alpha = (if (isDark) 0.04f else 0.06f) * surfaceAlpha),
                    1f to Color.Transparent,
                ),
                shape,
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = {
                        // 按下给一次极短触感，浮钮才有实体按键的分量
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    },
                    onLongPress = {
                        if (onLongPress != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPress()
                        }
                    },
                )
            }
            .then(
                // 悬浮窗运行中：额外描一圈主题色细环，作为"已在运行"的状态提示
                if (active) {
                    Modifier.border(
                        width = 1.dp,
                        color = scheme.primary.copy(alpha = 0.45f),
                        shape = shape,
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
