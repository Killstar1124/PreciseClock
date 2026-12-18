package com.preciseclock.lh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Events
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.data.QuotesData
import com.preciseclock.lh.data.PoemStore
import java.time.LocalDate
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.ReminderAlarms
import com.preciseclock.lh.time.Sources
import com.preciseclock.lh.time.labelText
import com.preciseclock.lh.time.TimeFmt
import com.preciseclock.lh.time.SyncHistoryEntry
import com.preciseclock.lh.time.SyncQuality
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Icon
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.core.net.toUri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TICK_MILLIS_NANOS = 16_000_000L   // 毫秒显示：稳定 16ms 一刷，不逐帧闪
private const val TICK_SECOND_NANOS = 500_000_000L  // 只显示到秒时，半秒检查一次即可

// 引导加电池白名单是悬浮时钟的后台常驻前提，lint 的 Play 政策提示在此不适用
@android.annotation.SuppressLint("BatteryLife")
@Composable
fun TimePage(
    prefs: Prefs,
    onOpenSources: () -> Unit,
    onOpenEvents: () -> Unit,
    overlayPermitted: Boolean,
    onRequestOverlay: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val res = LocalResources.current
    val isMaterial = LocalUiStyle.current == "material"
    val scheme = appColors()
    val styles = appTextStyles()
    val tActions = stringResource(R.string.group_actions)

    // 关键：整页内容在 pager 的捕获层里，只要页面重绘，底栏的玻璃就要重采样一张新纹理。
    // 所以这里不按固定频率写状态，而是「格式化后的文本真的变了」才写一次状态：
    // 只显示到秒时，一秒才触发一次重绘（原来是 60 次），底栏的捕获层跟着只重建一次。
    val hasMillis = remember(prefs.format) { prefs.format.contains('S') }
    var timeText by remember(prefs.format) { mutableStateOf(TimeFmt.format(Clock.now, prefs.format)) }
    var nowState by remember { mutableLongStateOf(Clock.now) }
    // 有进行中倒计时时默认显示剩余时长；事件切换（id 变）时重置回倒计时态。
    var showCountdown by remember { mutableStateOf(true) }
    // 只在用户正看着这一页时才逐帧刷新：相邻页也会被组合保留，
    // 不停的话哪怕停在设置页，毫秒格式也会一直在后台按 16ms 空转。
    val pageActive = LocalPageActive.current
    // tick 循环里要读 showCountdown，但它不在 effect key 里（加进去会重启循环、丢掉
    // lastTick/lastSecondTick 节拍）。用 rememberUpdatedState 让循环始终读到最新值，
    // 避免闭包捕获启动那一刻的旧值导致切回「看当前时间」后毫秒仍半秒一跳。
    val showCountdownUpdated by rememberUpdatedState(showCountdown)
    LaunchedEffect(prefs.format, pageActive) {
        if (!pageActive) {
            // 切回来时先把时间对齐一次，再继续跑循环
            val now = Clock.now
            nowState = now
            timeText = TimeFmt.format(now, prefs.format)
            return@LaunchedEffect
        }
        var lastTick = 0L
        var lastSecondTick = 0L
        while (true) {
            withFrameNanos { frame ->
                // 毫秒模式用固定 16ms 稳定节拍，不跟屏幕帧逐帧闪；
                // 只显示到秒或正在倒计时仍用半秒检查，最终只在文本变更时触发重组。
                val counting = Events.active(Clock.now) != null && showCountdownUpdated
                val interval = if (hasMillis && !counting) TICK_MILLIS_NANOS else TICK_SECOND_NANOS
                if (frame - lastTick >= interval) {
                    lastTick = frame
                    val now = Clock.now
                    val next = TimeFmt.format(now, prefs.format)
                    if (next != timeText) timeText = next
                    // nowState 只被秒级语义读取（事件 / 校准时效 / 倒计时文本），
                    // 没必要跟着毫秒每 16ms 写一次，否则整页高频重组、掉帧。
                    // 降为每半秒一次：既覆盖「校准时效」的精度，又大幅减少重组。
                    if (frame - lastSecondTick >= TICK_SECOND_NANOS) {
                        lastSecondTick = frame
                        nowState = now
                    }
                }
            }
        }
    }

    var syncing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showSyncHistory by remember { mutableStateOf(false) }
    var permTick by remember { mutableIntStateOf(0) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { permTick++ }
    val batteryOk = remember(permTick) { ReminderAlarms.batteryUnrestricted(ctx) }
    val scope = rememberCoroutineScope()
    // 当前时间源的显示名：内置源按界面语言取名，自定义源用用户填的名字。
    val currentSourceLabel = Sources.byId(prefs.sourceId).labelText(ctx)

    val doSync: () -> Unit = {
        if (!syncing) {
            syncing = true
            message = ""
            scope.launch {
                val r = Clock.sync(Sources.byId(prefs.sourceId))
                syncing = false
                message = if (r.ok) res.getString(R.string.time_synced, r.rttMs)
                // 失败原因用归类标签，按当前界面语言取文案；没有归类才回退到原始异常消息。
                else res.getString(
                    R.string.time_sync_failed,
                    r.failure?.let { res.getString(it.labelRes) } ?: r.message
                )
            }
        }
    }

    // 自动同步已经移到 Application（AutoSync），这里只负责手动同步

    // 浮钮关掉时，首页回到旧入口：列表里一行「启动悬浮窗」，行为与浮钮完全一致。
    val prefsRev by prefs.revision.collectAsState()
    // 读一下 revision，prefs 改动（含浮钮开关、悬浮窗开关）后这段才会重新计算
    val fabOff = remember(prefsRev) { !prefs.fabEnabled }
    // 首页底部有一颗右下角启动浮钮，列表末尾多留一格高度，滚到底也不会被它压住；
    // 浮钮关掉后那格留白也就没必要了。
    val listPadding = PaddingValues(
        top = contentPadding.calculateTopPadding(),
        bottom = contentPadding.calculateBottomPadding() + if (fabOff) 12.dp else 92.dp
    )
    val overlayRunning = remember(prefsRev, overlayPermitted) {
        isOverlayEffectivelyRunning(prefs, overlayPermitted)
    }
    // 首页一言：订阅 PoemStore，设置页「换一句」会同步到这里；
    // 联网源带 60s 缓存，切页回来不会反复打 API。
    val poemFlow by PoemStore.current.collectAsState()
    val poem = poemFlow ?: remember { PoemStore.display() }
    val today = LocalDate.now()
    LaunchedEffect(today, pageActive, prefs.poetrySource, prefs.poetryApi) {
        if (!prefs.showHomePoetry || !pageActive) return@LaunchedEffect
        PoemStore.refresh(
            online = prefs.poetrySource == "online",
            apiUrl = prefs.poetryApi,
            force = false,
        )
    }
    // 纪念句按天刷新：App 跨零点常驻时不会停在昨天的纪念语。
    val dateQuote = remember(today) { QuotesData.quoteFor(today) }

    PageList(contentPadding = listPadding, scrollBehavior = scrollBehavior) {
        if (prefs.showHomePoetry) {
            groupCard {
                val isDateSpecific = dateQuote != null
                val poemText = dateQuote ?: poem.content
                val originText = poem.origin?.takeIf { prefs.poetryShowOrigin && !isDateSpecific }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch {
                                PoemStore.refresh(
                                    online = prefs.poetrySource == "online",
                                    apiUrl = prefs.poetryApi,
                                    force = true,
                                )
                            }
                        }
                        .padding(horizontal = if (isMaterial) 16.dp else 20.dp,
                            vertical = if (isMaterial) 14.dp else 16.dp)
                ) {
                    Text(
                        text = poemText,
                        style = if (isMaterial) MaterialTheme.typography.bodyLarge
                        else styles.body1,
                        color = if (isMaterial) MaterialTheme.colorScheme.onSurface
                        else scheme.onSurface,
                    )
                    if (originText != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = originText,
                            style = if (isMaterial) MaterialTheme.typography.bodySmall
                            else styles.footnote1,
                            color = if (isMaterial) MaterialTheme.colorScheme.onSurfaceVariant
                            else scheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }

        // 时钟 / 事件 / 统计合为一张分段卡，与其它页面的 SegmentedColumn 观感一致：
        // 首段上圆角、末段下圆角、段间细缝，不再是三张各自独立的卡。
        groupCardCustomRows(
            {
                        val active = Events.active(nowState)
                        // 事件切换（id 变）时重置回倒计时态。
                        LaunchedEffect(active?.id) { showCountdown = true }
                        val inCountdown = active != null && showCountdown
                        val mainText = if (inCountdown) {
                            Events.countdownText(active.targetMillis, nowState)
                        } else {
                            timeText
                        }
                        // Material 的 groupCard 不再带内边距（内容自己负责），这里给 16dp，
                        // 与 KSU 卡片内容边距一致；Miuix 仍用原来的 20/18dp。
                        Column(
                            Modifier
                                .padding(horizontal = if (isMaterial) 16.dp else 20.dp,
                                    vertical = if (isMaterial) 15.dp else 18.dp)
                                .then(
                                    if (active != null)
                                        Modifier.clickable { showCountdown = !showCountdown }
                                    else Modifier
                                )
                        ) {
                            Text(
                                text = mainText,
                                style = if (isMaterial) MaterialTheme.typography.headlineLarge.copy(
                                    fontFamily = clockComposeFamily(prefs.clockFont, prefs, ctx),
                                    fontWeight = clockComposeWeight(prefs.clockWeight)
                                )
                                else styles.title1.copy(
                                    fontFamily = clockComposeFamily(prefs.clockFont, prefs, ctx),
                                    fontWeight = clockComposeWeight(prefs.clockWeight),
                                    fontSize = 32.sp
                                ),
                                color = if (isMaterial) MaterialTheme.colorScheme.onSurface else scheme.onSurface,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(6.dp))
                            if (inCountdown) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isMaterial) MaterialTheme.colorScheme.primary else scheme.primary)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = active.title.ifBlank { stringResource(R.string.event_default_title) },
                                        style = if (isMaterial) MaterialTheme.typography.bodyMedium
                                        else styles.footnote1,
                                        color = if (isMaterial) MaterialTheme.colorScheme.onSurfaceVariant
                                        else scheme.onSurfaceVariantSummary
                                    )
                                }
                            } else {
                                // 只认「当前源」的错误；换源后旧源的失败不应挂在新源名下（痛点 15）。
                                // 定义在 Row 之外，状态点与下方红字共用同一份判断。
                                val visibleError = Clock.lastError.takeIf {
                                    it.isNotBlank() && (Clock.lastErrorSourceId == null ||
                                        Clock.lastErrorSourceId == Clock.currentId)
                                }.orEmpty()
                                Row(
                                    modifier = Modifier.clickable { showSyncHistory = true },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // 旧校准不能继续显示为「正常」：超过时效用黄色提示重新同步
                                    val statusColor = when {
                                        visibleError.isNotBlank() -> Color(0xFFE53935)
                                        Clock.calibrationIsStale(nowState) -> Color(0xFFFF9F0A)
                                        Clock.lastSyncAt > 0L -> Color(0xFF34C759)
                                        else -> if (isMaterial) MaterialTheme.colorScheme.outline else scheme.outline
                                    }
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = currentSourceLabel,
                                        style = if (isMaterial) MaterialTheme.typography.bodyMedium
                                        else styles.footnote1,
                                        color = if (isMaterial) MaterialTheme.colorScheme.onSurfaceVariant
                                        else scheme.onSurfaceVariantSummary
                                    )
                                }
                                if (Clock.lastSyncAt > 0L && Clock.calibrationIsStale(nowState)) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.time_calibration_stale),
                                        style = if (isMaterial) MaterialTheme.typography.bodySmall
                                        else styles.footnote2,
                                        color = Color(0xFFFF9F0A)
                                    )
                                } else if (Clock.lastSyncAt <= 0L && Clock.currentId != Sources.SYSTEM.id) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.time_calibration_missing),
                                        style = if (isMaterial) MaterialTheme.typography.bodySmall
                                        else styles.footnote2,
                                        color = if (isMaterial) MaterialTheme.colorScheme.onSurfaceVariant
                                        else scheme.outline
                                    )
                                }
                                if (visibleError.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.time_sync_failed,
                                            Clock.lastFailure?.let { stringResource(it.labelRes) } ?: visibleError
                                        ),
                                        style = if (isMaterial) MaterialTheme.typography.bodySmall
                                        else styles.footnote2,
                                        color = Color(0xFFE53935)
                                    )
                                }
                            }
                        }
            },
            {
                        // 当前倒计时事件：和大时钟同级的主显示，紧挨时钟放在统计信息之上；
                        // 有就显示标题 + 剩余时长；有待开始但没选中就显示数量；都没有给空态引导。
                        val activeEvent = Events.active(nowState)
                        val pending = Events.upcoming(nowState)
                        val cardTitle = activeEvent?.title?.ifBlank { stringResource(R.string.event_default_title) }
                            ?: stringResource(R.string.event_card_empty_title)
                        val cardSummary = when {
                            activeEvent != null -> stringResource(R.string.event_running_label)
                            pending.isNotEmpty() -> stringResource(R.string.event_card_pending_summary, pending.size)
                            else -> stringResource(R.string.event_card_empty_hint)
                        }
                        ArrowPreference(
                            title = cardTitle,
                            summary = cardSummary,
                            startAction = { LeadingIcon(AppIcons.calendarClock) },
                            onClick = onOpenEvents
                        )
            },
            {
                        // Clock 是普通 object，字段变化不会触发 Compose 重组；
                        // 读一下 version（Compose State）保证同步完成后这块会刷新
                        val syncRev = Clock.version
                        // 时差按老版本口径显示：实际生效的总校正量 = 原始偏移 + 补偿 + 手动修正。
                        // 只显示 offsetMs 会比老版本少一个 rtt/2，符号看起来会变，容易误以为校准错了。
                        val offsetText = remember(syncRev) { TimeFmt.signed(Clock.offsetMs + Clock.extraMs) }
                        val rttText = remember(syncRev) { "${Clock.rttMs}ms" }
                        val lastText = remember(syncRev) { TimeFmt.lastSyncText(Clock.lastSyncAt) }
                        Row(
                            Modifier.padding(horizontal = if (isMaterial) 16.dp else 20.dp, vertical = if (isMaterial) 12.dp else 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCell(
                                stringResource(
                                    if (Clock.currentPrecision == com.preciseclock.lh.time.TimePrecision.Second)
                                        R.string.time_stat_offset_uncertainty
                                    else R.string.time_stat_offset
                                ),
                                offsetText,
                                Modifier.weight(1f),
                                isMaterial
                            )
                            StatCell(stringResource(R.string.time_stat_rtt), rttText, Modifier.weight(1f), isMaterial)
                            StatCell(stringResource(R.string.time_stat_last_sync), lastText, Modifier.weight(1f), isMaterial)
                        }
            },
        )

        // 自动同步不在首页展示：时间页这行是手动「立即同步」；开关入口已上移到「时间源」页顶部。
        groupTitle(tActions)
        // 操作行做成一张分段卡：无浮钮时「时间源 / 启动悬浮窗 / 立即同步」三行各占一段，
        // 段间 2dp 细缝就是两道分隔线；有浮钮时少一行，只剩一道缝。
        val actionRows = buildList<@Composable () -> Unit> {
            add {
                ArrowPreference(
                    title = stringResource(R.string.group_time_source),
                    summary = stringResource(R.string.time_source_summary, currentSourceLabel),
                    startAction = { LeadingIcon(AppIcons.waiting) },
                    onClick = onOpenSources
                )
            }
            if (fabOff) {
                add {
                    ArrowPreference(
                        title = stringResource(
                            if (overlayRunning) R.string.home_launch_running
                            else R.string.home_launch_title
                        ),
                        summary = if (prefs.overlayWindow && !overlayPermitted) {
                            stringResource(R.string.home_launch_perm)
                        } else {
                            stringResource(R.string.home_launch_hint)
                        },
                        startAction = {
                            LeadingIcon(if (overlayRunning) AppIcons.stop else AppIcons.play)
                        },
                        onClick = {
                            // 与首页浮钮共用同一份开关逻辑
                            toggleOverlayFromApp(
                                ctx = ctx,
                                prefs = prefs,
                                overlayPermitted = overlayPermitted,
                                onRequestOverlay = onRequestOverlay,
                            )
                        }
                    )
                }
            }
            add {
                ArrowPreference(
                    title = stringResource(R.string.time_sync_title),
                    summary = message.ifBlank {
                        if (syncing) stringResource(R.string.time_syncing_simple)
                        else stringResource(R.string.time_sync_idle)
                    },
                    // 同步中把图标换成转圈：文字变色太不明显，一眼看不出在干活
                    startAction = {
                        if (syncing) {
                            if (isMaterial) {
                                androidx.compose.material3.CircularProgressIndicator(progress = Float.NaN)
                            } else {
                                CircularProgressIndicator(size = 22.dp)
                            }
                        } else {
                            LeadingIcon(AppIcons.refresh)
                        }
                    },
                    onClick = doSync
                )
            }
            if (overlayRunning && !batteryOk) {
                add {
                    ArrowPreference(
                        title = stringResource(R.string.about_battery_title),
                        summary = stringResource(R.string.home_battery_hint),
                        startAction = { LeadingIcon(AppIcons.brightness) },
                        onClick = {
                            val direct = runCatching {
                                permLauncher.launch(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                        .setData("package:${ctx.packageName}".toUri())
                                )
                            }.isSuccess
                            if (!direct) runCatching {
                                permLauncher.launch(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                )
                            }
                        }
                    )
                }
            }
        }
        groupCardRows(*actionRows.toTypedArray())
    }

    SyncHistoryDialog(
        show = showSyncHistory,
        entries = Clock.recentSyncHistory,
        onDismiss = { showSyncHistory = false }
    )
}

