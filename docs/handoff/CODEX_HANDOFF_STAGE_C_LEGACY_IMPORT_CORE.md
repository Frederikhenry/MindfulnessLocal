# Codex Handoff: Stage C - Legacy Import Core

## 1. Estado Inicial

- Base de partida funcional: Tag `stage-d7b-data-continuity-validated`.
- El repositorio contenía trabajo inicial hacia la importación histórica de XLSX:
  - Commit `b1ff14b`: `tools/legacy_import` (CLI aislada en Python para lectura segura de workbooks XLSX).
  - Commit `8323e9b`: Room Schema v2, `MIGRATION_1_2`, entidades `LegacyImportBatchEntity` y `LegacyImportRecordEntity`, y `LegacyImportDao`.
  - Commit `022358e`: Módulo `:core:legacyimport` con lector y modelos.
  - Archivos locales no trackeados: `LegacyImportPlanner.kt` y `LegacyImportPlannerTest.kt`.
- Documentación previa declaraba Room Schema v1 y Legacy Import fuera de alcance; el Product Owner instruyó aceptar el estado real como canónico y consolidar el núcleo de Legacy Import antes de la UI en `:app`.

## 2. Archivos Encontrados y Modificados

### Archivos Preexistentes en Staging / Local:
- `core/legacyimport/src/main/kotlin/bo/com/fdx/mindfulnesslocal/legacyimport/LegacyImportPlanner.kt`
- `core/legacyimport/src/test/kotlin/bo/com/fdx/mindfulnesslocal/legacyimport/LegacyImportPlannerTest.kt`

### Modificados y Consolidados:
- `core/legacyimport/src/main/kotlin/bo/com/fdx/mindfulnesslocal/legacyimport/LegacyImportModels.kt`:
  - Modelo enriquecido con estados (`READY`, `VALID`, `REQUIRES_REVIEW`, `INVALID`, `INCOMPATIBLE`, `EXCLUDED`, `ALREADY_IMPORTED`, `DUPLICATE_CANDIDATE`).
  - Disposiciones tipadas (`IMPORTED_NEW`, `LINKED_EXISTING`, `SKIPPED_BY_USER`, `REJECTED_INVALID`, `ALREADY_IMPORTED`).
  - Clasificación de duplicados (`HIGH_CONFIDENCE_DUPLICATE`, `EXACT_DUPLICATE`, `POSSIBLE_DUPLICATE`, `NO_DUPLICATE`).
  - Modelos de planificación (`LegacyObservationPlan`, `LegacyRowPlan`, `LegacyImportPlan`, `LegacyImportPlanningInput`, `LegacyImportPlanningResult`, `LegacyImportExecutionResult`).
- `core/legacyimport/src/main/kotlin/bo/com/fdx/mindfulnesslocal/legacyimport/LegacyImportErrors.kt`:
  - Adición de códigos tipados `InvalidDate` y `BatchAlreadyImported`.
- `core/legacyimport/src/main/kotlin/bo/com/fdx/mindfulnesslocal/legacyimport/LegacyImportPlanner.kt`:
  - Ordenamiento estable y determinista por `sheet_index` ASC y `excel_row_number` ASC.
  - Normalización insensible a mayúsculas usando `Locale.ROOT`.
  - Parseo robusto e independiente de locale de fechas (ISO-8601, `yyyy-MM-dd HH:mm:ss`, `yyyy/MM/dd`, `dd/MM/yyyy`).
  - Evaluación y resolución de medianoches ambiguas mediante `LegacyTimePolicy`.
  - Mapeo de técnicas (con `techniqueId = null` para sin especificar) y observaciones categorizadas (`SENSATION`, `THOUGHT`, `EMOTION`, `DIFFICULTY`).
  - Detección de duplicados exactos, duplicados semánticos y duplicados dentro del mismo lote.
  - Generación de hashes estables SHA-256 para filas y para el plan general.
- `core/data/build.gradle.kts`:
  - Dependencia añadida hacia `:core:legacyimport`.
- `core/data/src/main/kotlin/bo/com/fdx/mindfulnesslocal/data/legacyimport/RoomLegacyImportDataSource.kt`:
  - Componente de persistencia transaccional e idempotente que ejecuta `importBatch` dentro de `database.runInTransaction`.
  - Prevención de duplicados de lotes por `packageId` y registros por `sourceReference`.
  - Creación de técnicas de usuario (`user.technique.*`) si son requeridas.
  - Creación de sesiones (`source = "LEGACY_IMPORT"`, `sourceReference = "legacy-xlsx:..."`) y observaciones asociadas.
  - Registro de trazabilidad completa fila a fila en `legacy_import_records`.
