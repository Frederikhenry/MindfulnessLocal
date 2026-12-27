# Dependency Inventory

All dependencies are scoped to `<WORKSPACE_ROOT>`, declared with exact versions or a pinned BOM, and resolved by this repository's Gradle wrapper. No global software was installed or modified.

| Dependencia | Version | Modulo | Proposito | Necesaria | Estabilidad | Alcance |
| ----------- | ------: | ------ | --------- | --------- | ----------- | ------- |
| Gradle Wrapper | 8.13 | repo | Reproducible build runner | Si | Stable | Local repo wrapper |
| Android Gradle Plugin | 8.12.3 | root/app | Android build support | Si | Stable | Build time |
| Kotlin Gradle plugins | 2.0.21 | root/all modules | Kotlin compile, Android, serialization, Compose compiler | Si | Stable | Build time |
| Kotlin stdlib | 2.0.21 | app/core | Kotlin runtime | Si | Stable | Runtime/JVM |
| kotlinx.serialization-json | 1.6.3 | core:model | JSON and JSONL data contract | Si | Stable | JVM runtime |
| kotlinx.serialization-core | 1.6.3 | core:model | Serialization runtime transitive dependency | Si | Stable | JVM runtime |
| Compose BOM | 2024.10.00 | app | Pins Compose versions | Si | Stable | Android UI runtime |
| Compose UI | 1.7.4 via BOM | app | Manual session UI and Compose testing | Si | Stable | Android UI runtime/test |
| Compose Foundation | 1.7.4 via BOM | app | Manual session layout primitives | Si | Stable | Android UI runtime |
| Compose Material3 | 1.3.0 via BOM | app | D1–D7, UX-9/UX-10 screens, `NavigationBar`, `SyncAccountCard`, dialogs, theme | Si | Stable | Android UI runtime |
| Compose Material Icons Core | 1.7.4 via BOM | app | Lightweight core icons (`material-icons-extended` avoided due to 8 GB RAM host constraint) | Si | Stable | Android UI runtime |
| OkHttp | 4.12.0 | core:sync | Supabase Auth (GoTrue), PostgREST sync, and Phoenix Realtime WebSocket client (`supabase-kt 3.x` avoided to preserve Kotlin `2.0.21`) | Si | Stable | Android/JVM runtime |
| OkHttp MockWebServer | 4.12.0 | core:sync tests | Deterministic HTTP/WebSocket tests for Supabase clients | Si | Stable | Test only |
| `:core:sync` | local module | core/sync | AuthSessionStore (Keystore AES-256-GCM), merge engine, connectivity gate, WorkManager worker | Si | Local | Android runtime/test |
| Compose UI Test JUnit4 | 1.7.4 via BOM | app androidTest | Compose UI assertions for D1, D2, D3, and D4 | Si | Stable | Test only |
| Compose UI Test Manifest | 1.7.4 via BOM | app debug | Compose test manifest support | Si | Stable | Debug/test only |
| Compose Runtime | 1.7.4 via BOM | app | Compose runtime transitive dependency | Si | Stable | Android UI runtime |
| Activity Compose | 1.10.1 | app | `ComponentActivity.setContent` integration | Si | Stable | Android runtime |
| AndroidX Activity / Activity KTX | 1.10.1 | app | Transitive Activity support | Si | Stable | Android runtime |
| AndroidX Core / Core KTX | 1.13.1 | app | Transitive AndroidX compatibility support | Si | Stable | Android runtime |
| AndroidX Lifecycle | 2.8.3 | app | Lifecycle-aware Flow collection and ViewModel integration | Si | Stable | Android runtime |
| Lifecycle Runtime Compose | 2.8.3 | app | `collectAsStateWithLifecycle` in Compose | Si | Stable | Android runtime |
| Lifecycle ViewModel Compose | 2.8.3 | app | Compose `viewModel(factory = ...)` integration | Si | Stable | Android runtime |
| Lifecycle ViewModel KTX | 2.8.3 | app | `viewModelScope` for manual session, technique catalog, session detail, trash, and history ViewModels | Si | Stable | Android runtime |
| AndroidX SavedState | 1.2.1 | app | Transitive Activity state support | Si | Stable | Android runtime |
| AndroidX Startup | 1.1.1 | app | Transitive initializer provider for AndroidX libraries | Si | Stable | Android runtime |
| AndroidX WorkManager runtime KTX | 2.9.0 | app | Unique delayed and periodic continuity backup workers | Si | Stable | Android runtime |
| AndroidX WorkManager testing | 2.9.0 | app androidTest | WorkManager scheduling assertions for continuity tests | Si | Stable | Test only |
| AndroidX ProfileInstaller | 1.4.0 | app | Transitive baseline profile install hooks | No directa; transitive | Stable | Android runtime |
| AndroidX Graphics Path | 1.0.1 | app | Transitive Compose graphics support | Si, transitive | Stable | Android runtime; includes native `libandroidx.graphics.path.so` |
| Room Gradle Plugin | 2.7.1 | core:database | Schema export configuration | Si | Stable | Build time |
| KSP Gradle Plugin | 2.0.21-1.0.28 | core:database | Room compiler integration matched to Kotlin 2.0.21 | Si | Stable | Build time |
| Room Runtime | 2.7.1 | core:database | Room database runtime and DAO support | Si | Stable | Android runtime |
| Room Compiler | 2.7.1 | core:database | KSP processor for Room generated code | Si | Stable | Build time |
| Room Runtime | 2.7.1 | core:data | Required direct API dependency for `AnclaDatabase`/`RoomDatabase` repository composition | Si | Stable | Android runtime |
| Room Runtime | 2.7.1 | app | Available to production composition through `:core:database`; no DAO access from UI/ViewModel | Si | Stable | Android runtime |
| AndroidX SQLite | 2.5.0 | core:database transitive | SQLite abstraction used by Room | Si, transitive | Stable | Android runtime |
| Kotlin Coroutines | 1.7.3 | app/core direct and core:database transitive | Flow APIs, ViewModel dispatching, manual and catalog use cases, fakes, IO dispatching, repository tests, and transitive Room runtime dependency | Si | Stable | Android/JVM runtime |
| Kotlin Coroutines Android | 1.7.3 | app | Android dispatcher support for D1 ViewModel | Si | Stable | Android runtime |
| Kotlin Coroutines Test | 1.7.3 | app tests | ViewModel and vertical integration coroutine control | Si | Stable | Test only |
| Kotlin stdlib | 2.1.10 | core:database transitive resolution | Transitive Room/AndroidX runtime resolution in database Android classpaths | Si, transitive | Stable | Android runtime |
| AndroidX Test Core | 1.6.1 | core:database androidTest | Instrumented test context and utilities | Si | Stable | Test only |
| AndroidX Test Ext JUnit | 1.2.1 | core:database androidTest | JUnit4 Android test runner integration | Si | Stable | Test only |
| AndroidX Test Runner | 1.6.2 | core:database androidTest | Instrumentation test runner | Si | Stable | Test only |
| AndroidX Test Core | 1.6.1 | app androidTest | Context access for vertical integration test | Si | Stable | Test only |
| AndroidX Test Ext JUnit | 1.2.1 | app androidTest | Android JUnit4 integration | Si | Stable | Test only |
| AndroidX Test Runner | 1.6.2 | app androidTest | App instrumentation runner | Si | Stable | Test only |
| JUnit4 | 4.13.2 | app tests/androidTest | Compose, ViewModel, and vertical integration test annotations/rules | Si | Stable | Test only |
| Kotlin test | 2.0.21 | core:model/core:testing tests | Unit test assertions and JUnit integration | Si | Stable | Test only |
| `:core:backup` | local module | core/backup | Pure Kotlin portable ZIP DTOs, JSONL/CSV, manifest, schemas, checksums, and defensive validation | Si | Local | JVM runtime/test |
| JUnit Platform | Gradle/Kotlin managed | tests | Unit test runner | Si | Stable | Test only |

