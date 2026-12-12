package com.lexora.app.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.lexora.app.data.local.datastore.WidgetSchedulePrefs
import com.lexora.app.domain.model.UpdateFrequency
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Schedules periodic widget refresh using WorkManager.
 *
 * Note: WorkManager enforces a minimum interval of 15 minutes for periodic work and
 * delivery is inexact (subject to battery optimizations / doze). The UI communicates this
 * limitation honestly. The "preferred starting time" is honored as an initial delay when
 * possible; subsequent runs follow the requested period.
 */
object WidgetScheduler {

    const val WORK_DISCOVERY = "lexora_discovery_refresh"
    const val WORK_REVISION = "lexora_revision_refresh"
    const val WORK_DISCOVERY_ONCE = "lexora_discovery_refresh_once"
    const val WORK_REVISION_ONCE = "lexora_revision_refresh_once"
    const val KEY_KIND = "kind"
    const val KIND_DISCOVERY = "discovery"
    const val KIND_REVISION = "revision"

    fun scheduleDiscovery(context: Context, prefs: WidgetSchedulePrefs) {
        schedule(context, WORK_DISCOVERY, KIND_DISCOVERY, prefs)
    }

    fun scheduleRevision(context: Context, prefs: WidgetSchedulePrefs) {
        schedule(context, WORK_REVISION, KIND_REVISION, prefs)
    }

    fun refreshDiscoveryNow(context: Context) {
        enqueueOnce(context, WORK_DISCOVERY_ONCE, KIND_DISCOVERY)
    }

    fun refreshRevisionNow(context: Context) {
        enqueueOnce(context, WORK_REVISION_ONCE, KIND_REVISION)
    }

    fun cancelDiscovery(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_DISCOVERY)
    }

    fun cancelRevision(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_REVISION)
    }

    fun rescheduleAll(context: Context, discovery: WidgetSchedulePrefs, revision: WidgetSchedulePrefs) {
        if (discovery.enabled) scheduleDiscovery(context, discovery) else cancelDiscovery(context)
        if (revision.enabled) scheduleRevision(context, revision) else cancelRevision(context)
    }

    private fun schedule(context: Context, uniqueName: String, kind: String, prefs: WidgetSchedulePrefs) {
        if (!prefs.enabled) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName)
            return
        }
        val hours = resolveHours(prefs).coerceAtLeast(1L)
        // WorkManager minimum for periodic is 15 minutes. For sub-15-min requests we clamp.
        val periodMinutes = (hours * 60).coerceAtLeast(15)

        val initialDelayMinutes = computeInitialDelayMinutes(prefs.startHour, prefs.startMinute)

        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(periodMinutes, TimeUnit.MINUTES)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .setInputData(workDataOf(KEY_KIND to kind))
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
            .addTag(uniqueName)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            uniqueName,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    private fun enqueueOnce(context: Context, uniqueName: String, kind: String) {
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInputData(workDataOf(KEY_KIND to kind))
            .addTag(uniqueName)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun resolveHours(prefs: WidgetSchedulePrefs): Long {
        return when (prefs.frequency) {
            UpdateFrequency.CUSTOM -> prefs.customHours.toLong().coerceIn(1L, 168L)
            else -> prefs.frequency.hours ?: 24L
        }
    }

    /**
     * Compute delay until the next occurrence of startHour:startMinute.
     */
    private fun computeInitialDelayMinutes(startHour: Int, startMinute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, startHour.coerceIn(0, 23))
            set(Calendar.MINUTE, startMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!target.after(now)) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        val diffMs = target.timeInMillis - now.timeInMillis
        return (diffMs / (60_000L)).coerceAtLeast(0L)
    }
}
