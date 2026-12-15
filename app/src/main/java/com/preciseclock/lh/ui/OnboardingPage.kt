package com.preciseclock.lh.ui

// 首次启动引导，结构为：
// 顶部标题栏 + 右上角关闭，分步推进（按钮翻页，不可横滑），底部「上一步 / 下一步」。
// 首末页是居中的大标题页，中间几步是真正能动手设置的页：
// 隐私与声明（勾选后才放行）、权限检查（读真实状态并提供入口）、展示方式、外观与光效。
// 走完（或右上角关闭）后把 prefs.onboardingShown 置真；该标记只存本机，不进备份。

import android.content.Intent
import android.widget.Toast
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.data.Privacy
import com.preciseclock.lh.overlay.OverlayController
import com.preciseclock.lh.time.ReminderAlarms
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import com.preciseclock.lh.ui.MButton as Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import com.preciseclock.lh.ui.MCardRaw as Card
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * 由翻页位移直接驱动的揭示：visibility 是这一页在视口中的可见度（居中为 1，离开一页为 0）。
 * 用它做逐层入场，好处是每一页都跟着手指/翻页动画连续变化，不会出现「只有前两页有动效」——
 * 那种情况是因为后续页面在翻页动画开始时就被组合了，独立的时间线动画在到达前已经播完。
 * start 用于错开：不同元素用不同阈值，越靠后的元素越晚浮上来。
 */
private fun Modifier.reveal(
    visibility: Float,
    start: Float = 0f,
    translateDp: Float = 0f,
    scaleFrom: Float = 1f
): Modifier {
    val span = 1f - start
    val p = if (span <= 0f) 1f else ((visibility - start) / span).coerceIn(0f, 1f)
    return this.graphicsLayer {
        alpha = p
        if (translateDp != 0f) translationY = (1f - p) * translateDp.dp.toPx()
        if (scaleFrom != 1f) {
            val sc = scaleFrom + (1f - scaleFrom) * p
            scaleX = sc
            scaleY = sc
        }
    }
}

/** 回弹式的弹出感（图标用），轻微过冲，比匀速缩放更「活」。 */
@Composable
private fun popIn(key: Any, delayMs: Int = 0, from: Float = 0.72f): Float {
    val anim = remember(key, delayMs) { Animatable(from) }
    LaunchedEffect(key, delayMs) {
        if (delayMs > 0) delay(delayMs.toLong())
        anim.animateTo(
            1f,
            spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)
        )
    }
    return anim.value
}

/** 引导总步数：欢迎 / 隐私 / 权限 / 展示方式 / 外观 / 完成 */
private const val STEP_COUNT = 6

/** 引导退场淡出时长。 */
private const val EXIT_MS = 420
private const val WELCOME_STEP = 0
private const val PRIVACY_STEP = 1
private const val ENVIRONMENT_STEP = 2
private const val DISPLAY_STEP = 3
private const val LOOK_STEP = 4
private const val FINISH_STEP = 5

