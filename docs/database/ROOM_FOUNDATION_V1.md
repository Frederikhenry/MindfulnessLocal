# Room Foundation V1

## Scope

Stage B1 adds the Room persistence foundation only. It does not add repositories, use cases, ViewModels, product UI, import/export, restore, timer, statistics, AI, sync, backend, accounts, or cross-app integration.

## Dependency Decision

- Room: `androidx.room:room-runtime` and `androidx.room:room-compiler` version `2.7.1`.
- Room Gradle plugin: `androidx.room` version `2.7.1`.
- KSP: `com.google.devtools.ksp` version `2.0.21-1.0.28`, matched to Kotlin `2.0.21`.
- AndroidX Test: `core 1.6.1`, `ext:junit 1.2.1`, `runner 1.6.2`.

Room `2.8.3` was evaluated first because it is stable, but KSP failed while reexporting schemas with an `AbstractMethodError` involving Room schema serializers and the existing `kotlinx.serialization` stack. Room `2.7.1` is stable, supports Kotlin 2.0, supports the Room Gradle plugin, and compiled/exported schema successfully without changing Kotlin, AGP, or `kotlinx.serialization`.

## Module

`:core:database` is an Android library module. It depends on `:core:model` in main code and `:core:testing` only for androidTest fixtures. It does not depend on `:app`, Compose, ViewModel, navigation, UI, services, or network libraries.

## Database

- Class: `AnclaDatabase`
- Name: `ancla.db`
- Version: `1`
- `exportSchema = true`
- Schema directory: `core/database/schemas/`
- No `fallbackToDestructiveMigration()`
- No migration yet, because version `1` is the first schema.

When opened by the app in a future stage, `ancla.db` must live only in the `bo.com.fdx.mindfulnesslocal` sandbox. Stage B1 does not open or write a real app database on startup.

## Entities

Room entities are separate from domain models:

- `MeditationSessionEntity`
- `SessionAssessmentEntity`
- `CatalogItemEntity`
- `SessionObservationEntity`
- `TagEntity`
- `SessionTagEntity`

No Room annotations were added to `:core:model`.

## DAO

- `MeditationSessionDao`: insert, insert-ignore, update, get by ID, active list, trash list, date range, mark deleted, restore, explicit purge, active count, trash count.
- `SessionAssessmentDao`: insert, update, get before, get after, list by session, delete by session.
- `CatalogItemDao`: insert, update, get by ID, list by category, list active, find by canonical key, deactivate.
- `SessionObservationDao`: insert, insert list, list by session, delete one, delete by session.
- `TagDao`: insert, find by normalized name, list, update.
- `SessionTagDao`: link, unlink, list tags for session, list sessions for tag.
- `SessionGraphDao`: transaction for session plus optional assessments, observations, and tag links.

DAO insert methods use `ABORT` by default. `REPLACE` is not used, avoiding delete-and-reinsert effects on foreign keys.

## Mappers

Explicit mappers convert:

```text
domain model -> Room entity
Room entity -> domain model
```

The mappers preserve UUIDs, nulls, ISO dates, instants, `zoneId`, durations, deleted timestamps, and schema version. Enumerations are mapped with explicit stable text values and reject unknown persisted values through `PersistenceMappingException`.

## Logical Delete

Normal session queries use:

```sql
deletedAt IS NULL
```

Trash queries use:

```sql
deletedAt IS NOT NULL
```

`markDeleted` sets `deletedAt` and `status = DELETED` so the current domain invariant remains mappable. `restoreFromTrash` clears `deletedAt` and requires an explicit restored status. Physical deletion is exposed only as `purgeById`.

## Foreign Keys And Indices

Foreign keys use `CASCADE` for child rows owned by a session and `SET NULL` for optional catalog references. This preserves historical records when a catalog item is physically removed in a controlled future operation.

See `ROOM_SCHEMA_V1.md` and the exported Room schema JSON for the complete table, index, and foreign-key list.
