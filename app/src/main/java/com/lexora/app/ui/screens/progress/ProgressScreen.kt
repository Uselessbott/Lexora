package com.lexora.app.ui.screens.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lexora.app.LexoraApplication
import com.lexora.app.domain.model.ReviewQuality
import com.lexora.app.domain.model.ReviewRecord
import com.lexora.app.domain.model.VocabEntry
import com.lexora.app.ui.components.EmptyState
import com.lexora.app.ui.components.LexoraCard
import com.lexora.app.ui.components.LexoraDivider
import com.lexora.app.ui.components.MetaLine
import com.lexora.app.ui.components.ScreenHeader
import com.lexora.app.ui.components.SectionLabel
import com.lexora.app.ui.components.StatBlock
import com.lexora.app.ui.theme.LexoraTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProgressScreen(app: LexoraApplication) {
    val repo = app.repository
    val c = LexoraTheme.colors

    val stats by repo.observeProgress().collectAsStateWithLifecycle(
        initialValue = com.lexora.app.domain.model.ProgressStats()
    )
    val recentReviews by repo.observeRecentReviews(30).collectAsStateWithLifecycle(initialValue = emptyList())
    val entries by repo.observeAllEntries().collectAsStateWithLifecycle(initialValue = emptyList())

    val entryById = remember(entries) { entries.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        ScreenHeader(
            title = "Progress",
            subtitle = "A quiet record of what you are learning."
        )

        Spacer(Modifier.height(16.dp))

        // Overview stats
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Overview")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatBlock(value = stats.total.toString(), label = "Total words")
                    StatBlock(value = stats.newCount.toString(), label = "New")
                    StatBlock(value = stats.learningCount.toString(), label = "Learning")
                    StatBlock(value = stats.learnedCount.toString(), label = "Learned")
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Revision stats
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Revision")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatBlock(value = stats.dueForReview.toString(), label = "Due now")
                    StatBlock(value = stats.totalReviews.toString(), label = "Total reviews")
                    StatBlock(value = "${stats.accuracyPercent}%", label = "Accuracy")
                }
                Spacer(Modifier.height(14.dp))
                LexoraDivider()
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Accuracy reflects how often you answered “Remembered” or “Easy”.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // Learning history
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            SectionLabel("Recent history")
            Spacer(Modifier.height(10.dp))
            LexoraCard(modifier = Modifier.fillMaxWidth()) {
                if (recentReviews.isEmpty()) {
                    EmptyState(
                        title = "No reviews yet",
                        body = "When you revise words, your history will appear here.",
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    recentReviews.forEachIndexed { index, record ->
                        val entry = entryById[record.entryId]
                        HistoryRow(record = record, entry = entry)
                        if (index < recentReviews.lastIndex) {
                            Spacer(Modifier.height(10.dp))
                            LexoraDivider()
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "All data is stored locally on your device.",
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
}

@Composable
private fun HistoryRow(record: ReviewRecord, entry: VocabEntry?) {
    val c = LexoraTheme.colors
    val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    val date = remember(record.reviewedAt) { fmt.format(Date(record.reviewedAt)) }
    val qualityLabel = when (record.quality) {
        ReviewQuality.FORGOT -> "Forgot"
        ReviewQuality.DIFFICULT -> "Difficult"
        ReviewQuality.REMEMBERED -> "Remembered"
        ReviewQuality.EASY -> "Easy"
    }
    val qualityColor = when (record.quality) {
        ReviewQuality.FORGOT, ReviewQuality.DIFFICULT -> c.textSecondary
        ReviewQuality.REMEMBERED, ReviewQuality.EASY -> c.accent
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = entry?.actual ?: "Unknown word",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                fontFamily = FontFamily.Serif,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = qualityLabel,
                style = MaterialTheme.typography.labelMedium,
                color = qualityColor
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = entry?.meaning ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.weight(1f)
            )
            MetaLine(text = date)
        }
        Spacer(Modifier.height(2.dp))
        MetaLine(text = "Next review in ${record.intervalDaysAfter} day${if (record.intervalDaysAfter == 1) "" else "s"}")
    }
}
