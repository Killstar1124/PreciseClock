package com.preciseclock.lh.ui

// 检查更新设置项：从关于页搬到设置页（与 KSU 把更新入口放在设置一致）。
// 「检查更新」与「启动时检查更新」合并为一行：点行主体立即检查，行尾开关控制启动时自动检查。
// 检查逻辑与原先 AboutPage.CheckUpdateRow 完全一致。

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.BuildConfig
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Updater
import kotlinx.coroutines.launch

@Composable
private fun updateSummary(checking: Boolean, knownRelease: Updater.Release?): String = when {
    checking -> stringResource(R.string.about_checking)
    knownRelease != null -> stringResource(R.string.about_update_available, knownRelease.tag)
    else -> stringResource(R.string.about_tap_to_check)
}

/** 行尾「有新版本」红点，两套风格共用。 */
@Composable
private fun UpdateDot() {
    val scheme = appColors()
    Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.error))
}

/** 点击「检查更新」的共享逻辑：查 GitHub Releases，比当前版本新就回调弹更新框。 */
@Composable
private fun checkClick(
    onNewRelease: (Updater.Release) -> Unit,
    checking: androidx.compose.runtime.MutableState<Boolean>,
): () -> Unit {
    val ctx = LocalContext.current
    val strRes = LocalResources.current
    val scope = rememberCoroutineScope()
    return {
        if (!checking.value) {
            checking.value = true
            scope.launch {
                try {
                    val res = Updater.latest()
                    checking.value = false
                    val rel = res.getOrNull()
                    if (rel == null) {
                        Toast.makeText(ctx, strRes.getString(R.string.about_update_failed,
                            res.exceptionOrNull()?.message ?: strRes.getString(R.string.about_network_error)), Toast.LENGTH_LONG).show()
                    } else if (Updater.isNewer(rel.tag, BuildConfig.VERSION_NAME)) {
                        onNewRelease(rel)
                    } else {
                        Toast.makeText(ctx, strRes.getString(R.string.about_latest, rel.tag), Toast.LENGTH_LONG).show()
                    }
                } catch (t: Throwable) {
                    checking.value = false
                    Toast.makeText(ctx, strRes.getString(R.string.about_check_error,
                        "${t.javaClass.simpleName}: ${t.message}"), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

/** 自动检查开关的回调：切换后弹一次 Toast 提示开/关。 */
@Composable
private fun autoCheckToggle(onAutoCheckChange: (Boolean) -> Unit): (Boolean) -> Unit {
    val ctx = LocalContext.current
    val onText = stringResource(R.string.auto_check_on)
    val offText = stringResource(R.string.auto_check_off)
    return { on ->
        onAutoCheckChange(on)
        Toast.makeText(ctx, if (on) onText else offText, Toast.LENGTH_SHORT).show()
    }
}

/**
 * Miuix 风格：一行「检查更新」，点行主体立即检查，行尾开关控制启动时自动检查。
 * 用 BasicComponent（非 ArrowPreference），避免行尾多出一个默认箭头。
 */
@Composable
internal fun UpdateSettingRows(
    knownRelease: Updater.Release?,
    onNewRelease: (Updater.Release) -> Unit,
    autoCheckUpdate: Boolean,
    onAutoCheckChange: (Boolean) -> Unit,
) {
    val checking = remember { mutableStateOf(false) }
    val onClick = checkClick(onNewRelease, checking)
    val toggle = autoCheckToggle(onAutoCheckChange)
    MBasicComponent(
        title = stringResource(R.string.about_check_update),
        summary = updateSummary(checking.value, knownRelease),
        startAction = { LeadingIcon(AppIcons.refresh) },
        endActions = {
            if (knownRelease != null) UpdateDot()
            // Miuix 原生开关，与其它设置行一致；BasicComponent 无默认箭头。
            top.yukonga.miuix.kmp.basic.Switch(
                checked = autoCheckUpdate,
                onCheckedChange = toggle,
            )
        },
        onClick = onClick,
    )
}

/**
 * Material 风格：「检查更新」分段行，供「数据」卡片调用。
 * 点行主体立即检查，行尾 ExpressiveSwitch 控制启动时自动检查。
 */
@Composable
internal fun UpdateCheckRow(
    knownRelease: Updater.Release?,
    onNewRelease: (Updater.Release) -> Unit,
    autoCheckUpdate: Boolean,
    onAutoCheckChange: (Boolean) -> Unit,
) {
    val checking = remember { mutableStateOf(false) }
    val onClick = checkClick(onNewRelease, checking)
    val toggle = autoCheckToggle(onAutoCheckChange)
    com.preciseclock.lh.ui.material.SegmentedListItem(
        onClick = onClick,
        headlineContent = {
            Text(stringResource(R.string.about_check_update),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        },
        supportingContent = { Text(updateSummary(checking.value, knownRelease)) },
        leadingContent = { Icon(AppIcons.refresh, contentDescription = null) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (knownRelease != null) UpdateDot()
                // 普通 M3 开关，不带对勾叉号图标，保持简洁。
                androidx.compose.material3.Switch(
                    checked = autoCheckUpdate,
                    onCheckedChange = toggle,
                )
            }
        },
    )
}
