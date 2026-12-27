# Use Cases B3

All B3 use cases are pure Kotlin classes with `operator fun invoke`.

## Session Reads

- `ObserveActiveSessionsUseCase`
- `ObserveTrashSessionsUseCase`
- `ObserveSessionUseCase`
- `GetSessionUseCase`

These delegate to `MeditationRepository` without swallowing cancellation or flow errors.

## Session History D4

- `FilterSessionHistoryUseCase`
  - Filters already-loaded active domain sessions in memory.
  - Excludes deleted rows defensively.
  - Searches only `shortNote`, with trimmed, case-insensitive `Locale.ROOT` matching.
  - Does not strip accents and does not search technique names or related records.
  - Applies inclusive `fromDate`/`toDate` boundaries.
  - Rejects inverted date ranges with `DataError.InvalidData`.
  - Applies technique filters for all, unspecified, or one `CatalogItemId`.
  - Preserves input order.
- `ObserveSessionHistoryUseCase`
  - Combines `ObserveActiveSessionsUseCase` with a `Flow<SessionHistoryFilter>`.
  - Returns total active sessions plus filtered sessions.
  - Does not introduce DAO, SQL, Room, app, or data-module dependencies.
  - Does not swallow cancellation or source flow failures.

## Session Writes

- `CreateSessionUseCase`
  - Rejects initially deleted sessions.
  - Rejects assessments for another session.
  - Rejects duplicate assessment moments.
  - Rejects observations for another session.
  - Rejects duplicate observation IDs.
  - Rejects duplicate tag IDs.
  - Returns `DataError.InvalidData` before persistence when aggregate consistency fails.
- `UpdateSessionUseCase`
  - Conserves the requested ID by copying it onto the submitted session.
  - Delegates one session-row update only.
  - Does not delete assessments, observations, or tags.
- `MoveSessionToTrashUseCase`
  - Reads the current session first.
  - Uses injected `TimeProvider`.
  - Is idempotent if the session is already in trash.
  - Does not purge or delete relations.
- `RestoreSessionUseCase`
  - Reads the current session first.
  - Uses injected `TimeProvider`.
  - Is idempotent if the session is already active.
  - Rejects `DELETED` as restored status.
  - Preserves relations through repository semantics.
- `PurgeSessionUseCase`
  - Explicitly delegates permanent purge.
  - Missing sessions return `NotFound`.

## Assessments, Observations, Tags

- `SaveAssessmentUseCase`
  - Delegates save/update for `BEFORE` and `AFTER`.
  - Preserves nullable score semantics; `0` is a valid value distinct from `null`.
  - Repository conflicts are propagated.
  - Cancellation is not swallowed.
- `AddObservationUseCase`
  - Adds only the requested observation.
- `RemoveObservationUseCase`
  - Removes only the requested observation.
- `AttachTagUseCase`
  - Uses injected `TimeProvider`.
  - Preserves B2 duplicate-link and missing-tag semantics.
  - Does not create tags automatically.
- `DetachTagUseCase`
  - Removes only the requested link.

## Catalog And Tag Reads

- `ObserveCatalogItemsUseCase`
- `ObserveAllTechniquesUseCase`
- `ObserveTagsUseCase`

## Technique Catalog D2

- `EnsureDefaultTechniquesUseCase`
  - Seeds the seven included D2 techniques in category `TECHNIQUE`.
  - Is idempotent by canonical key.
  - Preserves existing renamed or inactive rows.
  - Skips normalized name collisions and returns typed counts.
  - Does not add `Sin especificar`; unspecified remains `techniqueId = null`.
- `CreateTechniqueUseCase`
  - Creates active custom techniques with `user.technique.<uuid>` canonical keys.
  - Normalizes visible names and rejects blank, too long, line-break, or duplicate names.
  - Places new rows after existing technique sort orders.
- `RenameTechniqueUseCase`
  - Works for included and custom techniques.
  - Preserves ID, canonical key, category, system/custom identity, active state, and `createdAt`.
  - Rejects duplicate names across active and inactive techniques.
- `SetTechniqueActiveUseCase`
  - Activates or deactivates one technique idempotently.
  - Never deletes a row and never clears session references.

## Manual Composition

`AnclaUseCases` receives repositories and `TimeProvider`. It does not receive Android `Context`, open Room, use singletons, or introduce a DI framework.

## Session Lifecycle D3

Stage D3 uses the existing B3 lifecycle use cases from app ViewModels:

- Detail reads are reactive through `ObserveSessionUseCase`.
- Detail saves use `UpdateSessionUseCase` and preserve the existing ID plus non-editable fields.
- Soft delete uses `MoveSessionToTrashUseCase`.
- Trash restore uses `RestoreSessionUseCase` with explicit `COMPLETED` status for manual completed sessions.
- Permanent purge uses `PurgeSessionUseCase` only after UI confirmation.

## Searchable History D4

Stage D4 uses history use cases from `SessionHistoryViewModel`:

- History observes the full active-session flow rather than the D1 recent limit.
- Filtering happens at the domain boundary over domain models.
- Technique names are resolved in `:app` from `ObserveAllTechniquesUseCase`.
- Editing, trash, and restore remain delegated to the existing D3 use cases.

## Session Assessments D5

Stage D5 uses existing assessment use cases from `SessionDetailViewModel`:

- Detail assessment reads come from `ObserveSessionUseCase` through `SessionSnapshot.assessments`.
- Assessment saves use `SaveAssessmentUseCase`.
- No DAO, SQL, Room, data-module, app-module, or persistence dependency is added to `:core:domain`.
- No analysis, derived deltas, statistics, AI, import/export, timer, sync, backend, or accounts are introduced.
