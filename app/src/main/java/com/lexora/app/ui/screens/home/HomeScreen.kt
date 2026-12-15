package com.lexora.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.glance.appwidget.updateAll
import com.lexora.app.LexoraApplication
import com.lexora.app.domain.model.ReviewQuality
import com.lexora.app.domain.model.VocabEntry
import com.lexora.app.ui.components.EmptyState
import com.lexora.app.ui.components.GhostButton
import com.lexora.app.ui.components.LexoraCard
import com.lexora.app.ui.components.MeaningText
import com.lexora.app.ui.components.MetaLine
import com.lexora.app.ui.components.PrimaryButton
import com.lexora.app.ui.components.ScreenHeader
import com.lexora.app.ui.components.SecondaryButton
import com.lexora.app.ui.components.SectionLabel
import com.lexora.app.ui.components.WordDisplay
import com.lexora.app.ui.theme.LexoraTheme
import com.lexora.app.widget.DiscoveryWidget
import com.lexora.app.widget.RevisionWidget
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(app: LexoraApplication) {
    val repo = app.repository
    val scope = rememberCoroutineScope()
    val c = LexoraTheme.colors

    val prefs by app.preferences.flow.collectAsStateWithLifecycle(
        initialValue = com.lexora.app.data.local.datastore.LexoraPrefs()
    )

    var discoveryEntry by remember { mutableStateOf<VocabEntry?>(null) }
    var discoveryCollectionName by remember { mutableStateOf("") }
    var revisionEntry by remember { mutableStateOf<VocabEntry?>(null) }
    var revisionCollectionName by remember { mutableStateOf("") }
    var revisionRevealed by remember { mutableStateOf(false) }
    var revisionFeedback by remember { mutableStateOf<String?>(null) }
    var pendingNextRevision by remember { mutableStateOf<VocabEntry?>(null) }
    var pendingNextRevisionCollection by remember { mutableStateOf("") }

    // Load selections
    LaunchedEffect(prefs.discovery.selectedEntryId) {
        repo.ensureDiscoverySelection()
        val e = repo.getDiscoveryEntry()
        discoveryEntry = e
        discoveryCollectionName = e?.let { repo.getCollectionName(it.collectionId) } ?: ""
    }
    LaunchedEffect(prefs.revision.selectedEntryId) {
        repo.ensureRevisionSelection()
        val e = repo.getRevisionEntry()
        revisionEntry = e
        revisionCollectionName = e?.let { repo.getCollectionName(it.collectionId) } ?: ""
        revisionRevealed = false
        revisionFeedback = null
        pendingNextRevision = null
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
            title = "Lexora",
            subtitle = "A quiet place for the words you keep."
        )

        Spacer(Modifier.height(16.dp))

        // ---- Daily Discovery ----
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Daily Discovery")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                if (discoveryEntry == null) {
                    EmptyState(
                        title = "No unlearned words",
                        body = "Mark a word as unlearned in your library to discover it again.",
                        actionLabel = null,
                        onAction = null
                    )
                } else {
                    val entry = discoveryEntry!!
                    WordDisplay(actual = entry.actual, transcription = entry.transcription)
                    Spacer(Modifier.height(16.dp))
                    MeaningText(meaning = entry.meaning)
                    Spacer(Modifier.height(18.dp))
                    MetaLine(
                        text = buildString {
                            if (discoveryCollectionName.isNotBlank()) append(discoveryCollectionName)
                            append("  ·  #")
                            append(entry.position.toString())
                        }
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GhostButton(text = "Skip for now", onClick = {
                            scope.launch {
                                val next = repo.skipDiscovery()
                                discoveryEntry = next
                                discoveryCollectionName = next?.let { repo.getCollectionName(it.collectionId) } ?: ""
                            }
                        })
                        PrimaryButton(text = "Mark as learned", onClick = {
                            scope.launch {
                                repo.markDiscovered(entry.id)
                                val next = repo.getDiscoveryEntry()
                                discoveryEntry = next
                                discoveryCollectionName = next?.let { repo.getCollectionName(it.collectionId) } ?: ""
                                DiscoveryWidget().updateAll(app)
                                RevisionWidget().updateAll(app)
                            }
                        })
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        // ---- Revision ----
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Revision")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                if (revisionEntry == null) {
                    EmptyState(
                        title = "Nothing to revise yet",
                        body = "Mark a word as learned in your library to begin revising it.",
                        actionLabel = null,
                        onAction = null
                    )
                } else {
                    val entry = revisionEntry!!
                    WordDisplay(actual = entry.actual, transcription = entry.transcription)
                    Spacer(Modifier.height(18.dp))

                    if (!revisionRevealed) {
                        RevealBlock(onReveal = { revisionRevealed = true })
                    } else {
                        MeaningText(meaning = entry.meaning)
                        Spacer(Modifier.height(18.dp))
                        if (revisionCollectionName.isNotBlank()) {
                            MetaLine(text = revisionCollectionName)
                            Spacer(Modifier.height(16.dp))
                        }

                        if (revisionFeedback != null) {
                            Text(
                                text = revisionFeedback!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.accent
                            )
                            Spacer(Modifier.height(12.dp))
                            GhostButton(text = "Next word", onClick = {
                                scope.launch {
                                    val next = pendingNextRevision ?: repo.getRevisionEntry()
                                    revisionEntry = next
                                    revisionCollectionName = if (pendingNextRevision != null) pendingNextRevisionCollection
                                        else next?.let { repo.getCollectionName(it.collectionId) } ?: ""
                                    revisionRevealed = false
                                    revisionFeedback = null
                                    pendingNextRevision = null
                                    pendingNextRevisionCollection = ""
                                }
                            })
                        } else {
                            Text(
                                text = "How well did you remember?",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary
                            )
                            Spacer(Modifier.height(12.dp))
                            ReviewButtons(onReview = { quality ->
                                scope.launch {
                                    val next = repo.applyReview(entry.id, quality)
                                    pendingNextRevision = next
                                    pendingNextRevisionCollection = next?.let { repo.getCollectionName(it.collectionId) } ?: ""
                                    revisionFeedback = feedbackFor(quality)
                                }
                            })
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        // Quiet footer note
        Text(
            text = "Your words stay on this device.",
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
}

@Composable
private fun RevealBlock(onReveal: () -> Unit) {
    val c = LexoraTheme.colors
    Surface(
        onClick = onReveal,
        shape = RoundedCornerShape(3.dp),
        color = c.elevated,
        border = BorderStroke(1.dp, c.borderSubtle)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Reveal meaning",
                style = MaterialTheme.typography.labelLarge,
                color = c.accent,
                letterSpacing = 0.5.sp
            )
        }
    }
}

@Composable
private fun ReviewButtons(onReview: (ReviewQuality) -> Unit) {
    val c = LexoraTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ReviewChip("Forgot", Modifier.weight(1f)) { onReview(ReviewQuality.FORGOT) }
            ReviewChip("Difficult", Modifier.weight(1f)) { onReview(ReviewQuality.DIFFICULT) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ReviewChip("Remembered", Modifier.weight(1f)) { onReview(ReviewQuality.REMEMBERED) }
            ReviewChip("Easy", Modifier.weight(1f), accent = true) { onReview(ReviewQuality.EASY) }
        }
    }
}

@Composable
private fun ReviewChip(label: String, modifier: Modifier = Modifier, accent: Boolean = false, onClick: () -> Unit) {
    val c = LexoraTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(3.dp),
        color = if (accent) c.accentSoft else c.surface,
        border = BorderStroke(1.dp, if (accent) c.accent.copy(alpha = 0.4f) else c.border)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (accent) c.accent else c.textPrimary
            )
        }
    }
}

private fun feedbackFor(quality: ReviewQuality): String = when (quality) {
    ReviewQuality.FORGOT -> "Noted. This word will return tomorrow."
    ReviewQuality.DIFFICULT -> "Noted. We'll revisit this soon."
    ReviewQuality.REMEMBERED -> "Good. See it again in a few days."
    ReviewQuality.EASY -> "Wonderful. This one is settling in."
}
