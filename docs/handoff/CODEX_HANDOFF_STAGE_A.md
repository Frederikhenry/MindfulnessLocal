# Codex Handoff Stage A

## Resumen Ejecutivo

Solicitado: cerrar profesionalmente la Etapa A antes de Room, con auditoria real, invariantes, serializacion estable, golden files, pruebas, documentacion, inventarios, auditoria de privacidad, auditoria de aislamiento, validacion en dispositivo, handoff y tag si corresponde.

Completado: invariantes fundamentales del contrato, `DataContractJson` estable, golden JSON/JSONL v1, pruebas de compatibilidad, documentacion autoritativa minima, inventario de dependencias, auditoria de manifest fusionado, validacion Gradle, instalacion y apertura en Samsung <PRIMARY_ANDROID_DEVICE>.

No completado por alcance: Room, persistencia, DAO, repositorios, migracion, import/export, restore, UI funcional, navegacion, temporizador, notificaciones, estadisticas, IA, backend, cuentas, sync e integraciones.

Resultado general: Stage A queda cerrada tecnicamente cuando el commit documental y el tag `stage-a-contract-validated` queden creados.

## Git Inicial

- Ruta: `<WORKSPACE_ROOT>`
- Rama: `main`
- HEAD inicial: `8f9ad12033bb4fe4bd06be082f84e1e21a870d68`
- Working tree inicial: limpio; solo ignorados `.gradle/`, `.kotlin/`, `build/`, `app/build/`, `core/*/build/`, `local.properties`
- Commits iniciales:
  - `8f9ad12 feat: establish versioned wellbeing data contract`
  - `21e2d3a chore: bootstrap MindfulnessLocal Android project`
- Tags iniciales: ninguno

## Git Final

- Rama esperada: `main`
- HEAD final: commit documental que contiene este archivo; el hash exacto se reporta en la entrega final despues del commit.
- Working tree final esperado: limpio, con solo archivos generados/locales ignorados.
- Commits esperados en este cierre:
  - `fix: enforce wellbeing contract invariants`
  - `test: lock wellbeing contract compatibility`
  - `docs: close stage A contract foundation`
- Tag esperado: `stage-a-contract-validated`

## Entorno

- Java: Temurin OpenJDK `17.0.19+10`
- Java path: `C:\Program Files\Eclipse Adoptium\jdk-17.0.19.10-hotspot\bin\java.exe`
- Gradle Wrapper: `8.13`
- AGP: `8.12.3`
- Kotlin: `2.0.21`
- Compose BOM: `2024.10.00`
- Activity Compose: `1.10.1`
- Android SDK: `<ANDROID_SDK>`
- Installed platforms: `android-35`, `android-36`
- Build Tools: `34.0.0`, `35.0.0`, `36.0.0`
- ADB device: `<PRIMARY_DEVICE_SERIAL>`, `<PRIMARY_ANDROID_DEVICE>`, Android `14`, SDK `34`
- Laptop isolation: no global software, PATH, Java, Android SDK, Android Studio, emulator, registry, neighboring repo, WSL, Docker, or shared-cache changes were made.

## Contrato

Version: `1.0.0`

Models:

- `MeditationSession`: `id`, `localDate`, `startedAt`, `endedAt`, `timePrecision`, `zoneId`, `plannedDurationSeconds`, `actualDurationSeconds`, `techniqueId`, `status`, `shortNote`, `gratitudeText`, `source`, `sourceReference`, `createdAt`, `updatedAt`, `deletedAt`, `schemaVersion`.
- `SessionAssessment`: `id`, `sessionId`, `moment`, scores, `scaleVersion`, `createdAt`, `updatedAt`.
- `CatalogItem`: `id`, `category`, `canonicalKey`, `displayName`, `description`, `isSystem`, `isActive`, `sortOrder`, `createdAt`, `updatedAt`.
- `SessionObservation`: `id`, `sessionId`, `category`, `catalogItemId`, `rawText`, `isPrimary`, `intensity`, `source`, `createdAt`.
- `Tag`: `id`, `normalizedName`, `displayName`, `createdAt`, `updatedAt`.

