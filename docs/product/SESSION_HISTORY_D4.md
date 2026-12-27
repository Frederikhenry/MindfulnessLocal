# Session History D4

Stage D4 adds the first full active-session history surface in Ancla.

## Implemented

- Home exposes `Ver historial`.
- History lists all active sessions returned by `ObserveActiveSessionsUseCase`; it does not reuse the D1 recent-session limit of `20`.
- Rows show date, whole-minute duration, technique text, and short-note preview.
- Rows open the existing D3 session detail.
- Returning from detail preserves the in-memory history filter state while the ViewModel is alive.
- Moving a session to trash from detail returns to history when detail was opened from history.
- Edited, trashed, and restored sessions update reactively through the existing repository flows.

## Filters

Filters are combined with AND semantics:

- Search text matches only `shortNote`, after trimming the query and applying `Locale.ROOT` lowercase comparison.
- Search does not inspect technique names, dates, UUIDs, source fields, observations, tags, D5 assessments, or gratitude text.
- Accents are not stripped.
- `Desde` and `Hasta` are inclusive `localDate` boundaries.
- If `Desde` is after `Hasta`, the UI shows `La fecha inicial no puede ser posterior a la fecha final.`.
- Technique filter supports `Todas`, `Sin especificar`, and catalog techniques referenced by active sessions.
- Inactive referenced techniques are available as filters and labeled as inactive.
- Unknown technique IDs remain visible in rows as `Tecnica no disponible` but are not offered as named catalog filters.

## Data And Schema

- `:core:model` is unchanged.
- Data contract version remains `1.0.0`.
- Room schema version remains `1`.
- Database name remains `ancla.db`.
- No migration, destructive fallback, import, export, backup restore, statistics, timer, notifications, sync, backend, AI, accounts, tags UI, observations UI, or assessments UI was added.

## D5 Assessment Addendum

D5 does not change history. Assessment values are not displayed in history rows and are not searchable or filterable.

## Implementation

- `FilterSessionHistoryUseCase` is a pure domain use case for deterministic filtering.
- `ObserveSessionHistoryUseCase` combines the active-session flow with a filter flow and returns total plus filtered active sessions.
- `SessionHistoryViewModel` combines session history and all techniques in `:app`.
- `SessionHistoryScreen` is a Compose screen in `:app`.
- `AnclaNavHost` keeps local Compose-state navigation; no Navigation Compose or new dependency was introduced.
