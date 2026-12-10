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
import androidx.core.view.isVisible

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
    // HyperIsland 风格的窄幅移动高光：主体边框保持稳定，只让一小段光带沿边缘移动。
    private var highlightSweep: android.graphics.SweepGradient? = null
    private var secondaryHighlightSweep: android.graphics.SweepGradient? = null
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
            // 30 FPS 足够流光边框，避免无意义的 60 FPS invalidate 占用主线程。
            // 主边框约 30 FPS；辉光在 onDraw 内按 15 FPS 节流，减少离屏 Bitmap 重绘。
            handler.postDelayed(this, 33)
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

    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val pathHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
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

    // 按真实圆角矩形周长截取移动高光，避免 SweepGradient 在圆角处速度失真。
    private val movingHighlightPath = Path()
    private val movingHighlightTail = Path()

    /** 离屏位图：软件高斯模糊画在它上面，再贴回主画布，绕开 View 软件层在悬浮窗的合成坑。 */
    private var glowBitmap: Bitmap? = null
    private val glowCanvas = Canvas()
    private var blurFilter: BlurMaskFilter? = null
    private var lastGlowPhase = -1f
    private var lastGlowAtNanos = 0L
    private var lastGlowEnabled = false
    private var glowFps = 15L

    /** 细边外侧预留边距：高斯模糊扩散 + 描边半宽 + 外扩 + 抗锯齿余量，避免端部被窗口表面裁切。 */
    fun requiredPadPx(): Int = (8 * resources.displayMetrics.density).toInt()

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
        lastGlowEnabled = false
        lastGlowPhase = -1f
        lastGlowAtNanos = 0L
        runCatching {
            glowBitmap = createBitmap(w, h)
            glowCanvas.setBitmap(glowBitmap)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (visibility != VISIBLE || !isShown || !hasRect) return

        val lum = relativeLuminance(flowColor)
        val adaptive = 1f - 0.35f * lum
        // HyperIsland 风格更偏“稳定边缘 + 局部反光”，不让整圈持续变成彩虹。
        // 提高可见度，但仍把亮度集中在局部高光，避免回到 v4 的过曝效果。
        val baseAlpha = stateAlpha * adaptive * 0.84f
        val stableColor = mixColors.firstOrNull() ?: flowColor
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
        val highlight = highlightSweep
        if (highlight != null) {
            rotMatrix.reset()
            rotMatrix.postRotate(phaseDeg * 0.72f, cx, cy)
            highlight.setLocalMatrix(rotMatrix)
        }
        val secondaryHighlight = secondaryHighlightSweep
        if (secondaryHighlight != null) {
            rotMatrix.reset()
            rotMatrix.postRotate(-phaseDeg * 0.43f + 145f, cx, cy)
            secondaryHighlight.setLocalMatrix(rotMatrix)
        }

        // 外圈柔晕：优先在离屏位图上做高斯模糊（软件渲染，滤镜生效），再贴回硬件画布；
        // 位图创建失败时退回多层描边兜底。强度由「光晕范围」滑杆控制，0 = 只留描边无光晕。
        val haloRatio = (flowRange / 100f).coerceIn(0f, 1f) * 1.25f
        if (haloRatio <= 0.01f || visibility != VISIBLE) lastGlowEnabled = false
        val bmp = glowBitmap
        if (haloRatio > 0.01f) {
            if (bmp != null) {
                val nowNanos = System.nanoTime()
                val glowInterval = 1_000_000_000L / glowFps
                val shouldRefreshGlow = !lastGlowEnabled ||
                    (kotlin.math.abs(phaseDeg - lastGlowPhase) > 0.05f &&
                        nowNanos - lastGlowAtNanos >= glowInterval)
                if (shouldRefreshGlow) {
                    lastGlowPhase = phaseDeg
                    lastGlowAtNanos = nowNanos
                    lastGlowEnabled = true
                    glowCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    if (blurFilter == null) {
                        blurFilter = BlurMaskFilter(3.6f * density, BlurMaskFilter.Blur.NORMAL)
                    }
                    blurPaint.shader = shader
                    if (shader == null) blurPaint.color = flowColor
                    blurPaint.maskFilter = blurFilter
                    blurPaint.alpha = (baseAlpha * haloRatio * 195f).toInt().coerceIn(0, 255)
                    blurPaint.strokeWidth = 3.0f * density
                    glowCanvas.drawPath(haloPath, blurPaint)
                }
                canvas.drawBitmap(bmp, 0f, 0f, null)
            } else {
                haloPaint.shader = shader
                if (shader == null) haloPaint.color = flowColor
                haloPaint.maskFilter = null
                haloLayers.forEach { (widthDp, baseA) ->
                    haloPaint.strokeWidth = widthDp * density * 1.35f
                    haloPaint.alpha = (baseAlpha * haloRatio * baseA).toInt().coerceIn(0, 255)
                    canvas.drawPath(haloPath, haloPaint)
                }
            }
        }

        // 动态流光主边：混色用环绕渐变绕边跑动，单色用纯色描边；主边不加模糊滤镜，保持轮廓清晰。
        // 路径半径已按本体尺寸钳制，圆弧与本体贴合、四周等厚。
        // 主边框使用稳定的单色/低饱和主题色，彩色变化交给局部高光处理。
        ribbonPaint.shader = null
        ribbonPaint.color = stableColor
        ribbonPaint.alpha = (baseAlpha * 225f).toInt().coerceIn(0, 255)
        ribbonPaint.strokeWidth = 1.2f * density
        ribbonPaint.maskFilter = null
        canvas.drawPath(path, ribbonPaint)

        // 主高光改为沿真实路径周长移动，圆角和直线段的视觉速度更均匀。
        drawMovingHighlight(canvas, baseAlpha, density)

        // 第二条更暗、更宽的反向光带，保留 HyperIsland 的双向边缘反光层。
        if (secondaryHighlight != null) {
            highlightPaint.shader = secondaryHighlight
            highlightPaint.alpha = (baseAlpha * 24f).toInt().coerceIn(0, 255)
            highlightPaint.strokeWidth = 2.0f * density
            canvas.drawPath(path, highlightPaint)
        }
    }

    /** 绘制一段沿真实胶囊路径移动的 HyperIsland 风格高光。 */
    private fun drawMovingHighlight(canvas: Canvas, alpha: Float, density: Float) {
        if (perimeter <= 0f || !hasRect) return
        val center = ((phaseDeg / 360f) * perimeter) % perimeter
        // 高光只占较短的路径，并按距离逐段绘制，避免变成一整段纯白实线。
        val half = perimeter * 0.045f
        val steps = 18
        val base = mixColors.firstOrNull() ?: flowColor
        val stroke = 1.15f * density
        pathHighlightPaint.shader = null
        pathHighlightPaint.strokeWidth = stroke
        for (i in 0 until steps) {
            val t0 = i / steps.toFloat()
            val t1 = (i + 1) / steps.toFloat()
            val distance = (t0 - 0.5f) * 2f
            val fade = (1f - kotlin.math.abs(distance)).coerceIn(0f, 1f)
            val shaped = fade * fade
            val start = center - half + t0 * half * 2f
            val end = center - half + t1 * half * 2f
            movingHighlightPath.reset()
            appendPathSegment(movingHighlightPath, start, end)
            // 中心接近白色，两端回到主题色，透明度也同步衰减。
            val whiteMix = (1f - kotlin.math.abs(distance) * 1.6f).coerceIn(0f, 1f)
            pathHighlightPaint.color = mixColor(base, Color.WHITE, whiteMix * 0.58f)
            pathHighlightPaint.alpha = (alpha * (28f + 145f * shaped)).toInt().coerceIn(0, 255)
            canvas.drawPath(movingHighlightPath, pathHighlightPaint)
        }
    }

    private fun mixColor(from: Int, to: Int, amount: Float): Int {
        val p = amount.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(from) + (Color.red(to) - Color.red(from)) * p).toInt(),
            (Color.green(from) + (Color.green(to) - Color.green(from)) * p).toInt(),
            (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * p).toInt()
        )
    }

    private fun appendPathSegment(out: Path, start: Float, end: Float) {
        if (perimeter <= 0f) return
        val s = ((start % perimeter) + perimeter) % perimeter
        val e = ((end % perimeter) + perimeter) % perimeter
        if (s <= e) {
            measure.getSegment(s, e, out, true)
        } else {
            measure.getSegment(s, perimeter, out, true)
            measure.getSegment(0f, e, out, true)
        }
    }

    /** 圆角半径/尺寸变化后重算路径（尺寸没变时 onSizeChanged 不会再触发） */
    fun refreshGeometry() {
        onSizeChanged(width, height, width, height)
    }

    fun startAnimation() {
        if (animating || !isAttachedToWindow || visibility != VISIBLE) return
        animating = true
        lastFrameNanos = 0L
        handler.removeCallbacks(animRunnable)
        handler.post(animRunnable)
    }

    fun stopAnimation() {
        animating = false
        handler.removeCallbacks(animRunnable)
        lastFrameNanos = 0L
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) startAnimation() else stopAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // 用 KTX 的 isVisible：lint 的 UseKtx 在这里是硬错误（warningsAsErrors），
        // 语义与 visibility == VISIBLE 完全一致
        if (isVisible) startAnimation()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) startAnimation() else stopAnimation()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        glowBitmap?.recycle()
        glowBitmap = null
        lastGlowEnabled = false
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
            val base = flowColor
            val hi = Color.argb(255, Color.red(base), Color.green(base), Color.blue(base))
            highlightSweep = android.graphics.SweepGradient(
                pillRect.centerX(), pillRect.centerY(),
                intArrayOf(Color.TRANSPARENT, hi, Color.WHITE, hi, Color.TRANSPARENT),
                floatArrayOf(0f, 0.43f, 0.50f, 0.57f, 1f)
            )
            secondaryHighlightSweep = android.graphics.SweepGradient(
                pillRect.centerX(), pillRect.centerY(),
                intArrayOf(Color.TRANSPARENT, hi, Color.TRANSPARENT),
                floatArrayOf(0f, 0.50f, 1f)
            )
            return
        }
        val n = source.size
        val colors = IntArray(n + 1)
        source.forEachIndexed { i, c -> colors[i] = c }
        colors[n] = source[0]
        val positions = FloatArray(n + 1) { i -> i / n.toFloat() }
        sweep = android.graphics.SweepGradient(pillRect.centerX(), pillRect.centerY(), colors, positions)

        // 透明 -> 高亮 -> 高亮 -> 透明，形成一段窄而柔和的移动亮带。
        // 使用首个颜色作为高光基色，混色模式下自然跟随主题色。
        val base = source.firstOrNull() ?: flowColor
        val hi = Color.argb(255, Color.red(base), Color.green(base), Color.blue(base))
        val white = Color.WHITE
        highlightSweep = android.graphics.SweepGradient(
            pillRect.centerX(), pillRect.centerY(),
            intArrayOf(Color.TRANSPARENT, hi, white, hi, Color.TRANSPARENT),
            floatArrayOf(0f, 0.43f, 0.50f, 0.57f, 1f)
        )
        secondaryHighlightSweep = android.graphics.SweepGradient(
            pillRect.centerX(), pillRect.centerY(),
            intArrayOf(Color.TRANSPARENT, hi, Color.TRANSPARENT),
            floatArrayOf(0f, 0.50f, 1f)
        )
    }

    private fun relativeLuminance(color: Int): Float {
        val rr = Color.red(color) / 255f
        val gg = Color.green(color) / 255f
        val bb = Color.blue(color) / 255f
        return (0.299f * rr + 0.587f * gg + 0.114f * bb).coerceIn(0f, 1f)
    }
}
