package com.lexora.app.domain.model

import java.util.UUID

/** Learning state for a vocabulary entry. */
enum class LearningStatus {
    NEW,
    LEARNING,
    LEARNED
}

/** User response during revision, drives spaced repetition. */
enum class ReviewQuality(val label: String) {
    FORGOT("Forgot"),
    DIFFICULT("Difficult"),
    REMEMBERED("Remembered"),
    EASY("Easy")
}

/** How often a widget should refresh. */
enum class UpdateFrequency(val label: String, val hours: Long?) {
    EVERY_1_HOUR("Every 1 hour", 1L),
    EVERY_3_HOURS("Every 3 hours", 3L),
    EVERY_6_HOURS("Every 6 hours", 6L),
    EVERY_12_HOURS("Every 12 hours", 12L),
    EVERY_24_HOURS("Every 24 hours", 24L),
    CUSTOM("Custom interval", null); // hours provided separately

    companion object {
        fun fromName(name: String?): UpdateFrequency =
            entries.firstOrNull { it.name == name } ?: EVERY_24_HOURS
    }
}

/** Appearance preference. */
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/** A language collection (one imported file). */
data class Collection(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val language: String,
    val transcriptionLanguage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val entryCount: Int = 0
)

/** A single vocabulary entry. */
data class VocabEntry(
    val id: String = UUID.randomUUID().toString(),
    val collectionId: String,
    val position: Int, // sequential number within collection (1-based, preserves source order)
    val actual: String,
    val transcription: String,
    val meaning: String,
    val isLearned: Boolean = false,
    val status: LearningStatus = LearningStatus.NEW,
    val reviewCount: Int = 0,
    val lastReviewedAt: Long? = null,
    val nextReviewAt: Long? = null,
    val lastQuality: ReviewQuality? = null,
    val easeFactor: Float = 2.5f,
    val intervalDays: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** Backup payload (full-fidelity restore). */
data class BackupPayload(
    val collection: Collection,
    val entries: List<VocabEntry>,
    val reviewRecords: List<ReviewRecord> = emptyList(),
    val warnings: List<String> = emptyList()
)

sealed class ParsedImport {
    data class Simple(val preview: ImportPreview) : ParsedImport()
    data class Backup(val payload: BackupPayload) : ParsedImport()
}

/** A record of a single review event (kept for history). */
data class ReviewRecord(
    val id: String = UUID.randomUUID().toString(),
    val entryId: String,
    val quality: ReviewQuality,
    val reviewedAt: Long = System.currentTimeMillis(),
    val intervalDaysAfter: Int = 0
)

/** Result of parsing an import file before confirmation. */
data class ImportPreview(
    val sourceName: String,
    val format: String,
    val language: String,
    val transcriptionLanguage: String,
    val entries: List<ImportEntry>,
    val duplicates: List<ImportEntry> = emptyList(),
    val errors: List<String> = emptyList()
)

data class ImportEntry(
    val position: Int,
    val actual: String,
    val transcription: String,
    val meaning: String
)

/** Aggregate progress stats. */
data class ProgressStats(
    val total: Int = 0,
    val newCount: Int = 0,
    val learningCount: Int = 0,
    val learnedCount: Int = 0,
    val dueForReview: Int = 0,
    val totalReviews: Int = 0,
    val accuracyPercent: Int = 0 // remembered+easy / total reviews
)
