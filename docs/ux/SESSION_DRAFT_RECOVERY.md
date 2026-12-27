# Session Draft Recovery (UX-1)

Ancla protects in-progress manual session entries with an atomic private draft so switching apps, backgrounding, or process death never causes silent text loss or duplicate records in `ancla.db`.

## Storage Isolation And Continuity Boundary

- Storage file: `noBackupFilesDir/ancla_manual_session_draft_v1.json` (excluded from Android Auto Backup and device transfer by being outside backed-up `files/` and SharedPreferences allowlists, and completely separate from `ancla_continuity_state`).
- Codec and store: `ManualSessionDraft` (`ManualSessionDraftCodec`) and `AtomicFileManualSessionDraftStore`.
- Writes write to a sibling `.tmp` file, flush/sync, and atomically rename over the target file (never truncating active data mid-write).
- No database tables, Room migrations, or Data Contract `1.0.0` fields were modified (`ancla.db` stays at Room Schema `v2`).

## Lifecycle And Recovery Flow

1. User edits flush cleanly on `ON_PAUSE`, `ON_STOP`, ViewModel `onCleared()`, debounce (`400 ms`), and before failure recovery.
2. Reopening Home when an unfinished meaningful draft exists never overwrites a blank form silently: it presents a visible banner (`"Encontramos una sesión sin terminar."`) with three explicit choices:
   - **Continuar sesión**: restores date, time mode/hour, duration, technique, observations (without duplicating or losing deactivated technique safety checks), note, gratitude text, and Quick/Detailed state.
   - **Ver resumen**: opens `DraftSummaryDialog` showing counts/presence flags before committing.
   - **Descartar**: opens `DiscardDraftConfirmationDialog` before deleting the draft.
3. Saving the session (`CreateSessionUseCase`) clears the draft strictly after `DataResult.Success`, preventing duplicate creation if the user retries or reopens the app.
4. Multi-error validation preserves all user inputs and offers **Ir al siguiente** (`onJumpToNextErrorClicked`) inside `validation-summary-banner` to expand sections and advance focus incrementally.
