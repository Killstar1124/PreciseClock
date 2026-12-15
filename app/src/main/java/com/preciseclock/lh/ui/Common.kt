package com.preciseclock.lh.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import com.preciseclock.lh.R
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Material 顶栏的折叠滚动行为：由 ClockPageFrame 创建并下发，
 * PageList 在 Material 风格下挂到 LazyColumn 上，让 LargeFlexibleTopAppBar 能折叠。
 * Miuix 风格不用它。
 */
val LocalMaterialScrollBehavior = androidx.compose.runtime.staticCompositionLocalOf<
    androidx.compose.material3.TopAppBarScrollBehavior?
> { null }

/**
 * 当前这一页是否是用户正在看的那一页。
 * 分页会同时保留相邻页的组合，需要逐帧刷新的页面（时间页的毫秒）据此停掉空转。
 */
val LocalPageActive = androidx.compose.runtime.compositionLocalOf { true }

/** 底栏目的地。图标在渲染时按当前图标集懒解析，切换图标集后随重建刷新 */
data class NavItem(@StringRes val labelRes: Int, val icon: () -> ImageVector)

val MainNav = listOf(
    NavItem(R.string.nav_time) { AppIcons.pptNotes },
    NavItem(R.string.nav_display) { AppIcons.screenMirroring },
    NavItem(R.string.nav_settings) { AppIcons.settings },
    NavItem(R.string.nav_about) { AppIcons.error2 }
)


/** 背景样式（prefs.wallpaper）的内部键；显示名由资源按顺序映射 */
internal val WALLPAPER_KEYS = listOf("theme", "gray", "dark", "gradient")

/**
 * 页面唯一的纵向滚动容器。
 *
 * 顶栏由每个页面自己的 ClockPageFrame 持有；这里只把 innerPadding 一次性交给
 * LazyColumn 的 contentPadding，并挂上同一个 [ScrollBehavior] 的 nestedScrollConnection。
 * 内容因此会滚到顶栏与底栏之下，供毛玻璃层采样。
 */
@Composable
fun PageList(
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    listState: androidx.compose.foundation.lazy.LazyListState =
        androidx.compose.foundation.lazy.rememberLazyListState(),
    content: LazyListScope.() -> Unit
) {
    // Material 用 M3 的可折叠顶栏（LargeFlexibleTopAppBar），挂 M3 的 nestedScroll；
    // Miuix 顶栏靠自己的 ScrollBehavior 折叠。两套各自挂各自的连接，不混用。
    val material = LocalUiStyle.current == "material"
    val materialScroll = LocalMaterialScrollBehavior.current
    // Foundation Saver preserves each pager/route page independently.
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .then(
                if (material && materialScroll != null) {
                    Modifier.nestedScroll(materialScroll.nestedScrollConnection)
                } else if (!material) {
                    Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                } else Modifier
            ),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        content()
    }
}

/** 卡片外的分组小标题（SmallTitle 自带上 8dp / 左右 28dp 内边距） */
fun LazyListScope.groupTitle(text: String) {
    item {
        if (LocalUiStyle.current == "material") {
            androidx.compose.material3.Text(
                text = text,
                style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp)
            )
        } else {
            SmallTitle(text)
        }
    }
}

/** 一组卡片：外部横向 12dp、底部 12dp 由卡片自己负责，外层不再叠加 spacedBy / Spacer */
fun LazyListScope.groupCard(
    content: @Composable ColumnScope.() -> Unit
) {
    item {
        if (LocalUiStyle.current == "material") {
            // 与 KSU SegmentedColumn 一致：同一类设置项在一张连续卡片里，
            // 卡片 surfaceBright + 16dp 圆角，内部行透明、行间 2dp 轻缝。
            // 组与组之间由卡片自身 bottom padding 分开。
            androidx.compose.material3.Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceBright,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    content = content
                )
            }
        } else {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
                content = content
            )
        }
    }
}

/** 纯间隙项（只在需要断开分组时使用，不与卡片自带 12dp 叠加） */
fun LazyListScope.gap(height: Int = 0) {
    item { Spacer(Modifier.height(height.dp)) }
}

/** 行首图标：Material 下按 KSU 走 24dp + onSurfaceVariant，Miuix 下保留原 26dp */
@Composable
internal fun LeadingIcon(icon: ImageVector) {
    val material = LocalUiStyle.current == "material"
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(if (material) 24.dp else 26.dp),
        tint = if (material)
            androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
        else MiuixTheme.colorScheme.onSurface
    )
}

/** 同样的位置，换成矢量图；尺寸与配色规则同上 */
@Composable
internal fun LeadingIcon(icon: androidx.compose.ui.graphics.painter.Painter) {
    val material = LocalUiStyle.current == "material"
    Icon(
        painter = icon,
        contentDescription = null,
        modifier = Modifier.size(if (material) 24.dp else 26.dp),
        tint = if (material)
            androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
        else MiuixTheme.colorScheme.onSurface
    )
}

/**
 * 分段卡片（List 形式）：与设置页用的 KSU SegmentedColumn 完全同一套机制——
 * 一张连续卡片内，首行上圆角、末行下圆角、中间 4dp，行间细缝。
 * Material 下用它替代普通 [groupCard]，让所有页面与设置页观感一致；
 * Miuix 下退回普通 Card 平铺。
 */
fun LazyListScope.groupCardRows(
    vararg rows: @Composable () -> Unit
) {
    item {
        if (LocalUiStyle.current == "material") {
            com.preciseclock.lh.ui.material.SegmentedColumn(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
                content = rows.toList(),
            )
        } else {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rows.forEach { it() }
                }
            }
        }
    }
}

/**
 * 自定义内容的分段卡片：给首页时间区这类「不是 preference 行」的内容用。
 * 每段自带 surfaceBright 底色，首段上圆角 / 末段下圆角 / 中间 4dp，段间 2dp 细缝，
 * 与其它页面的 SegmentedColumn 观感完全一致。Miuix 下退回独立卡片。
 */
fun LazyListScope.groupCardCustomRows(
    vararg rows: @Composable () -> Unit
) {
    item {
        if (LocalUiStyle.current == "material") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                rows.forEachIndexed { index, row ->
                    val shape = androidx.compose.foundation.shape.RoundedCornerShape(
                        topStart = if (index == 0) 16.dp else 4.dp,
                        topEnd = if (index == 0) 16.dp else 4.dp,
                        bottomStart = if (index == rows.lastIndex) 16.dp else 4.dp,
                        bottomEnd = if (index == rows.lastIndex) 16.dp else 4.dp,
                    )
                    androidx.compose.material3.Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = shape,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceBright,
                    ) { row() }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { row ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    ) { row() }
                }
            }
        }
    }
}
