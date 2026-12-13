package com.lexora.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.lexora.app.LexoraApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reschedules widget refresh workers after device reboot.
 *
 * WorkManager normally persists periodic work across reboots, so this is a reconciliation
 * pass: it keeps an existing phase (does not reset the countdown) and only enqueues work
 * that is missing. Disabled widgets remain cancelled.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? LexoraApplication ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val prefs = app.preferences.flow.first()
                WidgetScheduler.rescheduleAll(context, app.preferences, prefs.discovery, prefs.revision)
                runCatching { DiscoveryWidget().updateAll(context) }
                runCatching { RevisionWidget().updateAll(context) }
            } finally {
                pending.finish()
            }
        }
    }
}
