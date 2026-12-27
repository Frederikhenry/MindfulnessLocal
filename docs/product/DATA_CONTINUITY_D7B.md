# Data Continuity D7B

## Purpose

D7B protects the local Ancla history across ordinary failures and reinstalls without changing the model contract, Room schema version, or D7 portable ZIP format.

The promise is deliberately bounded: Ancla protects the history with verified copies, but no copy that is exclusively local can guarantee absolute preservation.

## Four Defenses

1. Room is the live source of truth inside the app sandbox.
2. D7 manual export creates a portable, validated ZIP selected by the user.
3. D7B automatic export creates verified `Ancla-auto-YYYYMMDD-HHmmss.zip` generations in a user-selected SAF folder.
4. Android Auto Backup and device transfer allowlist only `database/ancla.db`.

The first three defenses are separate from Android cloud/device transfer. D7B does not add a cloud SDK, account, network permission, or encryption layer to the D7 ZIP.

## Operational State

`ancla_continuity_state` stores activation, persisted tree URI, retention count, last verified name/time/size/hash, last error code, monotonic data revision, last-backed-up revision, and first-run recovery decision. It never stores sessions, notes, gratitude, observations, tags, catalog content, or backup bytes. Android Auto Backup excludes this preference file.

Each persisted mutation to the six Room tables increments the revision. A verified automatic backup records the revision included. A snapshot that races with a later mutation leaves that later revision pending for the next run.

## External Protection

The user selects a folder through `OpenDocumentTree`. Ancla requests persisted read/write access and probes create, write, read, and delete before activation. Automatic files are direct children with the `Ancla-auto-` prefix. Manual D7 files, unknown files, nested files, and malformed files are not deleted by retention.

The default retention is five verified generations. The gateway scans at most 100 direct entries and validates at most 20 automatic candidates per operation. Invalid candidates are skipped and never become deletion targets. Retention runs only after a new automatic copy has been written and verified.

## Failure Boundaries

Temporary archives stay in private cache and are removed in `finally` blocks. The external archive is reopened and compared by byte size and SHA-256 before state is updated. Temporary access failures retry through WorkManager with bounded backoff; permanent permission or folder failures are surfaced and require reconnection. Forgetting a folder removes only the local URI reference; it does not delete external files.

## Recovery

On a verified empty install, the recovery gate offers restore or start without data. An empty install does not require an empty safety backup. If active sessions, trashed sessions, assessments, observations, tags, or user-created catalog items exist, restore requires a verified D7 safety backup first. Unknown inventory state blocks the empty shortcut rather than being treated as empty.

## Out Of Scope

No Room migration, schema change, model change, D8 work, XLSX import, timer, statistics, sync, backend, accounts, or cross-app integration is part of D7B.
