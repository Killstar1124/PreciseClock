package com.preciseclock.lh.ui

// 事件倒计时（二级页）：
//   · 待开始 / 已结束两段切换；每条显示日期块、标题、目标时刻、剩余时长；
//   · 「设为倒计时」把这条设为当前展示的倒计时，悬浮窗 / 超级岛随之显示剩余时长；
//   · 支持一次性 / 每天 / 每周重复；到点可发通知提醒；
//   · 新增 / 编辑走常驻 OverlayDialog，标题输入 + 系统日期 / 时间选择器。

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import android.os.Build
import com.preciseclock.lh.R
import com.preciseclock.lh.data.ClockEvent
import com.preciseclock.lh.data.Events
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.time.ReminderAlarms
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.ui.MButton as Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import com.preciseclock.lh.ui.MCardRaw as Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import com.preciseclock.lh.ui.MTextField as TextField
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun EventPage(
    focusEventId: String? = null,
    onFocusConsumed: () -> Unit = {},
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val prefs = Prefs.get(ctx)
    val scheme = appColors()
    val styles = appTextStyles()

    // 高亮只在本次进入事件页生效：把通知带来的 focusEventId 记到本地，
    // 之后即便上游清掉 focusedEventId，本次高亮仍稳定；下次手动进来（focus 为 null）不再高亮。
    var highlightId by remember { mutableStateOf(focusEventId) }
    LaunchedEffect(focusEventId) {
        if (!focusEventId.isNullOrBlank()) {
            highlightId = focusEventId
            onFocusConsumed() // 已存到本地高亮，通知上游清掉一次性 focus，避免下次进来仍高亮
        }
    }

    var rev by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) } // 0 待开始 / 1 已结束
    var now by remember { mutableLongStateOf(Clock.now) }
    var dialogOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ClockEvent?>(null) }
    // 删除是永久操作、没有撤销，先确认一次再删
    var pendingDelete by remember { mutableStateOf<ClockEvent?>(null) }

    // 倒计时按秒刷新；和时间页一样只在文本变化时驱动重组。
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            now = Clock.now
        }
    }

    val upcoming = Events.upcoming(now)
    val ended = Events.ended(now)

    // 通知/岛点进来的事件：只在 focusEventId 变化时切一次到对应分段。
    // 不能把 upcoming/ended/tab 放进依赖——它们每秒/每次切换都会变，会把用户手动切到的 tab 弹回去。
    var lastFocusHandled by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(focusEventId) {
        val id = focusEventId ?: return@LaunchedEffect
        if (lastFocusHandled == id) return@LaunchedEffect
        lastFocusHandled = id
        // 此刻的事件列表按当前 now 判定一次即可。
        val nowMs = Clock.now
        if (Events.upcoming(nowMs).any { it.id == id }) tab = 0
        else if (Events.ended(nowMs).any { it.id == id }) tab = 1
    }

    // 提醒开着但系统还在限制：精确闹钟被拒 / 电池优化未豁免时给一条可点的横幅，
    // 否则用户只会看到「提醒迟了」却查不出原因。
    var permTick by remember { mutableIntStateOf(0) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { permTick++ }
    val exactOk = remember(rev, permTick) { ReminderAlarms.canScheduleExact(ctx) }
    val batteryOk = remember(rev, permTick) { ReminderAlarms.batteryUnrestricted(ctx) }
    // 13+ 通知权限被拒后，闹钟照常触发但通知根本不显示：这是最容易被误认为"提醒坏了"的一种
    val notifyOk = remember(rev, permTick) { ReminderAlarms.canNotify(ctx) }

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.event_remind_title),
                summary = stringResource(R.string.event_remind_summary),
                checked = prefs.eventRemind,
                startAction = { LeadingIcon(AppIcons.alarm) },
                onCheckedChange = {
                    prefs.eventRemind = it
                    // 开关一变就重排/取消闹钟，否则关掉后已排的那颗还会照常响
                    if (it) ReminderAlarms.reschedule(ctx) else ReminderAlarms.cancel(ctx)
                }
            )
        }

        // 提醒开着但系统还在限制：精确闹钟被拒 / 电池优化未豁免时给一条可点的横幅，
        // 否则用户只会看到「提醒迟了」却查不出原因。
        item {
            if (prefs.eventRemind && (!notifyOk || !exactOk || !batteryOk)) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = stringResource(R.string.event_permission_title),
                            style = styles.title3,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface
                        )
                        if (!notifyOk) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.event_permission_notify),
                                style = styles.footnote2,
                                color = scheme.onSurfaceVariantSummary
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    runCatching {
                                        permLauncher.launch(
                                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(stringResource(R.string.event_permission_notify_short)) }
                        }
                        if (!exactOk) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.event_permission_alarm),
                                style = styles.footnote2,
                                color = scheme.onSurfaceVariantSummary
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        val ok = runCatching {
                                            permLauncher.launch(
                                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                                    .setData(Uri.fromParts("package", ctx.packageName, null))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }.isSuccess
                                        if (!ok) runCatching {
                                            permLauncher.launch(
                                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                                    .setData(Uri.fromParts("package", ctx.packageName, null))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(stringResource(R.string.event_permission_alarm_short)) }
                        }
                        if (!batteryOk) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.event_permission_battery),
                                style = styles.footnote2,
                                color = scheme.onSurfaceVariantSummary
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    runCatching {
                                        permLauncher.launch(
                                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(stringResource(R.string.event_permission_battery_short)) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.event_permission_hint),
                            style = styles.footnote2,
                            color = scheme.onSurfaceVariantSummary.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }

        groupCard {
            SegmentedSwitcher(
                tabs = listOf(
                    stringResource(R.string.event_tab_upcoming, upcoming.size) to (tab == 0),
                    stringResource(R.string.event_tab_ended, ended.size) to (tab == 1)
                ),
                onSelect = { tab = it }
            )
        }

        item {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    fadeIn(animationSpec = tween(200)) togetherWith
                        fadeOut(animationSpec = tween(200))
                },
                label = "eventList"
            ) { currentTab ->
                val currentList = if (currentTab == 0) upcoming else ended
                Column(Modifier.fillMaxWidth()) {
                    if (currentTab == 1 && ended.isNotEmpty()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(onClick = { Events.clearEnded(ctx, now); rev++ }) {
                                    Text(
                                        text = stringResource(R.string.event_clear_ended),
                                        style = styles.footnote1,
                                        color = scheme.primary
                                    )
                                }
                            }
                        }
                    }
                    if (currentList.isEmpty()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp)
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(
                                        if (currentTab == 0) R.string.event_empty_upcoming
                                        else R.string.event_empty_ended
                                    ),
                                    style = styles.title3,
                                    color = scheme.onSurface
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.event_empty_hint),
                                    style = styles.footnote2,
                                    color = scheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    } else {
                        currentList.forEach { event ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (event.id == highlightId) {
                                            Modifier.background(
                                                scheme.primary.copy(alpha = 0.12f),
                                                RoundedCornerShape(16.dp)
                                            )
                                        } else Modifier
                                    )
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp)
                            ) {
                                EventCard(
                                    event = event,
                                    now = now,
                                    onActivate = {
                                        Events.activate(ctx, event.id)
                                        com.preciseclock.lh.overlay.IslandService.refreshEvent(ctx)
                                        rev++
                                    },
                                    onDeactivate = {
                                        Events.deactivate(ctx, event.id)
                                        com.preciseclock.lh.overlay.IslandService.refreshEvent(ctx)
                                        rev++
                                    },
                                    onEdit = { editing = event; dialogOpen = true },
                                    onDelete = { pendingDelete = event }
                                )
                            }
                        }
                    }
                }
            }
        }

        groupCard {
            ArrowPreference(
                title = stringResource(R.string.event_add_title),
                summary = stringResource(R.string.event_add_summary),
                startAction = { LeadingIcon(AppIcons.calendarClock) },
                onClick = { editing = null; dialogOpen = true }
            )
        }
    }

    EventEditDialog(
        show = dialogOpen,
        initial = editing,
        onDismiss = { dialogOpen = false; editing = null },
        onSave = { title, target, repeat, lead ->
            val current = editing
            if (current == null) Events.add(ctx, title, target, repeat, lead)
            else Events.update(ctx, current.id, title, target, repeat, lead)
            com.preciseclock.lh.overlay.IslandService.refreshEvent(ctx)
            rev++
            dialogOpen = false
            editing = null
        }
    )

    // 删除确认：常驻组合树、由状态驱动进出场，和其他弹窗一致
    AppDialog(
        show = pendingDelete != null,
        title = stringResource(R.string.event_delete_title),
        onDismissRequest = { pendingDelete = null }
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(
                    R.string.event_delete_message,
                    pendingDelete?.title?.ifBlank { stringResource(R.string.event_default_title) }.orEmpty()
                ),
                style = styles.footnote1,
                color = scheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { pendingDelete = null }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        pendingDelete?.let {
                            Events.remove(ctx, it.id)
                            com.preciseclock.lh.overlay.IslandService.refreshEvent(ctx)
                            rev++
                        }
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.common_delete)) }
            }
        }
    }
}

