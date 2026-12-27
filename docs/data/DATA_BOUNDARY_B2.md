# Data Boundary B2

## Scope

Stage B2 originally added `:core:data` as the repository boundary between future use cases/ViewModels and Room. Stage B3 moved the storage-agnostic public boundary to `:core:domain`; `:core:data` now remains the Room-backed implementation layer. Neither B2 nor B3 adds ViewModels, navigation, functional UI, import/export, restore workflows, timer, notifications, statistics, AI, backend, accounts, sync, or cross-app integration.

## Module Responsibility

After B3, `:core:data` contains:

- Room-backed repository implementations;
- technical translation from SQLite, Room, and mapping failures to domain `DataError`;
- Flow-based reactive reads;
- transaction coordination for session aggregate creation;
- manual dependency composition.

It does not contain Room entities, new tables, DTOs for export, UI, ViewModels, product use cases, services, WorkManager, networking, or analytics.

## Dependencies

After B3, main code depends on:

- `:core:domain`;
- `:core:database`;
- `org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3`;
- `androidx.room:room-runtime:2.7.1` for Room runtime types used through `:core:database`.

Android tests depend on `:core:testing` and the existing AndroidX Test stack. Test fixtures were not enabled because local test doubles and synthetic fixtures were enough for B2.

## Layer Separation

Public repository APIs now live in `:core:domain` and expose domain models and domain aggregates:

```text
Future use cases/ViewModels
-> :core:domain use cases
-> MeditationRepository / CatalogRepository / TagRepository
-> :core:data Room-backed implementations
-> DAO
-> ancla.db
```

The public contracts do not expose DAO, Room entities, SQL strings, SQLite exceptions, or Android UI types.

## Aggregates

`SessionSnapshot` moved to `:core:domain` and represents a complete read:

- `MeditationSession`;
- `List<SessionAssessment>`;
- `List<SessionObservation>`;
- `List<Tag>`.

`CreateSessionAggregate` moved to `:core:domain` and represents an atomic write:

- session;
- optional assessments;
- optional observations;
- existing tag IDs;
- link creation timestamp.

It does not create tags or catalog items automatically.

## Transactions

`RoomMeditationRepository.createSessionAggregate` delegates to the B1 `SessionGraphDao.insertSessionGraph` transaction. A failed insert, foreign-key violation, or duplicate relation rolls back the complete aggregate.

## Error Boundary

Suspend writes and one-shot reads return domain `DataResult<T>`.

Typed errors are:

- `NotFound`;
- `Conflict`;
- `ConstraintViolation`;
- `InvalidData`;
- `MappingFailure`;
- `StorageFailure`.

`CancellationException` is rethrown and is not converted into a data error. Flow failures are wrapped in `DataFlowException` with a typed `DataError`.

## Manual Composition

`AnclaDataContainer` receives an `AnclaDatabase` instance and exposes:

- `MeditationRepository`;
- `CatalogRepository`;
- `TagRepository`.

It does not open the database, does not use a singleton, and does not depend on Compose or a dependency injection framework.

## Schema Protection

B2 adds DAO methods and repository code only. It does not change entities, table columns, indices, foreign keys, database name, schema version, exported schema JSON, or migration state.

## Stage D5 Addendum

D5 assessment reads use `SessionSnapshot.assessments` from `observeSession(id)`. Assessment writes use `SaveAssessmentUseCase` and `MeditationRepository.saveAssessment`. App code does not call DAO, Room, SQL, or `AnclaDatabase` for assessment mutations outside the existing composition root and tests.
