# Manual Session D1

Stage D1 adds the first usable vertical flow in Ancla: manual registration of one completed meditation session and a recent active sessions list.

## Scope

Implemented in `:app` only:

- One Compose screen with title `Ancla`.
- Manual completed session form.
- Recent active sessions list.
- Production composition through `AnclaApplication` and `AnclaAppGraph`.
- Persistence through domain use cases, repository contracts, `:core:data`, Room, and `ancla.db`.

Not implemented:

- Navigation, detail screen, editing, visible delete, visible trash, timer, notifications, import, export, restore, statistics, AI, sync, backend, accounts, tags UI, observations UI, or assessment UI.

## Captured Data

The form captures:

- Date selected with the system `DatePickerDialog`.
- Duration in whole minutes.
- Optional technique from active catalog items in category `TECHNIQUE`.
- Optional short note.

The selector always exposes `Sin especificar`, which persists `techniqueId = null`. D2 adds seeded and custom technique management, but `Sin especificar` remains outside the catalog and `UNKNOWN_TECHNIQUE` is not implemented.

## Automatic Values

Manual sessions created by D1 use the existing `MeditationSession` contract:

- `id`: new UUID.
- `localDate`: selected date.
- `startedAt`: `null`.
- `endedAt`: `null`.
- `timePrecision`: `DATE_ONLY`.
- `zoneId`: `America/La_Paz`.
- `plannedDurationSeconds`: `null`.
- `actualDurationSeconds`: minutes multiplied by `60`.
- `techniqueId`: selected catalog item id or `null`.
- `status`: `COMPLETED`.
- `shortNote`: trimmed note or `null`.
- `gratitudeText`: `null`.
- `source`: `MANUAL`.
- `sourceReference`: `null`.
- `createdAt`: current `TimeProvider` instant.
- `updatedAt`: same instant as creation.
- `deletedAt`: `null`.
- `schemaVersion`: `DataContractVersion.Current`.

The `CreateSessionAggregate` contains the session plus empty `assessments`, `observations`, and `tagIds`.

## Validations

- Duration is required at save time.
- Duration must be a whole number from `1` to `1440`.
- Empty, zero, negative, decimal, non-numeric, and values greater than `1440` are rejected.
- Future dates are rejected.
- Today and past dates are accepted.
- Note length is limited to `500` characters.
- Leading and trailing note whitespace is trimmed before persistence.
- Blank note persists as `null`.

Errors are shown next to the field or as a safe save error. Technical details, SQL, paths, UUIDs, and note content are not shown to the user.

## Persistence

The production path is:

```text
Compose
-> ManualSessionViewModel
-> CreateSessionUseCase / ObserveActiveSessionsUseCase / ObserveCatalogItemsUseCase
-> MeditationRepository / CatalogRepository
-> RoomMeditationRepository / RoomCatalogRepository
-> AnclaDatabase
-> ancla.db
```

The integration test `ManualSessionVerticalIntegrationTest` uses a separate file database named `ancla-d1-integration-test.db`, saves synthetic data, closes the database, reopens it, and verifies that the session remains available through the same domain/use-case path.

## Recent Sessions

The recent list uses `ObserveActiveSessionsUseCase`, filters out records with `deletedAt != null`, preserves repository order, limits the UI to `20`, and resolves technique names in memory from the observed catalog flow.

Rows show:

- Date as `dd/MM/yyyy`.
- Duration in minutes.
- Technique name, `Sin especificar`, or `Tecnica no disponible`.
- Note preview when present.

UUIDs, seconds, enum names, DAO details, and Room details are not displayed.

## D4 History Addendum

D4 keeps the recent list limited to `20` on home and adds a separate `Ver historial` action for the complete active-session list. History search and filters do not change D1 create semantics, recent-session ordering, or persisted session fields.

## D2 Technique Catalog Addendum

D2 keeps this manual session screen as the only product surface and adds `Gestionar técnicas` near the technique selector.

- New session selection shows only active techniques plus `Sin especificar`.
- Recent sessions resolve technique names from all techniques, active and inactive.
- Renaming a technique updates the visible recent-session name reactively.
- Deactivating a selected technique clears only the current selection, preserves date/duration/note, and shows `La técnica fue desactivada.`.
- Deactivation does not delete catalog rows and does not clear persisted session references.

## D1-UX Daily Registration Optimization Addendum

Stage D1-UX (audited and completed over `da557c6`) optimizes the daily session registration flow while preserving Room Schema v2 (`ANCLA_DATABASE_VERSION = 2`), Data Contract `1.0.0`, and zero loss of entered user input:

- **Minimum Required vs. Optional Data Contract:**
  - **Mandatory at save time:** Positive whole-minute duration (`1..1440` min -> `actualDurationSeconds`), valid non-future `localDate` (`America/La_Paz`), and valid non-future `HH:mm` start time (plus non-future derived `endedAt`) when `ManualSessionTimeMode.CHOOSE_DATE_TIME` is selected. Note `JUST_FINISHED` uses `TimeProvider.now()` directly as `endedAt` (`DATE_TIME`), so no future-date error applies.
  - **Optional (never blocks save):** Technique (`techniqueId = null` = `"Sin especificar"`), structured observations, `gratitudeText`, `shortNote` (<= 500 chars), and D5 0–10 numerical `SessionAssessment` scores (recorded inside `SessionDetailScreen`).
