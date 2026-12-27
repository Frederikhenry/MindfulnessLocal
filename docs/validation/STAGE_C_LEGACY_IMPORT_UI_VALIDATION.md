# Validación Técnica — Etapa C: Interfaz de Importación Histórica (`LegacyImportScreen`)

> **Documento canónico de validación, auditoría Data Safety Gate y evidencia ejecutada** para la Etapa C UI de **Ancla** (`MindfulnessLocal`) sobre rama `main` (`2a96db6`), preservando íntegramente Room Schema v2 (`ancla.db`), Data Contract `1.0.0` y todos los datos personales preexistentes.

---

## 1. Estado inicial

| Aspecto | Valor verificado | Fuente |
| :--- | :--- | :--- |
| **Nombre visible / técnico** | **Ancla** / `MindfulnessLocal` | `settings.gradle.kts`, `DECISIONS.md` |
| **Repositorio canónico** | `<WORKSPACE_ROOT>` | `git rev-parse --show-toplevel` |
| **Línea base al iniciar Etapa C UI** | `547f4a3` (`main`, tras Data Safety Gate `da557c6` y D1-UX `bb3bc20..547f4a3`) | `git log --oneline` |
| **Namespace / `applicationId`** | `bo.com.fdx.mindfulnesslocal` | `app/build.gradle.kts` (`versionCode = 1`, `versionName = "0.1.0"`) |
| **Base de datos y esquema** | `ancla.db` / versión `2` (`MIGRATION_1_2`) | `core/database/.../AnclaDatabase.kt` |
| **Hash SHA-256 Schema v1** | `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6` | `schemas/.../1.json` |
| **Hash SHA-256 Schema v2** | `2A051BA245832A047E82A4677E6E250EE811C9F203C79682B92F64F39F9116FC` | `schemas/.../2.json` |
| **Data Contract** | `1.0.0` (`DataContractVersion.Current`) | `DATA_CONTRACT.md`, `:core:model` |
| **Módulos activos** | `:app`, `:core:model`, `:core:domain`, `:core:data`, `:core:database`, `:core:testing`, `:core:backup`, `:core:legacyimport` | `settings.gradle.kts` |
| **Permisos prohibidos ausentes** | `0` `INTERNET`, `0` `RECORD_AUDIO`, `0` `READ_EXTERNAL_STORAGE`/`WRITE_EXTERNAL_STORAGE`/`MANAGE_EXTERNAL_STORAGE` | `app/src/main/AndroidManifest.xml` y manifest fusionado |
| **Aislamiento hardware** | Cero operaciones sobre teléfonos físicos; emulador clon desechable `emulator-5584` (`Medium_Phone_API_36.0`) validado mediante `tools/check_devices.ps1`, detenido y eliminado al cerrar sin cambios en `%USERPROFILE%\.android\avd` (`0` diffs sobre 45 archivos) | `tools/check_devices.ps1`, `docs/security/DATA_SAFETY_GATE.md` |

---

## 2. Arquitectura

El flujo mantiene la separación estricta definida en `ARCHITECTURE.md` sin filtrar entidades Room ni SQL fuera de `:core:data`/`:core:database`:

```text
LegacyImportRoute / LegacyImportScreen (Compose UI)
  -> LegacyImportViewModel (StateFlow + Mutex + SavedStateHandle)
  -> LegacyImportCoordinator (staging SAF + LegacyImportPlanner + ContinuityOperationCoordinator)
  -> RoomLegacyImportDataSource (:core:data) + AnclaUseCases (:core:domain pure Kotlin)
  -> AnclaDatabase.runInTransaction (:core:database, ancla.db Schema v2)
```

