package com.lexora.app.ui.screens.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lexora.app.LexoraApplication
import com.lexora.app.data.exporter.ExportService
import com.lexora.app.data.repository.ImportMode
import com.lexora.app.domain.model.Collection
import com.lexora.app.domain.model.BackupPayload
import com.lexora.app.domain.model.ImportPreview
import com.lexora.app.domain.model.LearningStatus
import com.lexora.app.domain.model.ParsedImport
import com.lexora.app.domain.model.VocabEntry
import com.lexora.app.ui.components.EmptyState
import com.lexora.app.ui.components.GhostButton
import com.lexora.app.ui.components.LexoraDivider
import com.lexora.app.ui.components.MetaLine
import com.lexora.app.ui.components.PrimaryButton
import com.lexora.app.ui.components.ScreenHeader
import com.lexora.app.ui.components.SecondaryButton
import com.lexora.app.ui.components.SectionLabel
import com.lexora.app.ui.components.Tag
import com.lexora.app.ui.theme.LexoraTheme
import com.lexora.app.widget.DiscoveryWidget
import com.lexora.app.widget.RevisionWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.launch

private enum class StatusFilter(val label: String) { ALL("All"), NEW("New"), LEARNING("Learning"), LEARNED("Learned") }
private enum class SortMode(val label: String) { ORDER("Source order"), ACTUAL("A-Z"), RECENT("Recently updated") }

