package com.preciseclock.lh.ui

// Material（Mount）风格设置页：照 tiann/KernelSU 的 SettingsMaterial.kt 实现，
// 使用其 Segmented 分段卡片组件体系（ExpressiveSwitch / 行尾箭头 / 分段圆角）。
// 与 Miuix 设置页完全独立，互不影响。

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.LocaleHelper
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.ui.material.SegmentedColumn
import com.preciseclock.lh.ui.material.SegmentedDropdownItem
import com.preciseclock.lh.ui.material.SegmentedListItem
import com.preciseclock.lh.ui.material.SegmentedSwitchItem
import top.yukonga.miuix.kmp.basic.ScrollBehavior

private val LANG_KEYS = listOf("", "zh", "en")

/** Material 风格设置页：与 KSU 的 SettingsMaterial 同构的分段卡片布局。 */
@Composable
fun SettingsPageMaterial(
    prefs: Prefs,
    onOpenBackup: () -> Unit,
    onOpenPoetry: () -> Unit,
    onOpenTheme: () -> Unit,
    onLanguageChanged: () -> Unit,
    onNewRelease: (com.preciseclock.lh.data.Updater.Release) -> Unit,
    pendingRelease: com.preciseclock.lh.data.Updater.Release?,
    onAutoCheckChange: (Boolean) -> Unit,
    autoCheckUpdate: Boolean,
    contentPadding: PaddingValues,
    /** 切风格前的滚动偏移，回来时原位恢复（痛点 22）。默认 0 保持其它调用方不变。 */
    initialScroll: Float = 0f,
    onScrollChanged: (Float) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scrollState = rememberScrollState()
    // 离开（重组到 Miuix 分支 / 销毁）时把最后偏移写回外部保存状态。
    DisposableEffect(Unit) {
        onDispose { onScrollChanged(scrollState.value.toFloat()) }
    }
    // 首帧布局完成、拿到真实 maxValue 后再滚回保存位置；避免 initial 超出范围被夹掉。
    LaunchedEffect(scrollState.maxValue) {
        if (scrollState.maxValue > 0 && initialScroll > 0f && scrollState.value == 0) {
            scrollState.scrollTo(initialScroll.toInt().coerceAtMost(scrollState.maxValue))
        }
    }
    val languageLabels = listOf(
        stringResource(R.string.language_system),
        stringResource(R.string.language_zh),
        stringResource(R.string.language_en),
    )

    // 与 KSU SettingsMaterial 一致：Column 挂折叠顶栏的 nestedScroll，上滑时大标题收起居中。
    val scrollBehavior = LocalMaterialScrollBehavior.current
    Column(
        modifier = Modifier
            .then(if (scrollBehavior != null) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier)
            // 用外部保存的 ScrollState，切回 Material 时原位恢复（痛点 22）。
            .verticalScroll(scrollState)
            .padding(top = contentPadding.calculateTopPadding())
            .padding(bottom = contentPadding.calculateBottomPadding()),
    ) {
        // 外观：主题 / 界面风格 / Mount 主题（下面按需展开配色选项）
        SegmentedColumn(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
            title = stringResource(R.string.group_appearance),
            content = buildList {
                add {
                    SegmentedListItem(
                        onClick = onOpenTheme,
                        headlineContent = {
                            Text(
                                stringResource(R.string.settings_theme),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        supportingContent = { Text(stringResource(R.string.settings_theme_entry_summary)) },
                        leadingContent = { Icon(AppIcons.palette, null) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                }
                add {
                    SegmentedDropdownItem(
                        icon = AppIcons.layout,
                        title = stringResource(R.string.settings_ui_style_title),
                        summary = stringResource(R.string.settings_ui_style_summary),
                        items = listOf(
                            stringResource(R.string.settings_ui_style_miuix),
                            stringResource(R.string.settings_ui_style_material),
                        ),
                        selectedIndex = if (prefs.uiStyle == "material") 1 else 0,
                        onItemSelected = { prefs.uiStyle = if (it == 1) "material" else "miuix" },
                    )
                }
                add {
                    SegmentedDropdownItem(
                        icon = AppIcons.translate,
                        title = stringResource(R.string.language_title),
                        summary = stringResource(R.string.language_summary),
                        items = languageLabels,
                        selectedIndex = LANG_KEYS.indexOf(prefs.appLang).coerceAtLeast(0),
                        onItemSelected = {
                            prefs.appLang = LANG_KEYS[it]
                            LocaleHelper.pushToSystem(ctx, prefs.appLang)
                            onLanguageChanged()
                        },
                    )
                }
            },
        )

        // 数据：检查更新（含启动时自动检查开关）+ 一言 + 备份，同属一张分段卡片。
        SegmentedColumn(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
            title = stringResource(R.string.group_data),
            content = listOf(
                {
                    UpdateCheckRow(
                        knownRelease = pendingRelease,
                        onNewRelease = onNewRelease,
                        autoCheckUpdate = autoCheckUpdate,
                        onAutoCheckChange = onAutoCheckChange,
                    )
                },
                {
                    SegmentedListItem(
                        onClick = onOpenPoetry,
                        headlineContent = {
                            Text(
                                stringResource(R.string.home_poetry_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        supportingContent = { Text(stringResource(R.string.home_poetry_summary)) },
                        leadingContent = { Icon(AppIcons.notes, null) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                },
                {
                    SegmentedListItem(
                        onClick = onOpenBackup,
                        headlineContent = {
                            Text(
                                stringResource(R.string.route_backup),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        supportingContent = { Text(stringResource(R.string.settings_backup_summary)) },
                        leadingContent = { Icon(AppIcons.database, null) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    )
                },
            ),
        )

        // 运行：后台保活（电池优化 / 自启动），两行放进同一个 SegmentedColumn，
        // 共享 16dp 大圆角外壳，不再拆成两个独立小圆角卡片。
        SegmentedColumn(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
            title = stringResource(R.string.group_survival),
            content = survivalRowsMaterial(),
        )
    }
}
