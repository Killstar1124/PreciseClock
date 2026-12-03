package com.eta.preciseclock

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.Context
import android.app.AlertDialog
import android.widget.TextView
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.eta.preciseclock.ui.AppSnackbar
import com.eta.preciseclock.ui.rememberShellSelection
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.BuildConfig
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.data.Updater
import com.eta.preciseclock.ui.UpdateDialog
import com.eta.preciseclock.overlay.OverlayController
import com.eta.preciseclock.ui.AboutPage
import com.eta.preciseclock.ui.AppTheme
import com.eta.preciseclock.ui.BackupPage
import com.eta.preciseclock.ui.CreditsPage
import com.eta.preciseclock.ui.FontResult
import com.eta.preciseclock.ui.CustomSourcePage
import com.eta.preciseclock.ui.EventPage
import com.eta.preciseclock.ui.LiquidGlassBottomBar
import com.eta.preciseclock.ui.AppIcons
import com.eta.preciseclock.ui.MainNav
import com.eta.preciseclock.ui.OverlayAppearancePage
import com.eta.preciseclock.ui.OverlayPage
import com.eta.preciseclock.ui.ChangelogPage
import com.eta.preciseclock.ui.OverlayWindowPage
import com.eta.preciseclock.ui.IslandPage
import com.eta.preciseclock.ui.SettingsPage
import com.eta.preciseclock.ui.SyncPage
import com.eta.preciseclock.ui.TextInfoPage
import com.eta.preciseclock.ui.TimePage
import com.eta.preciseclock.ui.TimeSourcePage
import com.eta.preciseclock.ui.rememberFontPicker
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        // 按应用内所选语言包裹上下文；"" 时原样跟随系统
        val lang = Prefs.get(newBase).appLang
        super.attachBaseContext(LocaleHelper.wrap(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 系统启动窗：与首屏同一底色，冷启动不再白屏闪一下
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        showLastCrashIfAny()
        val prefs = Prefs.get(this)
        com.eta.preciseclock.time.Sources.loadCustom(this)
        com.eta.preciseclock.data.Events.load(this)

        // 只用超级岛时不需要悬浮窗权限，所以按「悬浮窗」开关判断
        if (prefs.overlayOn) {
            val needOverlay = prefs.overlayWindow
            val hasOverlay = Settings.canDrawOverlays(this)
            if (!needOverlay || hasOverlay) {
                OverlayController.apply(this)
            }
        }

        val activity = this
        setContent {
            val rev by prefs.revision.collectAsState()
            val mode = remember(rev) { prefs.themeMode }
            val monet = remember(rev) { prefs.monet }
            val scale = remember(rev) { prefs.uiScale }
            AppTheme(mode = mode, monet = monet, uiScale = scale) {
                AppRoot(
                    prefs,
                    onLanguageChanged = { activity.recreate() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // 回到应用里：超级岛先收起，别挡自己的界面
        com.eta.preciseclock.overlay.AppGate.visible = true
        OverlayController.apply(this)
    }

    override fun onStop() {
        super.onStop()
        // 离开应用：超级岛（如果有开）这时才上岛
        com.eta.preciseclock.overlay.AppGate.visible = false
        OverlayController.apply(this)
        if (Prefs.get(this).hideFromRecents) finishAndRemoveTask()
    }
}

/** 上次崩溃的栈直接弹出来，方便把文字发回定位 */
private fun MainActivity.showLastCrashIfAny() {
    val crash = CrashReporter.read(this) ?: return
    CrashReporter.clear(this)
    val tv = TextView(this).apply {
        text = crash
        textSize = 12f
        setPadding(48, 32, 48, 32)
        maxLines = 24
        isVerticalScrollBarEnabled = true
    }
    AlertDialog.Builder(this)
        .setTitle(getString(R.string.crash_title))
        .setView(tv)
        .setPositiveButton(getString(R.string.common_copy)) { _, _ ->
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("crash", crash))
        }
        .setNegativeButton(getString(R.string.common_close), null)
        .show()
}

@Serializable
private enum class AppRoute(@StringRes val titleRes: Int) : NavKey {
    Shell(0),
    Time(R.string.nav_time),
    Event(R.string.route_event),
    Overlay(R.string.nav_display),
    OverlayWindow(R.string.route_overlay_window),
    Island(R.string.route_island),
    OverlayAppearance(R.string.route_appearance),
    Settings(R.string.nav_settings),
    About(R.string.nav_about),
    Sync(R.string.route_sync),
    CustomSource(R.string.route_custom_source),
    TimeSource(R.string.route_time_source),
    Backup(R.string.route_backup),
    Credits(R.string.route_credits),
    Changelog(R.string.route_changelog),
    Privacy(R.string.route_privacy),
}

// 顺序与 MainNav 一致；平级页仅由 Pager 协调，不进入返回栈。
private val rootRoutes = listOf(AppRoute.Time, AppRoute.Overlay, AppRoute.Settings, AppRoute.About)

/**
 * 应用壳层。
 *
 * 层级约定：
 * - 内容层（背景 + 列表）是唯一的 Backdrop 录制来源；
 * - 顶栏、底栏在录制层之外（Scaffold 的 topBar / bottomBar 槽位）采样；
 * - 弹层由 Scaffold 的 MiuixPopupHost 承载，同样在录制层之外。
 */
@Composable
private fun AppRoot(prefs: Prefs, onLanguageChanged: () -> Unit) {
    val ctx = LocalContext.current
    val backStack: NavBackStack = rememberNavBackStack<AppRoute>(AppRoute.Shell)
    val pop: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
    val open: (AppRoute) -> Unit = { destination ->
        if (backStack.last() != destination && destination != AppRoute.Shell) backStack.add(destination)
    }
    var overlayPermitted by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var fontMessage by remember { mutableStateOf<FontResult?>(null) }
    val pickFont = rememberFontPicker(Prefs.get(ctx)) { message ->
        fontMessage = message
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        overlayPermitted = Settings.canDrawOverlays(ctx)
        if (overlayPermitted && prefs.overlayOn) OverlayController.show(ctx)
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 每次启动自动查一次 GitHub Releases：有更新就弹对话框；查不到、被限流、网络异常都静默，
    // 不打扰用户（关于页里的手动「检查更新」仍会把结果写成提示）。
    // 已知的新版本：关闭对话框后仍保留，检查更新行的红点/“有新版本”提示常驻，直到更新或下次检查。
    var knownRelease by remember { mutableStateOf<Updater.Release?>(null) }
    // 当前正在弹出的更新对话框；点「取消」只清这个，不清 knownRelease。
    var dialogRelease by remember { mutableStateOf<Updater.Release?>(null) }
    LaunchedEffect(Unit) {
        if (prefs.autoCheckUpdate) {
            val rel = Updater.latest().getOrNull()
            if (rel != null && Updater.isNewer(rel.tag, BuildConfig.VERSION_NAME)) {
                knownRelease = rel
                dialogRelease = rel
            }
        }
    }

    val requestOverlay: () -> Unit = {
        try {
            overlayLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + ctx.packageName)
                )
            )
        } catch (_: Exception) {
            overlayLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    // 最外层透明 Scaffold：提供 miuix 弹窗宿主（默认 MiuixPopupHost）。
    // OverlayDialog 的状态必须处于某个 Scaffold 子树内才会被宿主收集渲染；此前更新对话框
    // 挂在 AppRoot 里、所有 Scaffold 之外，检测到新版本也只是写进一个无人渲染的空列表，故不弹窗。
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
    ) {
        // One route host. Each entry carries its own chrome, padding, backdrop and scroll owner.
        NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        onBack = pop,
        transition = NavTransitions.MiuixDefault,
        effects = NavDisplayEffects(
            cornerClipRadius = rememberNavSystemCornerRadius(),
            blockInputDuringTransition = true,
        ),
    ) {
        entry<AppRoute> { route ->
            val page: @Composable (AppRoute, androidx.compose.ui.unit.Dp) -> Unit = { entryRoute, bottomSpace ->
                ClockPageFrame(prefs, stringResource(entryRoute.titleRes), bottomSpace, if (entryRoute in rootRoutes) null else pop) {
                    pagePadding, entryScrollBehavior, glassBackdrop ->
                            when (entryRoute) {
                                AppRoute.Shell -> error("Shell is rendered by the pager")
                                AppRoute.Sync -> SyncPage(
                                    prefs = prefs,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior,
                                    onOpenCustomSources = { open(AppRoute.CustomSource) }
                                )
                                AppRoute.TimeSource -> TimeSourcePage(
                                    prefs = prefs,
                                    onAddCustom = { open(AppRoute.CustomSource) },
                                    onOpenSync = { open(AppRoute.Sync) },
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.CustomSource -> CustomSourcePage(
                                    prefs = prefs,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior,
                                    backdrop = glassBackdrop
                                )
                                AppRoute.Credits -> CreditsPage(
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Backup -> BackupPage(
                                    prefs = prefs,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior,
                                )
                                AppRoute.Changelog -> ChangelogPage(
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Privacy -> TextInfoPage(
                                    paragraphs = PRIVACY,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Time -> TimePage(
                                    prefs = prefs,
                                    onOpenSources = { open(AppRoute.TimeSource) },
                                    onOpenEvents = { open(AppRoute.Event) },
                                    overlayPermitted = overlayPermitted,
                                    onRequestOverlay = requestOverlay,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Event -> EventPage(
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Overlay -> OverlayPage(
                                    prefs = prefs,
                                    onOpenWindow = { open(AppRoute.OverlayWindow) },
                                    onOpenIsland = { open(AppRoute.Island) },
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.OverlayWindow -> OverlayWindowPage(
                                    prefs = prefs,
                                    onOpenAppearance = { open(AppRoute.OverlayAppearance) },
                                    overlayPermitted = overlayPermitted,
                                    onRequestOverlay = requestOverlay,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Island -> IslandPage(
                                    prefs = prefs,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.OverlayAppearance -> OverlayAppearancePage(
                                    prefs = prefs,
                                    fontMessage = fontMessage,
                                    onPickFont = pickFont,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Settings -> SettingsPage(
                                    prefs = prefs,
                                    onOpenBackup = { open(AppRoute.Backup) },
                                    onLanguageChanged = onLanguageChanged,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.About -> AboutPage(
                                    prefs = prefs,
                                    onOpenChangelog = { open(AppRoute.Changelog) },
                                    onOpenPrivacy = { open(AppRoute.Privacy) },
                                    onOpenCredits = { open(AppRoute.Credits) },
                                    onNewRelease = { knownRelease = it; dialogRelease = it },
                                    pendingRelease = knownRelease,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                            }
                }
            }
            if (route == AppRoute.Shell) {
                ClockShell(prefs) { index, bottomSpace -> page(rootRoutes[index], bottomSpace) }
            } else {
                page(route, 0.dp)
            }
        }
    }

        UpdateDialog(release = dialogRelease, onDismiss = { dialogRelease = null })
    }
}


/** The shell owns peer selection only; page chrome travels with its own content. */
@Composable
private fun ClockShell(
    prefs: Prefs,
    page: @Composable (Int, androidx.compose.ui.unit.Dp) -> Unit
) {
    val scheme = MiuixTheme.colorScheme
    val pager = rememberPagerState(pageCount = { rootRoutes.size })
    val selection = rememberShellSelection(pager)
    val glassOn = prefs.blurEnabled && Build.VERSION.SDK_INT >= 33
    // 只有「开 / 关」两态：开就是完整液态玻璃（模糊 + 折射），关就退回实色底栏。
    val glassIntensity = 1f
    // 每个页面自己记录一份捕获层（顶栏玻璃已经要用它），底栏直接复用当前选中页的那一份。
    // 这样整个屏幕每帧只录一层离屏纹理；之前 pager 上另挂一层是纯粹的重复开销。
    val pageBackdrops = remember { mutableStateMapOf<Int, LayerBackdrop>() }
    // derivedStateOf：只有当前选中页的捕获层真的换了，外壳才重组。
    // 直接读 map 会被任何一页的写入（哪怕值没变）当成状态变化，进而整条底栏每帧重组。
    val barBackdropState = remember { derivedStateOf { pageBackdrops[selection.selectedIndex] } }
    val barBackdrop = if (glassOn) barBackdropState.value else null
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            SnackbarHost(AppSnackbar.state)
            androidx.compose.runtime.DisposableEffect(Unit) {
                AppSnackbar.attached = true
                onDispose { AppSnackbar.attached = false }
            }
        },
        bottomBar = {
            // Both presentations consume the exact same coordinator. LiquidGlass motion is unchanged.
            Box {
            if (prefs.floatingBar) {
                LiquidGlassBottomBar(
                    backdrop = barBackdrop,
                    selectedIndex = selection.selectedIndex,
                    onSelect = selection::select,
                    // 总开关关闭时整条底栏退回实色玻璃，和 README 的约定一致。
                    blurEnabled = prefs.glassBar && glassOn,
                    intensity = glassIntensity
                )
            } else {
                GlassNavigationBar(
                    items = MainNav.map { GlassNavigationItem(icon = it.icon(), label = stringResource(it.labelRes)) },
                    selectedIndex = selection.selectedIndex,
                    onSelect = selection::select,
                    backdrop = barBackdrop,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
            }
        }
    ) { inner ->
        Box(Modifier.fillMaxSize().background(scheme.surface)) {
            HorizontalPager(
                state = pager,
                overscrollEffect = null,
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                // 把这一页的捕获层注册给底栏（SideEffect 在 ClockPageFrame 里上报）。
                // lambda 必须 remember(index)，否则外壳每次重组都会换一个新的 CompositionLocal
                // 值，导致整页（含捕获层）跟着重组；写 map 前也要比对，值没变就不写。
                val backdropSink = remember(index) {
                    { bd: LayerBackdrop -> if (pageBackdrops[index] !== bd) pageBackdrops[index] = bd }
                }
                CompositionLocalProvider(
                    LocalPageBackdropSink provides backdropSink
                ) {
                    // Pass bottom clearance as scroll content padding, not a clipped opaque strip.
                    page(index, inner.calculateBottomPadding())
                }
            }
        }
    }
}

/**
 * 页面把「自己那份 miuix 捕获层」上报给外壳，底栏据此采样，避免重复录制整屏。
 */
internal val LocalPageBackdropSink = staticCompositionLocalOf<((LayerBackdrop) -> Unit)?> { null }


@Composable
private fun ClockPageFrame(
    prefs: Prefs,
    title: String,
    bottomSpace: androidx.compose.ui.unit.Dp,
    onBack: (() -> Unit)?,
    content: @Composable (PaddingValues, top.yukonga.miuix.kmp.basic.ScrollBehavior, top.yukonga.miuix.kmp.blur.Backdrop?) -> Unit
) {
    val scheme = MiuixTheme.colorScheme
    // 页面可以在顶栏右侧放动作（例如时间源管理的「编辑 / 完成」）
    // 顶栏动作容器：由页面在 content 里写入，顶栏读它
    val topBarActions = androidx.compose.runtime.remember {
        com.eta.preciseclock.ui.TopBarActionsHolder()
    }
    val behavior = MiuixScrollBehavior(rememberTopAppBarState())
    val backdrop = rememberLayerBackdrop(backgroundColor = scheme.surface)
    val glassBackdrop = if (prefs.blurEnabled && Build.VERSION.SDK_INT >= 33) backdrop else null
    // 上报给外壳：底栏直接采样这一层，不再自己录一遍全屏。
    val backdropSink = LocalPageBackdropSink.current
    SideEffect { if (glassBackdrop != null) backdropSink?.invoke(backdrop) }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = config.screenWidthDp >= 840 ||
        (config.screenWidthDp >= 600 && config.screenWidthDp > 0 && config.screenHeightDp.toFloat() / config.screenWidthDp < 1.2f)
    val backIcon: @Composable () -> Unit = {
        if (onBack != null) {
            if (glassBackdrop != null) GlassIconButton(onClick = onBack) {
                Icon(imageVector = AppIcons.back, contentDescription = stringResource(R.string.common_back))
            } else IconButton(onClick = onBack) {
                Icon(imageVector = AppIcons.back, contentDescription = stringResource(R.string.common_back))
            }
        }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            if (glassBackdrop != null) {
                GlassTopAppBar(
                    title = title,
                    largeTitle = title,
                    expandable = !wide,
                    progressiveBlur = true,
                    backdrop = glassBackdrop,
                    scrollBehavior = behavior,
                    navigationIcon = backIcon,
                    actions = { topBarActions.content?.invoke(this) }
                )
            } else {
                TopAppBar(
                    title = title,
                    largeTitle = title,
                    expandable = !wide,
                    scrollBehavior = behavior,
                    navigationIcon = backIcon,
                    actions = { topBarActions.content?.invoke(this) }
                )
            }
        }
    ) { inner ->
        val systemBottom = androidx.compose.foundation.layout.WindowInsets.navigationBars
            .asPaddingValues().calculateBottomPadding()
        val padding = PaddingValues(
            top = inner.calculateTopPadding(),
            bottom = maxOf(inner.calculateBottomPadding(), bottomSpace, systemBottom) + 16.dp
        )
        Box(
            Modifier
                .fillMaxSize()
                // 与外壳同理：不出玻璃时就不录制这一层，省掉每帧一次全屏离屏绘制。
                .then(if (glassBackdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(scheme.surface)
                .background(backgroundBrush(prefs.wallpaper, scheme.surface, scheme.surfaceContainer))
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                com.eta.preciseclock.ui.LocalTopBarActions provides topBarActions
            ) {
                content(padding, behavior, glassBackdrop)
            }
        }
    }
}

/** 背景样式：跟随主题 / 浅灰 / 深灰 / 渐变 */
@Composable
private fun backgroundBrush(
    style: String,
    surface: Color,
    surfaceContainer: Color
): Brush = when (style) {
    "gray" -> Brush.verticalGradient(listOf(surfaceContainer, surface))
    "dark" -> Brush.verticalGradient(
        listOf(Color(0xFF1C1C1E), Color(0xFF101012))
    )
    "gradient" -> Brush.linearGradient(
        listOf(Color(0xFF3B7DF5).copy(alpha = 0.20f), Color(0xFF8E7BFF).copy(alpha = 0.16f))
    )
    else -> Brush.verticalGradient(listOf(surface, surface))
}
private val PRIVACY = listOf(
    "最后更新：2026 年 12 月 1 日",
    "精准时间（PreciseClock，以下简称「本应用」）是一个完全在本机运行的校时与悬浮时钟工具。本应用没有账号体系，不收集、不上传、不出售你的任何个人信息，也不包含广告或统计 SDK。下面是本应用实际会处理的数据与权限，逐项说明。",
    "",
    "一、本应用不收集的信息",
    "· 不收集姓名、手机号、邮箱、身份证件、通讯录、短信、通话记录、位置、相册、剪贴板、应用列表等任何个人信息。",
    "· 不生成设备唯一标识，不做用户画像，不做行为分析，不做崩溃上报。",
    "· 不读取、不记录你在其他应用中的任何内容。悬浮窗与超级岛只显示本应用自己计算出来的时间。",
    "",
    "二、校时产生的网络请求",
    "· 只有当你点击同步，或开启了自动同步时，本应用才会向你选择的时间源发起请求，用于获取该服务器的时间。",
    "· 请求只包含获取时间所必需的标准 HTTP 请求头，不含设备信息、账号信息或任何可用于识别你的内容。",
    "· 时间源地址由你自行选择，包括系统时间（完全不联网）、内置的若干电商与银行公开时间接口，以及你手动添加的自定义地址。",
    "· 与任何网络请求一样，服务器可能记录来源 IP 地址。这部分数据在第三方服务器上产生，本应用既不接收也不保存，其处理方式受该服务器所属方的隐私政策约束。",
    "· 自定义时间源由你填写，请求会直接发往你指定的地址；请只填写你信任的接口。",
    "",
    "三、本地数据存储",
    "· 你的配置（主题、颜色、字号、悬浮窗位置与样式、时间格式、同步间隔、自定义时间源、界面缩放等）以键值形式保存在本应用的私有目录中，其它应用无法读取。",
    "· 这些数据不会上传到任何服务器，也不参与云同步；卸载应用即全部删除。",
    "· 如果你使用「导出配置」，内容会写入系统剪贴板，由你自行决定粘贴到哪里；使用「导入配置」时只读取你主动粘贴的文本。",
    "· 导入自定义字体时，本应用读取你手动选择的那一个字体文件，仅用于渲染时间文字，不扫描、不上传其它文件。",
    "",
    "四、权限用途",
    "· 网络与网络状态（INTERNET / ACCESS_NETWORK_STATE）：仅用于校时请求与判断网络是否可用。",
    "· 显示在其他应用上层（SYSTEM_ALERT_WINDOW）：仅用于把悬浮时钟画在其它应用之上。该权限不具备读取屏幕内容的能力，本应用也不截屏、不录屏、不做无障碍监听。",
    "· 通知（POST_NOTIFICATIONS）：用于超级岛状态展示与前台服务常驻通知。",
    "· 前台服务（FOREGROUND_SERVICE / FOREGROUND_SERVICE_SPECIAL_USE）：在你开启悬浮窗或后台持续校时时保持运行，通知栏会常驻提示，可随时关闭。",
    "· 以上权限均在你主动开启对应功能时申请，可随时在系统设置中撤销；撤销后相关功能停止，其余功能不受影响。",
    "",
    "五、超级岛",
    "· 原生上岛通过系统通知的焦点参数把时间显示在超级岛，本应用只写入自己的时间文本与图标。",
    "· 本应用不读取系统通知内容，不监听其它应用的通知，也不向小米云端上传任何内容。",
    "",
    "六、第三方组件与外部链接",
    "· 「引用项目」中列出的开源库（MiuiX、AndroidLiquidGlass、KernelSU 液态玻璃、HyperIsland ToolKit、AboutLibraries 等）均在本机以代码形式运行，不承担数据收集功能。",
    "· 点击其中的官网链接会跳转到外部浏览器，离开本应用后的访问行为由对应网站的隐私政策约束。",
    "· 本应用不集成统计、广告、推送、崩溃收集类 SDK。",
    "",
    "七、数据共享与安全",
    "· 本应用不向任何第三方出售、出租、转让或披露你的数据。",
    "· 由于不存在上传通道，也就不存在服务器端留存；风险面仅限本机，建议不要 Root 后随意授予本应用之外的其它工具读取私有目录的权限。",
    "",
    "八、未成年人",
    "· 本应用不面向未成年人收集任何信息（事实上不向任何人收集信息），未成年人可在监护人指导下使用。",
    "",
    "九、你的权利",
    "· 查看与修改：所有配置都在应用内可见可改。",
    "· 导出：设置 → 备份与恢复 → 导出配置，可把当前配置复制走。",
    "· 删除：卸载应用即可清除全部本地数据；单个时间源可在「时间源管理」中移除。",
    "",
    "十、免责与精度说明",
    "· 校时结果取决于网络往返延迟与第三方服务器状态，本应用不保证绝对精度；抢购等场景请预留余量。",
    "· 本应用不提供任何形式的交易担保，不对因时间误差导致的后果承担责任。",
    "",
    "十一、政策更新与联系方式",
    "· 本政策随版本更新，变更会体现在本页与更新日志中；若涉及实质变化会在版本说明中单独标注。",
    "· 有任何疑问、数据相关请求或问题反馈，可通过 GitHub（@Killstar1124）的 Issues 联系我们。"
)
