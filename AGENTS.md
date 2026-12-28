# Agent Rules

## Before Changes

- Inspect `git status`, branch, `HEAD`, recent log, tags, diffs, project tree, Gradle files, manifests, dependencies, tests, fixtures, docs, `.gitignore`, and possible private files.
- If the working tree has unrelated changes, do not discard or mix them.
- Work only inside the authorized MindfulnessLocal checkout (`<WORKSPACE_ROOT>`).
- Read `docs/handoff/CONTINUITY.md`, `docs/handoff/ERRORS_AND_WINS.md`, and `docs/architecture/LIVING_SYSTEM_DIAGRAM.md` before resuming an existing task. When switching ADEs, tools, or accounts, preserve both the Git revision and pending changes.

## Laptop Isolation

Do not install or update global software, edit PATH, change Java or Android SDK environment variables, modify Windows registry, alter emulators, clean shared caches, touch neighboring repositories, or modify tooling used by other projects.

Allowed: existing Java, existing Android SDK, this repository's Gradle wrapper, exact project dependencies, and normal Gradle-managed caches.

### D7B-C3/C4 & Disposable Clone Emulator Exception

For instrumented validation (`connectedDebugAndroidTest`) and D7B-C3/C4 Auto Backup validation, only an isolated `emulator-*` target may run test packages (`bo.com.fdx.mindfulnesslocal.test`, `.continuitytest`, etc.) when all ADB commands include its explicit serial (`ANDROID_SERIAL`). Disposable clones must live under `.local/` with independent mutable files, leaving original host AVDs unchanged and physical devices untouched by destructive commands.

## Android Device Isolation

- Target only `bo.com.fdx.mindfulnesslocal`.
- Do not uninstall, clear, force-stop, disable, enable, open, inspect, or modify any other app.
- Read-only package inventory may use `adb -s <serial> shell pm list packages | Select-String -Pattern "mindfulness|ancla|fdx"`.
- Do not read private data from other apps.
- Physical devices carry irreplaceable personal `ancla.db` data: NEVER run `pm clear`, `uninstall`, `connectedDebugAndroidTest`, or `fallbackToDestructiveMigration*` against physical devices (see `docs/security/DATA_SAFETY_GATE.md`).

## Data & Security Rules

- Use only synthetic fixtures.
- Do not use personal notes, real gratitude text, historical XLSX data, credentials, API keys, `service_role` tokens, signing files, local filesystem paths, personal device serials, or secrets in tracked files.
- Keep `local.properties`, `.env*`, and `secrets.properties` out of Git. Mobile sync uses ONLY public `SUPABASE_URL` + `SUPABASE_PUBLISHABLE_KEY` injected via `BuildConfig` and user-scoped JWT sessions protected by Postgres RLS.
- If private material appears, report the path and do not commit it.

## Scope Rules

- Do not redefine product, UX, or architecture decisions beyond explicitly authorized scope.
- Authorized Architecture & Increments:
  - `:core:model`: pure Kotlin data contract (`1.0.0`) — no Room, Android, or network dependencies.
  - `:core:domain`: pure Kotlin repository contracts (including `SyncRepository` contracts) and use cases (including deterministic habit streak, Escudos de Pausa, level, heatmap, and on-device insights calculation in `ComputeHabitAndValueUseCase`) — no Room, Android, SQL, DAO, or HTTP/Supabase dependencies.
  - `:core:database`: Room foundation (`ancla.db`, Schema v3 via explicit non-destructive `MIGRATION_1_2` and `MIGRATION_2_3`).
  - `:core:data`: Room-backed repository implementations, backup/import DataSources, and atomic sync outbox recording.
  - `:core:sync`: Supabase Email Auth, PostgREST upsert/pull, Realtime WebSocket listener, Wi-Fi-only connectivity gate, encrypted token storage (`noBackupFilesDir`), and WorkManager sync fallback.
  - `:app`: Serene Material 3 Compose UI (`NavigationBar`: Inicio, Historial, Análisis, Ajustes), focused Session Registration flow, Technique Management, Session Detail/Trash, Searchable History, D5 Assessments, Duolingo-calm Habit Pulse (`Escudos de Pausa`, flexible weekly goal, gentle challenges, celebration card, gratitude capsule), 16-week Canvas heatmap & Camino de Ancla levels, on-device "Qué te funciona mejor" analytics, optional opt-in WorkManager local daily reminder (`POST_NOTIFICATIONS` on API 33+), Backup/Continuity, Legacy Import UI, Account/Sync Settings, global In-App Feedback capture (`FeedbackKind` unlimited text + provenance stored in `filesDir/ancla_inapp_feedback_v1.json` and `filesDir/ancla_feedback_backlog.md`), and In-App Living Context/Diagram/Feedback Backlog viewer.
- In-App Feedback Multi-ADE Discovery Protocol: before planning new UI/feature escalations on another ADE or PC, check whether the user pasted an exported `Ancla Feedback Backlog` Markdown or pull it from an authorized connected device via `adb -s <serial> exec-out run-as bo.com.fdx.mindfulnesslocal cat files/ancla_feedback_backlog.md` (or view in-app under `Ajustes -> Contexto vivo del proyecto -> Feedback`). Each note records screen origin, trigger method, route detail, focus area, and target code modules.
- Do not add timer, unrequested notifications beyond authorized opt-in daily habit reminders, external AI, or third-party telemetry/analytics SDKs without explicit authorization.
- Preserve D5 assessment semantics: assessments are editable only from session detail or post-save quick prompt, score `0` is distinct from `Sin registrar`/`null`, new all-null assessments are not created, existing all-null assessments are preserved, and assessments are not added to recent rows, history rows, trash rows, search, or filters.
- Preserve D2 technique catalog semantics: `Sin especificar` is `techniqueId = null`, included techniques use `system.technique.*`, custom techniques use `user.technique.<uuid>`, and deactivation must not delete rows or clear existing session references.
- Do not expose Room DAO, Room entities, SQL, or raw SQLite exceptions from public repository contracts.

## Tests

Run at least:

- `.\gradlew.bat test`
- `.\gradlew.bat :core:model:test`
- `.\gradlew.bat :core:domain:test`
- `.\gradlew.bat :core:testing:test`
- `.\gradlew.bat :core:data:test`
- `.\gradlew.bat :core:sync:test` (once `:core:sync` is wired)
- `.\gradlew.bat :app:testDebugUnitTest`
- `.\gradlew.bat assembleDebug`
- And on a disposable emulator clone (never a physical device): `:core:database:connectedDebugAndroidTest`, `:core:data:connectedDebugAndroidTest`, `:app:connectedDebugAndroidTest`.

## Commits And Living Handoff

- Keep commits small, reversible, and aligned to the authorized scope.
- Do not commit when tests or build fail, secrets exist, or unrelated changes are present.
- After every verifiable milestone or resolved error, update `docs/handoff/CONTINUITY.md`, `docs/handoff/ERRORS_AND_WINS.md`, and `docs/architecture/LIVING_SYSTEM_DIAGRAM.md` so any ADE can resume seamlessly.
- Closing DevOps Escalation Rule: Whenever reporting project status or closing a milestone, ALWAYS include where the project stands and recommend the single optimal next DevOps / scalability prompt tailored to verified repository gaps and test posture.
