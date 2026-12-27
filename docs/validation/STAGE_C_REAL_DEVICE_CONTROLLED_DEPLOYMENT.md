# Validación Etapa C — Despliegue Controlado en Dispositivo Físico y Corrección SAF

> **Documento técnico sanitizado** del despliegue controlado de **Ancla** (`MindfulnessLocal`, `bo.com.fdx.mindfulnesslocal`) iniciado desde `main @ 8dd84c0`. Se omiten deliberadamente notas personales, gratitud, `rawText`, nombres de técnica privada, rutas de usuario del sistema operativo, nombres originales de libros `.xlsx`, archivos/rutas de respaldo o paquetes privados, capturas, XML privados y el serial completo del hardware.

---

## 1. Estado General de Etapa C

- **Parte A (Intento inicial desde `main @ 8dd84c0`):** **`BLOQUEADO`** en flujo real SAF (`PASO 4.4`), detenido sin escrituras en `ancla.db` y con preservación total de las `38` sesiones activas previas y los `4` respaldos D7 existentes.
- **Corrección autorizada y puerta de pruebas (previa a reanudación):** **`APROBADA`** tras corregir el manejo de estado `SelectingFile` / `isAwaitingDocumentResult`, agregar regresión unitaria, Compose y E2E real con `DocumentsUI`, ejecutar la matriz completa JVM + emulador clon desechable (`0` fallos, `0` omitidas relevantes) y emitir/auditar un nuevo `app-debug.apk`.
- **Parte B (Reanudación en dispositivo físico autorizado, importación real, respaldo D7 posterior y restore aislado):** **`APROBADA`** (`38` sesiones `MANUAL` + `40` `LEGACY_IMPORT` = `78` activas, `0` papelera, `10` `DATE_ONLY`, `30` `DATE_TIME`, `1` fila inválida rechazada, `861` observaciones, `2` evaluaciones D5, `69` ítems de catálogo, `<=1` técnica histórica personalizada, idempotencia comprobada, backup D7 posterior validado y restore aislado con paridad canónica bit a bit aprobada en `Estrategia 1`).

---

## 2. Etapa A — Hallazgo Bloqueante Inicial y Preservación de Datos (`8dd84c0`)

### 2.1 Puertas previas superadas y preservación pre/post-instalación
| Dimensión verificada | Evidencia sanitizada (Etapa A) |
| :--- | :--- |
| **Proyecto / Contrato** | **Ancla** (`bo.com.fdx.mindfulnesslocal`), Room Schema v`2` (`MIGRATION_1_2` activa), Data Contract `1.0.0` |
| **Dispositivo físico autorizado** | `<SECONDARY_ANDROID_DEVICE>` (`<SECONDARY_DEVICE_MARKETING>`, Android `16` / API `36`, ARM64, no emulador; identificador hardware completo omitido) |
| **Compatibilidad de firma** | Certificado `Android Debug` SHA-256 `c32f3b95...8917be` **idéntico** (`APK Signature Scheme v2`) |
| **APK previo validado (Etapa A)** | `10,736,196` bytes (`SHA-256: 32B8D89ED82CA1BC13824CCFC28D3893CD0DBAE66F9C89DBB2692EFF0A62DBE4`), `versionCode = 1`, `versionName = "0.1.0"` |
| **Backup D7 previo fresco** | `105,361` bytes (`SHA-256: E5DFCEFA62085EFC3B2BDF7C892793534958946DB6E5770DD36B32C4F71D3EB0`, `exportId: 8ecbccfa-f045-4f12-a579-33ed2c03f9af`); `4` respaldos conservados (`3` previos + `1` fresco) |
| **Restore aislado previo (AVD clon)** | Room reapertura limpia (`user_version = 2`, `integrity_check = ok`, `foreign_key_check = 0`, `room_master_table = a9d61f387ee5edcab05f9017d1a650a9`), paridad canónica ZIP vs SQLite (`SHA-256: a1d7efef5ee58fa98e4aff86e7ce53a3475b4b797a7db0e4a5f2afb61f03b4bb`) |
| **Línea base confirmada en UI y backup** | `38` sesiones activas (`MANUAL`, `DATE_TIME`), `0` `LEGACY_IMPORT`, `0` en papelera, `205.0` min acumulados, `703` observaciones D6, `68` ítems de catálogo, `2` evaluaciones D5 (`BEFORE` y `AFTER`) |
| **Actualización incremental** | `adb -s <serial-TECNO> install -r app-debug.apk` -> `Success` (`firstInstallTime` preservado) |
| **Paquete histórico validado** | `9,945` bytes (`SHA-256: 9d647a3a4fb72ad0f68c267ca360658c0f7e5a9a686dc72f1cd844bd3bfc869e`), paridad bit a bit en `Download/` temporal (eliminado al detener) |

