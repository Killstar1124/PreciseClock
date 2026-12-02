package com.eta.preciseclock.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.CHANGELOG
import com.eta.preciseclock.data.ChangelogCategory
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.time.Clock
import com.eta.preciseclock.time.Sources
import com.eta.preciseclock.time.TimeFmt
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ---------------- 主题与颜色 ----------------

/** 界面缩放档位：数值用于 LocalDensity，名称用于显示 */
internal val UI_SCALES = listOf(
    0.75f to "紧凑 (75%)",
    0.85f to "较小 (85%)",
    0.9f to "标准 (90%)",
    1.0f to "跟随系统 (100%)",
    1.1f to "较大 (110%)"
)

/** 当前缩放值对应的档位下标 */
internal fun scaleIndexOf(scale: Float): Int =
    UI_SCALES.indexOfFirst { it.first == scale }.coerceAtLeast(0)

internal val THEME_KEYS = listOf("system", "light", "dark")

// ---------------- 校时 ----------------

@Composable
fun SyncPage(
    prefs: Prefs,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onOpenCustomSources: () -> Unit = {}
) {
    val syncOptions = listOf(0, 5, 10, 30, 60, 120, 300)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            OverlayDropdownPreference(
                title = stringResource(R.string.sync_auto_title),
                summary = stringResource(R.string.sync_auto_summary),
                startAction = { LeadingIcon(AppIcons.refresh) },
                items = syncOptions.map {
                    if (it == 0) stringResource(R.string.sync_off)
                    else stringResource(R.string.sync_seconds, it)
                },
                selectedIndex = syncOptions.indexOf(prefs.autoIntervalSec).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.autoIntervalSec = syncOptions[it] }
            )
            SwitchPreference(
                title = stringResource(R.string.sync_compensate_title),
                summary = stringResource(R.string.sync_compensate_summary),
                checked = prefs.compensateDelay,
                startAction = { LeadingIcon(AppIcons.gauge) },
                onCheckedChange = { prefs.compensateDelay = it }
            )
            SliderPreference(
                value = prefs.customOffsetMs.toFloat(),
                onValueChange = { prefs.customOffsetMs = it.toInt() },
                title = stringResource(R.string.sync_offset_title),
                summary = stringResource(R.string.sync_offset_summary),
                startAction = { LeadingIcon(AppIcons.tune) },
                valueText = TimeFmt.signed(prefs.customOffsetMs.toLong()),
                valueRange = -5000f..5000f,
                steps = 99,
                showKeyPoints = true,
                keyPoints = listOf(-5000f, -2500f, 0f, 2500f, 5000f)
            )
        }
    }
}

// ---------------- 备份与恢复 ----------------

@Composable
fun BackupPage(
    prefs: Prefs,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    var showImportDialog by remember { mutableStateOf(false) }

    // 从文件导入：系统文件选择器，读 JSON / 纯文本配置
    val importFromFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val text = ctx.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.use { it.readText() }
                ?: return@rememberLauncherForActivityResult
            val obj = JSONObject(text)
            val map = HashMap<String, Any?>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.opt(k)
            }
            prefs.import(map)
            toast(ctx, ctx.getString(R.string.backup_imported_file))
        }.onFailure { toast(ctx, ctx.getString(R.string.backup_parse_failed)) }
    }

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            ArrowPreference(
                title = stringResource(R.string.backup_export_title),
                summary = stringResource(R.string.backup_export_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = {
                    // schema/app_version 也写进备份：以后字段变了能按版本决定怎么读，
                    // 用户拿着备份也能看出这是哪个版本导出的
                    val json = JSONObject(prefs.export()).toString(2)
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("precise_clock_config", json))
                    toast(ctx, ctx.getString(R.string.backup_copied))
                }
            )
            ArrowPreference(
                title = stringResource(R.string.backup_share_title),
                summary = stringResource(R.string.backup_share_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = {
                    runCatching {
                        val dir = java.io.File(ctx.filesDir, "backup").apply { mkdirs() }
                        val file = java.io.File(dir, "precise-clock-config.json")
                        file.writeText(JSONObject(prefs.export()).toString(2))
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            ctx, "${ctx.packageName}.fileprovider", file
                        )
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(android.content.Intent.createChooser(send, ctx.getString(R.string.backup_share_chooser)))
                    }.onFailure { toast(ctx, ctx.getString(R.string.backup_export_failed)) }
                }
            )
            ArrowPreference(
                title = stringResource(R.string.backup_import_title),
                summary = stringResource(R.string.backup_import_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = { showImportDialog = true }
            )
            ArrowPreference(
                title = stringResource(R.string.backup_import_file_title),
                summary = stringResource(R.string.backup_import_file_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = {
                    importFromFile.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )
            ArrowPreference(
                title = stringResource(R.string.backup_reset_title),
                summary = stringResource(R.string.backup_reset_summary),
                startAction = { LeadingIcon(AppIcons.refresh) },
                onClick = {
                    prefs.resetAll()
                    toast(ctx, ctx.getString(R.string.backup_reset_done))
                }
            )
        }
    }

    if (showImportDialog) {
        InputDialog(
            title = stringResource(R.string.backup_import_title),
            initial = clipboardText(ctx),
            label = stringResource(R.string.backup_dialog_label),
            singleLine = false,
            summary = stringResource(R.string.backup_dialog_summary),
            onDismiss = { showImportDialog = false },
            onConfirm = { text ->
                runCatching {
                    val obj = JSONObject(text)
                    val map = HashMap<String, Any?>()
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        map[k] = obj.opt(k)
                    }
                    prefs.import(map)
                }.isSuccess
            }
        )
    }
}

/** 读取剪贴板首段文本，用于给导入弹窗预填。 */
private fun clipboardText(ctx: android.content.Context): String = runCatching {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
}.getOrDefault("")

// ---------------- 纯文本页（更新日志 / 隐私协议） ----------------

@Composable
fun TextInfoPage(
    paragraphs: List<String>,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            Column(Modifier.padding(20.dp)) {
                paragraphs.forEachIndexed { index, p ->
                    if (index > 0) Spacer(Modifier.height(12.dp))
                    Text(text = p, style = styles.body2, color = scheme.onSurface)
                }
            }
        }
    }
}

/** 更新日志：每个版本一张卡片，版本号 + 发布日期，条目按分类分组展示。 */
@Composable
fun ChangelogPage(
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        CHANGELOG.forEach { version ->
            groupCard {
                Column(Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "v${version.version}",
                            style = styles.title3,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface
                        )
                        version.date?.let {
                            Text(
                                text = it,
                                style = styles.body2,
                                color = scheme.onSurfaceVariantActions
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    ChangelogCategory.values().forEach { category ->
                        val items = version.entries.filter { it.category == category }
                        if (items.isEmpty()) return@forEach

                        Text(
                            text = stringResource(category.labelRes),
                            style = styles.body2,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        items.forEach { entry ->
                            Text(
                                text = "· ${entry.text}",
                                style = styles.body2,
                                color = scheme.onSurface
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

internal fun toast(ctx: Context, msg: String) {
    if (AppSnackbar.attached) {
        AppSnackbar.show(msg)
    } else {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }
}
