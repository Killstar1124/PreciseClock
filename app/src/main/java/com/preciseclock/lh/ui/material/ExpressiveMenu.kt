package com.preciseclock.lh.ui.material

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round

@Composable
fun OffsetAnchoredExpressiveMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorOffset: IntOffset = IntOffset.Zero,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 使用当前 Compose 窗口尺寸，适配分屏/自由窗口；屏幕像素尺寸在这些场景会过大。
    val windowSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val marginPx = with(density) { 8.dp.roundToPx() }
    val gapPx = with(density) { 6.dp.roundToPx() }
    val windowWidth = windowSize.width.takeIf { it > 0 } ?: Int.MAX_VALUE / 2
    val windowHeight = windowSize.height.takeIf { it > 0 } ?: Int.MAX_VALUE / 2
    // 菜单尺寸上限：长选项列表不撑满/冲出屏幕，超出部分由内部 verticalScroll 滚动。
    val maxMenuW = (windowWidth - 2 * marginPx).coerceAtLeast(0)
    val maxMenuH = (windowHeight - 2 * marginPx).coerceAtLeast(0)
    // Box 原点在窗口中的坐标，用于把「锚点屏幕坐标」换算成「相对 Box 的放置偏移」。
    var boxOrigin by remember { mutableStateOf(IntOffset.Zero) }

    Box(
        modifier = Modifier
            .onGloballyPositioned {
                boxOrigin = it.localToWindow(Offset.Zero).round()
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(maxWidth = maxMenuW, maxHeight = maxMenuH)
                )
                val menuW = placeable.width
                val menuH = placeable.height

                // 锚点在窗口中的坐标。
                val anchorX = boxOrigin.x + anchorOffset.x
                val anchorY = boxOrigin.y + anchorOffset.y

                val target = resolveMenuPosition(
                    anchorX, anchorY, menuW, menuH,
                    windowWidth, windowHeight, marginPx, gapPx,
                )

                // place 用的是相对父（Box）原点的偏移，减去 Box 的窗口原点。
                val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
                layout(width, 0) {
                    placeable.place(target.x - boxOrigin.x, target.y - boxOrigin.y)
                }
            }
    ) {
        DropdownMenuPopup(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
        ) {
            DropdownMenuGroup(
                shapes = MenuDefaults.groupShape(index = 0, count = 1),
                modifier = Modifier.verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

/**
 * 计算弹出菜单在窗口中的目标位置（纯函数、便于单测）。
 *
 * 优先在锚点右下展开并留出 [gap]；右侧/下方空间不足则翻转到左上；
 * 两侧都不够时退化为正向下/右展开，再 clamp 到 [margin] 限定的可用区域。
 */
internal data class MenuPlacement(val x: Int, val y: Int)

internal fun resolveMenuPosition(
    anchorX: Int,
    anchorY: Int,
    menuWidth: Int,
    menuHeight: Int,
    windowWidth: Int,
    windowHeight: Int,
    margin: Int,
    gap: Int,
): MenuPlacement {
    val minX = margin
    val maxX = (windowWidth - menuWidth - margin).coerceAtLeast(minX)
    val minY = margin
    val maxY = (windowHeight - menuHeight - margin).coerceAtLeast(minY)

    val rightX = anchorX + gap
    val leftX = anchorX - menuWidth - gap
    val x = when {
        rightX + menuWidth <= windowWidth - margin -> rightX
        leftX >= margin -> leftX
        else -> rightX
    }.coerceIn(minX, maxX)

    val belowY = anchorY + gap
    val aboveY = anchorY - menuHeight - gap
    val y = when {
        belowY + menuHeight <= windowHeight - margin -> belowY
        aboveY >= margin -> aboveY
        else -> belowY
    }.coerceIn(minY, maxY)

    return MenuPlacement(x, y)
}

fun Modifier.trackPressPosition(onPress: (Offset) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onPress(down.position)
    }
}

/**
 * 公共锚定下拉：菜单贴着实际点击位置弹出，不再相对整行左上角。
 * 统一收敛 MDropdownPreference 与 SegmentedDropdownItem 两套重复实现；
 * 以后要调锚点/风格只改这一处。
 *
 */
@Composable
fun AnchoredDropdown(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean = true,
    trigger: @Composable (onClick: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorOffset by remember { mutableStateOf(IntOffset.Zero) }

    androidx.compose.foundation.layout.Box(
        modifier = Modifier.trackPressPosition { anchorOffset = it.round() }
    ) {
        trigger { if (enabled && items.isNotEmpty()) expanded = true }
        OffsetAnchoredExpressiveMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            anchorOffset = anchorOffset,
        ) {
            val safeIndex = if (items.isEmpty()) -1 else selectedIndex.coerceIn(0, items.lastIndex)
            items.forEachIndexed { index, label ->
                SelectableDropdownMenuItem(
                    text = { Text(label) },
                    selected = index == safeIndex,
                    onClick = {
                        try {
                            onSelect(index)
                        } finally {
                            expanded = false
                        }
                    },
                    shapes = MenuDefaults.itemShape(index = index, count = items.size),
                    selectedLeadingIcon = {
                        Icon(Icons.Filled.Check, contentDescription = null)
                    },
                )
            }
        }
    }
}
