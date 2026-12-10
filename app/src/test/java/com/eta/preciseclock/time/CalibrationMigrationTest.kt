package com.eta.preciseclock.time

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 旧格式校准数据的换算。
 *
 * 1.61 之前，offset 存的是「含半程补偿」的结果；之后改存不含补偿的原始值。
 * 不换算的话，老用户升级后 offset 里还带着旧补偿，再叠加一次就快了半个 RTT——
 * 这正是「感觉时间不准」的来源之一。
 */
class CalibrationMigrationTest {

    /** 旧值 3950（含补偿）、rtt 100 → 换算后应为 3900（不含补偿）。 */
    @Test
    fun legacyOffset_drops_halfRtt() {
        assertEquals(3900L, SyncSupport.migrateLegacyOffset(3950L, 100L))
    }

    /** rtt 为 0（系统源）时数值不变。 */
    @Test
    fun zeroRtt_isUnchanged() {
        assertEquals(1234L, SyncSupport.migrateLegacyOffset(1234L, 0L))
    }

    /** 负偏移也要正确换算。 */
    @Test
    fun negativeOffset_isHandledCorrectly() {
        assertEquals(-1050L, SyncSupport.migrateLegacyOffset(-1000L, 100L))
    }

    /** 换算后再叠加一次补偿，应回到旧值——说明「旧值 = 新值 + rtt/2」这个关系成立。 */
    @Test
    fun migration_thenCompensation_roundTripsToLegacyValue() {
        val legacy = 3950L
        val migrated = SyncSupport.migrateLegacyOffset(legacy, 100L)
        assertEquals(legacy, migrated + 100L / 2)
    }

    /**
     * 迁移后的值 + 补偿 = 正确总偏移，与 OffsetCompensationTest 口径一致。
     */
    @Test
    fun migratedValue_plusCompensation_matchesCorrectTotal() {
        val legacy = 3950L                       // 旧版本存下的值
        val migrated = SyncSupport.migrateLegacyOffset(legacy, 100L)   // 3900
        val extra = SyncSupport.effectiveOffset(0L, 100L, compensateHalfRtt = true, isNtp = false) // 50
        assertEquals(3950L, migrated + extra)
    }
}
