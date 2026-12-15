package com.preciseclock.lh.ui

// 启动浮钮的唯一实现：首页那颗实钮与「启动浮钮」页顶部的预览共用同一份代码，
// 形状、底色、图标色只在这里取一次，两种界面风格都从这里分叉，
// 避免以前「首页一份、预览一份」最后长成两个样子。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 启动浮钮。
 *
 * [backdrop] 为空时（预览区）不采样背景，只画实色底；
 * [blurEnabled] / [intensity] / [glass] 只在 Miuix 风格下参与玻璃效果，
 * Material 风格忽略它们，直接用 M3 的 primaryContainer 实色底。
 */
@Composable
fun LaunchFab(
    prefs: Prefs,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null,
    blurEnabled: Boolean = false,
    intensity: Float = 1f,
    active: Boolean = false,
    onLongPress: (() -> Unit)? = null,
) {
    val material = LocalUiStyle.current == "material"
    val sizeDp = prefs.fabSize.dp
    // 横向拉伸：单侧内边距 ×2 加到宽度上，0 就是等宽方形
    val widthDp = (prefs.fabSize + prefs.fabPad * 2).dp
    // 方 / 圆只由「圆角」设置决定，不随界面风格变化
    val shape = fabShape(prefs.fabCorner)
    val tint = fabTintColor(
        prefs.fabTint,
        // 默认图标色要压在按钮底色上，否则同色系糊成一片
        if (material) MaterialTheme.colorScheme.onPrimaryContainer else MiuixTheme.colorScheme.primary,
    )

    val icon: @Composable () -> Unit = {
        FabButtonIcon(
            icon = prefs.fabIcon,
            tint = tint,
            heightDp = sizeDp,
            scale = prefs.fabIconScale / 46f,
            running = active,
            runningDesc = stringResource(R.string.home_launch_running),
            idleDesc = stringResource(R.string.home_launch_title),
            clockDesc = stringResource(R.string.route_fab),
        )
    }

    if (material) {
        val md = MaterialTheme.colorScheme
        Box(
            modifier = modifier
                .size(width = widthDp, height = sizeDp)
                .clip(shape)
                // M3 的 FAB 是实心件：这里不乘「不透明度」，否则底色一透明，
                // 方形钮底看不见、只剩中间的圆点图标，看起来就像钮突然变圆了。
                .background(md.primaryContainer)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongPress,
                )
                .then(
                    if (active) Modifier.border(
                        width = 1.dp,
                        color = md.primary.copy(alpha = 0.45f),
                        shape = shape,
                    ) else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) { icon() }
    } else {
        GlassLaunchButton(
            modifier = modifier,
            backdrop = backdrop,
            blurEnabled = blurEnabled,
            intensity = intensity,
            surfaceAlpha = prefs.fabOpacity / 100f,
            glass = prefs.fabGlass,
            buttonSize = sizeDp,
            buttonWidth = widthDp,
            shape = shape,
            active = active,
            onLongPress = onLongPress,
            onClick = onClick,
        ) { icon() }
    }
}