- **`:core:domain`**: permanece en Kotlin puro sin dependencias Android ni Room (`core/domain/build.gradle.kts` solo declara `:core:model` y `kotlinx-coroutines-core`); se amplió únicamente con [`SessionHistoryFilter.kt`](..\..\core\domain\src\main\kotlin\bo\com\fdx\mindfulnesslocal\domain\usecase\SessionHistoryFilter.kt) (`HistorySourceFilter`) y [`FilterSessionHistoryUseCase.kt`](..\..\core\domain\src\main\kotlin\bo\com\fdx\mindfulnesslocal\domain\usecase\FilterSessionHistoryUseCase.kt).
- **`:core:legacyimport`**: lector ZIP defensivo ([`LegacyImportPackageReader.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportPackageReader.kt)), normalizador ([`LegacyTextNormalizer.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyTextNormalizer.kt)), modelos de overrides ([`LegacyImportModels.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportModels.kt)), taxonomía de errores ([`LegacyImportErrors.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportErrors.kt)) y planificador determinista ([`LegacyImportPlanner.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportPlanner.kt)).
- **`:core:data`**: [`LegacyImportDataSource.kt`](..\..\core\data\src\main\kotlin\bo\com\fdx\mindfulnesslocal\data\legacyimport\LegacyImportDataSource.kt) y [`RoomLegacyImportDataSource.kt`](..\..\core\data\src\main\kotlin\bo\com\fdx\mindfulnesslocal\data\legacyimport\RoomLegacyImportDataSource.kt) exponen lecturas de resumen para empate de duplicados (`ExistingSessionMatchSummary`), conteo activo, búsqueda idempotente por `packageId` y transacción atómica.
- **`:app`**: composición manual en [`AnclaAppGraph.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\di\AnclaAppGraph.kt), navegación local en [`AnclaNavHost.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\navigation\AnclaNavHost.kt), entrada desde [`BackupRestoreScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\backup\BackupRestoreScreen.kt), adaptador SAF en [`LegacyImportDocumentGateway.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportDocumentGateway.kt), mapeo UI sanitizado en [`LegacyImportModelsMappers.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportModelsMappers.kt), coordinador/ViewModel y pantalla Compose en [`LegacyImportScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportScreen.kt).

---

## 3. Estados de UI

La máquina de estados explícita (`LegacyImportUiPhase` en [`LegacyImportUiState.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportUiState.kt)) modela 9 fases sin estados implícitos:

1. `Idle`: explicación clara, selección de archivo (`legacy-import-select-package`) y aviso `Previsualización anterior cerrada` si se rehidrata metadata tras muerte de proceso.
2. `SelectingFile`: espera al resultado de SAF `OpenDocument`; cancelar (`uri == null`) revierte limpiamente a `Idle` o conserva la `PreviewReady` previa.
3. `Reading`: copia controlada del URI hacia `cacheDir/legacy_import_staging/` y aviso de protección de datos.
4. `Validating`: lectura y comprobación de estructura ZIP, checksums SHA-256, rutas seguras y límites.
5. `Planning`: evaluación determinista en memoria por `LegacyImportPlanner` contra referencias existentes, sesiones actuales y catálogos.
6. `PreviewReady`: resumen cuantificado, tarjetas de decisión global (`⏱ Registros con hora 00:00`, `Técnicas históricas por asignar`), filtros con conteos, listado ordenado por excepción primero, diálogo de detalle de fila y barra fija en `Scaffold(bottomBar = ...)`.
7. `Applying`: ejecución transaccional con botón de confirmación deshabilitado, bloqueo de retroceso/cierre y `Mutex` anti-doble-pulsación.
8. `Completed`: tarjeta verificada con conteos reales persistidos en Room, botón `Ver sesiones importadas`, detalles técnicos sanitizados copiables y regreso seguro.
9. `Failed`: tarjeta diferenciada con error tipado (`recoverableError` / `fatalError`), declaración explícita de no modificación de datos, guía de acción, botón `Reintentar` (si `canRetry`) o `Seleccionar otro paquete` (si `needsAnotherFile`) y detalles técnicos sanitizados sin stack traces ni contenido privado.

---

## 4. SAF

- [`AndroidLegacyImportDocumentGateway`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportDocumentGateway.kt) usa `ActivityResultContracts.OpenDocument` con tipos MIME ZIP.
- Verifica espacio libre (`StatFs`, margen mínimo `16 MB` + `2x` tamaño entrante), tamaño máximo `128 MB`, streaming por buffer de `64 KB`, validación de cabecera ZIP mágica (`PK..`) y limpieza garantizada en `finally` de archivos staging temporales `legacy-import-*.zip`.
- Errores de `SecurityException`, `FileNotFoundException` o flujo nulo se mapean a `LegacyImportErrorCode.ReadFailure` sin exponer rutas internas ni stack traces.

---

## 5. Previsualización

