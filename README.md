# Ancla (MindfulnessLocal)

**Ancla** (`bo.com.fdx.mindfulnesslocal`) is an offline-first Android meditation journal and wellbeing log built with **Kotlin, Jetpack Compose (Material 3), Clean Architecture, Room (SQLite Schema v3), WorkManager, and real-time multi-device Supabase Sync**.

For the current development baseline, validation ledger, and ADE resume protocol, start with [`AGENTS.md`](AGENTS.md), [`CLAUDE.md`](CLAUDE.md), [`docs/handoff/CONTINUITY.md`](docs/handoff/CONTINUITY.md), [`docs/handoff/ERRORS_AND_WINS.md`](docs/handoff/ERRORS_AND_WINS.md), and [`docs/architecture/LIVING_SYSTEM_DIAGRAM.md`](docs/architecture/LIVING_SYSTEM_DIAGRAM.md).

## Key Highlights

- **Offline-First Single Source of Truth (`ancla.db` v3):** Works 100% offline with instant reactive UI (`Flow`), atomic local draft recovery, and non-destructive Room migrations (`MIGRATION_1_2`, `MIGRATION_2_3`).
- **Real-Time Multi-Device Sync (`:core:sync`):** Sign in with your email via Supabase Auth to synchronize sessions, techniques, observations, assessments, and tags across Android devices in real time over WebSocket + PostgREST—complete with a configurable **"Solo sincronizar con Wi-Fi"** toggle, transactional `sync_outbox` / `sync_tombstones`, Android Keystore AES-256-GCM token storage in `noBackupFilesDir`, and WorkManager deferred retry.
- **Serene Material 3 UX-10 Interface & Calm Habit Loop:** 4-tab `NavigationBar` (**Inicio**, **Historial**, **Análisis**, **Ajustes**), distraction-free focused registration (`RegisterSession`), Duolingo-calm daily streaks with automatic **Escudos de Pausa** (earned 1 per 5 practice days), flexible weekly goals (`3..7` days), **Camino de Ancla** levels & milestones, 16-week `Canvas` activity heatmap, on-device **"Qué te funciona mejor"** insights (paired Before→After D5 analytics), **Cápsula de gratitud**, and optional opt-in local daily gentle reminders (no timers, no external AI).
- **In-App Living Context & Multi-ADE Feedback Backlog (`ProjectContextScreen`):** Built directly into **Ajustes** so any developer or AI assistant can inspect the live Compose `Canvas` system diagram, outbox/sync telemetry, curated errors/wins ledger, and user **In-App Feedback** notes (*Falta / Sobra / Mejora / Fricción*, unlimited text) captured globally from any screen with automatic screen/trigger/target-module provenance and Markdown export (`files/ancla_feedback_backlog.md`).
- **4-Layer Data Continuity & Zero Vendor Lock-In:** Portable unencrypted ZIP backups (JSONL + CSV, SHA-256 verified), automatic SAF folder generations (D7B), Android Auto Backup rules, and deterministic historical `.xlsx` import tooling.
- **Strict Security Hygiene:** Zero hardcoded secrets, zero `service_role` keys, Postgres Row Level Security (`auth.uid() = user_id`), and automated repository guard tests (`RepoSecurityHygieneTest`, `AnclaDataSafetyGuardTest`).

## Architecture Overview

```mermaid
flowchart LR
    UI["app (UX-10 NavBar, RegisterSession, Settings+Sync, ProjectContext)"] --> DOM["core:domain (Pure Kotlin UseCases & SyncRepository)"]
    DOM --> MOD["core:model (Pure Contract 1.0.0)"]
    DATA["core:data (Room Repos & Atomic Outbox Hooks)"] --> DOM
    DATA --> DB["core:database (AnclaDatabase v3 + SyncDao)"]
    SYNC["core:sync (GoTrue, PostgREST, Realtime WS, Wi-Fi Gate, Keystore)"] --> DOM
    SYNC --> DB
    DATA --> BKP["core:backup (Portable ZIP v1 + SHA-256)"]
    DATA --> IMP["core:legacyimport (Validated Import Planner)"]
```

## Build from a checkout

Use JDK 17, Android SDK Platform 36, and the repository's Gradle wrapper (`.\gradlew.bat` on Windows or `./gradlew` on Linux/macOS). Copy [`local.properties.example`](local.properties.example) to `local.properties` (never committed to Git).

| Task | Windows | Linux or macOS |
| --- | --- | --- |
| Run JVM unit & hygiene tests | `./gradlew.bat test` | `sh ./gradlew test` |
| Run all module unit tests + APK | `./gradlew.bat test :core:sync:test :core:data:test :app:testDebugUnitTest assembleDebug` | `sh ./gradlew test :core:sync:test :core:data:test :app:testDebugUnitTest assembleDebug` |
| Build the debug APK | `./gradlew.bat assembleDebug` | `sh ./gradlew assembleDebug` |

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. Without Supabase properties in `local.properties`, the app builds cleanly and degrades safely to local-only mode.

