package com.preciseclock.lh.ui

// 启动自动检查 / 手动检查到新版本后弹出的更新对话框（模态）。
// 沿用 miuix 0.9.5-rc03 的 OverlayDialog 规范：标题 + 摘要 + 可滚动正文 + 双按钮，
// 与输入弹窗、字体导入弹窗同一套样式。
// 拿到 APK 直链时，点「下载并安装」再弹一个独立的下载进度弹窗（仅进度条 + 取消 / 下载中）；
// 网页/镜像兜底拿不到直链时退回跳发布页。

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.BuildConfig
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.preciseclock.lh.ui.MButton as Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import androidx.core.net.toUri

/** 下载状态机：空闲 → 下载中 → 就绪（可安装）/ 失败（可重试）。 */
private sealed interface DlState {
    data object Idle : DlState
    data class Downloading(val percent: Int) : DlState
    data class Ready(val file: File) : DlState
    data object Failed : DlState
}

@Composable
fun UpdateDialog(
    release: Updater.Release?,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val strRes = LocalResources.current
    val scheme = appColors()
    val styles = appTextStyles()
    val scope = rememberCoroutineScope()

    // 退场动画播放期间内容必须还留在组合树里，所以组件常驻、只把 show 交给 OverlayDialog；
    // 记住最近一次非空的 release，show 关掉后仍用它渲染，避免像以前那样整块被移除导致没有退场。
    var lastRelease by remember { mutableStateOf<Updater.Release?>(null) }
    release?.let { lastRelease = it }
    val shown = release ?: lastRelease ?: return

    var dlState by remember { mutableStateOf<DlState>(DlState.Idle) }
    var showDownload by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    // 切到另一个新版本时重置下载状态；同一个包重复打开保留已下载结果。
    LaunchedEffect(shown.tag) {
        dlState = DlState.Idle
        showDownload = false
    }

    val hasApk = !shown.apkUrl.isNullOrBlank()

    fun clearDownloadDir() {
        runCatching { File(ctx.filesDir, "update").listFiles()?.forEach { it.delete() } }
    }

    fun startDownload() {
        val url = shown.apkUrl ?: return
        showDownload = true
        dlState = DlState.Downloading(0)
        // 进度节流：下载每读 64KB 就回调一次，Miuix 进度条对 progress 变化带平滑动画，
        // 高频更新会让动画不断被打断重定向、看起来"抽搐"。这里只在百分比真正变化
        // 且距上次更新超过 120ms 时才写状态，兼顾流畅与刷新感。
        var lastPercent = -1
        var lastAt = 0L
        downloadJob = scope.launch {
            val res = runCatching {
                Updater.downloadApk(ctx, url, { p ->
                    val percent = if (p < 0) 0 else p
                    val now = System.currentTimeMillis()
                    if (percent != lastPercent && now - lastAt >= 120L) {
                        lastPercent = percent
                        lastAt = now
                        dlState = DlState.Downloading(percent)
                    }
                }, shown.apkSha256)
            }
            // 下载完成/失败时强制写一次最终态，确保进度条到 100% 或显示失败。
            res.onSuccess { dlState = DlState.Ready(it) }
            // 主动取消后 job 已非 active，不再回写失败态、不弹错误提示。
            res.onFailure {
                if (downloadJob?.isActive == true) {
                    dlState = DlState.Failed
                    toast(ctx, strRes.getString(R.string.update_download_failed))
                }
            }
        }
    }

    /** 取消下载：中断协程、清掉半成品，回到日志弹窗。 */
    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        clearDownloadDir()
        dlState = DlState.Idle
        showDownload = false
    }

    fun installReady(file: File) {
        val ok = runCatching { Updater.installApk(ctx, file) }.getOrDefault(false)
        if (ok) {
            onDismiss()
        } else {
            toast(ctx, strRes.getString(R.string.update_verify_failed))
        }
    }

    fun openReleasePage() {
        runCatching {
            ctx.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    shown.pageUrl.toUri()
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        onDismiss()
    }

    // —— 日志弹窗：下载弹窗打开期间隐藏，避免两层弹窗叠加 ——
    AppDialog(
        show = release != null && !showDownload,
        title = stringResource(R.string.update_title),
        summary = stringResource(
            R.string.update_summary, shown.tag, BuildConfig.VERSION_NAME
        ),
        onDismissRequest = onDismiss
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
        ) {
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = shown.tag,
                        style = styles.title3,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface
                    )

                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(scheme.onSurfaceVariantSummary.copy(alpha = 0.15f))
                    )

                    val notes = releaseNotes(shown.notes)
                    if (notes.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = notes,
                            style = styles.footnote1,
                            color = scheme.onSurfaceVariantSummary
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.update_later))
                }
                Button(
                    onClick = { if (hasApk) startDownload() else openReleasePage() },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (hasApk) stringResource(R.string.update_download)
                        else stringResource(R.string.update_open_page)
                    )
                }
            }
        }
    }

    // —— 独立下载进度弹窗：只放进度条，左取消 / 右下载中（完成后变安装，失败变重试） ——
    AppDialog(
        show = showDownload,
        title = stringResource(R.string.update_downloading_title),
        summary = shown.tag,
        onDismissRequest = { if (dlState !is DlState.Ready) cancelDownload() else showDownload = false }
    ) {
        Column(Modifier.fillMaxWidth()) {
            when (val state = dlState) {
                is DlState.Downloading -> LinearProgressIndicator(
                    progress = state.percent / 100f,
                    modifier = Modifier.fillMaxWidth()
                )
                is DlState.Ready -> LinearProgressIndicator(
                    progress = 1f,
                    modifier = Modifier.fillMaxWidth()
                )
                is DlState.Failed -> Text(
                    text = stringResource(R.string.update_download_failed),
                    style = styles.footnote1,
                    color = scheme.error
                )
                DlState.Idle -> {}
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        if (dlState is DlState.Ready) {
                            showDownload = false
                            dlState = DlState.Idle
                        } else {
                            cancelDownload()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.update_later))
                }

                val primaryLabel = when (dlState) {
                    is DlState.Ready -> stringResource(R.string.update_install)
                    is DlState.Failed -> stringResource(R.string.update_retry)
                    else -> stringResource(R.string.update_downloading_btn)
                }
                val primaryEnabled = dlState !is DlState.Downloading
                Button(
                    onClick = {
                        when (val state = dlState) {
                            is DlState.Ready -> installReady(state.file)
                            is DlState.Failed -> startDownload()
                            else -> {}
                        }
                    },
                    enabled = primaryEnabled,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(primaryLabel)
                }
            }
        }
    }
}

/**
 * 发布说明整段是全量 CHANGELOG，这里只保留最新一个版本小节；
 * 顺手去掉 Markdown 的 `#` 标题标记，正文按纯文本展示。
 */
private fun releaseNotes(notes: String): String {
    val lines = notes.lines()
    val start = lines.indexOfFirst { it.trimStart().startsWith("## ") }
    val body = if (start >= 0) {
        val end = (start + 1 until lines.size)
            .firstOrNull { lines[it].trimStart().startsWith("## ") } ?: lines.size
        lines.subList(start, end)
    } else {
        lines
    }
    return body.joinToString("\n") { line ->
        line.trimStart().replace(Regex("^#{1,3}\\s*"), "").trimEnd()
    }.trim()
}
