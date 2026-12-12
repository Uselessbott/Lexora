package com.lexora.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lexora.app.LexoraApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/**
 * Reschedules widget refresh workers after device reboot.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? LexoraApplication ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val prefs = app.preferences.flow.first()
                WidgetScheduler.rescheduleAll(context, prefs.discovery, prefs.revision)
            } finally {
                pending.finish()
            }
        }
    }
}
