# Validación Etapa C — Ensayo Offline de Paquete Histórico Real (`APROBADO CON LIMITACIONES`)

> **Documento técnico sanitizado del ensayo offline completo de migración histórica Etapa C** para **Ancla** (`MindfulnessLocal`, `bo.com.fdx.mindfulnesslocal`), preservando intactos **Room Schema v2** (`ancla.db`), **Data Contract `1.0.0`**, todos los datos personales preexistentes y sin ejecutar ninguna operación ni instalación sobre teléfonos físicos.

---

## 1. Línea Base y Garantías de Aislamiento

| Aspecto | Estado verificado | Fuente / Evidencia |
| :--- | :--- | :--- |
| **Nombre visible / técnico** | **Ancla** / `MindfulnessLocal` | `settings.gradle.kts`, `DECISIONS.md` |
| **Namespace / `applicationId`** | `bo.com.fdx.mindfulnesslocal` (`versionCode = 1`, `versionName = "0.1.0"`) | `app/build.gradle.kts` |
| **Rama y commit inicial** | `main` @ `0fbd5db` | `git log --oneline` |
| **Base de datos y esquema** | `ancla.db` / Room Schema v2 (`MIGRATION_1_2`) | [`AnclaDatabase.kt`](../../core/database/src/main/kotlin/bo/com/fdx/mindfulnesslocal/database/AnclaDatabase.kt) |
| **SHA-256 Schema v1 / v2** | `CDC7DB3E...6093AD6` / `2A051BA2...F9116FC` | [`AnclaDataSafetyGuardTest.kt`](../../core/data/src/test/kotlin/bo/com/fdx/mindfulnesslocal/data/safety/AnclaDataSafetyGuardTest.kt) |
| **Data Contract** | `1.0.0` (intacto) | [`DATA_CONTRACT.md`](../../DATA_CONTRACT.md) |
| **Libro `.xlsx` original** | Inmutable (0 escrituras, 0 traslados; trabajado únicamente sobre copia aislada en `.local/`) | Verificación SHA-256 bit a bit |
| **Teléfonos físicos** | **0 operaciones** (ni `adb install`, ni `pm clear`, ni `uninstall`, ni restores, ni acceso a `ancla.db` real) | `tools/check_devices.ps1` |
| **Red / Nube / IA externa** | `0` conexiones; `INTERNET` y `RECORD_AUDIO` ausentes | `app/src/main/AndroidManifest.xml` |
| **Importación real / Despliegue físico** | **NO EJECUTADOS** (únicamente ensayo offline + emulador clon desechable) | Alcance autorizado |

---

## 2. Copia Inmutable e Inventario Sanitizado del Libro Histórico

- **Fuente analizada:** Copia aislada en `.local/legacy-import-real/source/` procedente de una copia inmutable del libro histórico `.xlsx` del Product Owner (nombre de archivo original y ruta personal omitidos deliberadamente).
- **Tamaño / Última modificación (UTC):** `72,063` bytes · `2026-07-31T23:27:09.957703+00:00`.
- **SHA-256 origen vs copia:** Coincidencia exacta (`bc7f3605...ea01565`, bit a bit).
- **Propiedades OOXML:** Sistema de fechas `1900`, `0` macros VBA, `0` relaciones externas, `0` fórmulas, `0` errores de fórmula, `0` celdas combinadas, `0` filas/columnas ocultas, `<dimension>` omitido en XML (cubierto tras mejora general del lector).
- **Estructura de hojas y filas:**
  - `3` hojas visibles (`1,000` filas XML físicas cada una = `3,000` filas XML totales).
  - `3` filas de encabezado (`8` columnas compatibles con perfil `diario-meditacion-fdx` v1; columna opcional `index` ausente).
  - `2,956` filas vacías de relleno.
  - **`41` filas no vacías consideradas** (concentradas íntegramente en la hoja principal; rango cronológico `2024-05-29` a `2024-10-06`).
- **Distribución de duraciones:** `40` enteras positivas (`360..900 s`, mediana `480 s` / `8 min`) + `1` duración faltante.
- **Métricas sanitizadas de texto libre (sin contenido literal):**
  - Campo de agradecimiento: `40` registros no vacíos, `1` vacío; mínimo `53` caracteres, máximo `247`, mediana `155.5`; `39` con Unicode, `28` con espacios anómalos/finales, `0` saltos de línea.
  - Campo de nota corta: `0` registros.

