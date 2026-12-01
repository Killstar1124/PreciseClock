package com.eta.preciseclock.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.eta.preciseclock.R
import com.eta.preciseclock.data.Prefs
import com.eta.preciseclock.overlay.AppGate
import com.eta.preciseclock.overlay.IslandService
import com.eta.preciseclock.overlay.OverlayController
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ISLAND_ICON_LABELS = listOf("时钟", "日历", "地球", "自定义图标")
private val ISLAND_ICON_KEYS = listOf("clock", "calendar", "globe", "custom")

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
    val master = prefs.overlayOn
    val islandModule = remember { hasIslandModule(ctx) }
    val nativeIslandOk = remember { IslandService.nativeSupported(ctx) }
    var reload by remember { mutableStateOf(0) }

    // 选自定义图标：拷贝进应用私有目录，避免重启后没有读外部图片的权限
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val dir = java.io.File(ctx.filesDir, "island")
                dir.mkdirs()
                val out = java.io.File(dir, "icon.png")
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
        groupTitle("超级岛")
        groupCard {
            SwitchPreference(
                title = "启用超级岛",
                summary = when {
                    AppGate.visible -> "已开启：离开本应用后出现，回到这里自动收起"
                    nativeIslandOk && prefs.nativeIsland -> "正在超级岛显示（系统自己绘制）"
                    islandModule -> "已交给 HyperIsland 模块，需在模块里勾选本应用"
                    else -> "本机没有开放焦点通知，只会显示一条常驻通知"
                },
                checked = prefs.islandOn,
                startAction = { LeadingIcon(AppIcons.timer) },
                onCheckedChange = { on ->
                    prefs.islandOn = on
                    OverlayController.apply(ctx)
                }
            )
        }

        groupTitle("岛样式")
        groupCard {
            SwitchPreference(
                title = "原生上岛",
                summary = when {
                    !nativeIslandOk -> "本机没有开放焦点通知，只能走模块或普通通知"
                    prefs.nativeIsland -> "由系统直接绘制，刷新更快"
                    else -> "交给 HyperIsland 等模块处理"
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
                title = "通知图标样式",
                summary = when (prefs.islandIcon) {
                    "calendar" -> "日历图标"
                    "globe" -> "地球图标"
                    "custom" -> "使用自己选的图片"
                    else -> "时钟图标"
                },
                startAction = { IslandIconPreview(prefs, reload) },
                items = ISLAND_ICON_LABELS,
                selectedIndex = ISLAND_ICON_KEYS.indexOf(prefs.islandIcon).coerceAtLeast(0),
                onSelectedIndexChange = { index ->
                    val key = ISLAND_ICON_KEYS[index]
                    prefs.islandIcon = key
                    reload++
                    if (key == "custom") pickIcon.launch("image/*")
                }
            )

            SwitchPreference(
                title = "自定义通知内容",
                summary = "左侧填文字，右侧填时间格式；右侧留空则跟随「时间格式」那串",
                checked = prefs.islandContentOn,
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
                        label = "左侧文字（图标旁）",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth()
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                    TextField(
                        state = rightState,
                        label = "右侧时间格式（留空跟随时间格式）",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "右侧留空 = 跟随「时间格式」。岛上只显示到秒，毫秒会被自动去掉；固定文字用英文单引号包住，例：'距开抢' HH:mm:ss",
                        style = styles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

/** 行首的小预览图：内置三张用 drawable，自定义读用户选的文件 */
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
        val res = when (prefs.islandIcon) {
            "calendar" -> R.drawable.ic_island_calendar
            "globe" -> R.drawable.ic_island_globe
            else -> R.drawable.ic_island_clock
        }
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(scheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(res),
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** 是否装了会拦截通知转超级岛的模块 */
internal fun hasIslandModule(ctx: android.content.Context): Boolean = runCatching {
    ctx.packageManager.getPackageInfo("io.github.hyperisland", 0)
    true
}.getOrDefault(false)
