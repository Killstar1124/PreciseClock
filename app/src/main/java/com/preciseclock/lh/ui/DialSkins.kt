package com.preciseclock.lh.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * 全屏时钟四套表盘皮肤：无封闭外圈轮廓，所有尺寸都按 radius 等比缩放，
 * 保证设置页小预览与全屏大表盘严格同形、所见即所得。
 *
 * 罗马数字 TextLayoutResult 由 [rememberRomanLayouts] 缓存，只在字号/字重/density 变化时重测，
 * 不随每秒 60 帧的绘制重复测量。
 */
object DialSkins {

    const val AURORA = 0
    const val ROMAN = 1
    const val MINIMAL = 2
    const val STAR_TRAIL = 3

    private val ROMANS = listOf("XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI")

    /** 刻度数量、拖尾长度、发光点仅对极光刻度生效 */
    fun supportsAuroraExtras(skin: Int): Boolean = skin == AURORA

    /** 缓存单位圆方向向量，避免每帧对 30/60/120 格重复算 sin/cos */
    private val cosCache = HashMap<Int, FloatArray>()
    private val sinCache = HashMap<Int, FloatArray>()
    /** 星轨 48 颗星点的黄金角与半径预计算，避免每帧 48 次 sin/cos */
    private val starAngles = FloatArray(48) { it * 137.508f }
    private val starRadii = FloatArray(48) { 0.18f + (it % 9) * 0.085f }
    private val starSizes = FloatArray(48) { 0.008f + (it % 3) * 0.004f }

    private fun cosTable(steps: Int): FloatArray = cosCache.getOrPut(steps) {
        FloatArray(steps) { i -> cos((-90f + i * (360f / steps)) * (PI / 180f).toFloat()) }
    }

    private fun sinTable(steps: Int): FloatArray = sinCache.getOrPut(steps) {
        FloatArray(steps) { i -> sin((-90f + i * (360f / steps)) * (PI / 180f).toFloat()) }
    }

