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

class RevisionWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as LexoraApplication
        val repo = app.repository
        repo.ensureRevisionSelection()
        val entry = repo.getRevisionEntry()
        val collectionName = entry?.let { repo.getCollectionName(it.collectionId) } ?: ""
        val prefs = app.preferences.flow.first()
        val revealed = app.preferences.revisionRevealed.first()
        val frequencyLabel = formatFrequency(prefs.revision)

        provideContent {
            GlanceTheme {
                RevisionContent(
                    actual = entry?.actual,
                    transcription = entry?.transcription,
                    meaning = entry?.meaning,
                    collectionName = collectionName,
                    revealed = revealed,
                    frequencyLabel = frequencyLabel
                )
            }
        }
    }
}

@Composable
private fun RevisionContent(
    actual: String?,
    transcription: String?,
    meaning: String?,
    collectionName: String,
    revealed: Boolean,
    frequencyLabel: String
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
                text = "REVISE",
                style = TextStyle(color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = frequencyLabel,
                style = TextStyle(color = secondary, fontSize = 10.sp)
            )
        }

        Spacer(modifier = GlanceModifier.height(12.dp))

        if (actual == null) {
            Text(
                text = "Nothing to revise yet",
                style = TextStyle(color = primary, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = "Discover words first. They will return here for revision.",
                style = TextStyle(color = secondary, fontSize = 12.sp)
            )
        } else {
            Text(
                text = actual,
                style = TextStyle(color = primary, fontSize = 26.sp, fontWeight = FontWeight.Medium)
            )
            if (!transcription.isNullOrBlank()) {
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = transcription,
                    style = TextStyle(color = secondary, fontSize = 13.sp)
                )
            }
            Spacer(modifier = GlanceModifier.height(10.dp))

            if (revealed) {
                Text(
                    text = meaning ?: "",
                    style = TextStyle(color = primary, fontSize = 15.sp)
                )
            } else {
                Text(
                    text = "Tap to reveal meaning",
                    style = TextStyle(color = accent, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier
                        .background(surface)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .clickable(actionRunCallback<RevealMeaningAction>())
                )
            }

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
                text = "Open revision",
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
                    .clickable(actionRunCallback<RefreshRevisionAction>())
            )
        }
    }
}

class RevealMeaningAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as LexoraApplication
        app.preferences.setRevisionRevealed(true)
        RevisionWidget().update(context, glanceId)
    }
}

class RefreshRevisionAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as LexoraApplication
        val repo = app.repository
        // Manual refresh: keep scheduled selection stable; only ensure it is valid.
        repo.ensureRevisionSelection()
        RevisionWidget().updateAll(context)
    }
}

class RevisionWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RevisionWidget()
}

private fun mainActivityIntent(): Intent = Intent(Intent.ACTION_VIEW).setClassName(
    "com.lexora.app",
    "com.lexora.app.MainActivity"
).apply {
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    putExtra("destination", "home")
}
