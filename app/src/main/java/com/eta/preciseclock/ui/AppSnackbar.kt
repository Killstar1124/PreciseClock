package com.eta.preciseclock.ui

// Miuix 自带 Snackbar，比 Toast 更贴设计：跟主题取色、会自动避开底栏。
// 页面里散落的 toast() 调用统一走这里，宿主挂在 ClockShell 的 Scaffold 上。

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarResult

internal object AppSnackbar {
    val state = SnackbarHostState()
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** 宿主是否在场；不在场时调用方退回 Toast，免得消息彻底消失。 */
    var attached by mutableStateOf(false)

    fun show(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        scope.launch {
            val result = state.showSnackbar(message = message, actionLabel = actionLabel)
            // 只有真点了操作按钮才触发回调；单纯超时/滑走关闭不应当成点击。
            if (result == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }
}
