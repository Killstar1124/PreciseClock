package com.eta.preciseclock.ui

import android.graphics.Color as AColor
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 崩溃日志页（Miuix 规范版）。
 *
 * 与 CrashUi 那套纯 View 界面的分工：这里是「应用还能正常跑、从关于页点进来」的常规页面，
 * 所以按站内设计系统来做——顶栏大标题、卡片分组、主题色按钮。
 * 真正启动失败 / 安全模式那一屏仍然走 CrashUi，不能依赖 Compose。
 */
@Composable
fun CrashLogPage(
    prefs: Prefs,
    text: String,
    externalPath: String?,
    onReload: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onBack: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val behavior: ScrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    val title = stringResource(R.string.crash_log_title)
    // 与主界面同一套「玻璃顶栏」：把页面内容录进 backdrop，顶栏采样它做毛玻璃；
    // 设置里关掉模糊或系统低于 33 时不出玻璃，也不做这次离屏录制。
    val backdrop = rememberLayerBackdrop(backgroundColor = scheme.surface)
    val glassBackdrop = if (prefs.blurEnabled && Build.VERSION.SDK_INT >= 33) backdrop else null
    val navHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 日志区高度按窗口可用高的四成左右给，够看十来行又不至于把按钮挤到屏外。
    // 用窗口实际尺寸而不是屏幕配置：分屏 / 小窗下屏幕高不变，但可用高会小很多。
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val windowHeightDp = if (windowHeight > 0) density.run { windowHeight.toDp().value } else 640f
    val logHeight = (windowHeightDp * 0.42f).dp.coerceIn(240.dp, 420.dp)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            val backIcon: @Composable () -> Unit = {
                if (glassBackdrop != null) {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            imageVector = AppIcons.back,
                            contentDescription = stringResource(R.string.common_back)
                        )
                    }
                } else {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = AppIcons.back,
                            contentDescription = stringResource(R.string.common_back)
                        )
                    }
                }
            }
            if (glassBackdrop != null) {
                GlassTopAppBar(
                    title = title,
                    largeTitle = title,
                    expandable = true,
                    progressiveBlur = true,
                    backdrop = glassBackdrop,
                    scrollBehavior = behavior,
                    navigationIcon = backIcon,
                )
            } else {
                TopAppBar(
                    title = title,
                    largeTitle = title,
                    expandable = true,
                    scrollBehavior = behavior,
                    navigationIcon = backIcon,
                )
            }
        }
    ) { inner ->
        Box(
            Modifier
                .fillMaxSize()
                .then(if (glassBackdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(scheme.surface)
                .background(wallpaperBrush(prefs.wallpaper, scheme.surface, scheme.surfaceContainer))
        ) {
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = inner.calculateTopPadding() + 8.dp,
                bottom = inner.calculateBottomPadding() + navHeight + 20.dp,
            ),
        ) {
            item {
                SmallTitle(stringResource(R.string.crash_log_source_title))
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp)
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            text = externalPath ?: stringResource(R.string.crash_log_sub_none),
                            style = styles.body2,
                            fontFamily = FontFamily.Monospace,
                            color = scheme.onSurfaceVariantSummary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.crash_log_source_hint),
                            style = styles.footnote2,
                            color = scheme.onSurfaceVariantSummary
                        )
                    }
                }
            }

            item {
                SmallTitle(stringResource(R.string.crash_log_body_title))
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp)
                ) {
                    Column(Modifier.padding(20.dp)) {
                        // 日志长度不可控（一条栈就能上百行），所以卡片高度锁死、正文自己滚。
                        // 否则整页会被拉成几屏长，想点下面的按钮得先滑到底。
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(logHeight)
                        ) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = text.ifBlank { stringResource(R.string.crash_empty) },
                                        style = styles.footnote1,
                                        fontFamily = FontFamily.Monospace,
                                        color = scheme.onSurface
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.crash_log_scroll_hint),
                            style = styles.footnote2,
                            color = scheme.onSurfaceVariantSummary
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp)
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Button(
                            onClick = onCopy,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.crash_copy))
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onShare,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.crash_share))
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onReload,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.crash_reread))
                        }
                    }
                }
            }
        }
        }
    }
}

/** 背景样式：跟着设置里的「背景」走，与主界面同一套观感（top 样式这里不参与） */
private fun wallpaperBrush(style: String, surface: Color, surfaceContainer: Color): Brush =
    when (style) {
        "gray" -> Brush.verticalGradient(listOf(surfaceContainer, surface))
        "dark" -> Brush.verticalGradient(listOf(Color(0xFF1C1C1E), Color(0xFF101012)))
        "gradient" -> Brush.linearGradient(
            listOf(Color(0xFF3B7DF5).copy(alpha = 0.20f), Color(0xFF8E7BFF).copy(alpha = 0.16f))
        )
        else -> Brush.verticalGradient(listOf(surface, surface))
    }
