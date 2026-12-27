# Session History Search And Filters D4

## Entry

The manual session home remains the first screen. The history action is a visible `Ver historial` button near the existing session-list actions.

## History Screen

The screen title is `Historial`. The top action `Volver` returns to home.

The filter controls are:

- `Buscar en notas`
- `Desde`
- `Hasta`
- `Tecnica`
- `Limpiar filtros`, shown only when at least one criterion is active

Date filters use `DatePickerDialog` without a future-date restriction because history lookup is not session creation.

## Results

Rows are tappable and expose an accessibility label in the form `Abrir sesion del dd/MM/yyyy`.

Rows show:

- Date as `dd/MM/yyyy`.
- Duration in minutes, or `Sin duracion` when unknown.
- Technique name, `Sin especificar`, inactive technique text, or `Tecnica no disponible`.
- Short-note preview when present.

UUIDs, SQL, Room details, status, source, timestamps, tags, observations, D5 assessments, gratitude text, import/export, timer, statistics, AI, sync, backend, and accounts are not shown.

D5 assessment values are not included in history search or filters.

## Empty And Error States

- No sessions: `Aun no registraste sesiones.` plus `Volver al inicio`.
- No matches: `No hay sesiones que coincidan con los filtros.` plus `Limpiar filtros`.
- History load error: `No se pudo cargar el historial.`
- Technique load error: `No se pudieron cargar las tecnicas.`
- Invalid range: `La fecha inicial no puede ser posterior a la fecha final.`
