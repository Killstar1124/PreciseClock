package com.eta.preciseclock.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor

/**
 * 渐变收口：`Brush.linearGradient` 在 colors 只有 1 项、又没给 colorStops 时会抛
 * IllegalArgumentException: colors must have length of at least 2 if colorStops is omitted。
 *
 * 用户的光效可以只勾一个颜色，预览里也可能只拿到一种色，所以这里统一兜一层：
 * 不足两色直接退化成纯色（单色的线性渐变在视觉上和纯色一致）。
 */
fun safeLinearGradient(
    colors: List<Color>,
    start: Offset = Offset.Zero,
    end: Offset = Offset.Infinite,
): Brush = when {
    colors.size >= 2 -> Brush.linearGradient(colors, start, end)
    colors.size == 1 -> SolidColor(colors[0])
    else -> SolidColor(Color.Transparent)
}

/** 同上，竖向渐变版本。 */
fun safeVerticalGradient(
    colors: List<Color>,
    startY: Float = 0f,
    endY: Float = Float.POSITIVE_INFINITY,
): Brush = when {
    colors.size >= 2 -> Brush.verticalGradient(colors, startY, endY)
    colors.size == 1 -> SolidColor(colors[0])
    else -> SolidColor(Color.Transparent)
}
