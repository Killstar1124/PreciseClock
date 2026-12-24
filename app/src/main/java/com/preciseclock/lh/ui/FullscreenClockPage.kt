package com.preciseclock.lh.ui

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.TimeFmt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 沉浸式全屏时钟外壳：背景 + 点击控制条 + 顶部锁定标记，调用 [AuroraDial]。
 *
 * 交互只有三种、含义唯一：
 * - 轻点屏幕：唤出 / 隐藏底部控制条（锁定后不响应）；
 * - 控制条：退出 / 设置 / 锁定（锁定后为退出 / 解锁）；
 * - 返回键：退出。
 */
@Composable
fun FullscreenClockPage(
    prefs: Prefs,
    exiting: Boolean,
    active: Boolean = true,
    onExitRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: () -> Unit,
) {
    val colors = appColors()
    val dark = run {
        val material = LocalUiStyle.current == "material"
        val cs = if (material) androidx.compose.material3.MaterialTheme.colorScheme else null
        val surface = if (cs != null) cs.surface else top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surface
        surface.luminance() < 0.5f
    }
    var entered by remember { mutableStateOf(false) }
    // 切到后台时淡出，回前台时淡入，避免时间跳变刺眼
    val enterAlpha by animateFloatAsState(if (entered && active) 1f else 0f, tween(220), label = "enter")
    val exitAlpha by animateFloatAsState(if (exiting) 0.001f else 1f, tween(220), label = "exit")
    LaunchedEffect(active) { if (active) entered = true }
    LaunchedEffect(exitAlpha) { if (exiting && exitAlpha <= 0.01f) onExit() }
    var locked by rememberSaveable { mutableStateOf(false) }
    val idleMinutes = prefs.dialIdleMinutes
    var lastInteraction by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(active) { if (active) lastInteraction = SystemClock.elapsedRealtime() }
    // 锁定态暂停闲置倒计时；解锁那一刻才重新起算，避免首次进入时被 locked=false 多重置一次
    var wasLocked by rememberSaveable { mutableStateOf(locked) }
    LaunchedEffect(locked) {
        if (wasLocked && !locked) lastInteraction = SystemClock.elapsedRealtime()
        wasLocked = locked
    }
    LaunchedEffect(exiting, active, idleMinutes, lastInteraction, locked) {
        if (exiting || !active || locked || idleMinutes <= 0) return@LaunchedEffect
        val remaining = idleMinutes * 60_000L - (SystemClock.elapsedRealtime() - lastInteraction)
        if (remaining > 0) kotlinx.coroutines.delay(remaining)
        if (SystemClock.elapsedRealtime() - lastInteraction >= idleMinutes * 60_000L) onExitRequest()
    }

    // 锁定态禁用返回键，只能先解锁；未锁定时返回键退出
    BackHandler(enabled = !exiting && !locked) { onExitRequest() }
    var barVisible by remember { mutableStateOf(true) }
    val barAlpha by animateFloatAsState(
        if (barVisible && !exiting) 1f else 0f, tween(220), label = "barFade"
    )
    fun wake() { lastInteraction = SystemClock.elapsedRealtime() }
    fun toggleBar() {
        if (locked) return
        wake()
        barVisible = !barVisible
    }

    val tilt = rememberTilt(prefs.dialParallax && !exiting && !locked)
    val ctx = LocalContext.current
    var batteryPct by remember { mutableIntStateOf(-1) }
    DisposableEffect(ctx) {
        fun read(intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            batteryPct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: Intent) = read(intent)
        }
        read(ctx.registerReceiver(null, filter))
        ctx.registerReceiver(receiver, filter)
        onDispose { runCatching { ctx.unregisterReceiver(receiver) } }
    }

    // 与 FullscreenClockActivity 淡出底色保持一致：壁纸取色时用主题 surface 渐变，
    // 固定底色时用与窗口背景同色的纯色，避免退出瞬间出现色差。
    val fixedBg = if (dark) Color(0xFF0E0F13) else Color(0xFFF7F8FA)
    val bgBrush = remember(prefs.dialWallpaperBg, colors.surface, colors.surfaceContainer, fixedBg) {
        if (prefs.dialWallpaperBg) {
            Brush.verticalGradient(listOf(colors.surface, colors.surfaceContainer))
        } else {
            Brush.verticalGradient(listOf(fixedBg, fixedBg))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = enterAlpha * exitAlpha }
            .background(bgBrush)
            .pointerInput(locked) {
                if (locked) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val up = waitForUpOrCancellation()
                    if (up != null) {
                        up.consume()
                        toggleBar()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AuroraDial(
            prefs = prefs,
            compact = false,
            frozen = exiting,
            active = active,
            locked = locked,
            batteryPct = if (prefs.dialShowBattery) batteryPct else -1,
            tilt = tilt,
            particles = prefs.dialParticles && !exiting && !locked,
        )
        // 锁定态提示：顶部简洁锁图标 + 常驻解锁按钮，避免用户被困在无法唤醒的状态
        if (locked) {
            Icon(
                imageVector = AppIcons.lock,
                contentDescription = stringResource(R.string.dial_bar_lock),
                tint = if (dark) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.4f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 36.dp)
                    .size(20.dp),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 24.dp, end = 24.dp, bottom = 40.dp)
                .graphicsLayer { alpha = if (locked || barVisible || exiting) barAlpha else 0f },
        ) {
            if (locked) {
                BarButton(
                    icon = AppIcons.check,
                    label = stringResource(R.string.dial_bar_unlock),
                    dark = dark,
                    onClick = { locked = false; barVisible = false; wake() },
                )
            } else {
                BarButton(
                    icon = AppIcons.close,
                    label = stringResource(R.string.dial_bar_exit),
                    dark = dark,
                    onClick = onExitRequest,
                )
                BarButton(
                    icon = AppIcons.settings,
                    label = stringResource(R.string.dial_bar_settings),
                    dark = dark,
                    onClick = onOpenSettings,
                )
                BarButton(
                    icon = AppIcons.lock,
                    label = stringResource(R.string.dial_bar_lock),
                    dark = dark,
                    onClick = { locked = true; wake() },
                )
            }
        }
    }
}