---

## 3. Perfil de Calidad, Fechas, Técnicas, Observaciones D6 y Deduplicación

### 3.1 Clasificación principal de filas (reconciliación exacta, sin doble conteo)

| Categoría principal inicial | Filas | Detalle sanitizado |
| :--- | :---: | :--- |
| `READY` (sin intervención) | `0` | — |
| `REQUIRES_REVIEW` | `40` | `10` por medianoche ambigua `00:00` + técnica sin asignar; `30` únicamente por técnica sin asignar |
| `INVALID` | `1` | Falta de duración obligatoria (`MISSING_DURATION`, bloqueada) |
| `INCOMPATIBLE` | `0` | Formato, calendario y zona horaria compatibles |
| `ALREADY_IMPORTED` / Duplicados offline | `0` | `0` duplicados exactos o probables en el paquete |
| **Total considerado** | **`41`** | **`41 = 0 + 40 + 1 + 0 + 0` (0 pérdidas silenciosas)** |

### 3.2 Dominio temporal (`America/La_Paz`), Técnicas y Observaciones D6

- **Zona horaria explícita:** `America/La_Paz` (`0` conversiones implícitas del SO ni desplazamientos UTC).
- **Medianoches ambiguas (`00:00`):** `10` filas detectadas → permanecen `AMBIGUOUS_MIDNIGHT` (`REQUIRES_REVIEW`), prohibido fabricar `00:00 AM` sin confirmación explícita; `31` filas poseen hora explícita (`30` válidas como `DATE_TIME`, `1` bloqueada por duración faltante). `0` fechas futuras.
- **Técnicas desconocidas:** `1` grupo normalizado sin coincidencia exacta automática frente al catálogo por defecto (afecta a `40` sesiones aplicables + `1` fila inválida). Permanece pendiente de decisión explícita en `LegacyImportScreen` (crear técnica personalizada, asignar a existente o conservar `Sin especificar`), prohibida la fusión silenciosa.
- **Observaciones D6:** `160` celdas no vacías distribuidas en `40` filas válidas (`1` fila inválida con `0` observaciones):
  - **`158` (`98.75%`) vinculadas directamente al catálogo D6** (`BODY_SENSATION: 38`, `CONTEXT: 42`, `EMOTION: 40`, `DISTRACTION: 38`).
  - **`2` (`1.25%`) omitidas limpiamente** por representar ausencia de dificultad según la regla `IGNORE` del catálogo D6.
  - **`0` observaciones no mapeadas, `0` caídas a texto libre, `0` dificultades contradictorias (`CONFLICTING_DIFFICULTY`).**

---

## 4. Generación del Paquete ZIP, Ruta A, Ruta B y Determinismo

- **Paquete generado (fuera de Git):** `.local/legacy-import-real/output/ancla-legacy-import-real.zip`
- **Metadatos del paquete:** `9,945` bytes · `15` entradas (`manifest.json` + 14 archivos obligatorios; `.xlsx` original excluido) · perfil `diario-meditacion-fdx` v1 · zona `America/La_Paz`.
- **`packageId`:** `1274743e-b9b8-56e3-9594-779a272a323e`
- **SHA-256 completo del ZIP:** `9d647a3a4fb72ad0f68c267ca360658c0f7e5a9a686dc72f1cd844bd3bfc869e`
- **Validación Ruta A ([`package_validator.py`](../../tools/legacy_import/src/ancla_legacy_import/package_validator.py)):** **APROBADA** (estructura, tamaños, SHA-256 por entrada, ausencia de rutas inseguras y de `.xlsx`).
- **Validación Ruta B ([`LegacyImportPackageReader`](../../core/legacyimport/src/main/kotlin/bo/com/fdx/mindfulnesslocal/legacyimport/LegacyImportPackageReader.kt) + [`LegacyImportPlanner`](../../core/legacyimport/src/main/kotlin/bo/com/fdx/mindfulnesslocal/legacyimport/LegacyImportPlanner.kt)):** **APROBADA**:
  - **Previsualización limpia (sin políticas):** `total=41, ready=0, requiresReview=40, invalid=1, alreadyImported=0, incompatible=0, excluded=0, duplicate=0`, plan hash `bd6bffc2f030...`.
  - **Política `DATE_ONLY` sin técnica resuelta:** `ready=0, requiresReview=40, invalid=1`, advertencias restantes `[MISSING_DURATION, UNMAPPED_TECHNIQUE]`, plan hash `577cd6a59b0b...`.
  - **Con política de prueba explícita para técnica:** `ready=40, requiresReview=0, invalid=1, customTechCount=1`, plan hash `6917a4b84aa0...`.
