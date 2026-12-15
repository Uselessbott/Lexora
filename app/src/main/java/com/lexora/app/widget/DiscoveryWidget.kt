package com.lexora.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.lexora.app.LexoraApplication
import com.lexora.app.MainActivity
import kotlinx.coroutines.flow.first

class DiscoveryWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as LexoraApplication
        val repo = app.repository
        val entry = repo.getDiscoveryEntry()
        val collectionName = entry?.let { repo.getCollectionName(it.collectionId) } ?: ""
        val schedulePrefs = app.preferences.flow.first().discovery

        provideContent {
            GlanceTheme {
                DiscoveryContent(
                    actual = entry?.actual,
                    transcription = entry?.transcription,
                    meaning = entry?.meaning,
                    collectionName = collectionName,
                    nextRefreshLabel = formatNextRefresh(schedulePrefs),
                    hasEntry = entry != null
                )
            }
        }
    }
}

@Composable
private fun DiscoveryContent(
    actual: String?,
    transcription: String?,
    meaning: String?,
    collectionName: String,
    nextRefreshLabel: String,
    hasEntry: Boolean
) {
    val bg = ColorProvider(WidgetColors.DarkBg)
    val surface = ColorProvider(WidgetColors.DarkSurface)
    val primary = ColorProvider(WidgetColors.TextPrimary)
    val secondary = ColorProvider(WidgetColors.TextSecondary)
    val accent = ColorProvider(WidgetColors.Accent)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bg)
            .padding(16.dp)
            .clickable(actionStartActivity(mainActivityIntent())),
        verticalAlignment = Alignment.Vertical.Top
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Text(
                text = "DISCOVER",
                style = TextStyle(color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = nextRefreshLabel,
                style = TextStyle(color = secondary, fontSize = 10.sp)
            )
        }

        Spacer(modifier = GlanceModifier.height(12.dp))

        if (!hasEntry) {
            Text(
                text = "No unlearned words",
                style = TextStyle(color = primary, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = "Mark a word as unlearned in your library to see it here.",
                style = TextStyle(color = secondary, fontSize = 12.sp)
            )
        } else {
            Text(
                text = actual ?: "",
                style = TextStyle(color = primary, fontSize = 26.sp, fontWeight = FontWeight.Medium)
            )
            if (!transcription.isNullOrBlank()) {
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = transcription,
                    style = TextStyle(color = secondary, fontSize = 13.sp)
                )
            }
            Spacer(modifier = GlanceModifier.height(8.dp))
            Text(
                text = meaning ?: "",
                style = TextStyle(color = primary, fontSize = 14.sp)
            )
            Spacer(modifier = GlanceModifier.height(12.dp))
            if (collectionName.isNotBlank()) {
                Text(
                    text = collectionName,
                    style = TextStyle(color = secondary, fontSize = 10.sp)
                )
            }
        }

        Spacer(modifier = GlanceModifier.defaultWeight())
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Text(
                text = "Open app",
                style = TextStyle(color = secondary, fontSize = 11.sp),
                modifier = GlanceModifier.clickable(actionStartActivity(mainActivityIntent()))
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = "Refresh",
                style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                modifier = GlanceModifier
                    .background(surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clickable(actionRunCallback<RefreshDiscoveryAction>())
            )
        }
    }
}

class RefreshDiscoveryAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as LexoraApplication
        val repo = app.repository
        // Manual refresh: keep scheduled selection stable; only ensure it is valid.
        repo.ensureDiscoverySelection()
        DiscoveryWidget().updateAll(context)
    }
}

class DiscoveryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiscoveryWidget()
}

private fun mainActivityIntent(): Intent = Intent(Intent.ACTION_VIEW).setClassName(
    "com.lexora.app",
    MainActivity::class.java.name
).apply {
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    putExtra("destination", "home")
}
