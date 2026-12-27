# Technique Catalog D2

## D4 History Addendum

History resolves technique names from all techniques. Referenced inactive techniques remain visible and filterable with an inactive label. `Sin especificar` remains `techniqueId = null` and is exposed as its own history filter. Unknown technique IDs are displayed as `Tecnica no disponible` and do not create catalog rows.

Stage D2 adds an initial technique catalog and minimal technique management inside the existing D1 manual session screen.

## Scope

Implemented:

- Automatic default technique seeding on the main flow init.
- Seven included meditation techniques in category `TECHNIQUE`.
- Custom technique creation.
- Rename for included and custom techniques.
- Activate/deactivate without deleting catalog rows.
- Recent session name resolution from active and inactive techniques.
- Active-only selector for new manual session selection.

Not implemented:

- Navigation, separate catalog screen, session edit/delete, timer, notifications, import/export, restore, statistics, AI, sync, backend, accounts, integrations, migrations, or Room schema changes.

## Default Techniques

The initial included catalog is seeded with these exact canonical keys, names, and sort orders:

| Sort | Canonical key | Name |
| ---: | --- | --- |
| 10 | `system.technique.breath_awareness` | `Atención a la respiración` |
| 20 | `system.technique.open_monitoring` | `Atención plena abierta` |
| 30 | `system.technique.body_scan` | `Escaneo corporal` |
| 40 | `system.technique.loving_kindness` | `Bondad amorosa` |
| 50 | `system.technique.mantra` | `Meditación con mantra` |
| 60 | `system.technique.visualization` | `Visualización` |
| 70 | `system.technique.walking` | `Meditación caminando` |

`Sin especificar` is not seeded as a catalog item. It remains represented by `techniqueId = null`.

## Identity

- Included techniques use `system.technique.*` canonical keys.
- Custom techniques use `user.technique.<uuid>` canonical keys.
- Included/custom display in the UI is derived from the canonical key prefix.
- IDs and canonical keys are preserved during rename and activation changes.

## Seeding

`EnsureDefaultTechniquesUseCase` is idempotent:

- Existing canonical rows are preserved.
- Renamed default techniques are not overwritten.
- Inactive default techniques are not reactivated.
- Missing defaults are inserted only when no normalized name collision exists.
- Name collisions are skipped and reported in a typed result count.

Seeding is called by `TechniqueCatalogViewModel.init`. If seeding fails, the screen remains usable and shows a safe retryable message.

## Name Rules

Technique names are normalized before writes:

- Leading/trailing whitespace is trimmed.
- Internal whitespace runs collapse to one space.
- Line breaks are rejected.
- Length must be `1..80`.
- Duplicate names are rejected across active and inactive techniques using a case-insensitive `Locale.ROOT` comparison.
- Accents and meaning are not altered.

## Session References

Deactivate never deletes a technique and never clears existing session references.

Recent sessions resolve names from all techniques, active and inactive. The selector offers only active techniques. If the currently selected technique is deactivated while the form is open, the selection is cleared to `null`, the rest of the form is preserved, and the safe message `La técnica fue desactivada.` is shown.