### Enabling Optional Real-Time Supabase Sync

1. Create a free Supabase project and run [`supabase/migrations/0001_ancla_sync_schema.sql`](supabase/migrations/0001_ancla_sync_schema.sql) and [`supabase/migrations/0002_ancla_user_preferences.sql`](supabase/migrations/0002_ancla_user_preferences.sql) in the SQL Editor (see [`supabase/README.md`](supabase/README.md)).
2. Enable **Email** provider under **Authentication -> Providers**.
3. Add **only** your public project URL and publishable key to your gitignored `local.properties`:
   ```properties
   SUPABASE_URL=https://your-project-ref.supabase.co
   SUPABASE_PUBLISHABLE_KEY=sb_publishable_your_public_key_here
   ```
4. Never commit `local.properties`, `.env*`, signing files, or any `service_role` secret.

For instrumented tests, follow the hardware and synthetic-data isolation rules in [`AGENTS.md`](AGENTS.md) and [`tools/check_devices.ps1`](tools/check_devices.ps1).

## Modules

- `:app`: Android Compose Material 3 app shell (`UX-10` 4 tabs, focused `RegisterSession`, `SessionDetail`, `Trash`, `PracticeInsights`, `BackupRestore`, `LegacyImport`, `Settings` + `SyncAccountCard`, and live `ProjectContextScreen`).
- `:core:model`: pure Kotlin immutable serializable domain contract (`1.0.0`).
- `:core:domain`: pure Kotlin use cases and repository contracts (including `SyncRepository`).
- `:core:database`: Room Schema `v3` (`MIGRATION_1_2`, `MIGRATION_2_3`), DAOs, entities, `SyncDao`, exported JSON schemas.
- `:core:data`: Room-backed repositories, `SyncMutationRecorder`, portable ZIP backup/restore, and legacy import DataSources.
- `:core:sync`: OkHttp + `kotlinx-serialization` client for Supabase Email Auth, PostgREST upsert/pull, Realtime Phoenix WebSocket, Wi-Fi connectivity gate, Android Keystore AES-256-GCM auth storage, and WorkManager sync fallback.
- `:core:legacyimport`: pure Kotlin package reader, validator, deterministic planner, and provenance models.
- `:core:testing`: synthetic fixtures and domain test fakes.
- `:core:backup`: pure Kotlin portable ZIP v1 DTOs, SHA-256 verification, and CSV/JSONL codecs.
- `tools/legacy_import` & `tools/continuity_test`: isolated CLI tooling and guarded Auto Backup test harness.

## Status

- Data contract version: `1.0.0`
- App version: `0.2.1` (`versionCode` parameterized via `ANCLA_VERSION_CODE`, release R8 + optional `keystore.properties` signing)
- Database schema version: `3`
- Latest validation ledger: [`docs/validation/STAGE_GATE_RECOVERY_RELEASE_V021_VALIDATION.md`](docs/validation/STAGE_GATE_RECOVERY_RELEASE_V021_VALIDATION.md) (previos: [`STAGE_BASELINE_RELEASE_CI_VALIDATION.md`](docs/validation/STAGE_BASELINE_RELEASE_CI_VALIDATION.md), [`STAGE_SIGNED_RELEASE_PREFS_VALIDATION.md`](docs/validation/STAGE_SIGNED_RELEASE_PREFS_VALIDATION.md), [`STAGE_DEVOPS_SCALABILITY_VALIDATION.md`](docs/validation/STAGE_DEVOPS_SCALABILITY_VALIDATION.md))
- Database name: `ancla.db`, stored only inside the `bo.com.fdx.mindfulnesslocal` sandbox when opened by the app.
- Domain boundary: repository APIs expose domain models and domain aggregates, not DAO or Room entities.
- First product flow: manual completed session registration (D1/D1-UX), initial technique catalog management, minimal session lifecycle, searchable active-session history (with manual/imported/restored origin filtering), and optional before/after detail assessments through Compose, ViewModels, domain use cases, repositories, Room, and `ancla.db`.
- Legacy import (Stage C): validated SAF package reader, deterministic planner, Room schema v2 with `legacy_import_batches` and `legacy_import_records`, transactional persistence, and exception-first in-app review UI (`LegacyImportScreen`).
- `applicationId`: `bo.com.fdx.mindfulnesslocal`, provisional for public distribution but stable during development.
- D7 backup format: version `1`, unencrypted ZIP, canonical JSONL source data, derived CSV analytics, staging, preview, and atomic logical restore.
- D7B continuity: four defenses protect `ancla.db`: Room persistence, manual D7 export, verified automatic external generations, and Android Auto Backup / device transfer. Automatic state stays in excluded SharedPreferences.

