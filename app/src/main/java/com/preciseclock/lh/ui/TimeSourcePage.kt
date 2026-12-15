package com.preciseclock.lh.ui

// 时间源管理（二级页）：
//   · 所有时间源同一张表，长按整行拖动排序；列表用的是页面级的 LazyColumn，
//     所以拖到屏幕边缘时会自动滚动，源多到一屏放不下也能一路拖到底；
//   · 「系统」是基准源，钉在第一位，不可拖动、不可移除；
//   · 右上角「编辑 / 完成」切换删除模式，编辑态每行出现删除按钮；
//   · 顺序与删除都写进 Sources 的 source_order，其它页面读的是同一份数据。

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.time.Clock
import com.preciseclock.lh.time.Sources
import com.preciseclock.lh.time.labelText
import com.preciseclock.lh.time.precision
import com.preciseclock.lh.time.TimePrecision
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.preciseclock.lh.ui.MBasicComponent as BasicComponent
import com.preciseclock.lh.ui.MCardRaw as Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassIconButton
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 顶栏右侧动作的载体。
 *
 * 页面内容在 Scaffold 的 content 里，顶栏在 Scaffold 的 topBar 里，两者不是同一层
 * composition，所以不能靠 CompositionLocal 传 lambda（provider 写在内容里顶栏读不到）。
 * 这里传一个可变容器：页面往里写，外壳顶栏读它的 content。
 */
internal class TopBarActionsHolder {
    var content: (@Composable RowScope.() -> Unit)? by mutableStateOf(null)
}

internal val LocalTopBarActions = compositionLocalOf<TopBarActionsHolder?> { null }