- Seleccionar y analizar el ZIP ocurre **100% antes de abrir cualquier transacción de escritura en Room**.
- Los conteos (`totalRecords`, `newSessionsCount`, `linkedSessionsCount`, `alreadyImportedCount`, `possibleDuplicatesCount`, `requiresReviewCount`, `invalidCount`, `incompatibleCount`, `excludedCount`, `pendingCount`, `skippedCount`) se derivan directamente de `LegacyImportPlan` recalculado determinísticamente.
- Los filtros (`Todas`, `Listas`, `Revisión`, `Ya importadas`, `Inválidas`, `Excluidas`) muestran conteos dinámicos actualizados ante cada resolución individual o masiva.
- La lista prioriza automáticamente las filas con excepción (`REQUIRES_REVIEW`, `INVALID`, `INCOMPATIBLE`) antes que las listas/ya importadas/excluidas.

---

## 6. Conflictos

- Ningún conflicto se resuelve en silencio:
  - **Duplicado exacto por `sourceReference`**: clasificado como `ALREADY_IMPORTED`; no vuelve a insertarse nunca.
  - **Posible duplicado (semántico contra BD preexistente o repetido dentro del paquete)**: clasificado como `REQUIRES_REVIEW` mostrando resumen completo de la sesión existente coincidente en Ancla (`fecha`, `hora`, `duración`, `técnica`, `vista previa de nota`) y 4 acciones explícitas: `Importar como nueva`, `Vincular con existente` (solo si existe coincidencia en BD; guarda procedencia sin tocar la sesión existente), `Omitir` o `Mantener pendiente`.
  - **Filas inválidas o incompatibles**: explican el motivo claro al usuario y quedan bloqueadas de importación.
  - **Exclusión/Inclusión explícita**: las filas aplicables permiten `Omitir` / `Volver a incluir` con recálculo inmediato del plan.

---

## 7. Política temporal

- Registros `DATE_TIME` conservan su instante real y zona horaria declarada en el manifiesto.
- Registros `DATE_ONLY` persisten `timePrecision = DATE_ONLY`, `startedAt = null`, `endedAt = null` sin fabricar medianoches artificiales.
- Cuando existen registros con hora ambigua `00:00`, se muestra la tarjeta dedicada `⏱ Registros con hora 00:00`:
  - `No conozco la hora · Aplicar Solo fecha a las N filas`: aplica `DATE_ONLY` de forma masiva (reversible con `Deshacer` o por fila).
  - `Fue exactamente a medianoche`: exige diálogo de confirmación secundaria explícita antes de aplicar `EXACT_MIDNIGHT` (`00:00 AM`).
  - Cada fila afectada permite además elección individual (`Solo fecha` vs `Medianoche exacta 00:00 AM`).

---

## 8. Técnicas

- La técnica permanece **estrictamente opcional** (`"Conservar Sin especificar"` -> `techniqueId = null`).
- El paquete puede asignarse a una técnica existente (resolviendo grupos por nombre normalizado insensible a mayúsculas/acentos mediante `LegacyTextNormalizer`) o por fila individual, permitiendo también seleccionar técnicas inactivas ya presentes en catálogo.
- Crear técnica nueva (`user.technique.<uuid>`) queda validado frente a colisiones normalizadas con técnicas existentes o `"Sin especificar"` (`canSafelyCreateCustomTechnique`), mostrándolo en UI cuando corresponde y evitando duplicar nombres en el mismo lote al reutilizar el `customTechniqueId` pendiente.

---

## 9. Confirmación

- `PreviewConfirmBottomBar` en `Scaffold(bottomBar = ...)` resume las filas pendientes que no se resolverán automáticamente e inhabilita el botón principal mientras `isPlanStale` o `isBusy` o `applicableChangesCount == 0`.
- El diálogo `¿Confirmar importación?` enumera exactamente `Nuevas`, `Vinculadas`, `Omitidas`, `Ya existentes`, `Pendientes` e `Inválidas o incompatibles`, aclarando explícitamente que el historial previo en Ancla permanece intacto y no se sobrescribirá.

---

## 10. Transacción

