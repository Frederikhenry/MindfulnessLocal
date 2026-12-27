# Room Schema V1

Schema file:

```text
core/database/schemas/bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/1.json
```

Database:

- Name: `ancla.db`
- Version: `1`
- Room class: `bo.com.fdx.mindfulnesslocal.database.AnclaDatabase`
- Identity hash: `934eb9da6ab2853319b1326cb4835751`

## `meditation_sessions`

Primary key: `id`.

Columns:

- `id` TEXT NOT NULL
- `localDate` TEXT NOT NULL
- `startedAt` TEXT NULL
- `endedAt` TEXT NULL
- `timePrecision` TEXT NOT NULL
- `zoneId` TEXT NOT NULL
- `plannedDurationSeconds` INTEGER NULL
- `actualDurationSeconds` INTEGER NULL
- `techniqueId` TEXT NULL
- `status` TEXT NOT NULL
- `shortNote` TEXT NULL
- `gratitudeText` TEXT NULL
- `source` TEXT NOT NULL
- `sourceReference` TEXT NULL
- `createdAt` TEXT NOT NULL
- `updatedAt` TEXT NOT NULL
- `deletedAt` TEXT NULL
- `schemaVersion` TEXT NOT NULL

Indices: `localDate`, `startedAt`, `status`, `techniqueId`, `deletedAt`, `(localDate, startedAt)`, `(source, sourceReference)`.

Foreign keys:

- `techniqueId -> catalog_items.id`, `ON DELETE SET NULL`.

## `session_assessments`

Primary key: `id`.

Columns:

- `id` TEXT NOT NULL
- `sessionId` TEXT NOT NULL
- `moment` TEXT NOT NULL
- `moodScore` INTEGER NULL
- `stressScore` INTEGER NULL
- `anxietyScore` INTEGER NULL
- `energyScore` INTEGER NULL
- `mentalNoiseScore` INTEGER NULL
- `focusScore` INTEGER NULL
- `scaleVersion` INTEGER NOT NULL
- `createdAt` TEXT NOT NULL
- `updatedAt` TEXT NOT NULL

Indices: `sessionId`, unique `(sessionId, moment)`.

Foreign keys:

- `sessionId -> meditation_sessions.id`, `ON DELETE CASCADE`.

## `catalog_items`

Primary key: `id`.

Columns:

- `id` TEXT NOT NULL
- `category` TEXT NOT NULL
- `canonicalKey` TEXT NOT NULL
- `displayName` TEXT NOT NULL
- `description` TEXT NULL
- `isSystem` INTEGER NOT NULL
- `isActive` INTEGER NOT NULL
- `sortOrder` INTEGER NOT NULL
- `createdAt` TEXT NOT NULL
- `updatedAt` TEXT NOT NULL

Indices: `category`, unique `(category, canonicalKey)`.

Foreign keys: none.

## `session_observations`

Primary key: `id`.

Columns:

- `id` TEXT NOT NULL
- `sessionId` TEXT NOT NULL
- `category` TEXT NOT NULL
- `catalogItemId` TEXT NULL
- `rawText` TEXT NULL
- `isPrimary` INTEGER NOT NULL
- `intensity` INTEGER NULL
- `source` TEXT NOT NULL
- `createdAt` TEXT NOT NULL

Indices: `sessionId`, `category`, `catalogItemId`.

Foreign keys:

- `sessionId -> meditation_sessions.id`, `ON DELETE CASCADE`.
- `catalogItemId -> catalog_items.id`, `ON DELETE SET NULL`.

## `tags`

Primary key: `id`.

Columns:

- `id` TEXT NOT NULL
- `normalizedName` TEXT NOT NULL
- `displayName` TEXT NOT NULL
- `createdAt` TEXT NOT NULL
- `updatedAt` TEXT NOT NULL

Indices: unique `normalizedName`.

Foreign keys: none.

## `session_tags`

Primary key: `(sessionId, tagId)`.

Columns:

- `sessionId` TEXT NOT NULL
- `tagId` TEXT NOT NULL
- `createdAt` TEXT NOT NULL

Indices: `tagId`. The composite primary key covers lookup by `sessionId`.

Foreign keys:

- `sessionId -> meditation_sessions.id`, `ON DELETE CASCADE`.
- `tagId -> tags.id`, `ON DELETE CASCADE`.

## Pending Decisions

- Future migrations start at `1 -> 2`; no version `0`.
- Repository boundaries are deferred to B2.
- Long-term handling of `PLANNED` and `DELETED` status remains an architecture decision.
- `UNKNOWN_TECHNIQUE` remains a future catalog decision.

## Stage D5 Confirmation

D5 uses the existing `session_assessments` table. No column, index, foreign key, schema version, database name, migration, or destructive fallback changed.

## Stage D7 Confirmation

D7 reads and replaces the existing six tables through additional DAO operations only. No entity, column, index, foreign key, converter, schema version, database name, migration, or destructive fallback changed. The exported schema hash remains `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.
