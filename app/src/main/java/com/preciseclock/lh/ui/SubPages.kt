package com.preciseclock.lh.ui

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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.CHANGELOG
import com.preciseclock.lh.data.CHANGELOG_EARLIER_EN
import com.preciseclock.lh.data.CHANGELOG_EARLIER_ZH
import com.preciseclock.lh.data.ChangelogCategory
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.time.TimeFmt
import org.json.JSONObject
import com.preciseclock.lh.ui.MButton as Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MDropdownPreference as OverlayDropdownPreference
import com.preciseclock.lh.ui.MSliderPreference as SliderPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

// ---------------- 主题与颜色 ----------------

/** 界面缩放档位：数值用于 LocalDensity，档位名不展示，设置行只显示百分比 */
internal val UI_SCALES = listOf(0.75f, 0.85f, 0.9f, 1.0f, 1.1f)

/** 当前缩放值对应的档位下标 */
internal fun scaleIndexOf(scale: Float): Int =
    UI_SCALES.indexOfFirst { it == scale }.coerceAtLeast(0)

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
        groupCardRows(
            {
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
            },
            {
            SwitchPreference(
                title = stringResource(R.string.sync_compensate_title),
                summary = stringResource(R.string.sync_compensate_summary),
                checked = prefs.compensateDelay,
                startAction = { LeadingIcon(AppIcons.gauge) },
                onCheckedChange = { prefs.compensateDelay = it }
            )
            },
            {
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
            },
        )
    }
}

// ---------------- 备份与恢复 ----------------

@Composable
fun BackupPage(
    prefs: Prefs,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val scheme = appColors()
    val styles = appTextStyles()
    val ctx = LocalContext.current
    val res = LocalResources.current
    var showImportDialog by remember { mutableStateOf(false) }
    // 重置现在会连事件、校准与自定义源一起清（不可恢复），先弹一次确认
    var showResetDialog by remember { mutableStateOf(false) }
    // 弹窗常驻，剪贴板只在打开那一刻读一次，避免每次重组都读剪贴板。
    var importInitial by remember { mutableStateOf("") }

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
            toast(ctx, res.getString(R.string.backup_imported_file))
        }.onFailure { toast(ctx, res.getString(R.string.backup_parse_failed)) }
    }

    // 导出为文件：走系统文件保存选择器（SAF），让用户自选保存位置落盘，不拉起分享面板。
    val exportToFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val json = JSONObject(prefs.export()).toString(2)
            ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
            toast(ctx, res.getString(R.string.backup_exported_file))
        }.onFailure { toast(ctx, res.getString(R.string.backup_export_failed)) }
    }

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCardRows(
            {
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
                    toast(ctx, res.getString(R.string.backup_copied))
                }
            )
            },
            {
            ArrowPreference(
                title = stringResource(R.string.backup_share_title),
                summary = stringResource(R.string.backup_share_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = {
                    exportToFile.launch("precise-clock-config.json")
                }
            )
            },
            {
            ArrowPreference(
                title = stringResource(R.string.backup_import_title),
                summary = stringResource(R.string.backup_import_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = {
                    importInitial = clipboardText(ctx)
                    showImportDialog = true
                }
            )
            },
            {
            ArrowPreference(
                title = stringResource(R.string.backup_import_file_title),
                summary = stringResource(R.string.backup_import_file_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = {
                    importFromFile.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )
            },
            {
            ArrowPreference(
                title = stringResource(R.string.backup_reset_title),
                summary = stringResource(R.string.backup_reset_summary),
                startAction = { LeadingIcon(AppIcons.refresh) },
                onClick = { showResetDialog = true }
            )
            },
        )
    }

    // 恢复默认：清设置 + 事件 + 校准 + 自定义源，不可撤销，故先确认
    AppDialog(
        show = showResetDialog,
        title = stringResource(R.string.backup_reset_confirm_title),
        onDismissRequest = { showResetDialog = false }
    ) {
        Column(Modifier.padding(24.dp)) {
            Text(
                text = stringResource(R.string.backup_reset_confirm_message),
                style = styles.body2,
                color = scheme.onSurface
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        showResetDialog = false
                        val langBefore = prefs.appLang
                        prefs.resetAll()
                        // 站内语言已回到「跟随系统」，系统侧的应用级覆盖也必须清掉，
                        // 否则系统设置里仍显示着旧语言，重建后行为与显示不一致
                        com.preciseclock.lh.LocaleHelper.pushToSystem(ctx, "")
                        toast(ctx, res.getString(R.string.backup_reset_done))
                        // 重置会把应用内语言改回「跟随系统」：Activity 的 base context 仍是旧语言包过的，
                        // 不重建的话英文界面会一直显示英文，和「跟随系统（中文）」的设置对不上。
                        if (langBefore.isNotBlank()) (ctx as? android.app.Activity)?.recreate()
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.backup_reset_title))
                }
            }
        }
    }

    InputDialog(
        show = showImportDialog,
        title = stringResource(R.string.backup_import_title),
        initial = importInitial,
        label = stringResource(R.string.backup_dialog_label),
        singleLine = false,
        summary = stringResource(R.string.backup_dialog_summary),
        // 失败时用备份专用的错误文案，别再退化成通用的「输入不正确」
        errorText = res.getString(R.string.backup_parse_failed),
        onDismiss = { showImportDialog = false },
        onConfirm = { text ->
            val ok = runCatching {
                val obj = JSONObject(text)
                // 空对象当坏备份处理：以前这种「合法 JSON、但没有一个字段」会静默成功
                if (obj.length() == 0) return@runCatching false
                val map = HashMap<String, Any?>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = obj.opt(k)
                }
                prefs.import(map)
                true
            }.getOrDefault(false)
            // 成功也给一声回执，否则弹窗一关用户不知道到底导入了没有
            if (ok) toast(ctx, res.getString(R.string.backup_imported_file))
            ok
        }
    )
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
    val scheme = appColors()
    val styles = appTextStyles()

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
    val scheme = appColors()
    val styles = appTextStyles()
    // 更新日志条目是数据而非资源，按当前生效语言取中文或英文（appLang 为空时即系统语言）
    val english = LocalConfiguration.current.locales.let { if (it.size() > 0) it[0].language else "" } == "en"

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
                                text = "· ${if (english) entry.en else entry.zh}",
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
        // 列表只保留最近若干版本，末尾说明完整历史在哪
        groupCard {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = if (english) CHANGELOG_EARLIER_EN else CHANGELOG_EARLIER_ZH,
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantSummary
                )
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