- **Determinismo (2 ejecuciones independientes):** ZIP **binariamente idéntico byte a byte** (`samePackageId=true`, `samePackageSha256=true`, hashes de plan A y C idénticos, `41/41` hashes de fila idénticos).

---

## 5. Ensayo en Emulador Clon Desechable (`emulator-5584`, API 36 / Android 16)

- **Entorno aislado:** Emulador clon desechable `Medium_Phone_API_36.0` en `emulator-5584` (`tools/check_devices.ps1` confirmó 0 teléfonos físicos), detenido y eliminado al cierre conservando `%USERPROFILE%\.android\avd` sin diffs.
- **Resultado (`RealHistoryDryRunTempTest`, prueba temporal retirada del repo antes de cierre):** `1/1 PASS` (`52.639 s`), sin volcado de contenido privado en logs.
- **Comportamiento verificado en UI y Room SQLite real:**
  1. **Previsualización sin escrituras:** `total=41, ready=0, requiresReview=40, invalid=1, ambiguousMidnight=10, unresolvedTechnique=40, canConfirm=false`; hash inicial del plan `b170f739eb1c...`; `0` mutaciones en Room.
  2. **Política global `DATE_ONLY` y reversión (`Deshacer`):** `unresolvedMidnight=0, requiresReview=40, canConfirm=false`; ciclo completo `b170f739eb1c... -> 39e1e1fae4c7... -> b170f739eb1c... -> 39e1e1fae4c7...` determinista en la misma instalación Room. Diálogo de detalle de fila inválida muestra motivo explícito (`Falta la duración de la sesión.`).
  3. **Aplicación transaccional controlada (política de prueba explícita) + reapertura DB:** `imported=40, linked=0, skipped=0, rejected=1, verified=true`. Tras cerrar y reabrir `AnclaDatabase`: `40` sesiones activas (`10 DATE_ONLY`, `30 DATE_TIME`, `0` en papelera), `158` observaciones D6 vinculadas a catálogo (`BODY_SENSATION: 38`, `CONTEXT: 42`, `EMOTION: 40`, `DISTRACTION: 38`), `1` lote en `legacy_import_batches` y `41` trazas en `legacy_import_records`.
  4. **Navegación e historial:** Filtro `LEGACY_IMPORT` muestra `40` sesiones con etiqueta `Importada`; detalles `DATE_ONLY` y `DATE_TIME` abren íntegros.
  5. **Idempotencia en reimportación:** Segundo intento marca `alreadyImported=41, applicable=0, canConfirm=false` con aviso de no duplicación; ejecución directa rechaza con `BatchAlreadyImported`; conteo activo permanece `40`.
  6. **Backup portátil D7 + restauración en staging:** ZIP exportado (`35,372` bytes · `40` sesiones · `69` items catálogo · `158` observaciones) y restaurado en base staging limpia con coincidencia exacta SHA-256 canónica (`2f16ccaf...5df7`).

---

## 6. Reconciliación Completa y Decisiones Pendientes

### 6.1 Reconciliación numérica de extremo a extremo

| Etapa | Entradas / Filas | Salidas contabilizadas | Diferencia inexplicada |
| :--- | :---: | :--- | :---: |
| Libro `.xlsx` físico | `3,000` filas XML (`3` hojas) | `3` encabezados + `2,956` vacías + `41` no vacías | `0` |
| Paquete ZIP (`source_rows.jsonl`) | `41` filas no vacías | `41` registros con `sourceReference` único | `0` |
| Planificación limpia (`PreviewReady`) | `41` registros | `40` `REQUIRES_REVIEW` + `1` `INVALID` | `0` |
| Ejecución transaccional en emulador | `41` registros | `40` `IMPORTED_NEW` + `1` `REJECTED_INVALID` (`0` duplicados, `0` fallos) | `0` |
| Estado final en `ancla.db` desechable | `40` nuevas + `1` rechazada | `40` activas (`10 DATE_ONLY` + `30 DATE_TIME`) + `41` registros de procedencia | `0` |
| Reimportación repetida | `41` registros | `41` `ALREADY_IMPORTED` (`0` nuevas sesiones) | `0` |
| Celdas de observación D6 (`40` filas válidas) | `160` celdas no vacías | `158` persistidas vinculadas a catálogo + `2` ignoradas por regla D6 (`0` texto libre) | `0` |

