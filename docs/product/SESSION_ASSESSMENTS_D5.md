# Session Assessments D5

Stage D5 exposes the existing optional `SessionAssessment` model in the session detail screen.

## Implemented

- Detail read mode shows an `Evaluaciones` section.
- The section has exactly two moments:
  - `Antes de la sesion`
  - `Despues de la sesion`
- Each moment can be added once and edited later.
- The six editable values are:
  - Estado de animo
  - Estres
  - Ansiedad
  - Energia
  - Ruido mental
  - Foco
- Each value is optional and uses a discrete selector with `Sin registrar` plus values `0..10`.
- `0` is displayed and saved as a real value; it never means missing data.
- A new assessment with all values unset is not persisted. The editor shows `Registra al menos un valor para guardar la evaluacion.`.
- Existing assessments are preserved and updated even if every value is changed to `Sin registrar`.
- Existing assessment edits preserve `id`, `sessionId`, `moment`, `scaleVersion`, and `createdAt`, and update `updatedAt`.
- New assessment IDs are generated through the app `UuidGenerator`; timestamps come from `TimeProvider`.

## Messages

- Successful before save: `Evaluacion antes de la sesion guardada`.
- Successful after save: `Evaluacion despues de la sesion guardada`.
- Invalid values: `Revisa los valores ingresados.`
- Missing or deleted session: `La sesion ya no esta disponible.`
- Storage save failure: `No se pudo guardar la evaluacion en el dispositivo.`
- Load/mapping failure: `No se pudo cargar la evaluacion.`

## Boundaries

- D5 uses the existing flow:

```text
Compose
-> SessionDetailViewModel
-> SaveAssessmentUseCase
-> MeditationRepository
-> RoomMeditationRepository
-> SessionAssessmentDao
-> ancla.db
```

- `SessionSnapshot.assessments` is the read source; the app does not poll DAO or Room.
- Assessments are not shown in recent session rows, history rows, trash rows, or history filters.
- Assessment editing is disabled for deleted sessions.
- `:core:model`, enum values, golden files, Room tables, Room schema version, Room database name, migrations, and destructive fallback remain unchanged.
- No import/export, restore workflow, timer, notifications, statistics, AI, sync, backend, accounts, observations UI, tags UI, or integrations were added.