@Composable
private fun syncQualityLabel(quality: SyncQuality): String = stringResource(
    when (quality) {
        SyncQuality.Unknown -> R.string.sync_quality_unknown
        SyncQuality.Stable -> R.string.sync_quality_stable
        SyncQuality.Fair -> R.string.sync_quality_fair
        SyncQuality.Unstable -> R.string.sync_quality_unstable
        SyncQuality.FewSamples -> R.string.sync_quality_few_samples
    }
)

@Composable
private fun SyncHistoryDialog(
    show: Boolean,
    entries: List<SyncHistoryEntry>,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    AppDialog(
        show = show,
        title = stringResource(R.string.sync_history_title),
        summary = stringResource(R.string.sync_quality_explainer),
        onDismissRequest = onDismiss
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.sync_history_empty),
                    style = appTextStyles().body2,
                    color = appColors().onSurfaceVariantSummary
                )
            } else {
                entries.forEachIndexed { index, entry ->
                    SyncHistoryRow(entry, dateFormat, index)
                }
            }
        }
    }
}

@Composable
private fun SyncHistoryRow(entry: SyncHistoryEntry, dateFormat: SimpleDateFormat, index: Int) {
    val styles = appTextStyles()
    val colors = appColors()
    val ctx = LocalContext.current
    val sourceLabel = if (entry.sourceId.startsWith("custom_")) {
        entry.sourceLabel
    } else {
        Sources.byId(entry.sourceId).labelText(ctx)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(
            text = "${dateFormat.format(Date(entry.at))} · $sourceLabel",
            style = styles.body2,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        val detail = if (entry.success) {
            stringResource(
                R.string.sync_history_success_detail,
                TimeFmt.signed(entry.offsetMs), entry.rttMs, syncQualityLabel(entry.quality),
                entry.offsetRangeMs, entry.sampleCount
            )
        } else {
            stringResource(
                R.string.sync_history_failure_detail,
                entry.failure?.let { stringResource(it.labelRes) }
                    ?: stringResource(R.string.sync_fail_unknown)
            )
        }
        Text(
            text = detail,
            style = styles.footnote2,
            color = if (entry.success) colors.onSurfaceVariantSummary else colors.error
        )
    }
    if (index < 19) {
        androidx.compose.material3.HorizontalDivider(color = colors.outline.copy(alpha = 0.25f))
    }
}


@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier, material: Boolean) {
    if (material) {
        val scheme = MaterialTheme.colorScheme
        Column(modifier) {
            Text(text = value, style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(text = label, style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant)
        }
    } else {
        val scheme = appColors()
        val styles = appTextStyles()
        Column(modifier) {
            Text(text = value, style = styles.title3, color = scheme.onSurface, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(text = label, style = styles.footnote2, color = scheme.onSurfaceVariantSummary)
        }
    }
}