/**
 * 待开始 / 已结束连体分段：一整条浅灰胶囊轨道，蓝色浮起指示器在两段间平滑滑动，
 * 指示器四周内缩 3dp；未选中文字用次级灰，选中白字。
 */
@Composable
private fun SegmentedSwitcher(
    tabs: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit
) {
    val scheme = appColors()
    val styles = appTextStyles()
    val density = LocalDensity.current
    var rowWidthPx by remember { mutableIntStateOf(0) }
    val segCount = tabs.size
    val segWidthPx = if (rowWidthPx > 0) rowWidthPx / segCount else 0
    val segWidthDp = with(density) { segWidthPx.toDp() }
    val trackHeight = 40.dp
    val insetDp = 3.dp
    val insetPx = with(density) { insetDp.roundToPx() }
    val selectedIndex = tabs.indexOfFirst { it.second }.coerceAtLeast(0)
    val offsetDp by animateDpAsState(
        targetValue = with(density) { (selectedIndex * segWidthPx).toDp() },
        animationSpec = tween(220),
        label = "segOffset"
    )

    Box(
        Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .onGloballyPositioned { rowWidthPx = it.size.width }
    ) {
        // 连体浅灰轨道（整条一条胶囊，段间不留缝）
        Box(
            Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(trackHeight / 2))
                .background(scheme.onSurfaceVariantSummary.copy(alpha = 0.08f))
        )
        // 浮起的选中指示器，四周内缩 3dp
        Box(
            Modifier
                .offset { IntOffset(offsetDp.roundToPx() + insetPx, insetPx) }
                .width(segWidthDp - insetDp * 2)
                .height(trackHeight - insetDp * 2)
                .clip(RoundedCornerShape((trackHeight - insetDp * 2) / 2))
                .background(scheme.primary)
        )
        Row(Modifier.fillMaxWidth().height(trackHeight)) {
            tabs.forEachIndexed { i, (text, selected) ->
                val fg by animateColorAsState(
                    targetValue = if (selected) Color.White else scheme.onSurfaceVariantSummary,
                    animationSpec = tween(220),
                    label = "segFg"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(trackHeight)
                        .clip(RoundedCornerShape(trackHeight / 2))
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text,
                        style = if (selected) styles.subtitle else styles.body2,
                        color = fg
                    )
                }
            }
        }
    }
}

