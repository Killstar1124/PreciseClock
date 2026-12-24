package com.preciseclock.lh.ui

// 轻量 MD3 组件代理：只覆盖页面里最显眼、参数最简单的几类。
// Miuix 风格透传原组件；Material 风格用 Material 3 渲染。页面只改 import。

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.ui.material.SegmentedListItem


/** 卡内行：透明底 + 8dp 圆角 + 满宽，底色由外层整卡提供（KSU SegmentedColumn 观感）。 */
@Composable private fun Modifier.cardRow(): Modifier = this
    .fillMaxWidth()
    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))

private val isMd3: Boolean
    @Composable get() = LocalUiStyle.current == "material"

@Composable
fun MCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (isMd3) {
        Card(
            // 与 groupCard 同一条外边距和同一套默认卡片色，避免两种卡片在 Mount 下深浅不一。
            modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            colors = CardDefaults.cardColors(),
            onClick = onClick ?: {},
            enabled = onClick != null,
            content = content
        )
    } else if (onClick != null) {
        top.yukonga.miuix.kmp.basic.Card(modifier = modifier, onClick = onClick, content = content)
    } else {
        top.yukonga.miuix.kmp.basic.Card(modifier = modifier, content = content)
    }
}

@Composable
fun MSmallTitle(text: String, modifier: Modifier = Modifier) {
    if (isMd3) {
        Text(
            text = text, style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = modifier.padding(horizontal = 28.dp, vertical = 10.dp)
        )
    } else {
        top.yukonga.miuix.kmp.basic.SmallTitle(text = text, modifier = modifier)
    }
}

@Composable
fun MSwitchPreference(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    enabled: Boolean = true,
) {
    if (isMd3) {
        // 与设置页完全同一套 SegmentedSwitchItem：行尾是带对勾/叉号的 ExpressiveSwitch，
        // 不再是 SelectableListItem 渲染出来的 Checkbox。
        com.preciseclock.lh.ui.material.SegmentedSwitchItem(
            modifier = modifier,
            title = title,
            summary = summary,
            checked = checked,
            enabled = enabled,
            leading = startAction,
            // 调用方给的是 RowScope lambda，SegmentedSwitchItem 收的是无参 lambda，
            // 包一层 Row 把 RowScope 提供出来。
            endActions = endActions?.let { ends -> { Row { ends() } } },
            onCheckedChange = onCheckedChange,
        )
    } else {
        top.yukonga.miuix.kmp.preference.SwitchPreference(
            checked = checked, onCheckedChange = onCheckedChange,
            title = title, modifier = modifier, summary = summary,
            // Miuix 分支必须透传原生 startAction；它自己的 BasicComponent
            // 已经负责图标槽位和双行摘要布局，额外包裹会把多个图标推偏。
            startAction = startAction,
            endActions = endActions ?: {}, enabled = enabled
        )
    }
}

@Composable
fun MArrowPreference(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    enabled: Boolean = true,
    holdDownState: Boolean = false,
    bottomAction: (@Composable () -> Unit)? = null,
) {
    if (isMd3) {
        com.preciseclock.lh.ui.material.SegmentedListItem(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            headlineContent = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
            },
            supportingContent = summary?.let { { Text(it) } },
            leadingContent = startAction,
            // KSU 箭头行行尾是 KeyboardArrowRight；调用方没给自定义时就放默认箭头。
            trailingContent = endActions?.let { ends -> { Row { ends() } } }
                ?: {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                    )
                },
        )
    } else {
        top.yukonga.miuix.kmp.preference.ArrowPreference(
            title = title, summary = summary, modifier = modifier,
            onClick = onClick, enabled = enabled, startAction = startAction,
            endActions = endActions ?: {},
            holdDownState = holdDownState,
            bottomAction = bottomAction,
        )
    }
}

