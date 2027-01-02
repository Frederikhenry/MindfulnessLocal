# Registro Vivo de Errores, Bloqueos y Aciertos (Errors & Wins Ledger)

Este documento conserva la memoria técnica verificada de **MindfulnessLocal / Ancla** para que cualquier ADE o desarrollador evite repetir errores conocidos y mantenga las decisiones arquitectónicas que ya demostraron solidez.

> **Regla de mantenimiento:** Cada hito cerrado o bug resuelto debe añadir una entrada concisa y factual en este registro antes de finalizar.

---

## Errores y Bloqueos Históricos (Lecciones Aprendidas)

### 1. Incompatibilidad de versiones Kotlin / KSP / Serialization / SDKs externos
- **Error:** Room `2.8.3` falló en la exportación de esquema con KSP por discrepancia con `kotlinx.serialization`; de forma similar, `kotlinx-serialization-json 1.8.1` y `supabase-kt 3.x` elevan `kotlin-stdlib` a `2.1.x+` mientras el proyecto usa Kotlin `2.0.21`.
- **Solución aplicada:** Mantener `Room 2.7.1`, `KSP 2.0.21-1.0.28` y `kotlinx-serialization-json 1.6.3`. Para la capa de sincronización Supabase (`:core:sync`), usar **OkHttp `4.12.0` + `kotlinx-serialization-json 1.6.3`** (REST GoTrue + PostgREST + WebSocket Phoenix Realtime) en lugar de SDKs que fuercen `kotlin-stdlib 2.1+` o Ktor 3.
- **Regla preventiva:** Verificar siempre el `.pom` transitivo de cualquier dependencia nueva contra Kotlin `2.0.21`.

### 2. Fallo de AGP 8.12.3 con `--serial` en tareas conectadas
- **Error:** `.\gradlew.bat connectedDebugAndroidTest --serial <id>` lanzó `UnsupportedOperationException` dentro de `DeviceProviderInstrumentTestTask.getFilteredDevices` al intentar mutar una colección inmutable.
- **Solución aplicada:** Aislar el servidor ADB dedicado o seleccionar el emulador desechable mediante la variable de entorno `ANDROID_SERIAL=emulator-xxxx` (nunca `--serial`).

### 3. Emuladores API 30 ATD vs API 36 Play Store para pruebas SAF y memoria
- **Error:** La imagen AOSP ATD API 30 no incluye `DocumentsUI` (`ACTION_OPEN_DOCUMENT` falla con `No activity found`), mientras que API 36 Play Store con poca RAM libre sufre ANR de arranque o `StaleObjectException` en filas recicladas del selector.
- **Solución aplicada:** Precompilar los APK con `cmd package compile -m speed` en el clon API 36, usar reintentos acotados ante `StaleObjectException` en `LegacyImportRealSafE2ETest`, y ejecutar las pruebas generales en clon API 30 ATD / clon aislado con `tools/check_devices.ps1` desconectando dispositivos físicos.

### 4. `AccessDeniedException` en rutas de usuario bajo Windows / Gradle Cache
- **Error:** Invocaciones concretas de Gradle y sondas JDK en carpetas de escritorio con permisos heredados/bloqueados fallaron con `AccessDeniedException` sobre `gradle-core-api-8.13.jar`.
- **Solución aplicada:** Usar el wrapper oficial (`.\gradlew.bat`), mantener `--offline` cuando no haya cambios de dependencias, y evitar limpiar cachés globales o alterar variables del host.

### 5. Teclado de dictado por voz / IME enviando formularios multilínea
- **Error:** Campos de texto con `ImeAction.Done` o acciones por defecto podían enviar el formulario al dictar o pulsar Enter.
- **Solución aplicada:** Fijar `KeyboardCapitalization.Sentences` e `ImeAction.Default` en todos los campos multilínea (`shortNote`, `gratitudeText`, detalles), garantizando que Enter inserte salto de línea sin enviar el formulario.

