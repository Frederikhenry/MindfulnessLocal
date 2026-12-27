# Session Detail And Trash D3

## Home

The existing manual session screen remains the first screen. Recent session rows are tappable and open detail. A minimal `Papelera` action opens the trash list. D4 adds a `Ver historial` action from home. History rows also open the same detail screen.

## Detail

Read mode shows the stored session fields without exposing advanced data. Edit mode exposes only the authorized editable fields:

- Fecha
- Duración en minutos
- Técnica
- Nota

Back or cancel exits editing. Unsaved edits ask for confirmation before discarding. Moving a session to trash asks for confirmation and returns to home with a short message. When detail is opened from history, back returns to history and moving the session to trash returns to history with the same short message.

D5 adds an `Evaluaciones` section to read mode. It supports only before/after assessment add/edit actions through a modal editor. Assessment values are optional selectors with `Sin registrar` and `0..10`; `0` is shown as `0`.

## Trash

Trash lists deleted sessions with date, duration, technique, and note preview. Each row supports restore and permanent delete. Permanent delete is always confirmed because it cannot be undone.

## Boundaries

The UI does not expose status, source, time precision, zone, createdAt, deletedAt, assessment IDs, Kotlin property names, SQL columns, enum values, observations, tags, gratitude, import/export, timer, notifications, statistics, AI, sync, backend, or accounts. D4 history follows the same boundary and adds only note search, date filters, and technique filters over active sessions. D5 assessments stay only in detail and are not added to trash, rows, search, or filters.
