package com.eta.preciseclock

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * 崩溃 / 安全模式 / 日志页共用的外观。
 *
 * 约束：这一屏是要在「应用已经坏掉」的情况下显示的，所以只用系统控件手绘，
 * 不加载 Compose、不读主题、不读设置、不依赖任何业务类；图案也用 Canvas 现画，
 * 免得再去解一个矢量资源出错。外观则按现代卡片式排版来，避免像系统弹窗那样丑。
 */
object CrashUi {

    /** 图标语义：感叹号用于出错，横线列表用于日志页 */
    enum class Glyph { WARNING, LIST }

    enum class Kind { PRIMARY, TONAL, DANGER, TEXT, TEXT_DANGER }

    data class Action(val label: String, val kind: Kind, val onClick: () -> Unit)

    private class Palette(
        val bg: Int,
        val card: Int,
        val text: Int,
        val sub: Int,
        val accent: Int,
        val danger: Int,
        val heroTop: Int,
        val heroBottom: Int,
    )

    private fun palette(ctx: Context): Palette {
        val night = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return if (night) {
            Palette(
                bg = 0xFF0C0D10.toInt(), card = 0xFF181A1F.toInt(), text = 0xFFF1F2F6.toInt(),
                sub = 0xFF9B9DA9.toInt(), accent = 0xFF5B8CFF.toInt(), danger = 0xFFFF6B70.toInt(),
                heroTop = 0xFF33407E.toInt(), heroBottom = 0xFF6A49B8.toInt(),
            )
        } else {
            Palette(
                bg = 0xFFF4F5F8.toInt(), card = 0xFFFFFFFF.toInt(), text = 0xFF15161B.toInt(),
                sub = 0xFF70727F.toInt(), accent = 0xFF3B7DF5.toInt(), danger = 0xFFE5484D.toInt(),
                heroTop = 0xFF4C6DF0.toInt(), heroBottom = 0xFF8A5CF6.toInt(),
            )
        }
    }

