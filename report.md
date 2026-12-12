# LEXORA — Audit / Refinement Report (Source-only)

## Scope and constraints
- Performed a **source-only** audit and refinement of the existing LEXORA Android project in `C:\Users\Lahari\rom\LEXORA`.
- No Gradle/build/compile commands were run. No APK was installed, no emulator/device was launched, and no tests were executed.
- No new project was created. Changes were made in place; working files were not rewritten unnecessarily (except `DiscoveryWidget.kt`, which was restored after it was found empty during the audit).
- Runtime behavior is **not verified** (static inspection only).

## Files modified in this audit pass

### Data / schema / integrity
- `app/src/main/java/com/lexora/app/data/local/db/LexoraDatabase.kt`
  - Removed destructive migration fallback (kept out). Added explicit migration infrastructure (`addMigrations(*ALL_MIGRATIONS)`), versioned migration placeholder (`MIGRATION_1_2`, not registered while DB version remains 1), and documentation note to never use destructive fallback.
- `app/src/main/java/com/lexora/app/data/local/db/Daos.kt`
  - Added `upsert`/`upsertAll` helpers for collections/entries/review records to support safe restore.
  - Added `getAll()`/`getForEntry()` for review records and `deleteByCollection()` for consistent collection deletion.
- `app/src/main/java/com/lexora/app/data/local/db/Entities.kt`
  - Reviewed (no schema change). Confirmed stable IDs, learning fields, and review history entities are present.

### Domain / backup model
- `app/src/main/java/com/lexora/app/domain/model/Models.kt`
  - Added `BackupPayload` (full-fidelity restore payload) and `ParsedImport` (simple preview vs backup).

### Import / export / backup-restore
- `app/src/main/java/com/lexora/app/data/exporter/ExportService.kt`
  - Reworked export to produce a full JSON backup (`format=lexora-backup`, `version=1`) including collection metadata + stable ID, entry stable IDs/positions/learning fields/timestamps, and review history. Keeps top-level convenience fields for simple import compatibility. Uses UTF-8 output (`"wt"`).
- `app/src/main/java/com/lexora/app/data/importer/ImportParsers.kt`
  - Added `parseBackup()` for full-fidelity JSON backup restore with validation (required fields, duplicate IDs/entries, unknown review-record references skipped with warnings, position normalization).
  - Improved text decoding: UTF-8 BOM, UTF-16 LE/BE BOM handling, fallback to Windows-1252 when UTF-8 replacement chars indicate likely legacy encoding.
  - Hardened CSV/TSV/TXT parsing: supports quoted fields and embedded newlines, CRLF normalization, header detection includes `transcription`, filters blank rows.
  - Hardened XML parsing: accumulates text chunks safely and validates required fields; malformed XML reported as import error.
  - JSON parsing accepts backup-shaped objects (reads nested collection metadata) and reports invalid JSON cleanly.
- `app/src/main/java/com/lexora/app/data/repository/LexoraRepository.kt`
  - Added backup-aware `parseImport()` (detects backup JSON first, otherwise simple import).
  - Reworked `confirmImport()` to run transactionally, validate non-empty import, support NEW/MERGE/REPLACE safely, preserve sequential positions, skip duplicates by actual+meaning within collection, and clear selections only when needed.
  - Added `restoreBackup()` with transactional NEW/MERGE/REPLACE restore. REPLACE overwrites target contents (including review history) intentionally; MERGE skips duplicates and does **not** merge review history to avoid corrupting existing stats; NEW_COLLECTION restores stable IDs when safe and remaps IDs on collision.
  - Export now includes review history for the collection.
  - Delete collection now removes review records + entries + collection in a transaction.
  - `updateEntry()` preserves learning history (updates text/position/updatedAt only).
  - Added `skipDiscovery()` (rotates discovery without changing learning state).
  - Fixed progress `dueForReview` to be reactive (computed from observed entries) instead of using a fixed timestamp at flow creation.
  - Selection cleanup ensures discovery/revision selections remain valid after deletes/import/restore.

### Learning / widget scheduling / UI
- `app/src/main/java/com/lexora/app/learning/SpacedRepetition.kt`
  - Reviewed (no logic change needed). Confirmed initial intervals match spec (Forgot 1d, Difficult 1d, Remembered 3d, Easy 7d), EF clamped to [1.3, 3.0], and status transitions are reasonable.
