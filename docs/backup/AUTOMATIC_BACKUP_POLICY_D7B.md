# Automatic Backup Policy D7B

## Triggering

`ContinuityChangeTracker` observes exactly these Room tables: `meditation_sessions`, `session_assessments`, `catalog_items`, `session_observations`, `tags`, and `session_tags`. Room invalidations are grouped by transaction and update one revision event. No cache, staging database, preference write, or unrelated database triggers a backup.

When automatic protection is active and a folder URI is available, the tracker schedules unique WorkManager one-time work named `ancla-continuity-backup`. Replacement debounce is 60 seconds. A unique daily safety check named `ancla-continuity-daily-check` is also scheduled. No network constraint is required because the destination is a local SAF folder.

## Generation

The worker reads the complete D7 snapshot, closes the Room read transaction, writes a private temporary ZIP through the existing D7 writer, and writes `Ancla-auto-YYYYMMDD-HHmmss.zip` to the external folder. The gateway reopens the destination and compares byte size and SHA-256 with the private source before the state store records metadata.

If data changes during the snapshot, the included revision is not falsely marked current. The later revision remains pending. Revision overflow is detected and reported as `REVISION_OVERFLOW` instead of wrapping.

## Retention

The default retention is five. The scan reads only direct children, with a 100-entry maximum. It validates no more than 20 automatic candidates. A candidate is eligible for deletion only if its name has the exact automatic prefix, its manifest validates through the D7 reader, and it is a direct child returned by the gateway. Manual D7 files, unknown files, malformed files, and files outside the prefix are never deletion targets.

Retention runs only after a new external generation has passed verification. If cleanup fails, the verified backup remains recorded and the state stores `RETENTION_CLEANUP_FAILED` for user-visible diagnosis.

## Errors And Reconnection

Transient read/write errors retry at most three attempts with WorkManager exponential backoff. Permanent permission, invalid URI, or folder capability errors fail without an infinite retry loop. The UI keeps the folder disconnected and offers explicit reconnection. Disabling protection cancels unique work but does not delete existing copies. Forgetting the folder removes only local state.

## Concurrency

The continuity coordinator serializes export and restore. Restore reservation blocks automatic export; the required pre-restore safety export runs under the restore operation lock. The D7 coordinator releases the reservation after cleanup.
