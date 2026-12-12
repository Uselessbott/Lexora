package com.lexora.app

import android.app.Application
import com.lexora.app.data.local.datastore.LexoraPreferences
import com.lexora.app.data.local.db.LexoraDatabase
import com.lexora.app.data.repository.LexoraRepository
import com.lexora.app.notifications.NotificationHelper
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

        // Ensure widget schedules are registered (idempotent via WorkManager unique work).
        appScope.launch {
            val prefs = preferences.flow.first()
            WidgetScheduler.rescheduleAll(this@LexoraApplication, prefs.discovery, prefs.revision)
        }
    }
}