@Composable
private fun EventCard(
    event: ClockEvent,
    now: Long,
    onActivate: () -> Unit,
    onDeactivate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val scheme = appColors()
    val styles = appTextStyles()
    val cal = remember(event.targetMillis) {
        Calendar.getInstance().apply { timeInMillis = event.targetMillis }
    }
    val dateFmt = remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", eventLocale())
    }
    val ended = event.targetMillis <= now
    val repeatLabel = when (event.repeat) {
        Events.REPEAT_DAILY -> stringResource(R.string.event_repeat_daily)
        Events.REPEAT_WEEKDAY -> stringResource(R.string.event_repeat_weekday)
        Events.REPEAT_WEEKLY -> stringResource(R.string.event_repeat_weekly)
        Events.REPEAT_MONTHLY -> stringResource(R.string.event_repeat_monthly)
        else -> ""
    }
    val leadLabel = if (event.leadMinutes > 0) {
        stringResource(R.string.event_lead_minutes, event.leadMinutes)
    } else ""

    // 月份名交给 DateFormatSymbols：中文的 shortMonths 本身就是「12月」，英文是「Dec」，
    // 这样中英各按本语言习惯出形态，不用在资源里拼「%d月」再靠另一套资源覆盖。
    val monthIdx = cal.get(Calendar.MONTH)
    val monthText = java.text.DateFormatSymbols(eventLocale()).shortMonths
        .getOrNull(monthIdx)
        ?.takeIf { it.isNotBlank() }
        ?: (monthIdx + 1).toString()

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 左侧日期块：月在上、日在下
            Box(
                Modifier
                    .width(52.dp)
                    .background(
                        scheme.onSurfaceVariantSummary.copy(alpha = 0.08f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = monthText,
                        style = styles.footnote2,
                        color = scheme.onSurfaceVariantSummary
                    )
                    Text(
                        text = "${cal.get(Calendar.DAY_OF_MONTH)}",
                        style = styles.title3,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = event.title.ifBlank { stringResource(R.string.event_default_title) },
                        style = styles.title3,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (event.active && !ended) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .background(
                                    scheme.primary.copy(alpha = 0.12f),
                                    RoundedCornerShape(50)
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.event_active_badge),
                                style = styles.footnote2,
                                color = scheme.primary
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(dateFmt.format(event.targetMillis))
                        if (repeatLabel.isNotBlank()) append(" · ").append(repeatLabel)
                        if (leadLabel.isNotBlank()) append(" · ").append(leadLabel)
                    },
                    style = styles.footnote2,
                    color = scheme.onSurfaceVariantSummary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (ended) stringResource(R.string.event_ended_label)
                    else Events.countdownText(event.targetMillis, now),
                    style = styles.title3,
                    color = if (ended) scheme.onSurfaceVariantSummary else scheme.primary
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = if (event.active) onDeactivate else onActivate,
                // 已结束的条目不该再被「设为倒计时」：点了会把 active 写脏，界面却什么都不变
                enabled = !ended,
                colors = if (event.active) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = when {
                        ended -> stringResource(R.string.event_ended_label)
                        event.active -> stringResource(R.string.event_cancel_countdown)
                        else -> stringResource(R.string.event_set_countdown)
                    }
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = AppIcons.edit,
                    contentDescription = stringResource(R.string.common_edit),
                    modifier = Modifier.size(20.dp),
                    tint = scheme.onSurface
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = AppIcons.x,
                    contentDescription = stringResource(R.string.common_delete),
                    modifier = Modifier.size(20.dp),
                    tint = scheme.error
                )
            }
        }
    }
}

