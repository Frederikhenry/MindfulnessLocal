# Codex Handoff: Stage C - Legacy Import UI (`LegacyImportScreen`)

## 1. Estado Inicial y Continuidad

- Línea base: rama `main`, commits previos de Etapa C Core (`b1ff14b`..`022358e`), núcleo consolidado (`RoomLegacyImportDataSource`, `LegacyImportPlanner`), **Etapa Safety / Data Safety Gate** (`da557c6`) y **Etapa D1-UX** (`547f4a3`).
- Secuencia de commits de este incremento en `main`:
  1. `80b6648` — `feat: add legacy import preview and review state`
  2. `918b236` — `feat: integrate safe transactional legacy import flow`
  3. `2a96db6` — `test: validate legacy import UI and end-to-end persistence`
  4. *(Actual)* `docs: record stage C legacy import UI decisions and evidence`

---

## 2. Arquitectura y Artefactos Clave Implementados

### Núcleo `:core:legacyimport`, `:core:domain` y `:core:data`
- [`LegacyImportModels.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportModels.kt), [`LegacyImportErrors.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportErrors.kt), [`LegacyTextNormalizer.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyTextNormalizer.kt), [`LegacyImportPackageReader.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportPackageReader.kt) y [`LegacyImportPlanner.kt`](..\..\core\legacyimport\src\main\kotlin\bo\com\fdx\mindfulnesslocal\legacyimport\LegacyImportPlanner.kt):
  - Clasificación defensiva de rutas ZIP inseguras incluyendo bloqueo `ZipPathValidator` en Android 14+ (API 34–36) mapeado a `LegacyImportErrorCode.UnsafePackage`.
  - Límite explícito de tamaño ZIP (`128 MB`) y filas (`250,000`), overrides globales y por fila (`LegacyRowOverride`), detección de colisión semántica y duplicados en lote/BD sin resolución silenciosa.
- [`SessionHistoryFilter.kt`](..\..\core\domain\src\main\kotlin\bo\com\fdx\mindfulnesslocal\domain\usecase\SessionHistoryFilter.kt) y [`FilterSessionHistoryUseCase.kt`](..\..\core\domain\src\main\kotlin\bo\com\fdx\mindfulnesslocal\domain\usecase\FilterSessionHistoryUseCase.kt):
  - Agregado filtro de dominio `HistorySourceFilter` (`ALL`, `MANUAL`, `LEGACY_IMPORT`, `RESTORE`) conservando pureza Kotlin 100% en `:core:domain`.
- [`LegacyImportDataSource.kt`](..\..\core\data\src\main\kotlin\bo\com\fdx\mindfulnesslocal\data\legacyimport\LegacyImportDataSource.kt) y [`RoomLegacyImportDataSource.kt`](..\..\core\data\src\main\kotlin\bo\com\fdx\mindfulnesslocal\data\legacyimport\RoomLegacyImportDataSource.kt):
  - Expone `listExistingSessionMatchSummaries`, `findBatchSummaryByPackageId`, `countActiveSessions` e `importBatch` atómico con rollback transaccional ante excepciones medias o reintentos de lotes duplicados.

### Presentación `:app`
- [`LegacyImportDocumentGateway.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportDocumentGateway.kt): copia defensiva a `cacheDir/legacy_import_staging/`, validación de espacio `StatFs`, cabecera ZIP (`PK`), límite `128 MB`, saneamiento de nombre y limpieza garantizada.
- [`LegacyImportCoordinator.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportCoordinator.kt): orquesta `loadAndAnalyze`, `recalculatePlan` y `executeImport` sobre `ContinuityOperationCoordinator`, validando hash del plan (`StalePlan`) y verificando persistencia post-transacción en Room (`verifiedInStorage`).
- [`LegacyImportViewModel.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportViewModel.kt) & [`LegacyImportModelsMappers.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportModelsMappers.kt): protección de concurrencia con `Mutex`, actualización síncrona de `isPlanStale` antes de recalcular, mapeo de errores recuperables/fatales sin stack traces, detalles técnicos sanitizados sin texto íntimo y preservación de metadatos vía `SavedStateHandle`.
- [`LegacyImportScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\legacyimport\LegacyImportScreen.kt): flujo completo SAF -> previsualización por excepciones -> políticas temporales/técnicas/duplicados -> diálogo de confirmación -> progreso con `LiveRegionMode.Polite` -> resultado / recuperación. Ubicación del CTA fijo en `Scaffold(bottomBar = ...)` evitando interferencia con `SnackbarHost`.
- Integración en [`AnclaAppGraph.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\di\AnclaAppGraph.kt), [`AnclaDestination.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\navigation\AnclaDestination.kt), [`AnclaNavHost.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\navigation\AnclaNavHost.kt), [`BackupRestoreScreen.kt`](..\..\app\src\main\java\bo\com\fdx\mindfulnesslocal\feature\backup\BackupRestoreScreen.kt) y `SessionHistory*`.

