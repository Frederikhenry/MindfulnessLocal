# Data Safety Gate — Doctrina y Protocolo de Preservación de Datos

## 1. Declaración y Principios de Protección de Datos

En el proyecto **Ancla** (`bo.com.fdx.mindfulnesslocal`), la base de datos `ancla.db` alojada en el dispositivo físico personal del Product Owner contiene registros reales, cotidianos e **irremplazables**.

Bajo ninguna circunstancia técnica, evolutiva o de desarrollo se permite sacrificar, reiniciar, truncar, corromper o desvincular estos datos. La preservación de los datos personales reales tiene prioridad absoluta sobre la velocidad de entrega, la incorporación de nuevas funciones y la simplificación de implementaciones técnicas.

### Principios Fundamentales

1. **La base real es fuente de verdad personal**: El teléfono físico no es un entorno de pruebas ni un dispositivo desechable.
2. **Prohibición de reinicio desde cero**: Ningún incremento o evolución del sistema puede depender de desinstalar, limpiar almacenamiento o recrear la base desde cero.
3. **Evolución no destructiva**: Todo cambio de esquema o modelo debe adaptarse a los datos preexistentes mediante migraciones explícitas y capas de compatibilidad.
4. **Validación previa en emuladores clones**: Toda migración, backup y restauración debe ensayarse y verificarse en emuladores desechables con datos sintéticos antes de cualquier contacto con dispositivos físicos.
5. **Aislamiento de telemetría y privacidad**: Los datos íntimos (notas de meditación, gratitud, estados afectivos, sensaciones corporales) nunca se copian a logs, commits, telemetría ni servicios externos.

---

## 2. Prohibiciones Absolutas en Dispositivos Físicos

Queda terminantemente prohibido ejecutar contra **cualquier dispositivo físico personal** (independientemente de su marca, fabricante o modelo, como Samsung, TECNO o cualquier otro terminal físico que figure en `adb devices`) cualquiera de las siguientes operaciones:

- `adb shell pm clear bo.com.fdx.mindfulnesslocal`
- `adb uninstall bo.com.fdx.mindfulnesslocal`
- Reemplazo manual, borrado o truncado directo de `ancla.db`, `ancla.db-wal` o `ancla.db-shm`.
- Instalación de APKs mediante downgrade destructivo o flags que limpien datos.
- Configuración de Room con `fallbackToDestructiveMigration()`, `fallbackToDestructiveMigrationFrom()` o `fallbackToDestructiveMigrationOnDowngrade()`.
- Ejecución de pruebas instrumentadas (`connectedDebugAndroidTest`, `connectedAndroidTest`) contra la base real o sin aislamiento de entorno sintético. Las pruebas instrumentadas corren **exclusivamente** en emuladores clones desechables (`emulator-*`).
- Creación de base mediante `createFromAsset` o `createFromFile` que sobrescriba `ancla.db`.
- Restauraciones experimentales directas sobre producción sin fase de staging validado.
- Inserción de fixtures sintéticos o masivos dentro de la base de datos personal.

Para asegurar este aislamiento de forma automatizada, se utiliza la guarda `tools/check_devices.ps1`, la cual desconecta dispositivos físicos antes de cualquier suite conectada y fija `$env:ADB_MDNS_AUTO_CONNECT = "0"`.

---

## 3. Matriz Obligatoria de Dispositivos

Todo comando `adb` ejecutado durante el ciclo de vida del proyecto **debe especificar de manera explícita el serial de destino** (`adb -s <serial> ...`). El uso del dispositivo predeterminado está prohibido.

| Tipo de Dispositivo | Identificador / Serial | Finalidad | Operaciones Permitidas | Operaciones Prohibidas |
| :--- | :--- | :--- | :--- | :--- |
| **Cualquier Dispositivo Físico** (Personal) | Serial explícito (ej. Samsung, TECNO o cualquier dispositivo físico conectado por USB/Wi-Fi/TLS) | Uso personal de producción y validación funcional no invasiva | • Inventario de versión (`pm list packages`, `dumpsys package`).<br>• Validación visual de UI no destructiva.<br>• Lectura no sensible de flags de continuidad.<br>• Instalación incremental segura (`adb -r`) únicamente tras superar el Data Safety Gate. | • `pm clear`, `uninstall`, `wipe-data`.<br>• Borrado o reemplazo de `ancla.db`.<br>• Ejecución de `connectedDebugAndroidTest`.<br>• Restauración experimental directa.<br>• Pruebas de migración in situ. |
| **Emulador Desechable** | Serial explícito (ej. `emulator-5554`) | Pruebas destructivas, E2E, migraciones y validación de restauración | • Reinstalación limpia y desinstalación.<br>• Inyección de fallos y corrupción controlada.<br>• Ejecución de `connectedDebugAndroidTest`.<br>• Pruebas de migración v1 a v2 con fixtures sintéticos.<br>• Ensayo de backup D7 y restauración staging. | • Uso de datos personales reales extraídos de producción.<br>• Ejecución sin serial explícito. |