- **Progressive Disclosure & Shared State (`QUICK` vs `DETAILED`):**
  - Default entry mode is `Modo Rápido` (`FormEntryMode.QUICK`): date selector, temporal precision selector (`No recuerdo la hora` / `Acabo de terminar` / `Elegir fecha y hora` with `"Elegir"` `TimePickerDialog`), 1-tap duration preset chips (`5`, `10`, `15`, `20`, `30 min`) + custom numeric field, active technique selector + `"Gestionar técnicas"`, collapsible `Añadir reflexión ▾`, multiline note field, and `Guardar sesión`.
  - `Modo Detallado` (`FormEntryMode.DETAILED`) organizes the same unified `ManualSessionUiState` into three collapsible temporal sections:
    - **A. Antes de la sesión:** Date, temporal mode/time, duration, technique, and persistent D6 `PHYSICAL_STATE` catalog observations + guide pointing to D5 0–10 assessments in `SessionDetail`.
    - **B. Durante la sesión:** Filterable (`observation-filter-field`), persistent D6 catalog observations grouped into `Respiración` (`BREATH_OBSERVATION`), `Sensaciones corporales` (`BODY_SENSATION`), `Atención y foco` (`ATTENTION_STATE`), `Distracciones y dificultades` (`DIFFICULTY`, with mutual exclusion between `"Ninguna"` [`system.observation.difficulty.none`] and specific difficulties), and `Temas de pensamiento` (`MENTAL_TOPIC`), plus per-selection `"Detalle breve sobre ... (opcional)"` (`rawText`) and inline `"Otro en ..."` custom option creation (`user.observation.<segment>.<uuid>`).
    - **C. Después de la sesión:** Persistent D6 `EMOTION` observations, multiline `gratitude-field` (`gratitudeText`), and multiline `note-field` (`shortNote`).
  - Switching between `QUICK` and `DETAILED` never clears entered fields or selected observations.
- **Persistent Options Only (Zero Fake Chips):** All 16 previously unpersisted decorative chips from earlier `D1-UX` (`Lenta`, `Profunda`, `Superficial`, etc. that only concatenated strings into `note`) were removed. Every reflection chip visible in the registration form now maps cleanly to canonical `CatalogItem` / `SessionObservation` rows (`CATALOG` or `MIXED`), renders in `SessionDetailScreen` under `Reflexión (N)`, and exports in Portable Backup v1 (`data/session_observations.jsonl`, `data/catalog_items.jsonl`, `analytics/observations.csv`).
- **Typed Error Redirection & Recovery:** Validation evaluates safe `parseStartTimeOrNull` (no `LocalTime.parse` exception leaks), orders `FormFieldError` strictly by visual priority (`DATE = 1`, `START_TIME = 2`, `DURATION = 3`, `NOTE = 7`), shows a non-modal summary banner (`validation-summary-banner` with concrete `recoveryAction`), auto-expands the target section (`isBeforeSectionExpanded` / `isDuringSectionExpanded` / `isAfterSectionExpanded` + `isReflectionExpanded`), and uses `listState.animateScrollToItem(0)` + `withFrameNanos` + `BringIntoViewRequester` + `FocusRequester` + `LocalSoftwareKeyboardController.show()` to focus the first invalid field. Fixing that field updates/clears the banner and moves directly to the next remaining error on the next save attempt.
- **Non-Persistent Beginner Guidance & Dictation Ergonomics:** Contextual questions, formula hints (`Ritmo + profundidad + cambio`, `Zona + sensación + intensidad + cambio`, `Distracción + facilidad para volver`, `Qué ocurrió + qué cambió + qué aprendiste`), and placeholder examples guide first-time users without ever being auto-inserted into stored values. Multiline fields configure `KeyboardCapitalization.Sentences`, `ImeAction.Default` (Enter inserts `\n` and never submits), adaptive height (`minLines = 3`, `maxLines = 6` on notes; `minLines = 2`, `maxLines = 4` on gratitude), and `✕` clear buttons, without implementing any custom ASR or touching Microsoft SwiftKey internals.
- **Safe Reuse & Detail Parity:** `↺ Usar configuración de última sesión` copies only safe technical settings (active `techniqueId` or `null`, and valid duration) without copying subjective notes, gratitude, observations, or assessments. `SessionDetailViewModel` / `SessionDetailScreen` expose `timeText`, structured `observations`, editable `gratitudeText`, and safe recomputation of `startedAt`/`endedAt` when editing `DATE_TIME` sessions.
- **Mnemonic Visual Aid:** `MnemonicColorPolicy` (`MnemonicColors.kt`) applies consistent semantic color families (`CALM`, `ATTENTION`, `ENERGY`, `FATIGUE`, `STRESS`, `PAIN`, `NEUTRAL` fallback) across registration chips, detail reflection cards, and D5 assessment editors/scores, always paired with shapes (`●`, `✓`), borders, explicit text, and `contentDescription`.
