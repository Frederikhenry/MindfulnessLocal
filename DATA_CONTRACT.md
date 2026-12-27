# Data Contract

Version: `1.0.0`

## Versions

- `appVersion`: `0.1.0`, from `app/build.gradle.kts`.
- `databaseSchemaVersion`: `2`, updated in `:core:database` for Room persistence (adding `legacy_import_batches` and `legacy_import_records` via `MIGRATION_1_2`). It is strictly independent from the portable data contract.
- `dataContractVersion`: `1.0.0`.

These versions are independent.

## Models

### MeditationSession

Fields: `id`, `localDate`, `startedAt`, `endedAt`, `timePrecision`, `zoneId`, `plannedDurationSeconds`, `actualDurationSeconds`, `techniqueId`, `status`, `shortNote`, `gratitudeText`, `source`, `sourceReference`, `createdAt`, `updatedAt`, `deletedAt`, `schemaVersion`.

Rules:

- `DATE_ONLY` requires `startedAt == null` and `endedAt == null`.
- `DATE_TIME` requires `startedAt != null`.
- If both instants exist, `endedAt >= startedAt`.
- If `startedAt` exists, `localDate` must equal `startedAt` interpreted with `zoneId`.
- Durations are null or non-negative seconds.
- `DELETED` requires `deletedAt`; non-deleted sessions must not have `deletedAt`.
- Sessions imported from historical sources use `source = "LEGACY_IMPORT"` and deterministic `sourceReference = "legacy-xlsx:<sourceFileSha256>:<sheetIndex>:<excelRowNumber>"`.

### SessionAssessment

Fields: `id`, `sessionId`, `moment`, `moodScore`, `stressScore`, `anxietyScore`, `energyScore`, `mentalNoiseScore`, `focusScore`, `scaleVersion`, `createdAt`, `updatedAt`.

Each score is null or within `0..10`. Zero is a valid value and never means missing data.

D5 exposes these existing optional scores in session detail without changing fields, enum values, defaults, golden files, or data contract version.

### CatalogItem

Fields: `id`, `category`, `canonicalKey`, `displayName`, `description`, `isSystem`, `isActive`, `sortOrder`, `createdAt`, `updatedAt`.

`canonicalKey` and `displayName` must not be blank.

### SessionObservation

Fields: `id`, `sessionId`, `category`, `catalogItemId`, `rawText`, `isPrimary`, `intensity`, `source`, `createdAt`.

It requires `catalogItemId` or `rawText`. Intensity is null or within `0..10`.

### Tag

Fields: `id`, `normalizedName`, `displayName`, `createdAt`, `updatedAt`.

Names must not be blank.

## Identifiers

All identifiers are typed UUID string wrappers. Empty strings and invalid UUIDs are rejected. The contract does not use autoincrement integers.

## Enumerations

All enum wire values use explicit `@SerialName`. Session status admits `DRAFT`, `RUNNING`, `PAUSED`, `COMPLETED`, `INTERRUPTED`, `CANCELLED`, and `INCOMPLETE`. Existing values `PLANNED` and `DELETED` remain in the contract for compatibility with the current skeleton and soft-delete representation.

Future conceptual transitions to document outside code:

```text
DRAFT -> RUNNING
DRAFT -> CANCELLED
RUNNING -> PAUSED
RUNNING -> COMPLETED
RUNNING -> INTERRUPTED
RUNNING -> CANCELLED
PAUSED -> RUNNING
PAUSED -> COMPLETED
PAUSED -> CANCELLED
INTERRUPTED -> COMPLETED
INTERRUPTED -> CANCELLED
```

Not normal:

```text
COMPLETED -> RUNNING
CANCELLED -> RUNNING
```

Editing a completed session does not mean resuming it.

## Serialization

`DataContractJson` uses:

```text
encodeDefaults = true
explicitNulls = true
ignoreUnknownKeys = true
isLenient = false
coerceInputValues = false
prettyPrint = false
```

This keeps explicit nulls and stable defaults, ignores future minor unknown fields, rejects malformed JSON, rejects unknown enum values, and avoids polymorphism.

## Golden Files

Golden files live in `core/model/src/test/resources/contract/v1/`:

- `meditation_session_date_only.json`
- `meditation_session_date_time.json`
- `meditation_session_incomplete.json`
- `meditation_session_nullable_fields.json`
- `assessment_before.json`
- `assessment_after.json`
- `catalog_item.json`
- `session_observations.jsonl`
- `tag.json`
- `future_minor_unknown_field.json`
- `unknown_enum_value.json`
- `malformed.json`

All content is synthetic.

## Compatibility

Tests verify deserialization, round trip, canonical output, field names, enum values, explicit nulls, ISO 8601 text, UUID text, future unknown fields, unknown enum rejection, malformed JSON rejection, validation rules, and independence from Android and Room.

## Original And Derived Data

Current models store original records only. They do not mix calculations, classifications, inferred insights, AI output, or statistics.

Future derived data should use separate storage with method, version, date, input fingerprint, and regeneration capability.

## Future Unknown Technique

For incomplete historical records, architecture should decide whether to add a system catalog item:

```text
canonicalKey = UNKNOWN_TECHNIQUE
displayName = Tecnica desconocida
```

The current `techniqueId` remains nullable because that is the existing Stage A contract shape.
