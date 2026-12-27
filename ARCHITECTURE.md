# Architecture

## Target Direction

The approved future direction is:

```text
Compose
-> ViewModel
-> use cases
-> repositories
-> Room
```

Stage D7 keeps the approved path from D1-D6 and adds portable backup through an explicit coordinator. D7B adds continuity around that same path: Room invalidations feed a revision tracker, WorkManager schedules verified external generations, and Android Auto Backup allowlists only the Room database. Compose renders protection and recovery; the SAF adapter remains in `:app`. Room is schema version `2` (via `MIGRATION_1_2`) and the portable domain contract remains `1.0.0`.

## Current Modules

- `:app`: Android shell, production composition root, D1/D1-UX manual session Compose UI/ViewModel, D2 technique catalog UI/ViewModel, D3 session detail/trash UI/ViewModels, D4 history UI/ViewModel (with `HistorySourceFilter`), D5 assessment editor within session detail, D7/D7B backup & continuity UI, and Stage C Legacy Import UI (`LegacyImportScreen`, `LegacyImportViewModel`, `LegacyImportCoordinator`, `AndroidLegacyImportDocumentGateway`).
- `:core:model`: pure Kotlin data contract. It has no Android, Compose, Room, ViewModel, network, or persistence dependency.
- `:core:domain`: pure Kotlin repository contracts, storage-agnostic aggregates, typed result boundary, time abstraction, minimal manual-session and technique-catalog use cases, and `AnclaUseCases` manual composition. It depends only on `:core:model` and coroutines.
- `:core:data`: Android library module with Room-backed repository implementations, storage error translation, `RoomLegacyImportDataSource`, and `AnclaDataContainer`.
- `:core:database`: Android library module with Room entities, DAO, database, exported schema version `2`, `MIGRATION_1_2`, and explicit mappers to `:core:model`.
- `:core:testing`: synthetic fixtures and reusable fakes for tests.
- `:core:backup`: pure Kotlin DTOs, canonical JSONL, derived CSV, manifest, schemas, checksums, ZIP limits, and validation.
- `:core:legacyimport`: pure Kotlin package reader, validator, models, deterministic planner, and error classification.
- `tools/legacy_import`: isolated offline-only Python CLI tool to inspect historical `.xlsx` workbooks and build validated import packages.

## Future Modules Or Layers

Authorized increments in progress:
- `:core:sync`: Supabase Email Auth, PostgREST upsert/delta pull, Realtime WebSocket client, Wi-Fi-only connectivity policy, Keystore-encrypted auth session storage in `noBackupFilesDir`, and WorkManager background sync fallback.
- Room Schema `v3` (`MIGRATION_2_3`) adding `sync_outbox`, `sync_metadata`, and `sync_tombstones` without modifying domain tables.
- UX-10 Material 3 bottom-navigation shell (`Inicio`, `Historial`, `Análisis`, `Ajustes`), focused `RegisterSessionScreen`, and `ProjectContextScreen` in `:app`.

Future work beyond the approved roadmap (timer, notifications, AI) requires separate authorization.

## Data Contract Before Room

The contract remains independent from database schema and Room entities. Room tables adapt to the contract; Room annotations are not added to `:core:model`.

## Persistence Foundation

`AnclaDatabase` uses schema version `2` and database name `ancla.db`. It defines `meditation_sessions`, `session_assessments`, `catalog_items`, `session_observations`, `tags`, `session_tags`, `legacy_import_batches`, and `legacy_import_records`. Upgrades from schema version `1` are executed by `MIGRATION_1_2`, and a trigger cleans orphan import records when a session is permanently purged.

## Data Boundary

`MeditationRepository`, `CatalogRepository`, and `TagRepository` expose domain models and `SessionSnapshot`/`CreateSessionAggregate` from `:core:domain`. `RoomLegacyImportDataSource` coordinates transactional legacy import execution and idempotency. Room DAO, entities, SQL, and SQLite exceptions stay behind `:core:data`. `AnclaDataContainer` composes repositories manually from an `AnclaDatabase` instance and does not open the database automatically.

