package com.preciseclock.lh.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
// MD3 代理：Material 风格下渲染 Material 3 组件，Miuix 风格下透传原组件
import com.preciseclock.lh.ui.MArrowPreference as ArrowPreference
import com.preciseclock.lh.ui.MSwitchPreference as SwitchPreference
import com.preciseclock.lh.ui.MDropdownPreference as OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val LANG_KEYS = listOf("", "zh", "en")

/**
 * 设置页：主题、配色、底栏、顶栏、缩放、备份都直接在这里调，
 * 不再套一层「主题」二级页（省掉一次多余的跳转）。
 * 校时相关（时间源、同步参数）统一在时间页 → 时间源管理里，不在此重复。
 */
@Composable
fun SettingsPage(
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
    scrollBehavior: ScrollBehavior
) {
    // 两套页面结构不同（LazyColumn vs Column+verticalScroll），无法共用滚动状态对象；
    // 按风格各自把「滚动索引/偏移」记在 rememberSaveable（基元类型，重组和切风格都不丢），
    // 切到另一套再切回来时按保存值原位恢复（痛点 22）。
    // 这些 remember 必须放在 early return 之前，否则条件分支跨越调用会破坏 Compose 的 slot 结构。
    var savedMiuixIndex by rememberSaveable { mutableStateOf(0) }
    var savedMiuixOffset by rememberSaveable { mutableStateOf(0) }
    var savedMaterialScroll by rememberSaveable { mutableStateOf(0f) }

    // Material（Mount）与 tiann/KernelSU 一样走独立的纯 M3 分段卡片页面；
    // Miuix 保持原来的实现，两套完全隔离互不影响。
    if (LocalUiStyle.current == "material") {
        SettingsPageMaterial(
            prefs, onOpenBackup, onOpenPoetry, onOpenTheme, onLanguageChanged,
            onNewRelease, pendingRelease, onAutoCheckChange, autoCheckUpdate, contentPadding,
            initialScroll = savedMaterialScroll,
            onScrollChanged = { savedMaterialScroll = it }
        )
        return
    }
    val miuixListState = rememberLazyListState(
        initialFirstVisibleItemIndex = savedMiuixIndex,
        initialFirstVisibleItemScrollOffset = savedMiuixOffset
    )
    // 离开（重组到 Material 分支）前把最后位置写回保存状态，回来时据此重建 LazyListState。
    // 用 snapshotFlow 观察，避免在组合中直读 @FrequentlyChangingValue（lint FrequentlyChangingValue）。
    LaunchedEffect(miuixListState) {
        snapshotFlow { miuixListState.firstVisibleItemIndex to miuixListState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (index, offset) ->
                savedMiuixIndex = index
                savedMiuixOffset = offset
            }
    }
    val ctx = LocalContext.current
    val scheme = appColors()
    val styles = appTextStyles()
    val languageLabels = listOf(
        stringResource(R.string.language_system),
        stringResource(R.string.language_zh),
        stringResource(R.string.language_en)
    )
    val tAppearance = stringResource(R.string.group_appearance)
    val tData = stringResource(R.string.group_data)
    val tSurvival = stringResource(R.string.group_survival)

    PageList(contentPadding = contentPadding, scrollBehavior = scrollBehavior, listState = miuixListState) {
        groupTitle(tAppearance)
        groupCard {
            ArrowPreference(
                title = stringResource(R.string.settings_theme),
                summary = stringResource(R.string.settings_theme_entry_summary),
                startAction = { LeadingIcon(AppIcons.palette) },
                onClick = onOpenTheme
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.settings_ui_style_title),
                summary = stringResource(R.string.settings_ui_style_summary),
                startAction = { LeadingIcon(AppIcons.layout) },
                items = listOf(
                    stringResource(R.string.settings_ui_style_miuix),
                    stringResource(R.string.settings_ui_style_material),
                ),
                selectedIndex = if (prefs.uiStyle == "material") 1 else 0,
                onSelectedIndexChange = { prefs.uiStyle = if (it == 1) "material" else "miuix" }
            )
            OverlayDropdownPreference(
                title = stringResource(R.string.language_title),
                summary = stringResource(R.string.language_summary),
                startAction = { LeadingIcon(AppIcons.translate) },
                items = languageLabels,
                selectedIndex = LANG_KEYS.indexOf(prefs.appLang).coerceAtLeast(0),
                onSelectedIndexChange = {
                    prefs.appLang = LANG_KEYS[it]
                    // 同步给系统「应用 → 语言」，两处入口不打架
                    com.preciseclock.lh.LocaleHelper.pushToSystem(ctx, prefs.appLang)
                    onLanguageChanged()
                }
            )
        }

        groupTitle(tData)
        groupCard {
            // 更新设置（自动检查开关 + 检查更新入口）从关于页搬到这里。
            UpdateSettingRows(
                knownRelease = pendingRelease,
                onNewRelease = onNewRelease,
                autoCheckUpdate = autoCheckUpdate,
                onAutoCheckChange = onAutoCheckChange,
            )
            ArrowPreference(
                title = stringResource(R.string.home_poetry_title),
                summary = stringResource(R.string.home_poetry_summary),
                startAction = { LeadingIcon(AppIcons.notes) },
                onClick = onOpenPoetry
            )
            ArrowPreference(
                title = stringResource(R.string.route_backup),
                summary = stringResource(R.string.settings_backup_summary),
                startAction = { LeadingIcon(AppIcons.database) },
                onClick = onOpenBackup
            )
        }

        // 运行：后台保活（电池优化 / 自启动），从「显示」页移来。
        groupTitle(tSurvival)
        groupCard {
            SurvivalRowsMiuix()
        }

        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                val themeLabelRes = when (prefs.themeMode) {
                    "light" -> R.string.theme_light
                    "dark" -> R.string.theme_dark
                    else -> R.string.theme_system
                }
                Text(
                    // 开了 Mount 主题时多显示一段后缀：用完整格式串而不是拼接，
                    // 中英文都能各自安排词序（以前把「 · Mount」写死在代码里，中文界面也冒出英文）
                    text = stringResource(
                        if (prefs.monet) R.string.settings_current_theme_mount
                        else R.string.settings_current_theme,
                        stringResource(themeLabelRes)
                    ),
                    style = styles.footnote1,
                    color = scheme.onSurfaceVariantSummary
                )
            }
        }
    }
}
