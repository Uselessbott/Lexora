package com.lexora.app.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lexora.app.LexoraApplication
import com.lexora.app.data.local.datastore.WidgetSchedulePrefs
import com.lexora.app.domain.model.ThemeMode
import com.lexora.app.domain.model.UpdateFrequency
import com.lexora.app.domain.scheduling.WidgetSchedule
import com.lexora.app.ui.components.LexoraCard
import com.lexora.app.ui.components.LexoraDivider
import com.lexora.app.ui.components.MetaLine
import com.lexora.app.ui.components.PrimaryButton
import com.lexora.app.ui.components.ScreenHeader
import com.lexora.app.ui.components.SecondaryButton
import com.lexora.app.ui.components.SectionLabel
import com.lexora.app.ui.theme.LexoraTheme
import androidx.glance.appwidget.updateAll
import com.lexora.app.widget.DiscoveryWidget
import com.lexora.app.widget.RevisionWidget
import com.lexora.app.widget.WidgetScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(app: LexoraApplication) {
    val prefsRepo = app.preferences
    val repo = app.repository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val c = LexoraTheme.colors

    val prefs by prefsRepo.flow.collectAsStateWithLifecycle(
        initialValue = com.lexora.app.data.local.datastore.LexoraPrefs()
    )

    // Drives the live countdown text in Settings. Widgets themselves update on schedule
    // changes, refreshes, app start and boot.
    var countdownTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(
        prefs.discovery.nextRefreshAt,
        prefs.revision.nextRefreshAt,
        prefs.discovery.enabled,
        prefs.revision.enabled
    ) {
        while (true) {
            countdownTick = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    /**
     * Read the latest persisted value, apply one change, persist it, and reschedule only
     * that widget. Reading first avoids a stale in-memory copy overwriting another field
     * while DataStore is still emitting.
     */
    fun updateDiscoverySchedule(transform: (WidgetSchedulePrefs) -> WidgetSchedulePrefs) {
        scope.launch {
            val updated = transform(prefsRepo.flow.first().discovery)
            prefsRepo.setDiscoverySchedule(
                enabled = updated.enabled,
                frequency = updated.frequency,
                customHours = updated.customHours,
                startHour = updated.startHour,
                startMinute = updated.startMinute
            )
            if (updated.enabled) {
                WidgetScheduler.scheduleDiscovery(context, prefsRepo, updated)
            } else {
                WidgetScheduler.cancelDiscovery(context, prefsRepo)
            }
            DiscoveryWidget().updateAll(context)
        }
    }

    fun updateRevisionSchedule(transform: (WidgetSchedulePrefs) -> WidgetSchedulePrefs) {
        scope.launch {
            val updated = transform(prefsRepo.flow.first().revision)
            prefsRepo.setRevisionSchedule(
                enabled = updated.enabled,
                frequency = updated.frequency,
                customHours = updated.customHours,
                startHour = updated.startHour,
                startMinute = updated.startMinute
            )
            if (updated.enabled) {
                WidgetScheduler.scheduleRevision(context, prefsRepo, updated)
            } else {
                WidgetScheduler.cancelRevision(context, prefsRepo)
            }
            RevisionWidget().updateAll(context)
        }
    }

    var showTimePickerFor by remember { mutableStateOf<String?>(null) } // "discovery" or "revision"
    var customHoursDiscovery by remember(prefs.discovery.customHours) { mutableStateOf(prefs.discovery.customHours.toString()) }
    var customHoursRevision by remember(prefs.revision.customHours) { mutableStateOf(prefs.revision.customHours.toString()) }
    var notifPermissionNote by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            notifPermissionNote = "Notification permission was not granted. Reminders will remain silent until permission is allowed in system settings."
        }
    }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        ScreenHeader(
            title = "Settings",
            subtitle = "Shape Lexora around your rhythm."
        )

        Spacer(Modifier.height(16.dp))

        // Appearance
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Appearance")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                Text("Theme", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        OptionChip(label = mode.label, selected = prefs.themeMode == mode) {
                            scope.launch { prefsRepo.setThemeMode(mode) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Discovery schedule
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Discovery widget")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                SettingToggle(
                    title = "Automatic updates",
                    subtitle = "Refresh the discovery word on a schedule.",
                    checked = prefs.discovery.enabled,
                    onCheckedChange = { enabled ->
                        updateDiscoverySchedule { it.copy(enabled = enabled) }
                    }
                )
                Spacer(Modifier.height(14.dp))
                LexoraDivider()
                Spacer(Modifier.height(14.dp))
                Text("Update frequency", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                FrequencyPicker(
                    selected = prefs.discovery.frequency,
                    onSelect = { freq ->
                        updateDiscoverySchedule { it.copy(frequency = freq) }
                    }
                )
                Spacer(Modifier.height(8.dp))
                MetaLine(
                    WidgetSchedule.formatNextRefreshLabel(
                        enabled = prefs.discovery.enabled,
                        nextRefreshAt = prefs.discovery.nextRefreshAt,
                        nowMillis = countdownTick
                    )
                )
                if (prefs.discovery.frequency == UpdateFrequency.CUSTOM) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customHoursDiscovery,
                        onValueChange = { v ->
                            customHoursDiscovery = v.filter { it.isDigit() }.take(3)
                            val hours = customHoursDiscovery.toIntOrNull()?.coerceIn(1, 168)
                            if (hours != null) {
                                updateDiscoverySchedule { it.copy(customHours = hours) }
                            }
                        },
                        label = { Text("Custom interval (hours, 1-168)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors()
                    )
                }
                Spacer(Modifier.height(14.dp))
                LexoraDivider()
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Preferred starting time", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Spacer(Modifier.height(2.dp))
                        MetaLine(formatTime(prefs.discovery.startHour, prefs.discovery.startMinute))
                    }
                    SecondaryButton(text = "Change", onClick = { showTimePickerFor = "discovery" })
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(text = "Refresh now", onClick = {
                        scope.launch {
                            // Manual refresh keeps the scheduled selection stable.
                            repo.ensureDiscoverySelection()
                            DiscoveryWidget().updateAll(context)
                        }
                    })
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Revision schedule
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Revision widget")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                SettingToggle(
                    title = "Automatic updates",
                    subtitle = "Rotate the revision word on a schedule.",
                    checked = prefs.revision.enabled,
                    onCheckedChange = { enabled ->
                        updateRevisionSchedule { it.copy(enabled = enabled) }
                    }
                )
                Spacer(Modifier.height(14.dp))
                LexoraDivider()
                Spacer(Modifier.height(14.dp))
                Text("Update frequency", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                FrequencyPicker(
                    selected = prefs.revision.frequency,
                    onSelect = { freq ->
                        updateRevisionSchedule { it.copy(frequency = freq) }
                    }
                )
                Spacer(Modifier.height(8.dp))
                MetaLine(
                    WidgetSchedule.formatNextRefreshLabel(
                        enabled = prefs.revision.enabled,
                        nextRefreshAt = prefs.revision.nextRefreshAt,
                        nowMillis = countdownTick
                    )
                )
                if (prefs.revision.frequency == UpdateFrequency.CUSTOM) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customHoursRevision,
                        onValueChange = { v ->
                            customHoursRevision = v.filter { it.isDigit() }.take(3)
                            val hours = customHoursRevision.toIntOrNull()?.coerceIn(1, 168)
                            if (hours != null) {
                                updateRevisionSchedule { it.copy(customHours = hours) }
                            }
                        },
                        label = { Text("Custom interval (hours, 1-168)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors()
                    )
                }
                Spacer(Modifier.height(14.dp))
                LexoraDivider()
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Preferred starting time", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Spacer(Modifier.height(2.dp))
                        MetaLine(formatTime(prefs.revision.startHour, prefs.revision.startMinute))
                    }
                    SecondaryButton(text = "Change", onClick = { showTimePickerFor = "revision" })
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(text = "Refresh now", onClick = {
                        scope.launch {
                            // Manual refresh keeps the scheduled selection stable.
                            repo.ensureRevisionSelection()
                            RevisionWidget().updateAll(context)
                        }
                    })
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Notifications
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Notifications")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                SettingToggle(
                    title = "Enable reminders",
                    subtitle = "Gentle reminders when a new word or revision is ready.",
                    checked = prefs.notificationsEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { prefsRepo.setNotificationsEnabled(enabled) }
                        if (enabled) requestNotifPermissionIfNeeded()
                    }
                )
                Spacer(Modifier.height(10.dp))
                SettingToggle(
                    title = "Discovery reminders",
                    subtitle = "Notify on discovery refresh.",
                    checked = prefs.discoveryNotifications,
                    onCheckedChange = { scope.launch { prefsRepo.setDiscoveryNotifications(it) } }
                )
                Spacer(Modifier.height(10.dp))
                SettingToggle(
                    title = "Revision reminders",
                    subtitle = "Notify on revision refresh.",
                    checked = prefs.revisionNotifications,
                    onCheckedChange = { scope.launch { prefsRepo.setRevisionNotifications(it) } }
                )
                if (notifPermissionNote != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(notifPermissionNote!!, style = MaterialTheme.typography.bodySmall, color = c.error)
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Data & privacy
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Data & privacy")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                Text("Local only", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Your vocabulary, progress, and preferences are stored on this device. Lexora has no accounts, no ads, no analytics, and no network access.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(14.dp))
                LexoraDivider()
                Spacer(Modifier.height(14.dp))
                Text("Backup & restore", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Use Import and Export in the Library to back up collections as JSON files. Each file represents one language collection and can be re-imported at any time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // About / limits
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("A note on scheduling")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Android manages background work to preserve battery. Widget updates are scheduled reliably but may be delayed by the system, especially in power-saving modes. WorkManager enforces a minimum interval of 15 minutes for periodic work. Scheduled selections stay stable between ticks; use \"Refresh now\" to redraw the widget without changing the scheduled selection.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary
                )
            }
        }
    }

    if (showTimePickerFor != null) {
        val isDiscovery = showTimePickerFor == "discovery"
        val currentHour = if (isDiscovery) prefs.discovery.startHour else prefs.revision.startHour
        val currentMinute = if (isDiscovery) prefs.discovery.startMinute else prefs.revision.startMinute
        TimePickerDialogSimple(
            initialHour = currentHour,
            initialMinute = currentMinute,
            onDismiss = { showTimePickerFor = null },
            onConfirm = { h, m ->
                if (isDiscovery) {
                    updateDiscoverySchedule { it.copy(startHour = h, startMinute = m) }
                } else {
                    updateRevisionSchedule { it.copy(startHour = h, startMinute = m) }
                }
                showTimePickerFor = null
            }
        )
    }
}

