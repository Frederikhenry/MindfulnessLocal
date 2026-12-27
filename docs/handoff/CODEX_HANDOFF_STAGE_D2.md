# Codex Handoff Stage D2

## Summary

Stage D2 implements the initial technique catalog and minimal technique management inside the existing D1 manual session flow.

## Implemented

- Seven included default techniques seeded idempotently.
- Domain use cases for default seeding, observing all techniques, creating, renaming, and activating/deactivating techniques.
- Repository extension for category list reads and active state updates without schema changes.
- `TechniqueCatalogViewModel` and Compose dialogs for minimal management.
- Manual session selector remains active-only.
- Recent sessions resolve technique names from active and inactive catalog items.
- Deactivation clears only the current form selection and preserves session references.
- Tests and documentation for D2.

## Not Implemented

Navigation, separate catalog screens, session edit/delete, Room migration, import/export, restore, timer, notifications, statistics, AI, sync, backend, accounts, and integrations remain out of scope.

## Data And Schema

- Data contract version remains `1.0.0`.
- `:core:model` is unchanged.
- Room database remains `ancla.db`.
- Room schema version remains `1`.
- No migration or destructive fallback was added.

## Validation

See `docs/validation/STAGE_D2_VALIDATION.md` for the final command log and device evidence.

## Risks

- Included technique IDs are deterministic fixed UUIDs chosen for stable seeding. Future architecture should treat them as part of the seeded catalog contract.
- There is no bulk conflict-resolution UI for skipped default-name collisions; the seed result is typed, and the app remains usable.
- Technique management is intentionally minimal and modal; broader catalog UX should be handled in a later approved stage.

## Pending Architecture Decisions

- Whether future stages should introduce a dedicated catalog screen.
- Whether deactivated selected techniques should offer an undo affordance.
- Whether future imports should map unknown historical techniques to custom catalog items or to another approved mechanism.

## CONTEXTO PARA DEVOLVER AL CHAT DE ARQUITECTURA

Etapa D2 quedo implementada y validada como incremento pequeno sobre D1: catalogo inicial de tecnicas y gestion minima dentro de la pantalla existente de registro manual.

Alcance entregado:

- Seed automatico e idempotente de 7 tecnicas incluidas.
- `Sin especificar` sigue siendo `techniqueId = null`; no se agrego al catalogo.
- Tecnicas incluidas identificadas por `system.technique.*`.
- Tecnicas personalizadas identificadas por `user.technique.<uuid>`.
- Crear, renombrar, activar y desactivar tecnicas.
- Renombrar conserva ID, canonical key, categoria, estado y `createdAt`.
- Desactivar no borra fisicamente, no limpia referencias de sesiones y es idempotente.
- Sesiones recientes resuelven nombres usando tecnicas activas e inactivas.
- Selector de registro manual muestra solo tecnicas activas.
- Si una tecnica seleccionada se desactiva, la seleccion se limpia a `null`, se preservan fecha/duracion/nota y se muestra `La técnica fue desactivada.`.

Restricciones respetadas:

- `:core:model` sin cambios.
- Contrato v1 sin cambios.
- Room schema version `1`.
- Base `ancla.db`.
- Sin migraciones.
- Sin `fallbackToDestructiveMigration`.
- Sin navegacion, timer, notificaciones, import/export, restore, estadisticas, AI, sync, backend, cuentas ni integraciones.
- Sin permisos de red ni cambios de manifiesto funcionales fuera de lo ya existente.

Validacion:

- Ver `docs/validation/STAGE_D2_VALIDATION.md`.
- Tag esperado de cierre: `stage-d2-technique-catalog-validated`.

Siguiente paso sugerido:

- Volver a arquitectura/producto para decidir el proximo incremento. No asumir automaticamente D3 ni ampliar la gestion de catalogo sin autorizacion explicita.
