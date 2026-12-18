package com.preciseclock.lh.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.ui.MButton as Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text

/** 取色器快捷色板（与悬浮窗光效预设一致）；0 表示自动跟随，不在此列表里。 */
internal val FLOW_COLOR_PRESETS = listOf(
    Color(0xFF00E5FF),
    Color(0xFF3B7DF5),
    Color(0xFF9D4EDD),
    Color(0xFFFF5E9C),
    Color(0xFFFF2D55),
    Color(0xFFFF3B30),
    Color(0xFFFF9F0A),
    Color(0xFFFFD60A),
    Color(0xFF32D74B),
    Color(0xFF2EC4B6),
    Color(0xFFFFFFFF)
)

private val PRESET_ARGB = FLOW_COLOR_PRESETS.map { it.toArgb() }

private val Rainbow = listOf(
    Color(0xFFFF0000), Color(0xFFFF7F00), Color(0xFFFFEE00), Color(0xFF00FF00),
    Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFF7F00FF), Color(0xFFFF0000)
)

/** 指示点半径（dp）；与面板边缘留出同等边距，避免贴边被裁掉一半。 */
private val IndicatorDp = 10.dp

/**
 * 光效颜色取色弹窗：单色模式选一个颜色（可自动跟随）；混色模式勾选若干颜色组成绕边渐变，
 * 也可以在 SV 面板自定义颜色后「加入混色」。
 */
@Composable
internal fun ColorPickerDialog(
    show: Boolean,
    prefs: Prefs,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    var multi by remember(show) { mutableStateOf(prefs.borderFlowMulti) }
    var auto by remember(show) { mutableStateOf(prefs.borderFlowColor == 0) }
    var hue by remember { mutableFloatStateOf(200f) }
    var sat by remember { mutableFloatStateOf(0.75f) }
    var valLight by remember { mutableFloatStateOf(1f) }
    var mix by remember(show) { mutableStateOf<List<Int>>(prefs.borderFlowMix) }

    LaunchedEffect(show) {
        if (!show) return@LaunchedEffect
        if (prefs.borderFlowColor != 0) {
            val tmp = FloatArray(3)
            AndroidColor.colorToHSV(prefs.borderFlowColor, tmp)
            hue = tmp[0]; sat = tmp[1]; valLight = tmp[2]
        } else {
            // 自动模式（颜色=0）没有可反推的 HSV，必须显式复位到默认，
            // 否则上次拖出的色相/饱和度会残留，SV 指示点停在错误位置。
            hue = 200f; sat = 0.75f; valLight = 1f
        }
    }

    fun applyColor(color: Int) {
        val tmp = FloatArray(3)
        AndroidColor.colorToHSV(color, tmp)
        hue = tmp[0]; sat = tmp[1]; valLight = tmp[2]
        auto = false
    }

    fun toggleMix(argb: Int) {
        mix = if (mix.contains(argb)) mix - argb else mix + argb
    }

    val currentArgb = AndroidColor.HSVToColor(255, floatArrayOf(hue, sat, valLight))
    val customMix = mix.filter { it !in PRESET_ARGB }
    val indPx = with(LocalDensity.current) { IndicatorDp.toPx() }

    AppDialog(
        show = show,
        title = stringResource(R.string.color_picker_title),
        onDismissRequest = onDismiss
    ) {
        Column(Modifier.fillMaxWidth()) {
            // 单色 / 混色 分段切换
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF0F2F5)),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ModeChip(
                    label = stringResource(R.string.color_mode_single),
                    selected = !multi,
                    modifier = Modifier.weight(1f)
                ) { multi = false }
                ModeChip(
                    label = stringResource(R.string.color_mode_mix),
                    selected = multi,
                    modifier = Modifier.weight(1f)
                ) { multi = true }
            }

            Spacer(Modifier.height(14.dp))

            if (!multi) {
                // 自动跟随行
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { auto = true }
                        .padding(vertical = 10.dp)
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF00E5FF), Color(0xFF3B7DF5), Color(0xFF9D4EDD))
                                )
                            )
                    )
                    Spacer(Modifier.size(12.dp))
                    Text(stringResource(R.string.color_picker_auto))
                    Spacer(Modifier.weight(1f))
                    if (auto) Text("✓", color = Color(0xFF3B7DF5))
                }

                Spacer(Modifier.height(12.dp))
            }

            PresetGrid(
                selected = { argb -> if (multi) mix.contains(argb) else !auto && argb == currentArgb },
                onPick = { argb -> if (multi) toggleMix(argb) else applyColor(argb) }
            )

            // 混色里自定义加入、不在预设板上的颜色：点一下移除
            if (multi && customMix.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    customMix.forEach { argb ->
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .clickable { toggleMix(argb) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕", color = Color.White)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(stringResource(R.string.color_picker_hue))
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.horizontalGradient(Rainbow))
                    .pointerInput(Unit) {
                        detectTapGestures { p ->
                            hue = ((p.x - indPx) / (size.width - 2 * indPx)).coerceIn(0f, 1f) * 360f
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            hue = ((change.position.x - indPx) / (size.width - 2 * indPx)).coerceIn(0f, 1f) * 360f
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                    val tx = indPx + hue / 360f * (size.width - 2 * indPx)
                    val ty = size.height / 2
                    drawCircle(Color.White, indPx, Offset(tx, ty))
                    drawCircle(Color.Black, indPx, Offset(tx, ty), style = Stroke(width = 3f))
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { p ->
                            sat = ((p.x - indPx) / (size.width - 2 * indPx)).coerceIn(0f, 1f)
                            valLight = 1f - ((p.y - indPx) / (size.height - 2 * indPx)).coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            sat = ((change.position.x - indPx) / (size.width - 2 * indPx)).coerceIn(0f, 1f)
                            valLight = 1f - ((change.position.y - indPx) / (size.height - 2 * indPx)).coerceIn(0f, 1f)
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                    val base = AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f))
                    drawRect(Color(base))
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val sx = indPx + sat * (size.width - 2 * indPx)
                    val sy = indPx + (1f - valLight) * (size.height - 2 * indPx)
                    drawCircle(Color.White, indPx, Offset(sx, sy))
                    drawCircle(Color.Black, indPx, Offset(sx, sy), style = Stroke(width = 3f))
                }
            }

            // 混色模式：把 SV 面板当前自定义颜色加入混色列表
            if (multi) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(currentArgb))
                    )
                    Spacer(Modifier.size(12.dp))
                    val already = mix.contains(currentArgb)
                    Button(
                        onClick = { if (!already) mix = mix + currentArgb },
                        enabled = !already,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.color_picker_add_mix))
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        if (!multi) {
                            prefs.borderFlowMulti = false
                            prefs.borderFlowColor = if (auto) 0 else currentArgb
                        } else {
                            prefs.borderFlowMulti = true
                            prefs.borderFlowMix = if (mix.isEmpty()) Prefs.DEFAULT_FLOW_MIX else mix
                        }
                        onSaved()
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

