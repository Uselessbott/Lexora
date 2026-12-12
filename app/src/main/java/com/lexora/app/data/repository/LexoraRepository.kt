package com.lexora.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.lexora.app.data.exporter.ExportService
import com.lexora.app.data.importer.ImportParsers
import com.lexora.app.data.local.datastore.LexoraPreferences
import com.lexora.app.data.local.db.CollectionDao
import com.lexora.app.data.local.db.EntryDao
import com.lexora.app.data.local.db.LexoraDatabase
import com.lexora.app.data.local.db.ReviewRecordDao
import com.lexora.app.data.local.db.toDomain
import com.lexora.app.data.local.db.toEntity
import com.lexora.app.domain.model.BackupPayload
import com.lexora.app.domain.model.Collection
import com.lexora.app.domain.model.ImportEntry
import com.lexora.app.domain.model.ImportPreview
import com.lexora.app.domain.model.LearningStatus
import com.lexora.app.domain.model.ParsedImport
import com.lexora.app.domain.model.ProgressStats
import com.lexora.app.domain.model.ReviewQuality
import com.lexora.app.domain.model.ReviewRecord
import com.lexora.app.domain.model.VocabEntry
import com.lexora.app.learning.SpacedRepetition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

class LexoraRepository(
    private val context: Context,
    private val db: LexoraDatabase,
    val prefs: LexoraPreferences
) {
    private val collectionDao: CollectionDao = db.collectionDao()
    private val entryDao: EntryDao = db.entryDao()
    private val reviewDao: ReviewRecordDao = db.reviewRecordDao()

    // ---- Collections ----

    fun observeCollections(): Flow<List<Collection>> =
        collectionDao.observeAll().map { list ->
            list.map { c -> c.toDomain(collectionDao.countEntries(c.id)) }
        }

    suspend fun getCollection(id: String): Collection? {
        val c = collectionDao.getById(id) ?: return null
        return c.toDomain(collectionDao.countEntries(id))
    }

    fun observeCollection(id: String): Flow<Collection?> =
        collectionDao.observeById(id).map { it?.toDomain(collectionDao.countEntries(it.id)) }

    suspend fun renameCollection(id: String, name: String) {
        val existing = collectionDao.getById(id) ?: return
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        collectionDao.update(existing.copy(name = trimmed))
    }

    suspend fun deleteCollection(id: String) {
        db.withTransaction {
            reviewDao.deleteByCollection(id)
            entryDao.deleteByCollection(id)
            collectionDao.deleteById(id)
        }
        clearSelectionsIfMissing()
    }

    // ---- Entries ----

    fun observeAllEntries(): Flow<List<VocabEntry>> =
        entryDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeEntriesByCollection(collectionId: String): Flow<List<VocabEntry>> =
        entryDao.observeByCollection(collectionId).map { list -> list.map { it.toDomain() } }

    fun searchEntries(query: String): Flow<List<VocabEntry>> =
        entryDao.search(query).map { list -> list.map { it.toDomain() } }

    fun observeEntry(id: String): Flow<VocabEntry?> =
        entryDao.observeById(id).map { it?.toDomain() }

    suspend fun getEntry(id: String): VocabEntry? = entryDao.getById(id)?.toDomain()

    suspend fun addManualEntry(collectionId: String, actual: String, transcription: String, meaning: String): Result<VocabEntry> {
        return runCatching {
            val a = actual.trim()
            val t = transcription.trim()
            val m = meaning.trim()
            require(a.isNotBlank() && t.isNotBlank() && m.isNotBlank()) { "All fields are required." }
            val existing = entryDao.findDuplicate(collectionId, a, m)
            if (existing != null) error("An entry with this word and meaning already exists in the collection.")
            val maxPos = entryDao.getMaxPosition(collectionId) ?: 0
            val entry = VocabEntry(
                collectionId = collectionId,
                position = maxPos + 1,
                actual = a,
                transcription = t,
                meaning = m
            )
            entryDao.insert(entry.toEntity())
            entry
        }
    }

    suspend fun updateEntry(entry: VocabEntry) {
        // Preserve learning history: update text/position only.
        val existing = entryDao.getById(entry.id) ?: return
        val a = entry.actual.trim()
        val t = entry.transcription.trim()
        val m = entry.meaning.trim()
        if (a.isBlank() || t.isBlank() || m.isBlank()) return
        entryDao.update(
            existing.copy(
                actual = a,
                transcription = t,
                meaning = m,
                position = entry.position,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteEntry(id: String) {
        entryDao.deleteById(id)
        clearSelectionsIfMissing()
    }

    // ---- Import / Restore ----

    suspend fun parseImport(uri: Uri, fileName: String): Result<ParsedImport> {
        return runCatching {
            // Try full backup first for JSON.
            val backup = context.contentResolver.openInputStream(uri)?.use { input ->
                ImportParsers.parseBackup(input, fileName)
            }
            if (backup != null) {
                ParsedImport.Backup(backup)
            } else {
                val preview = context.contentResolver.openInputStream(uri)?.use { input ->
                    ImportParsers.parse(input, fileName)
                } ?: error("Could not open the selected file.")
                ParsedImport.Simple(preview)
            }
        }
    }

    /**
     * Confirm a simple import. mode = MERGE keeps existing entries (skips duplicates) or REPLACE overwrites collection entries.
     * Returns Pair(collectionId, importedCount).
     */
    suspend fun confirmImport(
        preview: ImportPreview,
        mode: ImportMode,
        targetCollectionId: String? = null,
        collectionName: String? = null
    ): Result<Pair<String, Int>> {
        return runCatching {
            require(preview.entries.isNotEmpty()) { "There are no valid entries to import." }
            val name = collectionName?.trim().takeUnless { it.isNullOrBlank() } ?: preview.language
            val now = System.currentTimeMillis()
            var collectionId = ""
            var imported = 0
            db.withTransaction {
                collectionId = when {
                    mode == ImportMode.REPLACE && targetCollectionId != null -> {
                        // Replace: clear existing entries/records, keep collection.
                        reviewDao.deleteByCollection(targetCollectionId)
                        entryDao.deleteByCollection(targetCollectionId)
                        val existing = collectionDao.getById(targetCollectionId)
                        if (existing != null) {
                            collectionDao.update(
                                existing.copy(
                                    name = name,
                                    language = preview.language.ifBlank { existing.language },
                                    transcriptionLanguage = preview.transcriptionLanguage
                                )
                            )
                        }
                        targetCollectionId
                    }
                    mode == ImportMode.MERGE && targetCollectionId != null -> targetCollectionId
                    else -> {
                        val newId = UUID.randomUUID().toString()
                        collectionDao.insert(
                            Collection(
                                id = newId,
                                name = name,
                                language = preview.language,
                                transcriptionLanguage = preview.transcriptionLanguage,
                                createdAt = now
                            ).toEntity()
                        )
                        newId
                    }
                }

                val startPos = if (mode == ImportMode.MERGE) (entryDao.getMaxPosition(collectionId) ?: 0) else 0
                val toInsert = mutableListOf<com.lexora.app.data.local.db.VocabEntryEntity>()
                for ((index, e) in preview.entries.withIndex()) {
                    val dup = entryDao.findDuplicate(collectionId, e.actual, e.meaning)
                    if (dup != null) continue
                    imported++
                    toInsert.add(
                        VocabEntry(
                            collectionId = collectionId,
                            position = startPos + index + 1,
                            actual = e.actual,
                            transcription = e.transcription,
                            meaning = e.meaning,
                            createdAt = now,
                            updatedAt = now
                        ).toEntity()
                    )
                }
                if (toInsert.isNotEmpty()) entryDao.insertAll(toInsert)
            }
            clearSelectionsIfMissing()
            Pair(collectionId, imported)
        }
    }

    /**
     * Restore a full backup (collection + entries + review history).
     * REPLACE restores into targetCollectionId (overwriting its contents).
     * MERGE restores entries into targetCollectionId, skipping duplicates by actual+meaning.
     * NEW_COLLECTION restores as a new collection (uses backup IDs when safe).
     */
    suspend fun restoreBackup(
        backup: BackupPayload,
        mode: ImportMode,
        targetCollectionId: String? = null,
        collectionName: String? = null
    ): Result<Pair<String, Int>> {
        return runCatching {
            require(backup.entries.isNotEmpty()) { "Backup has no entries to restore." }
            val name = collectionName?.trim().takeUnless { it.isNullOrBlank() } ?: backup.collection.name
            var collectionId = ""
            var imported = 0
            db.withTransaction {
                when {
                    mode == ImportMode.REPLACE && targetCollectionId != null -> {
                        collectionId = targetCollectionId
                        reviewDao.deleteByCollection(collectionId)
                        entryDao.deleteByCollection(collectionId)
                        val existing = collectionDao.getById(collectionId)
                        val base = backup.collection.copy(id = collectionId, name = name)
                        if (existing == null) collectionDao.insert(base.toEntity()) else collectionDao.update(base.copy(createdAt = existing.createdAt).toEntity())
                        val entries = backup.entries.mapIndexed { i, e -> e.copy(collectionId = collectionId, position = i + 1).toEntity() }
                        entryDao.upsertAll(entries)
                        val allowed = entries.map { it.id }.toSet()
                        val records = backup.reviewRecords.filter { it.entryId in allowed }.map { it.toEntity() }
                        if (records.isNotEmpty()) reviewDao.upsertAll(records)
                        imported = entries.size
                    }
                    mode == ImportMode.MERGE && targetCollectionId != null -> {
                        collectionId = targetCollectionId
                        val existingCol = collectionDao.getById(collectionId)
                        if (existingCol != null && existingCol.name.isBlank()) {
                            collectionDao.update(existingCol.copy(name = name))
                        }
                        val startPos = entryDao.getMaxPosition(collectionId) ?: 0
                        val toInsert = mutableListOf<com.lexora.app.data.local.db.VocabEntryEntity>()
                        val idMap = mutableMapOf<String, String>() // old -> new (for merged dupes not inserted)
                        for ((index, e) in backup.entries.withIndex()) {
                            val dup = entryDao.findDuplicate(collectionId, e.actual, e.meaning)
                            if (dup != null) {
                                idMap[e.id] = dup.id
                                continue
                            }
                            val newId = if (entryDao.getById(e.id) == null) e.id else UUID.randomUUID().toString()
                            imported++
                            toInsert.add(
                                e.copy(
                                    id = newId,
                                    collectionId = collectionId,
                                    position = startPos + index + 1,
                                    updatedAt = System.currentTimeMillis()
                                ).toEntity()
                            )
                        }
                        if (toInsert.isNotEmpty()) entryDao.upsertAll(toInsert)
                        // For merged imports we do not import review history to avoid corrupting existing stats.
                    }
                    else -> {
                        // New collection restore. Keep backup IDs if they don't collide.
                        val desiredId = backup.collection.id
                        val existing = collectionDao.getById(desiredId)
                        collectionId = if (existing == null) desiredId else UUID.randomUUID().toString()
                        val col = backup.collection.copy(id = collectionId, name = name)
                        collectionDao.insert(col.toEntity())
                        val entries = backup.entries.mapIndexed { i, e ->
                            val eid = if (collectionId == desiredId) e.id else UUID.randomUUID().toString()
                            e.copy(id = eid, collectionId = collectionId, position = i + 1)
                        }
                        val entryEntities = entries.map { it.toEntity() }
                        entryDao.upsertAll(entryEntities)
                        imported = entryEntities.size
                        val idMap = backup.entries.mapIndexed { idx, e -> e.id to entries[idx].id }.toMap()
                        val allowed = entries.map { it.id }.toSet()
                        val records = backup.reviewRecords.mapNotNull { r ->
                            val mappedEntryId = idMap[r.entryId] ?: return@mapNotNull null
                            if (mappedEntryId !in allowed) return@mapNotNull null
                            val rid = r.id
                            r.copy(entryId = mappedEntryId, id = rid).toEntity()
                        }
                        if (records.isNotEmpty()) reviewDao.upsertAll(records)
                    }
                }
            }
            clearSelectionsIfMissing()
            Pair(collectionId, imported)
        }
    }

    // ---- Export ----

    suspend fun exportCollection(collectionId: String, uri: Uri): Result<Unit> {
        val collection = getCollection(collectionId) ?: return Result.failure(IllegalArgumentException("Collection not found"))
        val entries = entryDao.getByCollection(collectionId).map { it.toDomain() }
        val entryIds = entries.map { it.id }.toSet()
        val records = reviewDao.getAll().map { it.toDomain() }.filter { it.entryId in entryIds }
        return ExportService.exportCollection(context, uri, collection, entries, records)
    }

    // ---- Learning / Discovery ----

    suspend fun getDiscoveryEntry(): VocabEntry? {
        val prefsSnap = prefs.flow.first()
        val selectedId = prefsSnap.discovery.selectedEntryId
        if (selectedId != null) {
            val existing = entryDao.getById(selectedId)?.toDomain()
            if (existing != null && existing.status == LearningStatus.NEW) return existing
        }
        // Pick next NEW entry in source order
        val next = entryDao.getFirstNew()?.toDomain()
        prefs.setDiscoverySelection(next?.id)
        return next
    }

    suspend fun advanceDiscovery(): VocabEntry? {
        val current = getDiscoveryEntry()
        // Mark current as LEARNING if it was NEW (discovered) so it enters revision.
        if (current != null && current.status == LearningStatus.NEW) {
            val updated = current.copy(
                status = LearningStatus.LEARNING,
                nextReviewAt = System.currentTimeMillis(), // due now so it enters revision
                updatedAt = System.currentTimeMillis()
            )
            entryDao.update(updated.toEntity())
        }
        // pick next NEW different from current
        val next = entryDao.getFirstNew()?.toDomain()
        prefs.setDiscoverySelection(next?.id)
        return next
    }

    /**
     * Move selection to another NEW entry without changing the current entry's learning state.
     * Used for "Skip for now" (manual). If there is no alternative, keeps current selection.
     */
    suspend fun skipDiscovery(): VocabEntry? {
        val current = getDiscoveryEntry()
        val newEntries = entryDao.observeNew().first().map { it.toDomain() }
        if (newEntries.isEmpty()) {
            prefs.setDiscoverySelection(null)
            return null
        }
        val alternative = if (current == null) {
            newEntries.first()
        } else {
            val idx = newEntries.indexOfFirst { it.id == current.id }
            when {
                newEntries.size == 1 -> current
                idx == -1 -> newEntries.first()
                idx + 1 < newEntries.size -> newEntries[idx + 1]
                else -> newEntries.first() // wrap around
            }
        }
        prefs.setDiscoverySelection(alternative.id)
        return alternative
    }

    suspend fun markDiscovered(entryId: String) {
        val entry = entryDao.getById(entryId)?.toDomain() ?: return
        if (entry.status == LearningStatus.NEW) {
            val updated = entry.copy(
                status = LearningStatus.LEARNING,
                nextReviewAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            entryDao.update(updated.toEntity())
        }
        // Advance selection to next new
        val next = entryDao.getFirstNew()?.toDomain()
        prefs.setDiscoverySelection(next?.id)
    }

    // ---- Revision ----

    suspend fun getRevisionEntry(): VocabEntry? {
        val prefsSnap = prefs.flow.first()
        val selectedId = prefsSnap.revision.selectedEntryId
        if (selectedId != null) {
            val existing = entryDao.getById(selectedId)?.toDomain()
            if (existing != null && existing.status != LearningStatus.NEW) return existing
        }
        return pickNextRevision(null)
    }

    private suspend fun pickNextRevision(excludeId: String?): VocabEntry? {
        val now = System.currentTimeMillis()
        val due = entryDao.getDueForReview(now).map { it.toDomain() }
        val candidate = due.firstOrNull { it.id != excludeId } ?: due.firstOrNull()
        if (candidate != null) {
            prefs.setRevisionSelection(candidate.id)
            return candidate
        }
        // Fallback: any learning/learned entry (not due yet) so the widget is not empty
        val all = entryDao.observeLearnedOrLearning().first().map { it.toDomain() }
        val fallback = all.firstOrNull { it.id != excludeId } ?: all.firstOrNull()
        prefs.setRevisionSelection(fallback?.id)
        return fallback
    }

    suspend fun applyReview(entryId: String, quality: ReviewQuality): VocabEntry? {
        val entry = entryDao.getById(entryId)?.toDomain() ?: return null
        val result = SpacedRepetition.apply(entry, quality)
        val updated = entry.copy(
            status = result.status,
            reviewCount = entry.reviewCount + 1,
            lastReviewedAt = result.lastReviewedAt,
            nextReviewAt = result.nextReviewAt,
            lastQuality = quality,
            easeFactor = result.easeFactor,
            intervalDays = result.intervalDays,
            updatedAt = System.currentTimeMillis()
        )
        entryDao.update(updated.toEntity())
        reviewDao.insert(
            ReviewRecord(
                entryId = entryId,
                quality = quality,
                reviewedAt = result.lastReviewedAt,
                intervalDaysAfter = result.intervalDays
            ).toEntity()
        )
        // Pick next revision, avoiding the one just reviewed when possible
        return pickNextRevision(excludeId = entryId)
    }

    // ---- Progress ----

    fun observeProgress(): Flow<ProgressStats> {
        val total = entryDao.observeTotalCount()
        val newC = entryDao.observeCountByStatus(LearningStatus.NEW.name)
        val learningC = entryDao.observeCountByStatus(LearningStatus.LEARNING.name)
        val learnedC = entryDao.observeCountByStatus(LearningStatus.LEARNED.name)
        // Compute due from observed entries so it updates when entries change (not tied to a fixed "now").
        val dueC = entryDao.observeLearnedOrLearning().map { list ->
            val now = System.currentTimeMillis()
            list.count { it.nextReviewAt != null && it.nextReviewAt <= now }
        }
        val reviewCount = reviewDao.observeTotalCount()
        val positive = reviewDao.observePositiveCount()

        val counts = combine(total, newC, learningC, learnedC, dueC) { t, n, l, ld, due ->
            intArrayOf(t, n, l, ld, due)
        }
        val reviews = combine(reviewCount, positive) { rc, pos -> rc to pos }

        return combine(counts, reviews) { c, r ->
            val rc = r.first
            val pos = r.second
            val accuracy = if (rc == 0) 0 else ((pos.toFloat() / rc.toFloat()) * 100).toInt()
            ProgressStats(
                total = c[0],
                newCount = c[1],
                learningCount = c[2],
                learnedCount = c[3],
                dueForReview = c[4],
                totalReviews = rc,
                accuracyPercent = accuracy
            )
        }
    }

    fun observeRecentReviews(limit: Int = 20): Flow<List<ReviewRecord>> =
        reviewDao.observeRecent(limit).map { it.map { r -> r.toDomain() } }

    // ---- Helpers for widgets ----

    suspend fun getCollectionName(collectionId: String): String =
        collectionDao.getById(collectionId)?.name ?: ""

    suspend fun ensureDiscoverySelection() {
        val p = prefs.flow.first()
        val selectedId = p.discovery.selectedEntryId
        if (selectedId != null) {
            val existing = entryDao.getById(selectedId)?.toDomain()
            if (existing != null && existing.status == LearningStatus.NEW) return
        }
        val next = entryDao.getFirstNew()?.toDomain()
        prefs.setDiscoverySelection(next?.id)
    }

    suspend fun ensureRevisionSelection() {
        val p = prefs.flow.first()
        val selectedId = p.revision.selectedEntryId
        if (selectedId != null) {
            val existing = entryDao.getById(selectedId)?.toDomain()
            if (existing != null && existing.status != LearningStatus.NEW) return
        }
        pickNextRevision(null)
    }

    private suspend fun clearSelectionsIfMissing() {
        val p = prefs.flow.first()
        val discovery = p.discovery.selectedEntryId
        if (discovery != null) {
            val e = entryDao.getById(discovery)?.toDomain()
            if (e == null || e.status != LearningStatus.NEW) ensureDiscoverySelection()
        }
        val revision = p.revision.selectedEntryId
        if (revision != null) {
            val e = entryDao.getById(revision)?.toDomain()
            if (e == null || e.status == LearningStatus.NEW) ensureRevisionSelection()
        }
    }
}

enum class ImportMode { NEW_COLLECTION, MERGE, REPLACE }