### 2.2 Defecto bloqueante observado en tiempo de ejecución
1. Al pulsar `"Seleccionar paquete histórico"` en `LegacyImportScreen`, el selector nativo (`PickActivity`) se abrió correctamente y permitió seleccionar el paquete `.zip`.
2. Android devolvió el resultado a `MainActivity` (`wm_on_activity_result_called`, mismo PID, `0` crashes).
3. Sin embargo, la pantalla quedó atrapada en `LegacyImportUiPhase.SelectingFile` con botones e `BackHandler` bloqueados y `0` escrituras en Room.
4. **Causa raíz exacta:**
   - [`LegacyImportViewModel.onSelectPackageClicked`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/legacyimport/LegacyImportViewModel.kt) asignaba `phase = LegacyImportUiPhase.SelectingFile` al lanzar SAF desde `Idle` o `Failed`.
   - [`LegacyImportUiState.isBusy`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/legacyimport/LegacyImportUiState.kt) incluía `LegacyImportUiPhase.SelectingFile`.
   - Al regresar el `Uri` válido a `onPackageUriSelected(uri)` -> `onPackageSourceSelected(source)`, la guarda `if (_uiState.value.isBusy) return` descartaba silenciosamente el resultado esperado.
   - Adicionalmente, los tests previos habían cubierto únicamente cancelación (`null`) tras `SelectingFile` y habían inyectado `LocalFile` o `Uri.fromFile(...)` directamente desde `Idle` sin recorrer el flujo completo de `ActivityResultContracts.OpenDocument`.

### 2.3 Estado post-detención de Etapa A
- `38` sesiones `MANUAL` preservadas (`0` variaciones), `0` `LEGACY_IMPORT`, `0` papelera, `4` copias D7 conservadas, archivo temporal de `Download/` eliminado, `0` operaciones destructivas (`uninstall`, `pm clear`, `install -d`, downgrade o reemplazo de `ancla.db`).

---

## 3. Corrección SAF y Máquina de Estados Actualizada