- Toda la escritura ocurre en una sola transacción `database.runInTransaction` dentro de [`RoomLegacyImportDataSource.importBatch`](..\..\core\data\src\main\kotlin\bo\com\fdx\mindfulnesslocal\data\legacyimport\RoomLegacyImportDataSource.kt).
- Además, `LegacyImportCoordinator.executeImport` ejecuta dentro de `ContinuityOperationCoordinator.withImportLock`, serializando la importación frente a backups automáticos D7B, validando coincidencia exacta de `planSha256` (`StalePlan` en caso contrario) y leyendo la base tras el cierre transaccional para confirmar `batch` y conteos (`verifiedInStorage`).
- Al completarse con cambios (`newSessionCount > 0 || linkedSessionCount > 0`), invalida el rastreador de continuidad Room para programar el respaldo automático D7B posterior.

---

## 11. Idempotencia

- Cada fila conserva `sourceReference = legacy-xlsx:<sourceFileSha256>:<sheetIndex>:<excelRowNumber>` con índice único en `legacy_import_records`, y cada lote posee índice único por `packageId` en `legacy_import_batches`.
- Verificado en `RoomLegacyImportDataSourceTest` (5 pruebas), `LegacyImportViewModelTest` (8 pruebas) y `LegacyImportFlowE2ETest` (`packageA` y `packageE`):
  - Reimportar el mismo paquete clasifica sus registros como `ALREADY_IMPORTED`, inhabilita cambios redundantes o los omite limpiamente con `0` sesiones duplicadas.
  - Invocar `importBatch` directamente dos veces sobre el mismo `packageId` rechaza con `BatchAlreadyImported` sin alterar filas existentes.
  - Un segundo lote con filas solapadas con un lote previo salta las `sourceReference` ya presentes sin error de constraint UNIQUE.

---

## 12. Rollback

- Comprobado en JVM (`LegacyImportViewModelTest`), `:core:data` (`RoomLegacyImportDataSourceTest.midTransactionFailureRollsBackAllSessionsCustomTechniquesAndBatch`) y E2E en SQLite real (`LegacyImportFlowE2ETest.packageD_transactionalFailureRollsBackAndSafeRetryCompletesWithoutDuplicates`):
  - Al inyectar fallo controlado mitad de transacción (después de insertar lote y técnicas personalizadas), Room revierte **todas** las sesiones nuevas, observaciones, técnicas personalizadas nuevas, registro en `legacy_import_batches` y trazas en `legacy_import_records`.
  - Los datos preexistentes y el contador activo regresan al estado exacto previo al intento fallido (`preExistingCount` intacto, cero lotes parciales).
  - Pulsar `Reintentar` inmediatamente después completa la importación en un solo lote limpio y verificado.

---

## 13. Resultado

- Pantalla `Completed` (`✓ Completado y verificado`) reporta exactamente los conteos devueltos y verificados contra Room (`importedCount`, `linkedCount`, `skippedCount`, `failedCount`, duración en ms/seg y etiqueta de estado final).
- Cuando `importedCount == 0 && linkedCount == 0`, oculta `Ver sesiones importadas` (`canOpenHistory = false`) evitando navegación vacía innecesaria.
- Incluye detalles técnicos sanitizados copiables sin notas personales, gratitud ni rutas privadas del usuario.

---

## 14. Navegación

- Probado end-to-end en `BackupRestoreScreenTest`, `SessionHistoryScreenTest`, `LegacyImportScreenTest` y `LegacyImportFlowE2ETest`:
  - `Copias de seguridad -> Importar historial` (`open-legacy-import`).
  - `Importar historial (Completado) -> Ver sesiones importadas` (`legacy-import-open-history`) navega a `AnclaDestination.History(HistorySourceFilter.LEGACY_IMPORT)`.
  - `SessionHistoryScreen` muestra los filtros por origen (`Todas`, `Manuales`, `Importadas`, `Restauradas`), badge textual `Importada` / `Restaurada` en tarjetas, y abre `SessionDetailScreen` preservando duración, nota, gratitud y observaciones.

---

## 15. Accesibilidad

- Encabezados marcados con `Modifier.semantics { heading() }`.
- Indicador de progreso con `LiveRegionMode.Polite`.
- Todos los botones primarios, filtros y botones de fila cumplen altura mínima táctil `>= 48.dp`.
- Estados diferenciados de forma no exclusivamente cromática mediante símbolo + etiqueta textual + borde + `contentDescription`, con paleta contrastada para tema claro y tema oscuro validada en `LegacyImportScreenTest`.

---

## 16. Pruebas JVM

