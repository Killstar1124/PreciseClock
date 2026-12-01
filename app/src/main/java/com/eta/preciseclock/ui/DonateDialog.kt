package com.eta.preciseclock.ui

// 捐赠弹窗：点击关于页「支持作者」行弹出。微信 / 支付宝各一条可点链接，
// 支付宝短链可直接跳转；微信 wxp:// 为私有协议，先尝试唤起，失败则复制链接到剪贴板。

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog

private const val WECHAT_LINK =
    "wxp://f2f0rmMxlLNZ5qPVHzz-ftbCV1i3_Jgx-3h4lPjvczFmpNm5CPF0PH8h0_LFWnInQwn-"
private const val ALIPAY_LINK =
    "https://qr.alipay.com/fkx121251xwhzanj8qk9z4a"

@Composable
fun DonateDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current

    OverlayDialog(
        show = true,
        title = stringResource(R.string.donate_title),
        summary = stringResource(R.string.donate_summary),
        onDismissRequest = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DonateEntry(
                label = stringResource(R.string.donate_wechat),
                icon = painterResource(R.drawable.ic_brand_wechat),
                onClick = { openOrCopy(ctx, WECHAT_LINK) }
            )
            DonateEntry(
                label = stringResource(R.string.donate_alipay),
                icon = painterResource(R.drawable.ic_brand_alipay),
                onClick = { openOrCopy(ctx, ALIPAY_LINK) }
            )
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColorsPrimary(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.common_close))
        }
    }
}

@Composable
private fun DonateEntry(
    label: String,
    icon: Painter,
    onClick: () -> Unit
) {
    BasicComponent(
        title = label,
        startAction = { Icon(painter = icon, contentDescription = null) },
        insideMargin = PaddingValues(12.dp, 14.dp),
        onClick = onClick
    )
}

/** 先尝试直接唤起对应应用/浏览器；没有可处理的应用或跳转失败时，复制链接并提示手动打开。 */
private fun openOrCopy(ctx: Context, link: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
    val resolved = runCatching { ctx.packageManager.resolveActivity(intent, 0) }.getOrNull()
    if (resolved != null) {
        runCatching { ctx.startActivity(intent) }
            .onFailure { copyAndToast(ctx, link) }
    } else {
        copyAndToast(ctx, link)
    }
}

private fun copyAndToast(ctx: Context, link: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("donate", link))
    Toast.makeText(ctx, ctx.getString(R.string.donate_copied), Toast.LENGTH_SHORT).show()
}