    private fun Context.dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun Context.sp(v: Float) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics
    )

    private fun rounded(color: Int, radiusDp: Float, ctx: Context) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = ctx.dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun heroBackground(ctx: Context, p: Palette) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(p.heroTop, p.heroBottom)
    ).apply {
        cornerRadius = ctx.dp(26f).toFloat()
    }

    /** 小圆环 + 感叹号 / 列表，纯 Canvas 画，不涉及任何资源 */
    private class GlyphView(
        ctx: Context,
        private val glyph: Glyph,
        private val tint: Int,
    ) : View(ctx) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val size = context.dp(56f)
            setMeasuredDimension(size, size)
        }

        override fun onDraw(canvas: Canvas) {
            val r = minOf(width, height) / 2f
            val cx = width / 2f
            val cy = height / 2f
            paint.color = 0x33FFFFFF
            canvas.drawCircle(cx, cy, r, paint)

            ring.style = Paint.Style.STROKE
            ring.color = withAlpha(tint, 0.55f)
            ring.strokeWidth = context.dp(1.4f).toFloat()
            canvas.drawCircle(cx, cy, r - ring.strokeWidth / 2f, ring)

            paint.color = tint
            paint.style = Paint.Style.FILL
            val barW = context.dp(4f).toFloat()
            val barH = context.dp(12f).toFloat()
            when (glyph) {
                Glyph.WARNING -> {
                    // 竖条 + 圆点，标准感叹号
                    canvas.drawRoundRect(
                        cx - barW / 2f, cy - r * 0.42f, cx + barW / 2f, cy + r * 0.12f,
                        barW / 2f, barW / 2f, paint
                    )
                    canvas.drawCircle(cx, cy + r * 0.32f, barW / 2f, paint)
                }

                Glyph.LIST -> {
                    val w = r * 0.62f
                    val gap = barH * 0.62f
                    var y = cy - gap
                    repeat(3) { i ->
                        val lineW = if (i == 2) w * 0.62f else w
                        canvas.drawRoundRect(
                            cx - w, y - barH / 6f, cx - w + lineW, y + barH / 6f,
                            barH / 6f, barH / 6f, paint
                        )
                        y += gap
                    }
                }
            }
        }

        private fun withAlpha(color: Int, alpha: Float): Int {
            val a = (android.graphics.Color.alpha(color) * alpha).toInt()
            return android.graphics.Color.argb(
                a,
                android.graphics.Color.red(color),
                android.graphics.Color.green(color),
                android.graphics.Color.blue(color),
            )
        }
    }

    private fun pill(
        ctx: Context,
        p: Palette,
        label: String,
        kind: Kind,
    ): TextView {
        val fill = when (kind) {
            Kind.PRIMARY -> p.accent
            Kind.DANGER -> p.danger
            Kind.TONAL -> blend(p.accent, p.card, 0.16f)
            Kind.TEXT, Kind.TEXT_DANGER -> android.graphics.Color.TRANSPARENT
        }
        val fg = when (kind) {
            Kind.PRIMARY, Kind.DANGER -> 0xFFFFFFFF.toInt()
            Kind.TONAL -> p.accent
            Kind.TEXT -> p.text
            Kind.TEXT_DANGER -> p.danger
        }
        val shape = rounded(fill, 24f, ctx)
        return TextView(ctx).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(fg)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = RippleDrawable(
                ColorStateList.valueOf(if (fg == 0xFFFFFFFF.toInt()) 0x33FFFFFF else 0x1A000000),
                shape,
                shape,
            )
            isClickable = true
            isFocusable = true
        }
    }

    private fun blend(fg: Int, bg: Int, ratio: Float): Int {
        fun ch(c: Int, s: Int) = (c shr s) and 0xFF
        fun mix(a: Int, b: Int) = (a * ratio + b * (1f - ratio)).toInt().coerceIn(0, 255)
        return android.graphics.Color.argb(
            0xFF,
            mix(ch(fg, 16), ch(bg, 16)),
            mix(ch(fg, 8), ch(bg, 8)),
            mix(ch(fg, 0), ch(bg, 0)),
        )
    }

    /**
     * 拼一整屏：渐变头部（图标 + 标题 + 副标题）+ 一张卡片装日志 + 底部操作。
     * 日志区自适应剩余高度，可滚动、可选中复制。
     */
    fun build(
        activity: Activity,
        glyph: Glyph,
        title: String,
        subtitle: String,
        body: String,
        footer: String?,
        actions: List<Action>,
    ): View {
        val p = palette(activity)
        val ctx = activity

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            val h = ctx.dp(18f)
            setPadding(h, h, h, ctx.dp(14f))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val h = ctx.dp(18f)
            v.setPadding(h, bars.top + ctx.dp(16f), h, bars.bottom + ctx.dp(14f))
            WindowInsetsCompat.CONSUMED
        }

        val hero = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = heroBackground(ctx, p)
            setPadding(ctx.dp(20f), ctx.dp(20f), ctx.dp(20f), ctx.dp(22f))
        }
        hero.addView(GlyphView(ctx, glyph, 0xFFFFFFFF.toInt()))
        hero.addView(TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            setTextColor(0xFFFFFFFF.toInt())
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(0, ctx.dp(14f), 0, ctx.dp(4f))
        })
        if (subtitle.isNotBlank()) {
            hero.addView(TextView(ctx).apply {
                text = subtitle
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(0xCCFFFFFF.toInt())
                setLineSpacing(0f, 1.25f)
            })
        }
        root.addView(hero, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val card = ScrollView(ctx).apply {
            background = rounded(p.card, 22f, ctx)
            clipToOutline = true
        }
        card.addView(TextView(ctx).apply {
            text = body.ifBlank { ctx.getString(R.string.crash_empty) }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(p.text)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.22f)
            setPadding(ctx.dp(18f), ctx.dp(16f), ctx.dp(18f), ctx.dp(16f))
        })
        root.addView(card, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { topMargin = ctx.dp(14f) })

        if (!footer.isNullOrBlank()) {
            root.addView(TextView(ctx).apply {
                text = footer
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(p.sub)
                setTextIsSelectable(true)
                gravity = Gravity.CENTER
                setPadding(0, ctx.dp(10f), 0, 0)
            })
        }

        // 主/次/危险按钮竖排占满宽度，纯文字按钮横排一行，省得按钮墙一样挤
        val stacked = actions.filter { it.kind != Kind.TEXT && it.kind != Kind.TEXT_DANGER }
        val flat = actions.filter { it.kind == Kind.TEXT || it.kind == Kind.TEXT_DANGER }
        stacked.forEachIndexed { i, a ->
            val btn = pill(ctx, p, a.label, a.kind)
            btn.setOnClickListener { runCatching { a.onClick() } }
            root.addView(btn, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(50f)
            ).apply { topMargin = if (i == 0) ctx.dp(16f) else ctx.dp(10f) })
        }
        if (flat.isNotEmpty()) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            flat.forEach { a ->
                val btn = pill(ctx, p, a.label, a.kind)
                btn.setOnClickListener { runCatching { a.onClick() } }
                row.addView(btn, LinearLayout.LayoutParams(0, ctx.dp(46f), 1f))
            }
            root.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(6f) })
        }
        return root
    }

    /** 把异常压成一行副标题：类名 + 首行 message，够用户辨认又不至于太长 */
    fun why(t: Throwable): String {
        val name = t.javaClass.name.substringAfterLast('.')
        val msg = t.message?.lineSequence()?.firstOrNull()?.trim().orEmpty()
        return if (msg.isBlank()) name else "$name · ${msg.take(90)}"
    }

    fun copy(activity: Activity, text: String) {
        runCatching {
            (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("crash", text))
        }
    }

    fun share(activity: Activity, text: String) {
        runCatching {
            activity.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    },
                    activity.getString(R.string.crash_share_sheet)
                )
            )
        }
    }
}