---

## 4. Requisitos Obligatorios para Migraciones de Esquema Room

Cualquier cambio estructural en la base de datos `ancla.db` debe cumplir estrictamente con los siguientes 13 pasos antes de considerarse apto para producción:

1. **Incremento Explícito de Versión**: Declarar la nueva versión en `ANCLA_DATABASE_VERSION` sin saltos ni regresiones.
2. **Objeto Migration Tipado**: Implementar una migración explícita (ej. `MIGRATION_X_Y: Migration(X, Y)`) con sentencias SQL compatibles.
3. **Esquema JSON Exportado**: Mantener `exportSchema = true` en `AnclaDatabase` y registrar el nuevo esquema exportado en el directorio canónico `schemas/`.
4. **Verificación de Fingerprint SHA-256**: Registrar y auditar el hash criptográfico del nuevo esquema exportado.
5. **Cero Sentencias Destructivas**: Prohibición de `DROP TABLE` sobre tablas de dominio (`meditation_sessions`, `session_assessments`, `catalog_items`, `session_observations`, `tags`, `session_tags`).
6. **Prueba de Apertura desde Versión Previa**: Validar mediante `MigrationTestHelper` que una base creada en la versión previa migra sin excepciones.
7. **Conservación Fila por Fila**: Comprobar que los registros existentes conservan íntegramente todos sus campos, IDs, notas y timestamps.
8. **Integridad de Claves Foráneas**: Asegurar que las restricciones `FOREIGN KEY` (ej. relaciones en cascada o set null) se preservan y son válidas.
9. **Integridad de Índices y Triggers**: Comprobar que los índices únicos y triggers requeridos permanecen activos y funcionales.
10. **Capacidad de Lectura Posterior**: Comprobar que las consultas Room preexistentes siguen leyendo los registros migrados.
11. **Capacidad de Escritura Posterior**: Comprobar que se pueden insertar nuevos registros en el esquema actualizado sin romper los históricos.
12. **Compatibilidad con Backup Portátil**: Comprobar que el snapshot exportable (`PortableBackupDataV1` o superior) lee y exporta los datos migrados.
13. **Ausencia Demostrada de Destructive Migration**: Validar mediante pruebas estáticas que no existe ninguna llamada a `fallbackToDestructiveMigration` en el código fuente de producción.

---

## 5. Requisitos para Backups y Restauración

El sistema de respaldo local portátil (D7/D7B) garantiza la soberanía del usuario bajo las siguientes salvaguardas:

- **Aislamiento de Staging Obligatorio**: Todo proceso de restauración debe importar inicialmente a una base temporal con prefijo `ancla-restore-staging-<uuid>.db`.
- **Protección de Limpieza**: La función `RoomPortableBackupDataSource.cleanupDatabase` valida explícitamente `require(databaseName.startsWith(STAGING_PREFIX))`, impidiendo por construcción la eliminación accidental de `ancla.db`.
- **Validación Criptográfica y Manifest**: Antes de cualquier aplicación, el archivo ZIP debe verificar su checksum SHA-256 interno y la correspondencia con el `manifest.json`.
- **Transaccionalidad Atómica**: La sustitución de datos se realiza dentro de una única transacción atómica `runInTransaction`. Si falla cualquier inserción, la transacción efectúa rollback y la base real permanece en su estado previo.
- **Limpieza de Procedencia Interna**: Los registros de procedencia técnica de importación (`legacy_import_records`, `legacy_import_batches`) no contaminan los backups portátiles del usuario.

---

## 6. Protocolo DATA SAFETY GATE (15 Puntos de Control)

Ningún build o cambio de código que toque modelos de datos, persistencia o Room podrá desplegarse en el dispositivo físico personal hasta que se hayan superado y evidenciado documentalmente los siguientes 15 puntos:

