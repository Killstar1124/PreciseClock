package com.eta.preciseclock.ui

// 启动自动检查 / 手动检查到新版本后弹出的更新对话框（模态）。
// 沿用 miuix 0.9.5-rc03 的 OverlayDialog 规范：标题 + 摘要 + 可滚动正文 + 双按钮，
// 与输入弹窗、字体导入弹窗同一套样式；不做下载安装，只跳到 Release 页由用户自己装。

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.BuildConfig
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Updater
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun UpdateDialog(
    release: Updater.Release?,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    // 退场动画播放期间内容必须还留在组合树里，所以组件常驻、只把 show 交给 OverlayDialog；
    // 记住最近一次非空的 release，show 关掉后仍用它渲染，避免像以前那样整块被移除导致没有退场。
    var lastRelease by remember { mutableStateOf<Updater.Release?>(null) }
    release?.let { lastRelease = it }
    val shown = release ?: lastRelease ?: return

    OverlayDialog(
        show = release != null,
        title = stringResource(R.string.update_title),
        summary = stringResource(
            R.string.update_summary, shown.tag, BuildConfig.VERSION_NAME
        ),
        onDismissRequest = onDismiss
    ) {
        // 外层列不滚动：底部「取消 / 更新」按钮固定常驻，只有中间日志区可滑动。
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
        ) {
            // 可滑动的正文区：占满剩余高度，超长内容在这里滚动。
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(Modifier.fillMaxWidth()) {
                    // 版本号作为正文主标题，醒目但不抢对话框标题。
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
                    onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(shown.pageUrl)
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.update_view))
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