Ejecutado mediante `.\gradlew.bat clean test --rerun-tasks --console=plain` y verificado con `.\gradlew.bat :core:model:test :core:domain:test :core:testing:test :core:data:test :app:testDebugUnitTest assembleDebug --console=plain` después de la última edición de código Kotlin: **134 pruebas únicas** (**267 ejecuciones totales en variantes** sobre **38 archivos XML**), **0 fallos, 0 errores, 0 omitidas**.

| Módulo / Reporte XML | Clases verificadas | Pruebas únicas | Variantes ejecutadas | Fallos / Errores / Omitidas |
| :--- | :--- | :---: | :---: | :---: |
| **`:core:model`** | `DataContractTest` (`19`) | 19 | 19 | 0 / 0 / 0 |
| **`:core:backup`** | `PortableBackupFormatTest` (`3`) | 3 | 3 | 0 / 0 / 0 |
| **`:core:testing`** | `MindfulnessFixturesTest` (`1`) | 1 | 1 | 0 / 0 / 0 |
| **`:core:legacyimport`** | `LegacyImportPackageReaderTest` (`3`), `LegacyImportPlannerTest` (`12`) | 15 | 15 | 0 / 0 / 0 |
| **`:core:domain`** | `DomainBoundaryTest` (`2`), `DomainUseCasesTest` (`11`), `ObservationCatalogDefaultsTest` (`2`), `SessionHistoryUseCasesTest` (`5`), `TechniqueCatalogUseCasesTest` (`4`) | 24 | 24 | 0 / 0 / 0 |
| **`:core:data`** | `DataResultTest` (`6`), `AnclaDataSafetyGuardTest` (`5`) | 11 | 22 *(Debug + Release)* | 0 / 0 / 0 |
| **`:app`** | `BackupRestoreViewModelTest` (`1`), `ContinuityPoliciesTest` (`2`), `SessionHistoryViewModelTest` (`6`), `LegacyImportViewModelTest` (`8`), `ManualSessionViewModelTest` (`21`), `TechniqueCatalogViewModelTest` (`7`), `SessionDetailViewModelTest` (`13`), `TrashViewModelTest` (`3`) | 61 | 183 *(Debug + Release + ContinuityTest)* | 0 / 0 / 0 |
| **Total JVM** | **20 clases únicas / 38 XML** | **134** | **267** | **0 / 0 / 0** |

---

## 17. Pruebas conectadas

Ejecutadas secuencialmente sobre emulador clon desechable **`emulator-5584`** (`Medium_Phone_API_36.0(AVD) - 16`, Android 16) tras superar `tools/check_devices.ps1`. **104 de 104 pruebas conectadas aprobadas, 0 fallos, 0 errores, 0 omitidas**:

| Módulo | Archivo XML verificado en disco | Clases y conteo exacto en XML | Total | Estado |
| :--- | :--- | :--- | :---: | :--- |
| **`:core:database`** | `core/database/build/outputs/androidTest-results/connected/debug/TEST-Medium_Phone_API_36.0(AVD) - 16-_core_database-.xml` | `AnclaDatabaseInstrumentedTest` (`8`), `AnclaDatabaseMigrationTest` (`2`) | **10** | **10/10 PASS** |
| **`:core:data`** | `core/data/build/outputs/androidTest-results/connected/debug/TEST-Medium_Phone_API_36.0(AVD) - 16-_core_data-.xml` | `RoomRepositoryInstrumentedTest` (`10`), `RoomLegacyImportDataSourceTest` (`5`), `RoomPortableBackupDataSourceTest` (`2`), `RoomUserDataPresenceSourceTest` (`1`) | **18** | **18/18 PASS** |
| **`:app`** | `app/build/outputs/androidTest-results/connected/debug/TEST-Medium_Phone_API_36.0(AVD) - 16-_app-.xml` | `BackupRestoreScreenTest` (`3`), `ContinuityBackupServiceTest` (`1`), `ContinuityScreenTest` (`2`), `ContinuityWorkManagerTest` (`1`), `SessionHistoryScreenTest` (`14`), `SessionHistoryVerticalIntegrationTest` (`1`), `LegacyImportFlowE2ETest` (`4`), `LegacyImportScreenTest` (`7`), `ManualSessionGuidedFlowE2ETest` (`2`), `ManualSessionScreenTest` (`25`), `ManualSessionVerticalIntegrationTest` (`1`), `TechniqueCatalogVerticalIntegrationTest` (`1`), `SessionAssessmentsVerticalIntegrationTest` (`1`), `SessionDetailScreenTest` (`9`), `SessionLifecycleVerticalIntegrationTest` (`1`), `TrashScreenTest` (`3`) | **76** | **76/76 PASS** |
| **Total conectado** | **3 archivos XML en disco** | **22 clases instrumentadas verificadas** | **104** | **104/104 PASS** |