```mermaid
flowchart TD
    A["1. Git limpio en main/rama"] --> B["2. Migración explícita implementada"]
    B --> C["3. Esquema JSON exportado y versionado"]
    C --> D["4. Pruebas JVM y MigrationTestHelper aprobadas"]
    D --> E["5. Conteos antes y después idénticos"]
    E --> F["6. Backup portátil generado con éxito"]
    F --> G["7. Checksums SHA-256 validados"]
    G --> H["8. Restauración completada en emulador desechable"]
    H --> I["9. Equivalencia de datos restaurados demostrada"]
    I --> J["10. assembleDebug exitoso sin warnings P0"]
    J --> K["11. Pruebas de lectura y escritura operativas"]
    K --> L["12. Cero fallbackToDestructiveMigration verificado"]
    L --> M["13. Informe de evidencia y trazabilidad registrado"]
    M --> N["14. Plan de recuperación y rollback disponible"]
    N --> O["15. Clasificación formal del cambio como SEGURO"]
    O --> P["AUTORIZADO PARA INSTALACIÓN INCREMENTAL"]
```

### Lista de Chequeo Obligatoria

1. [ ] **Git Working Tree Limpio**: Rama estable, commit identificado y working tree limpio.
2. [ ] **Migración Explícita**: Objeto `Migration` registrado en el builder de `AnclaDatabase`.
3. [ ] **Esquema JSON Exportado**: Archivo `<version>.json` presente en `schemas/bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/`.
4. [ ] **Pruebas de Migración Aprobadas**: `AnclaDatabaseMigrationTest` y `AnclaDataSafetyGuardTest` aprobadas al 100%.
5. [ ] **Conteos Fila por Fila Verificados**: Cero reducción de filas en tablas de dominio.
6. [ ] **Backup Portátil Generado**: Exportación D7 ejecutada sin errores de serialización.
7. [ ] **Validación de Checksums**: Hash de integridad SHA-256 verificado en manifest y payloads.
8. [ ] **Restauración Staging Exitosa**: Restauración ejecutada en base temporal aislada en emulador desechable.
9. [ ] **Equivalencia de Restauración**: Hashes de datos y conteos idénticos entre origen y destino restaurado.
10. [ ] **Build Aprobado**: `.\gradlew assembleDebug` y `.\gradlew test` completados con éxito.
11. [ ] **Operatividad de Lectura/Escritura**: Las pruebas funcionales demuestran creación, lectura, edición y listado sin anomalías.
12. [ ] **Ausencia de Destructive Fallback**: Auditoría automatizada confirma 0 ocurrencias de destructividad en `src/main`.
13. [ ] **Informe de Evidencia Emitido**: Documento publicado en `docs/validation/` con evidencia técnica.
14. [ ] **Procedimiento de Rollback**: Mecanismo de recuperación documentado en caso de fallo runtime.
15. [ ] **Clasificación Formal**: Aprobación del incremento como cambio no destructivo.

---

## 7. Criterios de Bloqueo Inmediato (Hard Stops)

Cualquiera de las siguientes condiciones detiene inmediatamente cualquier intento de despliegue en dispositivo físico:

- Falla en cualquier prueba unitaria o de migración.
- Intento de ejecución de comando ADB sin `-s <serial>`.
- Presencia de cualquier llamada a `fallbackToDestructiveMigration`.
- Discrepancia en el hash SHA-256 del esquema exportado.
- Imposibilidad de restaurar un backup portátil en staging en emulador.
- Working tree sucio con cambios no rastreados en áreas de persistencia.

---

## 8. Procedimiento de Recuperación y Respaldo ante Fallos

En caso de que una instalación runtime presente un error de apertura de base de datos (`SQLiteException` o incompatibilidad de esquema):

1. **No Limpiar Almacenamiento**: Prohibido usar `pm clear` o borrar datos desde ajustes de Android.
2. **Extracción Diagnóstica Sanitizada**: Si la app lo expone o mediante mecanismo permitido por `AGENTS.md`, consultar los logs diagnósticos sanitizados.
3. **Reversión de Binario**: Instalar la versión anterior compatible (`adb -s <serial> install -r -d app-previous.apk`).
4. **Restauración desde Backup Portátil Validado**: Si fuera necesario restaurar, transferir el archivo `.anclabackup.zip` validado al almacenamiento del dispositivo y ejecutar la restauración a través del flujo formal de la aplicación con validación de staging.
