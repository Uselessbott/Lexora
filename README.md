# LEXORA

LEXORA is an offline-first Android vocabulary learning application for building and revising personal word collections. It is designed for quiet, focused study: your data stays on your device, and learning happens through a simple library + spaced-revision flow with home-screen widgets.

> Status: source-implemented and source-audited in this workspace. **Not build-verified yet.** GitHub Actions is configured to perform the first automated CI build.

## Product overview

LEXORA helps you:

- Import vocabulary collections (JSON/CSV/XML/TSV/TXT)
- Keep words organized by collection/language
- Learn new words through a Daily Discovery flow
- Review words with a spaced-repetition schedule
- Track progress locally
- Use Android home-screen widgets for discovery and revision
- Export collections as JSON backups (including learning progress/review history)

No account, no ads, no analytics, and no cloud sync.

## Main features

- **Offline-first local storage** (Room/SQLite + DataStore)
- **Vocabulary library management**: search, filter, sort, add/edit/delete entries, rename/delete collections
- **Import preview & validation** before committing import
- **Duplicate detection** (in-file and merge/restore collision checks by word+meaning)
- **Safe import modes**: New collection / Merge / Replace (replace is explicit)
- **Full-fidelity JSON backup export/restore** (collection + entries + learning state + review history)
- **Spaced repetition** with review quality feedback (Forgot / Difficult / Remembered / Easy)
- **Daily Discovery + Revision** home screen flows
- **Glance home-screen widgets** (Discovery and Revision) with independent schedules
- **Manual widget refresh** (keeps scheduled selection stable; scheduled ticks rotate)
- **Notifications/reminders** (optional, permission-aware on Android 13+)
- **Light/Dark theme** support

## Screens and navigation

Bottom navigation with 4 main screens:

- **Home** — Daily Discovery card and Revision card (review actions)
- **Library** — collections, search/filter/sort, import/export, manual entry management
- **Progress** — totals, due count, accuracy, recent review history
- **Settings** — theme, widget schedules/frequency/start time, manual refresh, notifications, privacy notes

## Supported import formats

Simple import (vocabulary list) supports:

- `.json`
- `.csv`
- `.xml`
- `.tsv`
- `.txt`

### Required fields per entry
Each imported entry must contain:

- `actual` (original word/phrase)
- `transcription`
- `meaning`

Rows/entries missing required fields are skipped with validation errors reported in the preview/flow.

### JSON backup restore (full-fidelity)
LEXORA also exports/restores a JSON backup format (`format: "lexora-backup"`) that includes:

- collection metadata (including stable collection ID)
- entry stable IDs, positions, learning state, timestamps
- review history records

When a backup JSON is detected during import, LEXORA offers a **Restore backup** flow (New / Merge / Replace) instead of treating it as a plain word list.

## Vocabulary data format (simple JSON example)

```json
{
  "language": "Japanese",
  "transcription_language": "Romaji",
  "entries": [
    {
      "actual": "猫",
      "transcription": "neko",
      "meaning": "cat"
    }
  ]
}
```

Notes:
- CSV/TSV/TXT expect columns/fields for `actual`, `transcription`, `meaning` (header supported).
- XML supports common tags such as `<entry><actual>...</actual><transcription>...</transcription><meaning>...</meaning></entry>`.

## Offline-first architecture

- **UI:** Jetpack Compose + Material 3
- **Local database:** Room (SQLite)
- **Preferences:** DataStore
- **Background scheduling:** WorkManager
- **Widgets:** Jetpack Glance AppWidgets
- **Import/export:** Storage Access Framework (SAF) document picker/create document
- **No network permissions** declared in the manifest

All vocabulary, learning progress, review history, and settings are stored locally on-device.

## Technology stack

- Kotlin
- Android Gradle Plugin (project configured)
- Jetpack Compose (Material 3)
- Room + KSP
- DataStore Preferences
- WorkManager
- Jetpack Glance (AppWidget)
- Kotlin Coroutines / Flow

## Widget functionality

LEXORA includes two Android app widgets:

