package com.lexora.app

import android.app.Application
import androidx.glance.appwidget.updateAll
import com.lexora.app.data.local.datastore.LexoraPreferences
import com.lexora.app.data.local.db.LexoraDatabase
import com.lexora.app.data.repository.LexoraRepository
import com.lexora.app.notifications.NotificationHelper
import com.lexora.app.widget.DiscoveryWidget
import com.lexora.app.widget.RevisionWidget
import com.lexora.app.widget.WidgetScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class LexoraApplication : Application() {

    lateinit var database: LexoraDatabase
        private set
    lateinit var preferences: LexoraPreferences
        private set
    lateinit var repository: LexoraRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        database = LexoraDatabase.getInstance(this)
        preferences = LexoraPreferences(this)
        repository = LexoraRepository(this, database, preferences)

        NotificationHelper.ensureChannel(this)

        // Ensure widget schedules exist without resetting an already-running countdown.
        // Disabled widgets are cancelled here, not silently kept alive.
        appScope.launch {
            val prefs = preferences.flow.first()
            WidgetScheduler.rescheduleAll(this@LexoraApplication, preferences, prefs.discovery, prefs.revision)

            // Re-render so the countdown reflects the persisted next-refresh timestamp
            // immediately after an app restart.
            runCatching { DiscoveryWidget().updateAll(this@LexoraApplication) }
            runCatching { RevisionWidget().updateAll(this@LexoraApplication) }
        }
    }
}