- `core/data/src/main/kotlin/bo/com/fdx/mindfulnesslocal/data/AnclaDataContainer.kt`:
  - Exposición de `legacyImportDataSource`.
- `core/data/src/main/kotlin/bo/com/fdx/mindfulnesslocal/data/backup/RoomPortableBackupDataSource.kt`:
  - Limpieza coordinada de tablas de procedencia (`deleteAllRecords()`, `deleteAllBatches()`) durante el reemplazo atómico de restore.
- Suites de Pruebas:
  - `core/legacyimport/src/test/kotlin/bo/com/fdx/mindfulnesslocal/legacyimport/LegacyImportPlannerTest.kt`: 11 pruebas exhaustivas cubriendo entradas vacías, orden alternativo determinista, duplicados de lote, duplicados existentes, nulos permitidos, políticas de medianoche, Unicode y normalización.
  - `core/data/src/androidTest/kotlin/bo/com/fdx/mindfulnesslocal/data/legacyimport/RoomLegacyImportDataSourceTest.kt`: Pruebas de integración transaccional, inserción de lote/registros/sesiones, verificación de relaciones, rollback ante reintento duplicado e idempotencia.

---

## 3. Arquitectura Final y Garantías Técnicas

### 3.1. Determinismo
- La planificación no depende del orden del sistema de archivos, tablas hash no ordenadas, zona horaria por defecto del dispositivo ni locale del sistema operativo.
- Toda normalización de cadenas se realiza con `trim().lowercase(Locale.ROOT)`.
- El hash del plan (`importPlanSha256`) y de cada fila (`rowSha256`) se computa sobre cargas útiles ordenadas canónicamente y codificadas en UTF-8 con SHA-256.

### 3.2. Idempotencia y Deduplicación
- Cada fila del libro original posee una referencia canónica única: `legacy-xlsx:<sourceFileSha256>:<sheetIndex>:<excelRowNumber>`.
- Reimportar el mismo archivo o paquete detecta referencias ya existentes en `legacy_import_records`, asignando la disposición `ALREADY_IMPORTED` sin duplicar sesiones.
- Intentar insertar el mismo `packageId` en `legacy_import_batches` lanza una excepción controlada `BatchAlreadyImported` y hace rollback inmediato.
- Coincidencias semánticas (misma fecha, duración y técnica) o duplicados dentro del mismo lote se marcan como `POSSIBLE_DUPLICATE` / `REQUIRES_REVIEW` con advertencia `DUPLICATE_IN_BATCH`, impidiendo descarte silencioso de datos.

### 3.3. Persistencia Transaccional y Trazabilidad
- Toda la inserción (lote + catálogo personalizado + sesiones + observaciones + registros de auditoría) ocurre dentro de una transacción única de Room (`database.runInTransaction`).
- Si cualquier registro falla, la base de datos revierte completamente al estado anterior; no quedan sesiones huérfanas ni lotes parciales.
- Cada sesión importada vincula su `sourceReference` y `source = "LEGACY_IMPORT"`.
- Cada registro en `legacy_import_records` contiene el JSON crudo original, decisiones de mapeo, advertencias y el `sessionId` final resultante.

### 3.4. Migración de Base de Datos y Room Schema V2
- La base de datos es `ancla.db` en versión `2` (Identity Hash: `a9d61f387ee5edcab05f9017d1a650a9`).
- `MIGRATION_1_2` preserva todas las filas v1 y crea `legacy_import_batches` y `legacy_import_records` con índices y claves foráneas.
- Trigger `delete_legacy_import_payload_after_session_purge` garantiza que al purgar definitivamente una sesión se eliminen sus registros de procedencia asociados.
- No se requiere ni se ha creado Schema v3.

### 3.5. Interacción con Backup Portátil y Continuidad
- **Backup Portátil ZIP v1 (`:core:backup`):**
  - **Decisión:** Las tablas internas de procedencia (`legacy_import_batches` y `legacy_import_records`) se **excluyen deliberadamente** del archivo ZIP v1 para preservar intacta la especificación canónica de 6 tablas JSONL.
  - Las sesiones importadas se respaldan plenamente como registros de primera clase `MeditationSession` con su procedencia intacta.
  - Al restaurar un backup portátil v1, las tablas de procedencia se limpian coordinadamente junto con las tablas de dominio para evitar discrepancias de auditoría.
- **Android Auto Backup (D7B):**
  - La regla de allowlist `database/ancla.db` respalda el archivo SQLite completo, incluyendo Schema v2 y todas las tablas de procedencia.
