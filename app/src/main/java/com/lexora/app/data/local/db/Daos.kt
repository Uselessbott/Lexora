package com.lexora.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    suspend fun getAll(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CollectionEntity?

    @Query("SELECT * FROM collections WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<CollectionEntity?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(collection: CollectionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(collection: CollectionEntity)

    @Update
    suspend fun update(collection: CollectionEntity)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM entries WHERE collectionId = :collectionId")
    suspend fun countEntries(collectionId: String): Int

    @Query("SELECT COUNT(*) FROM entries WHERE collectionId = :collectionId")
    fun observeCountEntries(collectionId: String): Flow<Int>
}

@Dao
interface EntryDao {
    @Query("SELECT * FROM entries ORDER BY collectionId ASC, position ASC")
    fun observeAll(): Flow<List<VocabEntryEntity>>

    @Query("SELECT * FROM entries WHERE collectionId = :collectionId ORDER BY position ASC")
    fun observeByCollection(collectionId: String): Flow<List<VocabEntryEntity>>

    @Query("SELECT * FROM entries WHERE collectionId = :collectionId ORDER BY position ASC")
    suspend fun getByCollection(collectionId: String): List<VocabEntryEntity>

    @Query("SELECT * FROM entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): VocabEntryEntity?

    @Query("SELECT * FROM entries WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<VocabEntryEntity?>

    @Query("SELECT * FROM entries WHERE status = 'NEW' ORDER BY collectionId ASC, position ASC LIMIT 1")
    suspend fun getFirstNew(): VocabEntryEntity?

    @Query("SELECT * FROM entries WHERE status = 'NEW' ORDER BY collectionId ASC, position ASC")
    fun observeNew(): Flow<List<VocabEntryEntity>>

    @Query("SELECT * FROM entries WHERE isLearned = 0 ORDER BY collectionId ASC, position ASC LIMIT 1")
    suspend fun getFirstUnlearned(): VocabEntryEntity?

    @Query("SELECT * FROM entries WHERE isLearned = 0 ORDER BY collectionId ASC, position ASC")
    fun observeUnlearned(): Flow<List<VocabEntryEntity>>

    @Query("SELECT * FROM entries WHERE isLearned = 1 ORDER BY collectionId ASC, position ASC")
    fun observeMarkedLearned(): Flow<List<VocabEntryEntity>>

    @Query("SELECT * FROM entries WHERE isLearned = 1 AND status != 'NEW' AND nextReviewAt IS NOT NULL AND nextReviewAt <= :now ORDER BY nextReviewAt ASC, reviewCount ASC, position ASC")
    suspend fun getDueForReview(now: Long): List<VocabEntryEntity>

    @Query("SELECT * FROM entries WHERE isLearned = 1 AND status != 'NEW' AND nextReviewAt IS NOT NULL AND nextReviewAt <= :now ORDER BY nextReviewAt ASC, reviewCount ASC, position ASC")
    fun observeDueForReview(now: Long): Flow<List<VocabEntryEntity>>

    @Query("SELECT * FROM entries WHERE status != 'NEW' ORDER BY nextReviewAt ASC")
    fun observeLearnedOrLearning(): Flow<List<VocabEntryEntity>>

    @Query("SELECT COUNT(*) FROM entries")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM entries WHERE status = :status")
    fun observeCountByStatus(status: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM entries WHERE status != 'NEW' AND nextReviewAt IS NOT NULL AND nextReviewAt <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query("SELECT * FROM entries WHERE collectionId = :collectionId AND LOWER(actual) = LOWER(:actual) AND LOWER(meaning) = LOWER(:meaning) LIMIT 1")
    suspend fun findDuplicate(collectionId: String, actual: String, meaning: String): VocabEntryEntity?

    @Query("SELECT MAX(position) FROM entries WHERE collectionId = :collectionId")
    suspend fun getMaxPosition(collectionId: String): Int?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: VocabEntryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entries: List<VocabEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<VocabEntryEntity>)

    @Update
    suspend fun update(entry: VocabEntryEntity)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM entries WHERE collectionId = :collectionId")
    suspend fun deleteByCollection(collectionId: String)

    @Query("SELECT * FROM entries WHERE actual LIKE '%' || :query || '%' OR transcription LIKE '%' || :query || '%' OR meaning LIKE '%' || :query || '%' ORDER BY collectionId ASC, position ASC")
    fun search(query: String): Flow<List<VocabEntryEntity>>

    @Query("SELECT * FROM entries ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandom(): VocabEntryEntity?
}

@Dao
interface ReviewRecordDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: ReviewRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<ReviewRecordEntity>)

    @Query("SELECT * FROM review_records WHERE entryId = :entryId ORDER BY reviewedAt DESC")
    fun observeForEntry(entryId: String): Flow<List<ReviewRecordEntity>>

    @Query("SELECT * FROM review_records WHERE entryId = :entryId ORDER BY reviewedAt DESC")
    suspend fun getForEntry(entryId: String): List<ReviewRecordEntity>

    @Query("SELECT * FROM review_records ORDER BY reviewedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ReviewRecordEntity>>

    @Query("SELECT COUNT(*) FROM review_records")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM review_records WHERE quality IN ('REMEMBERED','EASY')")
    fun observePositiveCount(): Flow<Int>

    @Query("SELECT * FROM review_records ORDER BY reviewedAt DESC")
    fun observeAll(): Flow<List<ReviewRecordEntity>>

    @Query("SELECT * FROM review_records ORDER BY reviewedAt DESC")
    suspend fun getAll(): List<ReviewRecordEntity>

    @Query("DELETE FROM review_records WHERE entryId IN (SELECT id FROM entries WHERE collectionId = :collectionId)")
    suspend fun deleteByCollection(collectionId: String)
}
