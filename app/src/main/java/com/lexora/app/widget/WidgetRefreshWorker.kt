package com.lexora.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lexora.app.LexoraApplication
import com.lexora.app.notifications.NotificationHelper
import kotlinx.coroutines.flow.first

/**
 * Periodic worker that advances the selected entry for a widget (if its interval has elapsed)
 * and refreshes the widget UI. Also posts a gentle notification when enabled.
 */
class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as LexoraApplication
        val repo = app.repository
        val prefs = app.preferences.flow.first()
        val kind = inputData.getString(WidgetScheduler.KEY_KIND)

        return try {
            when (kind) {
                WidgetScheduler.KIND_DISCOVERY -> {
                    if (prefs.discovery.enabled) {
                        // Scheduled tick: advance to next NEW entry (keeps selection stable between ticks).
                        val entry = repo.advanceDiscovery()
                        DiscoveryWidget().updateAll(applicationContext)
                        if (prefs.notificationsEnabled && prefs.discoveryNotifications) {
                            NotificationHelper.showDiscoveryReminder(applicationContext, entry?.actual)
                            app.preferences.markDiscoveryNotified()
                        }
                    } else {
                        // Widget disabled: do not rotate; just ensure state is consistent.
                        repo.ensureDiscoverySelection()
                        DiscoveryWidget().updateAll(applicationContext)
                    }
                }
                WidgetScheduler.KIND_REVISION -> {
                    if (prefs.revision.enabled) {
                        // Scheduled tick: rotate to next due revision (stable between ticks).
                        app.preferences.setRevisionSelection(null)
                        val entry = repo.getRevisionEntry()
                        RevisionWidget().updateAll(applicationContext)
                        if (prefs.notificationsEnabled && prefs.revisionNotifications) {
                            val dueCount = repo.observeProgress().first().dueForReview
                            NotificationHelper.showRevisionReminder(applicationContext, dueCount)
                            app.preferences.markRevisionNotified()
                        }
                    } else {
                        repo.ensureRevisionSelection()
                        RevisionWidget().updateAll(applicationContext)
                    }
                }
                else -> {
                    // Manual/unspecified refresh: keep selections stable, only refresh UI.
                    repo.ensureDiscoverySelection()
                    repo.ensureRevisionSelection()
                    DiscoveryWidget().updateAll(applicationContext)
                    RevisionWidget().updateAll(applicationContext)
                }
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
