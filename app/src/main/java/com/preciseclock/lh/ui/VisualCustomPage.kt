package com.preciseclock.lh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.FullscreenClockActivity
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import com.preciseclock.lh.ui.MDropdownPreference as DropdownPreference
import com.preciseclock.lh.ui.MSliderPreference as SliderPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference

/**
 * 全屏时钟设置：按用户决策顺序排列，每一项都真实生效。
 * 实时预览与全屏共用 [AuroraDial]，所有刻度按半径等比缩放，预览即所见。
 */
@Composable
fun VisualCustomPage(
    prefs: Prefs,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val skinLabels = listOf(
        stringResource(R.string.dial_skin_0),
        stringResource(R.string.dial_skin_1),
        stringResource(R.string.dial_skin_2),
        stringResource(R.string.dial_skin_3),
    )
    val handsLabels = listOf(
        stringResource(R.string.dial_hands_digit),
        stringResource(R.string.dial_hands_hand),
    )
    val paletteLabels = listOf(
        stringResource(R.string.dial_palette_default),
        stringResource(R.string.dial_palette_cyan),
        stringResource(R.string.dial_palette_warm),
        stringResource(R.string.dial_palette_ice),
    )
    val tickLabels = listOf(
        stringResource(R.string.dial_ticks_30),
        stringResource(R.string.dial_ticks_60),
        stringResource(R.string.dial_ticks_120),
    )
    val tickValues = listOf(30, 60, 120)
    val timePaletteLabels = listOf(
        stringResource(R.string.dial_time_palette_off),
        stringResource(R.string.dial_time_palette_on),
    )
    val compactLabels = listOf(
        stringResource(R.string.dial_compact_0),
        stringResource(R.string.dial_compact_1),
        stringResource(R.string.dial_compact_2),
    )
    val idleLabels = listOf(
        stringResource(R.string.dial_idle_0),
        stringResource(R.string.dial_idle_5),
        stringResource(R.string.dial_idle_10),
        stringResource(R.string.dial_idle_15),
        stringResource(R.string.dial_idle_30),
    )
    val idleValues = listOf(0, 5, 10, 15, 30)
    val frameLabels = listOf(
        stringResource(R.string.dial_frame_60),
        stringResource(R.string.dial_frame_30),
    )
    val frameValues = listOf(16, 33)
    val previewBg = appColors().surfaceContainer
    val auroraExtras = DialSkins.supportsAuroraExtras(prefs.dialSkin)
    val tVisual = stringResource(R.string.dial_group_visual)
    val tTicks = stringResource(R.string.dial_group_ticks)
    val tDetail = stringResource(R.string.dial_group_detail)
    val tEffect = stringResource(R.string.dial_group_effect)
    val tColor = stringResource(R.string.dial_group_color)
    val tContent = stringResource(R.string.dial_group_content)
    val tBehavior = stringResource(R.string.dial_group_behavior)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        previewHero {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(previewBg)
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AuroraDial(prefs = prefs, compact = true)
                }
                Spacer(Modifier.height(12.dp))
                MButton(
                    onClick = {
                        runCatching {
                            ctx.startActivity(android.content.Intent(ctx, FullscreenClockActivity::class.java))
                        }
                    },
                ) {
                    androidx.compose.material3.Text(stringResource(R.string.dial_preview_open))
                }
            }
        }

        // 1. 表盘样式与秒显示方式
        groupTitle(tVisual)
        groupCardRows(
            {
                DropdownPreference(
                    title = stringResource(R.string.dial_skin_title),
                    summary = skinLabels.getOrNull(prefs.dialSkin) ?: skinLabels[0],
                    startAction = { LeadingIcon(AppIcons.palette) },
                    items = skinLabels,
                    selectedIndex = prefs.dialSkin,
                    onSelectedIndexChange = { prefs.dialSkin = it }
                )
            },
            {
                DropdownPreference(
                    title = stringResource(R.string.dial_hands_title),
                    summary = handsLabels.getOrNull(prefs.dialHandsMode) ?: handsLabels[0],
                    startAction = { LeadingIcon(AppIcons.clock) },
                    items = handsLabels,
                    selectedIndex = prefs.dialHandsMode,
                    onSelectedIndexChange = { prefs.dialHandsMode = it }
                )
            },
        )

        // 2. 当前表盘专属参数：只显示真正生效的项
        if (auroraExtras) {
            groupTitle(tTicks)
            groupCardRows(
                {
                    DropdownPreference(
                        title = stringResource(R.string.dial_ticks_title),
                        summary = stringResource(R.string.dial_ticks_summary),
                        startAction = { LeadingIcon(AppIcons.tune) },
                        items = tickLabels,
                        selectedIndex = tickValues.indexOf(prefs.dialTicks).coerceAtLeast(0),
                        onSelectedIndexChange = { prefs.dialTicks = tickValues[it] }
                    )
                },
                {
                    SliderPreference(
                        title = stringResource(R.string.dial_trail_title),
                        summary = stringResource(R.string.dial_trail_summary),
                        value = prefs.dialTrail.toFloat(),
                        onValueChange = { prefs.dialTrail = it.toInt() },
                        valueText = "${prefs.dialTrail}",
                        startAction = { LeadingIcon(AppIcons.hourglass) },
                        valueRange = 2f..20f,
                        steps = 17,
                        showKeyPoints = false,
                    )
                },
                {
                    SwitchPreference(
                        title = stringResource(R.string.dial_glow_title),
                        summary = stringResource(R.string.dial_glow_summary),
                        checked = prefs.dialGlow,
                        startAction = { LeadingIcon(AppIcons.brightness) },
                        onCheckedChange = { prefs.dialGlow = it }
                    )
                },
            )
        }

        groupTitle(tDetail)
        groupCardRows(
            {
                SliderPreference(
                    title = stringResource(R.string.dial_tick_width_title),
                    summary = stringResource(R.string.dial_tick_width_summary),
                    value = prefs.dialTickWidth.toFloat(),
                    onValueChange = { prefs.dialTickWidth = it.toInt() },
                    valueText = "${prefs.dialTickWidth}dp",
                    startAction = { LeadingIcon(AppIcons.bold) },
                    valueRange = 1f..6f,
                    steps = 4,
                    showKeyPoints = false,
                )
            },
            {
                SliderPreference(
                    title = stringResource(R.string.dial_sec_size_title),
                    summary = stringResource(R.string.dial_sec_size_summary),
                    value = prefs.dialSecSize.toFloat(),
                    onValueChange = { prefs.dialSecSize = it.toInt() },
                    valueText = "${prefs.dialSecSize}sp",
                    startAction = { LeadingIcon(AppIcons.textScale) },
                    valueRange = 56f..128f,
                    steps = 0,
                    showKeyPoints = false,
                )
            },
        )

        groupTitle(tEffect)
        groupCardRows(
            {
                SliderPreference(
                    title = stringResource(R.string.dial_pulse_title),
                    summary = stringResource(R.string.dial_pulse_summary),
                    value = prefs.dialPulse.toFloat(),
                    onValueChange = { prefs.dialPulse = it.toInt() },
                    valueText = "${prefs.dialPulse}%",
                    startAction = { LeadingIcon(AppIcons.gauge) },
                    valueRange = 0f..100f,
                    steps = 0,
                    showKeyPoints = false,
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_rotate_title),
                    summary = stringResource(R.string.dial_rotate_summary),
                    checked = prefs.dialRotate,
                    startAction = { LeadingIcon(AppIcons.refresh) },
                    onCheckedChange = { prefs.dialRotate = it }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_hour_effect_title),
                    summary = stringResource(R.string.dial_hour_effect_summary),
                    checked = prefs.dialHourEffect,
                    startAction = { LeadingIcon(AppIcons.alarm) },
                    onCheckedChange = { prefs.dialHourEffect = it }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_particles_title),
                    summary = stringResource(R.string.dial_particles_summary),
                    checked = prefs.dialParticles,
                    startAction = { LeadingIcon(AppIcons.merge) },
                    onCheckedChange = { prefs.dialParticles = it }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_parallax_title),
                    summary = stringResource(R.string.dial_parallax_summary),
                    checked = prefs.dialParallax,
                    startAction = { LeadingIcon(AppIcons.globe) },
                    onCheckedChange = { prefs.dialParallax = it }
                )
            },
        )

        // 3. 配色
        groupTitle(tColor)
        groupCardRows(
            {
                DropdownPreference(
                    title = stringResource(R.string.dial_palette_title),
                    summary = paletteLabels.getOrNull(prefs.dialPalette) ?: paletteLabels[0],
                    startAction = { LeadingIcon(AppIcons.layers) },
                    items = paletteLabels,
                    selectedIndex = prefs.dialPalette,
                    onSelectedIndexChange = { prefs.dialPalette = it }
                )
            },
            {
                DropdownPreference(
                    title = stringResource(R.string.dial_time_palette_title),
                    summary = stringResource(R.string.dial_time_palette_summary),
                    startAction = { LeadingIcon(AppIcons.sun) },
                    items = timePaletteLabels,
                    selectedIndex = prefs.dialTimePalette,
                    onSelectedIndexChange = { prefs.dialTimePalette = it }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_wallpaper_bg_title),
                    summary = stringResource(R.string.dial_wallpaper_bg_summary),
                    checked = prefs.dialWallpaperBg,
                    startAction = { LeadingIcon(AppIcons.image) },
                    onCheckedChange = { prefs.dialWallpaperBg = it }
                )
            },
        )

        // 4. 显示内容
        groupTitle(tContent)
        groupCardRows(
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_show_hm_title),
                    summary = stringResource(R.string.dial_show_hm_summary),
                    checked = prefs.dialShowHm,
                    startAction = { LeadingIcon(AppIcons.clock) },
                    onCheckedChange = { prefs.dialShowHm = it }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_show_ms_title),
                    summary = stringResource(R.string.dial_show_ms_summary),
                    checked = prefs.dialShowMs,
                    startAction = { LeadingIcon(AppIcons.timer) },
                    onCheckedChange = { prefs.dialShowMs = it }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_show_date_title),
                    summary = stringResource(R.string.dial_show_date_summary),
                    checked = prefs.dialShowDate,
                    startAction = { LeadingIcon(AppIcons.calendarClock) },
                    onCheckedChange = { prefs.dialShowDate = it }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_show_battery_title),
                    summary = stringResource(R.string.dial_show_battery_summary),
                    checked = prefs.dialShowBattery,
                    startAction = { LeadingIcon(AppIcons.flag) },
                    onCheckedChange = { prefs.dialShowBattery = it }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_compact_static_title),
                    summary = stringResource(R.string.dial_compact_static_summary),
                    checked = prefs.dialCompactMode > 0,
                    startAction = { LeadingIcon(AppIcons.blinds) },
                    onCheckedChange = { on ->
                        if (on && prefs.dialCompactMode == 0) prefs.dialCompactMode = 1
                        else if (!on) prefs.dialCompactMode = 0
                    }
                )
            },
            {
                DropdownPreference(
                    title = stringResource(R.string.dial_compact_title),
                    summary = stringResource(R.string.dial_compact_summary),
                    startAction = { LeadingIcon(AppIcons.notes) },
                    items = compactLabels,
                    selectedIndex = prefs.dialCompactMode,
                    onSelectedIndexChange = { prefs.dialCompactMode = it }
                )
            },
        )

        // 5. 行为
        groupTitle(tBehavior)
        groupCardRows(
            {
                DropdownPreference(
                    title = stringResource(R.string.dial_idle_title),
                    summary = stringResource(R.string.dial_idle_summary),
                    startAction = { LeadingIcon(AppIcons.hourglass) },
                    items = idleLabels,
                    selectedIndex = idleValues.indexOf(prefs.dialIdleMinutes).coerceAtLeast(0),
                    onSelectedIndexChange = { prefs.dialIdleMinutes = idleValues[it] }
                )
            },
            {
                DropdownPreference(
                    title = stringResource(R.string.dial_frame_title),
                    summary = stringResource(R.string.dial_frame_summary),
                    startAction = { LeadingIcon(AppIcons.play) },
                    items = frameLabels,
                    selectedIndex = frameValues.indexOf(prefs.dialFrameMs).coerceAtLeast(0),
                    onSelectedIndexChange = { prefs.dialFrameMs = frameValues[it] }
                )
            },
            {
                SwitchPreference(
                    title = stringResource(R.string.dial_burn_title),
                    summary = stringResource(R.string.dial_burn_summary),
                    checked = prefs.dialBurnIn,
                    startAction = { LeadingIcon(AppIcons.brightness) },
                    onCheckedChange = { prefs.dialBurnIn = it }
                )
            },
        )
    }
}