### 3.1 Cambios en `:app` (sin cambios en Room Schema v2 ni Data Contract 1.0.0)
1. **[`LegacyImportUiState.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/legacyimport/LegacyImportUiState.kt):**
   - Desacopla `isAwaitingDocumentResult` (`phase == SelectingFile || isReplacingPackage`) de `isInternalWorkRunning` (`Reading`, `Validating`, `Planning`, `Applying`).
   - Redefine `isBusy = isInternalWorkRunning` y `blocksNavigation = isInternalWorkRunning`.
   - Expone guardas explícitas: `canAcceptDocumentResult` (`isAwaitingDocumentResult || phase == Idle`), `canSelectPackage`, `canRetry`, `canConfirm` (`false` mientras `SelectingFile` / `Reading` / `isPlanStale`).
   - Agrega `wasSelectingFile` a `LegacyImportRestorableMetadata` (`serialVersionUID = 2L`) para recuperación segura tras recreation de proceso sin URI persistido ni auto-importación.
2. **[`LegacyImportViewModel.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/legacyimport/LegacyImportViewModel.kt):**
   - `onSelectPackageClicked()` usa CAS (`compareAndSet`) para marcar `SelectingFile` (o `isReplacingPackage = true` desde `PreviewReady`) y persiste metadata sin bloquear salida.
   - `onPackageSourceSelected(source)` verifica `canAcceptDocumentResult`:
     - `source == null` revierte limpiamente `SelectingFile` -> `Idle` (o mantiene `PreviewReady` al reemplazar) y registra `"Callback cancelado; Fase=..."`.
     - `source != null` acepta el resultado mediante `compareAndSet` con **transición síncrona e inmediata a `Reading` antes de `viewModelScope.launch`**, cerrando ventanas de carrera y rechazando callbacks duplicados (`"Callback duplicado ignorado; Fase=..."`).
   - Agrega `onCancelPendingSelection()` para destrabar `SelectingFile` / `isReplacingPackage` al navegar atrás sin quedarse bloqueado.
   - Registro sanitizado en `AnclaLegacyImport` únicamente con decisión (`aceptado` / `cancelado` / `duplicado ignorado`) y `Fase`, sin URIs ni nombres privados.
3. **[`LegacyImportScreen.kt`](../../app/src/main/java/bo/com/fdx/mindfulnesslocal/feature/legacyimport/LegacyImportScreen.kt):**
   - Protege `openDocumentLauncher.launch(...)` ante fallos de lanzamiento llamando `onPackageSourceSelected(null)`.
   - Mantiene `BackHandler` habilitado para cerrar modales, desarmar `SelectingFile` / `isReplacingPackage` vía `onCancelPendingSelection()`, y bloquear únicamente mientras `state.blocksNavigation` (`Reading`..`Applying`).
   - Vincula controles y confirmación a `state.blocksNavigation`, `state.canSelectPackage` y `state.canConfirm`.

---

## 4. Validación Automatizada Completa Post-Corrección

### 4.1 Cobertura agregada
- **[`TestSafUri.kt`](../../app/src/test/java/android/net/TestSafUri.kt):** implementación JVM pura de `android.net.Uri` para ejercitar `onPackageUriSelected(Uri?)` sin mocks de Android.
- **[`LegacyImportViewModelTest.kt`](../../app/src/test/java/bo/com/fdx/mindfulnesslocal/feature/legacyimport/LegacyImportViewModelTest.kt) (`24/24`):** agrega las 16 pruebas de regresión solicitadas (`selectClickTransitionsToSelectingFile`, `selectingFileAcceptsNonNullDocumentResult`, `fullPickerSequenceStartsAnalysis`, `selectingFileNullResultReturnsToIdle`, `selectingFileCancellationKeepsRoomUntouched`, `duplicateNonNullCallbackStartsAnalysisOnlyOnce`, `secondCallbackDuringReadingIsIgnored`, `secondSelectionDuringApplyingIsIgnored`, `failedReadAllowsReselection`, `processRecreationFromSelectingFileRecoversSafely`, `backFromSelectingFileDoesNotLeavePermanentLock`, `PreviewReadyIsStillReachedWithTheAuthorizedPackageFixture`, `selectingFileDoesNotEnableConfirm`, `ReadingDoesNotAllowNewSelection`, `ApplyingStillBlocksUnsafeNavigation`, `noRoomWritesOccurBeforeExplicitConfirmation`).
- **[`LegacyImportScreenTest.kt`](../../app/src/androidTest/java/bo/com/fdx/mindfulnesslocal/feature/legacyimport/LegacyImportScreenTest.kt) (`11/11`):** agrega cobertura Compose con `LocalActivityResultRegistryOwner` real para lanzamiento de `OpenDocument`, no relanzamiento en `SelectingFile`, progreso con `LiveRegion` -> `PreviewReady` -> controles desbloqueados, cancelación `null` -> `Idle` + navegación `"Volver"`, `BackHandler` no bloqueante vs bloqueo en `Applying`, guardia contra doble callback, recuperación tras `Failed`, botón de confirmación deshabilitado hasta `PreviewReady` y reglas de semántica/altura mínima (`48.dp`).
- **[`LegacyImportRealSafE2ETest.kt`](../../app/src/androidTest/java/bo/com/fdx/mindfulnesslocal/feature/legacyimport/LegacyImportRealSafE2ETest.kt) (`3/3`):** E2E real sobre `MainActivity` + `ActivityResultContracts.OpenDocument` + `DocumentsUI` (`PickActivity`) vía UIAutomator en emulador clon API 36:
  1. Selección real de ZIP sintético válido -> retorno a `MainActivity` -> `Reading -> Validating/Planning -> PreviewReady` -> conteos (`3`) y `0` escrituras en `meditation_sessions` / `legacy_import_batches`.
  2. Cancelación SAF real (`Back`) -> retorno a `Idle`, controles habilitados y reapertura inmediata de `DocumentsUI`.
  3. Selección real de ZIP con checksum alterado -> salida de `SelectingFile` hacia `Failed` recuperable con `0` escrituras en Room.

