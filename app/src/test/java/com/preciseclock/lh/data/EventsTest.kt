package com.preciseclock.lh.data

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 事件数据层的纯逻辑护栏。
 *
 * 这些是最容易在无声处出错的点：重复周期被脏数据带偏、备份里的目标时刻越界、
 * 错过多个周期后顺延不回未来。都是纯函数，不需要设备即可回归。
 */
class EventsTest {

    private fun calAt(dayOffset: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    // ---- 重复周期白名单 ----

    @Test
    fun normalizeRepeat_keepsWhitelist() {
        assertEquals(Events.REPEAT_DAILY, Events.normalizeRepeat("daily"))
        assertEquals(Events.REPEAT_WEEKLY, Events.normalizeRepeat("weekly"))
    }

    @Test
    fun normalizeRepeat_toleratesCaseAndSpaces() {
        assertEquals(Events.REPEAT_DAILY, Events.normalizeRepeat("  DAILY "))
        assertEquals(Events.REPEAT_WEEKLY, Events.normalizeRepeat("Weekly"))
    }

    @Test
    fun normalizeRepeat_acceptsWeekdayAndMonthly() {
        assertEquals(Events.REPEAT_WEEKDAY, Events.normalizeRepeat("weekday"))
        assertEquals(Events.REPEAT_MONTHLY, Events.normalizeRepeat("MONTHLY"))
    }

    @Test
    fun normalizeRepeat_fallsBackToNoneOnJunk() {
        // 旧版本/手改备份里的脏值不能被当成 daily 静默顺延
        assertEquals(Events.REPEAT_NONE, Events.normalizeRepeat(null))
        assertEquals(Events.REPEAT_NONE, Events.normalizeRepeat(""))
        assertEquals(Events.REPEAT_NONE, Events.normalizeRepeat("month"))
        assertEquals(Events.REPEAT_NONE, Events.normalizeRepeat("everyday"))
    }

    // ---- 目标时刻范围钳制 ----

    @Test
    fun isValidTarget_rejectsBadValues() {
        assertFalse(Events.isValidTarget(0L))
        assertFalse(Events.isValidTarget(-1L))
        assertFalse(Events.isValidTarget(8_640_000_000_001L))
    }

    @Test
    fun isValidTarget_acceptsRealTimestamps() {
        val now = System.currentTimeMillis()
        assertTrue(Events.isValidTarget(now))
        assertTrue(Events.isValidTarget(1L))
        assertTrue(Events.isValidTarget(8_640_000_000_000L))
    }

    // ---- 重复顺延 ----

    @Test
    fun nextOccurrence_daily_movesToTomorrowSameWallClock() {
        val target = calAt(0, 9, 0)
        val now = calAt(0, 10, 0) // 已经过了 9 点
        val next = Calendar.getInstance().apply { timeInMillis = Events.nextOccurrence(target, Events.REPEAT_DAILY, now) }
        assertEquals(9, next.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, next.get(Calendar.MINUTE))
        // 落在明天同一时刻
        val expected = Calendar.getInstance().apply {
            timeInMillis = target
            add(Calendar.DAY_OF_YEAR, 1)
        }
        assertEquals(expected.get(Calendar.DAY_OF_YEAR), next.get(Calendar.DAY_OF_YEAR))
    }

    @Test
    fun nextOccurrence_daily_skipsMissedCycles() {
        // 目标定在 10 天前，关机十天后重新开机：顺延结果必须落在未来，而不是只加一天
        val target = calAt(-10, 9, 0)
        val now = System.currentTimeMillis()
        val next = Events.nextOccurrence(target, Events.REPEAT_DAILY, now)
        assertTrue("顺延结果应严格大于当前时刻", next > now)
        // 且不超过一个周期
        assertTrue("顺延不应跨过太多天", next - now <= 2L * 24 * 3600 * 1000)
    }

    @Test
    fun nextOccurrence_weekly_movesToNextWeek() {
        val target = calAt(0, 9, 0)
        val now = calAt(0, 10, 0)
        val next = Calendar.getInstance().apply { timeInMillis = Events.nextOccurrence(target, Events.REPEAT_WEEKLY, now) }
        assertEquals(9, next.get(Calendar.HOUR_OF_DAY))
        val expected = Calendar.getInstance().apply {
            timeInMillis = target
            add(Calendar.WEEK_OF_YEAR, 1)
        }
        assertEquals(expected.get(Calendar.WEEK_OF_YEAR), next.get(Calendar.WEEK_OF_YEAR))
        assertEquals(expected.get(Calendar.DAY_OF_WEEK), next.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun nextOccurrence_futureTargetStaysUntouched() {
        // 目标还在未来时不应被提前顺延（调用点只在到点后才会用到它）
        val target = calAt(1, 9, 0)
        val now = System.currentTimeMillis()
        assertTrue(Events.nextOccurrence(target, Events.REPEAT_DAILY, now) > target)
    }

    // ---- 新增周期：工作日 / 每月 ----

    /** 把时间戳挪到指定星期的某天，方便构造周末边界 */
    private fun calAtWeekday(dayOfWeek: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.DAY_OF_WEEK, dayOfWeek)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun nextOccurrence_weekday_skipsWeekend() {
        // 周五 09:00 的目标，到点后必须推到下周一，而不是周六
        val target = calAtWeekday(Calendar.FRIDAY, 9, 0)
        val now = calAtWeekday(Calendar.FRIDAY, 10, 0)
        val next = Calendar.getInstance().apply {
            timeInMillis = Events.nextOccurrence(target, Events.REPEAT_WEEKDAY, now)
        }
        assertEquals(Calendar.MONDAY, next.get(Calendar.DAY_OF_WEEK))
        assertEquals(9, next.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun nextOccurrence_weekday_midweekGoesToNextDay() {
        val target = calAtWeekday(Calendar.MONDAY, 9, 0)
        val now = calAtWeekday(Calendar.MONDAY, 10, 0)
        val next = Calendar.getInstance().apply {
            timeInMillis = Events.nextOccurrence(target, Events.REPEAT_WEEKDAY, now)
        }
        assertEquals(Calendar.TUESDAY, next.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun nextOccurrence_monthly_advancesOneMonth() {
        val target = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = target + 1_000L
        val next = Calendar.getInstance().apply {
            timeInMillis = Events.nextOccurrence(target, Events.REPEAT_MONTHLY, now)
        }
        val expected = Calendar.getInstance().apply { timeInMillis = target }
        expected.add(Calendar.MONTH, 1)
        assertEquals(expected.get(Calendar.MONTH), next.get(Calendar.MONTH))
        assertEquals(expected.get(Calendar.YEAR), next.get(Calendar.YEAR))
    }

    @Test
    fun nextOccurrence_monthly_restoresAnchorAfterShortMonth() {
        // 1/31 月度重复：2 月落到 28/29，但 3 月必须回到 31，不能永久停在 28。
        val target = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 31)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val anchor = 31
        // 从「2/28」这天顺延，带 31 号锚点，应得 3/31
        val febTarget = Calendar.getInstance().apply {
            timeInMillis = target
            set(Calendar.MONTH, Calendar.FEBRUARY)
            set(Calendar.DAY_OF_MONTH, 28)
        }.timeInMillis
        val next = Calendar.getInstance().apply {
            timeInMillis = Events.nextOccurrence(febTarget, Events.REPEAT_MONTHLY, febTarget + 1000L, anchor)
        }
        assertEquals(Calendar.MARCH, next.get(Calendar.MONTH))
        assertEquals(31, next.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun nextOccurrence_monthly_handlesShortMonth() {
        // 1 月 31 日按月重复，落到 2 月时必须是 2 月最后一天，而不是溢出到 3 月
        val target = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 31)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = target + 1_000L
        val next = Calendar.getInstance().apply {
            timeInMillis = Events.nextOccurrence(target, Events.REPEAT_MONTHLY, now)
        }
        assertEquals(Calendar.FEBRUARY, next.get(Calendar.MONTH))
        assertTrue(next.get(Calendar.DAY_OF_MONTH) in 28..29)
    }

    // ---- 提醒提前量 ----

    @Test
    fun clampLead_keepsRange() {
        assertEquals(0, Events.clampLead(-5))
        assertEquals(0, Events.clampLead(0))
        assertEquals(60, Events.clampLead(60))
        assertEquals(Events.MAX_LEAD_MINUTES, Events.clampLead(100_000))
    }

    @Test
    fun remindAt_subtractsLead() {
        val event = ClockEvent(id = "e1", title = "t", targetMillis = 10_000L, leadMinutes = 3)
        assertEquals(10_000L - 3 * 60_000L, Events.remindAt(event))
        val onTime = event.copy(leadMinutes = 0)
        assertEquals(10_000L, Events.remindAt(onTime))
    }

    // ---- 冷启动归一化：重复事件不能因过期而掉激活 ----

    @Test
    fun normalizeOnLoad_keeps_repeating_active_after_period_passed() {
        val now = System.currentTimeMillis()
        val stale = ClockEvent(
            id = "r1",
            title = "每天",
            targetMillis = now - 2 * 24 * 60 * 60_000L,
            active = true,
            repeat = Events.REPEAT_DAILY
        )
        val out = Events.normalizeOnLoad(listOf(stale), now).single()
        assertTrue("重复事件必须保持激活，否则提醒链断掉", out.active)
        assertTrue("必须顺延到未来", out.targetMillis > now)
        // 顺延结果与纯函数一致
        assertEquals(
            Events.nextOccurrence(stale.targetMillis, Events.REPEAT_DAILY, now),
            out.targetMillis
        )
    }

    @Test
    fun normalizeOnLoad_deactivates_expired_one_shot() {
        val now = System.currentTimeMillis()
        val expired = ClockEvent(id = "o1", title = "一次性", targetMillis = now - 60_000L, active = true)
        val out = Events.normalizeOnLoad(listOf(expired), now).single()
        assertFalse(out.active)
        assertEquals(expired.targetMillis, out.targetMillis)
    }

    @Test
    fun normalizeOnLoad_leaves_future_untouched() {
        val now = System.currentTimeMillis()
        val future = ClockEvent(
            id = "f1",
            title = "未来",
            targetMillis = now + 60 * 60_000L,
            active = true,
            repeat = Events.REPEAT_WEEKLY
        )
        val out = Events.normalizeOnLoad(listOf(future), now)
        assertEquals(listOf(future), out)
    }

    // ---- 到点后的顺延基准 ----

    @Test
    fun nextAfterDue_advances_from_fired_occurrence() {
        val now = System.currentTimeMillis()
        val fired = now - 30_000L
        val next = Events.nextAfterDue(fired, Events.REPEAT_DAILY, now)
        assertTrue(next > now)
        assertEquals(Events.nextOccurrence(fired, Events.REPEAT_DAILY, now), next)
    }

    @Test
    fun nextAfterDue_is_idempotent_when_base_is_future() {
        val now = System.currentTimeMillis()
        val future = now + 12 * 60 * 60_000L
        // 重复调用 / 已被 load() 顺延过时传进来的是未来时刻，不能再跳一格
        assertEquals(future, Events.nextAfterDue(future, Events.REPEAT_DAILY, now))
    }

    // ---- 倒计时文案 ----

    @Test
    fun countdownText_expired_isZero() {
        assertEquals("00:00:00", Events.countdownText(9_000L, 10_000L))
        assertEquals("00:00:00", Events.countdownText(10_000L, 10_000L))
    }

    @Test
    fun countdownText_withinDay_formatsHms() {
        val now = 10_000L
        val target = now + 1 * 3_600_000L + 2 * 60_000L + 3_000L
        assertEquals("01:02:03", Events.countdownText(target, now))
    }

    @Test
    fun countdownText_overDay_prefixesDay() {
        val now = 10_000L
        val target = now + 2 * 86_400_000L + 3 * 3_600_000L + 4 * 60_000L + 5_000L
        assertEquals("2 03:04:05", Events.countdownText(target, now))
    }
}