## Confirmations

- Dependencies belong only to this Gradle project.
- Versions are fixed directly or by pinned Compose BOM.
- No `latest`, dynamic, alpha, beta, preview, or release-candidate versions were introduced.
- No global Java, Gradle, Android Studio, SDK, PATH, registry, emulator, Docker, WSL, or plugin changes were made.
- No analytics, Crashlytics, Firebase, ads, telemetry, or tracking SDKs are declared.
- Network permissions (`INTERNET`, `ACCESS_NETWORK_STATE`) are declared strictly for optional Supabase user sync (HTTPS/WSS, RLS-protected, publishable key only; zero `service_role` secret).
- Room is scoped to `:core:database`; `:core:model` remains without Android or Room dependencies.
- `:core:domain` depends only on `:core:model` and Kotlin Coroutines (including pure `SyncRepository` contracts).
- `:core:sync` uses OkHttp `4.12.0` + `kotlinx-serialization-json:1.6.3` directly over GoTrue/PostgREST/Realtime instead of `supabase-kt 3.x` to avoid pulling Kotlin `2.1+` or Ktor 3 incompatibilities against Kotlin `2.0.21`.
- `:app` uses `material-icons-core` plus lightweight bespoke XML vector drawables in `res/drawable/` instead of `material-icons-extended`.
- `:core:data` depends on `:core:domain` and `:core:database`; it has no Compose or ViewModel dependency.
- `:core:testing` depends on `:core:domain` for reusable fakes; `:app` uses `:core:testing` only in tests.
- In D5, `:app` depends on `:core:model`, `:core:domain`, `:core:data`, and `:core:database` to compose the manual session, technique catalog, detail, trash, history, and assessment flows. `:core:database` is used only in the production composition root and integration tests.
- `:app` UI and ViewModels depend on domain use cases, not on DAO, SQL, Room entities, or `AnclaDatabase`.
- D5 introduced no new third-party dependencies, no global tooling changes, and no dependency version changes.
- D7 introduced only the local `:core:backup` module. It uses existing `kotlinx.serialization` plus JDK ZIP, streams, and SHA-256 APIs; no external ZIP, CSV, crypto, DI, network, or cloud dependency was added.
- D7B introduced only AndroidX WorkManager `2.9.0` for bounded unique background scheduling; no network constraint, account, cloud SDK, or global dependency was added.
- Room `2.8.3` was rejected after a KSP schema export failure caused by a `kotlinx.serialization` mismatch. Room `2.7.1` compiled, exported schema, and passed instrumented tests without changing Kotlin, AGP, or `kotlinx.serialization`.
- `androidx.test:rules` and `room-testing` were not retained because B1 tests do not need them after schema v1 is validated through the exported Room schema asset.
- No dependency modifies CronoVoz, Captura Factura, or any neighboring project.

