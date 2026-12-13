package com.lexora.app.widget

import androidx.compose.ui.graphics.Color
import com.lexora.app.data.local.datastore.WidgetSchedulePrefs
import com.lexora.app.domain.scheduling.WidgetSchedule

/** Shared color constants for Glance widgets (Glance has limited theme support). */
object WidgetColors {
    val DarkBg = Color(0xFF111114)
    val DarkSurface = Color(0xFF1B1B20)
    val TextPrimary = Color(0xFFF2F0EB)
    val TextSecondary = Color(0xFFA09FA8)
    val Accent = Color(0xFFB8A9D4) // muted lavender
}

/**
 * Countdown shown on the widget. It is computed from the persisted next-refresh timestamp,
 * so redrawing the widget does not reset it to a full interval.
 */
fun formatNextRefresh(prefs: WidgetSchedulePrefs, nowMillis: Long = System.currentTimeMillis()): String =
    WidgetSchedule.formatNextRefreshLabel(
        enabled = prefs.enabled,
        nextRefreshAt = prefs.nextRefreshAt,
        nowMillis = nowMillis
    )