@Composable
fun TimeSourcePage(
    prefs: Prefs,
    onAddCustom: () -> Unit,
    onOpenSync: () -> Unit,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    // 订阅 Clock.version：每次同步后刷新各时间源健康度状态。
    Clock.version
    val scheme = appColors()
    var rev by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf(false) }

    val allSources = remember(rev) { Sources.visible(ctx) }
    val hiddenSources = remember(rev) { Sources.hidden(ctx) }

    val holder = LocalTopBarActions.current
    SideEffect {
        holder?.content = {
            // 与左侧返回箭头完全同款：Miuix 的 GlassIconButton（圆形玻璃底 + 边缘高光）
            GlassIconButton(
                onClick = { editing = !editing },
                modifier = Modifier.padding(end = 12.dp)
            ) {
                Icon(
                    imageVector = if (editing) AppIcons.check else AppIcons.edit,
                    contentDescription = if (editing) stringResource(R.string.common_done) else stringResource(R.string.common_edit),
                    modifier = Modifier.size(22.dp),
                    tint = if (editing) scheme.primary else scheme.onSurface
                )
            }
        }
    }

    val listState = rememberLazyListState()
    // 页面级拖拽：key 就是源的 id，所以中间夹着标题/卡片这些非源条目也不会算错位置。
    // 拖到边缘自动滚动由这个 state 自己处理（它持有 LazyListState 和滚动器）。
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val dragged = from.key as? String
        val target = to.key as? String
        if (dragged != null && target != null) {
            if (Sources.moveIdTo(ctx, dragged, target)) rev++
        }
    }

    // 与 Miuix Card 的默认圆角一致（CardDefaults 的 cornerRadius 是 16dp），
    // 行与行拼起来就是一张完整的卡片
    val corner = 16.dp

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (LocalUiStyle.current == "material") Modifier
                else Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
            ),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        // 自动同步入口上移到时间源页顶部：一层开关直接开/关，间隔明细仍在「同步设置」里。
        // 用 autoIntervalSec > 0 作为开关状态，关时记住原间隔，开时原样恢复，不重置成默认。
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp)
            ) {
                SwitchPreference(
                    title = stringResource(R.string.sync_auto_title),
                    summary = if (prefs.autoIntervalSec > 0) {
                        stringResource(R.string.home_auto_sync_on, prefs.autoIntervalLastSec)
                    } else {
                        stringResource(R.string.home_auto_sync_off)
                    },
                    startAction = { LeadingIcon(AppIcons.refresh) },
                    checked = prefs.autoIntervalSec > 0,
                    onCheckedChange = { enabled ->
                        prefs.autoIntervalSec = if (enabled) prefs.autoIntervalLastSec else 0
                    }
                )
            }
        }
        item { SmallTitle(stringResource(R.string.sources_all)) }

        // 每一行都在页面级 LazyColumn 里，视觉上靠「首尾圆角 + 相同底色」拼成一张卡片
        items(allSources, key = { it.id }) { endpoint ->
            val index = allSources.indexOfFirst { it.id == endpoint.id }
            val isFirst = index == 0
            val isLast = index == allSources.lastIndex
            val rowShape: Shape = RoundedCornerShape(
                topStart = if (isFirst) corner else 0.dp,
                topEnd = if (isFirst) corner else 0.dp,
                bottomStart = if (isLast) corner else 0.dp,
                bottomEnd = if (isLast) corner else 0.dp
            )
            val canDrag = endpoint.id != Sources.SYSTEM.id

            ReorderableItem(reorderState, key = endpoint.id) { dragging ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = if (isLast) 12.dp else 0.dp)
                        .graphicsLayer {
                            if (dragging) {
                                scaleX = 1.02f
                                scaleY = 1.02f
                                shadowElevation = 8.dp.toPx()
                                this.shape = RoundedCornerShape(corner)
                                clip = true
                            }
                        }
                        .clip(if (dragging) RoundedCornerShape(corner) else rowShape)
                        .background(scheme.surfaceContainer)
                ) {
                    val selected = endpoint.id == prefs.sourceId
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (canDrag) Modifier.longPressDraggableHandle() else Modifier
                            )
                    ) {
                        BasicComponent(
                            title = endpoint.labelText(ctx),
                            summary = buildString {
                                append(
                                    if (endpoint.id == Sources.SYSTEM.id) stringResource(R.string.source_system_base)
                                    else endpoint.url.ifBlank { stringResource(R.string.source_local_fallback) }
                                )
                                // 只靠 Date 头的源天生 ±500ms，如实标出来，别让用户以为和 NTP 一样准
                                if (endpoint.precision == TimePrecision.Second) {
                                    append(stringResource(R.string.source_precision_second))
                                }
                                append(
                                     when (Clock.sourceHealth(endpoint.id)) {
                                         com.preciseclock.lh.time.SourceHealth.Healthy -> stringResource(R.string.source_health_ok)
                                         com.preciseclock.lh.time.SourceHealth.Degraded -> stringResource(R.string.source_health_degraded)
                                         com.preciseclock.lh.time.SourceHealth.Unhealthy -> stringResource(R.string.source_health_bad)
                                         else -> stringResource(R.string.source_health_unknown)
                                     }
                                 )
                                 if (selected) append(stringResource(R.string.source_current))
                            },
                            insideMargin = PaddingValues(18.dp, 12.dp),
                            onClick = {
                                prefs.sourceId = endpoint.id
                                Clock.select(endpoint.id)
                            },
                            endActions = if (editing && canDrag) {
                                {
                                    IconButton(
                                        onClick = {
                                            Sources.hide(ctx, endpoint.id)
                                            // 删源就一并清掉它的校准记录，别让残留 offset 跟着备份走
                                            Clock.forget(endpoint.id)
                                            if (selected) {
                                                prefs.sourceId = "system"
                                                Clock.select("system")
                                            }
                                            rev++
                                        },
                                        modifier = Modifier.size(44.dp),
                                        minWidth = 44.dp,
                                        minHeight = 44.dp,
                                        cornerRadius = 22.dp
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.x,
                                            contentDescription = stringResource(
                                            R.string.source_remove, endpoint.labelText(ctx)
                                        ),
                                            modifier = Modifier.size(20.dp),
                                            tint = scheme.error
                                        )
                                    }
                                }
                            } else null
                        )
                    }
                }
            }
        }

        if (hiddenSources.isNotEmpty()) {
            item { Spacer(Modifier.height(8.dp)) }
            item { SmallTitle(stringResource(R.string.sources_hidden_title)) }
            items(hiddenSources, key = { it.id }) { endpoint ->
                val hIndex = hiddenSources.indexOfFirst { it.id == endpoint.id }
                val hFirst = hIndex == 0
                val hLast = hIndex == hiddenSources.lastIndex
                val hShape: Shape = RoundedCornerShape(
                    topStart = if (hFirst) corner else 0.dp,
                    topEnd = if (hFirst) corner else 0.dp,
                    bottomStart = if (hLast) corner else 0.dp,
                    bottomEnd = if (hLast) corner else 0.dp
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = if (hLast) 12.dp else 0.dp)
                        .clip(hShape)
                        .background(scheme.surfaceContainer)
                ) {
                    BasicComponent(
                        title = endpoint.labelText(ctx),
                        summary = buildString {
                            append(endpoint.url.ifBlank { stringResource(R.string.source_local_fallback) })
                            if (endpoint.precision == TimePrecision.Second) {
                                append(stringResource(R.string.source_precision_second))
                            }
                        },
                        insideMargin = PaddingValues(18.dp, 12.dp),
                        onClick = { Sources.unhide(ctx, endpoint.id); rev++ },
                        endActions = {
                            IconButton(
                                onClick = { Sources.unhide(ctx, endpoint.id); rev++ },
                                modifier = Modifier.size(44.dp),
                                minWidth = 44.dp,
                                minHeight = 44.dp,
                                cornerRadius = 22.dp
                            ) {
                                Icon(
                                    imageVector = AppIcons.check,
                                    contentDescription = stringResource(
                                        R.string.source_unhide, endpoint.labelText(ctx)
                                    ),
                                    modifier = Modifier.size(20.dp),
                                    tint = scheme.primary
                                )
                            }
                        }
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 12.dp)
                    .padding(bottom = 12.dp)
            ) {
                ArrowPreference(
                    title = stringResource(R.string.source_add_title),
                    summary = stringResource(R.string.source_add_summary),
                    startAction = { LeadingIcon(AppIcons.upload) },
                    onClick = onAddCustom
                )
                ArrowPreference(
                    title = stringResource(R.string.source_sync_title),
                    summary = stringResource(R.string.source_sync_summary),
                    startAction = { LeadingIcon(AppIcons.refresh) },
                    onClick = onOpenSync
                )
            }
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                val styles = appTextStyles()
                top.yukonga.miuix.kmp.basic.Text(
                    text = stringResource(R.string.source_precision_hint),
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                val styles = appTextStyles()
                top.yukonga.miuix.kmp.basic.Text(
                    text = stringResource(R.string.source_reorder_hint),
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }
    }
}