Invariants:

- `DATE_ONLY`: `startedAt == null` and `endedAt == null`.
- `DATE_TIME`: `startedAt != null`.
- `endedAt >= startedAt` when both exist.
- `localDate` must match `startedAt` interpreted with `zoneId`.
- Durations are null or non-negative seconds.
- Scores and observation intensity are null or `0..10`.
- UUID wrappers reject empty and invalid UUID text.
- `DELETED` sessions require `deletedAt`; non-deleted sessions reject it.

JSON:

- `encodeDefaults = true`
- `explicitNulls = true`
- `ignoreUnknownKeys = true`
- `isLenient = false`
- `coerceInputValues = false`
- `prettyPrint = false`

JSONL: supported as one canonical JSON object per line.

Golden files: all under `core/model/src/test/resources/contract/v1/`.

Compatibility: tests cover valid goldens, round trip, canonical output, field names, enum values, explicit nulls, ISO 8601, UUID text, future unknown fields, unknown enum rejection, malformed JSON rejection, validations, and independence from Android and Room.

## Dependencias

See `docs/dependencies/DEPENDENCY_INVENTORY.md`.

Key dependencies:

- Gradle wrapper `8.13`
- AGP `8.12.3`
- Kotlin `2.0.21`
- kotlinx.serialization JSON `1.6.3`
- Compose BOM `2024.10.00`
- Compose UI/Foundation `1.7.4`
- Activity Compose `1.10.1`

No analytics, Firebase, Crashlytics, ads, telemetry, Room, network SDK, or global installation.

Native library: `androidx.graphics:graphics-path:1.0.1` contributes `libandroidx.graphics.path.so`.

## Manifest Android

Source: merged debug manifest.

