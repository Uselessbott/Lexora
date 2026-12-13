package com.lexora.app.domain.scheduling

import com.lexora.app.domain.model.UpdateFrequency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class WidgetScheduleTest {

    private val utc: ZoneOffset = ZoneOffset.UTC
    private val minute = 60_000L
    private val hour = 60 * minute

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(utc).toEpochMilli()

    @Test
    fun presetFrequenciesResolveToTheirConfiguredHours() {
        assertEquals(60L, WidgetSchedule.resolveIntervalMinutes(UpdateFrequency.EVERY_1_HOUR, 2))
        assertEquals(180L, WidgetSchedule.resolveIntervalMinutes(UpdateFrequency.EVERY_3_HOURS, 2))
        assertEquals(360L, WidgetSchedule.resolveIntervalMinutes(UpdateFrequency.EVERY_6_HOURS, 2))
        assertEquals(720L, WidgetSchedule.resolveIntervalMinutes(UpdateFrequency.EVERY_12_HOURS, 2))
        assertEquals(1440L, WidgetSchedule.resolveIntervalMinutes(UpdateFrequency.EVERY_24_HOURS, 2))
    }

    @Test
    fun customIntervalUsesCustomHoursAndClampsToValidRange() {
        assertEquals(120L, WidgetSchedule.resolveIntervalMinutes(UpdateFrequency.CUSTOM, 2))
        assertEquals(60L, WidgetSchedule.resolveIntervalMinutes(UpdateFrequency.CUSTOM, 0))
        assertEquals(168L * 60L, WidgetSchedule.resolveIntervalMinutes(UpdateFrequency.CUSTOM, 999))
    }

    @Test
    fun oneHourScheduleStartsAfterOneHourEvenWhenPreferredStartTimeHasPassed() {
        val now = at(2026, 1, 15, 9, 0)
        val next = WidgetSchedule.computeNextRefreshAt(now, 8, 0, 60, utc)
        assertEquals(hour, next - now)
    }

    @Test
    fun threeHourScheduleStartsAfterThreeHoursWhenPreferredStartTimeHasPassed() {
        val now = at(2026, 1, 15, 9, 0)
        val next = WidgetSchedule.computeNextRefreshAt(now, 8, 0, 180, utc)
        assertEquals(3 * hour, next - now)
    }

    @Test
    fun dailyScheduleWaitsForTheNextPreferredStartTime() {
        val now = at(2026, 1, 15, 9, 0)
        val next = WidgetSchedule.computeNextRefreshAt(now, 8, 0, 1440, utc)
        assertEquals(23 * hour, next - now)
    }

    @Test
    fun dailyScheduleUsesPreferredStartTimeWhenItIsSoonerThanTheInterval() {
        val now = at(2026, 1, 15, 7, 0)
        val next = WidgetSchedule.computeNextRefreshAt(now, 8, 0, 1440, utc)
        assertEquals(hour, next - now)
    }

    @Test
    fun firstRefreshUsesStartTimeWhenItIsSoonerThanTheInterval() {
        val now = at(2026, 1, 15, 9, 0)
        val next = WidgetSchedule.computeNextRefreshAt(now, 9, 30, 120, utc)
        assertEquals(30 * minute, next - now)
    }

    @Test
    fun startTimeEqualToNowRollsToTomorrowBeforeClampingToTheInterval() {
        val now = at(2026, 1, 15, 9, 0)
        val next = WidgetSchedule.computeNextRefreshAt(now, 9, 0, 120, utc)
        assertEquals(2 * hour, next - now)
    }

    @Test
    fun nextRefreshAfterFireAdvancesByTheConfiguredInterval() {
        val now = 1_000L
        assertEquals(now + 180 * minute, WidgetSchedule.nextRefreshAfterFire(now, 180))
    }

    @Test
    fun storedTimestampIsValidOnlyWithinOneConfiguredInterval() {
        val now = at(2026, 1, 15, 9, 0)
        assertFalse(WidgetSchedule.isStoredNextRefreshValid(0L, now, 60))
        assertTrue(WidgetSchedule.isStoredNextRefreshValid(now - 1, now, 60))
        assertTrue(WidgetSchedule.isStoredNextRefreshValid(now + 45 * minute, now, 60))
        assertTrue(WidgetSchedule.isStoredNextRefreshValid(now + hour, now, 60))
        assertFalse(WidgetSchedule.isStoredNextRefreshValid(now + hour + 1, now, 60))
        // A timestamp from a 24-hour schedule is stale after switching to 1 hour.
        assertFalse(WidgetSchedule.isStoredNextRefreshValid(now + 3 * hour, now, 60))
    }

    @Test
    fun dueLogicTreatsMissingPastAndNearTimestampsAsDue() {
        val now = at(2026, 1, 15, 9, 0)
        assertTrue(WidgetSchedule.isDue(0L, now))
        assertTrue(WidgetSchedule.isDue(now - 1, now))
        assertTrue(WidgetSchedule.isDue(now + 30_000L, now))
        assertFalse(WidgetSchedule.isDue(now + 2 * minute, now))
    }

    @Test
    fun countdownLabelsShowHoursAndMinutes() {
        val now = at(2026, 1, 15, 9, 0)
        assertEquals("Paused", WidgetSchedule.formatNextRefreshLabel(false, now + hour, now))
        assertEquals("Not scheduled", WidgetSchedule.formatNextRefreshLabel(true, 0L, now))
        assertEquals("Due now", WidgetSchedule.formatNextRefreshLabel(true, now - 1, now))
        assertEquals("Next in 45m", WidgetSchedule.formatNextRefreshLabel(true, now + 45 * minute, now))
        assertEquals("Next in 1h 23m", WidgetSchedule.formatNextRefreshLabel(true, now + (83 * minute), now))
        assertEquals("Next in 2d 3h", WidgetSchedule.formatNextRefreshLabel(true, now + 51 * hour, now))
        assertEquals("1h", WidgetSchedule.formatRemaining(59 * minute + 30_000L))
    }

    @Test
    fun frequencyNamesRoundTripAndUnknownValuesFallBackTo24Hours() {
        UpdateFrequency.entries.forEach { frequency ->
            assertEquals(frequency, UpdateFrequency.fromName(frequency.name))
        }
        assertEquals(UpdateFrequency.EVERY_24_HOURS, UpdateFrequency.fromName(null))
        assertEquals(UpdateFrequency.EVERY_24_HOURS, UpdateFrequency.fromName("not-a-frequency"))
    }
}
