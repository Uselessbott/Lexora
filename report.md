# LEXORA widget scheduling fix

## Problem

The Discovery and Revision widgets showed a static label such as `Every 24h` instead of a real
countdown, and changing a widget frequency did not reliably change when the widget refreshed.
The visible "24 hours" text was not the saved preference: it was the frequency label, so it
looked stuck at 24 hours even after a shorter frequency was saved.

## Root causes

1. Widgets rendered `formatFrequency(...)`, a static label derived from an enum. No next-refresh
   timestamp existed, so there was nothing to count down to.
2. The scheduler used `computeInitialDelayMinutes(startHour, startMinute)`, which waited for the
   next preferred start-of-day time (up to ~24 hours) regardless of the selected frequency.
   A 1-hour or 3-hour preference could therefore wait almost a day before the first refresh.
3. Settings persisted the new values but rescheduled with stale in-memory `prefs` copies and used
   `ExistingPeriodicWorkPolicy.UPDATE`, which can retain old timing.
4. Changing a setting did not redraw the affected widget, so its text did not update.
5. The worker did not persist any next-refresh timestamp, so a scheduled/manual redraw could not
   reconstruct an accurate countdown.

## Fix

- Added `WidgetSchedule` (`app/src/main/java/com/lexora/app/domain/scheduling/WidgetSchedule.kt`),
  pure scheduling/countdown logic with tests:
  - resolves preset/custom frequencies,
  - clamps to WorkManager's 15-minute periodic minimum,
  - computes the first refresh as `min(time until preferred start, configured interval)`,
  - advances the next timestamp by the configured interval after a tick,
  - formats `Next in 3h 12m`, `Paused`, `Due now`, etc.
- Persisted independent `discovery_next_refresh` and `revision_next_refresh` timestamps in
  DataStore (`LexoraPreferences` / `WidgetSchedulePrefs.nextRefreshAt`). `lastUpdatedAt` remains
  selection-change metadata and is no longer confused with the schedule.
- Reworked `WidgetScheduler`:
  - separate unique work names and separate timestamp updates for Discovery and Revision,
  - explicit settings changes use `CANCEL_AND_REENQUEUE`,
  - app start / reboot keeps a valid existing timestamp and only replaces missing or stale work,
  - a timestamp further away than one configured interval is treated as stale and recomputed,
  - disabled widgets are cancelled and their timestamp is cleared.
- Reworked `WidgetRefreshWorker`:
  - a scheduled tick rotates only its own widget and advances only its own timestamp,
  - an early/duplicate tick only redraws, so retries are idempotent,
  - manual refreshes leave selections and timestamps untouched,
  - failures return `Result.retry` so future periodic work is not silently stopped.
- Settings now reads the latest persisted values, saves them, reschedules only the affected widget,
  and immediately redraws it. A live "Next in ..." line is shown for each widget.
- Discovery/Revision widgets render a live countdown derived from the persisted timestamp instead
  of a static frequency label.
- App start and boot reconciliation re-render both widgets without resetting their countdowns.

## Tests

Added `app/src/test/java/com/lexora/app/domain/scheduling/WidgetScheduleTest.kt` covering:

- preset frequency resolution (1h/3h/6h/12h/24h) and custom-hour clamping,
- 24h → 1h and 24h → 3h first-run delays,
- preferred-start handling,
- next-timestamp advancement,
- stored-timestamp validity (including migration from an old 24-hour schedule),
- due/early/overdue logic,
- countdown formatting with hours and minutes,
- frequency name round-trip and 24-hour fallback.

The GitHub Actions workflow runs `gradle testDebugUnitTest` when test sources exist and builds the
debug APK.

## Limitations

- WorkManager periodic work is inexact. The minimum period is 15 minutes, and Android/OEM battery
  optimizations can delay delivery further. The countdown shows the intended time, while the actual
  refresh may happen later.
- Exact-alarm behavior is not used; it would require `SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM` and is
  inappropriate for this kind of periodic widget refresh.
- Widget countdown text updates when the widget is redrawn (scheduled tick, settings change, app
  start, boot, or manual refresh), not continuously every minute.
- No on-device GUI test was run in this environment. A local Gradle run was started but stopped at
  the user's request; final compile/test verification is delegated to CI.