@Composable
fun LibraryScreen(app: LexoraApplication) {
    val repo = app.repository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val c = LexoraTheme.colors

    val collections by repo.observeCollections().collectAsStateWithLifecycle(initialValue = emptyList())
    val allEntries by repo.observeAllEntries().collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedCollectionId by remember { mutableStateOf<String?>(null) } // null = all
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(StatusFilter.ALL) }
    var sortMode by remember { mutableStateOf(SortMode.ORDER) }

    // Dialog states
    var showAddEntry by remember { mutableStateOf(false) }
    var editEntry by remember { mutableStateOf<VocabEntry?>(null) }
    var deleteEntry by remember { mutableStateOf<VocabEntry?>(null) }
    var showImportPreview by remember { mutableStateOf<ImportPreview?>(null) }
    var pendingBackup by remember { mutableStateOf<BackupPayload?>(null) }
    var showBackupRestore by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var importMode by remember { mutableStateOf(ImportMode.NEW_COLLECTION) }
    var importTargetCollectionId by remember { mutableStateOf<String?>(null) }
    var importCollectionName by remember { mutableStateOf("") }
    var showImportOptions by remember { mutableStateOf(false) }
    var pendingPreview by remember { mutableStateOf<ImportPreview?>(null) }
    var exportCollectionId by remember { mutableStateOf<String?>(null) }
    var collectionToRename by remember { mutableStateOf<Collection?>(null) }
    var collectionToDelete by remember { mutableStateOf<Collection?>(null) }
    var newCollectionName by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = resolveFileName(context, uri)
            val result = repo.parseImport(uri, name)
            result.onSuccess { parsed ->
                when (parsed) {
                    is ParsedImport.Backup -> {
                        pendingBackup = parsed.payload
                        importCollectionName = parsed.payload.collection.name
                        importMode = ImportMode.NEW_COLLECTION
                        importTargetCollectionId = null
                        showBackupRestore = true
                    }
                    is ParsedImport.Simple -> {
                        pendingPreview = parsed.preview
                        importCollectionName = parsed.preview.language
                        importMode = ImportMode.NEW_COLLECTION
                        importTargetCollectionId = null
                        showImportOptions = true
                    }
                }
            }.onFailure { e ->
                importError = e.message ?: "Could not read the file."
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val cid = exportCollectionId ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = repo.exportCollection(cid, uri)
            exportCollectionId = null
            result.onFailure { e -> importError = e.message ?: "Export failed." }
        }
    }

    val filtered = remember(allEntries, selectedCollectionId, query, statusFilter, sortMode) {
        allEntries.asSequence()
            .filter { selectedCollectionId == null || it.collectionId == selectedCollectionId }
            .filter {
                when (statusFilter) {
                    StatusFilter.ALL -> true
                    StatusFilter.NEW -> it.status == LearningStatus.NEW
                    StatusFilter.LEARNING -> it.status == LearningStatus.LEARNING
                    StatusFilter.LEARNED -> it.isLearned
                }
            }
            .filter {
                val q = query.trim().lowercase()
                q.isEmpty() || it.actual.lowercase().contains(q) || it.transcription.lowercase().contains(q) || it.meaning.lowercase().contains(q)
            }
            .let { seq ->
                when (sortMode) {
                    SortMode.ORDER -> seq.sortedWith(compareBy({ it.collectionId }, { it.position }))
                    SortMode.ACTUAL -> seq.sortedBy { it.actual.lowercase() }
                    SortMode.RECENT -> seq.sortedByDescending { it.updatedAt }
                }
            }
            .toList()
    }

    val collectionNameById = remember(collections) { collections.associate { it.id to it.name } }

    Column(modifier = Modifier.fillMaxSize().background(c.background)) {
        Spacer(Modifier.height(12.dp))
        ScreenHeader(
            title = "Library",
            subtitle = "${allEntries.size} words across ${collections.size} collections",
            action = {
                Row {
                    IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = "Import", tint = c.textPrimary)
                    }
                    IconButton(onClick = {
                        if (collections.isNotEmpty()) {
                            val target = selectedCollectionId ?: collections.first().id
                            exportCollectionId = target
                            val name = collections.firstOrNull { it.id == target }?.let { com.lexora.app.data.exporter.ExportService.suggestedFileName(it) } ?: "lexora.json"
                            exportLauncher.launch(name)
                        }
                    }) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = "Export", tint = c.textPrimary)
                    }
                    IconButton(onClick = { showAddEntry = true }, enabled = collections.isNotEmpty()) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add word", tint = if (collections.isNotEmpty()) c.textPrimary else c.textSecondary)
                    }
                }
            }
        )

        // Search
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            placeholder = { Text("Search words, transcriptions, meanings") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(3.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.border,
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surface,
                cursorColor = c.accent,
                focusedTextColor = c.textPrimary,
                unfocusedTextColor = c.textPrimary
            )
        )

        Spacer(Modifier.height(12.dp))

        // Collection filter chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChipLabel("All collections", selected = selectedCollectionId == null) { selectedCollectionId = null }
            collections.forEach { col ->
                FilterChipLabel(col.name, selected = selectedCollectionId == col.id) { selectedCollectionId = col.id }
            }
            if (selectedCollectionId != null) {
                Spacer(Modifier.width(4.dp))
                val selected = collections.firstOrNull { it.id == selectedCollectionId }
                if (selected != null) {
                    GhostButton(text = "Rename", onClick = {
                        collectionToRename = selected
                        newCollectionName = selected.name
                    })
                    GhostButton(text = "Delete", onClick = { collectionToDelete = selected })
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Status + sort row
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusFilter.entries.forEach { f ->
                FilterChipLabel(f.label, selected = statusFilter == f, small = true) { statusFilter = f }
            }
            Spacer(Modifier.width(8.dp))
            Text("·", color = c.textSecondary)
            Spacer(Modifier.width(4.dp))
            SortMode.entries.forEach { s ->
                FilterChipLabel(s.label, selected = sortMode == s, small = true) { sortMode = s }
            }
        }

        Spacer(Modifier.height(8.dp))
        LexoraDivider(modifier = Modifier.padding(horizontal = 20.dp))

        if (collections.isEmpty()) {
            EmptyState(
                title = "Your library is empty",
                body = "Import a JSON, CSV, XML, TSV, or TXT file to create your first collection. You can also add words manually after creating a collection by importing.",
                actionLabel = "Import a file",
                onAction = { importLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.padding(top = 24.dp)
            )
        } else if (filtered.isEmpty()) {
            EmptyState(
                title = "No matches",
                body = "Nothing here matches your search or filters.",
                modifier = Modifier.padding(top = 24.dp)
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.id }) { entry ->
                    EntryRow(
                        entry = entry,
                        collectionName = collectionNameById[entry.collectionId] ?: "",
                        onLearnedChange = { isLearned ->
                            scope.launch {
                                repo.setEntryLearned(entry.id, isLearned)
                                DiscoveryWidget().updateAll(context)
                                RevisionWidget().updateAll(context)
                            }
                        },
                        onEdit = { editEntry = entry },
                        onDelete = { deleteEntry = entry }
                    )
                    LexoraDivider(modifier = Modifier.padding(horizontal = 20.dp))
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    // --- Dialogs ---

    if (importError != null) {
        AlertDialog(
            onDismissRequest = { importError = null },
            containerColor = c.surface,
            title = { Text("Import could not be completed", fontFamily = FontFamily.Serif) },
            text = { Text(importError ?: "", color = c.textSecondary) },
            confirmButton = { TextButton(onClick = { importError = null }) { Text("OK", color = c.accent) } }
        )
    }

    if (showImportOptions && pendingPreview != null) {
        val preview = pendingPreview!!
        ImportOptionsDialog(
            preview = preview,
            collections = collections,
            mode = importMode,
            targetCollectionId = importTargetCollectionId,
            collectionName = importCollectionName,
            onModeChange = { importMode = it },
            onTargetChange = { importTargetCollectionId = it },
            onNameChange = { importCollectionName = it },
            onDismiss = { showImportOptions = false; pendingPreview = null },
            onPreview = {
                showImportOptions = false
                showImportPreview = preview
            }
        )
    }

    if (showImportPreview != null) {
        val preview = showImportPreview!!
        ImportPreviewDialog(
            preview = preview,
            mode = importMode,
            targetName = when {
                importMode == ImportMode.NEW_COLLECTION -> importCollectionName.ifBlank { preview.language }
                else -> collections.firstOrNull { it.id == importTargetCollectionId }?.name ?: "Selected collection"
            },
            onDismiss = { showImportPreview = null; pendingPreview = null },
            onConfirm = {
                scope.launch {
                    val result = repo.confirmImport(
                        preview = preview,
                        mode = importMode,
                        targetCollectionId = if (importMode == ImportMode.NEW_COLLECTION) null else importTargetCollectionId,
                        collectionName = importCollectionName
                    )
                    result.onSuccess {
                        showImportPreview = null
                        pendingPreview = null
                    }.onFailure { e ->
                        importError = e.message ?: "Import failed."
                    }
                }
            }
        )
    }

    if (showBackupRestore && pendingBackup != null) {
        val backup = pendingBackup!!
        BackupRestoreDialog(
            backup = backup,
            collections = collections,
            mode = importMode,
            targetCollectionId = importTargetCollectionId,
            collectionName = importCollectionName,
            onModeChange = { importMode = it },
            onTargetChange = { importTargetCollectionId = it },
            onNameChange = { importCollectionName = it },
            onDismiss = { showBackupRestore = false; pendingBackup = null },
            onConfirm = {
                scope.launch {
                    val result = repo.restoreBackup(
                        backup = backup,
                        mode = importMode,
                        targetCollectionId = if (importMode == ImportMode.NEW_COLLECTION) null else importTargetCollectionId,
                        collectionName = importCollectionName
                    )
                    result.onSuccess {
                        showBackupRestore = false
                        pendingBackup = null
                    }.onFailure { e -> importError = e.message ?: "Restore failed." }
                }
            }
        )
    }

    if (showAddEntry) {
        AddEditEntryDialog(
            title = "Add word",
            collections = collections,
            initialCollectionId = selectedCollectionId ?: collections.firstOrNull()?.id,
            initialActual = "",
            initialTranscription = "",
            initialMeaning = "",
            onDismiss = { showAddEntry = false },
            onSave = { collectionId, actual, transcription, meaning ->
                scope.launch {
                    val r = repo.addManualEntry(collectionId, actual, transcription, meaning)
                    if (r.isSuccess) showAddEntry = false else importError = r.exceptionOrNull()?.message
                }
            }
        )
    }

    if (editEntry != null) {
        val e = editEntry!!
        AddEditEntryDialog(
            title = "Edit word",
            collections = collections,
            initialCollectionId = e.collectionId,
            initialActual = e.actual,
            initialTranscription = e.transcription,
            initialMeaning = e.meaning,
            lockCollection = true,
            onDismiss = { editEntry = null },
            onSave = { _, actual, transcription, meaning ->
                scope.launch {
                    repo.updateEntry(e.copy(actual = actual, transcription = transcription, meaning = meaning))
                    editEntry = null
                }
            }
        )
    }

    if (deleteEntry != null) {
        val e = deleteEntry!!
        AlertDialog(
            onDismissRequest = { deleteEntry = null },
            containerColor = c.surface,
            title = { Text("Delete this word?", fontFamily = FontFamily.Serif) },
            text = { Text("\"${e.actual}\" will be removed from your library. This cannot be undone.", color = c.textSecondary) },
            confirmButton = {
                TextButton(onClick = { scope.launch { repo.deleteEntry(e.id); deleteEntry = null } }) {
                    Text("Delete", color = c.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleteEntry = null }) { Text("Cancel", color = c.textSecondary) } }
        )
    }

    if (collectionToRename != null) {
        val col = collectionToRename!!
        AlertDialog(
            onDismissRequest = { collectionToRename = null },
            containerColor = c.surface,
            title = { Text("Rename collection", fontFamily = FontFamily.Serif) },
            text = {
                OutlinedTextField(
                    value = newCollectionName,
                    onValueChange = { newCollectionName = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repo.renameCollection(col.id, newCollectionName.trim().ifBlank { col.name }); collectionToRename = null }
                }) { Text("Save", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { collectionToRename = null }) { Text("Cancel", color = c.textSecondary) } }
        )
    }

    if (collectionToDelete != null) {
        val col = collectionToDelete!!
        AlertDialog(
            onDismissRequest = { collectionToDelete = null },
            containerColor = c.surface,
            title = { Text("Delete collection?", fontFamily = FontFamily.Serif) },
            text = { Text("\"${col.name}\" and all its words will be permanently removed. This cannot be undone.", color = c.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repo.deleteCollection(col.id)
                        if (selectedCollectionId == col.id) selectedCollectionId = null
                        collectionToDelete = null
                    }
                }) { Text("Delete", color = c.error) }
            },
            dismissButton = { TextButton(onClick = { collectionToDelete = null }) { Text("Cancel", color = c.textSecondary) } }
        )
    }
}