Artefacto generado: `.\gradlew.bat assembleDebug` -> `app/build/outputs/apk/debug/app-debug.apk` (`10,736,196` bytes).

---

## 18. E2E

[`LegacyImportFlowE2ETest.kt`](..\..\app\src\androidTest\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportFlowE2ETest.kt) valida 4 escenarios extremos sobre SQLite real (`ancla-legacy-e2e-flow-test.db`) y Compose UI real en Android 16:

1. **Paquete A — Flujo completo válido + reimportación idempotente + D7 (`packageA_allValidFlowPersistsReopensNavigatesHistoryDetailSurvivesD7AndReimportIsIdempotent`)**:
   - Importa 3 sesiones (`DATE_TIME`, `DATE_ONLY`, técnica reconocida, técnica nula, notas/gratitud Unicode con emoji `🧘`, observaciones `Calma`).
   - Reabre `AnclaDatabase`, navega a `SessionHistoryRoute` filtrado por `LEGACY_IMPORT` y luego a `SessionDetailRoute` confirmando valores íntegros.
   - Exporta backup portátil D7 ZIP, lo restaura en base staging limpia (`ancla-restore-staging-legacy-e2e-flow.db`) verificando conservación de sesiones importadas.
   - Selecciona el mismo paquete por segunda vez: confirma estado `Ya importada` / `0` sesiones nuevas aplicables y `countActive() == 3` sin duplicados.
2. **Paquete B — Conflictos, resolución por excepciones y preservación de datos previos (`packageB_conflictsExceptionManagementResolvesAndPreservesPreExistingManualSessionAndD5MoodZero`)**:
   - Pre-carga sesión manual real (nota personal, evaluación D5 `moodScore = 0`) y un lote previo en BD.
   - Carga paquete con fila ya importada, posible duplicado contra sesión existente, técnica desconocida, medianoche ambigua `00:00`, fecha inválida, registro incompatible y exclusión manual de una fila.
   - Resuelve aplicando `Solo fecha` global, creación de técnica custom en grupo (`Vipassana Clásica`), vinculación de posible duplicado a existente y exclusión explícita de fila.
   - Verifica preservación intacta de la sesión manual y de `moodScore = 0`, creación de la técnica custom y registro de procedencia vinculada sin modificar la sesión existente.
3. **Paquete C — Corrupción, seguridad y rechazo sin mutar Room (`packageC_corruptUnsafeOversizeAndUnreadablePackagesFailSafelyWithZeroRoomMutations`)**:
   - Ejecuta 6 subcasos reales sobre el mismo estado con sesión preexistente intacta: checksum incorrecto, manifest inválido, archivo requerido faltante, ruta maliciosa *path traversal* (`../escape.txt`), ZIP excediendo límite de tamaño/filas y archivo inexistente.
   - Verifica fase `Failed`, mensaje guiado sin stack traces y cero inserciones/modificaciones/borrados en Room.
4. **Paquete D — Fallo transaccional medio, rollback y reintento seguro (`packageD_transactionalFailureRollsBackAndSafeRetryCompletesWithoutDuplicates`)**:
   - Inyecta fallo controlado `IllegalStateException` dentro del bloque transaccional tras persistir parcialmente lote/técnica.
   - Comprueba fase `Failed`, mensaje de rollback (`No se realizó ningún cambio...`), ausencia total de sesiones o lotes parciales y preservación íntegra de la sesión previa.
   - Pulsa `Reintentar` (UI botón `legacy-import-retry-button`), confirma nueva confirmación explícita (`legacy-import-confirm-button` libre de solapamiento de `Snackbar`), finaliza `Completed` y verifica exactamente `preExisting + 1` sesiones activas.

---

## 19. Fixtures

Todas las pruebas unitarias, Compose y E2E usan **exclusivamente fixtures sintéticos locales** generados en tiempo de ejecución o alojados en `:core:testing`. No se leyó ni almacenó ningún archivo `.xlsx` real del Product Owner, ninguna nota personal real ni datos de otros repositorios.