## Validation

Required Stage A close commands:

- `.\gradlew.bat clean`
- `.\gradlew.bat test`
- `.\gradlew.bat :core:model:test`
- `.\gradlew.bat :core:domain:test`
- `.\gradlew.bat :core:testing:test`
- `.\gradlew.bat :core:data:test`
- `.\gradlew.bat :core:database:connectedDebugAndroidTest`
- `.\gradlew.bat :core:data:connectedDebugAndroidTest`
- `.\gradlew.bat :app:connectedDebugAndroidTest`
- `.\gradlew.bat :app:testDebugUnitTest`
- `.\gradlew.bat assembleDebug`

Device validation is allowed only against package `bo.com.fdx.mindfulnesslocal`.

## Reading Order

1. `AGENTS.md`
   - For an active task, continue with [`docs/handoff/CONTINUITY.md`](docs/handoff/CONTINUITY.md).
2. `ARCHITECTURE.md`
3. `DATA_CONTRACT.md`
4. `DECISIONS.md`
5. `ROADMAP.md`
6. `docs/database/ROOM_FOUNDATION_V1.md`
7. `docs/database/ROOM_SCHEMA_V1.md`
8. `docs/data/DATA_BOUNDARY_B2.md`
9. `docs/data/REPOSITORY_CONTRACTS_B2.md`
10. `docs/domain/DOMAIN_BOUNDARY_B3.md`
11. `docs/domain/USE_CASES_B3.md`
12. `docs/product/MANUAL_SESSION_D1.md`
13. `docs/ux/MANUAL_SESSION_FLOW_D1.md`
14. `docs/validation/STAGE_D1_VALIDATION.md`
15. `docs/handoff/CODEX_HANDOFF_STAGE_D1.md`
16. `docs/product/TECHNIQUE_CATALOG_D2.md`
17. `docs/ux/TECHNIQUE_MANAGEMENT_FLOW_D2.md`
18. `docs/validation/STAGE_D2_VALIDATION.md`
19. `docs/handoff/CODEX_HANDOFF_STAGE_D2.md`
20. `docs/product/SESSION_LIFECYCLE_D3.md`
21. `docs/ux/SESSION_DETAIL_AND_TRASH_D3.md`
22. `docs/validation/STAGE_D3_VALIDATION.md`
23. `docs/handoff/CODEX_HANDOFF_STAGE_D3.md`
24. `docs/product/SESSION_HISTORY_D4.md`
25. `docs/ux/SESSION_HISTORY_SEARCH_FILTERS_D4.md`
26. `docs/validation/STAGE_D4_VALIDATION.md`
27. `docs/handoff/CODEX_HANDOFF_STAGE_D4.md`
28. `docs/product/SESSION_ASSESSMENTS_D5.md`
29. `docs/ux/SESSION_ASSESSMENT_FLOW_D5.md`
30. `docs/validation/STAGE_D5_VALIDATION.md`
31. `docs/handoff/CODEX_HANDOFF_STAGE_D5.md`
32. `docs/product/DATA_CONTINUITY_D7B.md`
33. `docs/ux/REINSTALL_RECOVERY_FLOW_D7B.md`
34. `docs/backup/AUTOMATIC_BACKUP_POLICY_D7B.md`
35. `docs/security/ANDROID_BACKUP_RULES_D7B.md`
36. `docs/validation/STAGE_D7B_VALIDATION.md`
37. `docs/handoff/CODEX_HANDOFF_STAGE_D7B.md`
38. `docs/security/DATA_SAFETY_GATE.md`
39. `docs/validation/STAGE_DATA_SAFETY_AND_PRIORITY_AUDIT.md`
40. `docs/validation/STAGE_D1_GUIDED_DATA_ENTRY_VALIDATION.md`
41. `docs/product/LEGACY_IMPORT_C.md`
42. `docs/ux/LEGACY_IMPORT_FLOW_C.md`
43. `docs/validation/STAGE_C_LEGACY_IMPORT_UI_VALIDATION.md`
44. `docs/handoff/CODEX_HANDOFF_STAGE_C_LEGACY_IMPORT_UI.md`
45. `docs/ux/SESSION_DRAFT_RECOVERY.md`
46. `docs/ux/ADAPTIVE_REGISTRATION_UX.md`
47. `docs/architecture/ADAPTIVE_PREFERENCES_MODEL.md`
48. `docs/design/ANCLA_VISUAL_IDENTITY.md`
49. `docs/validation/STAGE_UX_END_TO_END_VALIDATION.md`
50. `docs/interop/ANCLA_INTEROP_API_AND_MCP.md`
51. `docs/validation/STAGE_INTEROP_MCP_E2E_VALIDATION.md`
