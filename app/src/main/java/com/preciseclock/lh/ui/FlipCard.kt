package com.preciseclock.lh.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/**
 * 机械翻页秒卡：真实 split-flap「从下往上翻」四层结构，无背面镜像。
 *
 * 数字 A→B（A=旧，B=新）：
 * - 静态上半 = A 的上半（等新上片落下盖住）
 * - 静态下半 = B 的下半（A 的下半一动，立刻露出 B 的下半）
 * - 动片 A：A 的下半，绕中缝（顶边）0→90° 向上翻起
 * - 动片 B：B 的上半，绕中缝（底边）-90°→0° 落回盖住 A 上半
 * 结束整卡是完整 B。
 *
 * 优化：
 * - 两片动片全程常驻组合树，只在 90° 处切 alpha，过中缝无重建闪帧；
 * - 每个数字排版结果按 (digit, 字号, 字重, 字体, density) 缓存，避免每帧重复 measure；
 * - 上下半页轻微色差 + 中缝凹槽高光 + 随角度渐变阴影，增强机械牌质感。
 */
@Composable
fun MechanicalFlipDigit(
    digit: String,
    color: Color,
    fontSize: TextUnit,
    fontFamily: FontFamily?,
    fontWeight: FontWeight,
    dark: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val sp = fontSize.value.coerceIn(14f, 96f)
    val cardW: Dp = (sp * 0.92f).dp
    val cardH: Dp = (sp * 1.46f).dp
    val radius = (sp * 0.14f).dp
    // 上上版的经典机械翻页卡底色：深色石板灰、浅色冷灰白，层次明确
    val bgTop = if (dark) Color(0xFF31343C) else Color(0xFFF7F9FD)
    val bgBottom = if (dark) Color(0xFF262930) else Color(0xFFEBEEF5)
    val seam = if (dark) Color(0xFF111216) else Color(0xFFCBD1DE)
    val seamHighlight = if (dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.75f)
    val shadow = if (dark) Color.Black.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.18f)
    val density = LocalDensity.current.density

    var oldDigit by remember { mutableStateOf(digit) }
    var shown by remember { mutableStateOf(digit) }
    var flipping by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val measurer = rememberTextMeasurer()

    // 缓存旧/新两个数字的排版，避免四层绘制每帧重复 measure
    val oldLayout = remember(oldDigit, fontSize, fontFamily, fontWeight, density) {
        measureDigit(measurer, oldDigit, fontSize, fontFamily, fontWeight)
    }
    val shownLayout = remember(shown, fontSize, fontFamily, fontWeight, density) {
        measureDigit(measurer, shown, fontSize, fontFamily, fontWeight)
    }

    LaunchedEffect(digit) {
        if (digit != shown) {
            val cur = shown.toIntOrNull()
            val next = digit.toIntOrNull()
            // 校时跳变（跨秒 >1）或时间回拨时直接静止切换，避免十位个位同时翻或方向语义错误
            val jump = cur != null && next != null &&
                (next - cur != 1 && !(cur == 9 && next == 0))
            if (jump) {
                flipping = false
                oldDigit = digit
                shown = digit
                progress.snapTo(0f)
            } else {
                oldDigit = shown
                shown = digit
                progress.snapTo(0f)
                flipping = true
                progress.animateTo(1f, tween(260))
                flipping = false
            }
        }
    }
    val p = progress.value
    val animated = flipping && oldDigit != shown

    Box(
        modifier = modifier
            .width(cardW)
            .height(cardH)
            .clip(RoundedCornerShape(radius))
            .background(bgTop),
    ) {
        if (!animated) {
            Canvas(Modifier.matchParentSize()) {
                drawTextCentered(shownLayout, color, size.height)
            }
        } else {
            // 静态上半 = A 上半；静态下半 = B 下半（第一帧就是新数字下半）
            Canvas(Modifier.matchParentSize()) {
                clipRect(0f, 0f, size.width, size.height / 2f) {
                    drawTextCentered(oldLayout, color, size.height)
                }
            }
            Canvas(Modifier.matchParentSize()) {
                clipRect(0f, size.height / 2f, size.width, size.height) {
                    drawTextCentered(shownLayout, color, size.height)
                }
            }

            // 动片 A（常驻）：A 下半绕中缝（顶边）0→90° 向上翻起
            val t1 = (p * 2f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(cardW)
                    .height(cardH / 2)
                    .graphicsLayer {
                        rotationX = t1 * 90f
                        cameraDistance = 12f * density
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .clip(RoundedCornerShape(bottomStart = radius, bottomEnd = radius))
                    .background(bgBottom)
                    .graphicsLayer { alpha = if (p < 0.5f) 1f else 0f },
            ) {
                HalfCanvas(layout = oldLayout, color = color, cardH = cardH, part = 2)
                // 随翻起角度加深的渐变阴影
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    shadow.copy(alpha = 0.05f * t1),
                                    shadow.copy(alpha = 0.34f * t1),
                                )
                            )
                        ),
                )
            }

            // 动片 B（常驻）：B 上半绕中缝（底边）-90°→0° 落回盖住 A 上半
            val t2 = ((p - 0.5f) * 2f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(cardW)
                    .height(cardH / 2)
                    .graphicsLayer {
                        rotationX = -90f + t2 * 90f
                        cameraDistance = 12f * density
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(topStart = radius, topEnd = radius))
                    .background(bgTop)
                    .graphicsLayer { alpha = if (p >= 0.5f) 1f else 0f },
            ) {
                HalfCanvas(layout = shownLayout, color = color, cardH = cardH, part = 1)
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    shadow.copy(alpha = 0.30f * (1f - t2)),
                                    shadow.copy(alpha = 0.04f * (1f - t2)),
                                )
                            )
                        ),
                )
            }
            // 中缝动态阴影
            Spacer(
                Modifier
                    .width(cardW)
                    .height((2f * (1f - kotlin.math.abs(p - 0.5f) * 2f) + 1f).dp)
                    .background(shadow.copy(alpha = 0.35f))
                    .align(Alignment.Center),
            )
        }
        // 中缝凹槽：上沿暗线 + 下沿细高光
        Spacer(
            Modifier
                .width(cardW)
                .height(1.dp)
                .background(seam)
                .align(Alignment.Center)
                .graphicsLayer { translationY = -0.5f * density },
        )
        Spacer(
            Modifier
                .width(cardW)
                .height(1.dp)
                .background(seamHighlight)
                .align(Alignment.Center)
                .graphicsLayer { translationY = 0.5f * density },
        )
    }
}

