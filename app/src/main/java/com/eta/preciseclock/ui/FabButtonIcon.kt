package com.eta.preciseclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Icon

/** 浮钮形状：圆角 50 走正圆，其余按百分比圆角；横向拉伸后满圆角即胶囊。 */
internal fun fabShape(corner: Int): Shape =
    if (corner >= 50) CircleShape else RoundedCornerShape(percent = corner)

/** 浮钮图标颜色：跟随主题 / 白 / 墨色。 */
internal fun fabTintColor(tint: String, primary: Color): Color = when (tint) {
    "white" -> Color.White
    "ink" -> Color(0xFF1B1B1B)
    else -> primary
}

/**
 * 浮钮上的图标，首页实钮与设置页预览共用一份，避免两处比例/语义跑偏。
 * [heightDp] 是钮身高度；[scale] 相对默认图标的倍数；[running] 决定播放/停止切换。
 */
@Composable
fun FabButtonIcon(
    icon: String,
    tint: Color,
    heightDp: Dp,
    scale: Float,
    running: Boolean,
    runningDesc: String,
    idleDesc: String,
    clockDesc: String,
) {
    when (icon) {
        // 纯圆点：不画图标，靠一个实心小圆当"开关灯"；补上语义供无障碍朗读
        "dot" -> Box(
            modifier = Modifier
                .semantics { contentDescription = idleDesc }
                .size((heightDp.value * 0.18f * scale).dp)
                .background(tint, CircleShape)
        )

        "clock" -> Icon(
            imageVector = AppIcons.clock,
            contentDescription = clockDesc,
            tint = tint,
            modifier = Modifier.size((heightDp.value * 0.46f * scale).dp)
        )

        else -> Icon(
            imageVector = if (running) AppIcons.stop else AppIcons.play,
            contentDescription = if (running) runningDesc else idleDesc,
            tint = tint,
            modifier = Modifier.size((heightDp.value * 0.46f * scale).dp)
        )
    }
}