### 6.2 Decisiones humanas pendientes (obligatorias en UI antes de confirmar en producción)

1. **`10` registros con hora ambigua `00:00` (`AMBIGUOUS_MIDNIGHT`):** Elegir `Solo fecha` (`DATE_ONLY`, opción masiva segura recomendada) o confirmar explícitamente `Medianoche exacta`.
2. **`1` grupo de técnica desconocida (`40` sesiones aplicables + `1` fila inválida):** Elegir en `Técnicas históricas por asignar` entre crear técnica personalizada con su nombre histórico, asignar a una técnica ya catalogada o conservar `Sin especificar`.
3. **`1` fila inválida por duración ausente (`MISSING_DURATION`):** Permanece bloqueada (`INVALID` / `REJECTED_INVALID`) sin insertarse como sesión.
4. *(En tiempo real al abrir en el teléfono personal)*: Si existiera coincidencia semántica por fecha y duración contra sesiones previas reales en `ancla.db`, revisar individualmente cada candidato en `Posibles duplicados`.

---

## 7. Defectos Encontrados y Mejoras Generales en `tools/legacy_import`

Durante la ejecución sobre OOXML real (cubiertas por fixtures sintéticos anónimos y `11/11` pruebas Python):

1. **[`xlsx_reader.py`](../../tools/legacy_import/src/ancla_legacy_import/xlsx_reader.py):** Lecturas `read_only=True` fallaban con `TypeError` si el XML de hoja omitía el tag `<dimension>` (`max_row`/`max_column == None`), y asumía `cells[0]` como `index` cuando dicha columna opcional no estaba presente. Se protegió el límite por conteo en streaming (`MAX_ROWS`, `MAX_COLUMNS`) y se buscó `index` por encabezado normalizado.
2. **[`raw_xml_reader.py`](../../tools/legacy_import/src/ancla_legacy_import/raw_xml_reader.py):** Ordenamiento numérico explícito de `sheet*.xml` (evita que `sheet10.xml` preceda a `sheet2.xml`).
3. **[`analyzer.py`](../../tools/legacy_import/src/ancla_legacy_import/analyzer.py) y [`diario_meditacion_fdx_v1.py`](../../tools/legacy_import/src/ancla_legacy_import/profiles/diario_meditacion_fdx_v1.py):** Soporte explícito de `optionalHeaders` (`index` opcional).
4. **[`package_writer.py`](../../tools/legacy_import/src/ancla_legacy_import/package_writer.py):** `packageId` (`uuid5`) y timestamps ZIP/manifiesto deterministas para reproducibilidad binaria exacta.
5. **Sin cambios en Android (`:app`, `:core:*`), Room Schema v2 ni Data Contract `1.0.0`.**

---

## 8. Plan de Despliegue Reversible (PREPARADO · NO EJECUTADO)

> **IMPORTANTE:** Ninguno de los pasos siguientes ha sido ejecutado sobre dispositivos físicos ni autorizado para este ciclo.

