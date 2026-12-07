package com.eta.preciseclock

import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.ui.AppTheme
import com.eta.preciseclock.ui.CrashLogPage

/**
 * 「崩溃日志」页。
 *
 * 常规入口在「关于」页里，此时应用是健康的，所以这一页按站内 Miuix 规范用 Compose 渲染，
 * 和别的页面保持一致（大标题顶栏、卡片分组、主题色按钮）。
 * 但仍保留兜底：Compose 起不来就退回 CrashUi 的纯系统控件版本，这一页无论如何都能打开。
 */
class CrashLogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 与主界面一致地铺满全屏，并让状态栏图标颜色跟着应用内的明暗主题走，
        // 否则深色主题下会出现「浅色状态栏图标压在白底、或深色图标压在深色卡面」的错配。
        runCatching {
            val night = runCatching {
                when (Prefs.get(this).themeMode) {
                    "dark" -> true
                    "light" -> false
                    else -> (resources.configuration.uiMode and
                        android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                        android.content.res.Configuration.UI_MODE_NIGHT_YES
                }
            }.getOrDefault(false)
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                ) { night },
                navigationBarStyle = SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                ) { night },
            )
        }
        reload()
    }

    private fun reload() {
        val text = CrashReporter.readAll(this)
        val external = CrashReporter.externalPath(this)
        val composed = runCatching {
            val prefs = Prefs.get(this)
            setContent {
                val rev by prefs.revision.collectAsState()
                AppTheme(
                    mode = remember(rev) { prefs.themeMode },
                    monet = remember(rev) { prefs.monet },
                    uiScale = remember(rev) { prefs.uiScale },
                ) {
                    CrashLogPage(
                        prefs = prefs,
                        text = text,
                        externalPath = external,
                        onReload = { reload() },
                        onCopy = { CrashUi.copy(this, CrashReporter.readAll(this)) },
                        onShare = { CrashUi.share(this, CrashReporter.readAll(this)) },
                        onBack = { finish() },
                    )
                }
            }
        }
        if (composed.isSuccess) return
        CrashReporter.note(
            this,
            "CrashLogActivity/render",
            composed.exceptionOrNull() ?: RuntimeException("compose render failed")
        )
        plain(text)
    }

    /** 兜底：不依赖 Compose，直接用纯系统控件画同一套卡片 */
    private fun plain(text: String) {
        val built = runCatching {
            CrashUi.build(
                this,
                CrashUi.Glyph.LIST,
                getString(R.string.crash_log_title),
                CrashReporter.externalPath(this)?.let { getString(R.string.crash_log_sub, it) }
                    ?: getString(R.string.crash_log_sub_none),
                text,
                null,
                listOf(
                    CrashUi.Action(getString(R.string.crash_copy), CrashUi.Kind.PRIMARY) {
                        CrashUi.copy(this, text)
                    },
                    CrashUi.Action(getString(R.string.crash_share), CrashUi.Kind.TONAL) {
                        CrashUi.share(this, text)
                    },
                    CrashUi.Action(getString(R.string.crash_reread), CrashUi.Kind.TEXT) { reload() },
                ),
            )
        }
        built.onSuccess { setContentView(it) }.onFailure {
            val tv = TextView(this).apply {
                this.text = text
                textSize = 11f
                setTextIsSelectable(true)
                setPadding(48, 48, 48, 48)
            }
            setContentView(ScrollView(this).apply { addView(tv) })
        }
    }
}
