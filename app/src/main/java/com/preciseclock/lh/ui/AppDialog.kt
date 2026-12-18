package com.preciseclock.lh.ui

// 统一弹窗入口：Miuix 风格沿用 OverlayDialog（居中卡片 + 进出场动画），
// Material 风格改用 M3 的 Dialog + Surface（28dp 圆角、surfaceContainerHigh 底色），
// 两套外观一致地只负责「外壳」，标题 / 摘要 / 正文 / 按钮仍由各弹窗自己给。

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.overlay.OverlayDialog

@Composable
fun AppDialog(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    summary: String? = null,
    // 调用方可覆盖标题/摘要颜色（如赞赏弹窗开启壁纸取色时用 primary）；null 走主题默认。
    titleColor: Color? = null,
    summaryColor: Color? = null,
    content: @Composable () -> Unit
) {
    if (LocalUiStyle.current != "material") {
        OverlayDialog(
            show = show,
            title = title,
            titleColor = titleColor ?: DialogDefaults.titleColor(),
            summary = summary,
            summaryColor = summaryColor ?: DialogDefaults.summaryColor(),
            onDismissRequest = onDismissRequest,
            content = content,
        )
        return
    }
    if (!show) return
    // 与 KSU 的 ExpressiveDialog 一致：标准 M3 对话框——平台默认宽度（居中），
    // extraLarge 圆角、AlertDialogDefaults 容器色，不再自己撑满屏宽。
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = androidx.compose.material3.AlertDialogDefaults.containerColor,
            tonalElevation = androidx.compose.material3.AlertDialogDefaults.TonalElevation,
        ) {
            Column(Modifier.padding(top = 24.dp, bottom = 20.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = titleColor ?: androidx.compose.material3.AlertDialogDefaults.titleContentColor,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                if (summary != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = summaryColor ?: androidx.compose.material3.AlertDialogDefaults.textContentColor,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Column(Modifier.padding(horizontal = 24.dp)) { content() }
            }
        }
    }
}
