package com.eta.preciseclock.ui

// 关于页「发送日志」入口：把版本、机型与崩溃记录汇总成一段，
// 可自选文件夹保存为文件，或拉起系统分享面板发给他人。

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.BuildConfig
import com.eta.preciseclock.CrashReporter
import com.eta.preciseclock.R
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogDialog(show: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current

    // 保存到文件：系统文件选择器，自选位置落盘纯文本日志
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val text = collectLog(ctx)
            ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) }
            Toast.makeText(ctx, ctx.getString(R.string.about_log_saved), Toast.LENGTH_SHORT).show()
        }
    }

    OverlayDialog(
        show = show,
        title = stringResource(R.string.about_log_title),
        onDismissRequest = onDismiss
    ) {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = stringResource(R.string.about_log_save),
                startAction = { LeadingIcon(AppIcons.save) },
                onClick = {
                    if (logIsEmpty(ctx)) {
                        Toast.makeText(ctx, ctx.getString(R.string.about_log_empty), Toast.LENGTH_SHORT).show()
                        return@ArrowPreference
                    }
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(Date())
                    saveLauncher.launch("precise-clock-log-$stamp.log")
                }
            )
            ArrowPreference(
                title = stringResource(R.string.about_log_send),
                startAction = { LeadingIcon(AppIcons.share) },
                onClick = {
                    if (logIsEmpty(ctx)) {
                        Toast.makeText(ctx, ctx.getString(R.string.about_log_empty), Toast.LENGTH_SHORT).show()
                        return@ArrowPreference
                    }
                    val text = collectLog(ctx)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TITLE, ctx.getString(R.string.about_log_title))
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    val resolved = runCatching {
                        ctx.packageManager.resolveActivity(send, 0)
                    }.getOrNull()
                    if (resolved != null) {
                        ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.about_log_title)))
                    } else {
                        Toast.makeText(ctx, ctx.getString(R.string.about_log_share_noapp), Toast.LENGTH_SHORT).show()
                    }
                }
            )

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

/** 崩溃记录是否为空（决定要不要提示「暂无日志」）。 */
private fun logIsEmpty(ctx: android.content.Context): Boolean =
    CrashReporter.read(ctx).isNullOrBlank()

/** 汇总版本、机型与崩溃记录。 */
private fun collectLog(ctx: android.content.Context): String {
    val crash = CrashReporter.read(ctx)?.takeIf { it.isNotBlank() } ?: "(none)"
    return buildString {
        appendLine("PreciseClock ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
        appendLine("Device: ${Build.MODEL} (${Build.DEVICE}) · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine()
        appendLine("== Crash ==")
        appendLine(crash)
    }
}
