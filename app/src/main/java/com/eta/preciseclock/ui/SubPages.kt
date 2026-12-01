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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.time.Clock
import com.eta.preciseclock.time.Sources
import com.eta.preciseclock.time.TimeFmt
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Backup
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.ScreenMirroring
import top.yukonga.miuix.kmp.icon.extended.Background
import top.yukonga.miuix.kmp.icon.extended.ZoomOut
import top.yukonga.miuix.kmp.icon.extended.Background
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

internal val THEME_MODES = listOf("跟随系统", "浅色", "深色")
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
                title = "自动同步",
                summary = "按固定间隔重新校准，会消耗少量流量",
                startAction = { LeadingIcon(AppIcons.refresh) },
                items = syncOptions.map { if (it == 0) "关闭" else "$it 秒" },
                selectedIndex = syncOptions.indexOf(prefs.autoIntervalSec).coerceAtLeast(0),
                onSelectedIndexChange = { prefs.autoIntervalSec = syncOptions[it] }
            )
            SwitchPreference(
                title = "网络延迟补偿",
                summary = "只对电商/银行这类 HTTP 源生效：按往返延迟的一半修正。NTP 源自带校正，不重复补偿",
                checked = prefs.compensateDelay,
                onCheckedChange = { prefs.compensateDelay = it }
            )
            SliderPreference(
                value = prefs.customOffsetMs.toFloat(),
                onValueChange = { prefs.customOffsetMs = it.toInt() },
                title = "自定义时差",
                summary = "在同步结果上再叠加一个固定偏移",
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

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            ArrowPreference(
                title = "导出配置",
                summary = "把当前配置复制到剪贴板",
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = {
                    // schema/app_version 也写进备份：以后字段变了能按版本决定怎么读，
                    // 用户拿着备份也能看出这是哪个版本导出的
                    val json = JSONObject(prefs.export()).toString(2)
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("precise_clock_config", json))
                    toast(ctx, "配置已复制到剪贴板")
                }
            )
            ArrowPreference(
                title = "导入配置",
                summary = "从剪贴板文本恢复配置",
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = { showImportDialog = true }
            )
            ArrowPreference(
                title = "恢复默认设置",
                summary = "把所有选项恢复到初始状态",
                startAction = { LeadingIcon(AppIcons.refresh) },
                onClick = {
                    prefs.resetAll()
                    toast(ctx, "已恢复默认设置")
                }
            )
        }
    }

    if (showImportDialog) {
        InputDialog(
            title = "导入配置",
            initial = clipboardText(ctx),
            label = "粘贴配置文本",
            singleLine = false,
            summary = "粘贴此前导出的配置文本，导入会覆盖同名选项；老备份（没有 schema 字段）也能导入，缺的字段保持现状。",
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

internal fun toast(ctx: Context, msg: String) {
    if (AppSnackbar.attached) {
        AppSnackbar.show(msg)
    } else {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }
}