@Composable
fun OnboardingOverlay(
    prefs: Prefs,
    onFinish: () -> Unit
) {
    val scheme = appColors()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { STEP_COUNT })

    // 隐私勾选：不落盘，只在本轮引导里作为放行条件
    var privacyAccepted by remember { mutableStateOf(false) }

    // 收尾：整层「上浮 + 轻微放大 + 淡出」离场，再交还主界面。
    // 纯淡出在浅色底上几乎看不出来（引导底与主界面同为 surface 色），所以叠一点位移和缩放，
    // 让结束这一步有明确的收束感，而不是画面直接换掉。
    var closing by remember { mutableStateOf(false) }
    val exit by animateFloatAsState(
        targetValue = if (closing) 1f else 0f,
        animationSpec = tween(durationMillis = EXIT_MS, easing = FastOutSlowInEasing),
        label = "onboardingExit"
    )
    LaunchedEffect(closing) {
        if (closing) {
            delay(EXIT_MS.toLong())
            onFinish()
        }
    }
    fun dismiss() {
        if (!closing) closing = true
    }

    // 允许横滑，但隐私页没勾选时不能滑过去：松手落到后面任意一页就自动弹回去
    LaunchedEffect(pager, privacyAccepted) {
        snapshotFlow { pager.settledPage to pager.isScrollInProgress }
            .collect { (settled, scrolling) ->
                if (!scrolling && !privacyAccepted && settled > PRIVACY_STEP) {
                    pager.animateScrollToPage(PRIVACY_STEP)
                }
            }
    }

    fun goTo(page: Int) {
        scope.launch { pager.animateScrollToPage(page.coerceIn(0, STEP_COUNT - 1)) }
    }

    // 系统返回键按「上一步」逐页回退，只有第一页才等同关闭/跳过引导。
    BackHandler {
        val current = pager.currentPage
        if (current > WELCOME_STEP) goTo(current - 1) else dismiss()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f - exit
                val sc = 1f + 0.07f * exit
                scaleX = sc
                scaleY = sc
            }
            .background(scheme.surface)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = -56.dp.toPx() * exit }
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            OnboardingHeader(
                currentPage = pager.currentPage,
                onClose = { dismiss() }
            )
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val contentMaxWidth = if (maxWidth >= 600.dp) maxWidth * 0.6f else maxWidth
                Column(Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        // 允许左右滑直接翻页；页内元素跟随位移渐显，滑动过程就是动效
                        userScrollEnabled = true,
                        beyondViewportPageCount = 1
                    ) { page ->
                        // 页与页面之间的位移换算成可见度：居中 1，偏出一页 0。
                        // currentPageOffsetFraction 每帧都在变，直接读会触发组合期频繁重组；
                        // 用 derivedStateOf 收敛成「可见度」这一档一档的离散值再往上抛。
                        val offset by remember(page) {
                            derivedStateOf {
                                kotlin.math.abs(
                                    (pager.currentPage - page) + pager.currentPageOffsetFraction
                                )
                            }
                        }
                        OnboardingStep(
                            page = page,
                            maxWidth = contentMaxWidth,
                            visibility = (1f - offset).coerceIn(0f, 1f),
                            prefs = prefs,
                            privacyAccepted = privacyAccepted,
                            onPrivacyAcceptedChange = { privacyAccepted = it }
                        )
                    }
                    OnboardingControls(
                        currentPage = pager.currentPage,
                        nextEnabled = pager.currentPage != PRIVACY_STEP || privacyAccepted,
                        onPrevious = { goTo(pager.currentPage - 1) },
                        onNext = {
                            if (pager.currentPage == STEP_COUNT - 1) dismiss()
                            else goTo(pager.currentPage + 1)
                        }
                    )
                }
            }
        }
    }
}

/** 顶部：非首页显示应用名，右侧常驻关闭（等同跳过）。 */
@Composable
private fun OnboardingHeader(
    currentPage: Int,
    onClose: () -> Unit
) {
    val scheme = appColors()
    val styles = appTextStyles()
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val titleAlpha by animateFloatAsState(
            targetValue = if (currentPage != WELCOME_STEP) 1f else 0f,
            animationSpec = tween(240),
            label = "headerTitle"
        )
        Text(
            text = stringResource(R.string.app_name),
            style = styles.title4,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            modifier = Modifier.graphicsLayer { alpha = titleAlpha }
        )
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onClose) {
            Icon(
                imageVector = AppIcons.close,
                contentDescription = stringResource(R.string.onboarding_close),
                tint = scheme.onSurface
            )
        }
    }
}

