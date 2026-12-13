package com.lexora.app.data.local.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lexora.app.domain.model.ThemeMode
import com.lexora.app.domain.model.UpdateFrequency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "lexora_prefs")

data class WidgetSchedulePrefs(
    val enabled: Boolean = true,
    val frequency: UpdateFrequency = UpdateFrequency.EVERY_24_HOURS,
    val customHours: Int = 2,
    val startHour: Int = 8,
    val startMinute: Int = 0,
    val selectedEntryId: String? = null,
    /**
     * When the widget selection last changed. This is *not* the next scheduled refresh.
     * Kept for diagnostics only.
     */
    val lastUpdatedAt: Long = 0L,
    /**
     * Epoch millis of the intended next scheduled refresh. Persisted so the countdown can
     * survive redraws/restarts instead of being recomputed as "now + 24 hours" each time.
     */
    val nextRefreshAt: Long = 0L
)

data class LexoraPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val discovery: WidgetSchedulePrefs = WidgetSchedulePrefs(),
    val revision: WidgetSchedulePrefs = WidgetSchedulePrefs(),
    val notificationsEnabled: Boolean = true,
    val discoveryNotifications: Boolean = true,
    val revisionNotifications: Boolean = true,
    val lastDiscoveryNotifiedAt: Long = 0L,
    val lastRevisionNotifiedAt: Long = 0L
)

class LexoraPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")

        val DISCOVERY_ENABLED = booleanPreferencesKey("discovery_enabled")
        val DISCOVERY_FREQUENCY = stringPreferencesKey("discovery_frequency")
        val DISCOVERY_CUSTOM_HOURS = intPreferencesKey("discovery_custom_hours")
        val DISCOVERY_START_HOUR = intPreferencesKey("discovery_start_hour")
        val DISCOVERY_START_MINUTE = intPreferencesKey("discovery_start_minute")
        val DISCOVERY_SELECTED_ID = stringPreferencesKey("discovery_selected_id")
        val DISCOVERY_LAST_UPDATED = longPreferencesKey("discovery_last_updated")
        val DISCOVERY_NEXT_REFRESH = longPreferencesKey("discovery_next_refresh")

        val REVISION_ENABLED = booleanPreferencesKey("revision_enabled")
        val REVISION_FREQUENCY = stringPreferencesKey("revision_frequency")
        val REVISION_CUSTOM_HOURS = intPreferencesKey("revision_custom_hours")
        val REVISION_START_HOUR = intPreferencesKey("revision_start_hour")
        val REVISION_START_MINUTE = intPreferencesKey("revision_start_minute")
        val REVISION_SELECTED_ID = stringPreferencesKey("revision_selected_id")
        val REVISION_LAST_UPDATED = longPreferencesKey("revision_last_updated")
        val REVISION_NEXT_REFRESH = longPreferencesKey("revision_next_refresh")
        val REVISION_REVEALED = booleanPreferencesKey("revision_revealed")

        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DISCOVERY_NOTIFICATIONS = booleanPreferencesKey("discovery_notifications")
        val REVISION_NOTIFICATIONS = booleanPreferencesKey("revision_notifications")
        val LAST_DISCOVERY_NOTIFIED = longPreferencesKey("last_discovery_notified")
        val LAST_REVISION_NOTIFIED = longPreferencesKey("last_revision_notified")
    }

    val flow: Flow<LexoraPrefs> = context.dataStore.data.map { p ->
        LexoraPrefs(
            themeMode = ThemeMode.fromName(p[Keys.THEME_MODE]),
            discovery = WidgetSchedulePrefs(
                enabled = p[Keys.DISCOVERY_ENABLED] ?: true,
                frequency = UpdateFrequency.fromName(p[Keys.DISCOVERY_FREQUENCY]),
                customHours = p[Keys.DISCOVERY_CUSTOM_HOURS] ?: 2,
                startHour = p[Keys.DISCOVERY_START_HOUR] ?: 8,
                startMinute = p[Keys.DISCOVERY_START_MINUTE] ?: 0,
                selectedEntryId = p[Keys.DISCOVERY_SELECTED_ID],
                lastUpdatedAt = p[Keys.DISCOVERY_LAST_UPDATED] ?: 0L,
                nextRefreshAt = p[Keys.DISCOVERY_NEXT_REFRESH] ?: 0L
            ),
            revision = WidgetSchedulePrefs(
                enabled = p[Keys.REVISION_ENABLED] ?: true,
                frequency = UpdateFrequency.fromName(p[Keys.REVISION_FREQUENCY]),
                customHours = p[Keys.REVISION_CUSTOM_HOURS] ?: 2,
                startHour = p[Keys.REVISION_START_HOUR] ?: 8,
                startMinute = p[Keys.REVISION_START_MINUTE] ?: 0,
                selectedEntryId = p[Keys.REVISION_SELECTED_ID],
                lastUpdatedAt = p[Keys.REVISION_LAST_UPDATED] ?: 0L,
                nextRefreshAt = p[Keys.REVISION_NEXT_REFRESH] ?: 0L
            ),
            notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
            discoveryNotifications = p[Keys.DISCOVERY_NOTIFICATIONS] ?: true,
            revisionNotifications = p[Keys.REVISION_NOTIFICATIONS] ?: true,
            lastDiscoveryNotifiedAt = p[Keys.LAST_DISCOVERY_NOTIFIED] ?: 0L,
            lastRevisionNotifiedAt = p[Keys.LAST_REVISION_NOTIFIED] ?: 0L
        )
    }

    val revisionRevealed: Flow<Boolean> = context.dataStore.data.map { it[Keys.REVISION_REVEALED] ?: false }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDiscoverySchedule(
        enabled: Boolean,
        frequency: UpdateFrequency,
        customHours: Int,
        startHour: Int,
        startMinute: Int
    ) {
        context.dataStore.edit {
            it[Keys.DISCOVERY_ENABLED] = enabled
            it[Keys.DISCOVERY_FREQUENCY] = frequency.name
            it[Keys.DISCOVERY_CUSTOM_HOURS] = customHours.coerceIn(1, 168)
            it[Keys.DISCOVERY_START_HOUR] = startHour.coerceIn(0, 23)
            it[Keys.DISCOVERY_START_MINUTE] = startMinute.coerceIn(0, 59)
        }
    }

    suspend fun setRevisionSchedule(
        enabled: Boolean,
        frequency: UpdateFrequency,
        customHours: Int,
        startHour: Int,
        startMinute: Int
    ) {
        context.dataStore.edit {
            it[Keys.REVISION_ENABLED] = enabled
            it[Keys.REVISION_FREQUENCY] = frequency.name
            it[Keys.REVISION_CUSTOM_HOURS] = customHours.coerceIn(1, 168)
            it[Keys.REVISION_START_HOUR] = startHour.coerceIn(0, 23)
            it[Keys.REVISION_START_MINUTE] = startMinute.coerceIn(0, 59)
        }
    }

    suspend fun setDiscoveryNextRefreshAt(timestamp: Long) {
        context.dataStore.edit { it[Keys.DISCOVERY_NEXT_REFRESH] = timestamp.coerceAtLeast(0L) }
    }

    suspend fun setRevisionNextRefreshAt(timestamp: Long) {
        context.dataStore.edit { it[Keys.REVISION_NEXT_REFRESH] = timestamp.coerceAtLeast(0L) }
    }

    suspend fun setDiscoverySelection(entryId: String?) {
        context.dataStore.edit {
            if (entryId == null) it.remove(Keys.DISCOVERY_SELECTED_ID) else it[Keys.DISCOVERY_SELECTED_ID] = entryId
            it[Keys.DISCOVERY_LAST_UPDATED] = System.currentTimeMillis()
        }
    }

    suspend fun setRevisionSelection(entryId: String?) {
        context.dataStore.edit {
            if (entryId == null) it.remove(Keys.REVISION_SELECTED_ID) else it[Keys.REVISION_SELECTED_ID] = entryId
            it[Keys.REVISION_LAST_UPDATED] = System.currentTimeMillis()
            it[Keys.REVISION_REVEALED] = false
        }
    }

    suspend fun setRevisionRevealed(revealed: Boolean) {
        context.dataStore.edit { it[Keys.REVISION_REVEALED] = revealed }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setDiscoveryNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DISCOVERY_NOTIFICATIONS] = enabled }
    }

    suspend fun setRevisionNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REVISION_NOTIFICATIONS] = enabled }
    }

    suspend fun markDiscoveryNotified() {
        context.dataStore.edit { it[Keys.LAST_DISCOVERY_NOTIFIED] = System.currentTimeMillis() }
    }

    suspend fun markRevisionNotified() {
        context.dataStore.edit { it[Keys.LAST_REVISION_NOTIFIED] = System.currentTimeMillis() }
    }
}
