package com.eta.preciseclock.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.AppGate
import com.eta.preciseclock.overlay.IslandService
import com.eta.preciseclock.overlay.OverlayController
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ISLAND_ICON_KEYS = listOf("clock", "calendar", "globe", "alarm", "timer", "hourglass", "flag", "custom")

/**
 * 二级页：超级岛。自己的启停开关 + 原生上岛、图标与自定义内容。
 * 与悬浮窗互相独立；岛只在离开本应用后出现，回到应用自动收起。
 */
@Composable
fun IslandPage(
    prefs: Prefs,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val ctx = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val styles = MiuixTheme.textStyles
    val tIsland = stringResource(R.string.group_island)
    val tStyle = stringResource(R.string.group_style)
    val islandIconLabels = listOf(
        stringResource(R.string.island_icon_name_clock),
        stringResource(R.string.island_icon_name_calendar),
        stringResource(R.string.island_icon_name_globe),
        stringResource(R.string.island_icon_name_alarm),
        stringResource(R.string.island_icon_name_timer),
        stringResource(R.string.island_icon_name_hourglass),
        stringResource(R.string.island_icon_name_flag),
        stringResource(R.string.island_icon_name_custom)
    )
    val master = prefs.overlayOn
    val islandModule = remember { hasIslandModule(ctx) }
    val nativeIslandOk = remember { IslandService.nativeSupported(ctx) }
    var reload by remember { mutableStateOf(0) }

    // 选自定义图标：拷贝进应用私有目录，避免重启后没有读外部图片的权限。
    // 文件名带时间戳，不用固定名覆盖：否则路径不变，岛上按路径缓存的旧位图不会刷新。
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val dir = java.io.File(ctx.filesDir, "island")
                dir.mkdirs()
                // 清掉上一张自定义图标，避免目录随换图次数堆积
                dir.listFiles()?.forEach { it.delete() }
                val out = java.io.File(dir, "icon_${System.currentTimeMillis()}.png")
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
                prefs.islandIconPath = out.absolutePath
                prefs.islandIcon = "custom"
                reload++
            }
        }
    }

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior) {
        groupTitle(tIsland)
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.island_enable_title),
                summary = when {
                    AppGate.visible -> stringResource(R.string.island_enable_on)
                    nativeIslandOk && prefs.nativeIsland -> stringResource(R.string.island_enable_system)
                    islandModule -> stringResource(R.string.island_enable_module)
                    else -> stringResource(R.string.island_enable_fallback)
                },
                checked = prefs.islandOn,
                startAction = { LeadingIcon(AppIcons.timer) },
                onCheckedChange = { on ->
                    prefs.islandOn = on
                    OverlayController.apply(ctx)
                }
            )
        }

        groupTitle(tStyle)
        groupCard {
            SwitchPreference(
                title = stringResource(R.string.island_native_title),
                summary = when {
                    !nativeIslandOk -> stringResource(R.string.island_native_unsupported)
                    prefs.nativeIsland -> stringResource(R.string.island_native_on)
                    else -> stringResource(R.string.island_native_off)
                },
                checked = prefs.nativeIsland,
                enabled = nativeIslandOk,
                startAction = { LeadingIcon(AppIcons.type) },
                onCheckedChange = { on ->
                    prefs.nativeIsland = on
                    if (master) {
                        IslandService.stop(ctx)
                        OverlayController.apply(ctx)
                    }
                }
            )

            OverlayDropdownPreference(
                title = stringResource(R.string.island_icon_title),
                summary = when (prefs.islandIcon) {
                    "calendar" -> stringResource(R.string.island_icon_calendar)
                    "globe" -> stringResource(R.string.island_icon_globe)
                    "alarm" -> stringResource(R.string.island_icon_alarm)
                    "timer" -> stringResource(R.string.island_icon_timer)
                    "hourglass" -> stringResource(R.string.island_icon_hourglass)
                    "flag" -> stringResource(R.string.island_icon_flag)
                    "custom" -> stringResource(R.string.island_icon_custom)
                    else -> stringResource(R.string.island_icon_clock)
                },
                startAction = { IslandIconPreview(prefs, reload) },
                items = islandIconLabels,
                selectedIndex = ISLAND_ICON_KEYS.indexOf(prefs.islandIcon).coerceAtLeast(0),
                onSelectedIndexChange = { index ->
                    val key = ISLAND_ICON_KEYS[index]
                    prefs.islandIcon = key
                    reload++
                    if (key == "custom") pickIcon.launch("image/*")
                }
            )

            SwitchPreference(
                title = stringResource(R.string.island_custom_content_title),
                summary = stringResource(R.string.island_custom_content_summary),
                checked = prefs.islandContentOn,
                startAction = { LeadingIcon(AppIcons.edit) },
                onCheckedChange = { prefs.islandContentOn = it }
            )

            if (prefs.islandContentOn) {
                val leftState = remember { TextFieldState(prefs.islandLeftText) }
                LaunchedEffect(leftState) {
                    snapshotFlow { leftState.text.toString() }.collect { prefs.islandLeftText = it }
                }
                val rightState = remember { TextFieldState(prefs.islandRightPattern) }
                LaunchedEffect(rightState) {
                    snapshotFlow { rightState.text.toString() }.collect { prefs.islandRightPattern = it }
                }
                Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 14.dp)) {
                    TextField(
                        state = leftState,
                        label = stringResource(R.string.island_left_label),
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth()
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                    TextField(
                        state = rightState,
                        label = stringResource(R.string.island_right_label),
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(R.string.island_right_hint),
                        style = styles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

/** 行首预览：内置项用 miuix Symbol 线性图标，和页面其它行标题一致；自定义读用户选的图片 */
@Composable
private fun IslandIconPreview(prefs: Prefs, reload: Int) {
    val scheme = MiuixTheme.colorScheme
    val path = prefs.islandIconPath
    val bitmap = remember(prefs.islandIcon, path, reload) {
        if (prefs.islandIcon == "custom" && path.isNotBlank()) {
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        } else null
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    } else {
        val vector = when (prefs.islandIcon) {
            "calendar" -> AppIcons.calendarClock
            "globe" -> AppIcons.globe
            "alarm" -> AppIcons.alarm
            "timer" -> AppIcons.timer
            "hourglass" -> AppIcons.hourglass
            "flag" -> AppIcons.flag
            else -> AppIcons.clock
        }
        Icon(
            imageVector = vector,
            contentDescription = null,
            tint = scheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** 是否装了会拦截通知转超级岛的模块 */
internal fun hasIslandModule(ctx: android.content.Context): Boolean = runCatching {
    ctx.packageManager.getPackageInfo("io.github.hyperisland", 0)
    true
}.getOrDefault(false)
