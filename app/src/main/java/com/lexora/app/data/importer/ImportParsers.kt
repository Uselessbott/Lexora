package com.lexora.app.data.importer

import com.lexora.app.domain.model.BackupPayload
import com.lexora.app.domain.model.Collection
import com.lexora.app.domain.model.ImportEntry
import com.lexora.app.domain.model.ImportPreview
import com.lexora.app.domain.model.LearningStatus
import com.lexora.app.domain.model.ReviewQuality
import com.lexora.app.domain.model.ReviewRecord
import com.lexora.app.domain.model.VocabEntry
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.StringReader
import java.nio.charset.Charset
import java.util.UUID

/**
 * Parses vocabulary files into an ImportPreview (simple import) or BackupPayload (full restore).
 * Supported: JSON, CSV, XML, TSV, TXT.
 * Every entry must contain ACTUAL, TRANSCRIPTION, MEANING.
 */
object ImportParsers {

    fun parse(input: InputStream, fileName: String): ImportPreview {
        val bytes = input.readBytes()
        val text = decodeText(bytes)
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "json" -> parseJson(text, fileName)
            "csv" -> parseDelimited(text, fileName, ',', "CSV")
            "tsv" -> parseDelimited(text, fileName, '\t', "TSV")
            "txt" -> parseTxt(text, fileName)
            "xml" -> parseXml(text, fileName)
            else -> {
                val trimmed = text.trimStart()
                when {
                    trimmed.startsWith("{") || trimmed.startsWith("[") -> parseJson(text, fileName)
                    trimmed.startsWith("<") -> parseXml(text, fileName)
                    trimmed.contains('\t') -> parseDelimited(text, fileName, '\t', "TXT")
                    else -> parseDelimited(text, fileName, ',', "TXT")
                }
            }
        }
    }

    /**
     * Parse a Lexora JSON backup (full-fidelity). Returns null if not a backup.
     * Throws IllegalArgumentException for invalid backup payloads.
     */
    fun parseBackup(input: InputStream, fileName: String): BackupPayload? {
        val bytes = input.readBytes()
        val text = decodeText(bytes).trim()
        if (!text.startsWith("{")) return null
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val isBackup = obj.optString("format") == "lexora-backup" || (obj.has("collection") && obj.opt("collection") is JSONObject && obj.optJSONArray("entries") != null && obj.optJSONObject("collection")?.has("id") == true)
        if (!isBackup) return null
        return parseBackupObject(obj, fileName)
    }

    private fun parseBackupObject(obj: JSONObject, fileName: String): BackupPayload {
        val warnings = mutableListOf<String>()
        val colObj = obj.optJSONObject("collection") ?: throw IllegalArgumentException("Backup is missing the collection object.")
        val name = colObj.optString("name", obj.optString("name", fileName.substringBeforeLast('.'))).ifBlank { fileName.substringBeforeLast('.') }
        val language = colObj.optString("language", obj.optString("language", name)).ifBlank { name }
        val transcriptionLanguage = colObj.optString("transcription_language", obj.optString("transcription_language", obj.optString("transcriptionLanguage", "")))
        val collectionId = colObj.optString("id").ifBlank { UUID.randomUUID().toString() }
        val createdAt = colObj.optLong("created_at", colObj.optLong("createdAt", System.currentTimeMillis()))

        val entriesArr = obj.optJSONArray("entries") ?: JSONArray()
        if (entriesArr.length() == 0) throw IllegalArgumentException("Backup contains no entries.")

        val seenIds = mutableSetOf<String>()
        val seenKeys = mutableSetOf<String>()
        val entries = mutableListOf<VocabEntry>()
        for (i in 0 until entriesArr.length()) {
            val e = entriesArr.optJSONObject(i) ?: continue
            val actual = e.optString("actual", "").trim()
            val transcription = e.optString("transcription", "").trim()
            val meaning = e.optString("meaning", "").trim()
            val err = validate(actual, transcription, meaning, i + 1)
            if (err != null) { warnings.add(err); continue }
            val id = e.optString("id").ifBlank { UUID.randomUUID().toString() }
            if (!seenIds.add(id)) { warnings.add("Row ${i + 1}: duplicate entry id skipped."); continue }
            val dupKey = "${actual.lowercase()}||${meaning.lowercase()}"
            if (!seenKeys.add(dupKey)) { warnings.add("Row ${i + 1}: duplicate entry skipped."); continue }
            val isLearned = e.optBoolean("is_learned", e.optBoolean("isLearned", false))
            val parsedStatus = runCatching { LearningStatus.valueOf(e.optString("status", "NEW")) }.getOrDefault(LearningStatus.NEW)
            val status = if (isLearned && parsedStatus == LearningStatus.NEW) LearningStatus.LEARNING else parsedStatus
            val lastQuality = e.optString("last_quality", e.optString("lastQuality", "")).takeIf { it.isNotBlank() }
                ?.let { runCatching { ReviewQuality.valueOf(it) }.getOrNull() }
            entries.add(
                VocabEntry(
                    id = id,
                    collectionId = collectionId,
                    position = e.optInt("position", entries.size + 1),
                    actual = actual,
                    transcription = transcription,
                    meaning = meaning,
                    isLearned = isLearned,
                    status = status,
                    reviewCount = e.optInt("review_count", e.optInt("reviewCount", 0)).coerceAtLeast(0),
                    lastReviewedAt = e.optLongOrNull("last_reviewed_at") ?: e.optLongOrNull("lastReviewedAt"),
                    nextReviewAt = e.optLongOrNull("next_review_at") ?: e.optLongOrNull("nextReviewAt"),
                    lastQuality = lastQuality,
                    easeFactor = e.optDouble("ease_factor", e.optDouble("easeFactor", 2.5)).toFloat().coerceIn(1.3f, 3.0f),
                    intervalDays = e.optInt("interval_days", e.optInt("intervalDays", 0)).coerceAtLeast(0),
                    createdAt = e.optLong("created_at", e.optLong("createdAt", System.currentTimeMillis())),
                    updatedAt = e.optLong("updated_at", e.optLong("updatedAt", System.currentTimeMillis()))
                )
            )
        }
        if (entries.isEmpty()) throw IllegalArgumentException("Backup has no valid entries to restore.")

        // Normalize positions to preserve order while ensuring uniqueness/sequence
        val normalized = entries.sortedWith(compareBy<VocabEntry> { it.position }.thenBy { it.createdAt })
            .mapIndexed { idx, e -> e.copy(position = idx + 1, collectionId = collectionId) }

        val entryIds = normalized.map { it.id }.toSet()
        val recordsArr = obj.optJSONArray("review_records") ?: obj.optJSONArray("reviewRecords") ?: JSONArray()
        val recordIds = mutableSetOf<String>()
        val records = mutableListOf<ReviewRecord>()
        for (i in 0 until recordsArr.length()) {
            val r = recordsArr.optJSONObject(i) ?: continue
            val entryId = r.optString("entry_id", r.optString("entryId", ""))
            if (entryId.isBlank() || entryId !in entryIds) { warnings.add("Review record ${i + 1}: references unknown entry; skipped."); continue }
            val id = r.optString("id").ifBlank { UUID.randomUUID().toString() }
            if (!recordIds.add(id)) { warnings.add("Review record ${i + 1}: duplicate id skipped."); continue }
            val quality = runCatching { ReviewQuality.valueOf(r.optString("quality", "FORGOT")) }.getOrDefault(ReviewQuality.FORGOT)
            records.add(
                ReviewRecord(
                    id = id,
                    entryId = entryId,
                    quality = quality,
                    reviewedAt = r.optLong("reviewed_at", r.optLong("reviewedAt", System.currentTimeMillis())),
                    intervalDaysAfter = r.optInt("interval_days_after", r.optInt("intervalDaysAfter", 0)).coerceAtLeast(0)
                )
            )
        }

        val collection = Collection(
            id = collectionId,
            name = name,
            language = language,
            transcriptionLanguage = transcriptionLanguage,
            createdAt = createdAt,
            entryCount = normalized.size
        )
        return BackupPayload(collection = collection, entries = normalized, reviewRecords = records, warnings = warnings)
    }

    private fun parseJson(text: String, fileName: String): ImportPreview {
        val errors = mutableListOf<String>()
        val entries = mutableListOf<ImportEntry>()
        var language = fileName.substringBeforeLast('.')
        var transcriptionLanguage = ""
        try {
            val trimmed = text.trim()
            val arr = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> {
                    val obj = JSONObject(trimmed)
                    language = obj.optString("language", language)
                    transcriptionLanguage = obj.optString("transcription_language", obj.optString("transcriptionLanguage", ""))
                    // If this is a backup, still allow simple import of its entries
                    val colObj = obj.optJSONObject("collection")
                    if (colObj != null) {
                        if (language.isBlank() || language == fileName.substringBeforeLast('.')) {
                            language = colObj.optString("language", language)
                        }
                        if (transcriptionLanguage.isBlank()) {
                            transcriptionLanguage = colObj.optString("transcription_language", colObj.optString("transcriptionLanguage", ""))
                        }
                    }
                    obj.optJSONArray("entries") ?: JSONArray()
                }
            }
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val actual = o.optString("actual", "").trim()
                val transcription = o.optString("transcription", "").trim()
                val meaning = o.optString("meaning", "").trim()
                val err = validate(actual, transcription, meaning, i + 1)
                if (err != null) { errors.add(err); continue }
                entries.add(ImportEntry(entries.size + 1, actual, transcription, meaning))
            }
        } catch (e: Exception) {
            errors.add("Could not read JSON: ${e.message ?: "invalid format"}")
        }
        return buildPreview(fileName, "JSON", language, transcriptionLanguage, entries, errors)
    }

    private fun parseDelimited(text: String, fileName: String, delimiter: Char, format: String): ImportPreview {
        val errors = mutableListOf<String>()
        val entries = mutableListOf<ImportEntry>()
        val rows = parseDelimitedRows(text, delimiter).filter { row -> row.any { it.isNotBlank() } }
        if (rows.isEmpty()) {
            return buildPreview(fileName, format, fileName.substringBeforeLast('.'), "", emptyList(), listOf("The file is empty."))
        }
        val header = rows.first().map { it.trim().lowercase() }
        val hasHeader = header.contains("actual") || header.contains("meaning") || header.contains("transcription")
        val startIndex = if (hasHeader) 1 else 0
        val idxActual = header.indexOf("actual").takeIf { it >= 0 } ?: 0
        val idxTrans = header.indexOf("transcription").takeIf { it >= 0 } ?: 1
        val idxMeaning = header.indexOf("meaning").takeIf { it >= 0 } ?: 2

        for (i in startIndex until rows.size) {
            val cols = rows[i]
            val actual = cols.getOrNull(idxActual)?.trim().orEmpty()
            val transcription = cols.getOrNull(idxTrans)?.trim().orEmpty()
            val meaning = cols.getOrNull(idxMeaning)?.trim().orEmpty()
            val rowNum = i + 1
            val err = validate(actual, transcription, meaning, rowNum)
            if (err != null) { errors.add(err); continue }
            entries.add(ImportEntry(entries.size + 1, actual, transcription, meaning))
        }
        return buildPreview(fileName, format, fileName.substringBeforeLast('.'), "", entries, errors)
    }

    private fun parseTxt(text: String, fileName: String): ImportPreview {
        val delimiter = when {
            text.contains('\t') -> '\t'
            text.contains('|') -> '|'
            text.contains(';') -> ';'
            else -> ','
        }
        return parseDelimited(text, fileName, delimiter, "TXT")
    }

    private fun parseXml(text: String, fileName: String): ImportPreview {
        val errors = mutableListOf<String>()
        val entries = mutableListOf<ImportEntry>()
        var language = fileName.substringBeforeLast('.')
        var transcriptionLanguage = ""
        try {
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = false
            val parser = factory.newPullParser()
            parser.setInput(StringReader(text))
            var event = parser.eventType
            var actual = ""; var transcription = ""; var meaning = ""
            var inEntry = false
            var currentTag: String? = null
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.lowercase()
                        if (currentTag == "entry" || currentTag == "word" || currentTag == "item") {
                            inEntry = true; actual = ""; transcription = ""; meaning = ""
                        }
                        if (currentTag == "collection" || currentTag == "vocabulary") {
                            language = parser.getAttributeValue(null, "language") ?: language
                            transcriptionLanguage = parser.getAttributeValue(null, "transcription_language")
                                ?: parser.getAttributeValue(null, "transcriptionLanguage") ?: transcriptionLanguage
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val t = parser.text.orEmpty()
                        if (t.isNotEmpty()) {
                            when (currentTag) {
                                "language" -> if (!inEntry) language = t.trim()
                                "transcription_language", "transcriptionlanguage" -> if (!inEntry) transcriptionLanguage = t.trim()
                                "actual", "word", "term", "original" -> actual = (actual + t).trim()
                                "transcription", "reading", "romanization" -> transcription = (transcription + t).trim()
                                "meaning", "translation", "definition" -> meaning = (meaning + t).trim()
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.lowercase()
                        if (name == "entry" || name == "word" || name == "item") {
                            val rowNum = entries.size + errors.size + 1
                            val err = validate(actual, transcription, meaning, rowNum)
                            if (err != null) errors.add(err)
                            else entries.add(ImportEntry(entries.size + 1, actual, transcription, meaning))
                            inEntry = false
                        }
                        currentTag = null
                    }
                }
                event = parser.next()
            }
        } catch (e: Exception) {
            errors.add("Could not read XML: ${e.message ?: "invalid format"}")
        }
        return buildPreview(fileName, "XML", language, transcriptionLanguage, entries, errors)
    }

    private fun validate(actual: String, transcription: String, meaning: String, row: Int): String? {
        val missing = mutableListOf<String>()
        if (actual.isBlank()) missing.add("actual")
        if (transcription.isBlank()) missing.add("transcription")
        if (meaning.isBlank()) missing.add("meaning")
        return if (missing.isNotEmpty()) "Row $row is missing: ${missing.joinToString(", ")}" else null
    }

    private fun buildPreview(
        fileName: String,
        format: String,
        language: String,
        transcriptionLanguage: String,
        entries: List<ImportEntry>,
        errors: List<String>
    ): ImportPreview {
        val seen = mutableSetOf<String>()
        val unique = mutableListOf<ImportEntry>()
        val dupes = mutableListOf<ImportEntry>()
        for (e in entries) {
            val key = "${e.actual.lowercase()}||${e.meaning.lowercase()}"
            if (!seen.add(key)) dupes.add(e) else unique.add(e)
        }
        val renumbered = unique.mapIndexed { i, e -> e.copy(position = i + 1) }
        return ImportPreview(
            sourceName = fileName,
            format = format,
            language = language.ifBlank { fileName.substringBeforeLast('.') },
            transcriptionLanguage = transcriptionLanguage,
            entries = renumbered,
            duplicates = dupes,
            errors = errors
        )
    }

    // CSV/TSV parser supporting quoted fields and embedded newlines.
    private fun parseDelimitedRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val current = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        while (i < normalized.length) {
            val c = normalized[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < normalized.length && normalized[i + 1] == '"') {
                        sb.append('"'); i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    current.add(sb.toString()); sb.clear()
                }
                c == '\n' && !inQuotes -> {
                    current.add(sb.toString()); sb.clear()
                    rows.add(current.toList()); current.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty() || current.isNotEmpty()) {
            current.add(sb.toString())
            rows.add(current.toList())
        }
        return rows
    }

    private fun decodeText(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        // BOM handling (UTF-8, UTF-16 LE/BE)
        return when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> {
                val utf8 = String(bytes, Charsets.UTF_8)
                // If UTF-8 decoding produced replacement chars heavily, fall back to Windows-1252/ISO-8859-1
                val replacementCount = utf8.count { it == '\uFFFD' }
                if (replacementCount > 0 && replacementCount > utf8.length / 20) {
                    runCatching { String(bytes, Charset.forName("windows-1252")) }.getOrElse { utf8 }
                } else utf8
            }
        }
    }
}

private fun JSONObject.optLongOrNull(key: String): Long? =
    if (has(key) && !isNull(key)) optLong(key) else null