- `app/src/main/java/com/lexora/app/widget/WidgetRefreshWorker.kt`
  - Scheduled ticks now rotate only when the corresponding widget is enabled (discovery advances to next NEW; revision rotates due selection). Manual/unknown refresh path now only ensures selections are valid and refreshes UI (no rotation), preventing scheduled-selection corruption. Disabled widgets do not rotate selections.
- `app/src/main/java/com/lexora/app/widget/WidgetScheduler.kt`
  - Reviewed (no functional change). Confirms independent discovery/revision unique work, `UPDATE` policy for rescheduling, start-time initial delay, and 15-minute minimum clamp.
- `app/src/main/java/com/lexora/app/widget/DiscoveryWidget.kt`
  - **Restored/recreated** (file was empty during audit). Manual refresh action now only validates current selection and refreshes UI (no rotation). UI label changed to "Refresh" to reflect non-rotating manual refresh.
- `app/src/main/java/com/lexora/app/widget/RevisionWidget.kt`
  - Manual refresh action now only validates current selection and refreshes UI (no rotation), keeping scheduled selection stable.
- `app/src/main/java/com/lexora/app/ui/screens/settings/SettingsScreen.kt`
  - Manual refresh buttons now refresh without rotating scheduled selection and without enqueueing an extra one-time worker that would double-advance.
  - Added explicit scheduling note: WorkManager 15-minute minimum, inexact delivery, and stable scheduled selections.
  - Fixed mojibake/encoding artifacts in UI strings.
- `app/src/main/java/com/lexora/app/ui/screens/home/HomeScreen.kt`
  - "Skip for now" now uses `skipDiscovery()` (does not mark current word as learned/learning); selection rotates only when alternatives exist.
  - Fixed mojibake/encoding artifact in metadata line.
- `app/src/main/java/com/lexora/app/ui/screens/library/LibraryScreen.kt`
  - Added backup-restore UI flow (detect backup JSON and show restore dialog) with explicit replace warning and merge warning.
  - Import/export error handling surfaced to user; export uses `ExportService.suggestedFileName`.
  - Added restore/import dialogs support for full backups and simple imports.
  - Fixed mojibake/encoding artifacts (bullets, dashes, A–Z label).
  - Removed unused imports.
- `app/src/main/java/com/lexora/app/ui/screens/progress/ProgressScreen.kt`
  - Reviewed; minor text was already readable (no functional change required).
- `app/src/main/java/com/lexora/app/MainActivity.kt`
  - Removed unused import.

### Report
- `report.md`
  - Replaced with this audit/refinement report.

## Improvements made (by requested priority)

### 1) Data integrity (high)
- **Destructive migration removed**: no `fallbackToDestructiveMigration()`; Room uses explicit migrations only.
- **Safe migration infrastructure**: versioned migration placeholder added; version remains 1 (no fake schema bump).
- **Learning history preserved on edit**: entry edits update text/position/timestamp only; review/learning fields are not reset.
- **Consistent delete behavior**: collection deletion removes review records then entries then collection in a transaction; widget selections are revalidated.
- **Stable IDs / sequencing preserved**: export/backup includes stable IDs and positions; restore normalizes positions while preserving order; merge appends after max position.

### 2) Backup / restore (high)
- **Full backup export**: JSON backup includes collection metadata, entries, learning progress fields, and review history (plus format/version).
- **Restore path**: backup JSON is detected and restored via dedicated flow (not treated as plain vocab-only import).
- **No silent overwrite**: restore/import requires explicit mode selection (New / Merge / Replace) and shows replace warning.
- **Validation**: backup parser validates structure, skips invalid/duplicate records with warnings, ignores review records pointing to unknown entries.
- **Stable IDs preserved when safe**: new-collection restore keeps IDs when no collision; collisions are remapped safely.