/** 折叠下拉设置行。Material 下用 M3 DropdownMenu。 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MDropdownPreference(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onSelectedIndexChange: (Int) -> Unit,
) {
    if (isMd3) {
        // 与 KSU 一致：菜单锚定到实际点击位置（贴着点击处弹），而不是相对整行左上角。
        // 公共锚定逻辑收敛在 AnchoredDropdown，MDropdownPreference 与
        // SegmentedDropdownItem 共用，位置与风格一并修正。
        val safeIndex = if (items.isNotEmpty()) selectedIndex.coerceIn(0, items.lastIndex) else -1
        com.preciseclock.lh.ui.material.AnchoredDropdown(
            items = items,
            selectedIndex = safeIndex,
            onSelect = onSelectedIndexChange,
            enabled = enabled && items.isNotEmpty(),
            trigger = { open ->
                SegmentedListItem(
                    onClick = open,
                    modifier = modifier,
                    enabled = enabled && items.isNotEmpty(),
                    headlineContent = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        )
                    },
                    supportingContent = summary?.let {
                        {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    leadingContent = startAction,
                    // 与 SegmentedDropdownItem 统一：选中值显示在行尾 trailing，
                    // summary 仍作摘要，不再另起一行。
                    trailingContent = {
                        Text(
                            text = if (safeIndex >= 0) items[safeIndex] else "",
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            modifier = Modifier.fillMaxWidth(0.3f),
                            color = if (enabled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            },
        )
    } else {
        top.yukonga.miuix.kmp.preference.OverlayDropdownPreference(
            items = items, selectedIndex = selectedIndex, title = title,
            modifier = modifier, summary = summary, enabled = enabled,
            startAction = startAction, onSelectedIndexChange = onSelectedIndexChange
        )
    }
}

/** 滑块设置行。Material 下用 M3 Slider。 */
@Composable
fun MSliderPreference(
    value: Float,
    onValueChange: (Float) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    valueText: String? = null,
    onValueTextClick: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    showKeyPoints: Boolean = true,
    keyPoints: List<Float>? = null,
    startAction: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    if (isMd3) {
        val sliderState = remember(valueRange, steps) {
            SliderState(
                value.coerceIn(valueRange.start, valueRange.endInclusive),
                steps,
                valueRange,
            )
        }
        var pendingValue by remember { mutableStateOf<Float?>(null) }
        val latestOnValueChange by rememberUpdatedState(onValueChange)
        val latestPending by rememberUpdatedState(pendingValue)
        LaunchedEffect(value, valueRange, steps) {
            // 接收外部重置/恢复设置；用户拖动期间以本地滑块值为准。
            if (pendingValue == null) {
                sliderState.value = value.coerceIn(valueRange.start, valueRange.endInclusive)
            }
        }
        // 手指抬起时立即提交最终值；离开组合时补写未完成的手势值。
        DisposableEffect(Unit) {
            onDispose {
                latestPending?.let { latestOnValueChange(it) }
            }
        }
        // 与上下相邻的 SegmentedListItem 同一套底色与分段圆角：
        // 之前这里只有 clip 没有 background，滑块行透出页面底色（surfaceContainer），
        // 比上下行的 surfaceBright 深/浅一截，看起来「滑轨那一栏背景不对」。
        val rowShapes = com.preciseclock.lh.ui.material.LocalListItemShapes.current
            ?: androidx.compose.material3.ListItemDefaults.segmentedShapes(0, 1)
        androidx.compose.material3.Surface(
            modifier = modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceBright,
            shape = rowShapes.shape,
        ) {
        val contentAlpha = if (enabled) 1f else 0.5f
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (startAction != null) Box { startAction() }
                Column(Modifier.weight(1f).padding(start = if (startAction != null) 16.dp else 0.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        modifier = Modifier.alpha(contentAlpha),
                    )
                    if (summary != null) Text(
                        summary, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alpha(contentAlpha),
                    )
                }
                if (valueText != null) Text(
                    valueText, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.alpha(contentAlpha)
                        .then(if (onValueTextClick != null) Modifier.clickable(onClick = onValueTextClick) else Modifier),
                )
            }
            androidx.compose.material3.Slider(
                state = sliderState,
                onValueChange = { pendingValue = it },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                onValueChangeFinished = {
                    pendingValue?.let(latestOnValueChange)
                    pendingValue = null
                },
            )
        }
        }
    } else {
        top.yukonga.miuix.kmp.preference.SliderPreference(
            value = value, onValueChange = onValueChange, title = title,
            modifier = modifier, summary = summary, valueText = valueText,
            valueRange = valueRange, steps = steps, showKeyPoints = showKeyPoints,
            keyPoints = keyPoints, startAction = startAction, enabled = enabled
        )
    }
}