1. **Precondiciones obligatorias (15/15):** Git limpio en `main`; APK exacto verificado por SHA-256 (`32B8D89ED82CA1BC13824CCFC28D3893CD0DBAE66F9C89DBB2692EFF0A62DBE4`, `10,736,196` bytes); ZIP exacto validado (`9d647a3a...fc869e`); reporte offline y emulador aprobados al 100%; nuevo respaldo D7 generado y verificado en el teléfono físico antes de actualizar; última generación SAF D7B confirmada; paquete instalado (`bo.com.fdx.mindfulnesslocal`), `versionCode` y `versionName` verificados en modo solo lectura (`>= installedVersionCode`); espacio suficiente, batería suficiente, cable/ADB estable, serial físico explícito (`-s <serial>`), cero comandos destructivos y ruta de rollback lógica D7 confirmada.
2. **Único comando de instalación autorizado en despliegue futuro:** `adb -s <serial-fisico-explicito> install -r <ruta-apk>` (estrictamente prohibidos `-d`, `uninstall`, `pm clear`, reemplazo directo de DB y restores experimentales).
3. **Validación posterior futura:** Verificar apertura normal, historial previo intacto, detalles y D1-UX operativos, vista previa SAF fiel con resolución explícita de las `10` medianoches y `40` técnicas (más eventuales duplicados frente a `ancla.db` real), confirmación explícita, coincidencia de conteos finales y nuevo respaldo D7 posterior verificado.
4. **Criterios de bloqueo (FASE 16):** **`0` criterios activados** en este ensayo offline (`hashes` origen/copia idénticos, conciliación total, 0 fechas/horas inventadas, 0 fusiones silenciosas, ZIP/plan determinista, 0 duplicación en reimportación, D7/restore íntegros, 0 fugas privadas, 0 mutaciones en teléfonos físicos, Schema v2 y Data Contract `1.0.0` intactos).

---

## 9. Regresión Completa Post-Limpieza (FASE 17)

- **Python (`pytest tools/legacy_import/tests -v`):** **`11/11 PASS`** (`1.57 s`, fixtures 100% sintéticos incluyendo OOXML sin `<dimension>` y sin `index`).
- **Gradle JVM (`clean test --rerun-tasks` + por módulo + `assembleDebug`):** **`134` únicas (`267` ejecuciones en variantes a través de `38` XML), `0` fallos, `0` errores, `0` omitidas**.
  - Incluye: `LegacyImportPackageReaderTest` (`3/3`), `LegacyImportPlannerTest` (`12/12`), `LegacyImportViewModelTest` (`8/8`), `AnclaDataSafetyGuardTest` (`5/5`), más el resto de suites JVM de `:core:*` y `:app`.
- **Android conectadas en `emulator-5584` (`Medium_Phone_API_36.0(AVD) - 16`, Android 16):** **`104/104 PASS`, `0` fallos, `0` errores, `0` omitidas** en `3` archivos XML tras eliminar la prueba temporal `RealHistoryDryRunTempTest` (ausente de fuentes y XML finales):
  - `:core:database`: **`10/10 PASS`** (`AnclaDatabaseInstrumentedTest` `8`, `AnclaDatabaseMigrationTest` `2`).
  - `:core:data`: **`18/18 PASS`** (`RoomRepositoryInstrumentedTest` `10`, `RoomLegacyImportDataSourceTest` `5`, `RoomPortableBackupDataSourceTest` `2`, `RoomUserDataPresenceSourceTest` `1`).
  - `:app`: **`76/76 PASS`** (`LegacyImportScreenTest` `7`, `LegacyImportFlowE2ETest` `4`, `ManualSessionScreenTest` `25`, `ManualSessionGuidedFlowE2ETest` `2`, `SessionHistoryScreenTest` `14`, `SessionDetailScreenTest` `9`, `BackupRestoreScreenTest` `3`, `TrashScreenTest` `3`, `ContinuityScreenTest` `2`, `ContinuityBackupServiceTest` `1`, `ContinuityWorkManagerTest` `1`, más `5` integraciones verticales `:app`).
  - **Cierre e integridad del entorno:** `emulator-5584` detenido limpiamente, clon `.local/legacy-import-real/emulator/` eliminado y `%USERPROFILE%\.android\avd` verificado con `45/45` archivos intactos (**`0` diferencias**).
- **`assembleDebug`:** `BUILD SUCCESSFUL` (`app/build/outputs/apk/debug/app-debug.apk`, `10,736,196` bytes, SHA-256 `32B8D89ED82CA1BC13824CCFC28D3893CD0DBAE66F9C89DBB2692EFF0A62DBE4`).

---

## 10. Veredicto Final

**`APROBADO CON LIMITACIONES`**

El paquete real es técnicamente válido, reproducible byte a byte, trazable por `sourceReference`, no destructivo ante fallos, idempotente ante reimportación y plenamente compatible con backup y restauración portátil D7 sobre Room Schema v2. La importación en producción **no se considera ejecutada ni autorizada automáticamente**: exige la confirmación explícita del Product Owner en `LegacyImportScreen` para resolver los `10` registros con hora `00:00`, el grupo de técnica histórica no reconocida y cualquier coincidencia semántica eventual contra `ancla.db` real.