/** 底部控制条按钮：圆形半透明按钮 + 下方小字，带按压态缩放与提亮。 */
@Composable
private fun BarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val pressed = remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(52.dp)
                .graphicsLayer {
                    val scale = if (pressed.value) 0.92f else 1f
                    scaleX = scale
                    scaleY = scale
                }
                .background(
                    color = if (dark) {
                        Color.White.copy(alpha = if (pressed.value) 0.22f else 0.10f)
                    } else {
                        Color.Black.copy(alpha = if (pressed.value) 0.14f else 0.06f)
                    },
                    shape = CircleShape,
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        pressed.value = true
                        waitForUpOrCancellation()
                        pressed.value = false
                    }
                },
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (dark) Color.White else Color.Black,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            color = if (dark) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.6f),
            fontSize = 11.sp,
        )
    }
}

/** 帧循环写入的连续秒/脉冲/旋转/漂移状态，避免每帧重组整个组合树。 */
private class DialMotion {
    var secFloat by mutableFloatStateOf(0f)
    var pulseSmooth by mutableFloatStateOf(0f)
    var timeSec by mutableFloatStateOf(0f)
    var hourFlash by mutableFloatStateOf(0f)
    var rotation by mutableFloatStateOf(0f)
    var drift by mutableFloatStateOf(0f)
}

/**
 * 全屏时钟表盘：外圈刻度 + 秒显示（翻页数字 / 指针扫秒）+ 圆心时间。
 * 连续秒角度、脉冲、粒子时间与整点光效由 [DialMotion] 承载，
 * 用 withFrameNanos 直接更新 Canvas 而不触发组合树重组；
 * 文本 state 只在秒/分/毫秒实际变化时写入（毫秒 30fps 节流）。
 */