@Composable
private fun HalfCanvas(
    layout: TextLayoutResult,
    color: Color,
    cardH: Dp,
    part: Int,
) {
    val hPx = with(LocalDensity.current) { cardH.toPx() }
    val offsetY = if (part == 1) 0f else -hPx / 2f
    Canvas(Modifier.fillMaxSize()) {
        val top = (hPx - layout.size.height) / 2f
        clipRect(0f, 0f, size.width, hPx / 2f) {
            drawText(layout, topLeft = Offset((size.width - layout.size.width) / 2f, offsetY + top), color = color)
        }
    }
}

private fun DrawScope.drawTextCentered(
    layout: TextLayoutResult,
    color: Color,
    cardHeightPx: Float,
) {
    drawText(
        layout,
        topLeft = Offset(
            (size.width - layout.size.width) / 2f,
            (cardHeightPx - layout.size.height) / 2f,
        ),
        color = color,
    )
}

private fun measureDigit(
    measurer: TextMeasurer,
    digit: String,
    fontSize: TextUnit,
    fontFamily: FontFamily?,
    fontWeight: FontWeight,
): TextLayoutResult = measurer.measure(
    digit,
    TextStyle(
        fontSize = fontSize,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        textAlign = TextAlign.Center,
        lineHeight = fontSize,
    ),
)