/** 普通信息行（开发者、GitHub 等）。Material 下渲染成 M3 行。 */
@Composable
fun MBasicComponent(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    insideMargin: PaddingValues? = null,
) {
    if (isMd3) {
        // 和 MArrowPreference / MSwitchPreference 一样走 SegmentedListItem：
        // 行自带 surfaceBright 底色 + 分段 shape，放在 groupCardRows 里不再透出页面底色
        // （此前 GitHub / 问题反馈两行用透明 Row，整卡里只有它们背景不对）。
        com.preciseclock.lh.ui.material.SegmentedListItem(
            onClick = onClick,
            modifier = modifier,
            headlineContent = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
            },
            supportingContent = summary?.let {
                { Text(it, style = MaterialTheme.typography.bodyMedium) }
            },
            leadingContent = startAction,
            trailingContent = endActions?.let { ends -> { Row { ends() } } },
        )
    } else {
        // 关键：不传 insideMargin 时要用 Miuix 自己的默认值（16dp 四边），
        // 以前一律传 PaddingValues() 把它抹成 0，导致这些行整体左移 16dp、
        // 和 ArrowPreference / SwitchPreference 那些行对不齐。
        if (insideMargin != null) {
            top.yukonga.miuix.kmp.basic.BasicComponent(
                title = title, modifier = modifier, summary = summary,
                startAction = startAction, endActions = endActions ?: {}, onClick = onClick,
                insideMargin = insideMargin
            )
        } else {
            top.yukonga.miuix.kmp.basic.BasicComponent(
                title = title, modifier = modifier, summary = summary,
                startAction = startAction, endActions = endActions ?: {}, onClick = onClick
            )
        }
    }
}

/** 按钮。Material 下用 M3 Button；colors 是 Miuix 专有类型，Material 下忽略。 */
@Composable
fun MButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: top.yukonga.miuix.kmp.basic.ButtonColors? = null,
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    if (isMd3) {
        androidx.compose.material3.Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            content = {
                // Miuix 的 Text 读的是 Miuix 自己的 LocalContentColor，
                // 这里把 M3 按按钮样式算好的内容色同步过去，按钮文字才不会串色。
                androidx.compose.runtime.CompositionLocalProvider(
                    top.yukonga.miuix.kmp.theme.LocalContentColor provides
                        androidx.compose.material3.LocalContentColor.current
                ) { content() }
            }
        )
    } else {
        top.yukonga.miuix.kmp.basic.Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = colors ?: top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(),
            interactionSource = interactionSource,
            content = content
        )
    }
}

/** 输入框。Material 下用 M3 TextField（同用 TextFieldState），Miuix 下透传。 */
@Composable
fun MTextField(
    state: androidx.compose.foundation.text.input.TextFieldState,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    useLabelAsPlaceholder: Boolean = false,
    lineLimits: androidx.compose.foundation.text.input.TextFieldLineLimits =
        androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
    enabled: Boolean = true,
) {
    if (isMd3) {
        val labelComposable: (@Composable androidx.compose.material3.TextFieldLabelScope.() -> Unit)? =
            if (label != null && !useLabelAsPlaceholder) ({ Text(label) }) else null
        val placeholderComposable: (@Composable () -> Unit)? =
            if (useLabelAsPlaceholder && label != null) ({ Text(label) })
            else if (placeholder != null) ({ Text(placeholder) }) else null
        // 与 MButton / MCardRaw 同一套：把 M3 算好的内容色同步给 Miuix 的
        // LocalContentColor，输入框里若混用 Miuix 的 Text（读 Miuix 的
        // LocalContentColor）才不会串色，深浅色 / 强调色切换时保持一致。
        androidx.compose.runtime.CompositionLocalProvider(
            top.yukonga.miuix.kmp.theme.LocalContentColor provides
                androidx.compose.material3.LocalContentColor.current
        ) {
            androidx.compose.material3.TextField(
                state = state,
                modifier = modifier,
                enabled = enabled,
                label = labelComposable,
                placeholder = placeholderComposable,
                lineLimits = lineLimits,
            )
        }
    } else {
        top.yukonga.miuix.kmp.basic.TextField(
            state = state,
            modifier = modifier,
            label = label.orEmpty(),
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            lineLimits = lineLimits,
            enabled = enabled,
        )
    }
}

/**
 * 裸卡片容器：调用方自己负责外边距与内容内边距。
 * Miuix 风格透传 Card；Material 风格渲染 M3 Card（surfaceContainerLow 底色），
 * 供页面里手写 `Card(modifier = ...) { Column(...) }` 的位置无缝切换。
 */
@Composable
fun MCardRaw(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (isMd3) {
        Card(
            modifier = modifier,
            colors = CardDefaults.cardColors(),
            onClick = onClick ?: {},
            enabled = onClick != null,
            content = {
                androidx.compose.runtime.CompositionLocalProvider(
                    top.yukonga.miuix.kmp.theme.LocalContentColor provides
                        androidx.compose.material3.LocalContentColor.current
                ) { content() }
            },
        )
    } else if (onClick != null) {
        top.yukonga.miuix.kmp.basic.Card(modifier = modifier, onClick = onClick, content = content)
    } else {
        top.yukonga.miuix.kmp.basic.Card(modifier = modifier, content = content)
    }
}