@Composable
private fun OnboardingStep(
    page: Int,
    maxWidth: androidx.compose.ui.unit.Dp,
    visibility: Float,
    prefs: Prefs,
    privacyAccepted: Boolean,
    onPrivacyAcceptedChange: (Boolean) -> Unit
) {
    val scheme = appColors()
    val styles = appTextStyles()
    // 首屏（含从关于页重播）是静止组合的，没有翻页位移可依，单独给它一条时间线
    val launch = remember(page) { Animatable(if (page == WELCOME_STEP) 0f else 1f) }
    LaunchedEffect(page) {
        if (page == WELCOME_STEP) {
            launch.animateTo(1f, tween(durationMillis = 560, easing = FastOutSlowInEasing))
        }
    }
    // 首屏取两条线的较小值：冷启动时由时间线驱动，从后面翻回来时由位移驱动，两种情况都有动效
    val progress = if (page == WELCOME_STEP) kotlin.math.min(launch.value, visibility) else visibility
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(Modifier.fillMaxSize().widthIn(max = maxWidth)) {
            if (page == WELCOME_STEP || page == FINISH_STEP) {
                CenteredStep(page, progress)
                return@Column
            }
            Column(
                Modifier
                    .fillMaxSize()
                    // 中间页只做整页淡入，不再分层上移和缩放，动效更简单
                    .reveal(progress, start = 0f)
                    .padding(horizontal = 24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val (icon, titleRes, subtitleRes) = when (page) {
                    PRIVACY_STEP -> Triple(
                        AppIcons.shieldCheck,
                        R.string.onboarding_privacy_title,
                        R.string.onboarding_privacy_subtitle
                    )
                    ENVIRONMENT_STEP -> Triple(
                        AppIcons.settings,
                        R.string.onboarding_env_title,
                        R.string.onboarding_env_subtitle
                    )
                    DISPLAY_STEP -> Triple(
                        AppIcons.screenMirroring,
                        R.string.onboarding_display_title,
                        R.string.onboarding_display_subtitle
                    )
                    else -> Triple(
                        AppIcons.palette,
                        R.string.onboarding_look_title,
                        R.string.onboarding_look_subtitle
                    )
                }
                Spacer(Modifier.height(28.dp))
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier
                        .size(70.dp)
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(titleRes),
                    style = styles.title1,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.reveal(progress, start = 0.18f, translateDp = 18f)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(subtitleRes),
                    style = styles.body1,
                    color = scheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .reveal(progress, start = 0.32f, translateDp = 18f)
                )
                Spacer(Modifier.height(22.dp))
                Column {
                    when (page) {
                        PRIVACY_STEP -> PrivacyPanel(
                            accepted = privacyAccepted,
                            onAcceptedChange = onPrivacyAcceptedChange
                        )
                        ENVIRONMENT_STEP -> EnvironmentPanel()
                        DISPLAY_STEP -> DisplayPanel(prefs = prefs)
                        else -> LookPanel(prefs = prefs)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

/**
 * 应用 logo。与关于页首图同源（R.drawable.app_icon），保证引导页与关于页显示一致；
 * 直接显示位图、不加底框，跟随主题色着色，避免与关于页出现两个不同的图标。
 */
@Composable
private fun WelcomeLogo(modifier: Modifier = Modifier) {
    val scheme = appColors()
    Image(
        painter = painterResource(R.drawable.app_icon),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(scheme.onSurface),
        modifier = modifier.size(116.dp)
    )
}

/** 首末两页：居中的图标 / 应用图标 + 大标题。 */
@Composable
private fun CenteredStep(page: Int, progress: Float) {
    val scheme = appColors()
    val styles = appTextStyles()
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (page == WELCOME_STEP) {
            WelcomeLogo(
                modifier = Modifier.reveal(progress, start = 0f, translateDp = 18f, scaleFrom = 0.9f)
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.reveal(progress, start = 0.22f, translateDp = 20f)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.onboarding_welcome_body),
                style = styles.body1,
                color = scheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .reveal(progress, start = 0.4f, translateDp = 20f)
            )
        } else {
            Icon(
                imageVector = AppIcons.check,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier
                    .size(80.dp)
                    .reveal(progress, start = 0.02f, translateDp = 14f, scaleFrom = 0.88f)
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.onboarding_finish_title),
                style = styles.title1,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.reveal(progress, start = 0.25f, translateDp = 18f)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.onboarding_finish_subtitle),
                style = styles.body1,
                color = scheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .reveal(progress, start = 0.42f, translateDp = 18f)
            )
        }
    }
}

/** 隐私：正文卡片（可滚动）+ 底部勾选，勾选后才允许下一步。 */
@Composable
private fun PrivacyPanel(
    accepted: Boolean,
    onAcceptedChange: (Boolean) -> Unit
) {
    val scheme = appColors()
    val styles = appTextStyles()
    val ctx = LocalContext.current
    val paragraphs = remember { Privacy.paragraphs(ctx).filter { it.isNotBlank() } }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            paragraphs.forEach {
                Text(
                    text = it,
                    style = styles.body2,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Card(modifier = Modifier.fillMaxWidth(), onClick = { onAcceptedChange(!accepted) }) {
        BasicComponent(
            title = stringResource(R.string.onboarding_agree),
            startAction = {
                val fill by animateColorAsState(
                    targetValue = if (accepted) scheme.primary
                    else scheme.surfaceContainer,
                    animationSpec = tween(220),
                    label = "agreeFill"
                )
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(fill),
                    contentAlignment = Alignment.Center
                ) {
                    val checkVis by animateFloatAsState(
                        targetValue = if (accepted) 1f else 0f,
                        animationSpec = spring(
                            dampingRatio = 0.45f,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "agreeCheck"
                    )
                    Icon(
                        imageVector = AppIcons.check,
                        contentDescription = null,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer {
                                alpha = checkVis
                                val sc = 0.4f + 0.6f * checkVis
                                scaleX = sc
                                scaleY = sc
                            },
                        tint = scheme.onPrimary
                    )
                }
            }
        )
    }
}

/** 权限：读真实状态；缺什么就点那行进系统设置，回到本页自动重测。 */
// 引导加电池白名单是悬浮时钟的后台常驻前提，lint 的 Play 政策提示在此不适用
@android.annotation.SuppressLint("BatteryLife")
@Composable
private fun EnvironmentPanel() {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    // 授权在系统设置里完成，从设置返回时页面可能还没重组；监听 ON_RESUME 自增 tick，
    // 让下面四项权限状态随重组自动重测，手动「重新检查」按钮仍保留。
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        val lifecycle = lifecycleOwner.lifecycle
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(tick) { /* 读状态本身在下方组合里完成 */ }

    val notifyOk = remember(tick) { ReminderAlarms.canNotify(ctx) }
    val overlayOk = remember(tick) { Settings.canDrawOverlays(ctx) }
    val alarmOk = remember(tick) { ReminderAlarms.canScheduleExact(ctx) }
    val batteryOk = remember(tick) { ReminderAlarms.batteryUnrestricted(ctx) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PermissionCard(
            title = R.string.onboarding_perm_notify,
            passed = notifyOk,
            onOpen = {
                runCatching {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    )
                }
            }
        )
        PermissionCard(
            title = R.string.onboarding_perm_overlay,
            passed = overlayOk,
            onOpen = {
                runCatching {
                    ctx.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            "package:${ctx.packageName}".toUri()
                        )
                    )
                }
            }
        )
        PermissionCard(
            title = R.string.onboarding_perm_alarm,
            passed = alarmOk,
            onOpen = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                    }
                }
            }
        )
        PermissionCard(
            title = R.string.onboarding_perm_battery,
            passed = batteryOk,
            onOpen = {
                runCatching {
                    ctx.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            .setData("package:${ctx.packageName}".toUri())
                    )
                }
            }
        )
        OnboardingButton(
            onClick = { tick++ },
            enabled = true,
            primary = false,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.onboarding_perm_recheck))
        }
    }
}

