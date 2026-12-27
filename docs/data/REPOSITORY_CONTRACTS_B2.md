# Repository Contracts B2/B3

Stage B2 introduced these contracts in `:core:data`. Stage B3 moved the same public contracts to `:core:domain` so use cases can depend on storage-agnostic interfaces while Room implementations remain in `:core:data`.

## Common Rules

- Reactive reads return `Flow`.
- One-shot reads and writes return `DataResult`.
- Public values are domain models or B3 domain aggregate models.
- DAO, Room entities, SQL, and raw SQLite exceptions are not exposed.
- `CancellationException` is not captured.

## `MeditationRepository`

Reads:

- `observeActiveSessions(): Flow<List<MeditationSession>>`
  - Emits non-trash sessions ordered by `localDate DESC, startedAt DESC, createdAt DESC`.
  - Stage D4 history consumes this same full active flow; no history-specific DAO query or limit was added.
- `observeTrash(): Flow<List<MeditationSession>>`
  - Emits sessions where `deletedAt != null`.
- `observeSession(id): Flow<SessionSnapshot?>`
  - Emits a complete aggregate or `null` when absent.
- `getSession(id): DataResult<SessionSnapshot>`
  - Returns `NotFound` when the session does not exist.
- `countActive()` and `countTrash()`
  - Return counts as `DataResult<Int>`.
- `findActiveByDateRange(start, end)`
  - Returns active sessions in the requested date range.

Writes:

- `createSessionAggregate(aggregate)`
  - Inserts session, optional assessments, optional observations, and existing tag links in one transaction.
  - Missing tags/catalogs or duplicate constraints return typed failures and roll back the whole aggregate.
- `updateSession(session)`
  - Updates only the session row and does not delete assessments, observations, or tags.
  - Missing rows return `NotFound`.
- `saveAssessment(assessment)`
  - Inserts when the assessment ID is new, updates when it already exists.
  - Preserves `null` score values and stores `0` as a real value.
  - Duplicate `(sessionId, moment)` with a different ID returns `ConstraintViolation`.
- `addObservation(observation)`
  - Inserts one observation.
- `removeObservation(id)`
  - Deletes one observation; missing rows return `NotFound`.
- `attachTag(sessionId, tagId, createdAt)`
  - Links an existing tag; duplicate links return `ConstraintViolation`.
- `detachTag(sessionId, tagId)`
  - Removes one link; missing links return `NotFound`.
- `moveToTrash(id, deletedAt, updatedAt)`
  - Sets `deletedAt`, sets status to `DELETED`, updates `updatedAt`, and preserves owned rows.
- `restoreFromTrash(id, restoredStatus, updatedAt)`
  - Clears `deletedAt`, sets an explicit non-`DELETED` status, updates `updatedAt`, and preserves relations.
- `purgePermanently(id)`
  - Explicit hard delete; Room cascades owned assessments, observations, and links.
- `getAssessment(sessionId, moment)`
  - Returns a single assessment or `NotFound`.

## `CatalogRepository`

- `observeCatalogItems(category)`
  - Emits catalog items for a category.
- `observeActiveCatalogItems()`
  - Emits active catalog items.
- `listByCategory(category)`
  - Returns one snapshot for a category as `DataResult<List<CatalogItem>>`.
  - Added for D2 idempotent seeding and duplicate checks without exposing DAO or SQL.
- `getById(id)`
  - Returns one item or `NotFound`.
- `findByCanonicalKey(category, canonicalKey)`
  - Returns one item or `NotFound`.
- `insert(item)`
  - Duplicate `(category, canonicalKey)` returns `ConstraintViolation`.
- `update(item)`
  - Missing rows return `NotFound`.
- `deactivate(id, updatedAt)`
  - Sets `isActive = false`; missing rows return `NotFound`.
- `setActive(id, isActive, updatedAt)`
  - Sets `isActive` to the requested value; missing rows return `NotFound`.
  - Added for D2 activate/deactivate semantics while preserving session references.

## `TagRepository`

- `observeTags()`
  - Emits tags ordered by normalized name.
- `getById(id)`
  - Returns one tag or `NotFound`.
- `findByNormalizedName(normalizedName)`
  - Returns one tag or `NotFound`.
- `insert(tag)`
  - Duplicate `normalizedName` returns `ConstraintViolation`.
- `update(tag)`
  - Missing rows return `NotFound`.

## Error Semantics

- `NotFound`: an update/delete/read targeted a missing row.
- `Conflict`: reserved for repository-defined conflicts that are not raw SQLite constraints.
- `ConstraintViolation`: unique or foreign-key violations.
- `InvalidData`: domain or repository validation failed before a storage mutation completed.
- `MappingFailure`: persisted data cannot be mapped to domain.
- `StorageFailure`: unexpected SQLite/storage failure.

## Stage D4 Addendum

D4 adds searchable history above the repository boundary. Repository contracts remain unchanged. Search, date, and technique filters operate over emitted domain sessions in `:core:domain`/`:app`; DAO, SQL, Room entities, schema version, database name, and migrations are not changed.

## Stage D5 Addendum

D5 exposes existing `SessionAssessment` persistence through session detail. Repository contracts remain unchanged. Reads use `observeSession(id)` and its `SessionSnapshot.assessments`; writes use `saveAssessment(assessment)`. DAO, SQL, Room entities, schema version, database name, migrations, and destructive fallback are not changed.

## Stage D7 Addendum

D7 does not widen the domain repository contracts. `:core:data` adds a dedicated `RoomPortableBackupDataSource` for complete transactional snapshots, alternate-name staging, and logical replacement. Its public values are backup DTOs from `:core:backup`; Room entities remain inside the data/database boundary.
