package com.lexora.app.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lexora.app.domain.model.Collection
import com.lexora.app.domain.model.LearningStatus
import com.lexora.app.domain.model.ReviewQuality
import com.lexora.app.domain.model.ReviewRecord
import com.lexora.app.domain.model.VocabEntry

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val language: String,
    val transcriptionLanguage: String,
    val createdAt: Long
)

@Entity(
    tableName = "entries",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("collectionId"),
        Index(value = ["collectionId", "actual", "meaning"], unique = false),
        Index("status"),
        Index("nextReviewAt")
    ]
)
data class VocabEntryEntity(
    @PrimaryKey val id: String,
    val collectionId: String,
    val position: Int,
    val actual: String,
    val transcription: String,
    val meaning: String,
    @ColumnInfo(defaultValue = "0")
    val isLearned: Boolean = false,
    val status: String,
    val reviewCount: Int,
    val lastReviewedAt: Long?,
    val nextReviewAt: Long?,
    val lastQuality: String?,
    val easeFactor: Float,
    val intervalDays: Int,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "review_records",
    foreignKeys = [
        ForeignKey(
            entity = VocabEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("entryId"), Index("reviewedAt")]
)
data class ReviewRecordEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val quality: String,
    val reviewedAt: Long,
    val intervalDaysAfter: Int
)

fun CollectionEntity.toDomain(entryCount: Int = 0) = Collection(
    id = id,
    name = name,
    language = language,
    transcriptionLanguage = transcriptionLanguage,
    createdAt = createdAt,
    entryCount = entryCount
)

fun Collection.toEntity() = CollectionEntity(
    id = id,
    name = name,
    language = language,
    transcriptionLanguage = transcriptionLanguage,
    createdAt = createdAt
)

fun VocabEntryEntity.toDomain() = VocabEntry(
    id = id,
    collectionId = collectionId,
    position = position,
    actual = actual,
    transcription = transcription,
    meaning = meaning,
    isLearned = isLearned,
    status = runCatching { LearningStatus.valueOf(status) }.getOrDefault(LearningStatus.NEW),
    reviewCount = reviewCount,
    lastReviewedAt = lastReviewedAt,
    nextReviewAt = nextReviewAt,
    lastQuality = lastQuality?.let { runCatching { ReviewQuality.valueOf(it) }.getOrNull() },
    easeFactor = easeFactor,
    intervalDays = intervalDays,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun VocabEntry.toEntity() = VocabEntryEntity(
    id = id,
    collectionId = collectionId,
    position = position,
    actual = actual,
    transcription = transcription,
    meaning = meaning,
    isLearned = isLearned,
    status = status.name,
    reviewCount = reviewCount,
    lastReviewedAt = lastReviewedAt,
    nextReviewAt = nextReviewAt,
    lastQuality = lastQuality?.name,
    easeFactor = easeFactor,
    intervalDays = intervalDays,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ReviewRecordEntity.toDomain() = ReviewRecord(
    id = id,
    entryId = entryId,
    quality = runCatching { ReviewQuality.valueOf(quality) }.getOrDefault(ReviewQuality.FORGOT),
    reviewedAt = reviewedAt,
    intervalDaysAfter = intervalDaysAfter
)

fun ReviewRecord.toEntity() = ReviewRecordEntity(
    id = id,
    entryId = entryId,
    quality = quality.name,
    reviewedAt = reviewedAt,
    intervalDaysAfter = intervalDaysAfter
)
