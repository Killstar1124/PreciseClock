package com.preciseclock.lh.ui

// 后台保活设置行（电池优化白名单 + 自启动），从「显示」页移到设置页的「运行」组。
// 点击逻辑与权限状态共享，Miuix / Material 各自渲染对应风格的行组件。

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import com.preciseclock.lh.R
import com.preciseclock.lh.time.ReminderAlarms

private data class SurvivalActions(
    val batteryOk: Boolean,
    val onBattery: () -> Unit,
    val onAutostart: () -> Unit,
)

@SuppressLint("BatteryLife")
@Composable
private fun rememberSurvivalActions(): SurvivalActions {
    val ctx = LocalContext.current
    var permTick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permTick++
    }
    val batteryOk = remember(permTick) { ReminderAlarms.batteryUnrestricted(ctx) }
    return SurvivalActions(
        batteryOk = batteryOk,
        onBattery = {
            val direct = runCatching {
                launcher.launch(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData("package:${ctx.packageName}".toUri())
                )
            }.isSuccess
            if (!direct) runCatching { launcher.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        },
        onAutostart = {
            runCatching {
                launcher.launch(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.fromParts("package", ctx.packageName, null))
                )
            }
        },
    )
}

/** Miuix 设置页的「运行」组两行。 */
@Composable
internal fun SurvivalRowsMiuix() {
    val a = rememberSurvivalActions()
    MArrowPreference(
        title = stringResource(R.string.about_battery_title),
        summary = if (a.batteryOk) stringResource(R.string.about_battery_on) else stringResource(R.string.about_battery_off),
        startAction = { LeadingIcon(AppIcons.brightness) },
        onClick = a.onBattery,
    )
    MArrowPreference(
        title = stringResource(R.string.about_autostart_title),
        summary = stringResource(R.string.about_autostart_summary),
        startAction = { LeadingIcon(AppIcons.settings) },
        onClick = a.onAutostart,
    )
}

/**
 * Material 设置页的「运行」组：把两行作为同一个 SegmentedColumn 的两个独立项，
 * 共享同一个大圆角容器（第一行上大圆角、第二行下大圆角），而不是两个各自大圆角的小卡片。
 * 点击逻辑与权限状态由 [rememberSurvivalActions] 共享。
 */
@Composable
internal fun survivalRowsMaterial(): List<@Composable () -> Unit> {
    val a = rememberSurvivalActions()
    return listOf(
        {
            com.preciseclock.lh.ui.material.SegmentedListItem(
                onClick = a.onBattery,
                headlineContent = {
                    Text(stringResource(R.string.about_battery_title),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                },
                supportingContent = {
                    Text(if (a.batteryOk) stringResource(R.string.about_battery_on) else stringResource(R.string.about_battery_off))
                },
                leadingContent = { Icon(AppIcons.brightness, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
            )
        },
        {
            com.preciseclock.lh.ui.material.SegmentedListItem(
                onClick = a.onAutostart,
                headlineContent = {
                    Text(stringResource(R.string.about_autostart_title),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                },
                supportingContent = { Text(stringResource(R.string.about_autostart_summary)) },
                leadingContent = { Icon(AppIcons.settings, null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
            )
        },
    )
}