@Composable
private fun FilterChipLabel(label: String, selected: Boolean, small: Boolean = false, onClick: () -> Unit) {
    val c = LexoraTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(2.dp),
        color = if (selected) c.accentSoft else c.surface,
        border = BorderStroke(1.dp, if (selected) c.accent.copy(alpha = 0.5f) else c.border)
    ) {
        Text(
            text = label,
            style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            color = if (selected) c.accent else c.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun EntryRow(
    entry: VocabEntry,
    collectionName: String,
    onLearnedChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val c = LexoraTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.actual,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.textPrimary,
                    fontFamily = FontFamily.Serif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(10.dp))
                StatusTag(entry.status)
            }
            if (entry.transcription.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(entry.transcription, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            Spacer(Modifier.height(4.dp))
            Text(entry.meaning, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
            Spacer(Modifier.height(6.dp))
            MetaLine(buildString {
                if (collectionName.isNotBlank()) append(collectionName)
                append("  ·  #")
                append(entry.position)
            })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = entry.isLearned,
                    onCheckedChange = onLearnedChange,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "Learned",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                    modifier = Modifier.clickable { onLearnedChange(!entry.isLearned) }
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = c.textSecondary)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Edit") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                    onClick = { menuOpen = false; onEdit() }
                )
                DropdownMenuItem(
                    text = { Text("Delete") },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun StatusTag(status: LearningStatus) {
    val label = when (status) {
        LearningStatus.NEW -> "New"
        LearningStatus.LEARNING -> "Learning"
        LearningStatus.LEARNED -> "Learned"
    }
    Tag(label)
}

@Composable
private fun ImportOptionsDialog(
    preview: ImportPreview,
    collections: List<Collection>,
    mode: ImportMode,
    targetCollectionId: String?,
    collectionName: String,
    onModeChange: (ImportMode) -> Unit,
    onTargetChange: (String?) -> Unit,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onPreview: () -> Unit
) {
    val c = LexoraTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Import ${preview.format}", fontFamily = FontFamily.Serif) },
        text = {
            Column {
                Text("Found ${preview.entries.size} entries in \"${preview.sourceName}\".", color = c.textSecondary)
                if (preview.duplicates.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("${preview.duplicates.size} duplicate(s) inside the file will be skipped.", color = c.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                if (preview.errors.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("${preview.errors.size} row(s) had issues and will be skipped.", color = c.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                SectionLabel("Import as")
                Spacer(Modifier.height(8.dp))
                FilterChipLabel("New collection", selected = mode == ImportMode.NEW_COLLECTION) { onModeChange(ImportMode.NEW_COLLECTION) }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipLabel("Merge into existing", selected = mode == ImportMode.MERGE) { onModeChange(ImportMode.MERGE); if (targetCollectionId == null) onTargetChange(collections.firstOrNull()?.id) }
                    FilterChipLabel("Replace existing", selected = mode == ImportMode.REPLACE) { onModeChange(ImportMode.REPLACE); if (targetCollectionId == null) onTargetChange(collections.firstOrNull()?.id) }
                }
                Spacer(Modifier.height(12.dp))
                if (mode == ImportMode.NEW_COLLECTION) {
                    OutlinedTextField(
                        value = collectionName,
                        onValueChange = onNameChange,
                        label = { Text("Collection name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors()
                    )
                } else {
                    Text("Target collection:", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    if (collections.isEmpty()) {
                        Text("No collections available.", color = c.textSecondary)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            collections.forEach { col ->
                                FilterChipLabel(col.name, selected = targetCollectionId == col.id) { onTargetChange(col.id) }
                            }
                        }
                        if (mode == ImportMode.REPLACE) {
                            Spacer(Modifier.height(8.dp))
                            Text("Replace will remove existing entries in the selected collection before importing.", color = c.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onPreview,
                enabled = preview.entries.isNotEmpty() && (mode == ImportMode.NEW_COLLECTION || targetCollectionId != null)
            ) { Text("Preview", color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } }
    )
}

@Composable
private fun ImportPreviewDialog(
    preview: ImportPreview,
    mode: ImportMode,
    targetName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val c = LexoraTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Preview import", fontFamily = FontFamily.Serif) },
        text = {
            Column {
                Text("${preview.entries.size} entries will be imported into \"$targetName\".", color = c.textSecondary)
                Spacer(Modifier.height(4.dp))
                Text("Format: ${preview.format} · Language: ${preview.language}", color = c.textSecondary, style = MaterialTheme.typography.bodySmall)
                if (preview.duplicates.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Skipped as duplicates (in file): ${preview.duplicates.size}", color = c.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                if (preview.errors.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Rows with issues (skipped): ${preview.errors.size}", color = c.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(12.dp))
                LexoraDivider()
                Spacer(Modifier.height(8.dp))
                preview.entries.take(8).forEach { e ->
                    Text("${e.position}. ${e.actual}", style = MaterialTheme.typography.titleSmall, color = c.textPrimary, fontFamily = FontFamily.Serif)
                    Text("${e.transcription} — ${e.meaning}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Spacer(Modifier.height(8.dp))
                }
                if (preview.entries.size > 8) {
                    Text("...and ${preview.entries.size - 8} more.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Import", color = c.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Back", color = c.textSecondary) } }
    )
}

@Composable
private fun BackupRestoreDialog(
    backup: BackupPayload,
    collections: List<Collection>,
    mode: ImportMode,
    targetCollectionId: String?,
    collectionName: String,
    onModeChange: (ImportMode) -> Unit,
    onTargetChange: (String?) -> Unit,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val c = LexoraTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Restore backup", fontFamily = FontFamily.Serif) },
        text = {
            Column {
                Text("${backup.entries.size} entries found in \"${backup.collection.name}\".", color = c.textSecondary)
                Spacer(Modifier.height(4.dp))
                Text("Includes learning progress${if (backup.reviewRecords.isNotEmpty()) " and ${backup.reviewRecords.size} review records" else ""}.", color = c.textSecondary, style = MaterialTheme.typography.bodySmall)
                if (backup.warnings.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("${backup.warnings.size} item(s) were skipped during validation.", color = c.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                SectionLabel("Restore as")
                Spacer(Modifier.height(8.dp))
                FilterChipLabel("New collection", selected = mode == ImportMode.NEW_COLLECTION) { onModeChange(ImportMode.NEW_COLLECTION) }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipLabel("Merge into existing", selected = mode == ImportMode.MERGE) { onModeChange(ImportMode.MERGE); if (targetCollectionId == null) onTargetChange(collections.firstOrNull()?.id) }
                    FilterChipLabel("Replace existing", selected = mode == ImportMode.REPLACE) { onModeChange(ImportMode.REPLACE); if (targetCollectionId == null) onTargetChange(collections.firstOrNull()?.id) }
                }
                Spacer(Modifier.height(12.dp))
                if (mode == ImportMode.NEW_COLLECTION) {
                    OutlinedTextField(
                        value = collectionName,
                        onValueChange = onNameChange,
                        label = { Text("Collection name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors()
                    )
                } else {
                    Text("Target collection:", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    if (collections.isEmpty()) {
                        Text("No collections available.", color = c.textSecondary)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            collections.forEach { col ->
                                FilterChipLabel(col.name, selected = targetCollectionId == col.id) { onTargetChange(col.id) }
                            }
                        }
                        if (mode == ImportMode.REPLACE) {
                            Spacer(Modifier.height(8.dp))
                            Text("Replace will remove existing entries and review history in the selected collection before restoring.", color = c.error, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Text("Merge imports entries and skips duplicates. Review history is not merged to avoid corrupting existing stats.", color = c.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = backup.entries.isNotEmpty() && (mode == ImportMode.NEW_COLLECTION || targetCollectionId != null)
            ) { Text("Restore", color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } }
    )
}

@Composable
private fun AddEditEntryDialog(
    title: String,
    collections: List<Collection>,
    initialCollectionId: String?,
    initialActual: String,
    initialTranscription: String,
    initialMeaning: String,
    lockCollection: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (collectionId: String, actual: String, transcription: String, meaning: String) -> Unit
) {
    val c = LexoraTheme.colors
    var collectionId by remember { mutableStateOf(initialCollectionId ?: collections.firstOrNull()?.id) }
    var actual by remember { mutableStateOf(initialActual) }
    var transcription by remember { mutableStateOf(initialTranscription) }
    var meaning by remember { mutableStateOf(initialMeaning) }
    val canSave = !collectionId.isNullOrBlank() && actual.isNotBlank() && transcription.isNotBlank() && meaning.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(title, fontFamily = FontFamily.Serif) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!lockCollection && collections.size > 1) {
                    Text("Collection", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        collections.forEach { col ->
                            FilterChipLabel(col.name, selected = collectionId == col.id) { collectionId = col.id }
                        }
                    }
                } else {
                    val name = collections.firstOrNull { it.id == collectionId }?.name ?: "Collection"
                    MetaLine("Collection: $name")
                }
                OutlinedTextField(value = actual, onValueChange = { actual = it }, label = { Text("Original word / phrase") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                OutlinedTextField(value = transcription, onValueChange = { transcription = it }, label = { Text("Transcription") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                OutlinedTextField(value = meaning, onValueChange = { meaning = it }, label = { Text("Meaning") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(collectionId!!, actual.trim(), transcription.trim(), meaning.trim()) }, enabled = canSave) { Text("Save", color = if (canSave) c.accent else c.textSecondary) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } }
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LexoraTheme.colors.accent,
    unfocusedBorderColor = LexoraTheme.colors.border,
    focusedContainerColor = LexoraTheme.colors.surface,
    unfocusedContainerColor = LexoraTheme.colors.surface,
    cursorColor = LexoraTheme.colors.accent,
    focusedTextColor = LexoraTheme.colors.textPrimary,
    unfocusedTextColor = LexoraTheme.colors.textPrimary
)

private fun resolveFileName(context: android.content.Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) cursor.getString(nameIndex) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "import.json"
    } catch (_: Exception) {
        uri.lastPathSegment?.substringAfterLast('/') ?: "import.json"
    }
}