---

## 3. Garantías y Resultados Verificados Post-Edición Final

- **Room Schema**: intacto en versión `2` (`ancla.db`, `2.json` SHA-256 `2A051BA245832A047E82A4677E6E250EE811C9F203C79682B92F64F39F9116FC`, `0` llamadas a `fallbackToDestructiveMigration` en `src/main`).
- **Data Contract**: intacto en `1.0.0`.
- **Aislamiento de privacidad/dispositivo**: sin `INTERNET`, sin `RECORD_AUDIO`, sin `READ_EXTERNAL_STORAGE`, cero modificaciones a dispositivos físicos; emulador clon desechable `emulator-5584` detenido y borrado tras las pruebas manteniendo `<USER_AVD_HOME>` sin diferencias (`0` diffs sobre 45 archivos).
- **JVM (`.\gradlew.bat clean test --rerun-tasks` + tareas por módulo)**: **134 pruebas unitarias únicas** (**267 ejecuciones en variantes** a través de 38 XML), **0 fallos, 0 errores, 0 omitidas**.
- **Conectadas en `emulator-5584` (`Medium_Phone_API_36.0(AVD) - 16`)**:
  - `:core:database`: **10/10** (`AnclaDatabaseInstrumentedTest` 8, `AnclaDatabaseMigrationTest` 2).
  - `:core:data`: **18/18** (`RoomRepositoryInstrumentedTest` 10, `RoomLegacyImportDataSourceTest` 5, `RoomPortableBackupDataSourceTest` 2, `RoomUserDataPresenceSourceTest` 1).
  - `:app`: **76/76** (incluyendo `LegacyImportScreenTest` 7, `LegacyImportFlowE2ETest` 4, `ManualSessionScreenTest` 25, `ManualSessionGuidedFlowE2ETest` 2, `SessionHistoryScreenTest` 14, `BackupRestoreScreenTest` 3, `ContinuityScreenTest` 2, etc.).
  - **Total conectadas**: **104/104 aprobadas**, **0 fallos, 0 errores, 0 omitidas**.
- **`assembleDebug`**: **BUILD SUCCESSFUL** (`app/build/outputs/apk/debug/app-debug.apk`, `10,736,196` bytes).

---

## 4. Documentación Entregada / Sincronizada

- Creados: `docs/product/LEGACY_IMPORT_C.md`, `docs/ux/LEGACY_IMPORT_FLOW_C.md`, `docs/validation/STAGE_C_LEGACY_IMPORT_UI_VALIDATION.md`, `docs/handoff/CODEX_HANDOFF_STAGE_C_LEGACY_IMPORT_UI.md`.
- Actualizados para reflejar el estado real verificado: `ROADMAP.md`, `DECISIONS.md`, `README.md`, `ARCHITECTURE.md`.

---

## 5. Próximo Incremento Recomendado

1. **Validación operativa offline sobre libro real con `tools/legacy_import` (local en PC, fuera de Android/Git)**: generar el paquete `.zip` histórico del Product Owner desde Python, verificar resumen offline sin errores críticos y realizar un respaldo D7 previo en el teléfono físico antes de cualquier importación en producción.
2. **Despliegue controlado (`adb install -r`) siguiendo el Data Safety Gate**: una vez completado el paso anterior con el PO, ejecutar una sola instalación incremental segura (`-r`, nunca `-d`, nunca `pm clear`, nunca `uninstall`) preservando el `ancla.db` real preexistente.
3. **Siguiente etapa funcional futura (solo tras autorización explícita)**: evaluar **Etapa F (Temporizador de práctica)** o **Etapa G (Vistas analíticas locales de solo lectura sobre datos ya capturados)**.

---

## 6. Veredicto

**ETAPA C — INTERFAZ DE IMPORTACIÓN HISTÓRICA (`LegacyImportScreen`) APROBADA Y CONSOLIDADA.**