### 4.2 Matriz ejecutada (XML verificados, `0` fallos, `0` omitidas relevantes)
| Suite / Módulo | Entorno | Resultado XML | Notas clave |
| :--- | :--- | :---: | :--- |
| `:core:model:test` | JVM | `19 / 19` | Contratos de dominio intactos |
| `:core:domain:test` | JVM | `24 / 24` | Casos de uso intactos |
| `:core:backup:test` | JVM | `3 / 3` | Formato D7 v1 intacto |
| `:core:legacyimport:test` | JVM | `15 / 15` | Planificador y validación intactos |
| `:core:testing:test` | JVM | `1 / 1` | Fakes compartidos OK |
| `:core:data:test` (`debug` / `release`) | JVM | `11 / 11` (`x2`) | Incluye `AnclaDataSafetyGuardTest` (Schema `1.json`/`2.json` SHA-256 y cero fallbacks destructivos) |
| `:app:test` (`debug` / `release` / `continuityTest`) | JVM | `77 / 77` (`x3`) | `LegacyImportViewModelTest` `24 / 24` |
| `:core:database:connectedDebugAndroidTest` | AVD clon (`emulator-5584`, API 36) | `10 / 10` | `AnclaDatabaseInstrumentedTest` (`8`) + `AnclaDatabaseMigrationTest` (`2`) |
| `:core:data:connectedDebugAndroidTest` | AVD clon (`emulator-5584`, API 36) | `18 / 18` | `RoomLegacyImportDataSourceTest` (`5`), `RoomRepositoryInstrumentedTest` (`10`), backup/presencia (`3`) |
| `:app:connectedDebugAndroidTest` | AVD clon (`emulator-5584`, API 36) | `83 / 83` | `LegacyImportRealSafE2ETest` (`3`), `LegacyImportFlowE2ETest` (`4`), `LegacyImportScreenTest` (`11`), `ManualSessionScreenTest` (`25`), `BackupRestoreScreenTest` (`3`), resto de pantallas e integración (`37`) |

- **Limpieza de entorno emulado:** clon `.local/d7b-avd-clone/` detenido y eliminado completamente; AVD host intacto (`45 / 45` archivos verificados, `0` diferencias).

---

## 5. Nuevo APK Validado y Auditoría Pre-Reanudación