@Composable
private fun SettingToggle(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = LexoraTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.background,
                checkedTrackColor = c.accent,
                uncheckedThumbColor = c.textSecondary,
                uncheckedTrackColor = c.elevated,
                uncheckedBorderColor = c.border
            )
        )
    }
}

@Composable
private fun FrequencyPicker(selected: UpdateFrequency, onSelect: (UpdateFrequency) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UpdateFrequency.EVERY_1_HOUR.let { OptionChip(it.label, selected == it) { onSelect(it) } }
            UpdateFrequency.EVERY_3_HOURS.let { OptionChip(it.label, selected == it) { onSelect(it) } }
            UpdateFrequency.EVERY_6_HOURS.let { OptionChip(it.label, selected == it) { onSelect(it) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UpdateFrequency.EVERY_12_HOURS.let { OptionChip(it.label, selected == it) { onSelect(it) } }
            UpdateFrequency.EVERY_24_HOURS.let { OptionChip(it.label, selected == it) { onSelect(it) } }
            UpdateFrequency.CUSTOM.let { OptionChip(it.label, selected == it) { onSelect(it) } }
        }
    }
}

@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LexoraTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(2.dp),
        color = if (selected) c.accentSoft else c.surface,
        border = BorderStroke(1.dp, if (selected) c.accent.copy(alpha = 0.5f) else c.border)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) c.accent else c.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun TimePickerDialogSimple(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val c = LexoraTheme.colors
    var hourText by remember { mutableStateOf(initialHour.toString().padStart(2, '0')) }
    var minuteText by remember { mutableStateOf(initialMinute.toString().padStart(2, '0')) }
    val hour = hourText.toIntOrNull()
    val minute = minuteText.toIntOrNull()
    val valid = hour != null && hour in 0..23 && minute != null && minute in 0..59

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Preferred starting time", fontFamily = FontFamily.Serif) },
        text = {
            Column {
                Text("Choose the time of day for the first scheduled refresh (24-hour).", color = c.textSecondary, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Hour") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = fieldColors()
                    )
                    OutlinedTextField(
                        value = minuteText,
                        onValueChange = { minuteText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Minute") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = fieldColors()
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { if (valid) onConfirm(hour!!, minute!!) }, enabled = valid) { Text("Set", color = if (valid) c.accent else c.textSecondary) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } }
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LexoraTheme.colors.accent,
    unfocusedBorderColor = LexoraTheme.colors.border,
    focusedContainerColor = LexoraTheme.colors.surface,
    unfocusedContainerColor = LexoraTheme.colors.surface,
    cursorColor = LexoraTheme.colors.accent,
    focusedTextColor = LexoraTheme.colors.textPrimary,
    unfocusedTextColor = LexoraTheme.colors.textPrimary
)

private fun formatTime(hour: Int, minute: Int): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