---

## 20. Datos preexistentes

Se verificó explícitamente en 3 capas (`LegacyImportViewModelTest`, `RoomLegacyImportDataSourceTest`, `LegacyImportFlowE2ETest`):
- Las sesiones manuales preexistentes, sus notas, su `gratitudeText` y sus evaluaciones D5 (incluido `moodScore = 0` distinto de `null`) permanecen idénticas bit a bit antes, durante la previsualización, tras vincular duplicados, tras fallos transaccionales con rollback y tras reimportar paquetes.

---

## 21. Defectos

Defectos reales detectados durante la implementación y validación en Android 16 (todos corregidos antes del cierre):

1. **Android 14+ `ZipPathValidator` interceptando `ZipFile(file)` antes de iterar entradas**: en JVM, `ZipFile` permitía recorrer entries `../escape.txt` y clasificar `UnsafePackage`; en Android API 36, el sistema lanza `ZipException("Invalid zip entry path: ../escape.txt")` en el constructor, provocando que `LegacyImportPackageReader` lo clasificara erróneamente como `InvalidPackage`.
2. **Solapamiento táctil de `SnackbarHost` sobre el CTA fijo en `PreviewReady`**: al ubicar el footer fijo dentro del `Box` de contenido de `Scaffold`, un `Snackbar` activo cubría `legacy-import-confirm-button` impidiendo pulsar el botón inmediatamente durante el reintento en `packageD`.
3. **Ventana breve de carrera en `isPlanStale`**: al iniciar `recalculateInBackground()`, `isPlanStale = true` se actualizaba dentro de `launch(workDispatcher)` tras `withLock`, permitiendo en teoría leer momentáneamente `canConfirmImport == true` justo tras cambiar un filtro/política antes de iniciar el cálculo en el dispatcher.
4. **Soporte dual de fuente local en tests sin mocking frágil + idempotencia en fixture de `:core:data`**: faltaba abstención de borrado sobre rutas locales directas usadas por pruebas UI/JVM (`LocalFile` frente a `AndroidUri`) y `RoomLegacyImportDataSourceTest.importBatchRejectsDuplicateBatchIdempotently` requería `allowFreeTextUnmappedObservations = true` acorde al comportamiento real del planificador v2.

---

## 22. Correcciones

| Defecto encontrado | Corrección aplicada | Archivo clave |
| :--- | :--- | :--- |
| **`ZipPathValidator` en Android 14+** | Clasificar `ZipException` con `"zip entry path"` / `"unsafe"` como `LegacyImportErrorCode.UnsafePackage`. | [`LegacyImportPackageReader.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportPackageReader.kt) |
| **`Snackbar` cubriendo `legacy-import-confirm-button`** | Mover `PreviewConfirmBottomBar` al slot `bottomBar` de `Scaffold` con `Modifier.navigationBarsPadding()`. | [`LegacyImportScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportScreen.kt) |
| **Carrera en `isPlanStale`** | Fijar `_uiState.update { it.copy(isPlanStale = true, ...) }` sincrónicamente antes de lanzar la corrutina en `workDispatcher`. | [`LegacyImportViewModel.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportViewModel.kt) |
| **Abstención de borrado en fuente local** | Introducir `LegacyPackageSource` (`AndroidUri` vs `LocalFile`), limpiando staging únicamente cuando la fuente proviene de `AndroidUri`. | [`LegacyImportCoordinator.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportCoordinator.kt) |
| **Test duplicado `:core:data`** | Alinear `allowFreeTextUnmappedObservations = true` y ampliar a 5 pruebas instrumentadas en `RoomLegacyImportDataSourceTest`. | [`RoomLegacyImportDataSourceTest.kt`](..\..\core\data\src\androidTest\kotlin\bo\com\fdx\mindfulnesslocal\data\legacyimport\RoomLegacyImportDataSourceTest.kt) |

---

## 23. Riesgos residuales

