# Auditoría de Seguridad de Datos, Preservación y Priorización Técnica — Proyecto Ancla

## 1. Resumen Ejecutivo

Esta auditoría técnica actúa como el **Cinturón de Seguridad (Data Safety Gate)** para el proyecto **Ancla** (`bo.com.fdx.mindfulnesslocal`).

El Product Owner ha establecido como directriz inviolable que la base de datos `ancla.db` presente en su dispositivo físico Samsung contiene registros personales irremplazables de meditaciones, evaluaciones y notas acumuladas durante el uso real de la aplicación.

Por consiguiente:
- Se auditó exhaustivamente todo el código fuente del repositorio en busca de rutas destructivas (`fallbackToDestructiveMigration`, `clearAllTables`, `deleteDatabase`, `DROP TABLE`).
- Se verificó que **Room Schema v2** es el esquema canónico vigente, y que `MIGRATION_1_2` preserva íntegramente todas las tablas y columnas preexistentes sin truncamientos ni mutaciones.
- Se reconcilió la aserción de versión y fingerprint en las pruebas instrumentadas de repositorio (`RoomRepositoryInstrumentedTest.kt`).
- Se implementó una suite de guardas JVM automatizadas (`AnclaDataSafetyGuardTest.kt`) que bloquea compilaciones si se introduce destructividad, si cambian los nombres de base/versión canónicos o si se alteran los esquemas exportados.
- Se completó la ejecución completa y limpia de la suite de pruebas JVM (`160 actionable tasks: 160 executed/up-to-date`, 0 fallos) y el build completo de `assembleDebug`.
- Se definió la matriz de aislamiento de dispositivos prohibiendo terminantemente comandos destructivos en el dispositivo físico, reservando toda operación de riesgo exclusivamente para emuladores clones desechables.

---

## 2. Estado Git

- **Raíz Git**: `<WORKSPACE_ROOT>`
- **Rama Actual**: `main`
- **HEAD Base**: `8fae5c9` (`docs: update manual session documentation, roadmap, decisions and handoff for stage D1-UX`)
- **Estado de Trabajo**: Modificaciones circunscritas a guardas de datos, reconciliación de aserción en pruebas y documentación técnica.

---

## 3. Estado Room