| Propiedad auditada | Valor verificado |
| :--- | :--- |
| **Artefacto** | `app/build/outputs/apk/debug/app-debug.apk` |
| **Tamaño** | `10,736,196` bytes |
| **Nuevo SHA-256** | `3D4A875328FA519F99B141C69E0F2CCFCC8E89D9C3779C7A0C19425DB0EAE569` (distinto de `32B8D89ED82CA1BC13824CCFC28D3893CD0DBAE66F9C89DBB2692EFF0A62DBE4`) |
| **`applicationId` / versión** | `bo.com.fdx.mindfulnesslocal` / `versionCode = 1` / `versionName = "0.1.0"` |
| **Firma (`apksigner`)** | APK Signature Scheme `v2`, `1` firmante (`C=US, O=Android, CN=Android Debug`), SHA-256 `c32f3b954826ba327ef76ea430c2995506f267c15d6656dc24ccd64ad68917be` (coincide con APK instalado en TECNO) |
| **Permisos declarados** | Únicamente `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` y `bo.com.fdx.mindfulnesslocal.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |
| **Permisos prohibidos ausentes** | Sin `INTERNET`, sin `RECORD_AUDIO`, sin permisos de almacenamiento general (`READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE`) |
| **Integridad Room** | Versión `2` (`ANCLA_DATABASE_VERSION = 2`), `MIGRATION_1_2` registrada, cero llamadas a `fallbackToDestructiveMigration*` |

---

## 6. Parte B — Importación Histórica Real, Idempotencia, Backup D7 Posterior y Restore Aislado (`Estrategia 1`)

### 6.1 Reanudación incremental y estado físico final en `<SECONDARY_ANDROID_DEVICE>`
- **Actualización incremental (`install -r`):** `app-debug.apk` corregido (`SHA-256: 3D4A875328FA519F99B141C69E0F2CCFCC8E89D9C3779C7A0C19425DB0EAE569`) instalado sobre `<SECONDARY_ANDROID_DEVICE>` conservando `firstInstallTime` (`2026-08-02 06:22:46`) y `ceDataInode` (`1115562`).
- **Previsualización y selección SAF real (`ancla-legacy-import-real.zip`, `9,945` bytes, `SHA-256: 9d647a3a4fb72ad0f68c267ca360658c0f7e5a9a686dc72f1cd844bd3bfc869e`):** SAF regresó inmediatamente a `PreviewReady` con `41` filas analizadas (`40` listas, `10` con política `DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT`, `1` técnica histórica personalizada reconocida, `1` fila inválida sin duración, `0` duplicados previos) y `0` escrituras antes de confirmar.
- **Importación transaccional real (`333 ms`):** lote `42ac43ab...` aplicado atómicamente (`40` nuevas, `0` vinculadas, `0` omitidas, `1` rechazada).
- **Idempotencia comprobada:** segunda selección del mismo paquete en SAF devolvió `41 ya existen` con botón de confirmación deshabilitado (`CONFIRM_BUTTON_DISABLED = true`) y `dataRevision = 82` inalterado.
- **Reconciliación en frío y tras reapertura (sola lectura):** `am force-stop` + arranque en frío (`581 ms` medidos), `Historial`: `Todos = 78 sesiones`, `Manuales = 38 sesiones`, `Importadas = 40 sesiones`; muestra `DATE_ONLY` (`29/05/2024`, `15 min`, sin `00:00` ficticio) y `DATE_TIME` verificadas; `Papelera = vacía` (`0`); archivo temporal en `Download/` eliminado.

### 6.2 Respaldo D7 posterior e integridad en `Estrategia 1`
- **Backup D7 automático/verificado post-importación:**
  - Archivo: `Ancla-auto-20261111-160128.zip` (`126,800` bytes, `SHA-256: 85d6f83eaa98538ca447037474acd70e044ac404ef4bedc69be10bdeda35c914`, `exportId: d704efd3-30cf-4460-bc78-53eb59fd28e9`).
  - Integridad interna: `20` entradas en `manifest.json`, `0` fallos de checksum, Data Contract `1.0.0`, Room Schema `2`, `5` copias históricas conservadas (`dataRevision = 82`, `lastBackedUpRevision = 82`).
  - Totales verificados en ZIP: `78` sesiones activas (`38` `MANUAL+DATE_TIME`, `30` `LEGACY_IMPORT+DATE_TIME`, `10` `LEGACY_IMPORT+DATE_ONLY`), `0` en papelera, `530.0` minutos totales, `861` observaciones, `2` evaluaciones D5, `69` elementos de catálogo (`TECHNIQUE: 8` con `1` personalizada), `0` etiquetas.
- **Causa de la espera previa y solución acotada (`Estrategia 1`):**
  - El ciclo previo mediante automatización visual sobre clon completo quedó bloqueado por contención de arranque/System UI ANR y bucle dependiente de `DocumentsUI` + discrepancia de versión `adb` (`37.0.0` vs `37.0.1`) y mDNS auto-connect.
  - Se reemplazó por **`Estrategia 1` acotada** (timeout de arranque `<= 240s`, ejecución en `349.8s` totales, aislamiento con `ANDROID_AVD_HOME`, `ADB_MDNS_AUTO_CONNECT=0` y cero dependencia de `System UI` / `DocumentsUI`), ejecutando [`PortableBackupReader.readValidated`](../../core/backup/src/main/kotlin/bo/com/fdx/mindfulnesslocal/backup/PortableBackupReader.kt), `stageAndReopen`, `replaceAllDataFromValidatedBackup` y reapertura real de [`AnclaDatabase`](../../core/database/src/main/kotlin/bo/com/fdx/mindfulnesslocal/database/AnclaDatabase.kt).
  - **Checks SQLite y paridad canónica exacta post-restore:** `PRAGMA user_version = 2`, `PRAGMA integrity_check = ok`, `PRAGMA foreign_key_check = 0`, `room_master_table = a9d61f387ee5edcab05f9017d1a650a9`, `ZIP_CANONICAL_SHA256 == SQLITE_CANONICAL_SHA256 == 7b03b4a974b4fb6bf266821521a32744fe3607c85e99b450a94f8d05c3110e64` (`PARITY_EXACT_MATCH = true` en todas las tablas).
  - **Limpieza post-validación:** clon `.local/d7b-avd-clone/` detenido y eliminado (`CLONE_EXISTS_AFTER = false`); AVD host intacto (`45 / 45` archivos, `0` diferencias).

- **Veredicto Final Frente A:** **`APROBADO`** (`0` defectos P0 de datos, listo para evolución UX controlada manteniendo Room Schema v`2`).

---

## 7. Reconciliación Canónica de Continuidad (Sección 31 — 20 Criterios Exhaustivos)

La siguiente tabla consolida la auditoría oficial y reconciliación de los 20 puntos de evidencia post-despliegue e importación histórica contra los artefactos canónicos (`.local/deployment-real/`, `evidence/frente_a_estrategia1.txt` y Room Schema v2):

| # | Criterio de Continuidad | Valor Esperado / Canónico | Evidencia Verificada en Staging | Estado |
|---|------------------------|---------------------------|---------------------------------|:------:|
| 1 | **ApplicationId** | `bo.com.fdx.mindfulnesslocal` | Validado en `AndroidManifest.xml` y `build.gradle.kts` | **VERIFICADO** |
| 2 | **Room Schema** | Versión `2` | `PRAGMA user_version = 2` verificado en base y schemas | **VERIFICADO** |
| 3 | **Data Contract** | Versión `1.0.0` | `exportVersion: 1.0.0` en manifiesto de backup D7 | **VERIFICADO** |
| 4 | **Sesiones Manuales Previas** | 38 activas | 38 sesiones MANUAL preservadas íntegras con sus timestamps | **VERIFICADO** |
| 5 | **Sesiones Históricas Añadidas** | 40 aplicables | 40 sesiones `LEGACY_IMPORT` insertadas (total 78 activas) | **VERIFICADO** |
| 6 | **Sesiones en Papelera** | 0 eliminadas | `deletedAt IS NULL` en las 78 sesiones (0 en papelera) | **VERIFICADO** |
| 7 | **Resolución de Medianoches** | 10 ambiguas -> DATE_ONLY | 10 sesiones con `timePrecision = DATE_ONLY` y `startedAt = null` | **VERIFICADO** |
| 8 | **Sesiones con Hora Exacta** | 30 históricas -> DATE_TIME | 30 sesiones `LEGACY_IMPORT` con `DATE_TIME` (68 total en BD) | **VERIFICADO** |
| 9 | **Fila Histórica Inválida** | 1 rechazada por seguridad | 1 fila sin duración rechazada sin abortar el lote | **VERIFICADO** |
| 10 | **Observaciones en Base** | 861 observaciones | 703 manuales previas + 158 históricas importadas = 861 | **VERIFICADO** |
| 11 | **Evaluaciones D5 Previas** | 2 evaluaciones (Antes/Después) | IDs de sesión y puntuaciones conservadas exactamente | **VERIFICADO** |
| 12 | **Elementos de Catálogo** | 69 ítems | 68 sistema + 1 técnica histórica creada (`user.technique.*`) | **VERIFICADO** |
| 13 | **Minutos Acumulados** | 530.0 minutos | 205.0 min manuales + 325.0 min históricos = 530.0 min | **VERIFICADO** |
| 14 | **Idempotencia Comprobada** | 0 duplicados en 2do intento | Segundo selector SAF reportó 41 existentes y deshabilitó guardado | **VERIFICADO** |
| 15 | **Atomicidad de Lote** | Transacción en lote único | Ejecución atómica completada en 333 ms en almacenamiento local | **VERIFICADO** |
| 16 | **Backup Posterior Generado** | `Ancla-auto-20261111-160128.zip` | Ubicado en `.local/deployment-real/post-import/backup/` | **VERIFICADO** |
| 17 | **Tamaño de Backup Posterior** | 126,800 bytes | Tamaño exacto en bytes verificado en disco | **VERIFICADO** |
| 18 | **SHA-256 Backup Posterior** | `85d6f83eaa98538ca447037474acd70e044ac404ef4bedc69be10bdeda35c914` | Checksum SHA-256 binario verificado al 100% | **VERIFICADO** |
| 19 | **Integridad de Manifiesto** | 20/20 entradas válidas | `manifest.json` contiene checksums válidos para los 20 archivos | **VERIFICADO** |
| 20 | **Restauración en Aislamiento** | Hash canónico idéntico en staging | PRAGMA check `ok`, hash canónico `7b03b4a9...e64` idéntico | **VERIFICADO** |

### 7.1 Cierre Formal del Restore en Staging (Sección 17)
- **Veredicto:** `APROBADO`
- **Diagnóstico Técnico:** El bloqueo previo en la prueba de restauración por UI estuvo causado por contención de recursos en `DocumentsUI` y System UI ANR en el entorno gráfico emulado, no por defectos ni corrupción en el archivo de respaldo.
- **Evidencia Concluyente:** La verificación aislada mediante `RoomPortableBackupDataSource` (`StagingRealBackupCheckTest` en 349.8s) acreditó:
  1. `PRAGMA integrity_check = ok`, `PRAGMA foreign_key_check = 0`, `PRAGMA user_version = 2`.
  2. Paridad exacta entre el ZIP y la base SQLite restaurada (`ZIP_CANONICAL_SHA256 == SQLITE_CANONICAL_SHA256 == 7b03b4a974b4fb6bf266821521a32744fe3607c85e99b450a94f8d05c3110e64`).
  3. Integridad total del AVD host maestro (`45/45` archivos idénticos, 0 diferencias).
  4. Cero mutaciones ni acceso sobre el hardware físico real (`<SECONDARY_ANDROID_DEVICE>` protegido).

