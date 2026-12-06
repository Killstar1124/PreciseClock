package com.eta.preciseclock.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.core.graphics.createBitmap

/**
 * 悬浮窗胶囊外圈动态流光边：一条沿胶囊圆角矩形边缘连续流动的光带——用 SweepGradient
 * 围绕中心取色，随相位旋转，相邻色交织绕边跑动。圆角半径按本体尺寸钳制，与本体轮廓贴合、
 * 四周等厚。动画按 16ms 节拍推进，onDraw 复用对象。
 */
class BorderFlowView(ctx: Context) : View(ctx) {

    /** 光效主色（ARGB，已在服务层解析过自动跟随）；混色模式下由 [mixColors] 接管 */
    var flowColor: Int = 0xFF00E5FF.toInt()
        set(value) {
            field = value
            rebuildSweep()
            invalidate()
        }

    /** 混色参与色；非空时绕边渐变用这组颜色，否则回落到单色 [flowColor] */
    var mixColors: List<Int> = emptyList()
        set(value) {
            field = value
            rebuildSweep()
            invalidate()
        }

    /** 辉光范围百分比 0~100（基线包已去掉外模糊辉光，保留字段供后续加回） */
    var flowRange: Float = 60f
        set(value) {
            field = value.coerceIn(0f, 100f)
            invalidate()
        }

    /** 流光速度 0~100：越小越慢、越大越快 */
    var animSpeed: Float = 50f
        set(value) {
            field = value.coerceIn(0f, 100f)
            invalidate()
        }

    /** 状态透明度倍率 0~1：锁定/半透明胶囊时光效同步压暗，避免比主体还抢眼 */
    var stateAlpha: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    /** 与胶囊一致的圆角半径（px），由外层按样式传入 */
    var cornerRadiusPx: Float = 20f

    /** 外层容器为光效预留的边距（px）：光效允许画到胶囊外侧，不能被视图边界裁掉 */
    var insetPx: Int = 0

    private val pillRect = RectF()
    private var hasRect = false

    private val path = Path()
    private val measure = PathMeasure()
    private var perimeter: Float = 0f
    private var sweep: android.graphics.SweepGradient? = null
    private val rotMatrix = Matrix()

    private var phaseDeg: Float = 0f
    private var animating: Boolean = false
    private var lastFrameNanos: Long = 0L
    private val handler = Handler(Looper.getMainLooper())

    private val animRunnable = object : Runnable {
        override fun run() {
            if (!animating) return
            val now = System.nanoTime()
            val dt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastFrameNanos = now
            // 速度映射为「每秒转过的角度」：60° ~ 360°/秒
            val degPerSec = 60f + 300f * (animSpeed / 100f)
            phaseDeg = (phaseDeg + degPerSec * dt) % 360f
            invalidate()
            handler.postDelayed(this, 16)
        }
    }

    private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /** 离屏柔晕画笔：在软件位图上用高斯模糊描边，再作为纹理贴回硬件画布。 */
    private val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /** 兜底柔晕：位图创建失败时退回到多层描边，保证光效不消失。 */
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /** 兜底柔晕六层：描边宽度(dp) → 基准透明度(0~255)，由外到内连续变亮变窄。 */
    private val haloLayers = listOf(
        3.0f to 12,
        2.4f to 20,
        1.9f to 30,
        1.4f to 42,
        1.0f to 56,
        0.7f to 72
    )

    /** 柔晕路径相对本体轮廓向外扩的距离(dp)：让宽描边更多落在本体外侧，少压在底色上。 */
    private val haloExpandDp = 0.6f

    private val haloPath = Path()
    private val haloRect = RectF()

    /** 离屏位图：软件高斯模糊画在它上面，再贴回主画布，绕开 View 软件层在悬浮窗的合成坑。 */
    private var glowBitmap: Bitmap? = null
    private val glowCanvas = Canvas()
    private var blurFilter: BlurMaskFilter? = null