### 6. Exposición accidental de rutas locales y seriales en documentación histórica
- **Error:** Handoffs y validaciones iniciales registraron rutas locales de Windows (`<USER_HOME>\...`), nombres de usuario y seriales de dispositivos físicos en archivos rastreados por Git.
- **Solución aplicada:** Saneamiento sistemático de documentación a marcadores genéricos (`<WORKSPACE_ROOT>`, `<PRIMARY_ANDROID_DEVICE_SERIAL>`) y creación de `RepoSecurityHygieneTest` para bloquear futuros commits con rutas personales, credenciales o tokens.

### 7. Choque `UNIQUE` durante reasignación de `canonicalKey` / `normalizedName` en SQLite
- **Error:** Al recibir por Realtime/PostgREST un `catalog_item` o `tag` remoto con distinto UUID pero igual `(category, canonicalKey)` o `normalizedName`, intentar `insert` antes de eliminar la fila local lanzaba `SQLiteConstraintException (code 2067)`, mientras borrar antes disparaba `ON DELETE CASCADE / SET NULL`.
- **Solución aplicada:** En `RoomSyncMergeEngine` (`mergeRemoteCatalogItemLocked`, `mergeRemoteTagLocked`), actualizar primero la fila local conflictiva a `__rebind_<id>` en su clave única, insertar el registro canónico remoto, reasignar FKs hijas (`meditation_sessions.techniqueId`, `session_observations.catalogItemId`, `session_tags.tagId`) y eliminar al final la fila antigua dentro de la misma transacción.

### 8. Activación selectiva de `sync_outbox` según `OWNER_USER_ID`
- **Error / Trampa:** Suponer que una BD recién creada sin enlace de usuario acumularía mutaciones en `sync_outbox`.
- **Comportamiento correcto verificado:** `SyncMutationRecorder` solo registra en `sync_outbox` / `sync_tombstones` cuando `sync_metadata[owner_user_id]` está presente (`ensureInitialUserLink` en login/registro), evitando llenar cola infinita en instalaciones puramente locales.

### 9. Incompatibilidad parcial de `CatalogItemId` / `TimePrecision` en fixtures sintéticos
- **Regla recordada:** `:core:model` valida UUID portátil en `CatalogItemId` (las técnicas del sistema mantienen `isSystem = true` y UUID v4; distinguir técnicas personalizadas por `!it.isSystem` en UI) y exige `plannedDurationSeconds == null` o coherencia estricta en `DATE_ONLY`.

### 10. BOM UTF-8 en `keystore.properties` bajo Windows + Caché de Configuración Gradle
- **Error:** Un archivo `keystore.properties` escrito en Windows con BOM UTF-8 (`0xEF 0xBB 0xBF`) anteponía `\uFEFF` a la primera clave (`ANCLA_KEYSTORE_PATH`) al leerse con `Properties.load()`, y las lecturas directas de `java.io.File` no invalidaban `org.gradle.configuration-cache=true`, produciendo en silencio `app-release-unsigned.apk` y `.aab` sin firma.
- **Solución aplicada:** Leer `local.properties` y `keystore.properties` mediante `providers.fileContents(...).asText.orNull?.removePrefix("\uFEFF")` más `providers.environmentVariable(...)` en `app/build.gradle.kts`, guardar `keystore.properties` sin BOM y verificar siempre la salida real con `apksigner verify --print-certs` y `jarsigner -verify`.

### 11. `jarsigner -verify` sale `0` con `.aab` sin firma, `ubuntu-latest` sin KVM/`libpulse0` y nodos `[0,0][0,0]` en UIAutomator
- **Error:** `jarsigner -verify <file>.aab` imprime `jar is unsigned.` pero retorna código de salida `0` si no se comprueba su texto; en GitHub Actions, `reactive-circus/android-emulator-runner` no resuelve (`ReactiveCircus` es sin guion), `ubuntu-latest` (`ubuntu-26.04`) carece de `libpulse.so.0`, `macos-latest` ARM64 falla con `HVF error: HV_UNSUPPORTED`, y `gh release create <tag> files...` falló con `HTTP 500` en borrador; además, en Compose (`NavigationBarItem`), UIAutomator puede emitir nodos `[0,0][0,0]` y `DocumentsUI` bloquea `uiautomator dump`.
- **Solución aplicada:** En `.github/workflows/release.yml`, exigir `jarsigner -verify "$aab" | grep -q "jar verified."` más `apksigner verify --print-certs`, crear el release primero sin archivos (`gh release create --target "$GITHUB_SHA"`) y subir cada artefacto con reintentos vía `gh release upload --clobber`; en `.github/workflows/android-ci.yml` ejecutar `emulator_smoke` sobre `ubuntu-24.04` instalando `libpulse0 libgl1` + reglas `99-kvm4all.rules` (`ReactiveCircus/android-emulator-runner@v2`, `api-level: 30`, `aosp_atd`, `x86_64`, `-no-metrics`); en `.local/run_release_smoke.py`, filtrar bounds sin área y subir al ancestro pulsable.