- **Discovery Widget** — shows the next/new vocabulary item
- **Revision Widget** — shows a due/revision item (with reveal action)

Widget behavior (source-implemented):
- Independent schedules and enable/disable settings
- Preferred start time + frequency presets/custom interval (clamped to WorkManager constraints)
- Manual refresh keeps the current scheduled selection stable (redraw/validation only)
- Scheduled worker ticks rotate selections when enabled
- Boot receiver reschedules enabled widgets after reboot

**Android limitation:** WorkManager periodic work is inexact and enforces a minimum interval (15 minutes). Delivery may be delayed by battery/system optimizations.

## Build instructions (local)

### Prerequisites
- Android Studio (recent version) or Android SDK command-line tools
- JDK 17
- Android SDK Platform 34
- Internet access for dependency resolution (Gradle/Maven/Google)

### Gradle wrapper note
This repository currently includes `gradle/wrapper/gradle-wrapper.properties` (Gradle 8.7) but **does not include the Gradle wrapper JAR/scripts** (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`).

To build locally:
- Open the project in Android Studio and let it generate/sync the wrapper, **or**
- Use a locally installed Gradle 8.7+ compatible with the configured Android Gradle Plugin

Example (if wrapper/scripts are present locally):
```bash
./gradlew :app:assembleDebug
```

## Permanent signing / installing updates

Android refuses to install an APK over an existing app if the two APKs are signed with different
keys. A normal GitHub Actions debug build uses a fresh throwaway debug key on every runner, so each
downloaded CI APK can conflict with the previous one.

LEXORA now uses one permanent signing key for both `debug` and `release` builds whenever the key is
available:

- Locally: `keystore.properties` in the project root (gitignored) plus `lexora-signing.jks`
  (also gitignored).
- In CI: the `LEXORA_KEYSTORE_BASE64`, `LEXORA_KEYSTORE_PASSWORD`, and `LEXORA_KEY_ALIAS` repository
  secrets. CI fails instead of silently producing an ephemeral debug signature when they are absent.

`keystore.properties` format:

```properties
storeFile=lexora-signing.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=lexora
keyPassword=YOUR_KEY_PASSWORD
```

The keystore is intentionally not committed. Back it up in a safe place: if it is lost, existing
installs can no longer be updated without uninstalling them first.

**One-time uninstall is still required** for an app that was previously installed with a different
key. Back up any collections you care about from the Library/Settings first, uninstall the old
LEXORA app once, then install the permanently signed APK. After that, later debug/release builds
signed with this key can update the app normally.

## GitHub Actions

A CI workflow is included at:

- `.github/workflows/android-ci.yml`

It runs on:
- push to `main`
- pull requests to `main`
- manual `workflow_dispatch`

The workflow:
- sets up JDK 17
- sets up Android SDK
- sets up/caches Gradle
- decodes the permanent signing keystore from repository secrets
- validates the Gradle project
- assembles a permanently signed `:app:assembleDebug`
- runs unit tests if test sources exist
- uploads the signed debug APK as a workflow artifact on success

**Important:** CI may fail until the environment/wrapper/build issues are fully resolved. Do not treat CI as green until a workflow run actually completes successfully.

## Current development status

- Core app source implemented (library/import/export, discovery/revision, SRS, widgets, settings, progress)
- Source audit/refinement pass completed (data integrity, backup/restore, import hardening, widget scheduling/selection behavior)
- No local Gradle build or runtime verification performed in this workspace
- GitHub Actions configured for first remote build attempt

## Known limitations

- No local build/runtime verification yet (emulator/device behavior unconfirmed)
- Gradle wrapper JAR/scripts are not committed; wrapper properties are included
- WorkManager scheduling is inexact and OS-managed (minimum periodic interval 15 minutes)
- Backup merge restore does not merge review history into existing target collections (safety tradeoff to avoid corrupting stats)
- Accessibility has not been runtime-audited (TalkBack/contrast/font scaling)
- No automated unit/UI test suite added yet

## Privacy

LEXORA is local-only. Vocabulary, progress, review history, and preferences are stored on the device. The app does not declare network permissions.