package com.lexora.app.data.exporter

import android.content.Context
import android.net.Uri
import com.lexora.app.domain.model.Collection
import com.lexora.app.domain.model.ReviewRecord
import com.lexora.app.domain.model.VocabEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter

/**
 * Exports a collection as a JSON file.
 *
 * Two goals:
 * - Human/import friendly (language + entries with actual/transcription/meaning).
 * - Full backup (stable IDs, sequence/position, learning progress, review history).
 *
 * The importer accepts both this backup format and simple vocabulary lists.
 */
object ExportService {

    const val FORMAT = "lexora-backup"
    const val VERSION = 1

    fun exportCollection(
        context: Context,
        uri: Uri,
        collection: Collection,
        entries: List<VocabEntry>,
        reviewRecords: List<ReviewRecord> = emptyList()
    ): Result<Unit> {
        return runCatching {
            val root = JSONObject()
            root.put("format", FORMAT)
            root.put("version", VERSION)
            root.put("exported_at", System.currentTimeMillis())

            val col = JSONObject()
            col.put("id", collection.id)
            col.put("name", collection.name)
            col.put("language", collection.language)
            col.put("transcription_language", collection.transcriptionLanguage)
            col.put("created_at", collection.createdAt)
            root.put("collection", col)

            // Top-level convenience fields for simple import compatibility
            root.put("language", collection.language)
            root.put("transcription_language", collection.transcriptionLanguage)
            root.put("name", collection.name)

            val arr = JSONArray()
            entries.sortedBy { it.position }.forEach { e ->
                val o = JSONObject()
                o.put("id", e.id)
                o.put("collection_id", e.collectionId)
                o.put("position", e.position)
                o.put("actual", e.actual)
                o.put("transcription", e.transcription)
                o.put("meaning", e.meaning)
                o.put("is_learned", e.isLearned)
                o.put("status", e.status.name)
                o.put("review_count", e.reviewCount)
                o.put("last_reviewed_at", e.lastReviewedAt)
                o.put("next_review_at", e.nextReviewAt)
                o.put("last_quality", e.lastQuality?.name)
                o.put("ease_factor", e.easeFactor.toDouble())
                o.put("interval_days", e.intervalDays)
                o.put("created_at", e.createdAt)
                o.put("updated_at", e.updatedAt)
                arr.put(o)
            }
            root.put("entries", arr)

            val history = JSONArray()
            reviewRecords.forEach { r ->
                val o = JSONObject()
                o.put("id", r.id)
                o.put("entry_id", r.entryId)
                o.put("quality", r.quality.name)
                o.put("reviewed_at", r.reviewedAt)
                o.put("interval_days_after", r.intervalDaysAfter)
                history.put(o)
            }
            root.put("review_records", history)

            context.contentResolver.openOutputStream(uri, "wt")?.use { os ->
                OutputStreamWriter(os, Charsets.UTF_8).use { writer ->
                    writer.write(root.toString(2))
                    writer.flush()
                }
            } ?: error("Could not open destination for writing.")
        }
    }

    fun suggestedFileName(collection: Collection): String {
        val safe = collection.name.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_')
        return "${safe.ifBlank { "lexora_collection" }}.json"
    }
}
