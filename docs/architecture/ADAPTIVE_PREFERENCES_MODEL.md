# Adaptive Preferences Model (UX-2)

`AdaptiveUxPreferences` stores strictly local, regenerable registration UI preferences without altering Room Schema v2 or Data Contract `1.0.0`.

## Schema (`AdaptiveUxPreferences`, Version 1)

Persisted in `noBackupFilesDir/ancla_ux_preferences_v1.json` via `AtomicFileAdaptiveUxPreferencesStore`:

- `prefsVersion`: `Int` (`1`)
- `suggestionsEnabled`: `Boolean` (master switch enabling/disabling adaptive technique, duration, and quick frequent suggestions; `true` by default)
- `favoriteTechniqueId`: `String?` (ID of user-chosen favorite technique, validated against currently active techniques)
- `favoriteDurationMinutes`: `Int?` (integer minutes clamped `1..1440`)
- `favoriteObservationIds`: `List<String>` (distinct non-blank catalog IDs promoted to `Favoritas` tier)
- `dismissedWelcome`: `Boolean` (`false` until user chooses `Empezar ahora` or `Omitir` on first open)

## Privacy & Isolation Guarantees

1. **Zero Private Text**: never stores `shortNote`, `gratitudeText`, `rawText`, session timestamps, psychological inferences, or file paths.
2. **Excluded From Backups & Exports**: located exclusively in `noBackupFilesDir`, separated from `ancla_continuity_state`, `ancla.db`, and D7 backup ZIP exports.
3. **Resilient & Resettable**: malformed JSON or unknown future versions fall back gracefully to defaults (`AdaptiveUxPreferences()`), and **Restablecer personalización local** clears only this file without touching `ancla.db`.
4. **Domain Purity**: observation history queries for recent windows run through the clean repository/use-case boundary (`MeditationRepository.listObservationsForSessions` -> `ListObservationsForSessionsUseCase`) without exposing Room entities, DAOs, or SQL to `:core:domain`.
