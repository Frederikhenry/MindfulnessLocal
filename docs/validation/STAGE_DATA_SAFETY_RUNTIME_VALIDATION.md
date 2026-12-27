# Validación de Seguridad de Datos, Migración Room, Continuidad y Runtime en Emulador Desechable — Proyecto Ancla

## 1. Resumen Ejecutivo de la Validación Runtime

En cumplimiento de las directrices del Product Owner y la Doctrina de Protección de Datos de **Ancla** (`bo.com.fdx.mindfulnesslocal`), se ejecutó la validación runtime completa en un entorno estrictamente aislado: un emulador desechable (`emulator-5554`), asegurando el desacople total de cualquier dispositivo físico.

Toda la evidencia reportada a continuación proviene de **ejecuciones reales de pruebas en emulador y JVM**, verificadas mediante los reportes XML, binarios y logs generados en disco, superando cualquier aserción teórica previa.

**Veredicto Final**: **APROBADO CONFORME A EVIDENCIA DE EJECUCIÓN RUNTIME (PASS - RUTA DESTRUCTIVA NO ENCONTRADA)**.

---

## 2. Especificaciones del Entorno y Emulador Desechable

| Parámetro | Valor / Configuración Verificada |
| :--- | :--- |
| **Serial ADB de Destino** | `emulator-5554` (explícito mediante `-s emulator-5554` y `$env:ANDROID_SERIAL`) |
| **Nombre de AVD** | `Ancla_QA_Disposable_API_36` |
| **Nivel de API Android** | Android 16 (API 36, `VanillaIceCream` preview / 36) |
| **Arquitectura de CPU** | `x86_64` |
| **Resolución y Densidad** | 1080 x 2400 px, 420 dpi |
| **Flags de Ejecución** | `-no-window -no-audio -no-boot-anim -no-snapshot-save` |
| **Aislamiento de Dispositivos** | Físicos desconectados (`adb disconnect`), `$env:ADB_MDNS_AUTO_CONNECT = "0"` |
| **Java / Gradle** | OpenJDK 17.0.19 (Temurin Hotspot), Gradle 8.13 |

---

## 3. Matriz Completa de Suites Ejecutadas y Resultados

```mermaid
flowchart TD
    subgraph Emulador ["Emulador Desechable (emulator-5554, API 36)"]
        DB[":core:database (10/10 PASS)"]
        DATA[":core:data (15/15 PASS)"]
        APP[":app (54/54 PASS)"]
    end
    subgraph Host ["Host JVM & Build"]
        JVM["Suite JVM Completa (160/160 PASS)"]
        APK["assembleDebug (BUILD SUCCESSFUL)"]
    end
    DB --> PASS["TOTAL: 79 Pruebas Conectadas + 160 JVM = 239 Aprobadas (0 Fallos)"]
    DATA --> PASS
    APP --> PASS
    JVM --> PASS
    APK --> PASS
```

### 3.1. Pruebas Instrumentadas Conectadas (79 de 79 Aprobadas)

