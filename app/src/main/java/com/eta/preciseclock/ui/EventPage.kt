package com.eta.preciseclock.ui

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.ClockEvent
import com.eta.preciseclock.data.Events
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.time.Clock
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun EventPage(
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val prefs = Prefs.get(ctx)
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles

    var rev by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) } // 0 待开始 / 1 已结束
    var now by remember { mutableLongStateOf(Clock.now) }
    var dialogOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ClockEvent?>(null) }

    // 倒计时按秒刷新；和时间页一样只在文本变化时驱动重组。
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            now = Clock.now
        }
    }

    val upcoming = Events.upcoming(now)
    val ended = Events.ended(now)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.event_remind_title),
                summary = stringResource(R.string.event_remind_summary),
                checked = prefs.eventRemind,
                startAction = { LeadingIcon(AppIcons.alarm) },
                onCheckedChange = { prefs.eventRemind = it }
            )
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
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp)
                            ) {
                                EventCard(
                                    event = event,
                                    now = now,
                                    onActivate = { Events.activate(ctx, event.id); rev++ },
                                    onDeactivate = { Events.deactivate(ctx, event.id); rev++ },
                                    onEdit = { editing = event; dialogOpen = true },
                                    onDelete = { Events.remove(ctx, event.id); rev++ }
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
        onSave = { title, target, repeat ->
            val current = editing
            if (current == null) Events.add(ctx, title, target, repeat)
            else Events.update(ctx, current.id, title, target, repeat)
            rev++
            dialogOpen = false
            editing = null
        }
    )
}

/**
 * 待开始 / 已结束连体分段切换：浅灰胶囊轨道，蓝色指示器在两段间平滑滑动，
 * 尺寸对齐 miuix GlassSegmentedTabRow：轨道 40dp、间隔 8dp、指示器内缩 3dp。
 */
@Composable
private fun SegmentedSwitcher(
    tabs: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit
) {
    val scheme = MiuixTheme.colorScheme
    val density = LocalDensity.current
    var rowWidthPx by remember { mutableIntStateOf(0) }
    val gapDp = 8.dp
    val gapPx = with(density) { gapDp.roundToPx() }
    val segWidthPx = if (rowWidthPx > 0) (rowWidthPx - gapPx * (tabs.size - 1)) / tabs.size else 0
    val segWidthDp = with(density) { segWidthPx.toDp() }
    val trackHeight = 40.dp
    val trackPadding = 3.dp
    val selectedIndex = tabs.indexOfFirst { it.second }.coerceAtLeast(0)
    val offsetDp by animateDpAsState(
        targetValue = with(density) { (selectedIndex * (segWidthPx + gapPx)).toDp() },
        animationSpec = tween(220),
        label = "segOffset"
    )

    Box(
        Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .onGloballyPositioned { rowWidthPx = it.size.width }
    ) {
        // 底层浅灰胶囊轨道
        Box(
            Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(trackHeight / 2))
                .background(scheme.onSurfaceVariantSummary.copy(alpha = 0.08f))
        )
        // 滑动指示器（上下内缩 3dp）
        Box(
            Modifier
                .offset(x = offsetDp, y = trackPadding)
                .width(segWidthDp)
                .height(trackHeight - trackPadding * 2)
                .clip(RoundedCornerShape((trackHeight - trackPadding * 2) / 2))
                .background(scheme.primary)
        )
        Row(
            Modifier.fillMaxWidth().height(trackHeight),
            horizontalArrangement = Arrangement.spacedBy(gapDp)
        ) {
            tabs.forEachIndexed { i, (text, selected) ->
                val fg by animateColorAsState(
                    targetValue = if (selected) Color.White else scheme.onSurface,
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
                        style = if (selected) MiuixTheme.textStyles.subtitle else MiuixTheme.textStyles.body2,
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
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val cal = remember(event.targetMillis) {
        Calendar.getInstance().apply { timeInMillis = event.targetMillis }
    }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    val ended = event.targetMillis <= now
    val repeatLabel = when (event.repeat) {
        Events.REPEAT_DAILY -> stringResource(R.string.event_repeat_daily)
        Events.REPEAT_WEEKLY -> stringResource(R.string.event_repeat_weekly)
        else -> ""
    }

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
                        text = "${cal.get(Calendar.MONTH) + 1}月",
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
    onSave: (title: String, targetMillis: Long, repeat: String) -> Unit
) {
    val state = rememberTextFieldState(initial?.title ?: "")
    val baseCal = remember {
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

    val yearNow = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val yearRange = yearNow - 1..yearNow + 10

    val repeatKeys = listOf(Events.REPEAT_NONE, Events.REPEAT_DAILY, Events.REPEAT_WEEKLY)
    val repeatLabels = listOf(
        stringResource(R.string.event_repeat_none),
        stringResource(R.string.event_repeat_daily),
        stringResource(R.string.event_repeat_weekly)
    )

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
        }
    }

    fun clampDay() {
        val max = maxDayOfMonth(year, month)
        if (day > max) day = max
    }

    OverlayDialog(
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
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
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
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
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
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeatKeys.forEachIndexed { i, key ->
                            Button(
                                onClick = { repeat = key },
                                colors = if (repeat == key) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(repeatLabels[i])
                            }
                        }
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
                        }
                        onSave(state.text.toString(), saved.timeInMillis, repeat)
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
    wrapAround: Boolean = false,
    modifier: Modifier = Modifier
) {
    NumberPicker(
        value = value,
        onValueChange = onValueChange,
        range = range,
        label = label,
        wrapAround = wrapAround,
        visibleItemCount = 3,
        itemHeight = 40.dp,
        textStyle = MiuixTheme.textStyles.title3,
        modifier = modifier
    )
}

private fun twoDigits(v: Int): String = "%02d".format(v)

/** 某年某月的最大天数；month 取值 1..12。 */
private fun maxDayOfMonth(year: Int, month: Int): Int {
    val c = Calendar.getInstance()
    c.set(year, month - 1, 1)
    return c.getActualMaximum(Calendar.DAY_OF_MONTH)
}