@Composable
fun AuroraDial(
    prefs: Prefs,
    compact: Boolean = false,
    frozen: Boolean = false,
    active: Boolean = true,
    locked: Boolean = false,
    batteryPct: Int = -1,
    tilt: Pair<Float, Float> = 0f to 0f,
    particles: Boolean = false,
) {
    val ctx = LocalContext.current
    val isMaterial = LocalUiStyle.current == "material"
    val colors = appColors()
    val dark = run {
        val cs = if (isMaterial) androidx.compose.material3.MaterialTheme.colorScheme else null
        val surface = if (cs != null) cs.surface else top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surface
        surface.luminance() < 0.5f
    }

    val handsMode = prefs.dialHandsMode == 1
    val hmPattern = if (prefs.format.contains("hh") || prefs.format.trim().endsWith("a", true)) "hh:mm" else "HH:mm"
    val suffix = if (hmPattern == "hh:mm") " a" else ""
    val family = remember(prefs.clockFont, prefs.customFontFile) {
        clockComposeFamily(prefs.clockFont, prefs, ctx)
    }
    val weight = when (prefs.clockWeight) {
        "bold" -> FontWeight.Bold
        "light" -> FontWeight.Light
        "medium" -> FontWeight.Medium
        else -> FontWeight.Normal
    }

    var hour by remember { mutableStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) }
    val palettePreset = if (prefs.dialTimePalette == 1) {
        when (hour) {
            in 5..8 -> 2
            in 9..16 -> 1
            in 17..19 -> 3
            else -> 0
        }
    } else prefs.dialPalette
    val auroraTarget = auroraPalette(palettePreset, colors.primary)
    val a0 by animateColorAsState(auroraTarget[0], tween(2000), label = "aurora0")
    val a1 by animateColorAsState(auroraTarget[1], tween(2000), label = "aurora1")
    val a2 by animateColorAsState(auroraTarget[2], tween(2000), label = "aurora2")
    val a3 by animateColorAsState(auroraTarget[3], tween(2000), label = "aurora3")
    val aurora = listOf(a0, a1, a2, a3)
    val trail = prefs.dialTrail.toFloat()
    val ticks = prefs.dialTicks
    val pulseStrength = prefs.dialPulse / 100f
    val secSp = when {
        compact && handsMode -> (prefs.dialSecSize * 0.40f).coerceIn(24f, 40f)
        compact -> prefs.dialSecSize * 0.56f
        handsMode -> prefs.dialSecSize.toFloat().coerceIn(28f, 48f)
        else -> prefs.dialSecSize.toFloat().coerceIn(28f, 72f)
    }
    val secSize = secSp.sp
    // 设置页预览 30fps；锁屏（active=false）时 1fps 只刷秒，保持常亮可见又省电；
    // 前台全屏沿用用户刷新率设置
    val frameMs = when {
        compact -> 33L
        !active -> 1000L
        else -> prefs.dialFrameMs.toLong()
    }
    val simplified = prefs.dialCompactMode > 0
    val showMsFinal = if (simplified) prefs.dialCompactMode == 1 && prefs.dialShowMs else prefs.dialShowMs

    val romanMeasurer = rememberTextMeasurer()
    val motion = remember { DialMotion() }
    val initMs = Clock.now
    var hmText by remember { mutableStateOf(TimeFmt.format(initMs, hmPattern + suffix)) }
    var secText by remember { mutableStateOf(TimeFmt.format(initMs, "ss")) }
    var msText by remember { mutableStateOf(TimeFmt.format(initMs, "SSS")) }
    var dateText by remember { mutableStateOf("") }
    val particleField = remember { ParticleField(28, 4) }

    val wantMotion = prefs.dialRotate || (prefs.dialBurnIn && !compact)
    LaunchedEffect(
        hmPattern, frameMs, frozen, particles, active, pulseStrength,
        prefs.dialHourEffect, prefs.dialShowDate, wantMotion,
        prefs.dialRotate, prefs.dialBurnIn, compact, locked,
    ) {
        if (frozen) return@LaunchedEffect
        var lastMs = 0L
        var lastMsText = 0L
        var lastHalf = 0L
        var lastHourCheck = 0L
        var lastAnimNanos = 0L
        var driftPhase = 0f
        val dateFmt = java.text.SimpleDateFormat("MMM d, EEEE", java.util.Locale.getDefault())
        val dateCal = java.util.Calendar.getInstance()
        val hourCal = java.util.Calendar.getInstance()
        while (true) {
            withFrameNanos { frame ->
                // 所有连续动画（旋转/漂移/脉冲平滑/粒子）与秒文本都并入同一节流，
                // 选 30 FPS 时动画也按 30fps 推进，真正省电；dt 用实际帧间隔计算，速度不变。
                if (frame - lastMs >= frameMs * 1_000_000L) {
                    if (lastAnimNanos == 0L) lastAnimNanos = frame
                    val dtAnim = ((frame - lastAnimNanos).coerceIn(0L, 200_000_000L)) / 1_000_000_000f
                    lastAnimNanos = frame
                    if (active && !locked && wantMotion) {
                        if (prefs.dialRotate) {
                            motion.rotation = (motion.rotation + dtAnim * (360f / 14f)) % 360f
                        }
                        if (prefs.dialBurnIn && !compact) {
                            driftPhase += dtAnim * (PI.toFloat() / 180f)
                            motion.drift = -6f * kotlin.math.cos(driftPhase)
                        } else {
                            motion.drift = 0f
                        }
                    }
                    if (particles && active) particleField.advanceTo(frame)
                    lastMs = frame
                    val now = Clock.nowAt(SystemClock.elapsedRealtime())
                    val inMinute = ((now % 60_000L) + 60_000L) % 60_000L
                    val sec = (inMinute / 1000L).toInt()
                    val milli = (inMinute % 1000L).toInt()
                    motion.secFloat = sec + milli / 1000f
                    motion.timeSec = frame / 1_000_000_000f
                    // 脉冲目标按秒首脉冲、指数衰减，与 tween(400) 手感一致但零重组
                    val pulseTarget = (1f - milli / 1000f) * pulseStrength
                    val alpha = 1f - kotlin.math.exp(-frameMs / 130f)
                    motion.pulseSmooth += (pulseTarget - motion.pulseSmooth) * alpha
                    // 秒数每帧直接比较，秒边界一到立刻翻数字，不再有最多 500ms 的延迟
                    val newSec = if (sec < 10) "0$sec" else sec.toString()
                    if (newSec != secText) {
                        secText = newSec
                        if (prefs.dialHourEffect && newSec == "00") {
                            dateCal.timeInMillis = now
                            if (dateCal.get(java.util.Calendar.MINUTE) == 0) motion.hourFlash = 1f
                        }
                    }
                    // 毫秒文本 30fps 节流；关掉毫秒显示时完全不构造字符串
                    if (showMsFinal && frame - lastMsText >= 33_000_000L) {
                        lastMsText = frame
                        val newMs = if (milli < 10) "00$milli" else if (milli < 100) "0$milli" else milli.toString()
                        if (newMs != msText) msText = newMs
                    }
                    // 时分每半秒刷新；日期按分钟检查一次（跨天才变）
                    if (frame - lastHalf >= 500_000_000L) {
                        lastHalf = frame
                        val newHm = TimeFmt.format(now, hmPattern + suffix)
                        if (newHm != hmText) hmText = newHm
                    }
                    if (frame - lastHourCheck >= 60_000_000_000L) {
                        lastHourCheck = frame
                        hourCal.timeInMillis = now
                        hour = hourCal.get(java.util.Calendar.HOUR_OF_DAY)
                        if (prefs.dialShowDate) {
                            dateCal.timeInMillis = now
                            val ds = dateFmt.format(dateCal.time)
                            if (ds != dateText) dateText = ds
                        }
                    }
                    if (motion.hourFlash > 0f) {
                        motion.hourFlash = (motion.hourFlash - (frameMs / 2000f)).coerceAtLeast(0f)
                    }
                }
            }
        }
    }

    // 连续动画值（脉冲/旋转/漂移/粒子时间）全部在绘制 lambda 内读取，
    // 组合阶段不订阅这些 State，彻底消除每秒 60 次组合重组。

    // 浅色主题下未点亮刻度/数字需要更高对比，否则几乎看不见
    val dimColor = if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.17f)
    val msColor = Color(prefs.millisColor)
    val showHmFinal = if (simplified) prefs.dialCompactMode == 2 && prefs.dialShowHm else prefs.dialShowHm
    val showDateFinal = prefs.dialShowDate && !compact && !simplified
    val ringBase = if (compact) 250.dp else 360.dp
    // 暗色下指针/翻页数字与表盘对比度更明确
    val handColorBase = if (dark) Color.White.copy(alpha = 0.92f) else Color(0xFF16181C).copy(alpha = 0.85f)

    Box(
        modifier = Modifier
            .then(if (!compact) Modifier.fillMaxSize() else Modifier)
            .drawBehind {
                if (!compact) {
                    val rad = size.minDimension * 0.7f
                    val rotationNow = motion.rotation
                    val pulseNow = motion.pulseSmooth
                    val a = (if (prefs.dialRotate) rotationNow else 0f) * (PI / 180f).toFloat()
                    drawRect(
                        Brush.linearGradient(
                            listOf<Color>(aurora[0].copy(alpha = 0.06f), aurora[2].copy(alpha = 0.05f), Color.Transparent),
                            start = Offset(center.x + cos(a) * rad, center.y + sin(a) * rad),
                            end = Offset(center.x - cos(a) * rad, center.y - sin(a) * rad),
                        ),
                    )
                    val glowR = size.minDimension * 0.6f * (0.9f + 0.1f * pulseNow)
                    drawCircle(
                        Brush.radialGradient(
                            listOf<Color>(aurora[0].copy(alpha = 0.10f + 0.06f * pulseNow), aurora[2].copy(alpha = 0.05f), Color.Transparent),
                            center = center, radius = glowR,
                        ),
                        radius = glowR, center = center,
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (particles) {
            AuroraParticles(
                modifier = Modifier.matchParentSize(),
                colors = aurora,
                field = particleField,
                pulse = { motion.pulseSmooth },
                timeSec = { motion.timeSec },
            )
        }
        val cfg = LocalConfiguration.current
        val landscape = !compact && cfg.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val availW = maxWidth
            val availH = maxHeight
            val ringTarget = if (compact) ringBase else {
                val limit = if (landscape) minOf(availW * 0.44f, availH * 0.86f)
                else minOf(availW * 0.92f, availH * 0.86f)
                limit.coerceAtMost(ringBase * 1.35f)
            }
            // 旋转/折叠屏切换时表盘尺寸平滑过渡，避免瞬间跳变
            val ringSize by animateDpAsState(ringTarget, tween(220), label = "ringSize")
            val romanLayouts = DialSkins.rememberRomanLayouts(
                measurer = romanMeasurer,
                radius = with(LocalDensity.current) { ringSize.toPx() / 2f - (if (compact) 10.dp else 18.dp).toPx() },
                density = LocalDensity.current.density,
            )
            Box(
                modifier = Modifier
                    .size(ringSize)
                    .graphicsLayer {
                        val driftNow = motion.drift
                        translationX = driftNow + if (!compact) tilt.first * 14f else 0f
                        translationY = driftNow + if (!compact) tilt.second * 14f else 0f
                        alpha = if (locked && !compact) 0.6f else 1f
                    }
                    .drawBehind {
                        if (motion.hourFlash > 0f && !compact) {
                            drawCircle(
                                Brush.radialGradient(
                                    listOf<Color>(Color.Transparent, aurora[0].copy(alpha = (if (dark) 0.20f else 0.28f) * motion.hourFlash), Color.Transparent),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = size.minDimension / 2f,
                                ),
                                radius = size.minDimension / 2f,
                                center = Offset(size.width / 2f, size.height / 2f),
                            )
                        }
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val radius = size.minDimension / 2f - (if (compact) 10.dp else 18.dp).toPx()
                        val lit = motion.secFloat
                        val tickW = prefs.dialTickWidth.dp.toPx()
                        DialSkins.draw(
                            scope = this, skin = prefs.dialSkin,
                            cx = cx, cy = cy, radius = radius, lit = lit,
                            ticks = ticks, trail = trail, tickW = tickW,
                            dimColor = dimColor, aurora = aurora,
                            romanLayouts = romanLayouts, compact = compact,
                        )
                        if (handsMode) {
                            val handSec = if (frozen) lit else motion.secFloat
                            val handAngle = (-90f + handSec * 6f) * (PI / 180f).toFloat()
                            val handStart = radius * 0.36f   // 从圆心文字外圈起笔，避免针根被时间文字压住
                            val handLen = radius * 0.84f
                            val sx = cx + cos(handAngle) * handStart
                            val sy = cy + sin(handAngle) * handStart
                            val hx = cx + cos(handAngle) * handLen
                            val hy = cy + sin(handAngle) * handLen
                            val handColor = auroraColor(aurora, (handSec / 60f).coerceIn(0f, 1f))
                            // 指针主体用主题对比色保证可读性，尾端光晕仍跟随极光配色
                            drawLine(
                                handColor.copy(alpha = 0.22f), Offset(sx, sy), Offset(hx, hy),
                                strokeWidth = (if (compact) 5f else 8f).dp.toPx(),
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            )
                            drawLine(
                                handColorBase, Offset(sx, sy), Offset(hx, hy),
                                strokeWidth = (if (compact) 2f else 3f).dp.toPx(),
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            )
                            drawCircle(handColor, radius = (if (compact) 3f else 4f).dp.toPx(), center = Offset(sx, sy))
                        } else if (prefs.dialGlow && DialSkins.supportsAuroraExtras(prefs.dialSkin)) {
                            val headAngle = (-90f + lit * (360f / 60f)) * (PI / 180f).toFloat()
                            val hx = cx + cos(headAngle) * radius
                            val hy = cy + sin(headAngle) * radius
                            val headColor = auroraColor(aurora, (lit / 60f).coerceIn(0f, 1f))
                            val dotR = (if (compact) 5.dp else 7.dp).toPx()
                            for (k in 6 downTo 1) {
                                drawCircle(headColor.copy(alpha = 0.05f * k), radius = dotR + k * 2.dp.toPx(), center = Offset(hx, hy))
                            }
                            drawCircle(Color.White, radius = dotR, center = Offset(hx, hy))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.size(ringSize * 0.82f),
                ) {
                    if (handsMode) {
                        if (showDateFinal) {
                            Text(text = dateText, color = if (dark) Color.White.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.55f),
                                fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                        if (showHmFinal) {
                            Text(text = hmText, color = if (dark) Color.White.copy(alpha = 0.65f) else Color.Black.copy(alpha = 0.65f),
                                fontSize = (if (compact) 20 else 26).sp, fontFamily = family,
                                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                        }
                        if (showMsFinal) {
                            Text(text = ".$msText", color = msColor, fontSize = (if (compact) 15 else 20).sp,
                                fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
                        }
                        if (batteryPct >= 0) {
                            Text(text = "$batteryPct%", color = if (dark) Color.White.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.55f),
                                fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                    } else {
                        TimeTexts(hmText, secText, msText, showHmFinal, showMsFinal,
                            dark, secSize, family, weight, msColor, compact,
                            dateText = if (showDateFinal) dateText else "", batteryPct = batteryPct)
                    }
                }
            }
        }
    }
}

/** 时间文字区：时分 / 翻页秒 / 毫秒，竖排居中。 */
@Composable
private fun TimeTexts(
    hmText: String,
    secText: String,
    msText: String,
    showHm: Boolean,
    showMs: Boolean,
    dark: Boolean,
    secSize: androidx.compose.ui.unit.TextUnit,
    family: FontFamily?,
    weight: FontWeight,
    msColor: Color,
    compact: Boolean,
    dateText: String = "",
    batteryPct: Int = -1,
) {
    val hmColor = if (dark) Color.White.copy(alpha = 0.65f) else Color.Black.copy(alpha = 0.65f)
    val subColor = if (dark) Color.White.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.55f)
    val hmSize = (if (compact) 22 else 30).sp
    val msSize = (if (compact) 17 else 24).sp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (dateText.isNotEmpty()) {
            Text(text = dateText, color = subColor, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
        if (showHm) {
            Text(text = hmText, color = hmColor, fontSize = hmSize,
                fontFamily = family, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
        SecondsRow(secText, dark, secSize, family, weight, compact)
        if (showMs) {
            Text(text = ".$msText", color = msColor, fontSize = msSize,
                fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
        }
        if (batteryPct >= 0) {
            Text(text = "$batteryPct%", color = subColor, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

/** 秒位机械翻页卡：十位仅在进位时翻、个位每秒翻，未变化位保持静止。 */
@Composable
private fun SecondsRow(
    secText: String,
    dark: Boolean,
    secSize: androidx.compose.ui.unit.TextUnit,
    family: FontFamily?,
    weight: FontWeight,
    compact: Boolean = false,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)) {
        MechanicalFlipDigit(
            digit = secText.getOrNull(0)?.toString() ?: "0",
            color = if (dark) Color.White else Color(0xFF16181C),
            fontSize = secSize, fontFamily = family, fontWeight = weight,
            dark = dark, compact = compact,
        )
        MechanicalFlipDigit(
            digit = secText.getOrNull(1)?.toString() ?: "0",
            color = if (dark) Color.White else Color(0xFF16181C),
            fontSize = secSize, fontFamily = family, fontWeight = weight,
            dark = dark, compact = compact,
        )
    }
}

/** 按方案返回极光四色；第 0 套用当前主题主色打头。 */
private fun auroraPalette(preset: Int, primary: Color): List<Color> = when (preset) {
    1 -> listOf(Color(0xFF35D6C3), Color(0xFF4FA8FF), Color(0xFF8B6BFF), Color(0xFFC86BFF))
    2 -> listOf(Color(0xFFFFB35C), Color(0xFFFF7A59), Color(0xFFFF5C8A), Color(0xFFFF8FC7))
    3 -> listOf(Color(0xFF5CE1FF), Color(0xFF4F9DFF), Color(0xFF6B8BFF), Color(0xFF9BD8FF))
    else -> listOf(primary, Color(0xFF35D6C3), Color(0xFFB06BFF), Color(0xFFFF6FB5))
}

internal fun auroraColor(colors: List<Color>, t: Float): Color {
    if (colors.isEmpty()) return Color.White
    if (colors.size == 1) return colors[0]
    val x = t.coerceIn(0f, 1f) * (colors.size - 1)
    val i = x.toInt().coerceAtMost(colors.size - 2)
    return lerp(colors[i], colors[i + 1], x - i)
}