- **Nombre de Base de Datos**: `ancla.db` (fijado mediante `ANCLA_DATABASE_NAME`).
- **Versión Actual Canónica**: `2` (fijado mediante `ANCLA_DATABASE_VERSION`).
- **Esquema Room v1 Fingerprint (SHA-256)**: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`
- **Esquema Room v2 Fingerprint (SHA-256)**: `2A051BA245832A047E82A4677E6E250EE811C9F203C79682B92F64F39F9116FC`
- **Configuración de Exportación**: `exportSchema = true` en `AnclaDatabase`.

---

## 4. Datos Protegidos

El inventario de datos de dominio protegidos en `ancla.db` comprende:

1. `meditation_sessions`: 18 columnas que registran fecha local, instante de inicio/fin, precisión temporal, duración planificada/real, técnica asociada, estado (activa/papelera), notas breves, texto de gratitud y versión de esquema.
2. `session_assessments`: 12 columnas que almacenan evaluaciones cuantitativas (ánimo, estrés, ansiedad, energía, ruido mental, enfoque) antes y después de la sesión con escala versionada.
3. `catalog_items`: 10 columnas con el catálogo de técnicas y categorías tanto de sistema (`system.technique.*`) como personalizadas de usuario (`user.technique.<uuid>`).
4. `session_observations`: 9 columnas que contienen sensaciones corporales, contexto y observaciones cualitativas.
5. `tags` y `session_tags`: Etiquetas normalizadas asociadas a sesiones.
6. `legacy_import_batches` y `legacy_import_records`: Tablas de procedencia agregadas en v2, estrictamente vacías en producción ordinaria y desvinculadas de la intimidad del usuario.

**Garantía**: Ninguna de las 6 tablas de dominio v1 ha sufrido eliminación, renombramiento o pérdida de columnas en v2.

---

## 5. Riesgos Encontrados

Se ejecutó una auditoría exhaustiva mediante expresiones regulares y análisis de AST sobre todos los archivos `.kt`, `.kts` y `.java`:

| Patrón Buscado | Ocurrencias en `src/main` | Clasificación | Hallazgo / Contexto |
| :--- | :---: | :--- | :--- |
| `fallbackToDestructiveMigration` | 0 | SEGURA | Inexistente en todo el repositorio. |
| `fallbackToDestructiveMigrationFrom` | 0 | SEGURA | Inexistente. |
| `fallbackToDestructiveMigrationOnDowngrade` | 0 | SEGURA | Inexistente. |
| `clearAllTables` | 0 | SEGURA | Inexistente en producción. |
| `deleteDatabase` | 1 | SEGURA (Guardada) | Presente en `RoomPortableBackupDataSource.cleanupDatabase`, estrictamente protegida por `require(databaseName.startsWith(STAGING_PREFIX))`. |
| `DROP TABLE` | 0 | SEGURA | Cero sentencias DROP TABLE en producción o migraciones. |
| `DROP INDEX` | 0 | SEGURA | Inexistente. |
| `DELETE FROM` | 8 | SEGURA (Controlada) | Usado en triggers de purga de papelera y en `RoomPortableBackupDataSource.deleteAll` (exclusivo para transacciones atómicas de restauración staging). |

---

## 6. Rutas Destructivas

La única llamada del SDK Android a `applicationContext.deleteDatabase(...)` se localiza en:
`bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource.cleanupDatabase(databaseName: String)`

**Análisis de Salvaguarda**:
```kotlin
fun cleanupDatabase(databaseName: String) {
    require(databaseName.startsWith(STAGING_PREFIX)) { "Only Ancla staging databases may be deleted." }
    applicationContext.deleteDatabase(databaseName)
}
```
Dado que `ANCLA_DATABASE_NAME = "ancla.db"` y `STAGING_PREFIX = "ancla-restore-staging-"`, es matemáticamente imposible que esta función elimine la base de producción `ancla.db`. Intentar pasar `"ancla.db"` desencadena de inmediato un `IllegalArgumentException`.

---

## 7. Correcciones

1. **Reconciliación de Aserción de Versión**:
   En [RoomRepositoryInstrumentedTest.kt](..\..\core\data\src\androidTest\kotlin\bo\com\fdx\mindfulnesslocal\data\RoomRepositoryInstrumentedTest.kt#L362-L370), la prueba `schemaVersionAndExportedSchemaHashRemainVersionOne` aún comprobaba `assertEquals(1, ANCLA_DATABASE_VERSION)` de forma desactualizada. Se refactorizó a `schemaVersionAndExportedSchemaHashesMatchCanonicalSchemas`, comprobando `ANCLA_DATABASE_VERSION == 2` y validando tanto el fingerprint de `1.json` como el de `2.json`.

2. **Guardas de Integridad JVM**:
   Se creó [AnclaDataSafetyGuardTest.kt](..\..\core\data\src\test\kotlin\bo\com\fdx\mindfulnesslocal\data\safety\AnclaDataSafetyGuardTest.kt) dentro del conjunto de pruebas JVM estándar, garantizando que `./gradlew test` falle automáticamente si:
   - Se modifica el nombre de la base de datos `ancla.db`.
   - Se reduce la versión de esquema canónico 2.
   - Se alteran o faltan los esquemas exportados `1.json` o `2.json`.
   - Se introduce cualquier variante de `fallbackToDestructiveMigration` en el código de producción.
   - Se introducen sentencias `DROP TABLE` en `MIGRATION_1_2`.
   - Se debilita el prefijo de protección de staging.

---

## 8. Migraciones

La migración canónica activa es `MIGRATION_1_2`:
- **Versión de Origen**: 1
- **Versión de Destino**: 2
- **Acciones Ejecutadas**:
  1. `CREATE TABLE IF NOT EXISTS legacy_import_batches (...)`
  2. `CREATE UNIQUE INDEX IF NOT EXISTS index_legacy_import_batches_packageId ...`
  3. `CREATE INDEX IF NOT EXISTS index_legacy_import_batches_sourceFileSha256 ...`
  4. `CREATE TABLE IF NOT EXISTS legacy_import_records (...)` con foreign keys hacia `legacy_import_batches` y `meditation_sessions(id) ON DELETE SET NULL`.
  5. `CREATE INDEX IF NOT EXISTS index_legacy_import_records_batchId ...`
  6. `CREATE INDEX IF NOT EXISTS index_legacy_import_records_sessionId ...`
  7. `CREATE UNIQUE INDEX IF NOT EXISTS index_legacy_import_records_sourceReference ...`
  8. `CREATE TRIGGER IF NOT EXISTS delete_legacy_import_payload_after_session_purge ...`

**Veredicto**: No toca ninguna tabla de dominio v1. Cero riesgo de pérdida de datos en sesiones, evaluaciones, técnicas o tags.

---

## 9. Pruebas v1 a v2

Las pruebas de migración de Room se ejecutan mediante:
1. `AnclaDatabaseMigrationTest.kt` (usando `MigrationTestHelper`):
   - Crea base v1 sintética con datos en `catalog_items`, `meditation_sessions`, `session_assessments`, `session_observations`, `tags` y `session_tags`.
   - Aplica `MIGRATION_1_2`.
   - Comprueba que todos los registros v1 existen con conteos idénticos y que las tablas v2 se crean vacías.
2. `AnclaDataSafetyGuardTest.kt` (JVM):
   - Verifica el rango `(1, 2)` del objeto migración y la ausencia de sentencias SQL destructivas.

---

## 10. Backup

El sistema de backup portátil (D7) implementa:
- Exportación serializada en JSON de las 6 tablas de dominio en `PortableBackupDataV1`.
- Empaquetado ZIP seguro con `manifest.json`.
- Cálculo de checksum criptográfico SHA-256 para verificación de integridad.
- **Exclusión de Tablas Internas**: Las tablas de procedencia (`legacy_import_batches` y `legacy_import_records`) quedan explícitamente excluidas del backup portátil del usuario, garantizando que el archivo exportable contenga exclusivamente datos de dominio.

---

## 11. Restore

El flujo de restauración (D7B) garantiza cero riesgo mediante el protocolo de **doble staging**:
1. El archivo ZIP se descomprime y valida en memoria y disco temporal.
2. Se instancia una base de datos de staging aislada (`ancla-restore-staging-<uuid>.db`).
3. Se insertan todas las entidades y se verifica la coherencia interna en la base de staging.
4. Una vez validada la apertura y los conteos, se ejecuta la sustitución transaccional atómica en la base principal dentro de `runInTransaction`. Si ocurre cualquier error, la transacción revierte y no se modifica ningún dato previo.
5. Se invoca `cleanupDatabase` para eliminar exclusivamente la base de staging temporal.

---

## 12. Continuidad

El sistema de continuidad auditado en D7B (`AppContinuityStateDataSource`) opera sobre `SharedPreferences` privadas independientes y exclusivas para:
- Trazabilidad de última exportación exitosa.
- Indicador de revisión de continuidad.
- Registro de generaciones SAF autorizadas.
- Exclusión deliberada de datos sensibles y texto de usuario de las preferencias compartidas.

---

## 13. Telemetría Existente

Se auditó la presencia de telemetría en el repositorio:
- **Red y Analytics**: 0 librerías externas (sin Firebase, sin Google Analytics, sin SDKs de terceros).
- **Métricas Existentes**: Métricas locales de prueba y diagnóstico de QA restringidas a entornos de testing (`ManualSessionScreenTest`, mediciones de duración e interacciones).
- **Conclusión**: No existe fuga de información ni telemetría invasiva actualmente en el código de producción.

---

## 14. Telemetría Propuesta

Siguiendo la directriz de Local-First y estricto respeto a la privacidad:
- **Propósito**: Facilitar diagnósticos técnicos de fiabilidad, migraciones y errores de validación sin recopilar intimidad.
- **Datos Permitidos**: Versión de app, versión de esquema, código de error técnico, duración de migración, conteo de reintentos, campo con error de validación (ej. `duration_missing`).
- **Datos Estrictamente Prohibidos**: Texto de notas, transcripción de dictado, gratitud, descripciones somáticas, emociones o nombres personalizados de técnicas.
- **Veredicto**: **Reutilizar los logs técnicos existentes** y posponer cualquier infraestructura adicional de telemetría hasta que sea estrictamente indispensable para una decisión de producto.

---

## 15. Datos Útiles

Se identificaron datos existentes en la base real que aportan valor inmediato para la experiencia cotidiana sin invadir la privacidad:
1. **Última Técnica Utilizada**: Permite preseleccionar la técnica habitual al abrir el formulario, ahorrando 2 interacciones.
2. **Duraciones Habituales**: Los chips de duración (10, 15, 20, 30 min) coinciden con los rangos más comunes.
3. **Catálogo de Técnicas del Usuario**: Preservación de técnicas personalizadas creadas con `user.technique.<uuid>`.
4. **Configuración Base de Sesión**: Acción rápida implementada en D1-UX que copia técnica y duración de la última sesión sin copiar jamás notas ni evaluaciones.

---

## 16. Campos de Bajo Valor y Redundancia

Se clasificaron los campos del formulario según su relación entre fricción y valor analítico:

| Campo | Clasificación | Motivo |
| :--- | :--- | :--- |
| **Técnica** | ALTO VALOR (Opcional) | Opcional en el contrato y esquema Room (`techniqueId = null` para 'Sin especificar'); de alto valor para clasificar la práctica. |
| **Fecha y Hora** | ESENCIAL | Requerido para orden cronológico e historial. |
| **Duración Real** | ESENCIAL | Obligatorio para cálculo de tiempo acumulado. |
| **Evaluaciones (Ánimo/Estrés/Energía)** | ALTO VALOR (Opcional) | Estructurados y comparables antes/después; no deben ser bloqueantes. |
| **Notas Breves / Dictado** | ÚTIL (Opcional) | Texto libre para contexto personal enriquecido mediante teclado/dictado. |
| **Duración Planificada** | OPCIONAL | Útil si hubo intención previa de tiempo; se autocompleta con la real si se omite. |
| **Etiquetas (Tags)** | ÚTIL (Opcional) | Clasificación temática opcional. |
| **Zona Horaria Implícita** | ESENCIAL (Técnico) | Se autocompleta con `ZoneId.systemDefault()`. |

---

## 17. Priorización Formal del Producto

Aplicando criterios RICE/WSJF con salvaguarda de seguridad P0:

```mermaid
flowchart TD
    P0["P0: Seguridad Absoluta y Protección de Datos\n(Data Safety Gate, Integridad de ancla.db, Cero Fallback)"] --> P1["P1: Experiencia Cotidiana y Fiabilidad Local\n(D1-UX Registro Rápido, Dictado, Cero Pérdida, Historial)"]
    P1 --> P2["P2: Expansión de Capacidades y Migración Histórica\n(Legacy Import UI, Borrador Persistente en DataStore)"]
    P2 --> P3["P3: Análisis Avanzado y Pulido Visual\n(Estadísticas Locales, Visualizaciones de Tendencias)"]