### 3) Import engine (high)
- **Formats supported (source-level)**: JSON, CSV, XML, TSV, TXT preserved.
- **Encoding robustness**: UTF-8 BOM and UTF-16 BOM handled; fallback for likely non-UTF-8 legacy text (Windows-1252 heuristic).
- **CSV/TSV/TXT robustness**: quoted fields, embedded delimiters/newlines, CRLF handling; blank-row filtering; duplicate detection inside file.
- **Malformed input handling**: JSON/XML parse errors surfaced as user-visible import errors; row-level issues reported/skipped where possible.
- **Ordering preserved**: import assigns sequential positions in source order; merge appends after existing max position.
- **Duplicate prevention**: merge/restore-merge skip duplicates by actual+meaning within target collection; in-file duplicates skipped.

### 4) Learning engine correctness (high)
- **Spaced repetition**: reviewed against spec; initial intervals and EF clamp match requested behavior.
- **Revision eligibility**: due entries selected by `nextReviewAt <= now`; fallback to learning/learned entries when none due (avoids empty widget/state where possible).
- **No immediate repeat when alternatives exist**: `applyReview()` excludes the just-reviewed entry when picking next.
- **Discovery/revision independence**: separate stored selection IDs and separate scheduler workers/actions.
- **Skip behavior fixed**: "Skip for now" no longer marks a NEW word as learning/discovered.
- **Empty/completed states**: UI/widgets show empty states when no new/revision items exist.

### 5) Widget scheduling (high)
- **Independent schedules**: separate unique WorkManager work names/tags for discovery and revision.
- **Preference changes reschedule**: settings call `schedule*`/`cancel*` on toggle/frequency/custom/start-time changes.
- **Manual refresh does not corrupt scheduled selection**: widget refresh actions and settings "Refresh now" only ensure valid selection + redraw; scheduled worker performs rotation on ticks.
- **Reboot handling**: `BootReceiver` reschedules enabled widgets.
- **Android background limits respected/communicated**: no exact-alarm workaround added; 15-minute minimum/inexact delivery documented in settings.
- **Disabled widget behavior**: worker does not rotate when disabled.

### 6) UI / aesthetics (medium)
- Preserved existing editorial visual direction (no redesign). Fixed visible text encoding artifacts that harmed polish/readability.
- Improved import/restore dialogs with clearer destructive-action warnings and backup-specific messaging.

### 7) Accessibility (medium)
- Preserved existing content descriptions for icon actions and labeled controls.
- Kept tap targets using Material/IconButton/TextButton components.
- No runtime TalkBack/contrast audit performed (source-only constraint).

### 8) Source quality (medium)
- Removed/cleaned small unused imports.
- Added/kept focused comments where behavior is non-obvious (backup format, scheduling limits, migration policy).
- Avoided broad rewrites; changes concentrated on correctness/risk areas.

## Verification status
- **Not verified at runtime** (no build, no install, no emulator/device run, no tests).
- Static inspection only. Integration issues may still exist (Compose/Glance/Room/WorkManager/API-level edge cases).

## Unresolved issues / risks / recommended next steps
1. **Build not validated**: project may have compile issues (Gradle wrapper not added in this pass; dependency/API compatibility not verified).
2. **Room schema export/migrations**: schema version is still 1 and exportSchema is enabled, but no schema JSON was generated/validated (requires build). Future schema changes must add real migrations before version bump.
3. **Backup merge semantics**: merge restore intentionally does **not** import review history for duplicates/existing-target merges to avoid corrupting stats; this is safer but means history is only fully restored on NEW_COLLECTION restore or REPLACE restore.
4. **Progress "due now" reactivity**: due count now updates when entry data changes; it does not tick automatically with wall-clock time unless data/UI refresh occurs. This is acceptable for source-only/local app but should be validated.
5. **Scheduling exactness**: WorkManager delivery is inexact and subject to OEM battery restrictions; preferred start time is an initial delay, not a guaranteed exact daily alarm.
6. **Notification permission UX**: POST_NOTIFICATIONS is requested when reminders enabled, but there is no deep link to system settings after denial (only inline note).
7. **Import format edge cases**: parser is improved but not fuzz-tested (e.g., exotic CSV quoting, huge files, malformed XML encodings, non-standard JSON schemas).
8. **Accessibility audit incomplete**: needs real TalkBack/contrast/font-scaling verification.
9. **No automated tests added**: parser and spaced-repetition tests should be added before release.

## Compliance statement
- Source inspection/writing only.
- No Gradle/build/compile/test/emulator commands executed.
- No runtime verification claimed.