| Módulo | Clase de Prueba | Pruebas | Resultado | Reporte XML Generado |
| :--- | :--- | :---: | :---: | :--- |
| `:core:database` | `AnclaDatabaseMigrationTest` | 2 | 2/2 PASS | `core/database/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_core_database-.xml` |
| `:core:database` | `MeditationSessionDaoTest` | 4 | 4/4 PASS | Mismo archivo XML |
| `:core:database` | `SessionGraphDaoTest` | 4 | 4/4 PASS | Mismo archivo XML |
| `:core:data` | `RoomRepositoryInstrumentedTest` | 10 | 10/10 PASS | `core/data/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_core_data-.xml` |
| `:core:data` | `RoomPortableBackupDataSourceTest` | 2 | 2/2 PASS | Mismo archivo XML |
| `:core:data` | `RoomUserDataPresenceSourceTest` | 1 | 1/1 PASS | Mismo archivo XML |
| `:core:data` | `RoomLegacyImportDataSourceTest` | 2 | 2/2 PASS | Mismo archivo XML |
| `:app` | `BackupRestoreScreenTest` | 2 | 2/2 PASS | `app/build/outputs/androidTest-results/connected/debug/TEST-Ancla_QA_Disposable_API_36(AVD) - 16-_app-.xml` |
| `:app` | `ContinuityBackupServiceTest` | 1 | 1/1 PASS | Mismo archivo XML |
| `:app` | `ContinuityScreenTest` | 2 | 2/2 PASS | Mismo archivo XML |
| `:app` | `ContinuityWorkManagerTest` | 1 | 1/1 PASS | Mismo archivo XML |
| `:app` | `SessionHistoryScreenTest` | 13 | 13/13 PASS | Mismo archivo XML |
| `:app` | `SessionHistoryVerticalIntegrationTest`| 1 | 1/1 PASS | Mismo archivo XML |
| `:app` | `ManualSessionScreenTest` | 21 | 21/21 PASS | Mismo archivo XML |
| `:app` | `ManualSessionVerticalIntegrationTest`| 1 | 1/1 PASS | Mismo archivo XML |
| `:app` | `TechniqueCatalogVerticalIntegrationTest`| 1 | 1/1 PASS | Mismo archivo XML |
| `:app` | `SessionAssessmentsVerticalIntegrationTest`| 1 | 1/1 PASS | Mismo archivo XML |
| `:app` | `SessionDetailScreenTest` | 6 | 6/6 PASS | Mismo archivo XML |
| `:app` | `SessionLifecycleVerticalIntegrationTest`| 1 | 1/1 PASS | Mismo archivo XML |
| `:app` | `TrashScreenTest` | 3 | 3/3 PASS | Mismo archivo XML |

---

## 4. Validación de Migración Room v1 a v2 Fila por Fila

### 4.1. Fixture Representativo v1 Utilizado

En `AnclaDatabaseMigrationTest.kt`, la prueba `migration1To2PreservesComprehensiveRepresentativeV1FixtureAndEnablesV2Operations` generó una base de datos v1 sintética (`migration-comprehensive-v1-test.db`) cubriendo la diversidad real del contrato:

1. **Sesión 1 (`20000000-...-0001`)**:
   - `techniqueId = null` (técnica "Sin especificar").
   - `shortNote = null`, `plannedDurationSeconds = null`, `actualDurationSeconds = 300` (5 min).
   - `timePrecision = "DATE_ONLY"`, `zoneId = "UTC"`.
   - Estado: `ACTIVE` (`deletedAt = null`).
2. **Sesión 2 (`20000000-...-0002`)**:
   - `techniqueId = "system.technique.mindfulness"` (técnica de sistema).
   - `actualDurationSeconds = 600` (10 min), `timePrecision = "DATE_TIME"`, `zoneId = "America/La_Paz"`.
   - 2 Evaluaciones asociadas:
     - `BEFORE`: `moodScore = 0` (límite inferior escala 0-10), `scaleVersion = 1`.
     - `AFTER`: `moodScore = 10` (límite superior escala 0-10), `scaleVersion = 1`.
   - 1 Observación corporal: `rawText = "Sensación de calor en las manos"`, `intensity = 3`.
   - 1 Tag asociado: `tagId = "50000000-...-0001"` ("Paz").
3. **Sesión 3 (`20000000-...-0003`)**:
   - `techniqueId = "user.technique.c001"` (técnica personalizada de usuario).
   - `actualDurationSeconds = 1200` (20 min), `timePrecision = "DATE_TIME"`, `zoneId = "America/Buenos_Aires"`.
   - Nota con caracteres Unicode y saltos de línea: `"Meditación en calma: respiración fluida y tranquila 🧘‍♂️✨\nSensación de alivio y foco."`.
   - 1 Observación de contexto: `category = "CONTEXT"`, `rawText = "Ambiente silencioso, mañana soleada"`.
   - 1 Tag asociado: `tagId = "50000000-...-0002"` ("Enfoque").
4. **Sesión 4 (`20000000-...-0004`)**:
   - `techniqueId = "system.technique.mindfulness"`.
   - `actualDurationSeconds = 900` (15 min).
   - Nota extensa (480 caracteres) bordeando el límite permitido de 500 caracteres.
   - Estado: Papelera (`status = "DELETED"`, `deletedAt = "2026-08-03T19:00:00Z"`).