## Domain Use Cases

Stage B3 adds small use-case classes with `operator fun invoke`. They validate pre-persistence aggregate consistency, preserve relation semantics, centralize trash/restore time through `TimeProvider`, and delegate storage operations through repository contracts.

Stage D2 adds catalog-focused use cases for default technique seeding, observing all techniques, creating custom techniques, renaming techniques, and activating/deactivating techniques. These use cases keep `Sin especificar` as `techniqueId = null`, preserve existing session references, and do not require a Room schema change.

Stage D3 adds `ObserveSessionUseCase` to support reactive detail reads. Existing session lifecycle use cases (`UpdateSessionUseCase`, `MoveSessionToTrashUseCase`, `RestoreSessionUseCase`, and `PurgeSessionUseCase`) are reused without schema changes.

Stage D4 adds `FilterSessionHistoryUseCase` and `ObserveSessionHistoryUseCase`. They filter active domain sessions in memory, preserve repository ordering, return total plus filtered active sessions, and do not add DAO queries, Room entities, schema changes, migrations, or pagination.

Stage D5 reuses `SaveAssessmentUseCase` for before/after assessments from `SessionDetailViewModel`. It does not add domain dependencies, DAO queries, Room entities, schema changes, migrations, or derived analysis.

## Presentation Boundary

Stage D1 keeps presentation code inside `:app`. `ManualSessionViewModel` receives `CreateSessionUseCase`, `ObserveActiveSessionsUseCase`, `ObserveCatalogItemsUseCase`, `TimeProvider`, `UuidGenerator`, `ZoneId`, and a dispatcher by constructor. It exposes immutable `ManualSessionUiState` through `StateFlow` and never receives `Context`, DAO, Room entities, `AnclaDatabase`, or `AnclaDataContainer`.

Stage D2 adds `TechniqueCatalogViewModel` in `:app`. It receives technique catalog use cases, `TimeProvider`, `UuidGenerator`, and a dispatcher by constructor. It seeds defaults on init, exposes immutable `TechniqueCatalogUiState`, and never receives `Context`, DAO, Room entities, `AnclaDatabase`, or `AnclaDataContainer`.

Stage D3 adds `SessionDetailViewModel` and `TrashViewModel` in `:app`. They receive use cases, `TimeProvider` where timestamps are needed, and a dispatcher by constructor. They expose immutable UI state through `StateFlow`, preserve immutable session fields and relations by updating only the session row, and never receive `Context`, DAO, Room entities, `AnclaDatabase`, or `AnclaDataContainer`.

Stage D4 adds `SessionHistoryViewModel` in `:app`. It receives `ObserveSessionHistoryUseCase`, `ObserveAllTechniquesUseCase`, and a dispatcher by constructor. It combines filter state, active sessions, and catalog names without receiving `Context`, DAO, Room entities, `AnclaDatabase`, or `AnclaDataContainer`.

Stage D5 extends `SessionDetailViewModel` with `SaveAssessmentUseCase` and `UuidGenerator`. Assessment reads come from `SessionSnapshot.assessments`; saves go through the domain use case and repository contract. The ViewModel still does not receive `Context`, DAO, Room entities, `AnclaDatabase`, or `AnclaDataContainer`.

Stage C UI adds `LegacyImportViewModel` and `LegacyImportCoordinator` in `:app`. `LegacyImportViewModel` exposes immutable `LegacyImportUiState` (`Idle` -> `SelectingFile` -> `Reading`/`Validating`/`Planning` -> `PreviewReady` -> `Applying` -> `Completed`/`Failed`), holds `SavedStateHandle` metadata without raw SQLite handles or Room entities, and delegates SAF staging (`AndroidLegacyImportDocumentGateway`), pure Kotlin planning (`LegacyImportPlanner`), and transactional execution (`RoomLegacyImportDataSource`) under `ContinuityOperationCoordinator`.

## Production Composition