## Manifest Contributions

- AndroidX Core contributes `bo.com.fdx.mindfulnesslocal.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, a signature permission used by AndroidX dynamic receiver handling.
- AndroidX Startup contributes `androidx.startup.InitializationProvider`, not exported, with authority `bo.com.fdx.mindfulnesslocal.androidx-startup`.
- AndroidX ProfileInstaller contributes `androidx.profileinstaller.ProfileInstallReceiver`, exported and protected by `android.permission.DUMP`.
- WorkManager contributes package-private scheduling services and receivers plus `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, and `FOREGROUND_SERVICE` permissions. These are library-managed scheduling components; Ancla adds no custom receiver, alarm, foreground service, or exported provider.
- D1 adds `android:name="bo.com.fdx.mindfulnesslocal.AnclaApplication"` to the main app manifest.
- Room's `androidx.room.MultiInstanceInvalidationService` was removed from the main merged manifest with `tools:node="remove"` because D1 does not use multi-process invalidation.
- Room/KSP in `:core:database`, repository code in `:core:data`, and use cases in `:core:domain` add no app-defined exported components.

## Native Libraries

- `androidx.graphics:graphics-path:1.0.1` contributes `libandroidx.graphics.path.so`.
- `assembleDebug` may warn that this library could not be stripped; the APK still builds and installs.
- Room `2.7.1`, KSP, Kotlin Coroutines, `:core:domain`, `:core:data`, and AndroidX Test add no native libraries to the app APK in D5.
