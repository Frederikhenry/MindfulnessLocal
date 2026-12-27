# Importación Histórica Etapa C (`LegacyImportScreen`)

Ancla integra en `:app` el flujo guiado de importación histórica a partir de paquetes ZIP validados generados por `tools/legacy_import`, permitiendo inspeccionar y resolver conflictos antes de modificar la base de datos local `ancla.db`.

## Alcance Funcional

1. **Punto de entrada discreto**: accesible desde `Inicio -> Copias de seguridad -> Importar historial (XLSX histórico)` (`open-legacy-import`), separado del registro cotidiano (`ManualSessionScreen`) para no añadir fricción diaria.
2. **Lectura previa segura vía SAF**: el botón `Seleccionar paquete (.zip)` (`legacy-import-select-package`) lanza `ActivityResultContracts.OpenDocument` sin permisos amplios de almacenamiento. El paquete se copia primero a la carpeta privada `cacheDir/legacy_import_staging/` y pasa verificación de tamaño (`<= 128 MB`), cabecera ZIP (`PK..`), estructura obligatoria, ausencia de *path traversal*, límites de filas y checksums SHA-256 sin escribir ninguna fila en Room.
3. **Previsualización y resumen cuantificado**: tras planificar con `LegacyImportPlanner`, se muestran totales claros de filas analizadas, nuevas sesiones por crear, sesiones por vincular con existentes, registros ya importados, posibles duplicados, filas inválidas, incompatibles y omitidas.
4. **Gestión por excepciones**: las filas listas (`Listas`) no exigen intervención manual; el listado prioriza primero las filas que requieren decisión (`Revisión`), seguidas por `Inválida`, `Incompatible`, `Lista`, `Vinculada`, `Ya importada` y `Excluida`.
5. **Resolución guiada e intuitiva**:
   - **Medianoche ambigua (`00:00`)**: política global o por fila para aplicar `Solo fecha` (`DATE_ONLY` sin inventar hora) o confirmar explícitamente `Medianoche exacta` (`00:00 AM` con diálogo de confirmación).
   - **Técnicas no reconocidas**: asignación individual o grupal a una técnica existente (incluyendo técnicas opcionalmente inactivas en catálogo), creación segura de técnica personalizada (`user.technique.<uuid>` solo cuando no colisiona tras normalización), o conservación como `Sin especificar` (`techniqueId = null`).
   - **Posibles duplicados**: comparación lado a lado frente a la sesión existente en Ancla con cuatro decisiones explícitas (`Importar como nueva`, `Vincular con existente`, `Omitir`, `Mantener pendiente`). Vincular registra procedencia sin modificar ni sobrescribir la sesión previa.
6. **Confirmación explícita y ejecución transaccional**: un botón fijo inferior (`legacy-import-confirm-button`) habilitado solo cuando el plan está actualizado (`!isPlanStale`) y existen cambios aplicables (`Nuevas + Vinculadas > 0`) abre un diálogo de confirmación con el desglose exacto. Toda escritura ocurre en una única transacción `AnclaDatabase.runInTransaction` con bloqueo por doble pulsación (`Mutex`) y exclusión mutua respecto a backups automáticos D7B (`ContinuityOperationCoordinator`).
7. **Idempotencia, rollback y verificación posterior**: cualquier fallo durante la persistencia ejecuta rollback íntegro de sesiones, técnicas creadas, observaciones, lote (`legacy_import_batches`) y registros de procedencia (`legacy_import_records`), conservando el plan previo para reintentar de forma segura sin duplicar datos. Reimportar el mismo paquete identifica todas las filas ya aplicadas como `Ya importada` sin duplicar sesiones.
8. **Trazabilidad y continuidad**: las sesiones creadas conservan `source = LEGACY_IMPORT` y `sourceReference` canónico, aparecen en `Historial` (con filtro dedicado `Origen: Importadas`), activan el rastreador de continuidad D7B y quedan incluidas en los respaldos portátiles D7 y en `database/ancla.db` de Auto Backup.

## Fuera De Alcance Declarado

- Lectura directa de archivos `.xlsx` dentro de `:app` (permanece aislada en `tools/legacy_import`).
- Estadísticas, gráficos, sincronización en la nube, cuentas de usuario, red (`INTERNET`) o permisos globales de almacenamiento (`READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE`).
- Modificación de Room Schema v2 (`ancla.db`) o del Data Contract `1.0.0`.