### 12. Bloqueo de `ContinuityRecoveryGate` al pulsar `Recuperar mi historial` en instalación limpia
- **Error:** En `AnclaNavHost.kt`, `ContinuityRecoveryGateScreen` solo asignaba `destination = AnclaDestination.Protection(fromRecoveryGate = true)` mientras `continuityGateState.showGate` seguía siendo `true`, de modo que `when { continuityGateState.showGate -> ... else -> ... }` impedía abrir `Protección de datos` y `Copias de seguridad` desde el arranque limpio de un APK `release`.
- **Solución aplicada:** Refactorizar el flujo inicial en `ContinuityGateRecoveryFlow` (`GateRecoveryMode`: `NONE`, `SYNC_LOGIN`, `PROTECTION`, `BACKUP`, `IMPORT_HISTORY` + `BackHandler`), refrescando también el gate al recibir `lastSyncedAtEpochMs`, validado con `ContinuityGateRecoveryE2ETest` y Smoke R8 en `Ancla_UX9` (`0.2.1`).

### 13. Snackbar de prellenado cubriendo `"Guardar sesión"` y escape de `&` en `adb shell am start`
- **Error:** Al llegar con prellenado `ancla://`, emitir `userMessage` en `Scaffold(snackbarHost)` superponía el Snackbar 4 s justo sobre el CTA inferior `"Guardar sesión"` tras `.performScrollTo()`, bloqueando toques inmediatos en E2E y UX real; en `adb shell`, pasar `ancla://register?a=1&b=2` sin comillas simples hacía que `/system/bin/sh` partiera el argumento por `&`.
- **Solución aplicada:** Reemplazar `userMessage` en `applyExternalPrefill` por un banner inline superior no bloqueante (`externalPrefillSource` → `external-prefill-banner` en `ManualSessionScreen`), despejando inmediatamente `"Guardar sesión"`, y envolver la URI entre comillas simples en el comando `adb shell` de `.local/run_release_smoke.py`.

---

## Aciertos Arquitectónicos y de Producto

### 1. Identificadores UUID v4 portables y contrato independiente (`:core:model`)
- **Acierto:** Haber diseñado desde la Etapa A todas las entidades con UUID v4 generados en cliente, marcas ISO 8601 y separación estricta entre `:core:model` (Kotlin puro) y `:core:database` (Room).
- **Beneficio directo:** Permite sincronización multi-dispositivo e idempotente (`on_conflict=id`) con Supabase Postgres sin colisiones de autoincrement ni refactorización destructiva del contrato `1.0.0`.

### 2. Doctrina Data Safety Gate (15 puntos) + Tablas de respaldo/sync desacopladas
- **Acierto:** Nunca usar `fallbackToDestructiveMigration*`, validar migraciones en emuladores clones desechables con `MigrationTestHelper`, y mantener metadatos técnicos (`legacy_import_*`, `sync_outbox`, `sync_metadata`, `sync_tombstones`) separados de las 6 tablas de dominio.
- **Beneficio directo:** `PortableBackupDataV1` (ZIP v1) y los datos reales en dispositivos personales permanecen intactos e interoperables entre versiones.

