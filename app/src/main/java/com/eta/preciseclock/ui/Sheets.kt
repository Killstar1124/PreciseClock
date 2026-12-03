package com.eta.preciseclock.ui

// 导入字体：跟「时间格式」同一个模子——居中/贴底的小卡片，标题 + 说明 + 输入框 + 取消/确定，
// 而不是占掉整条底部的 sheet。字体路径是单值输入，本来就不需要大面积版面。

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 导入字体弹窗。 */
@Composable
fun FontImportDialog(
    show: Boolean,
    prefs: Prefs,
    message: FontResult?,
    onBrowse: () -> Unit,
    onImported: () -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val state = rememberTextFieldState()
    var localMessage by remember { mutableStateOf<FontResult?>(null) }

    // 弹窗常驻组合树，由 show 驱动进出场；每次重新打开清空上次输入与提示。
    LaunchedEffect(show) {
        if (show) {
            state.edit { replace(0, length, "") }
            localMessage = null
        }
    }

    OverlayDialog(
        show = show,
        title = stringResource(R.string.font_dialog_title),
        summary = stringResource(R.string.font_dialog_summary),
        onDismissRequest = onDismiss
    ) {
        // 外层列不滚动：取消 / 导入固定在底部，只有中间的路径说明与提示区可滑动。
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
                    TextField(
                        state = state,
                        label = stringResource(R.string.font_path_label),
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.font_path_example),
                        style = styles.footnote2,
                        color = scheme.onSurfaceVariantSummary
                    )
                    Spacer(Modifier.height(4.dp))
                    BasicComponent(
                        title = stringResource(R.string.font_browse_title),
                        summary = stringResource(R.string.font_browse_summary),
                        startAction = {
                            Icon(imageVector = AppIcons.download, contentDescription = null)
                        },
                        insideMargin = PaddingValues(12.dp, 8.dp),
                        onClick = onBrowse
                    )
                    val visible = localMessage ?: message
                    if (visible != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = visible.message,
                            style = styles.footnote1,
                            color = if (visible.ok) scheme.primary else scheme.error
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        val result = importClockFontFromPath(ctx, state.text.toString(), prefs)
                        localMessage = result
                        if (result.ok) onImported()
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.common_import)) }
            }
        }
    }
}
