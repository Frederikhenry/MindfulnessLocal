# Domain Boundary B3

## Scope

Stage B3 creates `:core:domain` as the storage-agnostic boundary for repository contracts and minimal use cases. It does not add product UI, ViewModels, navigation, import/export, restore workflows, timer, notifications, statistics, AI, sync, backend, accounts, or integrations.

## Module Responsibility

`:core:domain` contains:

- `MeditationRepository`, `CatalogRepository`, and `TagRepository`;
- `SessionSnapshot` and `CreateSessionAggregate`;
- `DataResult`, `DataError`, and `DataFlowException`;
- use cases with `operator fun invoke`;
- `TimeProvider` and `SystemTimeProvider`;
- pure manual composition through `AnclaUseCases`.

It does not contain Android, Room, DAO, entities, SQL, SQLite exceptions, `Context`, singleton composition, DI framework code, ViewModels, Compose, networking, WorkManager, analytics, or app package dependencies.

## Dependency Graph

```text
:core:domain -> :core:model
:core:data -> :core:domain
:core:data -> :core:database
:core:database -> :core:model
:core:testing -> :core:domain
```

`kotlinx-coroutines-core` is used because public contracts expose `Flow`.

## Moved From B2

Moved from `:core:data` to `:core:domain`:

- repository contracts: `MeditationRepository`, `CatalogRepository`, `TagRepository`;
- aggregate models: `SessionSnapshot`, `CreateSessionAggregate`;
- public error/result boundary: `DataResult`, `DataError`, `DataFlowException`.

Kept in `:core:data`:

- `RoomMeditationRepository`, `RoomCatalogRepository`, `RoomTagRepository`;
- `AnclaDataContainer`;
- `DataErrorTranslator` and repository-private exceptions;
- SQLite, Room, and persistence mapping translation.

## Boundary Rules

- Public repository APIs expose domain models and domain aggregates only.
- `CancellationException` remains cancellation and is not converted into `DataError`.
- Flow failures are surfaced through `DataFlowException` rather than silent empty lists.
- Use cases return repository `DataResult` values or domain `InvalidData` for pre-persistence inconsistencies.
- Room schema version remains `1`; B3 does not alter entities, DAO schema, migrations, or exported schema JSON.