5. **Sesión 5 (`20000000-...-0005`)**:
   - `techniqueId = "user.technique.c001"`.
   - `actualDurationSeconds = 1800` (30 min).
   - Estado: `ACTIVE`.

### 4.2. Conteos Antes y Después de `MIGRATION_1_2`

| Tabla | Conteo en v1 Pre-Migración | Conteo en v2 Post-Migración | Estado de Columnas / Tipos | Integridad Demostrada |
| :--- | :---: | :---: | :--- | :--- |
| `catalog_items` | 2 | 2 | 10 columnas idénticas | Conservada |
| `meditation_sessions` | 5 | 5 | 18 columnas idénticas | Conservada fila por fila |
| `session_assessments` | 2 | 2 | 12 columnas idénticas | Conservada (scores 0 y 10) |
| `session_observations` | 2 | 2 | 9 columnas idénticas | Conservada |
| `tags` | 2 | 2 | 4 columnas idénticas | Conservada |
| `session_tags` | 2 | 2 | 3 columnas idénticas | Conservada |
| `legacy_import_batches` | N/A (nueva) | 0 | 19 columnas creadas vacías | Creada según Room Schema v2 |
| `legacy_import_records` | N/A (nueva) | 0 | 15 columnas creadas vacías | Creada según Room Schema v2 |

### 4.3. Escritura Posterior y Triggers en v2

Tras la migración `1 -> 2`, se ejecutaron operaciones de escritura sobre la base migrada:
- **Inserción de Sesión Posterior en v2**: Se insertó exitosamente la sesión `20000000-...-0006`, elevando el conteo de sesiones a 6 sin afectar las preexistentes.
- **Inserción de Lote y Registro de Importación**: Se insertó un registro en `legacy_import_records` vinculado a la sesión `...0006`.
- **Verificación de Trigger de Purga**: Al ejecutar `DELETE FROM meditation_sessions WHERE id = '...0006'`, el trigger `delete_legacy_import_payload_after_session_purge` eliminó automáticamente el registro de importación asociado, retornando el conteo de sesiones a 5.

---

## 5. Validación de Backup D7 y Restauración Staging

En `RoomPortableBackupDataSourceTest.kt`:

1. **Snapshot y Exportación**:
   - `readCompleteBackupSnapshot()` extrajo fielmente los registros de dominio.
   - `PortableBackupWriter.write` empaquetó el ZIP seguro con `manifest.json`, CSVs derivados y JSONL canónicos, calculando los checksums SHA-256 de cada archivo y del archivo global.
   - Se validó el manifiesto con los conteos exactos de sesiones, evaluaciones, observaciones y tags.
2. **Doble Staging y Restauración**:
   - `stageAndReopen()` restauró primeramente en `ancla-restore-staging-d7-test.db`, validando apertura y paridad antes de tocar la base de destino.
   - `replaceAllDataFromValidatedBackup()` ejecutó la sustitución dentro de una transacción Room `runInTransaction`.
   - Se constató que `snapshotOriginal == snapshotRestaurado`.
3. **Prueba de Rollback Transaccional**:
   - Se inyectó un lote de datos deliberadamente corrupto (duplicados de claves en catálogo).
   - `replaceAllDataFromValidatedBackup` falló y efectuó un rollback completo.
   - Se comprobó que `beforeRollback == snapshotTarget`, manteniendo la base destino intacta.
4. **Pruebas de Fallo Controlado (ZIP Corrupto y Checksum Alterado)**:
   - En `corruptZipAndChecksumMismatchAbortRestoreSafelyWithoutModifyingTarget()`, se tomó un ZIP válido y se alteró su último byte (simulando corrupción de almacenamiento / transmisión).
   - `PortableBackupReader.readValidated` arrojó `PortableBackupException` con código `BackupErrorCode.CorruptArchive`.
   - La base de destino mantuvo inalterados sus datos previos (1 sesión existente antes y después del intento fallido).

---

## 6. Validación de Continuidad D7B y Presencia de Datos

