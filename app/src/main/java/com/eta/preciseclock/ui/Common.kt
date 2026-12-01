package com.eta.preciseclock.ui

import androidx.compose.foundation.layout.Arrangement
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
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Months
import top.yukonga.miuix.kmp.icon.extended.ScreenMirroring
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 底栏目的地。图标统一用 Regular 字重，与 HyperOS 观感一致 */
data class NavItem(val label: String, val icon: ImageVector)

val MainNav = listOf(
    NavItem("时间", AppIcons.clock),
    NavItem("显示", AppIcons.appWindow),
    NavItem("设置", AppIcons.settings),
    NavItem("关于", AppIcons.info)
)


/** 背景样式（prefs.wallpaper）的可选值 */
val WALLPAPERS = listOf("跟随主题", "浅灰", "深灰", "渐变")

fun wallpaperKey(label: String): String = when (label) {
    "浅灰" -> "gray"
    "深灰" -> "dark"
    "渐变" -> "gradient"
    else -> "theme"
}

fun wallpaperLabel(key: String): String = when (key) {
    "gray" -> "浅灰"
    "dark" -> "深灰"
    "gradient" -> "渐变"
    else -> "跟随主题"
}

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
    // Foundation Saver preserves each pager/route page independently.
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        content()
    }
}

/** 卡片外的分组小标题（SmallTitle 自带上 8dp / 左右 28dp 内边距） */
fun LazyListScope.groupTitle(text: String) {
    item { SmallTitle(text) }
}

/** 一组卡片：外部横向 12dp、底部 12dp 由卡片自己负责，外层不再叠加 spacedBy / Spacer */
fun LazyListScope.groupCard(
    content: @Composable ColumnScope.() -> Unit
) {
    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp),
            content = content
        )
    }
}

/** 纯间隙项（只在需要断开分组时使用，不与卡片自带 12dp 叠加） */
fun LazyListScope.gap(height: Int = 0) {
    item { Spacer(Modifier.height(height.dp)) }
}

/** 行首图标：24dp，跟随主题前景色 */
@Composable
internal fun LeadingIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        tint = MiuixTheme.colorScheme.onSurface
    )
}

/** 同样的位置，换成矢量图（Lucide 图标库，stroke 风格，比 Miuix 线性图标更细） */
@Composable
internal fun LeadingIcon(icon: androidx.compose.ui.graphics.painter.Painter) {
    Icon(
        painter = icon,
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        tint = MiuixTheme.colorScheme.onSurface
    )
}