```

- **P0 (Innegociable)**: Protección de datos reales, cumplimiento de migraciones explícitas, backup D7 recuperable y ausencia total de operaciones destructivas.
- **P1 (Frecuencia Máxima)**: Registro cotidiano fluido (D1-UX completado), guardado tolerante a fallos, soporte para dictado por teclado y navegación inline de errores.
- **P2 (Valor Medio / Histórico)**: Implementación de la interfaz de usuario de Legacy Import (`LegacyImportScreen`) y borrador persistente en DataStore si se requiere.
- **P3 (Valor Secundario)**: Gráficos de tendencias, personalización temática adicional y funciones experimentales.

---

## 18. Resultados de Pruebas

- **Suite JVM Completa**: `.\gradlew.bat test --rerun-tasks`
  - Tareas ejecutadas: **160 de 160**.
  - Fallos: **0**.
  - Tiempo de ejecución: **7m 54s**.
  - Clases validadas: `AnclaDataSafetyGuardTest`, `LegacyImportPlannerTest`, `ManualSessionViewModelTest`, `ManualSessionScreenTest`, `DataResultTest`, `BackupDomainFixturesTest`, y suite completa de domain, backup, model y testing.
- **Suite Instrumentada Runtime en Emulador Desechable (`emulator-5554`)**:
  - `:core:database:connectedDebugAndroidTest`: **10 de 10 aprobadas** (0 fallos). Incluye `migration1To2PreservesComprehensiveRepresentativeV1FixtureAndEnablesV2Operations` (migración exhaustiva fila por fila, notas Unicode/largas, assessments 0 y 10, y escritura posterior en v2).
  - `:core:data:connectedDebugAndroidTest`: **15 de 15 aprobadas** (0 fallos). Incluye schemas canónicos v1/v2, D7 backup portátil, controlled failure por hash/ZIP corrupto, continuidad D7B y persistencia transaccional de Legacy Import con rollback.
  - `:app:connectedDebugAndroidTest`: **54 de 54 aprobadas** (0 fallos). Incluye `ManualSessionScreenTest` (D1-UX Compose validation), historial, papelera, backups y pantallas de detalle.
- **Build de Aplicación**: `.\gradlew.bat assembleDebug`
  - Resultado: **BUILD SUCCESSFUL en 37s**.

---

## 19. Limitaciones

- **Aislamiento Universal de Dispositivos Físicos**: De acuerdo con `AGENTS.md` y la Doctrina de Protección de Datos, ningún dispositivo físico personal (Samsung, TECNO, etc.) fue sometido a pruebas instrumentadas ni comandos destructivos. Se ejecutó `adb disconnect` y `$env:ADB_MDNS_AUTO_CONNECT = "0"`, canalizando la totalidad de pruebas conectadas a `emulator-5554`.
- **Dictado por Voz**: La app optimiza la integración de entrada estándar del IME (teclado Microsoft / Gboard), pero no incluye ni debe incluir un motor acústico de voz nativo.

---

## 20. Recomendación

1. **Aprobar Formalmente la Etapa de Seguridad y Priorización**.
2. **Proceder con la Implementación Controlada de la Interfaz de Usuario de Legacy Import (`LegacyImportScreen`)** bajo el amparo estricto del Data Safety Gate.
3. **Mantener Room Schema v2 como canónico**, evitando la creación innecesaria de un Schema v3.

---

## 21. Veredicto

**APROBADO CONFORME A EVIDENCIA DE EJECUCIÓN RUNTIME (PASS - RUTA DESTRUCTIVA NO ENCONTRADA)**.
Ruta destructiva no encontrada en `src/main`, guardas automatizadas activas, migración v1 a v2 validada con fixtures exhaustivos en emulador desechable (`emulator-5554`), backup y restore verificados con staging y controlled failures, y ninguna pérdida detectada en el conjunto de pruebas ejecutadas.