    /** 缓存 12 个罗马数字的排版结果，避免每帧测量 */
    @Composable
    fun rememberRomanLayouts(
        measurer: TextMeasurer,
        radius: Float,
        density: Float,
    ): List<TextLayoutResult> {
        val fontSize = (radius * 0.125f).coerceIn(9f, 30f)
        val style = TextStyle(
            fontSize = (fontSize / density).sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        return remember(measurer, fontSize, density) {
            ROMANS.map { measurer.measure(it, style) }
        }
    }

    fun draw(
        scope: DrawScope,
        skin: Int,
        cx: Float,
        cy: Float,
        radius: Float,
        lit: Float,
        ticks: Int,
        trail: Float,
        tickW: Float,
        dimColor: Color,
        aurora: List<Color>,
        romanLayouts: List<TextLayoutResult>,
        compact: Boolean,
    ) = with(scope) {
        val auroraAt: (Float) -> Color = { t -> auroraColor(aurora, t.coerceIn(0f, 1f)) }
        val u = radius / 150f
        val baseW = tickW * u
        when (skin) {
            ROMAN -> drawRoman(cx, cy, radius, lit, baseW, dimColor, auroraAt, romanLayouts)
            MINIMAL -> drawMinimal(cx, cy, radius, lit, baseW, dimColor, auroraAt)
            STAR_TRAIL -> drawStarTrail(cx, cy, radius, lit, baseW, dimColor, auroraAt)
            else -> drawAurora(cx, cy, radius, lit, ticks, trail, baseW, dimColor, auroraAt)
        }
    }

    /** 0 极光刻度：密集刻度 + 秒拖尾，无封闭圆环 */
    private fun DrawScope.drawAurora(
        cx: Float, cy: Float, radius: Float, lit: Float,
        ticks: Int, trail: Float, baseW: Float, dimColor: Color,
        auroraAt: (Float) -> Color,
    ) {
        val step = (ticks / 12).coerceAtLeast(1)
        val cTable = cosTable(ticks)
        val sTable = sinTable(ticks)
        for (i in 0 until ticks) {
            val major = i % step == 0
            val ca = cTable[i]
            val sa = sTable[i]
            val innerR = radius - radius * (if (major) 0.075f else 0.038f)
            val d = lit - i * (60f / ticks)
            val color = if (d < 0f) dimColor else {
                auroraAt(i / (ticks - 1).toFloat()).copy(alpha = 0.25f + 0.75f * exp(-d / trail))
            }
            drawLine(
                color,
                Offset(cx + ca * innerR, cy + sa * innerR),
                Offset(cx + ca * radius, cy + sa * radius),
                strokeWidth = if (major) baseW + 1f.dpEquiv(radius) else baseW,
                cap = StrokeCap.Round,
            )
        }
    }

    /** 1 罗马钟面：12 罗马数字 + 内圈细刻度，无外圈边框 */
    private fun DrawScope.drawRoman(
        cx: Float, cy: Float, radius: Float, lit: Float,
        baseW: Float, dimColor: Color, auroraAt: (Float) -> Color,
        romanLayouts: List<TextLayoutResult>,
    ) {
        val tickR = radius * 0.66f
        val cTable = cosTable(60)
        val sTable = sinTable(60)
        for (i in 0 until 60) {
            val major = i % 5 == 0
            val ca = cTable[i]
            val sa = sTable[i]
            val r1 = tickR - radius * (if (major) 0.055f else 0.026f)
            val passed = (lit % 60f) >= i
            drawLine(
                if (passed) auroraAt(i / 60f).copy(alpha = 0.8f) else dimColor,
                Offset(cx + ca * r1, cy + sa * r1),
                Offset(cx + ca * tickR, cy + sa * tickR),
                strokeWidth = if (major) baseW else baseW * 0.6f,
                cap = StrokeCap.Round,
            )
        }
        val rText = radius * 0.86f
        for (h in 0 until 12) {
            val a = (-90f + h * 30f) * (PI / 180f).toFloat()
            val x = cx + cos(a) * rText
            val y = cy + sin(a) * rText
            val passed = (lit % 60f) >= h * 5f
            val c = if (passed) auroraAt(h / 11f).copy(alpha = 0.95f)
            else dimColor.copy(alpha = 0.75f)
            val lr = romanLayouts.getOrNull(h) ?: continue
            drawText(lr, topLeft = Offset(x - lr.size.width / 2f, y - lr.size.height / 2f), color = c)
        }
    }

    /** 2 极简刻度：12 根细长主刻度，无外圈细环，中央大面积留白 */
    private fun DrawScope.drawMinimal(
        cx: Float, cy: Float, radius: Float, lit: Float,
        baseW: Float, dimColor: Color, auroraAt: (Float) -> Color,
    ) {
        val cTable = cosTable(12)
        val sTable = sinTable(12)
        for (i in 0 until 12) {
            val ca = cTable[i]
            val sa = sTable[i]
            val major = i % 3 == 0
            val r1 = radius - radius * (if (major) 0.13f else 0.085f)
            val d = lit - i * 5f
            val color = if (d < 0f) dimColor else auroraAt(i / 11f)
                .copy(alpha = 0.35f + 0.65f * exp(-d / 2.5f))
            drawLine(
                color,
                Offset(cx + ca * r1, cy + sa * r1),
                Offset(cx + ca * radius, cy + sa * radius),
                strokeWidth = if (major) baseW + 1.5f.dpEquiv(radius) else baseW,
                cap = StrokeCap.Round,
            )
        }
    }

    /** 3 星轨：三段星尘弧 + 旋转星点 + 流星拖尾，不画同心圆轮廓 */
    private fun DrawScope.drawStarTrail(
        cx: Float, cy: Float, radius: Float, lit: Float,
        baseW: Float, dimColor: Color, auroraAt: (Float) -> Color,
    ) {
        for (ring in 1..3) {
            val rr = radius * (0.42f + ring * 0.18f)
            for (arc in 0 until 4) {
                val startDeg = arc * 90f + ring * 23f + lit * (if (ring % 2 == 0) -0.6f else 0.6f)
                val path = Path()
                for (k in 0..10) {
                    val a = (startDeg + k * 3.6f) * (PI / 180f).toFloat()
                    val x = cx + cos(a) * rr
                    val y = cy + sin(a) * rr
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path,
                    auroraAt(ring / 3f).copy(alpha = 0.24f),
                    style = Stroke(width = baseW * 0.5f, cap = StrokeCap.Round),
                )
            }
        }
        for (s in 0 until 48) {
            val a = (starAngles[s] + lit * 0.8f) * (PI / 180f).toFloat()
            val rr = radius * starRadii[s]
            val tw = radius * starSizes[s]
            drawCircle(
                auroraAt(s / 47f).copy(alpha = 0.35f + 0.45f * (0.5f + 0.5f * sin(a + lit * 0.4f))),
                radius = tw, center = Offset(cx + cos(a) * rr, cy + sin(a) * rr),
            )
        }
        val head = (-90f + lit * 6f) * (PI / 180f).toFloat()
        val arc = Path().apply {
            for (k in 0..14) {
                val a = head - k * 0.045f
                val x = cx + cos(a) * radius * 0.94f
                val y = cy + sin(a) * radius * 0.94f
                if (k == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(
            arc, auroraAt(0.7f).copy(alpha = 0.55f),
            style = Stroke(width = baseW, cap = StrokeCap.Round),
        )
        drawCircle(
            Color.White, radius = radius * 0.022f,
            center = Offset(cx + cos(head) * radius * 0.94f, cy + sin(head) * radius * 0.94f),
        )
    }
}

private fun Float.dpEquiv(radius: Float): Float = this * (radius / 150f)