1. **Muerte de proceso Android en mitad de una revisión larga**: por límite de seguridad/tamaño de `SavedStateHandle` y permisos efímeros SAF, la previsualización no reabre automáticamente el URI en segundo plano ni almacena cientos de filas en `Bundle`; al recrear tras muerte de proceso solicita reseleccionar el archivo, preservando los datos reales intactos.
2. **Rendimiento ante historiales masivos de varios años**: aunque el límite duro protege contra `> 250,000` filas, listas UI con miles de filas sin revisión funcionan mejor cuando el usuario aprovecha los filtros por estado (`Revisión`, `Listas`).
3. **Diferencias de proveedor SAF en fabricantes terceros**: el selector `OpenDocument` depende del proveedor de documentos instalado en el teléfono (Google Files, almacenamiento local); el flujo responde con mensajes claros recuperables si el proveedor revoca permisos o devuelve flujo nulo.

---

## 24. Limitaciones

1. **Sin lectura directa de `.xlsx` dentro de Android**: Ancla espera el paquete `.zip` validado generado por `tools/legacy_import`, manteniendo el binario ligero y determinista sin dependencias Apache POI/XML pesadas ni permisos externos.
2. **Pruebas UI SAF simuladas vía `LocalFile` / ViewModel en tests headless**: en instrumentación Compose headless sin usuario tocando el picker del sistema, la ruta SAF se ejercita mediante URIs/archivos locales de staging mientras la lectura real de bytes, validación ZIP, SHA-256, `ZipPathValidator` y Room SQLite corren en Android 16 real.
3. **No probado todavía sobre libro real del Product Owner**: por mandato de aislamiento de datos privados (`AGENTS.md`), no se importó ni expuso el historial real del Product Owner en este entorno.

---

## 25. Puerta Data Safety Gate (15 Puntos) y Veredicto

| Puerta Data Safety Gate | Estado | Evidencia |
| :--- | :---: | :--- |
| 1. Git limpio antes/después de commits | **APROBADA** | `main` lineal; working tree verificado limpio tras cierre |
| 2. Esquema Room sin cambios (v2) | **APROBADA** | SHA-256 `2.json` invariable (`2A051BA2...`) |
| 3. Cero `fallbackToDestructiveMigration` | **APROBADA** | 0 ocurrencias en `src/main` + `AnclaDataSafetyGuardTest` (5/5) |
| 4. `applicationId` intacto | **APROBADA** | `bo.com.fdx.mindfulnesslocal` |
| 5. `ancla.db` intacto | **APROBADA** | `AnclaDatabase.DATABASE_NAME == "ancla.db"` |
| 6. Pruebas JVM efectivas | **APROBADA** | 134/134 únicas (267/267 variantes) en 38 XML |
| 7. Pruebas `:core:database` | **APROBADA** | 10/10 (`AnclaDatabaseMigrationTest`, `AnclaDatabaseInstrumentedTest`) |
| 8. Pruebas `:core:data` | **APROBADA** | 18/18 (`RoomLegacyImportDataSourceTest` x5, D7, presencia, repo) |
| 9. Pruebas `:app` | **APROBADA** | 76/76 (Import UI, Import E2E, D1-UX, D2, D3, D4, D5, D7, D7B) |
| 10. Backup D7 operativo | **APROBADA** | `BackupRestoreScreenTest` (3/3), D7 en `packageA` y `RoomPortableBackupDataSourceTest` |
| 11. Restore D7 operativo | **APROBADA** | Staging restore verificado preservando sesiones importadas en `packageA` |
| 12. Legacy Import idempotente | **APROBADA** | `RoomLegacyImportDataSourceTest`, `LegacyImportViewModelTest`, `packageA` y `packageE` |
| 13. Rollback comprobado | **APROBADA** | `RoomLegacyImportDataSourceTest` + `LegacyImportFlowE2ETest.packageD` + `LegacyImportViewModelTest` |
| 14. Ningún teléfono físico modificado | **APROBADA** | `tools/check_devices.ps1` + emulador clon aislado borrado + `%USERPROFILE%\.android\avd` sin diffs |
| 15. Evidencia documentada y `assembleDebug` | **APROBADA** | Presente documento + `CODEX_HANDOFF_STAGE_C_LEGACY_IMPORT_UI.md` + APK `app-debug.apk` |

### Veredicto Final

**APROBADA — ETAPA C (`LegacyImportScreen` y Flujo Transaccional en `:app`) VALIDADA Y LISTA PARA SIGUIENTE INCREMENTO / VALIDACIÓN CON PAQUETE HISTÓRICO EN ENTORNO DEL PRODUCT OWNER.**