En `RoomUserDataPresenceSourceTest.kt`:
- Se validó en runtime que el catálogo del sistema (`system.technique.*`) no se contabiliza como datos creados por el usuario (`hasUserData = false`).
- Al insertar una técnica personalizada (`user.technique.*`), el flag `hasUserData` transiciona a `true`.
- Se verificó que las preferencias compartidas de continuidad (`AppContinuityStateDataSource`) no almacenan datos personales, nombres de notas ni evaluaciones, registrando únicamente flags y marcas temporales técnicas de respaldo.

---

## 7. Validación de Persistencia Transaccional de Legacy Import

En `RoomLegacyImportDataSourceTest.kt`:
- **Transaccionalidad Atómica**: `importBatchInsertsBatchRecordsAndSessionsTransactionally` insertó 2 sesiones válidas, 1 observación y 3 registros de procedencia dentro de `runInTransaction`.
- **Integridad Referencial de Claves Foráneas**: Las sesiones importadas respetan las restricciones de SQLite hacia `catalog_items`.
- **Preservación de Texto Crudo**: Las observaciones importadas preservan el texto crudo original exacto de las celdas (ej. `"Calma"` con su capitalización original).
- **Idempotencia y Rechazo de Duplicados**: `importBatchRejectsDuplicateBatchIdempotently` verificó que un reintento de importación del mismo `packageId` lanza `LegacyImportException` (`BatchAlreadyImported`) sin duplicar sesiones ni lotes en la base de datos.

---

## 8. Validación de Interfaz Compose D1-UX en Runtime

En `ManualSessionScreenTest.kt` (21 pruebas instrumentadas):
- **Campos y Etiquetas**: Verificada la etiqueta `Técnica (opcional)` y la nota opcional.
- **Resiliencia ante Viewport y Scroll**: Verificado que los componentes bajo el pliegue (sesiones recientes, historial y papelera) se alcanzan y responden a interacciones mediante `performScrollToIndex`.
- **Navegación y Autoejecución**: Verificado el intercambio entre Modo Rápido y Detallado, chips de duración accesible (10, 15, 20, 30 min), banners de resumen de errores de validación sin pérdida de datos en el formulario y botón de limpieza de nota dictada.

---

## 9. Matriz de Riesgos Residuales

| Riesgo Identificado | Severidad | Mitigación Implementada | Evidencia Runtime |
| :--- | :---: | :--- | :--- |
| Conexión accidental de dispositivo físico vía mDNS/TLS | Media | `ADB_MDNS_AUTO_CONNECT=0`, script de guarda `tools/check_devices.ps1` y desconexión explícita previa a pruebas. | Suites conectadas ejecutadas únicamente en `emulator-5554`. |
| Desugaring de API Java en runtime Android (`Files.writeString`) | Alta | Reemplazado por `writeBytes(...)` con UTF-8 nativo en `PortableBackupWriter.kt`. | `RoomPortableBackupDataSourceTest` pasó exitosamente en API 36. |
| Incompatibilidad de claves foráneas en inserciones de lotes | Alta | Mapeo y registro preventivo de técnicas en `catalog_items` antes de insertar sesiones. | `RoomLegacyImportDataSourceTest` pasó sin violaciones de FK. |
| Reciclaje de nodos en `LazyColumn` de Compose | Baja | Uso de `hasScrollToIndexAction().performScrollToIndex()` en pruebas de pantalla de Compose. | 54 de 54 pruebas de `:app` pasaron en API 36. |

---

## 10. Conclusión y Veredicto Final

Todas las salvaguardas del **Data Safety Gate** han sido verificadas mediante ejecución real en runtime sobre un emulador desechable (`emulator-5554`), logrando:
- 160 de 160 tareas JVM exitosas.
- 79 de 79 pruebas instrumentadas aprobadas en runtime.
- 0 fallos, 0 errores, 0 pruebas ignoradas.
- Compilación `assembleDebug` limpia.
- Cero contacto invasivo con el dispositivo físico personal.

**Veredicto Oficial**: **APROBADO CONFORME A EVIDENCIA DE EJECUCIÓN RUNTIME (PASS - RUTA DESTRUCTIVA NO ENCONTRADA)**.
