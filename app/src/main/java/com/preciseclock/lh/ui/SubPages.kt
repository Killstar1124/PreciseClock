package com.preciseclock.lh.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

/** 界面缩放范围：对齐上游 KSU 主题页的无极调节（80%–110% 连续可调）。 */
internal const val UI_SCALE_MIN = 0.8f
internal const val UI_SCALE_MAX = 1.1f
/** 关键点：与上游 KSU 一致，吸附到 80% / 90% / 100% / 110%。 */
internal val UI_SCALE_KEY_POINTS = listOf(0.8f, 0.9f, 1.0f, 1.1f)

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
                onSelectedIndexChange = {
                    val seconds = syncOptions[it]
                    prefs.autoIntervalSec = seconds
                    if (seconds > 0) prefs.autoIntervalLastSec = seconds
                }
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
    val scope = rememberCoroutineScope()
    var showImportDialog by remember { mutableStateOf(false) }
    // 重置现在会连事件、校准与自定义源一起清（不可恢复），先弹一次确认
    var showResetDialog by remember { mutableStateOf(false) }
    // 导入覆盖确认：两种来源共用，先把将覆盖的摘要解析出来给用户看，再决定是否写盘（痛点 24）。
    var pendingImportMap by remember { mutableStateOf<Map<String, Any?>>(emptyMap()) }
    var pendingImportSource by remember { mutableStateOf("") } // "file" / "clipboard"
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
            if (!isBackupJson(obj)) return@rememberLauncherForActivityResult
            val map = HashMap<String, Any?>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.opt(k)
            }
            // 不直接覆盖：先弹确认，预览将覆盖的字段。
            pendingImportMap = map
            pendingImportSource = "file"
        }.onFailure { toast(ctx, res.getString(R.string.backup_parse_failed), useSystem = true) }
    }

    // 导出为文件：走系统文件保存选择器（SAF），让用户自选保存位置落盘，不拉起分享面板。
    // prefs.export() 会读字体/图标文件做 Base64，几 MB 的字体在主线程做会明显卡顿，
    // 所以序列化与写盘全放到 IO 线程，主线程只发结果 Toast。
    val exportToFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = JSONObject(prefs.export()).toString(2)
                    ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                    true
                }.getOrDefault(false)
            }
            toast(ctx, res.getString(if (ok) R.string.backup_exported_file else R.string.backup_export_failed))
        }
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
                    // 用户拿着备份也能看出这是哪个版本导出的。
                    // 剪贴板导出用 embedFiles=false：不塞字体/图标的 Base64（可达数 MB），
                    // 否则写进系统剪贴板会明显卡顿；要连字体一起备份请用「保存到文件」。
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val json = JSONObject(prefs.export(embedFiles = false)).toString(2)
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("precise_clock_config", json))
                                true
                            }.getOrDefault(false)
                        }
                        // 明确切回主线程、强制系统 Toast 再提示一次：Snackbar 宿主在子页
                        // 可能被遮住，系统 Toast 一定浮在最上层，用户能确实看到导出结果。
                        withContext(Dispatchers.Main) {
                            toast(ctx, res.getString(if (ok) R.string.backup_copied else R.string.backup_export_failed), useSystem = true)
                        }
                    }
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
            runCatching {
                val obj = JSONObject(text)
                // 必须是本应用的备份：空对象或 {"foo":1} 这类合法但无关的 JSON 一律拒绝，
                // 以前只判 length()==0，随手粘贴的 JSON 也会"导入成功"却什么都没恢复。
                if (!isBackupJson(obj)) {
                    toast(ctx, res.getString(R.string.backup_parse_failed), useSystem = true)
                    return@runCatching false
                }
                val map = HashMap<String, Any?>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = obj.opt(k)
                }
                // 不直接覆盖：先弹确认，预览将覆盖的字段。
                pendingImportMap = map
                pendingImportSource = "clipboard"
                true // 已转入确认弹窗，关闭输入弹窗
            }.onFailure { toast(ctx, res.getString(R.string.backup_parse_failed), useSystem = true) }
                .getOrDefault(false)
        }
    )

    // 导入覆盖确认弹窗：文件导入与剪贴板导入共用，预览将覆盖的内容后再写盘（参考恢复默认的确认）。
    AppDialog(
        show = pendingImportMap.isNotEmpty(),
        title = stringResource(R.string.backup_import_confirm_title),
        onDismissRequest = { pendingImportMap = emptyMap() }
    ) {
        val preview = importPreview(pendingImportMap)
        Column(Modifier.padding(24.dp)) {
            Text(
                text = stringResource(R.string.backup_import_confirm_message),
                style = styles.body2,
                color = scheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.backup_import_preview_label),
                style = styles.body2,
                color = scheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                Text(
                    text = preview.ifBlank { stringResource(R.string.backup_import_preview_none) },
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantActions
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { pendingImportMap = emptyMap() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        val map = pendingImportMap
                        pendingImportMap = emptyMap()
                        if (map.isNotEmpty()) {
                            prefs.import(map)
                            val ok = prefs.lastImportOk
                            if (ok) {
                                toast(ctx, res.getString(R.string.backup_imported_file), useSystem = true)
                                // 语言被导入改动时：站内切语言走 pushToSystem 写回系统，导入也要同步，
                                // 否则 App 启动又用旧的 systemLang 覆盖回旧语言。非法值归一成""。
                                if (map["app_lang"] != null) {
                                    val lang = map["app_lang"]?.toString().orEmpty()
                                        .takeIf { it in com.preciseclock.lh.LocaleHelper.SUPPORTED } ?: ""
                                    com.preciseclock.lh.LocaleHelper.pushToSystem(ctx, lang)
                                    com.preciseclock.lh.LocaleHelper.initAppLocale(lang)
                                    (ctx as? android.app.Activity)?.recreate()
                                }
                            } else {
                                toast(ctx, res.getString(R.string.backup_import_failed), useSystem = true)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.backup_import_confirm_action))
                }
            }
        }
    }
}

