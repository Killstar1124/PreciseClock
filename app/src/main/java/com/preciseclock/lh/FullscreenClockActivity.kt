package com.preciseclock.lh

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.eventFlow
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.core.graphics.drawable.toDrawable
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.ui.AppTheme
import com.preciseclock.lh.ui.FullscreenClockPage

/**
 * 沉浸式全屏时钟：独立 Activity，完全掌控窗口——无顶栏/底栏，隐藏系统栏，
 * 点击任意处切换控制条，按返回键退出。
 *
 * 复用主界面的 Clock 校准域、字体/字重、壁纸取色与配色设置，不重复造时间源。
 */
class FullscreenClockActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_DIAL_SETTINGS = "open_dial_settings"
    }

    // 前台才跑帧循环；切后台/锁屏时置 false，避免 FLAG_KEEP_SCREEN_ON 下空转耗电。
    private val activeState = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        lifecycleScope.launch {
            lifecycle.eventFlow.collect { event ->
                if (event == Lifecycle.Event.ON_START) {
                    activeState.value = true
                    runCatching { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                }
                if (event == Lifecycle.Event.ON_STOP) {
                    // 锁屏时保持常亮显示，改由 FullscreenClockPage 用 1fps 低帧率刷秒，
                    // 既不会冻住，也不会像前台那样 60fps 空转耗电。
                    activeState.value = false
                }
            }
        }
        super.onCreate(savedInstanceState)
        // 后台组件冷启动不会走 MainActivity.attachBaseContext，先按站内语言初始化
        runCatching {
            val prefs = Prefs.get(this)
            LocaleHelper.initAppLocale(prefs.appLang)
            com.preciseclock.lh.time.Sources.loadCustom(this)
            com.preciseclock.lh.time.Clock.init(this, prefs.sourceId)
        }
        val prefs = Prefs.get(this)
        val night = runCatching {
            when (prefs.themeMode) {
                "dark" -> true
                "light" -> false
                else -> (resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
        }.getOrDefault(false)
        // 淡出退出时 Compose 内容 alpha→0，会露出窗口背景；默认 windowBackground
        // 是浅色 splash 底色，深色表盘下会闪一下白。窗口底色按表盘实际背景策略
        // （固定底色 / 壁纸取色渐变）取对应色，消除这一瞬的白闪与滑动残影。
        runCatching {
            val bg = if (prefs.dialWallpaperBg) {
                if (night) 0xFF14161C.toInt() else 0xFFEDF0F6.toInt()
            } else {
                if (night) 0xFF0E0F13.toInt() else 0xFFF7F8FA.toInt()
            }
            window.setBackgroundDrawable(bg.toDrawable())
        }
        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ) { night },
                navigationBarStyle = SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ) { night },
            )
        }
        // 挖孔/刘海屏：内容可进入短边开孔区域，避免状态栏裁掉表盘边缘
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        // 锁屏也显示表盘（配合前台常亮），锁屏时帧循环仍由 ON_STOP 暂停以省电
        runCatching { window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED) }
        setContent {
            val prefs = Prefs.get(this)
            val rev by prefs.revision.collectAsState()
            var exiting by remember { mutableStateOf(false) }
            AppTheme(
                mode = remember(rev) { prefs.themeMode },
                monet = remember(rev) { prefs.monet },
                uiScale = remember(rev) { prefs.uiScale },
                uiStyle = remember(rev) { prefs.uiStyle },
                amoled = remember(rev) { prefs.amoled },
                accentSeed = remember(rev) { prefs.accentSeed },
                colorSpec = remember(rev) { prefs.colorSpec },
                paletteStyle = remember(rev) { prefs.paletteStyle },
            ) {
                FullscreenClockPage(
                    prefs = prefs,
                    exiting = exiting,
                    active = activeState.value,
                    onExitRequest = { exiting = true },
                    onOpenSettings = {
                        exiting = true
                        startActivity(
                            android.content.Intent(this, MainActivity::class.java)
                                .apply {
                                    flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                        android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                        android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    putExtra(EXTRA_OPEN_DIAL_SETTINGS, true)
                                }
                        )
                        finish()
                        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
                    },
                    onExit = { finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) },
                )
            }
        }
    }
}
