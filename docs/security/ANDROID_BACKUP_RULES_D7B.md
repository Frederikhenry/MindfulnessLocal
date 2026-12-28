# Android Backup Rules D7B

## Manifest Contract

The production manifest explicitly declares:

- `android:allowBackup="true"`
- `android:dataExtractionRules="@xml/data_extraction_rules"` for Android 12 and newer
- `android:fullBackupContent="@xml/backup_rules"` for older Android versions

## Allowlist

Both rule files allowlist only `domain="database" path="ancla.db"`. Cloud backup uses `disableIfNoEncryptionCapabilities="true"` and `requireFlags="clientSideEncryption"`. Device transfer includes the same database without the cloud encryption flag.

Both files explicitly exclude SharedPreferences, private files, cache, external files, and no-backup files. Sync authentication tokens (`ancla_sync_auth_v1.enc`, encrypted via Android Keystore AES-256-GCM) and sync/UX/habit preferences (`ancla_sync_prefs_v1.json`, `ancla_ux_preferences_v1.json`, `ancla_habit_preferences_v1.json`, `ancla_manual_session_draft_v1.json`) reside inside `noBackupFilesDir` so credentials and local UI flags never leak into Android Auto Backup or portable D7/D7B ZIPs.

## Runtime Boundaries

The app adds no custom `BackupAgent`, provider, storage permission, ads, analytics, or cross-app authority. `INTERNET` and `ACCESS_NETWORK_STATE` are used exclusively by `:core:sync` when Supabase is configured and the user explicitly signs in. `POST_NOTIFICATIONS` is used optionally on API 33+ only if the user explicitly enables local WorkManager daily reminders (`AnclaReminderWorker`). SAF access is granted only through the user-selected document tree and persisted read/write permission.

WorkManager contributes its standard Android scheduling components and permissions for both D7B local backup workers and `:core:sync` deferred sync fallback (`AnclaSyncWorker`).

## Validation History

`tools/continuity_test/test_auto_backup_restore.ps1` accepts only an explicit `emulator-*` serial, the exact isolated package, a verified APK, and the expected AVD name. It uses `adb -s` for every operation, rejects physical devices and non-target packages, compares canonical synthetic hashes before and after automatic restore, checks excluded continuity state, and restores Backup Manager settings in `finally`.

C1 remained blocked on the shared runtime. C2 completed the backup/restore behavior but was formally blocked when its temporary-data strategy changed two original AVD QCOW2 files. C3 reran the same real local-transport flow on a complete disposable AVD clone. The original template aggregate SHA-256 was unchanged before and after C3; only the clone's mutable runtime files changed. C4 removed that stopped clone with guarded Python standard-library cleanup and reconfirmed the original aggregate. C3/C4 therefore provide runtime evidence that the allowlist restores `database/ancla.db` while the continuity preference state and staging databases remain excluded.
