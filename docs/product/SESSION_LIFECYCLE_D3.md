# Session Lifecycle D3

Stage D3 adds the minimal session lifecycle workflow authorized after D2.

## Implemented

- Home can open a recent session detail.
- Home can open trash.
- Detail shows date, duration, technique, note, source, and from D5 an `Evaluaciones` section.
- Detail edit mode allows only date, whole-minute duration, technique, and short note.
- Save delegates through `UpdateSessionUseCase` and preserves immutable fields and relations.
- Move to trash performs a soft delete through `MoveSessionToTrashUseCase`.
- Trash lists soft-deleted sessions.
- Restore uses `RestoreSessionUseCase` and returns manual completed sessions to `COMPLETED`.
- Permanent purge requires confirmation and uses `PurgeSessionUseCase`.
- Edits, trash, restore, and purge persist across database reopen.
- D4 history can open the existing detail screen and returns to history after back or move-to-trash when detail was opened from history.

## Not Implemented

Timer, notifications, import/export, backup restore, statistics, AI, sync, backend, accounts, observations UI, tags UI, and integrations remain out of scope.

## Data And Schema

- `:core:model` is unchanged.
- Data contract version remains `1.0.0`.
- Room schema version remains `1`.
- Database name remains `ancla.db`.
- No migration or destructive fallback was added.

## D4 History Addendum

D4 reuses the D3 detail, edit, soft-delete, and restore use cases. History updates reactively after edits, removes rows after soft delete, and shows restored rows again when they become active. Permanent purge remains only in trash and is not added to history.

## D5 Assessment Addendum

D5 reuses the existing detail screen and adds optional before/after assessments. Session row editing remains limited to date, duration, technique, and note. Assessment editing is separate, uses `SaveAssessmentUseCase`, and does not change session lifecycle, trash, restore, or purge semantics.
