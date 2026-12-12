package com.lexora.app.widget

import androidx.compose.ui.graphics.Color
import com.lexora.app.data.local.datastore.WidgetSchedulePrefs
import com.lexora.app.domain.model.UpdateFrequency

/** Shared color constants for Glance widgets (Glance has limited theme support). */
object WidgetColors {
    val DarkBg = Color(0xFF111114)
    val DarkSurface = Color(0xFF1B1B20)
    val TextPrimary = Color(0xFFF2F0EB)
    val TextSecondary = Color(0xFFA09FA8)
    val Accent = Color(0xFFB8A9D4) // muted lavender
}

fun formatFrequency(prefs: WidgetSchedulePrefs): String {
    if (!prefs.enabled) return "Paused"
    return when (prefs.frequency) {
        UpdateFrequency.CUSTOM -> "Every ${prefs.customHours}h"
        UpdateFrequency.EVERY_1_HOUR -> "Every 1h"
        UpdateFrequency.EVERY_3_HOURS -> "Every 3h"
        UpdateFrequency.EVERY_6_HOURS -> "Every 6h"
        UpdateFrequency.EVERY_12_HOURS -> "Every 12h"
        UpdateFrequency.EVERY_24_HOURS -> "Every 24h"
    }
}
