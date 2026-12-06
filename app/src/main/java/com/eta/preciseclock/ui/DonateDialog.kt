package com.eta.preciseclock.ui

// 赞赏弹窗：关于页「支持作者」弹出。版式照 HyperOS 弹窗——标题与说明居中，
// 中间一张静态赞赏码，底部「好的」关闭；进入与离场动画由 OverlayDialog 提供。

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog

@Composable
fun DonateDialog(show: Boolean, onDismiss: () -> Unit) {
    OverlayDialog(
        show = show,
        title = stringResource(R.string.donate_heading),
        summary = stringResource(R.string.donate_summary),
        onDismissRequest = onDismiss
    ) {
        // 外层列不滚动：底部按钮常驻。屏幕很矮时只有中间的码可以滑动，不会把按钮挤出去。
        Column(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(12.dp))
                Image(
                    painter = painterResource(R.drawable.donate_code),
                    contentDescription = stringResource(R.string.donate_title),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(194.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.donate_done))
            }
        }
    }
}
