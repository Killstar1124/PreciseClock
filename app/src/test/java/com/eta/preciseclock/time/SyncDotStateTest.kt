package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Test

/** 悬浮窗米粒状态点档位：打开即抢时，状态提示不能喧宾夺主。 */
class SyncDotStateTest {

    private val now = 1_800_000_000_000L

    @Test
    fun normal_isHidden() {
        assertEquals(
            SyncSupport.DotState.Hidden,
            SyncSupport.dotState(syncing = false, hasError = false, lastSyncAt = now - 1000L, nowMs = now)
        )
    }

    @Test
    fun neverSynced_isHidden() {
        assertEquals(
            SyncSupport.DotState.Hidden,
            SyncSupport.dotState(syncing = false, hasError = false, lastSyncAt = 0L, nowMs = now)
        )
    }

    @Test
    fun syncing_takesPriorityOverError() {
        assertEquals(
            SyncSupport.DotState.Syncing,
            SyncSupport.dotState(syncing = true, hasError = true, lastSyncAt = 0L, nowMs = now)
        )
    }

    @Test
    fun failedShowsFailed() {
        assertEquals(
            SyncSupport.DotState.Failed,
            SyncSupport.dotState(syncing = false, hasError = true, lastSyncAt = now - 1000L, nowMs = now)
        )
    }

    @Test
    fun staleShowsStale() {
        assertEquals(
            SyncSupport.DotState.Stale,
            SyncSupport.dotState(
                syncing = false, hasError = false,
                lastSyncAt = now - 7 * 60 * 60 * 1000L, nowMs = now
            )
        )
    }

    @Test
    fun errorTakesPriorityOverStale() {
        assertEquals(
            SyncSupport.DotState.Failed,
            SyncSupport.dotState(
                syncing = false, hasError = true,
                lastSyncAt = now - 7 * 60 * 60 * 1000L, nowMs = now
            )
        )
    }
}