### 3. Borrador atómico y preferencias regenerables fuera de `ancla.db`
- **Acierto:** Guardar borradores (`ancla_manual_session_draft_v1.json`), preferencias adaptativas (`ancla_ux_preferences_v1.json`) y credenciales cifradas en `noBackupFilesDir` con escritura atómica `write-sync-rename` y exclusión en `backup_rules.xml`.
- **Beneficio directo:** Cero pérdida de texto al interrumpir un registro, sin contaminar copias de seguridad ni exponer tokens.

### 4. Accesibilidad WCAG AA + codificación dual (color + símbolo geométrico)
- **Acierto:** Verificar programáticamente en `ContextualHelpAndThemeTest` contrastes `>= 4.5:1` claro/oscuro y combinar colores mnemotécnicos con formas invariantes (`● ◆ ▲ ◐ ■ ✚`) y áreas táctiles `>= 48.dp`.

### 5. Gráficos nativos en Compose `Canvas` sin dependencias pesadas
- **Acierto:** Construir `WeeklyPracticeChartCard`, barras de técnicas y el diagrama vivo de `ProjectContextScreen` con `Canvas` nativo de Jetpack Compose + iconos `material-icons-core` y drawables vectoriales XML ligeros.
- **Beneficio directo:** Cero peso adicional, sin estancamientos de compilación en hosts de 8 GB RAM, control total de accesibilidad (`contentDescription`) y coherencia visual Material 3.

### 6. Rediseño UX-10 modular manteniendo compatibilidad D1–D9 y modo `REGISTER_ONLY`
- **Acierto:** Introducir `ManualSessionPresentationMode` (`FULL`, `HOME_ONLY`, `REGISTER_ONLY`) en lugar de duplicar validaciones complejas, junto con barra inferior de 4 pestañas (`Inicio`, `Historial`, `Análisis`, `Ajustes`) y vista `ProjectContextScreen` integrada.
- **Beneficio directo:** Retorno automático al guardar hacia Inicio con tarjeta post-guardado D5 inmediata, interfaz mucho más limpia y cero regresiones en accesibilidad o reglas de dominio.

### 7. Hábitos estilo Duolingo-Calm e Inteligencia Local sin tocar el esquema Room v3 ni Postgres
- **Acierto:** Implementar `ComputeHabitAndValueUseCase` en `:core:domain` puro para calcular rachas diarias, **Escudos de Pausa automáticos** (`1` cada `5` días, máx `2`, sin quemar escudos en el día en curso), meta semanal flexible (`3..7` días), retos semanales suaves, 7 niveles de **Camino de Ancla**, mapa Canvas de 16 semanas, ranking pareado D5 **"Qué te funciona mejor"**, **Cápsula de gratitud y calma** y evolución mensual directamente desde entidades ya sincronizadas.
- **Beneficio directo:** Ambos dispositivos sincronizados reflejan exactamente la misma racha, escudos, nivel y descubrimientos sin migración de BD ni riesgo para `ancla.db`, mientras las preferencias y recordatorios WorkManager (`dailyReminderEnabled = false` por defecto) viven aislados en `noBackupFilesDir`.

### 8. Captura de Feedback In-App sin límites con trazabilidad Multi-ADE fuera de `ancla.db`
- **Acierto:** Persistir múltiples notas sin límite de texto (`Falta`, `Sobra`, `Mejora`, `Fricción`) en `filesDir/ancla_inapp_feedback_v1.json` + espejo automático `filesDir/ancla_feedback_backlog.md`, capturando automáticamente pantalla, método de disparo, sub-área, estado de sync y módulos/archivos destino (`InAppFeedbackRouteCatalog`).
- **Beneficio directo:** El usuario anota mejoras en caliente desde cualquier pantalla sin tocar Room Schema v3 (`ancla.db`), y cualquier ADE futuro puede descubrirlas en `ProjectContextScreen -> Feedback`, exportando Markdown al portapapeles/archivo o leyendo `files/ancla_feedback_backlog.md` vía `adb run-as`.

