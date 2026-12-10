package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Test

class SampleStabilityTest {

    @Test
    fun stability_reportsRangesAndCount() {
        val result = SyncSupport.stabilityOf(
            listOf(10L to 20L, 15L to 35L, 8L to 25L)
        )
        assertEquals(7L, result.offsetRangeMs)
        assertEquals(15L, result.rttRangeMs)
        assertEquals(3, result.count)
    }

    @Test
    fun bestSample_usesMinimumRtt() {
        assertEquals(120L to 20L, SyncSupport.bestSample(listOf(100L to 50L, 120L to 20L, 110L to 30L)))
    }

    @Test
    fun noSamples_reportsUnknown() {
        val empty = SyncSupport.stabilityOrEmpty(emptyList())
        assertEquals(0, empty.count)
        assertEquals(SyncQuality.Unknown, SyncSupport.syncQuality(empty, 5))
    }

    @Test
    fun fewerThanThreeSamples_reportsFewSamples() {
        val stability = SyncSupport.stabilityOf(listOf(10L to 20L, 10L to 20L))
        assertEquals(SyncQuality.FewSamples, SyncSupport.syncQuality(stability, 5))
    }

    @Test
    fun narrowOffsetSpread_reportsStable() {
        val stability = SyncSupport.stabilityOf((0 until 5).map { it.toLong() to 20L })
        assertEquals(SyncQuality.Stable, SyncSupport.syncQuality(stability, 5))
    }

    @Test
    fun mediumOffsetSpread_reportsFair() {
        val stability = SyncSupport.stabilityOf(listOf(0L to 20L, 11L to 21L, 22L to 22L))
        assertEquals(SyncQuality.Fair, SyncSupport.syncQuality(stability, 5))
    }

    @Test
    fun wideOffsetSpread_reportsUnstable() {
        val stability = SyncSupport.stabilityOf(listOf(-20L to 20L, 0L to 21L, 20L to 22L))
        assertEquals(SyncQuality.Unstable, SyncSupport.syncQuality(stability, 5))
    }

    @Test
    fun largerTargetStillRequiresThreeValidSamples() {
        val stability = SyncSupport.stabilityOf(listOf(10L to 20L, 11L to 21L))
        assertEquals(SyncQuality.FewSamples, SyncSupport.syncQuality(stability, 3))
    }
}
