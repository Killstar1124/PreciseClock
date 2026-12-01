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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.OverlayController
import com.eta.preciseclock.ui.AboutPage
import com.eta.preciseclock.ui.AppTheme
import com.eta.preciseclock.ui.BackupPage
import com.eta.preciseclock.ui.CreditsPage
import com.eta.preciseclock.ui.CustomSourcePage
import com.eta.preciseclock.ui.LiquidGlassBottomBar
import com.eta.preciseclock.ui.AppIcons
import com.eta.preciseclock.ui.MainNav
import com.eta.preciseclock.ui.OverlayAppearancePage
import com.eta.preciseclock.ui.OverlayPage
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
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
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

    override fun onCreate(savedInstanceState: Bundle?) {
        // 系统启动窗：与首屏同一底色，冷启动不再白屏闪一下
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        showLastCrashIfAny()
        val prefs = Prefs.get(this)
        com.eta.preciseclock.time.Sources.loadCustom(this)

        // 只用超级岛时不需要悬浮窗权限，所以按「悬浮窗」开关判断
        if (prefs.overlayOn) {
            val needOverlay = prefs.overlayWindow
            val hasOverlay = Settings.canDrawOverlays(this)
            if (!needOverlay || hasOverlay) {
                OverlayController.apply(this)
            }
        }

        setContent {
            val rev by prefs.revision.collectAsState()
            val mode = remember(rev) { prefs.themeMode }
            val monet = remember(rev) { prefs.monet }
            val scale = remember(rev) { prefs.uiScale }
            AppTheme(mode = mode, monet = monet, uiScale = scale) {
                AppRoot(prefs)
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
        .setTitle("上次崩溃记录")
        .setView(tv)
        .setPositiveButton("复制") { _, _ ->
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("crash", crash))
        }
        .setNegativeButton("关闭", null)
        .show()
}

@Serializable
private enum class AppRoute(val title: String) : NavKey {
    Shell(""),
    Time("时间"),
    Overlay("显示"),
    OverlayWindow("悬浮窗"),
    Island("超级岛"),
    OverlayAppearance("外观与样式"),
    Settings("设置"),
    About("关于"),
    Sync("时间源与同步"),
    CustomSource("自定义时间源"),
    TimeSource("时间源管理"),
    Backup("备份与恢复"),
    Credits("引用项目"),
    Changelog("更新日志"),
    Privacy("隐私协议"),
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
private fun AppRoot(prefs: Prefs) {
    val ctx = LocalContext.current
    val backStack: NavBackStack = rememberNavBackStack<AppRoute>(AppRoute.Shell)
    val pop: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
    val open: (AppRoute) -> Unit = { destination ->
        if (backStack.last() != destination && destination != AppRoute.Shell) backStack.add(destination)
    }
    var overlayPermitted by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var fontMessage by remember { mutableStateOf("") }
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
                ClockPageFrame(prefs, entryRoute.title, bottomSpace, if (entryRoute in rootRoutes) null else pop) {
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
                                AppRoute.Changelog -> TextInfoPage(
                                    paragraphs = CHANGELOG,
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
                                    overlayPermitted = overlayPermitted,
                                    onRequestOverlay = requestOverlay,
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
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.About -> AboutPage(

                                    onOpenChangelog = { open(AppRoute.Changelog) },
                                    onOpenPrivacy = { open(AppRoute.Privacy) },
                                    onOpenCredits = { open(AppRoute.Credits) },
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
                    items = MainNav.map { GlassNavigationItem(icon = it.icon, label = it.label) },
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
                Icon(imageVector = AppIcons.back, contentDescription = "返回")
            } else IconButton(onClick = onBack) {
                Icon(imageVector = AppIcons.back, contentDescription = "返回")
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
private val CHANGELOG = listOf(
    "1.25",
    "· 检查更新遇到 GitHub 接口限流（403）时自动改走网页查询，不再直接报错",
    "1.24",
    "· 超级岛的图标与自定义内容样式并回「超级岛」二级页，不再单独进三级页面",
    "1.23",
    "· 悬浮窗、超级岛两个开关不再被首页总开关置灰：随时可改，决定总开关打开后往哪显示",
    "· 关于页「项目」顺序调整：检查更新、GitHub、更新日志、引用项目、隐私协议、问题反馈",
    "1.22",
    "· 显示页拆成两条纯箭头入口：「悬浮窗」「超级岛」各自进二级页设置",
    "· 悬浮窗与超级岛完全独立：不开悬浮窗也能单独开超级岛，互不联动",
    "1.21",
    "· 显示页去掉重复的总开关（总开关留在首页），页面只分「悬浮窗」「超级岛」两块",
    "· 超级岛依附悬浮窗：关掉悬浮窗，岛一起关闭；悬浮窗没开时岛开关不可点",
    "1.20",
    "· 加入崩溃记录：下次启动会弹出上次的崩溃栈，便于定位闪退",
    "1.19",
    "· 「展示目标」拆成「悬浮窗」「超级岛」两个独立开关，可以只开一个，也可以都开",
    "· 超级岛不再一进应用就显示：离开本应用后才上岛，回来自动收起",
    "· 透明穿透样式的 ✕ 移进胶囊右侧，不再挂在胶囊外面的右上角",
    "· 悬浮窗页按「总开关 → 两个去向」重排，文案整体改短、去掉技术词",
    "· 设置页去掉多余提示文字，几处说法统一",
    "1.18",
    "· 透明穿透样式也能关掉了：胶囊右上多了一个 ✕ 小圆点（胶囊本身点不中）",
    "· 前台通知里加了「关闭悬浮窗」按钮，下拉通知栏一键关",
    "1.17",
    "· 「时间格式」现在对超级岛也生效，岛上自动省略毫秒（只到秒）",
    "· 「网络延迟补偿」只对 HTTP 源生效，NTP 源不再被重复补偿",
    "· 「系统」时间源固定第一位，不可拖动、不可移除",
    "· 「检查更新」从设置挪到关于页；版本号改为只从构建配置读一处",
    "· 时间源列表改成整页可拖拽，拖到屏幕边缘会自动滚动",
    "· 删除自定义源时一并清掉它的校准数据；备份里加了格式版本号",
    "· 清理无用的旧配置项与死代码；「顶栏模糊」改名「模糊效果」",
    "1.16",
    "· 自定义岛内容拆成左右两块：左边填文字（图标旁那句），右边填时间格式，各自独立",
    "· 岛上图标缩小并留出边距，胶囊里不再顶到边",
    "1.15",
    "· 「锁定位置」和「移动模式」改为互斥：开一个自动关掉另一个，不再出现两个开关同时生效",
    "· 悬浮窗页按展示目标瘦身：只用超级岛时收起悬浮窗相关的整块设置，反之亦然",
    "· 超级岛图标换成 Material Symbols 圆底图标（时钟 / 日历 / 地球），比自己画的更规整",
    "1.14",
    "· 新增「通知样式」：超级岛图标可选时钟 / 日历 / 地球，也能用自己的图片",
    "· 支持自定义岛内容，按日期格式符输出（如 MM-dd HH:mm:ss），留空显示 Live Clock",
    "1.13",
    "· 设置页「液态玻璃」的收起/展开加入过渡动画：高度从上往下收、透明度同步淡出，和系统设置的观感一致",
    "1.12",
    "· 时间源管理支持长按整行拖拽排序（系统设置风格），顺序实时保存，不再需要上下箭头",
    "1.11",
    "· 设置页跟随系统设置的做法：关掉「悬浮底栏」后，「液态玻璃」那一行自动收起，不再留一条灰掉的项",
    "1.10",
    "· 新增 NTP 时间源：阿里云、腾讯、国家授时中心三家，走 UDP 直连对表，比 HTTP 源更稳",
    "· 设置里新增「检查更新」：从 GitHub Releases 读取最新版本，有新版可直接打开发布页",
    "· 冷启动接入系统启动窗，第一帧不再是白屏",
    "1.09",
    "· 底栏默认态修回 KernelSU 的浅灰胶囊：静止时只有淡淡的灰底和细高光，按压时才放出折射气泡",
    "1.08",
    "· 液态玻璃恢复上游绘制层级：选中胶囊重新覆盖在内容之上，直接对页面和页签内容做折射，和 KernelSU 的一体化放大气泡一致",
    "1.07",
    "· 液态玻璃恢复完整折射强度：选中胶囊改到内容层之下绘制，玻璃底色由灰改回亮，边缘高光常驻",
    "· 时间源管理的编辑按钮换成与返回箭头完全同款的 GlassIconButton（圆形玻璃底 + 边缘高光）",
    "1.06",
    "· 设置里的「玻璃强度」四档改成「液态玻璃」开关：开就是完整液态玻璃，关就退回实色底栏，不再有半吊子档位",
    "· 修复底栏选中态：胶囊不再盖住选中项的图标和文字，选中项以主题色高亮，胶囊外圈常驻一道细高光",
    "· 时间源管理的「编辑 / 完成」改成与返回箭头同款的圆形图标按钮，不再是纯文字",
    "1.04",
    "· 关于页 Hero 改回完全静态：不淡出、不缩放、不改高度，跟着列表自然滚出，修掉上滑被往下推的抽搐",
    "· 去掉滚动时为 Hero 做的高度动画，避免列表每帧重新测量造成掉帧",
    "1.03",
    "· 关于页 Hero 改为「高度一起收」：滚动后图标区随渐隐同步塌缩，不再留下一块空白",
    "· Hero 折叠由离散滚动阈值 + 320ms 缓动驱动，避免高度变化反过来影响滚动偏移的抖动",
    "· 仓库补齐发布工程化，并加入截图与许可证说明",
    "1.02",
    "· 「编辑 / 完成」改用 Miuix 自带的文字按钮，顶栏右侧不再自己画一个可点文本",
    "· 时间源页去掉「可排序」「删除模式」等提示文案，页面只留标题与列表",
    "· 重写完整隐私协议：数据收集范围、校时网络请求、本地存储、六项权限用途、超级岛、第三方组件、权利与免责",
    "· 清理测试性内容：自定义时间源页移除「测试第一个」按钮与测试结果区",
    "1.01",
    "· 图标换成 Material Symbols Rounded 整套：圆角填充、粗细统一，不再混用 Miuix 的 linear 与字体类图标",
    "· 设置页填充：主题、Monet、页面背景、界面缩放、悬浮底栏、玻璃强度、顶栏模糊全部就地可调",
    "· 取消「主题」二级页，少一层跳转，设置与外观相关项集中在一页",
    "1.00",
    "· 超级岛改为原生接入：直接写 focus 参数，跳过多一层模块转发，刷新更快（岛上只显示到秒）",
    "· 悬浮窗新增三种样式：透明穿透胶囊 / 深色玻璃胶囊 / 点阵数字（5×7 点阵，毫秒单独缩排）",
    "· 新增「外观与样式」二级页：样式、字号、字体、背景色、文字色集中在一处",
    "· 新增「时间源管理」二级页：所有时间源可排序，右上角「编辑」进入删除模式",
    "· 时间源顺序与隐藏状态持久化，列表展示顺序即设置顺序",
    "· 去掉设置页与时间页重复的时间源入口，同步参数统一从时间源页进入",
    "· 图标统一改为 Miuix 官方图标库，按语义分配，避免一屏里反复出现同一个图标",
    "· 液态玻璃底栏与顶栏：页面捕获层复用、按选中页派生，减少重组（仍为上游完整折射参数）"
)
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
