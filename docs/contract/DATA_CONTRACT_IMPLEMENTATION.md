# Data Contract Implementation

Contract version: `1.0.0`

## Implemented Models

- `MeditationSession`
- `SessionAssessment`
- `CatalogItem`
- `SessionObservation`
- `Tag`

## Implemented Enumerations

- `TimePrecision`: `DATE_ONLY`, `DATE_TIME`
- `SessionStatus`: `PLANNED`, `COMPLETED`, `INCOMPLETE`, `DELETED`
- `RecordSource`: `MANUAL`, `LEGACY_IMPORT`, `RESTORE`, `SYNTHETIC_FIXTURE`
- `AssessmentMoment`: `BEFORE`, `AFTER`
- `CatalogCategory`: `TECHNIQUE`, `EMOTION`, `BODY_SENSATION`, `DISTRACTION`, `CONTEXT`
- `ObservationCategory`: `EMOTION`, `BODY_SENSATION`, `DISTRACTION`, `CONTEXT`, `CUSTOM`
- `ObservationSource`: `CATALOG`, `FREE_TEXT`, `MIXED`

Every enum value has an explicit `@SerialName` for stable JSON wire names.

## Identifiers

Typed UUID string wrappers were implemented for:

- `MeditationSessionId`
- `SessionAssessmentId`
- `CatalogItemId`
- `SessionObservationId`
- `TagId`

The contract does not use autoincrement integers.

## Time Semantics

- `localDate` is required and serialized as ISO 8601 date text.
- `startedAt` and `endedAt` are nullable and serialized as ISO 8601 instants when present.
- `DATE_ONLY` sessions reject `startedAt` or `endedAt`, preventing invented midnight values.
- `DATE_TIME` sessions require `startedAt`.
- When `startedAt` exists, `localDate` must match `startedAt` interpreted with the record's `zoneId`.
- `zoneId` is preserved as a string such as `America/La_Paz`.

## Validation Rules

- Durations are nullable or non-negative seconds.
- Assessment scores and observation intensity are nullable or within `0..10`.
- `updatedAt` must not be before `createdAt`.
- `endedAt` must not be before `startedAt` when both are present.
- Deleted sessions must have `deletedAt`; non-deleted sessions must not have `deletedAt`.
- Catalog keys, display names, tags, and non-null free text observations must not be blank.

## Serialization

- Library: `kotlinx.serialization-json 1.6.3`.
- Strategy: `DataContractJson` with `encodeDefaults = true`, `explicitNulls = true`, `ignoreUnknownKeys = true`, `isLenient = false`, `coerceInputValues = false`, and `prettyPrint = false`.
- All model fields use explicit `@SerialName`.
- UUIDs serialize as text.
- Dates and times serialize as ISO 8601 text through custom serializers.
- JSONL is supported by encoding one model instance per line with the same JSON serializer.

## Fixtures

`:core:testing` contains synthetic fixtures only:

- Session with date and time.
- Session with date only.
- Known duration.
- Unknown duration.
- Before assessment.
- After assessment.
- Multiple observations.
- Optional null fields.
- Incomplete session.
- Deleted session.

No personal, historical XLSX, credential, or real user content is used.

## Separation From Future Layers

`:core:model` is Kotlin/JVM only and does not depend on Android, Compose, Room, ViewModel, networking, or persistence APIs. Stage B1 adds Room only in `:core:database`, with explicit mappers between Room entities and these domain models.

Derived metrics, inferences, statistics, and insights are intentionally not part of the original data records. Future derived data should be modeled separately from this contract.

## Differences And Pending Decisions

- The source authority documents requested by the prompt were absent in the empty repository. The implementation therefore follows only the Stage A prompt.
- `applicationId` is provisional: `bo.com.fdx.mindfulnesslocal`.
- `scaleVersion` is implemented as integer `1` for the initial `0..10` assessment scale.
- Room schema version `1`, DAO, and entity mappers exist in `:core:database`.
- D5 exposes `SessionAssessment` in session detail without adding fields, enum values, golden files, or a new data contract version.
- No repository, migration, export, import, restore, encryption, or product UI contract was implemented.