/** 新增 / 编辑事件弹窗：标题 + 日期时间滚轮 + 重复周期。 */
@Composable
private fun EventEditDialog(
    show: Boolean,
    initial: ClockEvent?,
    onDismiss: () -> Unit,
    onSave: (title: String, targetMillis: Long, repeat: String, leadMinutes: Int) -> Unit
) {
    val scheme = appColors()
    val state = rememberTextFieldState(initial?.title ?: "")
    val ctx = LocalContext.current
    val res = LocalResources.current
    // key 必须跟 initial 走：这个弹窗常驻组合树，进页面时 initial 还是 null，
    // 无 key 的 remember 会把 baseCal 冻在「进页面那一刻」，之后再编辑远期事件，
    // 年份滚轮的 range 仍然只有 今年-1..今年+10，值越界被钳掉。
    val baseCal = remember(initial) {
        Calendar.getInstance().apply {
            timeInMillis = initial?.targetMillis ?: (Clock.now + 3_600_000L)
        }
    }
    // 年月日时分必须用 Compose state 持有：NumberPicker 拨动回调写入后要触发重组，
    // 否则父级读回的仍是旧值，滚轮会停在原位、看起来选不动。
    var year by remember { mutableIntStateOf(baseCal.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(baseCal.get(Calendar.MONTH) + 1) }
    var day by remember { mutableIntStateOf(baseCal.get(Calendar.DAY_OF_MONTH)) }
    var hour by remember { mutableIntStateOf(baseCal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(baseCal.get(Calendar.MINUTE)) }
    var second by remember { mutableIntStateOf(baseCal.get(Calendar.SECOND)) }
    var repeat by remember { mutableStateOf(initial?.repeat ?: Events.REPEAT_NONE) }
    var lead by remember { mutableIntStateOf(initial?.leadMinutes ?: 0) }

    val yearNow = remember { Calendar.getInstance().get(Calendar.YEAR) }
    // 编辑远期已存事件（如导入的几年后事件）时，初始年份必须落在范围内，
    // 否则滚轮会把越界值钳到边界，保存年份被悄悄改掉。
    val initialYear = baseCal.get(Calendar.YEAR)
    val yearRange = minOf(initialYear, yearNow - 1)..maxOf(initialYear, yearNow + 10)

    val repeatKeys = listOf(
        Events.REPEAT_NONE, Events.REPEAT_DAILY, Events.REPEAT_WEEKDAY,
        Events.REPEAT_WEEKLY, Events.REPEAT_MONTHLY
    )
    val repeatLabels = listOf(
        stringResource(R.string.event_repeat_none),
        stringResource(R.string.event_repeat_daily),
        stringResource(R.string.event_repeat_weekday),
        stringResource(R.string.event_repeat_weekly),
        stringResource(R.string.event_repeat_monthly)
    )
    val leadValues = listOf(0, 10, 30, 60)
    val leadLabels = listOf(
        stringResource(R.string.event_lead_none),
        stringResource(R.string.event_lead_minutes, 10),
        stringResource(R.string.event_lead_minutes, 30),
        stringResource(R.string.event_lead_minutes, 60)
    )
    // 当前提前量不在四个预设里 → 说明是自定义值，自定义按钮要处于选中态并显示具体分钟数
    val customLead = lead !in leadValues
    var showLeadCustom by remember { mutableStateOf(false) }

    // 重新打开时按本次条目重置标题、周期与时刻。
    LaunchedEffect(show) {
        if (show) {
            state.edit { replace(0, length, initial?.title ?: "") }
            val src = Calendar.getInstance().apply {
                timeInMillis = initial?.targetMillis ?: (Clock.now + 3_600_000L)
            }
            year = src.get(Calendar.YEAR)
            month = src.get(Calendar.MONTH) + 1
            day = src.get(Calendar.DAY_OF_MONTH)
            hour = src.get(Calendar.HOUR_OF_DAY)
            minute = src.get(Calendar.MINUTE)
            second = src.get(Calendar.SECOND)
            repeat = initial?.repeat ?: Events.REPEAT_NONE
            lead = initial?.leadMinutes ?: 0
        }
    }

    fun clampDay() {
        val max = maxDayOfMonth(year, month)
        if (day > max) day = max
    }

    AppDialog(
        show = show,
        title = stringResource(
            if (initial == null) R.string.event_dialog_title_new else R.string.event_dialog_title_edit
        ),
        onDismissRequest = onDismiss
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
        ) {
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(Modifier.fillMaxWidth()) {
                    TextField(
                        state = state,
                        label = stringResource(R.string.event_title_label),
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.event_date_label),
                        style = androidx.compose.ui.text.TextStyle(
                            color = scheme.onSurfaceVariantSummary
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WheelColumn(
                            value = year,
                            range = yearRange,
                            label = { it.toString() },
                            onValueChange = { year = it; clampDay() },
                            modifier = Modifier.weight(1f)
                        )
                        WheelColumn(
                            value = month,
                            range = 1..12,
                            label = { twoDigits(it) },
                            onValueChange = { month = it; clampDay() },
                            modifier = Modifier.weight(1f)
                        )
                        WheelColumn(
                            value = day,
                            range = 1..maxDayOfMonth(year, month),
                            label = { twoDigits(it) },
                            onValueChange = { day = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.event_time_label),
                        style = androidx.compose.ui.text.TextStyle(
                            color = scheme.onSurfaceVariantSummary
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WheelColumn(
                            value = hour,
                            range = 0..23,
                            label = { twoDigits(it) },
                            wrapAround = true,
                            onValueChange = { hour = it },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        WheelColumn(
                            value = minute,
                            range = 0..59,
                            label = { twoDigits(it) },
                            wrapAround = true,
                            onValueChange = { minute = it },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        WheelColumn(
                            value = second,
                            range = 0..59,
                            label = { twoDigits(it) },
                            wrapAround = true,
                            onValueChange = { second = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.event_repeat_label),
                        style = androidx.compose.ui.text.TextStyle(
                            color = scheme.onSurfaceVariantSummary
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    // 五个周期挤一行会折字，按 3 + 2 分两行
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeatKeys.take(3).forEachIndexed { i, key ->
                            Button(
                                onClick = { repeat = key },
                                colors = if (repeat == key) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(repeatLabels[i])
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeatKeys.drop(3).forEachIndexed { i, key ->
                            Button(
                                onClick = { repeat = key },
                                colors = if (repeat == key) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(repeatLabels[i + 3])
                            }
                        }
                        // 第二行只有两项，补一个等宽占位让两行左右对齐
                        Spacer(Modifier.weight(1f))
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.event_lead_label),
                        style = androidx.compose.ui.text.TextStyle(
                            color = scheme.onSurfaceVariantSummary
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        leadValues.forEachIndexed { i, value ->
                            Button(
                                onClick = { lead = value; showLeadCustom = false },
                                colors = if (lead == value) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(leadLabels[i])
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // 预设只有 4 档，实际场景常要「提前 5 分钟」这种；展开一个滚轮就能任意调。
                    // 按钮本身显示当前分钟数，收起后也一眼看得到设了多少。
                    Button(
                        onClick = {
                            // 首次展开时若当前值是「准时」(0)，先落成 5 分钟，
                            // 避免滚轮显示值和实际保存值对不上
                            if (!showLeadCustom && lead !in 1..720) lead = 5
                            showLeadCustom = !showLeadCustom
                        },
                        colors = if (customLead) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (customLead) stringResource(R.string.event_lead_minutes, lead)
                            else stringResource(R.string.event_lead_custom)
                        )
                    }
                    if (showLeadCustom) {
                        Spacer(Modifier.height(6.dp))
                        WheelColumn(
                            value = lead.coerceIn(1, 720),
                            range = 1..720,
                            // 用 LocalResources 而不是 ctx.getString：配置（语言）变了会跟着刷新，
                            // 直接读 Context 拿到的是旧配置下的字符串
                            label = { res.getString(R.string.event_lead_minutes, it) },
                            wrapAround = false,
                            onValueChange = { lead = it },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.event_lead_custom_hint),
                            style = androidx.compose.ui.text.TextStyle(
                                color = scheme.onSurfaceVariantSummary
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        val saved = Calendar.getInstance().apply {
                            set(year, month - 1, day, hour, minute, second)
                            // 滚轮只到秒：不清毫秒就会带着「进页面那一刻」的亚秒值落库，
                            // 闹钟与倒计时差值都多出一截，到点时刻对不上界面显示的值
                            set(Calendar.MILLISECOND, 0)
                        }
                        val target = saved.timeInMillis
                        // 一次性事件选到过去时刻：不静默落进「已结束」区，拦住并提示重选；
                        // 重复事件交给 normalizeOnLoad 顺延到下一周期，这里不拦。
                        if (target <= Clock.now && repeat == Events.REPEAT_NONE) {
                            toast(ctx, res.getString(R.string.event_past_target))
                            return@Button
                        }
                        onSave(state.text.toString(), target, repeat, lead)
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.common_save))
                }
            }
        }
    }
}

/** 单列 miuix 滚轮选择器，年月日时分复用；3 行可见、紧凑行高。 */
@Composable
private fun WheelColumn(
    value: Int,
    range: IntRange,
    label: (Int) -> String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    wrapAround: Boolean = false
) {
    val styles = appTextStyles()
    NumberPicker(
        value = value,
        onValueChange = onValueChange,
        range = range,
        label = label,
        wrapAround = wrapAround,
        visibleItemCount = 3,
        itemHeight = 40.dp,
        textStyle = styles.title3,
        modifier = modifier
    )
}

private fun twoDigits(v: Int): String = "%02d".format(v)

/** 跟随应用内所选语言的 Locale；未显式选择时回落系统默认。 */
private fun eventLocale(): Locale =
    com.preciseclock.lh.LocaleHelper.appLocale ?: Locale.getDefault()

/** 某年某月的最大天数；month 取值 1..12。 */
private fun maxDayOfMonth(year: Int, month: Int): Int {
    val c = Calendar.getInstance()
    c.set(year, month - 1, 1)
    return c.getActualMaximum(Calendar.DAY_OF_MONTH)
}