@Composable
private fun PresetGrid(
    selected: (Int) -> Boolean,
    onPick: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PRESET_ARGB.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { argb ->
                    PresetChip(Color(argb), selected = selected(argb)) { onPick(argb) }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF3B7DF5) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) Color.White else Color(0xFF333333))
    }
}

@Composable
private fun PresetChip(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Text("✓", color = Color.White)
    }
}

/**
 * 通用单色 SV 取色弹窗：外观页的背景色 / 文字色 / 毫秒色 / 副行色共用同一套取色交互，
 * 和光效取色器保持一致的色相条 + 饱和度/明度面板。只负责选一个颜色并回填，不碰光效混色逻辑。
 *
 * [initialArgb] 为 0 时额外提供「跟随文字颜色」快捷项（副行色用），点它回传 0。
 */
@Composable
internal fun SimpleColorPickerDialog(
    show: Boolean,
    title: String,
    initialArgb: Int,
    allowFollow: Boolean = false,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit
) {
    var hue by remember { mutableFloatStateOf(200f) }
    var sat by remember { mutableFloatStateOf(0.75f) }
    var valLight by remember { mutableFloatStateOf(1f) }
    var follow by remember(show) { mutableStateOf(false) }

    LaunchedEffect(show) {
        follow = allowFollow && initialArgb == 0
        if (initialArgb != 0) {
            val tmp = FloatArray(3)
            AndroidColor.colorToHSV(initialArgb, tmp)
            hue = tmp[0]; sat = tmp[1]; valLight = tmp[2]
        }
    }

    val currentArgb = AndroidColor.HSVToColor(255, floatArrayOf(hue, sat, valLight))
    val indPx = with(LocalDensity.current) { IndicatorDp.toPx() }

    AppDialog(show = show, title = title, onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            if (allowFollow) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { follow = true }
                        .padding(vertical = 10.dp)
                ) {
                    Text(stringResource(R.string.color_follow))
                    Spacer(Modifier.weight(1f))
                    if (follow) Text("✓", color = Color(0xFF3B7DF5))
                }
                Spacer(Modifier.height(12.dp))
            }

            Spacer(Modifier.height(if (allowFollow) 0.dp else 4.dp))
            Text(stringResource(R.string.color_picker_hue))
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.horizontalGradient(Rainbow))
                    .pointerInput(Unit) {
                        detectTapGestures { p ->
                            follow = false
                            hue = ((p.x - indPx) / (size.width - 2 * indPx)).coerceIn(0f, 1f) * 360f
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            follow = false
                            hue = ((change.position.x - indPx) / (size.width - 2 * indPx)).coerceIn(0f, 1f) * 360f
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                    val tx = indPx + hue / 360f * (size.width - 2 * indPx)
                    val ty = size.height / 2
                    drawCircle(Color.White, indPx, Offset(tx, ty))
                    drawCircle(Color.Black, indPx, Offset(tx, ty), style = Stroke(width = 3f))
                }
            }

            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { p ->
                            follow = false
                            sat = ((p.x - indPx) / (size.width - 2 * indPx)).coerceIn(0f, 1f)
                            valLight = 1f - ((p.y - indPx) / (size.height - 2 * indPx)).coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            follow = false
                            sat = ((change.position.x - indPx) / (size.width - 2 * indPx)).coerceIn(0f, 1f)
                            valLight = 1f - ((change.position.y - indPx) / (size.height - 2 * indPx)).coerceIn(0f, 1f)
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                    val base = AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f))
                    drawRect(Color(base))
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val sx = indPx + sat * (size.width - 2 * indPx)
                    val sy = indPx + (1f - valLight) * (size.height - 2 * indPx)
                    drawCircle(Color.White, indPx, Offset(sx, sy))
                    drawCircle(Color.Black, indPx, Offset(sx, sy), style = Stroke(width = 3f))
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        onPick(if (follow) 0 else currentArgb)
                        onDismiss()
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
