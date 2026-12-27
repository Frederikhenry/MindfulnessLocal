# Codex Handoff, Stage D7

## Estado

D7 queda implementada sobre la base D6 autorizada. Añade backup portátil ZIP v1, exportación canónica, validación defensiva, exportación SAF, preview seguro y restauración lógica con staging y backup previo verificado. No implementa XLSX, merge, cifrado, nube, red, cuentas, backups automáticos ni migraciones.

Base D6: rama `main`, HEAD `66b4eb2377e0095ed7772c25c5d5815707e178cd`, igual a `stage-d6-rich-session-reflection-validated^{}`.

## Git

Los cinco commits D7 solicitados son:

1. `cb456e2` `feat: add portable backup format`
2. `b9ed026` `feat: add verified backup export`
3. `3e6ac1b` `feat: add staged restore workflow`
4. `fabb633` `test: validate portable backup and restore`
5. Commit final de documentación D7, referenciado por `HEAD` y por el tag anotado final.

Tag anotado requerido: `stage-d7-portable-backup-validated`.

## Arquitectura y límites

- `:core:backup` es Kotlin/JVM puro. Contiene DTOs versionados, JSON estricto, JSONL, CSV RFC4180, ZIP determinista, manifest, schemas, diccionario, checksums, límites y reader/writer.
- `:core:data` lee las seis tablas Room dentro de una transacción y compone una instantánea completa. También crea bases de staging con prefijo exacto, cierra/reabre, compara y reemplaza filas lógicamente.
- `:app` contiene el coordinator, el adaptador SAF explícito, ViewModel, pantalla, navegación y composición manual.
- La UI no recibe DAO, entidades, SQL, `AnclaDatabase` ni `ContentResolver` directo.
- Room permanece en schema `1`, el contrato permanece en `1.0.0`, el nombre `ancla.db` no cambia y no se agregan entidades, columnas, índices, converters ni migraciones.

## Formato portable

El ZIP v1 exige exactamente `manifest.json`, seis JSONL canónicos bajo `data/`, cinco CSV derivados bajo `analytics/`, siete schemas, `dictionary.json` y `README.txt`. Las entidades son `MeditationSession`, `SessionAssessment`, `CatalogItem`, `SessionObservation`, `Tag` y `SessionTag`.

Los DTOs son independientes del modelo, Room y UI y conservan todos los campos persistentes: UUID, null frente a cero, fechas, instantes, zona, precisión temporal, duración, enums como strings, textos, `deletedAt`, flags, versiones y referencias. Los JSONL ordenan por identidad estable; los CSV usan UTF-8 con BOM, CRLF, quoting RFC4180 y protección contra fórmulas. Los CSV son derivados y no son fuente de restauración.

El manifest registra formato/contrato/schema, origen, encoding, counts, resumen de sesiones, descriptores, tamaños y SHA-256. Los schemas y el diccionario describen los seis registros, manifest y analytics. La validación rechaza formato, contrato, schema, estructura, path traversal, entradas duplicadas/desconocidas, checksums, tamaños, JSON, registros, UUID, enums, fechas, zonas, nulabilidad, referencias y relaciones inválidas.

Límites defensivos: 64 entradas, 512 MiB de ZIP, 1 GiB expandido, 512 MiB por archivo, 250000 registros por entidad y 1 MiB por línea JSONL.

## Exportación y restauración

La exportación toma el snapshot Room dentro de una transacción y genera el ZIP después de cerrarla. El archivo se construye primero en un temporal privado, se valida y se copia al destino SAF mediante `CreateDocument`. El adaptador reabre el destino y comprueba tamaño y SHA-256.

La selección SAF usa `OpenDocument`, copia a temporal privado y valida antes de tocar datos. La restauración usa `ancla-restore-staging-<uuid>.db`, inserta en orden de dependencias, cierra/reabre y produce preview con counts y resumen seguro, sin mostrar contenido personal. Antes de reemplazar datos exige una copia de seguridad SAF previa, creada y verificada. Después elimina e inserta las seis colecciones en una única transacción lógica; nunca sustituye el archivo SQLite físicamente y no usa `REPLACE`.

Si falla la restauración final, la base principal conserva la semántica transaccional y el staging se preserva para reintento. La limpieza solo acepta nombres de staging con el prefijo exacto de Ancla y no toca otros nombres o paquetes.

## Producto y UX

Home enlaza a `Copias de seguridad`. La pantalla ofrece crear y seleccionar, advierte que el archivo no está cifrado, muestra estados de selección/validación/staging/preview/backup previo/restauración/error, exige confirmación destructiva y permite cancelar los pickers. No muestra notas, gratitud, observaciones ni texto personal en el preview.

## Validación

Todos los comandos finales terminaron con exit code `0`:

- `clean`.
- Matriz JVM y build: `test`, `:core:model:test`, `:core:domain:test`, `:core:testing:test`, `:core:backup:test`, `:core:data:test`, `:app:testDebugUnitTest`, `assembleDebug`.
- `:core:database:connectedDebugAndroidTest`: `8/8`.
- `:core:data:connectedDebugAndroidTest`: `11/11`.
- `:app:connectedDebugAndroidTest`: `44/44`.
- `installDebug`.

Los tests D7 cubren round-trip, determinismo, nulabilidad/cero/Unicode, BOM y fórmula CSV, checksum roto, referencias rotas, snapshot transaccional, staging con cierre/reapertura, restauración completa, rollback por duplicado, ViewModel, cancelación y pantalla Compose. La regresión D1-D6 quedó incluida en la matriz y verde.

Hash Room antes/después: `CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6`.

## Dispositivo, seguridad y divergencias

Dispositivo `<PRIMARY_DEVICE_SERIAL>`, modelo `<PRIMARY_ANDROID_DEVICE>`, Android 14. `/data` reportó `1.5G` disponible. Solo se inspeccionó el inventario de paquetes y solo se detuvo/abrió `bo.com.fdx.mindfulnesslocal`. El PID de Ancla arrancó sin excepciones prohibidas en logcat. No se ejecutó restauración destructiva contra la base real del dispositivo; la restauración destructiva se cubrió con fixtures sintéticos y bases de prueba dedicadas.

El manifest fusionado no contiene permisos nuevos ni providers/services/receivers propios de D7. Los componentes observados son la actividad existente y componentes AndroidX documentados. No se instaló ni actualizó software global, no se cambió PATH, SDK, registro, emulador ni cache compartida, y no se abrió, detuvo, borró, reemplazó ni modificó ninguna otra aplicación.

Divergencias y riesgos: el archivo no está cifrado; SHA-256 detecta corrupción, pero no autentica una manipulación coordinada del paquete. No hay merge, XLSX, backup automático, nube, red, cuentas ni migraciones. La próxima etapa única es D8, previa aprobación de arquitectura/producto.

## CONTEXTO PARA DEVOLVER AL CHAT DE ARQUITECTURA

Ruta: `<WORKSPACE_ROOT>`.

Devolver rama, HEAD inicial D6, los cinco hashes y mensajes, tag anotado, árbol limpio, módulos, formato ZIP, DTOs, manifest, schemas, diccionario, CSV, checksums, snapshot, SAF, staging, preview, backup previo, restauración, rollback, límites, pruebas, regresión D1-D6, hash Room, manifest Android, dispositivo, almacenamiento, aislamiento, divergencias, riesgos y D8 como siguiente paso único.
