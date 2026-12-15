package com.preciseclock.lh.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.overlay.DotClockView
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.Sources
import com.preciseclock.lh.time.TimeFmt
import com.preciseclock.lh.time.labelText
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 预览区里每秒走一次的示例时间：只驱动这一个小区域，不影响整页。 */
@Composable
private fun previewNow(pattern: String): String {
    val now by produceState(Clock.now, pattern) {
        while (true) {
            value = Clock.now
            delay(1000)
        }
    }
    return TimeFmt.format(now, pattern.ifBlank { "HH:mm:ss.SSS" })
}

/**
 * 顶部独立预览区：与下方设置分组分开的一整块大卡片，
 * 用于直观看到当前配置的效果（参考系统设置里那种 hero 预览）。
 */
fun LazyListScope.previewHero(
    tint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    item {
        val material = LocalUiStyle.current == "material"
        val colors = appColors()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 与下方分组卡片同一条外边距：Material 16dp、Miuix 12dp，避免预览块比卡片更宽或更窄。
                .padding(horizontal = if (material) 16.dp else 12.dp)
                .padding(bottom = if (material) 16.dp else 12.dp)
                .clip(RoundedCornerShape(if (material) 24.dp else 22.dp))
                // 预览块底色必须跟随当前界面风格的容器色；
                // 之前固定读 Miuix 的 surfaceContainer，Mount 下会浮出一块不协调的底。
                .background(tint ?: colors.surfaceContainer)
                .padding(vertical = 28.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

/** 按可选宽度缩放字号，避免 40sp 的大字把预览撑出卡片。 */
private fun fitSp(rawSp: Int, chars: Int, availableDp: Float): Float {
    val estimate = chars * rawSp * 0.62f
    if (estimate <= availableDp || estimate <= 0f) return rawSp.toFloat()
    return (rawSp * availableDp / estimate).coerceAtLeast(9f)
}

/**
 * 与悬浮窗一致的着色规则：小数点前（含小数点）走主文字色，只有小数点后的毫秒数字上毫秒色。
 * 真机主文字还带一圈淡淡的黑色阴影（1.5px 软边），预览照抄，否则贴到深色胶囊上会显得比真机「薄」。
 */
private fun clockText(
    text: String,
    base: Color,
    ms: Color,
    sp: Float,
    family: FontFamily?,
    weight: FontWeight,
    mono: Boolean,
): androidx.compose.ui.text.AnnotatedString {
    val dot = text.lastIndexOf('.')
    val cut = if (dot in 0 until text.lastIndex) dot + 1 else text.length
    val shadow = Shadow(Color(0x78000000), Offset.Zero, 1.5f)
    fun style(c: Color) = SpanStyle(
        color = c,
        fontFamily = if (mono) FontFamily.Monospace else family,
        fontWeight = weight,
        fontSize = sp.sp,
        shadow = shadow,
    )
    return buildAnnotatedString {
        withStyle(style(base)) { append(text.substring(0, cut)) }
        if (cut < text.length) withStyle(style(ms)) { append(text.substring(cut)) }
    }
}

/**
 * 悬浮窗预览：完全按 [OverlayService] 的三套样式参数还原——
 * 圆角 22/20/18dp、内边距 10|6、14|10、14|8、主副行左对齐、✕ 关闭钮只在点阵/玻璃样式下出现。
 */
@Composable
fun OverlayPreview(prefs: Prefs) {
    val ctx = LocalContext.current
    val style = prefs.overlayStyle
    val bg = Color(prefs.bgColor)
    val fg = Color(prefs.textColor)
    val msColor = Color(prefs.millisColor)
    val subColor = if (prefs.subColor == 0) fg.copy(alpha = 0.75f) else Color(prefs.subColor)
    val corner = when (style) {
        "pill" -> 22.dp
        "dot" -> 18.dp
        else -> 20.dp
    }
    val shape = RoundedCornerShape(corner)
    // 开了外圈光效时，预览用一条渐变细边示意亮度，不再是纯色描边
    val edge = when {
        prefs.borderFlowOn && prefs.borderFlowColor == 0 ->
            Brush.linearGradient(listOf(Color(0xFF00E5FF), Color(0xFF3B7DF5), Color(0xFF9D4EDD)))
        prefs.borderFlowOn && prefs.borderFlowMulti && prefs.borderFlowMix.isNotEmpty() ->
            safeLinearGradient(prefs.borderFlowMix.take(6).map { Color(it) })
        prefs.borderFlowOn -> safeLinearGradient(
            listOf(Color(prefs.borderFlowColor), Color(prefs.borderFlowColor))
        )
        // 单色渐变会被 Compose 直接抛 IllegalArgumentException（colors 至少两色），
        // 所以这条兜底必须给两色：纯色描边在视觉上和自己渐变一样
        else -> safeLinearGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.18f)))
    }
    val text = previewNow(prefs.format)
    val family = clockComposeFamily(prefs.clockFont, prefs, ctx)
    val weight = clockComposeWeight(prefs.clockWeight)
    val subText = listOfNotNull(
        Sources.byId(prefs.sourceId).labelText(ctx).takeIf { prefs.showSourceName },
        "201ms".takeIf { prefs.showRtt }
    ).joinToString("  ")
    // 真机里 ✕ 只挂在点阵与玻璃样式上，穿透胶囊那支是 GONE
    val showClose = prefs.showCloseButton && style != "pill"

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val availDp = maxWidth.value - 40f - if (showClose) 26f else 0f
        val displaySp = if (style == "dot") 14f else fitSp(prefs.fontSize, text.length, availDp)
        Row(
            modifier = Modifier
                .clip(shape)
                .then(
                    if (style == "glass") Modifier.background(
                        Brush.verticalGradient(listOf(lighten(bg, 0.14f), bg)), shape
                    ) else Modifier.background(bg, shape)
                )
                .border(1.dp, edge, shape)
                .padding(
                    horizontal = if (style == "pill") 10.dp else 14.dp,
                    vertical = when (style) {
                        "pill" -> 6.dp
                        "dot" -> 8.dp
                        else -> 10.dp
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (style == "dot") {
                // 点阵样式直接挂真机同一个 DotClockView；高度沿用悬浮窗的 fontSize × 3.2，宽度由点阵自己按内容测量
                AndroidView(
                    factory = { DotClockView(it) },
                    update = { v ->
                        v.text = text
                        v.dotColor = prefs.textColor
                        v.msColor = prefs.millisColor
                    },
                    modifier = Modifier
                        .height((prefs.fontSize * 3.2f).dp)
                        .padding(end = if (showClose) 4.dp else 0.dp)
                )
            } else {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = clockText(
                            text, fg, msColor, displaySp,
                            family = if (style == "pill") null else family,
                            weight = weight,
                            mono = style == "pill",
                        ),
                        color = fg,
                        fontFamily = if (style == "pill") FontFamily.Monospace else family,
                        fontWeight = weight,
                        fontSize = displaySp.sp,
                        maxLines = 1,
                    )
                    // 副行：真机跟着源/延迟两个开关走，左对齐贴在时间下面，字号 = 主字号 × 0.45（下限 9）
                    if (subText.isNotBlank()) {
                        Text(
                            text = subText,
                            color = subColor,
                            fontSize = (displaySp * 0.45f).coerceAtLeast(9f).sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (showClose) {
                Text(
                    text = "✕",
                    color = Color.White.copy(alpha = 0.59f),
                    fontSize = (displaySp * 0.75f).coerceAtLeast(10f).sp,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}

/**
 * 超级岛预览：只还原状态栏中间那块岛本体，尺寸按真机的占比来——约占屏幕宽度一半、高度约 34dp。
 * 按真实排版：左侧图标（白色线稿，无圆形底）＋ 可选的一行文字，右侧时间，中间留空撑开。
 * 真机上那圈白色柔光/描边不复制，这里就是一块纯黑胶囊。
 */
@Composable
fun IslandPreview(prefs: Prefs) {
    val pillBg = Color(0xFF101216)
    val pattern = stripMillis(
        if (prefs.islandContentOn && prefs.islandRightPattern.isNotBlank()) prefs.islandRightPattern
        else prefs.format
    ).ifBlank { "HH:mm:ss" }
    val time = previewNow(pattern)
    val left = if (prefs.islandContentOn) prefs.islandLeftText.trim() else ""
    val iconRes = when (prefs.islandIcon) {
        "calendar" -> R.drawable.ic_island_calendar
        "globe" -> R.drawable.ic_island_globe
        "alarm" -> R.drawable.ic_island_alarm
        "timer" -> R.drawable.ic_island_timer
        "hourglass" -> R.drawable.ic_island_hourglass
        "flag" -> R.drawable.ic_island_flag
        else -> R.drawable.ic_island_clock
    }
    // 自定义图标走用户选的图；读不到就和岛上一样退回时钟图标
    val customBitmap = if (prefs.islandIcon == "custom") {
        remember(prefs.islandIconPath) {
            runCatching { BitmapFactory.decodeFile(prefs.islandIconPath) }.getOrNull()
        }
    } else null

    val iconSize = prefs.islandIconSize.dp
    Row(
        // 没自定义文字时按内容收紧（图标 + 时间自然并排），不再撑成一根长条；
        // 开了自定义文字才放宽到整行，让文字有地方显示、时间靠右，对位真机大岛。
        modifier = Modifier
            .then(
                if (left.isNotBlank()) Modifier.fillMaxWidth()
                else Modifier.widthIn(max = 240.dp)
            )
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(pillBg)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(iconSize).clip(CircleShape)
            )
        } else {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier.size(iconSize)
            )
        }
        // 左侧文字独占剩余空间（时间先测量、宽度固定），太长就省略号收尾，永远不会把时间挤掉
        if (left.isNotBlank()) {
            Text(
                text = left,
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 9.dp, end = 9.dp)
                    .weight(1f),
            )
        } else {
            Spacer(Modifier.width(11.dp))
        }
        Text(
            text = time,
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = 18.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** 与 [IslandService] 一致：格式串里的毫秒段（含前面的点/冒号）一律丢掉，岛上不显示毫秒。 */
private fun stripMillis(pattern: String): String =
    pattern.replace(Regex("[.:]?S+"), "").trim()

/** 把底色往白色方向提一点，用于玻璃样式的顶部高光。 */
private fun lighten(color: Color, amount: Float): Color = Color(
    red = color.red + (1f - color.red) * amount,
    green = color.green + (1f - color.green) * amount,
    blue = color.blue + (1f - color.blue) * amount,
    alpha = color.alpha
)
