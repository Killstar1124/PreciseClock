package com.preciseclock.lh.ui

// Material（Mount）风格外壳：照 tiann/KernelSU 的 BottomBarMaterial / TopBar 实现。

import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.preciseclock.lh.R

/**
 * Material 版顶栏：与 tiann/KernelSU SettingsMaterial 一致——
 * LargeFlexibleTopAppBar（折叠大标题）+ pinned/exitUntilCollapsed scrollBehavior，
 * windowInsets = safeDrawing.only(Top+Horizontal)，不显式传 colors。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialTopBar(
    title: String,
    onBack: (() -> Unit)?,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    LargeFlexibleTopAppBar(
        title = { Text(text = title) },
        navigationIcon = {
            if (onBack != null) {
                androidx.compose.material3.IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back)
                    )
                }
            }
        },
        actions = actions,
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        scrollBehavior = scrollBehavior,
        // KSU expressiveTopAppBarColors：顶栏与页面同为 surfaceContainer，滚动不变色。
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    )
}

/** Material 底栏图标：选中 filled / 未选中 outlined（与 KSU BottomBarMaterial 一致）。 */
private data class MaterialNavIcon(val filled: ImageVector, val outlined: ImageVector)
private val materialNavIcons = listOf(
    MaterialNavIcon(Icons.Filled.Home, Icons.Outlined.Home),               // 时间
    MaterialNavIcon(Icons.Filled.ViewCarousel, Icons.Outlined.ViewCarousel), // 显示
    MaterialNavIcon(Icons.Filled.Settings, Icons.Outlined.Settings),       // 设置
    MaterialNavIcon(Icons.Filled.Info, Icons.Outlined.Info),               // 关于
)

/**
 * Material 版底栏：与 tiann/KernelSU BottomBarMaterial 一致——
 * ShortNavigationBar（surfaceContainer）、图标+文字、选中 filled / 未选中 outlined。
 */
@Composable
fun MaterialBottomBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    ShortNavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        windowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
        ),
    ) {
        items.forEachIndexed { index, item ->
            val selected = selectedIndex == index
            val icons = materialNavIcons.getOrNull(index)
            ShortNavigationBarItem(
                selected = selected,
                onClick = { if (!selected) onSelect(index) },
                icon = {
                    Icon(
                        imageVector = if (selected) icons?.filled ?: item.icon() else icons?.outlined ?: item.icon(),
                        contentDescription = stringResource(item.labelRes),
                    )
                },
                label = {
                    Text(stringResource(item.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
            )
        }
    }
}