/** 备份键 -> 中文可读名，用于导入前预览。只展示认识且非事件/二进制的键。 */
private val IMPORT_LABELS = mapOf(
    "theme_mode" to "外观模式", "ui_style" to "界面风格", "app_lang" to "语言",
    "monet" to "壁纸取色", "ui_scale" to "界面缩放", "wallpaper" to "壁纸样式",
    "floating_bar" to "悬浮底栏", "glass_bar" to "液态玻璃", "blur_enabled" to "模糊效果",
    "source_id" to "时间源", "auto_interval" to "自动同步间隔", "compensate" to "延迟补偿",
    "custom_offset" to "自定义偏移", "overlay_window" to "悬浮窗", "island_on" to "超级岛",
    "auto_check_update" to "自动检查更新", "event_remind" to "到点提醒",
    "time_format" to "时间格式", "font_size" to "字号", "clock_font" to "时钟字体"
)

/**
 * 判断一段 JSON 是否是本应用的备份：必须带 schema 或 app_version 之一，
 * 且要能解析出至少一个已知设置键。挡住 {"foo":1} 这类合法但无关的 JSON。
 */
private fun isBackupJson(obj: JSONObject): Boolean {
    if (obj.length() == 0) return false
    if (!obj.has("schema") && !obj.has("app_version")) return false
    // 只有版本标记、没有任何真实设置也可疑：再要求命中至少一个已知键
    return IMPORT_LABELS.keys.any { obj.has(it) } ||
        obj.has("events") || obj.has("source_state") || obj.has("calib") ||
        obj.has("theme_mode") || obj.has("poetry_api") || obj.has("island_mode")
}

/** 把待导入的键值拼成可读预览，值做了截断，避免一段 base64 把弹窗撑爆。 */
private fun importPreview(map: Map<String, Any?>): String = buildString {
    val recognized = IMPORT_LABELS.filterKeys { map.containsKey(it) }
    recognized.forEach { (key, label) ->
        val raw = map[key]?.toString().orEmpty()
        val value = if (raw.length > 48) raw.take(48) + "…" else raw
        appendLine("$label：$value")
    }
    val count = map.keys.count { it !in IMPORT_LABELS && it != "events" && !it.endsWith("_b64") && it != "source_state" && it != "calib" }
    if (count > 0) appendLine("其他设置 $count 项")
    if (map.containsKey("events")) appendLine("事件列表")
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

internal fun toast(ctx: Context, msg: String, useSystem: Boolean = false) {
    // useSystem=true 时强制走系统 Toast：Snackbar 宿主在某些子页/弹窗时序下可能不可见，
    // 而系统 Toast 一定浮在最上层，适合「导出完成」这类必须看到的确认。
    if (!useSystem && AppSnackbar.attached) {
        AppSnackbar.show(msg)
    } else {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }
}
