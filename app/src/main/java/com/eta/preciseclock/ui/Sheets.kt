package com.eta.preciseclock.ui

// 导入字体：跟「时间格式」同一个模子——居中/贴底的小卡片，标题 + 说明 + 输入框 + 取消/确定，
// 而不是占掉整条底部的 sheet。字体路径是单值输入，本来就不需要大面积版面。

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.data.Prefs
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 导入字体弹窗。 */
@Composable
fun FontImportDialog(
    show: Boolean,
    prefs: Prefs,
    message: String,
    onBrowse: () -> Unit,
    onImported: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!show) return
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val state = rememberTextFieldState()
    var localMessage by remember { mutableStateOf("") }

    OverlayDialog(
        show = true,
        title = "导入字体",
        summary = "粘贴 .ttf / .otf 字体文件的本地路径，或从文件选择器导入。字体只保存在本机。",
        onDismissRequest = onDismiss
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
        ) {
            TextField(
                state = state,
                label = "字体路径",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "例如 /storage/emulated/0/Download/font.ttf",
                style = styles.footnote2,
                color = scheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(4.dp))
            BasicComponent(
                title = "从文件选择",
                summary = "推荐此方式，系统会授予读取权限",
                startAction = {
                    Icon(imageVector = AppIcons.download, contentDescription = null)
                },
                insideMargin = PaddingValues(12.dp, 8.dp),
                onClick = onBrowse
            )
            val visible = localMessage.ifBlank { message }
            if (visible.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = visible,
                    style = styles.footnote1,
                    color = if (visible.startsWith("字体已导入")) scheme.primary else scheme.error
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        localMessage = importClockFontFromPath(ctx, state.text.toString(), prefs)
                        if (localMessage.startsWith("字体已导入")) onImported()
                        else if (localMessage.isBlank()) localMessage = "请输入字体路径"
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("导入")
                }
            }
        }
    }
}
