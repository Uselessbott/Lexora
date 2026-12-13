package com.lexora.app.domain.scheduling

import com.lexora.app.domain.model.UpdateFrequency
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Pure scheduling math for the home-screen widgets.
 *
 * WorkManager cannot deliver exact alarms, so these helpers compute the *intended* next
 * refresh time. The widget countdown is derived from the persisted timestamp, never from
 * the frequency alone, so redrawing a widget cannot silently jump it back to "24 hours".
 */
object WidgetSchedule {

    /** WorkManager's minimum period for periodic work. */
    const val MIN_INTERVAL_MINUTES = 15L

    /** Custom intervals are limited to one week. */
    const val MAX_CUSTOM_HOURS = 168

    /**
     * A worker that runs up to this much before its persisted next-refresh time is treated
     * as a scheduled tick. This also makes retries after a partially successful tick
     * idempotent (the timestamp has already moved forward).
     */
    const val EARLY_TOLERANCE_MS = 60 * 1000L

    /** Resolve the configured interval, clamping to WorkManager's 15-minute minimum. */
    fun resolveIntervalMinutes(frequency: UpdateFrequency, customHours: Int): Long {
        val rawMinutes = when (frequency) {
            UpdateFrequency.CUSTOM -> customHours.coerceIn(1, MAX_CUSTOM_HOURS).toLong() * 60L
            else -> (frequency.hours ?: 24L) * 60L
        }
        return rawMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES)
    }

    /**
     * Minutes until the first refresh.
     *
     * The first refresh happens at the earlier of:
     *  - the next occurrence of the preferred start time, or
     *  - one full configured interval from now.
     *
     * This prevents a "every 1 hour" schedule from waiting until tomorrow morning just
     * because the preferred start time has already passed today.
     */
    fun computeFirstDelayMinutes(
        nowMillis: Long,
        startHour: Int,
        startMinute: Int,
        intervalMinutes: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeInterval = intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES)
        val now = Instant.ofEpochMilli(nowMillis)
        val zonedNow = now.atZone(zoneId)

        var nextStart = zonedNow.toLocalDate()
            .atTime(startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))
            .atZone(zoneId)
        if (!nextStart.toInstant().isAfter(now)) {
            nextStart = nextStart.plusDays(1)
        }

        val untilStartMinutes = ceilToMinutes(Duration.between(now, nextStart.toInstant()))
        return minOf(untilStartMinutes, safeInterval).coerceAtLeast(0L)
    }

    /** Epoch millis of the intended first refresh. */
    fun computeNextRefreshAt(
        nowMillis: Long,
        startHour: Int,
        startMinute: Int,
        intervalMinutes: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val delayMinutes = computeFirstDelayMinutes(
            nowMillis = nowMillis,
            startHour = startHour,
            startMinute = startMinute,
            intervalMinutes = intervalMinutes,
            zoneId = zoneId
        )
        return nowMillis + delayMinutes * 60_000L
    }

    /** The intended timestamp after a scheduled refresh has actually completed. */
    fun nextRefreshAfterFire(nowMillis: Long, intervalMinutes: Long): Long {
        val safeInterval = intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES)
        return nowMillis + safeInterval * 60_000L
    }

    /**
     * A stored timestamp can be trusted only when it is no further away than one configured
     * interval. Anything beyond that belongs to an older/longer schedule and must be
     * recomputed (for example after upgrading from the old 24-hour-only implementation).
     * Past timestamps stay valid because they simply mean "due now".
     */
    fun isStoredNextRefreshValid(
        nextRefreshAt: Long,
        nowMillis: Long,
        intervalMinutes: Long
    ): Boolean {
        if (nextRefreshAt <= 0L) return false
        val safeInterval = intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES)
        return nextRefreshAt <= nowMillis + safeInterval * 60_000L
    }

    /**
     * Whether a worker tick should rotate the widget selection.
     *
     * A missing timestamp (0) is treated as due so upgrades/first runs are not stuck.
     */
    fun isDue(
        nextRefreshAt: Long,
        nowMillis: Long,
        earlyToleranceMs: Long = EARLY_TOLERANCE_MS
    ): Boolean {
        if (nextRefreshAt <= 0L) return true
        return nowMillis + earlyToleranceMs >= nextRefreshAt
    }

    /** Label shown on the widget, e.g. "Next in 3h 12m". */
    fun formatNextRefreshLabel(enabled: Boolean, nextRefreshAt: Long, nowMillis: Long): String {
        if (!enabled) return "Paused"
        if (nextRefreshAt <= 0L) return "Not scheduled"
        val remaining = nextRefreshAt - nowMillis
        return if (remaining <= 0L) "Due now" else "Next in ${formatRemaining(remaining)}"
    }

    /** Formats a duration as days/hours/minutes, keeping the most useful two units. */
    fun formatRemaining(remainingMillis: Long): String {
        if (remainingMillis <= 0L) return "0m"
        val totalMinutes = ceilToMinutes(Duration.ofMillis(remainingMillis))
        val days = totalMinutes / (24L * 60L)
        val hours = (totalMinutes % (24L * 60L)) / 60L
        val minutes = totalMinutes % 60L
        return when {
            days > 0L && hours > 0L -> "${days}d ${hours}h"
            days > 0L -> "${days}d"
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    private fun ceilToMinutes(duration: Duration): Long {
        val millis = duration.toMillis()
        return if (millis <= 0L) 0L else (millis + 59_999L) / 60_000L
    }
}
