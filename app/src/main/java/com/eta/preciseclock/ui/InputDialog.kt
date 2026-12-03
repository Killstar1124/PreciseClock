package com.eta.preciseclock.ui

// Miuix 0.9.5-rc02 自带 OverlayDialog（miuix-ui 内的 overlay 包），
// 单独一行输入的二级页面没必要再进一页：直接用这种悬浮卡片，
// 标题 + 输入框 + 取消/保存，和 HyperOS 的「自动消失」弹窗一致。

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 单值输入弹窗。
 *
 * 和其它 miuix 弹窗一样常驻组合树、由 [show] 驱动进出场动画；
 * 每次重新打开都把输入框恢复成 [initial]，不会沿用上次的输入。
 *
 * @param onConfirm 返回 true 表示已保存并关闭；false 时留在弹窗并提示格式错误。
 */
@Composable
fun InputDialog(
    show: Boolean,
    title: String,
    initial: String,
    label: String,
    onDismiss: () -> Unit,
    singleLine: Boolean = true,
    summary: String? = null,
    confirmText: String? = null,
    errorText: String? = null,
    /** 快捷预设：标签 -> 填入的内容；点击即套用到输入框 */
    presets: List<Pair<String, String>> = emptyList(),
    onConfirm: (String) -> Boolean
) {
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val state = rememberTextFieldState(initialText = initial)
    val confirmLabel = confirmText ?: stringResource(R.string.common_save)
    val errorLabel = errorText ?: stringResource(R.string.input_invalid)

    // 弹窗常驻，打开瞬间必须把输入框重置成本次传入的初值。
    LaunchedEffect(show) {
        if (show) state.edit { replace(0, length, initial) }
    }

    OverlayDialog(
        show = show,
        title = title,
        onDismissRequest = onDismiss
    ) {
        // 外层列不滚动：取消 / 保存固定常驻在底部，键盘弹起或内容变长时只有中间正文区滑动，
        // 不会出现「按钮被正文一起滚走」的情况（和捐赠、更新日志弹窗同一套结构）。
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
        ) {
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(Modifier.fillMaxWidth()) {
                    if (summary != null) {
                        Text(
                            text = summary,
                            style = styles.footnote1,
                            color = scheme.onSurfaceVariantSummary
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    TextField(
                        state = state,
                        label = label,
                        useLabelAsPlaceholder = true,
                        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine
                        else TextFieldLineLimits.MultiLine(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (presets.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { (name, pattern) ->
                                Text(
                                    text = name,
                                    style = styles.footnote2,
                                    color = scheme.onSurfaceVariantSummary,
                                    modifier = Modifier
                                        .border(1.dp, scheme.outline, RoundedCornerShape(50))
                                        .clickable {
                                            state.edit { replace(0, length, pattern) }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        if (onConfirm(state.text.toString())) {
                            onDismiss()
                        } else {
                            toast(ctx, errorLabel)
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(confirmLabel)
                }
            }
        }
    }
}