### 9. Lint `FullBackupContent`, Release R8 y Sync por Lotes Deterministas (`0.2.0`)
- **Acierto y error evitado:** En `backup_rules.xml` y `data_extraction_rules.xml`, usar únicamente `<include domain="database" path="ancla.db" .../>` (sin `<exclude>` inválidos de `cache`/`noBackup`) activa modo allowlist estricto y elimina 21 errores de Android Lint sin baseline; en pruebas instrumentadas de librerías (`:core:sync:androidTest`), interceptar `OkHttpClient` evita `SocketException EPERM` de `MockWebServer` por ausencia de permiso `INTERNET` en la librería; en `:core:sync`, `order=server_updated_at.asc,id.asc` más lotes JSON de `100` con fallback `409` escalan sincronización multi-año.
- **Beneficio directo:** `:app:lintDebug` en `0` errores, `app-release-unsigned.apk` comprimido con R8 a `2.2 MB`, `pytest` + chequeo SQL RLS en CI y push masivo 100× más rápido.

### 10. Producción Firmada R8, Canal `.dev` Paralelo, Preferencias Portables (`0002`) y Tooling Python Aislado
- **Acierto:** Firmar `app-release.apk` (`2.21 MB`) y `app-release.aab` (`5.77 MB`) desde `private/` + `keystore.properties` (sin riesgo sobre `ancla.db` gracias al protocolo guiado `ReleaseMigrationReadinessCard` + variante paralela `.dev`), extender Supabase con `public.user_preferences` (RLS estricto, 0 alertas de seguridad, fallback silencioso ante HTTP 404 para entornos sin `0002`) solo para `weeklyGoalDays` y `showGratitudeCapsuleOnHome` (sin tocar Room v3 ni alarmas locales), y aislar `tools/legacy_import` + `tools/analysis` (`Pillow` + `tzdata`) mediante `tools/run_python_tools_tests.ps1`.
- **Beneficio directo:** Smoke test de `app-release.apk` minificado con R8 verificado sin excepciones en `Ancla_UX9` (`PID` activo, Room + Kotlinx Serialization + UI Feedback operativos), suite conectada completa en verde y cero dependencias globales contaminando el equipo.

### 11. Baseline Profile Estático ART (`baseline-prof.txt`) + Gate Completo GitHub Release
- **Acierto:** Añadir `app/src/main/baseline-prof.txt` compilado en `assets/dexopt/baseline.prof` (`5,412` bytes) con verificación `cmd package compile -m speed-profile -f` en `Ancla_UX9`, junto a secretos/variables GitHub cargados por stdin (sin exponerlos en Git/consola) y `ANCLA_VERSION_CODE = run_number + 1` en `.github/workflows/release.yml`.
- **Beneficio directo:** Arranque y rutas calientes UX-10 precompiladas en modo release R8, sin riesgos de downgrade de versión ni publicación accidental de artefactos sin firma en `v*.*.*`.

### 12. Auditoría Pre-Migración de Gate Limpio + Verificación Real de `ancla-sync`
- **Acierto:** Verificar conteos de solo lectura en `ancla-sync` (`0` filas) y ensayar el gate inicial en emulador R8 (`ContinuityGateRecoveryE2ETest` + `run_release_smoke.py`) antes de cualquier transición en teléfonos reales (`0.2.1`).
- **Beneficio directo:** Eliminado un dead-end crítico de restauración ZIP en instalaciones nuevas sin tocar ni arriesgar `ancla.db` en `SM_A235M` ni `TECNO_LJ6`.

### 13. Interoperabilidad Externa Limpia (`ancla://` + MCP Stdlib) & Backup E2E Automático (`0.3.0`)
- **Acierto:** Integrar cronómetros de voz externos mediante intents `ancla://` (`singleTop`, sin temporizador interno ni proveedores SQLite exportados) y servidor MCP 100% stdlib Python 3.11+ (`tools/ancla_mcp`) que valida ZIP D7 en memoria sin extracción temporal ni dependencias de terceros, junto a `BackupRestoreRoundtripE2ETest` (exportación → tamper SHA-256 → restauración atómica + `sync_outbox`) independiente de `DocumentsUI`.
- **Beneficio directo:** Ecosistema automatizable y auditable de punta a punta manteniendo intacto el contrato `1.0.0`, Room Schema v3 y aislamiento estrictamente seguro (`service_role` bloqueado).