@Composable
private fun PermissionCard(
    title: Int,
    passed: Boolean,
    onOpen: () -> Unit
) {
    val scheme = appColors()
    Card(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        BasicComponent(
            title = stringResource(title),
            summary = if (passed) null else stringResource(R.string.onboarding_perm_missing),
            endActions = {
                // 状态翻转时从头弹一下，色也渐变过去，不用整块重绘
                val bounce = popIn(key = passed, from = if (passed) 0.7f else 1f)
                val tint by animateColorAsState(
                    targetValue = if (passed) scheme.primary
                    else scheme.error,
                    animationSpec = tween(240),
                    label = "permTint"
                )
                Icon(
                    imageVector = if (passed) AppIcons.check else AppIcons.close,
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = bounce
                            scaleY = bounce
                        },
                    tint = tint
                )
            }
        )
    }
}

/** 展示方式：三选一，立刻落到配置里（之后回主界面即生效）。 */
@Composable
private fun DisplayPanel(prefs: Prefs) {
    val ctx = LocalContext.current
    val current = when {
        prefs.islandOn && prefs.overlayWindow -> 2
        prefs.islandOn -> 1
        else -> 0
    }

    fun select(index: Int) {
        // 悬浮窗需要系统权限：无权限就只提示、不写 master 开关，
        // 避免引导页绕过授权把 overlayOn 写成 true。只用岛时不依赖悬浮窗权限。
        if (index != 1 && !Settings.canDrawOverlays(ctx)) {
            Toast.makeText(ctx, R.string.home_launch_perm, Toast.LENGTH_SHORT).show()
            return
        }
        prefs.overlayOn = true
        prefs.overlayWindow = index == 0 || index == 2
        prefs.islandOn = index == 1 || index == 2
        runCatching { OverlayController.apply(ctx) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SelectCard(
            title = R.string.onboarding_display_window,
            summary = R.string.onboarding_display_window_sum,
            selected = current == 0,
            onClick = { select(0) }
        )
        SelectCard(
            title = R.string.onboarding_display_island,
            summary = R.string.onboarding_display_island_sum,
            selected = current == 1,
            onClick = { select(1) }
        )
        SelectCard(
            title = R.string.onboarding_display_both,
            summary = R.string.onboarding_display_both_sum,
            selected = current == 2,
            onClick = { select(2) }
        )
        // 浮钮不是展示方式，而是首页的开关入口，所以单独一行，与上面三选一互不干扰
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = stringResource(R.string.onboarding_fab_title),
                summary = stringResource(R.string.onboarding_fab_summary),
                endActions = {
                    Switch(
                        checked = prefs.fabEnabled,
                        onCheckedChange = { prefs.fabEnabled = it }
                    )
                }
            )
        }
    }
}