- Package: `bo.com.fdx.mindfulnesslocal`
- Permissions: no `android.permission.INTERNET`; AndroidX Core contributes package-derived signature permission `bo.com.fdx.mindfulnesslocal.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
- No `sharedUserId`.
- Activity: only app Activity is `bo.com.fdx.mindfulnesslocal.MainActivity`, exported for launcher.
- Services: none.
- Providers: `androidx.startup.InitializationProvider`, exported false, authority `bo.com.fdx.mindfulnesslocal.androidx-startup`.
- Receivers: `androidx.profileinstaller.ProfileInstallReceiver`, exported true and protected by `android.permission.DUMP`.
- Queries: none.
- Authorities: package-derived; no duplicate authority error observed.

Risk: low; exported dependency receiver is not app-defined and is protected by platform permission.

## Archivos

Created:

- `README.md`
- `AGENTS.md`
- `ARCHITECTURE.md`
- `DATA_CONTRACT.md`
- `DECISIONS.md`
- `ROADMAP.md`
- `core/model/src/test/resources/contract/v1/*.json`
- `core/model/src/test/resources/contract/v1/session_observations.jsonl`
- `docs/dependencies/DEPENDENCY_INVENTORY.md`
- `docs/security/MERGED_MANIFEST_AUDIT.md`
- `docs/handoff/CODEX_HANDOFF_STAGE_A.md`

Modified:

- `.gitignore`
- `core/model/src/main/kotlin/bo/com/fdx/mindfulnesslocal/model/DataContractJson.kt`
- `core/model/src/main/kotlin/bo/com/fdx/mindfulnesslocal/model/Enums.kt`
- `core/model/src/main/kotlin/bo/com/fdx/mindfulnesslocal/model/MeditationSession.kt`
- `core/model/src/test/kotlin/bo/com/fdx/mindfulnesslocal/model/DataContractTest.kt`
- `docs/contract/DATA_CONTRACT_IMPLEMENTATION.md`

## Pruebas

Commands and results:

- `.\gradlew.bat clean`: passed, exit code `0`.
- `.\gradlew.bat test`: passed, exit code `0`.
- `.\gradlew.bat :core:model:test`: passed, exit code `0`.
- `.\gradlew.bat :core:testing:test`: passed, exit code `0`.
- `.\gradlew.bat assembleDebug`: passed, exit code `0`.
- `.\gradlew.bat installDebug`: passed, exit code `0`.

Warnings:

- Task `:app:stripDebugDebugSymbols` warned: `Unable to strip the following libraries, packaging them as they are: libandroidx.graphics.path.so`.
- Impact: non-blocking; APK built, installed, and launched.

Corrections made after test feedback:

- Canonical output assertion was corrected to compare against golden content.
- `malformed.json` was changed to syntactically invalid JSON.

## Dispositivo

- Device: Samsung `<PRIMARY_ANDROID_DEVICE>`
- Android: `14`
- SDK: `34`
- APK package confirmed with `aapt`: `bo.com.fdx.mindfulnesslocal`
- Launchable Activity: `bo.com.fdx.mindfulnesslocal.MainActivity`
- Install: passed.
- Force-stop: only `bo.com.fdx.mindfulnesslocal`.
- Start: `adb shell am start -n bo.com.fdx.mindfulnesslocal/.MainActivity`, passed.
- Process: `pidof bo.com.fdx.mindfulnesslocal` returned `18330`.
- Logcat filtered scan: no `FATAL EXCEPTION`, install failure, duplicate provider, conflicting provider, or class-not-found signal for the package.
- Coexistence inventory before and after install on user `0`:
  - `package:bo.com.fdx.mindfulnesslocal`
  - `package:com.example.companion_a.test`
  - `package:com.example.companion_b`
  - `package:com.example.companion_a`
- No other app was opened, stopped, cleared, uninstalled, replaced, or inspected.
- Note: unscoped `pm list packages` failed because Samsung Secure Folder user `150` is not accessible to shell. The read-only inventory was repeated with `--user 0`, the current user.

## Divergencias

- `techniqueId` remains nullable because that was the existing Stage A contract. The prompt mentioned keeping it obligatory if implemented that way and not converting it to null; no conversion was performed in this close.
- `SessionStatus` now admits the conceptual states requested, while preserving existing `PLANNED` and `DELETED` values for current compatibility.
- Merged manifest includes AndroidX ProfileInstaller receiver exported with `android.permission.DUMP`; this is dependency-provided, not app-defined.
- AndroidX Core contributes a package-derived signature permission for dynamic receiver handling.

## Riesgos

- CRITICO: none known.
- ALTO: none known.
- MEDIO: `applicationId` remains provisional for public distribution.
- MEDIO: source architecture documents from the initial bootstrap were absent; minimal authoritative docs were created now.
- BAJO: AndroidX ProfileInstaller receiver is exported but platform-permission protected.
- BAJO: `libandroidx.graphics.path.so` strip warning persists and is non-blocking.

## Decisiones Pendientes

- Confirm public `applicationId`.
- Decide whether to introduce system catalog item `UNKNOWN_TECHNIQUE / Tecnica desconocida`.
- Decide whether to keep `PLANNED` and `DELETED` as long-term session statuses or migrate them in a future contract version.
- Define Room schema and persistence mapping in Etapa B.
- Define historical migration policy and privacy controls before XLSX work.

## Siguiente Paso

Etapa B should be one small reversible increment: introduce Room dependency and an empty persistence module or direct app-local database skeleton only after architecture approves the exact module boundary.

## CONTEXTO PARA DEVOLVER AL CHAT DE ARQUITECTURA

Ruta: `<WORKSPACE_ROOT>`

Rama: `main`

HEAD inicial: `8f9ad12033bb4fe4bd06be082f84e1e21a870d68`

HEAD final: commit documental que contiene este handoff; hash exacto reportado por Codex en la entrega final.

Commits:

- `21e2d3a chore: bootstrap MindfulnessLocal Android project`
- `8f9ad12 feat: establish versioned wellbeing data contract`
- `fix: enforce wellbeing contract invariants`
- `test: lock wellbeing contract compatibility`
- `docs: close stage A contract foundation`

Tag: `stage-a-contract-validated` si el working tree final queda limpio y el tag no existia.

Working tree esperado: limpio; solo ignorados `.gradle/`, `.kotlin/`, `build/`, `app/build/`, `core/model/build/`, `core/testing/build/`, `local.properties`.

Modulos: `:app`, `:core:model`, `:core:testing`.

Versiones: Gradle Wrapper `8.13`, AGP `8.12.3`, Kotlin `2.0.21`, kotlinx.serialization JSON `1.6.3`, Compose BOM `2024.10.00`, Activity Compose `1.10.1`, Java Temurin `17.0.19`, `compileSdk 36`, `targetSdk 36`, `minSdk 26`, app version `0.1.0`, data contract `1.0.0`, database schema version inexistente porque Room no existe.

Modelos: `MeditationSession`, `SessionAssessment`, `CatalogItem`, `SessionObservation`, `Tag`; identifiers UUID tipados; enums con `@SerialName`.

Invariantes: `DATE_ONLY` sin instants; `DATE_TIME` con `startedAt`; `endedAt >= startedAt`; `localDate` coherente con `startedAt` y `zoneId`; duraciones null o segundos no negativos; scores null o `0..10`; UUID valido; reglas de borrado logico.

Configuracion JSON: `encodeDefaults=true`, `explicitNulls=true`, `ignoreUnknownKeys=true`, `isLenient=false`, `coerceInputValues=false`, `prettyPrint=false`.

Golden files: `core/model/src/test/resources/contract/v1/` contiene sesiones date-only, date-time, incomplete, nullable, assessments before/after, catalog item, observations JSONL, tag, future unknown field, unknown enum, malformed JSON.

Dependencias: sin Room, sin Firebase, sin Crashlytics, sin Analytics, sin ads, sin red; Compose/Activity/AndroidX solo para shell tecnico; `core:model` solo Kotlin/JVM + kotlinx.serialization.

Manifest: package `bo.com.fdx.mindfulnesslocal`; no `INTERNET`; no `sharedUserId`; launcher Activity exportada; AndroidX Startup provider no exportado con authority `bo.com.fdx.mindfulnesslocal.androidx-startup`; AndroidX ProfileInstaller receiver exportado con `android.permission.DUMP`; no services; no queries; no duplicate authorities.

Permisos: no permisos invasivos; AndroidX Core agrega permission signature derivada del paquete `bo.com.fdx.mindfulnesslocal.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

Pruebas: `clean`, `test`, `:core:model:test`, `:core:testing:test`, `assembleDebug`, `installDebug` pasaron con exit code `0`.

Dispositivo: Samsung `<PRIMARY_ANDROID_DEVICE>`, Android `14`, SDK `34`; APK confirmado como `bo.com.fdx.mindfulnesslocal`; `MainActivity` abrio; proceso propio observado; sin `FATAL EXCEPTION`.

Aislamiento: no se instalo ni modifico software global; no se tocaron PATH, JAVA_HOME, ANDROID_HOME, ANDROID_SDK_ROOT, Android Studio, emuladores, registro, Docker, WSL, caches compartidas ni repositorios vecinos.

Convivencia celular: inventario user `0` antes/despues mostro paquetes separados `bo.com.fdx.mindfulnesslocal`, `com.example.companion_b`, `com.example.companion_a`, `com.example.companion_a.test`; ninguna otra aplicacion fue reemplazada, borrada, detenida, abierta, inspeccionada o modificada.

Advertencias: `libandroidx.graphics.path.so` no pudo strippearse en `:app:stripDebugDebugSymbols`; no bloquea. `pm list packages` sin `--user` fallo por Secure Folder user `150`; se uso lectura `--user 0`.

Divergencias: `techniqueId` sigue nullable por contrato existente; `SessionStatus` conserva `PLANNED` y `DELETED` ademas de estados conceptuales; AndroidX aporta receiver y permission signature.

Riesgos: sin criticos ni altos conocidos; medios: applicationId provisional y decisiones de arquitectura faltantes; bajos: receiver AndroidX protegido y warning nativo no bloqueante.

Decisiones pendientes: confirmar applicationId publico; decidir `UNKNOWN_TECHNIQUE`; decidir status finales; definir Room Etapa B; definir migracion historica y privacidad.

Siguiente paso: Etapa B en un incremento pequeno y reversible, solo despues de decision arquitectonica sobre frontera de persistencia.
