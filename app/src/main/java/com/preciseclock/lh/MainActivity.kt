package com.preciseclock.lh

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.Context
import android.app.AlertDialog
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.preciseclock.lh.ui.AppSnackbar
import com.preciseclock.lh.ui.FabButtonIcon
import com.preciseclock.lh.ui.fabShape
import com.preciseclock.lh.ui.fabTintColor
import com.preciseclock.lh.ui.rememberShellSelection
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.preciseclock.lh.R
import com.preciseclock.lh.BuildConfig
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.data.Privacy
import com.preciseclock.lh.data.Updater
import com.preciseclock.lh.ui.UpdateDialog
import com.preciseclock.lh.overlay.OverlayController
import com.preciseclock.lh.ui.AboutPage
import com.preciseclock.lh.ui.AppTheme
import com.preciseclock.lh.ui.BackupPage
import com.preciseclock.lh.ui.CreditsPage
import com.preciseclock.lh.ui.FontResult
import com.preciseclock.lh.ui.CustomSourcePage
import com.preciseclock.lh.ui.EventPage
import com.preciseclock.lh.ui.FabPage
import com.preciseclock.lh.ui.LiquidGlassBottomBar
import com.preciseclock.lh.ui.AppIcons
import com.preciseclock.lh.ui.LaunchFab
import com.preciseclock.lh.ui.toggleOverlayFromApp
import com.preciseclock.lh.ui.isOverlayEffectivelyRunning
import com.preciseclock.lh.ui.MainNav
import com.preciseclock.lh.ui.OnboardingOverlay
import com.preciseclock.lh.ui.OverlayAppearancePage
import com.preciseclock.lh.ui.OverlayPage
import com.preciseclock.lh.ui.VisualCustomPage
import com.preciseclock.lh.ui.ChangelogPage
import com.preciseclock.lh.ui.DonorsPage
import com.preciseclock.lh.ui.OverlayWindowPage
import com.preciseclock.lh.ui.IslandPage
import com.preciseclock.lh.ui.SettingsPage
import com.preciseclock.lh.ui.ThemePageHost
import com.preciseclock.lh.ui.PoetryPage
import com.preciseclock.lh.ui.SyncPage
import com.preciseclock.lh.ui.TextInfoPage
import com.preciseclock.lh.ui.TimePage
import com.preciseclock.lh.ui.TimeSourcePage
import com.preciseclock.lh.ui.rememberFontPicker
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
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.core.net.toUri

class MainActivity : ComponentActivity() {

    /** 通知点进来的「打开某条事件」请求：冷启动读 onCreate 的 Intent，热启动走 onNewIntent。 */
    private fun consumeOpenIntent(intent: Intent?) {
        val id = intent?.getStringExtra(com.preciseclock.lh.data.OpenRequest.EXTRA) ?: return
        // 清掉，避免下次从桌面图标进入又跳一次事件页
        intent.removeExtra(com.preciseclock.lh.data.OpenRequest.EXTRA)
        com.preciseclock.lh.data.OpenRequest.eventId.value = id
    }