/** 外观：三种胶囊样式 + 外圈光效开关，选完即生效。 */
@Composable
private fun LookPanel(prefs: Prefs) {
    val ctx = LocalContext.current
    fun applyNow() = runCatching { OverlayController.apply(ctx) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SelectCard(
            title = R.string.overlay_style_pill,
            summary = R.string.appearance_style_pill_summary,
            selected = prefs.overlayStyle == "pill",
            onClick = { prefs.overlayStyle = "pill"; applyNow() }
        )
        SelectCard(
            title = R.string.overlay_style_glass,
            summary = R.string.appearance_style_glass_summary,
            selected = prefs.overlayStyle == "glass",
            onClick = { prefs.overlayStyle = "glass"; applyNow() }
        )
        SelectCard(
            title = R.string.overlay_style_dot,
            summary = R.string.appearance_style_dot_summary,
            selected = prefs.overlayStyle == "dot",
            onClick = { prefs.overlayStyle = "dot"; applyNow() }
        )
    }
    Spacer(Modifier.height(10.dp))
    Card(modifier = Modifier.fillMaxWidth()) {
        BasicComponent(
            title = stringResource(R.string.border_flow_title),
            summary = stringResource(R.string.border_flow_summary),
            endActions = {
                Switch(
                    checked = prefs.borderFlowOn,
                    onCheckedChange = {
                        prefs.borderFlowOn = it
                        applyNow()
                    }
                )
            }
        )
    }
}

/** 单选卡片：右侧选中的打勾，未选留空，避免引入额外的单选控件。 */
@Composable
private fun SelectCard(
    title: Int,
    summary: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scheme = appColors()
    Card(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        BasicComponent(
            title = stringResource(title),
            summary = stringResource(summary),
            endActions = {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    val vis by animateFloatAsState(
                        targetValue = if (selected) 1f else 0f,
                        animationSpec = tween(200),
                        label = "selectCheck"
                    )
                    Icon(
                        imageVector = AppIcons.check,
                        contentDescription = null,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                alpha = vis
                                val sc = 0.5f + 0.5f * vis
                                scaleX = sc
                                scaleY = sc
                            },
                        tint = scheme.primary
                    )
                }
            }
        )
    }
}


/**
 * 底部操作按钮：位置固定，靠「按下微缩 + 可用状态渐亮」给质感。
 * 操作条不位移、不重播入场，只在交互本身上做文章。
 */
@Composable
private fun OnboardingButton(
    onClick: () -> Unit,
    enabled: Boolean,
    primary: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    // 不可用偏暗，转为可用时渐亮，比颜色硬切自然
    val brightness by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.62f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "buttonBrightness"
    )
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        colors = if (primary) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
        modifier = modifier.graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
            alpha = brightness
        },
        content = content
    )
}

/** 底部：上一步 / 下一步，末页变「开始使用」。 */
@Composable
private fun OnboardingControls(
    currentPage: Int,
    nextEnabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    // 按钮区不做入场动画：底部操作条是固定的，
    // 动的是「可用 / 不可用」与文案本身，位置一动不动，翻页时不会闪。
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OnboardingButton(
            onClick = onPrevious,
            enabled = currentPage > 0,
            primary = false,
            modifier = Modifier.weight(1f)
        ) {
            Text(stringResource(R.string.onboarding_previous))
        }
        OnboardingButton(
            onClick = onNext,
            enabled = nextEnabled,
            primary = true,
            modifier = Modifier.weight(1f)
        ) {
            // 只在末页把文案换成「开始使用」，用交叉淡入淡出过渡，长度变化在权重里吸收
            Crossfade(
                targetState = currentPage == STEP_COUNT - 1,
                animationSpec = tween(200),
                label = "nextLabel"
            ) { last ->
                Text(
                    stringResource(
                        if (last) R.string.onboarding_done else R.string.onboarding_next
                    )
                )
            }
        }
    }
}
