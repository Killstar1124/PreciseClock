package com.eta.preciseclock.ui

// 捐赠弹窗：关于页「支持作者」入口。微信 / 支付宝各展示一张由现有链接在本地编码生成的
// 收款二维码，下方保留可点（唤起应用/浏览器）或失败后复制到剪贴板的链接。

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.core.net.toUri

private const val WECHAT_LINK =
    "wxp://f2f0rmMxlLNZ5qPVHzz-ftbCV1i3_Jgx-3h4lPjvczFmpNm5CPF0PH8h0_LFWnInQwn-"
private const val ALIPAY_LINK =
    "https://qr.alipay.com/fkx121251xwhzanj8qk9z4a"

@Composable
fun DonateDialog(show: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current

    // 两张码提前在后台线程编好缓存：逐像素编码很重（640²），若放在入场那一帧同步做，
    // 主线程被占住，入场动画就会顿一下、看起来像「走位不对」。
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            ensureQrBitmap(WECHAT_LINK)
            ensureQrBitmap(ALIPAY_LINK)
        }
    }

    OverlayDialog(
        show = show,
        title = stringResource(R.string.donate_title),
        summary = stringResource(R.string.donate_summary),
        onDismissRequest = onDismiss
    ) {
        // 外层列不滚动：底部关闭按钮固定常驻，只有中间二维码区可滑动。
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DonateQrCard(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.donate_wechat),
                        brandIcon = painterResource(R.drawable.ic_brand_wechat),
                        link = WECHAT_LINK,
                        onClick = { openOrCopy(ctx, WECHAT_LINK) }
                    )
                    DonateQrCard(
                        modifier = Modifier.weight(1f),
                        label = stringResource(R.string.donate_alipay),
                        brandIcon = painterResource(R.drawable.ic_brand_alipay),
                        link = ALIPAY_LINK,
                        onClick = { openOrCopy(ctx, ALIPAY_LINK) }
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.common_close))
            }
        }
    }
}

@Composable
private fun DonateQrCard(
    modifier: Modifier = Modifier,
    label: String,
    brandIcon: Painter,
    link: String,
    onClick: () -> Unit
) {
    val scheme = MiuixTheme.colorScheme
    val qr = rememberQrImageBitmap(link)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(androidx.compose.ui.graphics.Color.White)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (qr != null) {
                Image(
                    bitmap = qr,
                    contentDescription = label,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Icon(
                    painter = brandIcon,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painter = brandIcon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                fontWeight = FontWeight.SemiBold,
                color = androidx.compose.ui.graphics.Color.Black
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.donate_scan),
            color = scheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.donate_open_link),
            color = scheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.clickable(onClick = onClick)
        )
    }
}

/** 二维码位图缓存：同一链接只编码一次，后续开弹窗直接命中。 */
private val qrCache = HashMap<String, ImageBitmap>()

private fun ensureQrBitmap(content: String): ImageBitmap? {
    synchronized(qrCache) { qrCache[content] }?.let { return it }
    val bitmap = buildQrBitmap(content) ?: return null
    synchronized(qrCache) { qrCache[content] = bitmap }
    return bitmap
}

/** 用 ZXing 编码成二维码位图；失败返回 null，界面回退展示品牌图标。整段在调用方放到后台线程执行。 */
private fun buildQrBitmap(content: String): ImageBitmap? = runCatching {
    val size = 640
    val hints = mapOf(
        EncodeHintType.MARGIN to 1,
        EncodeHintType.CHARACTER_SET to "UTF-8"
    )
    val matrix = MultiFormatWriter()
        .encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    // 一并写进 IntArray 再 setPixels，比逐像素 setPixel 快一个量级。
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        val row = y * size
        for (x in 0 until size) {
            pixels[row + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
        }
    }
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}.getOrNull()

/** 组件里读缓存；没命中就在后台补算，界面先回退品牌图标，不阻塞动画。 */
@Composable
private fun rememberQrImageBitmap(content: String): ImageBitmap? {
    var bitmap by remember(content) {
        mutableStateOf(synchronized(qrCache) { qrCache[content] })
    }
    LaunchedEffect(content) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.Default) { ensureQrBitmap(content) }
        }
    }
    return bitmap
}

/** 先尝试直接唤起对应应用/浏览器；没有可处理的应用或跳转失败时，复制链接并提示手动打开。 */
private fun openOrCopy(ctx: Context, link: String) {
    val intent = Intent(Intent.ACTION_VIEW, link.toUri())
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