    /** 全屏时钟「设置」直达请求：必须是 Compose State，onNewIntent 写入后才能触发 setContent 重组。 */
    private val pendingOpenDialSettings = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenIntent(intent)
        if (intent.getBooleanExtra(FullscreenClockActivity.EXTRA_OPEN_DIAL_SETTINGS, false)) {
            intent.removeExtra(FullscreenClockActivity.EXTRA_OPEN_DIAL_SETTINGS)
            pendingOpenDialSettings.value = true
        }
    }

    /** 启动窗动画最短展示到这个单调时刻；记在 attachBaseContext，贴近系统开始绘制启动窗的时间。 */
    private var splashReadyElapsed = 0L

    override fun attachBaseContext(newBase: Context) {
        // 系统启动窗 AVD 从绘制时就开始播，计时放在 Activity 最早入口，
        // 避免从 onCreate 起算导致「动画播完还静止一两百毫秒」。
        splashReadyElapsed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.os.SystemClock.elapsedRealtime() + 320L
        } else 0L
        // 启动遮罩只跟随系统深浅色（DayNight 资源 + Monet），不按应用内主题覆盖。
        // 按应用内所选语言包裹上下文；"" 时原样跟随系统。
        // 这里在 onCreate 之前跑，出错同样会「一打开就崩」，所以每一步都兜住：
        // 取不到语言就用系统语言，包裹失败就用原 Context。
        val lang = runCatching { Prefs.get(newBase).appLang }.getOrDefault("")
        super.attachBaseContext(
            runCatching { LocaleHelper.wrap(newBase, lang) }.getOrDefault(newBase)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 系统启动窗：与首屏同一底色，冷启动不再白屏闪一下（放 super 之前，符合 SplashScreen 的调用约定）。
        // 首屏常比 320ms 动画先就绪，提前撤窗会让指针扫入归位只播一半；API31+ 用
        // keepOnScreenCondition 保底撑到动画播完，API<31 无 AVD 动画则首屏就绪即退。
        runCatching {
            val splash = installSplashScreen()
            if (splashReadyElapsed > 0L) {
                splash.setKeepOnScreenCondition {
                    android.os.SystemClock.elapsedRealtime() < splashReadyElapsed
                }
            }
        }.onFailure { CrashReporter.note(this, "MainActivity/splash", it) }
        super.onCreate(savedInstanceState)
        // 开屏这段整体兜住：坏在这里以前就是「一打开就闪退」，连日志都看不到。
        // 现在出错就把栈直接铺在界面上，并且落盘，用户复制或截图就能把现场发回来。
        runCatching { boot() }
            .onFailure {
                CrashReporter.note(this, "MainActivity/onCreate", it)
                showCrashScreen(it)
            }
    }

    private fun boot() {
        // 开机 / 更新后挂的那条「点一下恢复」提示，正常进来就收掉
        com.preciseclock.lh.time.BootReceiver.dismissRecoverHint(this)
        // 连崩两次以上就不再照原样往沟里开：先给一个纯系统控件的安全界面，
        // 能看栈、能重置设置，保证用户不会被一个打不开的应用锁死。
        if (CrashReporter.crashCount(this) >= 2) {
            showSafeMode()
            return
        }
        enableEdgeToEdge()
        // 与 KSU 一致：Q+ 关闭导航栏对比度强制，避免系统给底栏加一层灰底
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        showLastCrashIfAny()
        consumeOpenIntent(intent)
        val prefs = Prefs.get(this)
        // 启动窗退场后再做非首屏必需的初始化（自定义时间源 / 事件 / 悬浮窗恢复），
        // 让首屏更快绘制，splash → 主界面过渡更顺；这些工作仍在 UI 线程，
        // 但不再阻塞 installSplashScreen 的退出条件。
        window.decorView.post {
            runCatching {
                com.preciseclock.lh.time.Sources.loadCustom(this)
                com.preciseclock.lh.data.Events.load(this)
                // 只用超级岛时不需要悬浮窗权限，所以按「悬浮窗」开关判断
                if (prefs.overlayOn) {
                    val needOverlay = prefs.overlayWindow
                    val hasOverlay = Settings.canDrawOverlays(this)
                    if (!needOverlay || hasOverlay || prefs.islandOn) {
                        OverlayController.apply(this)
                    }
                }
            }.onFailure { CrashReporter.note(this, "MainActivity/postInit", it) }
        }

        val activity = this
        setContent {
            val rev by prefs.revision.collectAsState()
            val mode = remember(rev) { prefs.themeMode }
            val monet = remember(rev) { prefs.monet }
            val scale = remember(rev) { prefs.uiScale }
            val style = remember(rev) { prefs.uiStyle }
            val amoled = remember(rev) { prefs.amoled }
            val accentSeed = remember(rev) { prefs.accentSeed }
            val colorSpec = remember(rev) { prefs.colorSpec }
            val paletteStyle = remember(rev) { prefs.paletteStyle }
            // uiStyle 切换（Miuix ↔ Material）时 AppTheme 分支结构变化，
            // 若 AppRoot 是其直接子节点会被当作新节点重建，导致导航栈归零、跳回首页。
            // 把 backStack 提到 Activity 级保存，切换风格时仍是同一个实例，留在当前页。
            val openDialSettings = intent?.getBooleanExtra(
                FullscreenClockActivity.EXTRA_OPEN_DIAL_SETTINGS, false
            ) == true
            val rootBackStack = rememberNavBackStack<AppRoute>(
                if (openDialSettings) AppRoute.VisualCustom else AppRoute.Shell
            )
            AppTheme(
                mode = mode, monet = monet, uiScale = scale, uiStyle = style,
                amoled = amoled, accentSeed = accentSeed, colorSpec = colorSpec,
                paletteStyle = paletteStyle
            ) {
                if (openDialSettings) {
                    intent?.removeExtra(FullscreenClockActivity.EXTRA_OPEN_DIAL_SETTINGS)
                }
                AppRoot(
                    prefs,
                    backStack = rootBackStack,
                    pendingDialSettings = pendingOpenDialSettings.value,
                    onDialSettingsConsumed = { pendingOpenDialSettings.value = false },
                    onLanguageChanged = { activity.recreate() }
                )
            }
        }
        // 正常跑到这里、并稳定几秒，才认为这次启动是健康的，清掉连崩计数
        window.decorView.postDelayed({ CrashReporter.markHealthy(this) }, 3000L)
    }

    /**
     * 启动失败时的兜底界面：不加载 Compose、不碰主题、只读异常本身。
     * 外观交给 [CrashUi]（纯系统控件手绘卡片），构建失败再退到最朴素的整屏文本。
     */
    private fun showCrashScreen(t: Throwable) {
        val stack = t.stackTraceToString()
        val built = runCatching {
            CrashUi.build(
                this,
                CrashUi.Glyph.WARNING,
                getString(R.string.crash_screen_title),
                CrashUi.why(t),
                stack,
                getString(R.string.crash_auto_saved),
                listOf(
                    CrashUi.Action(getString(R.string.crash_copy), CrashUi.Kind.PRIMARY) {
                        CrashUi.copy(this, stack)
                    },
                    CrashUi.Action(getString(R.string.crash_share), CrashUi.Kind.TONAL) {
                        CrashUi.share(this, stack)
                    },
                    CrashUi.Action(getString(R.string.crash_close), CrashUi.Kind.TEXT) { finish() },
                ),
            )
        }
        built.onSuccess { setContentView(it) }.onFailure {
            CrashReporter.note(this, "MainActivity/crashScreen", it)
            val tv = TextView(this).apply {
                text = stack
                textSize = 11f
                setTextIsSelectable(true)
                setPadding(48, 48, 48, 48)
            }
            setContentView(ScrollView(this).apply { addView(tv) })
        }
    }

    /**
     * 安全模式界面：同样只用系统控件，不加载 Compose / 主题 / 设置里的任何东西。
     * 四条出路——把日志发我、看完整日志、直接重置成默认设置、或清掉计数再试一次正常界面。
     */
    private fun showSafeMode() {
        val count = CrashReporter.crashCount(this)
        val text = CrashReporter.readAll(this)
        val built = runCatching {
            CrashUi.build(
                this,
                CrashUi.Glyph.WARNING,
                getString(R.string.crash_safe_title),
                getString(R.string.crash_safe_sub, count),
                text,
                getString(R.string.crash_auto_saved),
                listOf(
                    CrashUi.Action(getString(R.string.crash_copy), CrashUi.Kind.PRIMARY) {
                        CrashUi.copy(this, text)
                    },
                    CrashUi.Action(getString(R.string.crash_share), CrashUi.Kind.TONAL) {
                        CrashUi.share(this, text)
                    },
                    CrashUi.Action(getString(R.string.crash_open_log), CrashUi.Kind.TEXT) {
                        startActivity(Intent(this, CrashLogActivity::class.java))
                    },
                    CrashUi.Action(getString(R.string.crash_reset), CrashUi.Kind.TEXT_DANGER) {
                        runCatching { Prefs.get(this).resetAll() }
                            .onFailure { CrashReporter.note(this, "safe/reset", it) }
                        CrashReporter.markHealthy(this)
                        recreate()
                    },
                    CrashUi.Action(getString(R.string.crash_retry), CrashUi.Kind.TEXT) {
                        CrashReporter.markHealthy(this)
                        recreate()
                    },
                ),
            )
        }
        built.onSuccess { setContentView(it) }.onFailure {
            CrashReporter.note(this, "MainActivity/safeMode", it)
            val tv = TextView(this).apply {
                this.text = text
                textSize = 11f
                setTextIsSelectable(true)
                setPadding(48, 48, 48, 48)
            }
            setContentView(ScrollView(this).apply { addView(tv) })
        }
    }

    override fun onStart() {
        super.onStart()
        // 回到前台：把可见性闸门打开（悬浮窗靠它决定显示/隐形），超级岛本身常驻不再停起
        com.preciseclock.lh.overlay.AppGate.visible = true
        com.preciseclock.lh.overlay.RuntimeState.appVisible = true
        // 直接同步一次可见性，别等服务的下一轮 tick（秒级 tick 会让收起慢半拍）。
        // rebuild=false：前后台切换只改 VISIBLE/INVISIBLE，绝不重建窗口——
        // 刚 addView 未 attach 时重建判断会误判掉挂载，导致切页闪屏。
        com.preciseclock.lh.overlay.OverlayService.syncGateNow(rebuild = false)
        // 用户在系统设置里撤销/重新授予悬浮窗权限后返回，Compose 的 remember 不会重算；
        // 这里把最新权限回写进 Prefs 的 present 状态，浮钮与开关随即重组刷新。
        Prefs.get(this).overlayPermittedPresent.value = Settings.canDrawOverlays(this)
        OverlayController.apply(this)
        com.preciseclock.lh.overlay.IslandService.refreshGate()
    }

    override fun onStop() {
        super.onStop()
        // 退到后台：关掉闸门让悬浮窗露出；超级岛服务已在跑，不需要在这里再拉
        com.preciseclock.lh.overlay.AppGate.visible = false
        com.preciseclock.lh.overlay.RuntimeState.appVisible = false
        // 同样立刻把胶囊放出来，不等后台拉起服务的回调；只同步可见性，不重建窗口。
        com.preciseclock.lh.overlay.OverlayService.syncGateNow(rebuild = false)
        OverlayController.apply(this)
        com.preciseclock.lh.overlay.IslandService.refreshGate()
        // 刚激活事件就立刻退出时，服务可能还没走完 onCreate，refreshGate 会静默跳过。
        // 延迟补一次，保证岛最终显示当前倒计时。
        window.decorView.postDelayed({
            com.preciseclock.lh.overlay.IslandService.refreshGate()
        }, 600L)
        // 「隐藏最近任务」只在悬浮窗/岛确实在运行时才销毁任务：
        // 否则用户还没开始用悬浮窗，普通切后台也会被销毁、点回来变冷启动、状态全丢。
        val p = Prefs.get(this)
        val overlayActive = p.overlayOn && Settings.canDrawOverlays(this)
        if (p.hideFromRecents && overlayActive) finishAndRemoveTask()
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
        .setNeutralButton(getString(R.string.about_log_send)) { _, _ ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, crash)
            }
            runCatching {
                startActivity(Intent.createChooser(send, getString(R.string.about_log_title)))
            }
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
    Fab(R.string.route_fab),
    Island(R.string.route_island),
    OverlayAppearance(R.string.route_appearance),
    VisualCustom(R.string.route_visual_custom),
    Settings(R.string.nav_settings),
    Theme(R.string.settings_theme),
    About(R.string.nav_about),
    Sync(R.string.route_sync),
    CustomSource(R.string.route_custom_source),
    TimeSource(R.string.route_time_source),
    Backup(R.string.route_backup),
    Poetry(R.string.route_poetry),
    Credits(R.string.route_credits),
    Changelog(R.string.route_changelog),
    Donors(R.string.donation_list),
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
private fun AppRoot(
    prefs: Prefs,
    backStack: NavBackStack,
    pendingDialSettings: Boolean = false,
    onDialSettingsConsumed: () -> Unit = {},
    onLanguageChanged: () -> Unit,
) {
    val ctx = LocalContext.current
    // 首页列表状态提升到壳层：进入全屏时钟前可读取滚动偏移，返回时由 TimePage 还原。
    val homeListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pop: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
    // 订阅 prefs：横移返回开关与手势模式改变时要重建 NavDisplay entry（KSU 同样在 builder 外读取）。
    val navPrefsRev by prefs.revision.collectAsState()
    val layoutDirection = LocalLayoutDirection.current
    val swipeDismiss = remember(navPrefsRev, layoutDirection) {
        if (prefs.enableSwipeDismiss) {
            if (layoutDirection == LayoutDirection.Rtl) NavSwipeDirection.RightToLeft
            else NavSwipeDirection.LeftToRight
        } else NavSwipeDirection.None
    }
    val open: (AppRoute) -> Unit = { destination ->
        if (destination in backStack) {
            // 已在栈中：退回到该页（移除它之上的页），不再重复压栈。
            // Shell 在栈底（idx=0）时命中这里，只移除其上所有子页，保留唯一的 Shell 实例，
            // pager / 页签 / 滚动位置都不会丢；也不会出现 [Shell,A,Shell] 的重复 entry。
            val idx = backStack.indexOf(destination)
            while (backStack.size > idx + 1) backStack.removeLastOrNull()
        } else {
            backStack.add(destination)
        }
    }
    // 全屏时钟「设置」直达（热启动）：保留原返回栈与首页滚动位置，只把设置页压栈
    LaunchedEffect(pendingDialSettings) {
        if (pendingDialSettings) {
            onDialSettingsConsumed()
            open(AppRoute.VisualCustom)
        }
    }
    // 通知 / 岛要求打开事件页：消费一次就置空，避免反复跳转
    val openEventId by com.preciseclock.lh.data.OpenRequest.eventId.collectAsState()
    var focusedEventId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(openEventId) {
        if (!openEventId.isNullOrBlank()) {
            focusedEventId = openEventId
            open(AppRoute.Event)
            com.preciseclock.lh.data.OpenRequest.eventId.value = null
        }
    }

    // 与 Prefs 里 Activity 可写的权限状态绑定：onStart 回写后自动重组，
    // 系统设置里撤销权限再返回，浮钮立刻翻成"未运行"。
    val overlayPermitted by prefs.overlayPermittedPresent
    // 授权设置页是独立 Activity：它在前台时本页暂停，setContent 不重组。
    // 回到本页时根据最新权限状态强制重组一次，浮钮/开关才会翻状态。
    androidx.compose.runtime.LaunchedEffect(overlayPermitted) { /* 订阅即触发重组 */ }
    // 本轮「点开启但无权限」的请求标记：授权回调据此决定是否真正开悬浮窗，
    // 避免拒绝授权后开关仍被写成 true（假开启）。
    var overlayStartPending by remember { mutableStateOf(false) }
    var fontMessage by remember { mutableStateOf<FontResult?>(null) }
    val pickFont = rememberFontPicker(Prefs.get(ctx)) { message ->
        fontMessage = message
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        prefs.overlayPermittedPresent.value = Settings.canDrawOverlays(ctx)
        if (overlayStartPending) {
            overlayStartPending = false
            if (overlayPermitted) {
                com.preciseclock.lh.ui.openOverlayNow(ctx, prefs)
            } else {
                // 拒绝授权：确保开关不被假开启。
                prefs.overlayOn = false
            }
        } else if (prefs.overlayOn) {
            // 恢复当前已启用的显示通道，但不要清除悬浮窗 ✕ 按钮记录的临时收起状态。
            OverlayController.apply(ctx)
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { prefs.notifAsked = true }

    // 通知权限只主动问一次：被拒后系统就不会再弹对话框，反复请求既没用也打扰；
    // 之后由事件页的横幅把用户引到系统通知设置里改。
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !prefs.notifAsked &&
            !com.preciseclock.lh.time.ReminderAlarms.canNotify(ctx)
        ) {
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
        overlayStartPending = true
        try {
            overlayLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    "package:${ctx.packageName}".toUri()
                )
            )
        } catch (_: Exception) {
            overlayLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    // 最外层透明 Scaffold：提供 miuix 弹窗宿主（默认 MiuixPopupHost）。
    // OverlayDialog 的状态必须处于某个 Scaffold 子树内才会被宿主收集渲染；此前更新对话框
    // 挂在 AppRoot 里、所有 Scaffold 之外，检测到新版本也只是写进一个无人渲染的空列表，故不弹窗。
    Box(Modifier.fillMaxSize()) {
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
        entry<AppRoute>(swipeDismiss = swipeDismiss) { route ->
            val page: @Composable (AppRoute, androidx.compose.ui.unit.Dp) -> Unit = { entryRoute, bottomSpace ->
                ClockPageFrame(
                    prefs = prefs,
                    title = stringResource(entryRoute.titleRes),
                    bottomSpace = bottomSpace,
                    onBack = if (entryRoute in rootRoutes) null else pop,
                    onHome = if (entryRoute in rootRoutes) null else { { open(AppRoute.Shell) } },
                ) {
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
                                AppRoute.Donors -> DonorsPage(
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Privacy -> TextInfoPage(
                                    paragraphs = remember { Privacy.paragraphs(ctx) },
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Time -> TimePage(
                                    prefs = prefs,
                                    onOpenSources = { open(AppRoute.TimeSource) },
                                    onOpenEvents = { open(AppRoute.Event) },
                                    onOpenFullscreen = {
                                        // 离开前记下滚动位置，返回时还原（含进程被杀的兜底）。
                                        prefs.saveHomeScroll(homeListState.firstVisibleItemIndex, homeListState.firstVisibleItemScrollOffset)
                                        runCatching {
                                            ctx.startActivity(
                                                android.content.Intent(ctx, FullscreenClockActivity::class.java)
                                            )
                                        }
                                    },
                                    overlayPermitted = overlayPermitted,
                                    onRequestOverlay = requestOverlay,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior,
                                    listState = homeListState,
                                )
                                AppRoute.Event -> EventPage(
                                    focusEventId = focusedEventId,
                                    onFocusConsumed = { focusedEventId = null },
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Overlay -> OverlayPage(
                                    prefs = prefs,
                                    onOpenWindow = { open(AppRoute.OverlayWindow) },
                                    onOpenIsland = { open(AppRoute.Island) },
                                    onOpenFab = { open(AppRoute.Fab) },
                                    onOpenVisual = { open(AppRoute.VisualCustom) },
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
                                AppRoute.Fab -> FabPage(
                                    prefs = prefs,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior,
                                    overlayPermitted = overlayPermitted,
                                    onRequestOverlay = requestOverlay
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
                                AppRoute.VisualCustom -> VisualCustomPage(
                                    prefs = prefs,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Poetry -> PoetryPage(
                                    prefs = prefs,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                AppRoute.Settings -> SettingsPage(
                                    prefs = prefs,
                                    onOpenBackup = { open(AppRoute.Backup) },
                                    onOpenPoetry = { open(AppRoute.Poetry) },
                                    onOpenTheme = { open(AppRoute.Theme) },
                                    onLanguageChanged = onLanguageChanged,
                                    onNewRelease = { knownRelease = it; dialogRelease = it },
                                    pendingRelease = knownRelease,
                                    onAutoCheckChange = { prefs.autoCheckUpdate = it },
                                    autoCheckUpdate = prefs.autoCheckUpdate,
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                                // 主题页自带顶栏，在 entry 分支单独渲染（见下方 route == AppRoute.Theme）。
                                AppRoute.Theme -> error("Theme is rendered by its own host")
                                AppRoute.About -> AboutPage(
                                    prefs = prefs,
                                    onOpenChangelog = { open(AppRoute.Changelog) },
                                    onOpenPrivacy = { open(AppRoute.Privacy) },
                                    onOpenCredits = { open(AppRoute.Credits) },
                                    onOpenDonors = { open(AppRoute.Donors) },
                                    contentPadding = pagePadding,
                                    scrollBehavior = entryScrollBehavior
                                )
                            }
                }
            }
            if (route == AppRoute.Theme) {
                // KSU 的主题页自带顶栏（Miuix GlassTopAppBar / Material LargeFlexibleTopAppBar），
                // 作为独立 entry 渲染，不再套 ClockPageFrame，避免两层顶栏叠加导致标题错位。
                com.preciseclock.lh.ui.ThemePageHost(
                    prefs = prefs, onBack = pop,
                    onHome = { open(AppRoute.Shell) },
                )
            } else if (route == AppRoute.Shell) {
                ClockShell(
                    prefs = prefs,
                    overlayPermitted = overlayPermitted,
                    onRequestOverlay = requestOverlay,
                    onOpenAppearance = { open(AppRoute.OverlayAppearance) }
                ) { index, bottomSpace -> page(rootRoutes[index], bottomSpace) }
            } else {
                page(route, 0.dp)
            }
        }
    }

        UpdateDialog(release = dialogRelease, onDismiss = { dialogRelease = null })
    }

        // 首次启动引导：未走完时全屏覆盖在主界面与弹窗之上；走完即置标记，不再显示。
        if (!prefs.onboardingShown) {
            OnboardingOverlay(
                prefs = prefs,
                onFinish = { prefs.onboardingShown = true }
            )
        }
    }
}


/** The shell owns peer selection only; page chrome travels with its own content. */
@Composable
private fun ClockShell(
    prefs: Prefs,
    overlayPermitted: Boolean,
    onRequestOverlay: () -> Unit,
    onOpenAppearance: () -> Unit,
    page: @Composable (Int, androidx.compose.ui.unit.Dp) -> Unit
) {
    val scheme = MiuixTheme.colorScheme
    val activityCtx = LocalContext.current
    // 订阅 prefs 变更：浮钮要在「已开 / 已关」之间实时换状态，不能等下次重组
    val prefsRev by prefs.revision.collectAsState()
    // 浮钮"运行中"必须与真实显示状态一致：✕ 关窗只置 overlayWindow=false、
    // 岛的 ACTION_STOP 只置 islandOn=false，总开关 overlayOn 仍是 true。
    // 共用 OverlayToggle 的判定，避免两处状态再跑偏。
    val overlayRunning = remember(prefsRev, overlayPermitted) {
        isOverlayEffectivelyRunning(prefs, overlayPermitted)
    }
    val pager = rememberPagerState(pageCount = { rootRoutes.size })
    val selection = rememberShellSelection(pager)
    val glassOn = prefs.blurEnabled && Build.VERSION.SDK_INT >= 33
    val materialStyle = com.preciseclock.lh.ui.LocalUiStyle.current == "material"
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
            if (com.preciseclock.lh.ui.LocalUiStyle.current == "material") {
                // MD3（Mount）风格固定用 KSU 同款 MaterialBottomBar，不随底栏样式开关变化。
                com.preciseclock.lh.ui.MaterialBottomBar(
                    items = MainNav,
                    selectedIndex = selection.selectedIndex,
                    onSelect = selection::select
                )
            } else if (prefs.floatingBar) {
                // iOS 悬浮胶囊：Miuix 风格专用液态玻璃底栏。
                LiquidGlassBottomBar(
                    backdrop = barBackdrop,
                    selectedIndex = selection.selectedIndex,
                    onSelect = selection::select,
                    // 底栏样式（iOS 悬浮 / OS4 贴底）共用独立的底栏模糊开关。
                    blurEnabled = glassOn,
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
        Box(Modifier.fillMaxSize().background(
            if (com.preciseclock.lh.ui.LocalUiStyle.current == "material")
                androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer
            else scheme.surface
        )) {
            HorizontalPager(
                state = pager,
                overscrollEffect = null,
                // KSU pagerInterceptionMode：Native(0)=Pager 处理横滑切页；
                // CrossAxis(1)=Pager 不拦截横滑（交给子页面/系统），只能点底栏切页。
                userScrollEnabled = prefs.pagerInterceptionMode == 0,
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                // 把这一页的捕获层注册给底栏（SideEffect 在 ClockPageFrame 里上报）。
                // lambda 必须 remember(index)，否则外壳每次重组都会换一个新的 CompositionLocal
                // 值，导致整页（含捕获层）跟着重组；写 map 前也要比对，值没变就不写。
                val backdropSink = remember(index) {
                    { bd: LayerBackdrop -> if (pageBackdrops[index] !== bd) pageBackdrops[index] = bd }
                }
                CompositionLocalProvider(
                    LocalPageBackdropSink provides backdropSink,
                    com.preciseclock.lh.ui.LocalPageActive provides
                        (index == selection.selectedIndex),
                ) {
                    // Pass bottom clearance as scroll content padding, not a clipped opaque strip.
                    page(index, inner.calculateBottomPadding())
                }
            }

            // 首页右下角的液态玻璃启动钮（标准 FAB 尺寸与站位）：与底栏采样同一层捕获。
            // 只在本页显示。
            //
            // 这里刻意不做淡入淡出 / 缩放进出动画：只要动画期间给浮钮套上带 alpha
            // 或 scale 的过渡层，Compose 就会把它录进一张离屏合成层，Miuix drawBackdrop
            // 那圈 40dp 的矩形采样区在这张层里没被圆形 clip 兜住，切页瞬间光晕会
            // 先露出方角、动画结束才收回圆形。直接显隐则始终静止，光晕恒为圆形。
            if (selection.selectedIndex == 0 && prefs.fabEnabled) {
                LaunchFab(
                    prefs = prefs,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = prefs.fabMarginEnd.dp,
                            // Material 的 ShortNavigationBar 较高，FAB 额外抬高避免与底栏重叠
                            bottom = inner.calculateBottomPadding() +
                                if (com.preciseclock.lh.ui.LocalUiStyle.current == "material") 20.dp else 16.dp,
                        ),
                    backdrop = barBackdrop,
                    blurEnabled = glassOn,
                    intensity = glassIntensity,
                    active = overlayRunning,
                    onLongPress = onOpenAppearance,
                    // 与「操作」组那一行共用同一份开关逻辑，避免两处行为跑偏
                    onClick = {
                        toggleOverlayFromApp(
                            ctx = activityCtx,
                            prefs = prefs,
                            overlayPermitted = overlayPermitted,
                            onRequestOverlay = onRequestOverlay,
                        )
                    },
                )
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
    onHome: (() -> Unit)? = null,
    content: @Composable (PaddingValues, top.yukonga.miuix.kmp.basic.ScrollBehavior, top.yukonga.miuix.kmp.blur.Backdrop?) -> Unit
) {
    val scheme = MiuixTheme.colorScheme
    val materialStyle = com.preciseclock.lh.ui.LocalUiStyle.current == "material"
    // 页面可以在顶栏右侧放动作（例如时间源管理的「编辑 / 完成」）
    // 顶栏动作容器：由页面在 content 里写入，顶栏读它
    // 风格切换时重建 chrome 状态，避免 Miuix 的折叠状态/顶栏动作残留到 Material，反之亦然。
    val topBarActions = androidx.compose.runtime.remember(materialStyle) {
        com.preciseclock.lh.ui.TopBarActionsHolder()
    }
    val behavior = androidx.compose.runtime.key(materialStyle) {
        MiuixScrollBehavior(rememberTopAppBarState())
    }
    // Material 的可折叠顶栏用 M3 的 scrollBehavior，与 Miuix 的 behavior 分开。
    val materialTopBarState = androidx.compose.material3.rememberTopAppBarState()
    val materialScrollBehavior =
        androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior(materialTopBarState)
    val chromeSurface = if (materialStyle) {
        androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer
    } else scheme.surface
    val backdrop = rememberLayerBackdrop(backgroundColor = chromeSurface)
    val glassBackdrop = if (prefs.blurEnabled && Build.VERSION.SDK_INT >= 33) backdrop else null
    // 上报给外壳：底栏直接采样这一层，不再自己录一遍全屏。
    val backdropSink = LocalPageBackdropSink.current
    SideEffect { if (glassBackdrop != null) backdropSink?.invoke(backdrop) }
    // 用当前窗口实际尺寸判断宽屏，而不是整块屏幕的 dp：分屏/小窗下屏幕宽度不变但可用宽度会小很多，
    // 按屏幕判断会把小窗当成平板布局。
    val density = androidx.compose.ui.platform.LocalDensity.current
    val windowSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val windowWidthDp = if (windowSize.width > 0) density.run { windowSize.width.toDp().value } else 0f
    val windowHeightDp = if (windowSize.height > 0) density.run { windowSize.height.toDp().value } else 0f
    val wide = windowWidthDp >= 840 ||
        (windowWidthDp >= 600 && windowWidthDp > 0f && windowHeightDp / windowWidthDp < 1.2f)
    val backIcon: @Composable () -> Unit = {
        if (onBack != null) {
            if (glassBackdrop != null) GlassIconButton(onClick = onBack) {
                Icon(imageVector = AppIcons.back, contentDescription = stringResource(R.string.common_back))
            } else IconButton(onClick = onBack) {
                Icon(imageVector = AppIcons.back, contentDescription = stringResource(R.string.common_back))
            }
        }
    }
    // 子页顶栏右侧的「回首页」：深层链不用逐层返回，一键回到四个平级页。
    // Material（Mount）风格下与左上角返回键同款：标准 M3 IconButton + M3 主页图标，
    // 不用玻璃圆钮 / Miuix 图标，保持整条 MD3 顶栏风格一致。Miuix 风格保留原样式。
    val homeAction: @Composable () -> Unit = {
        if (onHome != null) {
            if (materialStyle) {
                androidx.compose.material3.IconButton(onClick = onHome) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Filled.Home,
                        contentDescription = stringResource(R.string.nav_home)
                    )
                }
            } else if (glassBackdrop != null) GlassIconButton(onClick = onHome) {
                Icon(imageVector = AppIcons.layout, contentDescription = stringResource(R.string.nav_home))
            } else IconButton(onClick = onHome) {
                Icon(imageVector = AppIcons.layout, contentDescription = stringResource(R.string.nav_home))
            }
        }
    }
    if (materialStyle) {
        // ── Material（Mount）：纯 AndroidX M3 Scaffold，与 KSU 完全同一套壳层 ──
        // 不再经过 Miuix Scaffold / layerBackdrop / backgroundBrush。
        androidx.compose.material3.Scaffold(
            modifier = Modifier.fillMaxSize(),
            // KSU Material：页面容器色用 surfaceContainer，与顶栏同色形成一体背景。
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
            // KSU ExpressiveScaffold 用默认 safeDrawing insets；contentWindowInsets=0 会让
            // LargeFlexibleTopAppBar 的折叠锚点错乱，导致上滑不收缩。
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
            ),
            topBar = {
                com.preciseclock.lh.ui.MaterialTopBar(
                    title = title,
                    onBack = onBack,
                    scrollBehavior = materialScrollBehavior,
                    actions = { homeAction(); topBarActions.content?.invoke(this) }
                )
            },
        ) { inner ->
            val systemBottom = androidx.compose.foundation.layout.WindowInsets.navigationBars
                .asPaddingValues().calculateBottomPadding()
            val padding = PaddingValues(
                top = inner.calculateTopPadding(),
                bottom = maxOf(inner.calculateBottomPadding(), bottomSpace, systemBottom),
            )
            androidx.compose.runtime.CompositionLocalProvider(
                com.preciseclock.lh.ui.LocalTopBarActions provides topBarActions,
                com.preciseclock.lh.ui.LocalMaterialScrollBehavior provides materialScrollBehavior,
            ) {
                content(padding, behavior, null)
            }
        }
    } else {
        // ── Miuix 风格：保留原来的 Miuix Scaffold 与玻璃管线 ──
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = chromeSurface,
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
                        actions = { homeAction(); topBarActions.content?.invoke(this) }
                    )
                } else {
                    TopAppBar(
                        title = title,
                        largeTitle = title,
                        expandable = !wide,
                    scrollBehavior = behavior,
                    navigationIcon = backIcon,
                    actions = { homeAction(); topBarActions.content?.invoke(this) }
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
                    .then(if (glassBackdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                    .background(backgroundBrush(prefs.wallpaper, scheme.surface, scheme.surfaceContainer))
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.preciseclock.lh.ui.LocalTopBarActions provides topBarActions,
                ) {
                    content(padding, behavior, glassBackdrop)
                }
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