    /** 细边外侧预留边距：高斯模糊扩散 + 描边半宽 + 外扩 + 抗锯齿余量，避免端部被窗口表面裁切。 */
    fun requiredPadPx(): Int = (5 * resources.displayMetrics.density).toInt()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) {
            hasRect = false
            return
        }
        val i = insetPx.toFloat()
        pillRect.set(i, i, w - i, h - i)
        hasRect = true
        rebuildPath()
        rebuildSweep()
        rebuildGlowBitmap(w, h)
    }

    /** 尺寸变化后重建离屏柔晕位图；创建失败时留空，onDraw 走多层描边兜底。 */
    private fun rebuildGlowBitmap(w: Int, h: Int) {
        glowBitmap?.recycle()
        glowBitmap = null
        runCatching {
            glowBitmap = createBitmap(w, h)
            glowCanvas.setBitmap(glowBitmap)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (visibility != VISIBLE || !hasRect) return

        val lum = relativeLuminance(flowColor)
        val adaptive = 1f - 0.35f * lum
        val baseAlpha = stateAlpha * adaptive
        val density = resources.displayMetrics.density

        // 流光环绕渐变与旋转矩阵先备好：主边和外晕共用，混色时外晕跟着流光一起变色。
        val shader = sweep
        val cx = pillRect.centerX()
        val cy = pillRect.centerY()
        if (shader != null) {
            rotMatrix.reset()
            rotMatrix.postRotate(phaseDeg, cx, cy)
            shader.setLocalMatrix(rotMatrix)
        }

        // 外圈柔晕：优先在离屏位图上做高斯模糊（软件渲染，滤镜生效），再贴回硬件画布；
        // 位图创建失败时退回多层描边兜底。强度由「光晕范围」滑杆控制，0 = 只留描边无光晕。
        val haloRatio = (flowRange / 100f).coerceIn(0f, 1f)
        val bmp = glowBitmap
        if (haloRatio > 0.01f) {
            if (bmp != null) {
                glowCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                if (blurFilter == null) {
                    blurFilter = BlurMaskFilter(2.2f * density, BlurMaskFilter.Blur.NORMAL)
                }
                blurPaint.shader = shader
                if (shader == null) blurPaint.color = flowColor
                blurPaint.maskFilter = blurFilter
                blurPaint.alpha = (baseAlpha * haloRatio * 120f).toInt().coerceIn(0, 255)
                blurPaint.strokeWidth = 2.2f * density
                glowCanvas.drawPath(haloPath, blurPaint)
                canvas.drawBitmap(bmp, 0f, 0f, null)
            } else {
                haloPaint.shader = shader
                if (shader == null) haloPaint.color = flowColor
                haloPaint.maskFilter = null
                haloLayers.forEach { (widthDp, baseA) ->
                    haloPaint.strokeWidth = widthDp * density
                    haloPaint.alpha = (baseAlpha * haloRatio * baseA).toInt().coerceIn(0, 255)
                    canvas.drawPath(haloPath, haloPaint)
                }
            }
        }

        // 动态流光主边：混色用环绕渐变绕边跑动，单色用纯色描边；主边不加模糊滤镜，保持轮廓清晰。
        // 路径半径已按本体尺寸钳制，圆弧与本体贴合、四周等厚。
        ribbonPaint.shader = shader
        if (shader == null) ribbonPaint.color = flowColor
        ribbonPaint.alpha = (baseAlpha * 235f).toInt().coerceIn(0, 255)
        ribbonPaint.strokeWidth = 1.25f * density
        ribbonPaint.maskFilter = null
        canvas.drawPath(path, ribbonPaint)
    }

    /** 圆角半径/尺寸变化后重算路径（尺寸没变时 onSizeChanged 不会再触发） */
    fun refreshGeometry() {
        onSizeChanged(width, height, width, height)
    }

    fun startAnimation() {
        if (animating) return
        animating = true
        lastFrameNanos = 0L
        handler.post(animRunnable)
    }

    fun stopAnimation() {
        animating = false
        handler.removeCallbacks(animRunnable)
        lastFrameNanos = 0L
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        glowBitmap?.recycle()
        glowBitmap = null
        super.onDetachedFromWindow()
    }

    private fun rebuildPath() {
        path.reset()
        haloPath.reset()
        val density = resources.displayMetrics.density
        // 圆角半径按本体宽高钳制：和 GradientDrawable 一样不超过边长一半，
        // 否则矮胶囊上半圆端会比本体大一圈、往外鼓。
        val r = cornerRadiusPx.coerceAtMost(
            minOf(pillRect.width() / 2f, pillRect.height() / 2f)
        )
        path.addRoundRect(pillRect, r, r, Path.Direction.CW)

        // 柔晕路径相对本体向外扩一圈，半径随外扩同步加大，端处仍贴合圆弧。
        val e = haloExpandDp * density
        haloRect.set(pillRect.left - e, pillRect.top - e, pillRect.right + e, pillRect.bottom + e)
        val hr = (r + e).coerceAtMost(minOf(haloRect.width() / 2f, haloRect.height() / 2f))
        haloPath.addRoundRect(haloRect, hr, hr, Path.Direction.CW)

        measure.setPath(path, false)
        perimeter = measure.length
    }

    /** 混色模式用勾选的颜色做环绕渐变；单色模式不建渐变，描边直接用主色。 */
    private fun rebuildSweep() {
        if (!hasRect) return
        val source = mixColors
        if (source.isEmpty()) {
            sweep = null
            return
        }
        val n = source.size
        val colors = IntArray(n + 1)
        source.forEachIndexed { i, c -> colors[i] = c }
        colors[n] = source[0]
        val positions = FloatArray(n + 1) { i -> i / n.toFloat() }
        sweep = android.graphics.SweepGradient(pillRect.centerX(), pillRect.centerY(), colors, positions)
    }

    private fun relativeLuminance(color: Int): Float {
        val rr = Color.red(color) / 255f
        val gg = Color.green(color) / 255f
        val bb = Color.blue(color) / 255f
        return (0.299f * rr + 0.587f * gg + 0.114f * bb).coerceIn(0f, 1f)
    }
}
