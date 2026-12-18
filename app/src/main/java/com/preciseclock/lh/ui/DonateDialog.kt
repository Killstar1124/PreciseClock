package com.preciseclock.lh.ui

// 赞赏弹窗：关于页「支持作者」弹出。版式照 HyperOS 弹窗——标题与说明居中，
// 中间一张圆形赞赏码。码与中心图标同色：未开 Mount 时用 onSurface
// （浅色界面黑、深色界面白），开启 Mount 后用 primary 跟随壁纸取色。

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.ui.MButton as Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text

private val CODE_SIZE = 200.dp

@Composable
fun DonateDialog(show: Boolean, monet: Boolean, onDismiss: () -> Unit) {
    val scheme = appColors()
    // 未开 Mount：onSurface = 浅色界面黑、深色界面白；
    // 开 Mount：primary = 跟随壁纸取色。码与中心图标共用这一个颜色。
    val markColor = if (monet) scheme.primary else scheme.onSurface
    val tint = ColorFilter.tint(markColor)
    AppDialog(
        show = show,
        title = stringResource(R.string.donate_heading),
        summary = stringResource(R.string.donate_summary),
        // 开壁纸取色时，标题与「感谢您的支持」一起跟随 primary，和赞赏码同色。
        titleColor = if (monet) markColor else null,
        summaryColor = if (monet) markColor else null,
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
                // 原生黑白圆形码，白底透明融入弹窗；染 markColor。
                Box(Modifier.size(CODE_SIZE)) {
                    Image(
                        painter = painterResource(R.drawable.donate_code),
                        contentDescription = stringResource(R.string.donate_title),
                        contentScale = ContentScale.Fit,
                        colorFilter = tint,
                        modifier = Modifier.fillMaxSize()
                    )
                    // 中心：透明（不铺底色，露出弹窗背景，保持 PNG 那种透明效果）。
                    // 圆角框 + logo 叠在透明挖空区上，不盖住任何码点。
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(78.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // 圆角矩形描边框，粗细与 logo 笔画一致，套住 logo。
                        Image(
                            painter = painterResource(R.drawable.donate_frame),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            colorFilter = tint,
                            modifier = Modifier.fillMaxSize()
                        )
                        Image(
                            painter = painterResource(R.drawable.app_icon),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            colorFilter = tint,
                            // 底衬 78dp、padding 7dp（logo 缩小，框与其它不变）。
                            modifier = Modifier.fillMaxSize().padding(7.dp)
                        )
                    }
                }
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
