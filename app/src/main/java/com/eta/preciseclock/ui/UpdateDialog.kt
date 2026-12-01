package com.eta.preciseclock.ui

// 启动时自动检查到新版本后弹出的更新对话框。
// 沿用 miuix 0.9.5-rc02 的 OverlayDialog 规范：标题 + 摘要 + 可滚动正文 + 双按钮，
// 与输入弹窗、字体导入弹窗同一套样式；不做下载安装，只跳到 Release 页由用户自己装。

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
    if (release == null) return
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    OverlayDialog(
        show = true,
        title = stringResource(R.string.update_title),
        summary = stringResource(
            R.string.update_summary, release.name, BuildConfig.VERSION_NAME
        ),
        onDismissRequest = onDismiss
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (release.notes.isNotBlank()) {
                Text(
                    text = release.notes.trim(),
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantSummary
                )
                Spacer(Modifier.height(18.dp))
            }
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
                                    Uri.parse(release.pageUrl)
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
