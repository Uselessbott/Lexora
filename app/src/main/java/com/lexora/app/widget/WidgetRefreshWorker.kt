package com.lexora.app.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lexora.app.LexoraApplication
import com.lexora.app.data.local.datastore.LexoraPrefs
import com.lexora.app.data.local.datastore.LexoraPreferences
import com.lexora.app.domain.scheduling.WidgetSchedule
import com.lexora.app.notifications.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Periodic worker that rotates a widget selection on a scheduled tick and refreshes the
 * Glance UI. Manual/unspecified refreshes only redraw and never rotate selections.
 *
 * Failures return [Result.retry] so a transient error cannot silently stop future periodic
 * refreshes. The persisted next-refresh timestamp is moved forward before the UI update,
 * which makes a retry after a partial success idempotent (the worker sees "not due" and
 * only redraws).
 */
class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? LexoraApplication ?: return Result.retry()
        return try {
            val prefsRepo = app.preferences
            val prefs = prefsRepo.flow.first()
            when (inputData.getString(WidgetScheduler.KEY_KIND)) {
                WidgetScheduler.KIND_DISCOVERY -> refreshDiscovery(app, prefsRepo, prefs)
                WidgetScheduler.KIND_REVISION -> refreshRevision(app, prefsRepo, prefs)
                else -> refreshBothSelections(app)
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Widget refresh failed; asking WorkManager to retry", error)
            Result.retry()
        }
    }

    private suspend fun refreshDiscovery(
        app: LexoraApplication,
        prefsRepo: LexoraPreferences,
        prefs: LexoraPrefs
    ) {
        val repo = app.repository
        if (!prefs.discovery.enabled) {
            // Safety net: disabled widgets must never rotate their selection.
            repo.ensureDiscoverySelection()
            prefsRepo.setDiscoveryNextRefreshAt(0L)
            DiscoveryWidget().updateAll(app)
            return
        }

        val now = System.currentTimeMillis()
        if (!WidgetSchedule.isDue(prefs.discovery.nextRefreshAt, now)) {
            // A previous attempt already advanced the phase (or the OS ran us early).
            DiscoveryWidget().updateAll(app)
            return
        }

        val entry = repo.advanceDiscovery()
        prefsRepo.setDiscoveryNextRefreshAt(
            WidgetSchedule.nextRefreshAfterFire(
                nowMillis = now,
                intervalMinutes = WidgetSchedule.resolveIntervalMinutes(
                    frequency = prefs.discovery.frequency,
                    customHours = prefs.discovery.customHours
                )
            )
        )
        DiscoveryWidget().updateAll(app)

        if (prefs.notificationsEnabled && prefs.discoveryNotifications) {
            NotificationHelper.showDiscoveryReminder(app, entry?.actual)
            prefsRepo.markDiscoveryNotified()
        }
    }

    private suspend fun refreshRevision(
        app: LexoraApplication,
        prefsRepo: LexoraPreferences,
        prefs: LexoraPrefs
    ) {
        val repo = app.repository
        if (!prefs.revision.enabled) {
            repo.ensureRevisionSelection()
            prefsRepo.setRevisionNextRefreshAt(0L)
            RevisionWidget().updateAll(app)
            return
        }

        val now = System.currentTimeMillis()
        if (!WidgetSchedule.isDue(prefs.revision.nextRefreshAt, now)) {
            RevisionWidget().updateAll(app)
            return
        }

        // Rotate revision selection only on a scheduled (or genuinely overdue) tick.
        prefsRepo.setRevisionSelection(null)
        repo.getRevisionEntry()
        prefsRepo.setRevisionNextRefreshAt(
            WidgetSchedule.nextRefreshAfterFire(
                nowMillis = now,
                intervalMinutes = WidgetSchedule.resolveIntervalMinutes(
                    frequency = prefs.revision.frequency,
                    customHours = prefs.revision.customHours
                )
            )
        )
        RevisionWidget().updateAll(app)

        if (prefs.notificationsEnabled && prefs.revisionNotifications) {
            val dueCount = repo.observeProgress().first().dueForReview
            NotificationHelper.showRevisionReminder(app, dueCount)
            prefsRepo.markRevisionNotified()
        }
    }

    private suspend fun refreshBothSelections(app: LexoraApplication) {
        // Manual/unspecified refresh: keep the scheduled selections and timestamps stable.
        app.repository.ensureDiscoverySelection()
        app.repository.ensureRevisionSelection()
        DiscoveryWidget().updateAll(app)
        RevisionWidget().updateAll(app)
    }

    private companion object {
        const val TAG = "WidgetRefreshWorker"
    }
}