`AnclaApplication` owns a lazy `AnclaAppGraph`. The graph creates one lazy `AnclaDatabase` process instance, composes `AnclaDataContainer`, composes `AnclaUseCases`, and provides manual factories for `ManualSessionViewModel`, `TechniqueCatalogViewModel`, `SessionDetailViewModel`, `TrashViewModel`, `SessionHistoryViewModel`, `BackupRestoreViewModel`, `ContinuityViewModel`, `ContinuityGateViewModel`, and `LegacyImportViewModel` to `MainActivity` through a small internal Compose navigation host (`AnclaNavHost`). No Navigation Compose dependency or DI framework was introduced. There is no Hilt, Dagger, Koin, hidden service locator, or direct Room access from composables.

## Historical Migration

Stage C provides both core and in-app UI historical import: an isolated offline Python CLI (`tools/legacy_import`), Room Schema version `2` provenance tables (`legacy_import_batches`, `legacy_import_records`), pure Kotlin reader/validator and deterministic planner in `:core:legacyimport`, transactional Room persistence via `RoomLegacyImportDataSource`, and guided SAF preview/exception-resolution UI (`LegacyImportScreen`) entered from `BackupRestoreScreen`. Direct `.xlsx` parsing remains isolated in `tools/legacy_import`, and user data from external files never enters `:core:model` directly or serves as synthetic test fixtures.

## Portable Backup

D7 reads the six core Room tables in one read transaction, closes the transaction before generating the ZIP, and never exports `ancla.db`. Restore copies the selected document into private cache, validates it, creates an alternate-name Room staging database, closes/reopens it, previews safe counts, requires a verified safety backup, and replaces logical rows atomically in `ancla.db`. No physical SQLite replacement, merge, partial import, or encryption is used.

Portable backup ZIP v1 deliberately excludes the internal legacy import provenance tables (`legacy_import_batches` and `legacy_import_records`) to preserve backwards compatibility with the canonical 6-table ZIP v1 specification. Imported sessions are fully exported as first-class `MeditationSession` entries with `source = LEGACY_IMPORT`. When restoring a portable backup ZIP v1, provenance tables are cleared alongside domain tables to prevent stale or orphaned provenance records. Android Auto Backup allowlists `database/ancla.db`, which encapsulates the entire Room Schema v2.

## D7B Continuity

`ContinuityStateStore` keeps only operational state in `ancla_continuity_state`: activation, persisted tree URI, retention count, last verified metadata and error, data revision, last backed-up revision, and first-run recovery decision. It never stores session content and the preference file is excluded from Android Auto Backup.

`ContinuityChangeTracker` observes the six Room tables and increments a monotonic revision after persisted invalidations. A unique WorkManager job debounces a verified automatic backup by 60 seconds; a daily unique job is the safety net. The worker retries temporary failures with bounded exponential backoff and stops on permanent errors. The external gateway probes read/write/delete access, writes to a private temporary ZIP, reopens and hashes the destination, and retention deletes only validated `Ancla-auto-*.zip` direct children.

Android cloud backup and device transfer allowlist only `database/ancla.db`. Cloud backup requires client-side encryption; device transfer is enabled. Preferences, cache, files, external files, no-backup files, staging databases, and logs are excluded. The app does not assume WAL sidecar inclusion and does not change Room's default journal configuration.

## Portability

Identifiers are UUID strings, time values use ISO 8601, durations use seconds, and JSON/JSONL are first-class contract formats.

## Privacy

The current app declares no network permission, no analytics, no telemetry, no crash reporting SDK, and no advertising SDK.

## App Isolation

The package and app namespace are `bo.com.fdx.mindfulnesslocal`. Android private storage, the Room database, future preferences, future WorkManager jobs, and future keys must remain inside this package sandbox. Ancla must not share UID, storage, authorities, data, or control flows with CronoVoz, Captura Factura, or future apps.

WorkManager contributes its official scheduling components and system scheduling permissions; no Ancla receiver, alarm, foreground service, provider, or custom BackupAgent was added.
