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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.BuildConfig
import com.eta.preciseclock.CrashLogActivity
import com.eta.preciseclock.CrashReporter
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Events
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.time.Clock
import com.eta.preciseclock.time.ReminderAlarms
import com.eta.preciseclock.time.Sources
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
    val res = LocalResources.current

    // 保存到文件：系统文件选择器，自选位置落盘纯文本日志
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        // 成功提示不能写在 runCatching 里面：流为 null 或写入抛异常时，
        // 以前要么「什么都没发生」、要么反过来误报「已保存」。
        val ok = runCatching {
            val text = collectLog(ctx)
            val stream = ctx.contentResolver.openOutputStream(uri) ?: return@runCatching false
            stream.bufferedWriter().use { it.write(text) }
            true
        }.getOrDefault(false)
        Toast.makeText(
            ctx,
            res.getString(if (ok) R.string.about_log_saved else R.string.about_log_save_failed),
            Toast.LENGTH_SHORT
        ).show()
    }

    OverlayDialog(
        show = show,
        title = stringResource(R.string.about_log_title),
        onDismissRequest = onDismiss
    ) {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = stringResource(R.string.crash_log_app_name),
                startAction = { LeadingIcon(AppIcons.report) },
                onClick = {
                    runCatching {
                        ctx.startActivity(Intent(ctx, CrashLogActivity::class.java))
                    }
                }
            )
            ArrowPreference(
                title = stringResource(R.string.about_log_save),
                startAction = { LeadingIcon(AppIcons.save) },
                onClick = {
                    if (logIsEmpty(ctx)) {
                        Toast.makeText(ctx, res.getString(R.string.about_log_empty), Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(ctx, res.getString(R.string.about_log_empty), Toast.LENGTH_SHORT).show()
                        return@ArrowPreference
                    }
                    val text = collectLog(ctx)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TITLE, res.getString(R.string.about_log_title))
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    val resolved = runCatching {
                        ctx.packageManager.resolveActivity(send, 0)
                    }.getOrNull()
                    if (resolved != null) {
                        ctx.startActivity(Intent.createChooser(send, res.getString(R.string.about_log_title)))
                    } else {
                        Toast.makeText(ctx, res.getString(R.string.about_log_share_noapp), Toast.LENGTH_SHORT).show()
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

/** 诊断报告是否为空（基本信息一定有内容，仅做兜底）。 */
private fun logIsEmpty(ctx: android.content.Context): Boolean =
    collectLog(ctx).isBlank()

/**
 * 汇总一份可直接发回的诊断报告：版本机型、当前时间源与同步状态、提醒相关权限、
 * 事件列表、关键设置，最后附上次崩溃栈。之前只装崩溃记录，没崩过就显示「暂无日志」，
 * 实际排查时最有用的源/权限/事件状态反而没带出来。
 */
private fun collectLog(ctx: android.content.Context): String {
    val prefs = Prefs.get(ctx)
    val source = Sources.byId(Clock.currentId)
    val crash = CrashReporter.read(ctx)?.takeIf { it.isNotBlank() }

    return buildString {
        appendLine("PreciseClock ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
        appendLine("Device: ${Build.MODEL} (${Build.DEVICE}) · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine()

        appendLine("== Time source ==")
        appendLine("current: ${Clock.currentId} (${source.label})")
        appendLine("offset: ${Clock.offsetMs + Clock.extraMs} ms (raw ${Clock.offsetMs} + extra ${Clock.extraMs}) · rtt: ${Clock.rttMs} ms")
        if (Clock.lastSyncAt > 0L) appendLine("last sync: ${fmt(Clock.lastSyncAt)}")
        // 校准龄期直接写进诊断：排查「时间看着准其实用的是几小时前的偏移」时这是关键一行
        appendLine(
            "calibration age: ${
                Clock.calibrationAgeMs()?.let { "${it / 60_000} min" } ?: "none"
            }${if (Clock.calibrationIsStale()) " (stale)" else ""}"
        )
        appendLine("last error: ${Clock.lastError.ifBlank { "-" }}")
        appendLine("failure: ${Clock.lastFailure?.name ?: "-"}")
        appendLine()

        appendLine("== Permissions ==")
        appendLine("notifications: ${ReminderAlarms.canNotify(ctx)}")
        appendLine("exact alarm: ${ReminderAlarms.canScheduleExact(ctx)}")
        appendLine("battery unrestricted: ${ReminderAlarms.batteryUnrestricted(ctx)}")
        appendLine()

        appendLine("== Events (${Events.all().size}) ==")
        val events = Events.all()
        if (events.isEmpty()) {
            appendLine("- (none)")
        } else {
            events.forEach { e ->
                appendLine(
                    "- ${e.title.ifBlank { "(untitled)" }} | target ${fmt(e.targetMillis)} | " +
                        "active=${e.active} | repeat=${e.repeat} | lead=${e.leadMinutes}min"
                )
            }
        }
        appendLine()

        appendLine("== Settings ==")
        appendLine("remind: ${prefs.eventRemind} · auto sync interval: ${prefs.autoIntervalSec}s")
        appendLine("overlay: ${prefs.overlayWindow} · island: ${prefs.islandOn}")
        appendLine("lang: ${prefs.appLang.ifBlank { "system" }} · theme: ${prefs.themeMode}")
        appendLine()

        appendLine("== Crash ==")
        appendLine(crash ?: "(none)")
    }
}

private fun fmt(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ms))
