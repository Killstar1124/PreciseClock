package com.eta.preciseclock.ui

// 上游出处：compose-miuix-ui/miuix 仓库
//   example/shared/src/commonMain/kotlin/component/liquid/LiquidGlassNavigationBar.kt
// 该文件头注释：Adapted from Kyant0/AndroidLiquidGlass (Apache 2.0)。
// KernelSU 的 FloatingBottomBar.kt 同样是这份示例的移植版。
// 这里不再自行改写实现，直接原样使用同一份源码（见 ui/liquid 包），
// 从而保证胶囊层级、材质、边缘高光与动画和 KernelSU 完全同源。

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.eta.preciseclock.ui.liquid.IosLiquidGlassNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.blur.LayerBackdrop

/**
 * iOS 26 / 液态玻璃悬浮底栏。
 *
 * [backdrop] 必须是 miuix 的 [LayerBackdrop]（即页面上挂了 layerBackdrop 的那一个），
 * 这样胶囊采样到的就是真实页面内容；[blurEnabled] 关闭时整条底栏退回实色。
 */
@Composable
fun LiquidGlassBottomBar(
    backdrop: LayerBackdrop?,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    blurEnabled: Boolean,
    /** 折射强度：0 只保留模糊（省电档），1 为上游完整液态参数 */
    intensity: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val items = MainNav.map { NavigationItem(icon = it.icon(), label = stringResource(it.labelRes)) }
    IosLiquidGlassNavigationBar(
        items = items,
        selectedIndex = selectedIndex,
        onItemClick = onSelect,
        backdrop = backdrop,
        isBlurActive = blurEnabled,
        intensity = intensity,
        modifier = modifier.fillMaxWidth(),
    )
}
