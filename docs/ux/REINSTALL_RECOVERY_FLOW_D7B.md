# Reinstall Recovery Flow D7B

## Entry Gate

At application start, Ancla checks user-data presence through a Room transaction. System-seeded catalog rows do not count as personal data. The check distinguishes `HAS_USER_DATA`, `EMPTY_USER_DATA`, and `UNKNOWN_ERROR`.

An empty verified install with no first-run decision shows:

- `Recuperar mi historial`
- `Empezar sin datos`

The gate is not shown when user data already exists or the user has already made the empty-install decision. An unknown check shows an error and a retry action; it never silently starts an empty flow.

## Restore Sources

The recovery protection screen offers:

- Select one D7 ZIP through the document picker.
- Select a folder through `OpenDocumentTree`, probe it, list valid automatic generations, and choose one.

Automatic candidates show safe metadata only: file name, creation time, active-session count, trash count, size, and restore action. Personal note text and gratitude are not previewed.

## Safety Rules

The selected file is copied into private cache, validated by the existing D7 reader, staged in an alternate Room database, closed and reopened, and previewed before any replacement. If current user data is present, the user must choose a different destination for a verified safety backup. The safety backup is completed and revalidated before the final restore confirmation.

When the verified inventory is empty, Ancla restores without forcing a meaningless empty safety ZIP. The final restore remains a logical, transactional replacement through the D7 coordinator.

## Completion

After success, staging and source files are cleaned, the continuity recovery decision is recorded, and the user returns to Home. If an external protection folder is not active, Home shows a concise protection notice with a path to `Proteccion de datos`. The user can then select a folder and create the first automatic backup.

## Disconnected Folders

If a persisted SAF permission is revoked or the folder is unavailable, the screen shows `Carpeta desconectada` and a reconnect action. Existing external files are not removed. Reconnection can scan automatic candidates without silently enabling automatic writes.
