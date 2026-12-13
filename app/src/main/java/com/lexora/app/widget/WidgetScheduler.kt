package com.lexora.app.widget

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.lexora.app.data.local.datastore.LexoraPreferences
import com.lexora.app.data.local.datastore.WidgetSchedulePrefs
import com.lexora.app.domain.scheduling.WidgetSchedule
import java.util.concurrent.TimeUnit

/**
 * Schedules periodic widget refresh using WorkManager.
 *
 * WorkManager periodic work is inexact and enforces a minimum interval of 15 minutes
 * (Android/OEM battery optimizations may delay it further). The persisted
 * [WidgetSchedulePrefs.nextRefreshAt] timestamp is the intended time; it is used for the
 * countdown and is never recomputed from the frequency on a mere redraw.
 *
 * Unique work names are separate for Discovery and Revision, so changing one schedule
 * cannot cancel or reschedule the other.
 */
object WidgetScheduler {

    const val WORK_DISCOVERY = "lexora_discovery_refresh"
    const val WORK_REVISION = "lexora_revision_refresh"
    const val KEY_KIND = "kind"
    const val KIND_DISCOVERY = "discovery"
    const val KIND_REVISION = "revision"

    /**
     * Apply a user-initiated Discovery schedule change. Always cancels/re-enqueues the
     * Discovery work and recomputes its next-refresh timestamp.
     */
    suspend fun scheduleDiscovery(
        context: Context,
        prefsRepo: LexoraPreferences,
        prefs: WidgetSchedulePrefs
    ) {
        applySchedule(
            context = context,
            uniqueName = WORK_DISCOVERY,
            kind = KIND_DISCOVERY,
            prefsRepo = prefsRepo,
            prefs = prefs,
            discovery = true,
            resetSchedule = true
        )
    }

    /** Apply a user-initiated Revision schedule change. */
    suspend fun scheduleRevision(
        context: Context,
        prefsRepo: LexoraPreferences,
        prefs: WidgetSchedulePrefs
    ) {
        applySchedule(
            context = context,
            uniqueName = WORK_REVISION,
            kind = KIND_REVISION,
            prefsRepo = prefsRepo,
            prefs = prefs,
            discovery = false,
            resetSchedule = true
        )
    }

    /**
     * Ensure scheduling exists without resetting an already-running schedule.
     * Used on app start and after reboot so opening the app does not restart the countdown.
     */
    suspend fun ensureDiscovery(
        context: Context,
        prefsRepo: LexoraPreferences,
        prefs: WidgetSchedulePrefs
    ) {
        applySchedule(
            context = context,
            uniqueName = WORK_DISCOVERY,
            kind = KIND_DISCOVERY,
            prefsRepo = prefsRepo,
            prefs = prefs,
            discovery = true,
            resetSchedule = false
        )
    }

    /** Ensure scheduling exists without resetting an already-running schedule. */
    suspend fun ensureRevision(
        context: Context,
        prefsRepo: LexoraPreferences,
        prefs: WidgetSchedulePrefs
    ) {
        applySchedule(
            context = context,
            uniqueName = WORK_REVISION,
            kind = KIND_REVISION,
            prefsRepo = prefsRepo,
            prefs = prefs,
            discovery = false,
            resetSchedule = false
        )
    }

    suspend fun cancelDiscovery(context: Context, prefsRepo: LexoraPreferences) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_DISCOVERY)
        prefsRepo.setDiscoveryNextRefreshAt(0L)
    }

    suspend fun cancelRevision(context: Context, prefsRepo: LexoraPreferences) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_REVISION)
        prefsRepo.setRevisionNextRefreshAt(0L)
    }

    /** App-start / boot reconciliation. Disabled widgets are cancelled, not rescheduled. */
    suspend fun rescheduleAll(
        context: Context,
        prefsRepo: LexoraPreferences,
        discovery: WidgetSchedulePrefs,
        revision: WidgetSchedulePrefs
    ) {
        if (discovery.enabled) {
            ensureDiscovery(context, prefsRepo, discovery)
        } else {
            cancelDiscovery(context, prefsRepo)
        }
        if (revision.enabled) {
            ensureRevision(context, prefsRepo, revision)
        } else {
            cancelRevision(context, prefsRepo)
        }
    }

    private suspend fun applySchedule(
        context: Context,
        uniqueName: String,
        kind: String,
        prefsRepo: LexoraPreferences,
        prefs: WidgetSchedulePrefs,
        discovery: Boolean,
        resetSchedule: Boolean
    ) {
        if (!prefs.enabled) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName)
            persistNextRefresh(prefsRepo, discovery, prefs.nextRefreshAt, 0L)
            return
        }

        val now = System.currentTimeMillis()
        val intervalMinutes = WidgetSchedule.resolveIntervalMinutes(
            frequency = prefs.frequency,
            customHours = prefs.customHours
        )

        // A user change resets the phase. A mere app/boot start keeps the existing
        // timestamp so the countdown does not jump back to a full interval. A missing or
        // stale timestamp (old install, or a value longer than the configured interval)
        // is recomputed and the WorkManager request is replaced so old timing cannot win.
        val keepStoredTimestamp = !resetSchedule && WidgetSchedule.isStoredNextRefreshValid(
            nextRefreshAt = prefs.nextRefreshAt,
            nowMillis = now,
            intervalMinutes = intervalMinutes
        )
        val nextRefreshAt = if (keepStoredTimestamp) {
            prefs.nextRefreshAt
        } else {
            WidgetSchedule.computeNextRefreshAt(
                nowMillis = now,
                startHour = prefs.startHour,
                startMinute = prefs.startMinute,
                intervalMinutes = intervalMinutes
            )
        }
        persistNextRefresh(prefsRepo, discovery, prefs.nextRefreshAt, nextRefreshAt)

        val initialDelayMinutes = ((nextRefreshAt - now).coerceAtLeast(0L) + 59_999L) / 60_000L
        val existingPolicy = if (keepStoredTimestamp) {
            ExistingPeriodicWorkPolicy.KEEP
        } else {
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
        }

        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
            intervalMinutes,
            TimeUnit.MINUTES
        )
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .setInputData(workDataOf(KEY_KIND to kind))
            .addTag(uniqueName)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            uniqueName,
            existingPolicy,
            request
        )
    }

    private suspend fun persistNextRefresh(
        prefsRepo: LexoraPreferences,
        discovery: Boolean,
        current: Long,
        next: Long
    ) {
        if (current == next) return
        if (discovery) {
            prefsRepo.setDiscoveryNextRefreshAt(next)
        } else {
            prefsRepo.setRevisionNextRefreshAt(next)
        }
    }
}
