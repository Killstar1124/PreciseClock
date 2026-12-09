package com.eta.preciseclock.overlay

/** 后台能力的单一只读快照，供设置页、诊断页和自动同步策略复用。 */
object RuntimeState {
    @Volatile var appVisible: Boolean = false
    @Volatile var overlayServiceAlive: Boolean = false
    @Volatile var overlayVisible: Boolean = false
    @Volatile var islandServiceAlive: Boolean = false
    @Volatile var islandVisible: Boolean = false
    @Volatile var autoSyncEnabled: Boolean = false

    fun resetServices() {
        overlayServiceAlive = false
        overlayVisible = false
        islandServiceAlive = false
        islandVisible = false
    }
}