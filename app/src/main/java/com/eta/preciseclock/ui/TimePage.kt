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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.preciseclock.R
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
    val tSource = stringResource(R.string.group_time_source)
    val tActions = stringResource(R.string.group_actions)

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
    val gSystem = stringResource(R.string.grp_system)
    val gEcom = stringResource(R.string.grp_ecommerce)
    val gBank = stringResource(R.string.grp_bank)
    val gCustom = stringResource(R.string.grp_custom)
    val sourceGroups = remember(sourcesRev) {
        val builtin = Sources.BUILTIN
        listOf(
            Triple(gSystem, gSystem, listOf(Sources.SYSTEM)),
            Triple(gEcom, gEcom, builtin.filter { it.id == "taobao" || it.id == "jd" || it.id == "pdd" }),
            Triple(gBank, gBank, builtin.filter { it.id == "unionpay" || it.id == "citic" || it.id == "boc" }),
            Triple(gCustom, gCustom, Sources.custom)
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
                message = if (r.ok) ctx.getString(R.string.time_synced, r.rttMs)
                else ctx.getString(R.string.time_sync_failed, r.message)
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
                    val statusColor = when {
                        Clock.lastError.isNotBlank() -> Color(0xFFE53935)
                        Clock.lastSyncAt > 0L -> Color(0xFF34C759)
                        else -> scheme.outline
                    }
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = Clock.label,
                        style = styles.footnote1,
                        color = scheme.onSurfaceVariantSummary
                    )
                }
                if (Clock.lastError.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.time_sync_failed, Clock.lastError),
                        style = styles.footnote2,
                        color = Color(0xFFE53935)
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
                StatCell(stringResource(R.string.time_stat_offset), offsetText, Modifier.weight(1f))
                StatCell(stringResource(R.string.time_stat_rtt), rttText, Modifier.weight(1f))
                StatCell(stringResource(R.string.time_stat_last_sync), lastText, Modifier.weight(1f))
            }
        }

        groupTitle(tSource)
        groupCard {
            // 排序/删除都挪到二级页（时间源管理），这里只负责入口和当前值。
            ArrowPreference(
                title = stringResource(R.string.group_time_source),
                summary = stringResource(R.string.time_source_summary, Sources.byId(prefs.sourceId).label),
                startAction = { LeadingIcon(AppIcons.history) },
                onClick = onOpenSources
            )
        }

        groupTitle(tActions)
        groupCard {
            ArrowPreference(
                title = stringResource(R.string.time_sync_title),
                summary = message.ifBlank { if (syncing) stringResource(R.string.time_syncing) else stringResource(R.string.time_sync_idle) },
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
                title = stringResource(R.string.time_overlay_title),
                summary = if (overlayPermitted) stringResource(R.string.time_overlay_summary_on)
                else stringResource(R.string.time_overlay_summary_perm),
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
            contentDescription = if (up) stringResource(R.string.cd_up) else stringResource(R.string.cd_down),
            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            modifier = Modifier
                .size(14.dp)
                .graphicsLayer { rotationZ = if (up) -90f else 90f }
        )
    }
}