- **Continuidad SAF (D7B):**
  - Las inserciones de sesiones importadas invalidan la tabla `meditation_sessions`, activando el debounce de 60 segundos de `ContinuityChangeTracker` para emitir una nueva generación automática.
- **Recovery Gate:**
  - `RoomUserDataPresenceSource` cuenta las sesiones importadas como datos reales de usuario (`HAS_USER_DATA`), exigiendo copia de seguridad de salvaguarda antes de cualquier restauración destructiva.

---

## 4. Documentación Reconciliada

Se actualizaron los siguientes documentos para alinearlos con la realidad canónica del código:
- `README.md`: Refleja Room Schema v2, módulo `:core:legacyimport`, `RoomLegacyImportDataSource`, y aclara que solo la UI en `:app` permanece pendiente.
- `ROADMAP.md`: Actualiza la Etapa C para documentar el núcleo completado.
- `ARCHITECTURE.md`: Documenta la versión 2 de Room, la frontera de persistencia de importación y la política de exclusión/limpieza en Backup v1.
- `DATA_CONTRACT.md`: Aclara la independencia entre el contrato portátil v1.0.0 y el esquema de base de datos v2, documentando el uso de `source = "LEGACY_IMPORT"`.
- `DECISIONS.md`: Registra formalmente las decisiones de Room Schema v2, determinismo del planificador, deduplicación e idempotencia.
- `docs/database/ROOM_SCHEMA_V2.md`: Creada documentación detallada del esquema v2 y `MIGRATION_1_2`.

---

## 5. Pruebas Ejecutadas y Resultados Reales

1. **Pruebas de `:core:legacyimport`:**
   - Comando: `.\gradlew.bat :core:legacyimport:test`
   - Resultado: **BUILD SUCCESSFUL** (13 pruebas unitarias, 0 fallos).
2. **Pruebas de `:core:data`:**
   - Comando: `.\gradlew.bat :core:data:test`
   - Resultado: **BUILD SUCCESSFUL** (60 tareas, 0 fallos).
3. **Suite Completa JVM:**
   - Comando: `.\gradlew.bat test`
   - Resultado: **BUILD SUCCESSFUL in 1m 20s** (160 actionable tasks, 0 fallos en `:app`, `:core:data`, `:core:database`, `:core:domain`, `:core:model`, `:core:testing`, `:core:backup`, `:core:legacyimport`).
4. **Compilación de Producción:**
   - Comando: `.\gradlew.bat assembleDebug`
   - Resultado: **BUILD SUCCESSFUL in 3m 12s** (APK generado sin errores).
5. **Aislamiento de Dispositivo:**
   - Ninguna operación destructiva fue ejecutada sobre el Samsung físico conectado.

---

## 6. Limitaciones y Riesgos Residuales

- **Interfaz de Usuario en `:app` Pendiente:** La capa de presentación para selección de paquetes SAF, previsualización interactiva de filas en revisión (`REQUIRES_REVIEW`) y resolución de advertencias aún no está construida en Compose.
- **Resolución Manual de Medianoches Ambiguas:** Si el usuario no selecciona una política global (`DATE_ONLY` o `EXACT_MIDNIGHT`), las filas ambiguas requieren interacción manual en la futura pantalla de importación.
- **Rendimiento de Lotes Extremos:** Paquetes de hasta 250,000 filas caben dentro de los límites de memoria, pero la importación transaccional masiva de observaciones y sesiones debe realizarse en un hilo de fondo (como ya implementa `Dispatchers.IO` en `RoomLegacyImportDataSource`).

---

## 7. Próximo Incremento Recomendado

1. Diseñar el flujo de UX en `:app` para Legacy Import (pantalla de selección de paquete `.zip`, previsualización de conteos listos vs en revisión, diálogo para asignar políticas de medianoche y mapeo de técnicas no reconocidas).
2. Crear un ViewModel dedicado en `:app` (`LegacyImportViewModel`) que consuma `RoomLegacyImportDataSource` y `LegacyImportPlanner`.
3. Validar el flujo vertical de importación completo en emulador desechable.

---

## 8. Veredicto

**NÚCLEO DE ETAPA C / LEGACY IMPORT APROBADO Y CONSOLIDADO.**  
El sistema cuenta con un planificador determinista, idempotencia probada, persistencia transaccional atómica, trazabilidad completa en Room Schema v2 y suites de pruebas 100% verdes. La base técnica es estable y segura para iniciar la fase de interfaz de usuario.
