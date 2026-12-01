package com.eta.preciseclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.OverlayController
import com.eta.preciseclock.time.Clock
import com.eta.preciseclock.time.Sources
import com.eta.preciseclock.time.TimeFmt
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.ScreenMirroring
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val TICK_MILLIS_NANOS = 33_000_000L   // 显示毫秒时 ≈30fps
private const val TICK_SECOND_NANOS = 500_000_000L  // 只显示到秒时，半秒检查一次即可

@Composable
fun TimePage(
    prefs: Prefs,
    onOpenSources: () -> Unit,
    overlayPermitted: Boolean,
    onRequestOverlay: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    // 关键：整页内容在 pager 的捕获层里，只要页面重绘，底栏的玻璃就要重采样一张新纹理。
    // 所以这里不按固定频率写状态，而是「格式化后的文本真的变了」才写一次状态：
    // 只显示到秒时，一秒才触发一次重绘（原来是 60 次），底栏的捕获层跟着只重建一次。
    val hasMillis = remember(prefs.format) { prefs.format.contains('S') }
    var timeText by remember(prefs.format) { mutableStateOf(TimeFmt.format(Clock.now, prefs.format)) }
    LaunchedEffect(prefs.format) {
        val interval = if (hasMillis) TICK_MILLIS_NANOS else TICK_SECOND_NANOS
        var lastTick = 0L
        while (true) {
            withFrameNanos { frame ->
                if (frame - lastTick >= interval) {
                    lastTick = frame
                    val next = TimeFmt.format(Clock.now, prefs.format)
                    if (next != timeText) timeText = next
                }
            }
        }
    }

    var showSourcePopup by remember { mutableStateOf(false) }
    // 自定义源可增删改排序，改动后靠这个版本号让分组与弹窗内容重新计算
    var sourcesRev by remember { mutableStateOf(0) }
    val sourceGroups = remember(sourcesRev) {
        val builtin = Sources.BUILTIN
        listOf(
            Triple("系统", "系统", listOf(Sources.SYSTEM)),
            Triple("电商", "电商平台", builtin.filter { it.id == "taobao" || it.id == "jd" || it.id == "pdd" }),
            Triple("银行", "银行", builtin.filter { it.id == "unionpay" || it.id == "citic" || it.id == "boc" }),
            Triple("自定义", "自定义", Sources.custom)
        ).filter { it.third.isNotEmpty() }
    }
    var syncing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val doSync: () -> Unit = {
        if (!syncing) {
            syncing = true
            message = ""
            scope.launch {
                val r = Clock.sync(Sources.byId(prefs.sourceId))
                syncing = false
                message = if (r.ok) "已同步 · ${r.rttMs}ms" else "同步失败：${r.message}"
            }
        }
    }

    // 自动同步已经移到 Application（AutoSync），这里只负责手动同步

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text(
                    text = timeText,
                    style = styles.title1.copy(
                        fontFamily = clockComposeFamily(prefs.clockFont, prefs, ctx),
                        fontWeight = clockComposeWeight(prefs.clockWeight),
                        fontSize = 32.sp
                    ),
                    color = scheme.onSurface,
                    maxLines = 1
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (Clock.lastSyncAt > 0) Color(0xFF34C759) else scheme.outline
                            )
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = Clock.label,
                        style = styles.footnote1,
                        color = scheme.onSurfaceVariantSummary
                    )
                }
            }
        }

        groupCard {
            // Clock 是普通 object，字段变化不会触发 Compose 重组；
            // 读一下 version（Compose State）保证同步完成后这块会刷新
            val syncRev = Clock.version
            val offsetText = remember(syncRev) { TimeFmt.signed(Clock.offsetMs) }
            val rttText = remember(syncRev) { "${Clock.rttMs}ms" }
            val lastText = remember(syncRev) {
                if (Clock.lastSyncAt == 0L) "--" else TimeFmt.format(Clock.lastSyncAt, "HH:mm:ss")
            }
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCell("时差", offsetText, Modifier.weight(1f))
                StatCell("网络延迟", rttText, Modifier.weight(1f))
                StatCell("上次同步", lastText, Modifier.weight(1f))
            }
        }

        groupTitle("时间源")
        groupCard {
            // 排序/删除都挪到二级页（时间源管理），这里只负责入口和当前值。
            ArrowPreference(
                title = "时间源",
                summary = "当前：${Sources.byId(prefs.sourceId).label}",
                startAction = { LeadingIcon(AppIcons.history) },
                onClick = onOpenSources
            )
        }

        groupTitle("操作")
        groupCard {
            ArrowPreference(
                title = "立即同步",
                summary = message.ifBlank { if (syncing) "同步中…" else "重新拉取服务器时间" },
                // 同步中把图标换成转圈：文字变色太不明显，一眼看不出在干活
                startAction = {
                    if (syncing) {
                        CircularProgressIndicator(size = 22.dp)
                    } else {
                        LeadingIcon(AppIcons.refresh)
                    }
                },
                onClick = doSync
            )
            SwitchPreference(
                title = "悬浮时钟",
                summary = if (overlayPermitted) "在其他应用上层显示时间" else "需要先授予悬浮窗权限",
                checked = prefs.overlayOn,
                startAction = { LeadingIcon(AppIcons.appWindow) },
                onCheckedChange = { on ->
                    prefs.overlayOn = on
                    if (on) {
                        if (overlayPermitted) OverlayController.show(ctx) else onRequestOverlay()
                    } else {
                        OverlayController.hide(ctx)
                    }
                }
            )
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    Column(modifier) {
        Text(text = value, style = styles.title3, color = scheme.onSurface, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(text = label, style = styles.footnote2, color = scheme.onSurfaceVariantSummary)
    }
}

/** 只取主机名，弹窗里放完整 URL 会折行把行高撑爆。 */
private fun hostOf(url: String): String? {
    if (url.isBlank()) return null
    return runCatching {
        java.net.URI(url).host?.removePrefix("www.")
    }.getOrNull()
}

/** 弹窗里的小箭头：上移 / 下移。ChevronForward 旋转 ±90° 得到上下箭头。 */
@Composable
private fun TinyArrow(up: Boolean, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = { if (enabled) onClick() },
        modifier = Modifier.size(26.dp),
        enabled = enabled,
        minWidth = 26.dp,
        minHeight = 26.dp,
        cornerRadius = 13.dp
    ) {
        Icon(
            imageVector = AppIcons.chevronRight,
            contentDescription = if (up) "上移" else "下移",
            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            modifier = Modifier
                .size(14.dp)
                .graphicsLayer { rotationZ = if (up) -90f else 90f }
        )
    }
}
