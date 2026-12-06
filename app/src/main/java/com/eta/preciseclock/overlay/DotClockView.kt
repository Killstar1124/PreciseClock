package com.eta.preciseclock.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * 点阵数字时钟视图（借鉴 Nothing OS 的点阵观感）。
 *
 * 每个字符画在 5×7 的点阵里：数字笔画由小圆点组成，冒号/小数点各占一列。
 * 毫秒段自动缩小并降低不透明度，避免抢走主时间的注意力。
 */
class DotClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var text: String = ""
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
                invalidate()
            }
        }

    var dotColor: Int = Color.WHITE
        set(value) {
            field = value
            invalidate()
        }

    /** 毫秒段颜色；0 = 跟随 [dotColor]（再降不透明度）。 */
    var msColor: Int = 0
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private companion object {
        /** 毫秒段相对主时间的缩放：测量与绘制必须用同一个值，否则整块会偏 */
        const val MS_SCALE = 0.62f
    }

    private val glyphs: Map<Char, Array<String>> = mapOf(
        '0' to arrayOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to arrayOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
        '3' to arrayOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to arrayOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
        '7' to arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        ':' to arrayOf("00000", "00100", "00100", "00000", "00100", "00100", "00000"),
        '.' to arrayOf("00000", "00000", "00000", "00000", "00000", "00000", "00100")
    )

    /** 一段文字占多少列（含每字符后的一列间距）；毫秒段按 [scale] 缩小，所以按缩小后的宽度算。 */
    private fun columnsOf(s: String, scale: Float): Float {
        var c = 0f
        s.forEach { ch ->
            c += (if (ch == ':' || ch == '.') 1 else 5) * scale
            c += scale
        }
        return c
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = resolveSize(60, heightMeasureSpec)
        val height = if (h > 0) h else 120
        val pitch = height / 9f
        val (main, ms) = split(text)
        // 毫秒段绘制时是「.ms」，测量也要把那一点算进去，否则整块会偏左、右侧留白
        val cols = columnsOf(main, 1f) +
            (if (ms.isNotEmpty()) columnsOf(".$ms", MS_SCALE) else 0f)
        val width = (cols * pitch + pitch * 2).toInt()
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), height)
    }

    private fun split(s: String): Pair<String, String> =
        if (s.contains('.')) s.substringBeforeLast('.') to s.substringAfterLast('.') else s to ""

    override fun onDraw(canvas: Canvas) {
        val s = text
        if (s.isEmpty()) return
        val (main, ms) = split(s)
        val pitch = height / 9f
        val baseRadius = pitch * 0.45f
        val totalCols = columnsOf(main, 1f) +
            (if (ms.isNotEmpty()) columnsOf(".$ms", MS_SCALE) else 0f)
        var x = (width - totalCols * pitch) / 2f + pitch / 2f
        val y0 = (height - 7 * pitch) / 2f + pitch / 2f

        x = drawRun(canvas, main, x, y0, pitch, baseRadius, 1f, 1f, dotColor)
        if (ms.isNotEmpty()) {
            // 小数点跟着主时间色，只有点后的毫秒数字吃 msColor
            val y = y0 + pitch * 1.4f
            x = drawRun(
                canvas, ".", x, y, pitch,
                baseRadius * MS_SCALE, MS_SCALE, 0.5f, dotColor
            )
            drawRun(
                canvas, ms, x, y, pitch,
                baseRadius * MS_SCALE, MS_SCALE, 0.5f,
                if (msColor != 0) msColor else dotColor
            )
        }
    }

    private fun drawRun(
        canvas: Canvas,
        s: String,
        startX: Float,
        startY: Float,
        pitch: Float,
        radius: Float,
        scale: Float,
        alpha: Float,
        runColor: Int
    ): Float {
        var x = startX
        s.forEach { ch ->
            val rows = glyphs[ch]
            if (rows != null) {
                paint.color = runColor
                paint.alpha = (Color.alpha(runColor) * alpha).toInt()
                if (ch == ':' || ch == '.') {
                    rows.forEachIndexed { r, line ->
                        if (line.contains('1')) {
                            canvas.drawCircle(x, startY + r * pitch * scale, radius, paint)
                        }
                    }
                    x += pitch * scale
                } else {
                    rows.forEachIndexed { r, line ->
                        line.forEachIndexed { c, v ->
                            if (v == '1') {
                                canvas.drawCircle(
                                    x + c * pitch * scale,
                                    startY + r * pitch * scale,
                                    radius,
                                    paint
                                )
                            }
                        }
                    }
                    x += 5 * pitch * scale
                }
            }
            x += pitch * scale
        }
        return x
    }
}
