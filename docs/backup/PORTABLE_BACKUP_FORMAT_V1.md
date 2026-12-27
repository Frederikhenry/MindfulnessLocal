# Portable Backup Format V1

## Alcance

D7 define un ZIP portátil sin cifrar para Ancla. La fuente de restauración son únicamente `manifest.json`, `data/*.jsonl`, `schemas/*` y `metadata/*`. Los CSV son derivados para análisis humano y nunca se usan para restaurar.

## Estructura

```text
manifest.json
data/meditation_sessions.jsonl
data/session_assessments.jsonl
data/catalog_items.jsonl
data/session_observations.jsonl
data/tags.jsonl
data/session_tags.jsonl
analytics/sessions.csv
analytics/assessments.csv
analytics/observations.csv
analytics/catalog_items.csv
analytics/tags.csv
schemas/*.schema.json
metadata/data-dictionary.json
metadata/README.txt
```

Los DTOs `BackupMeditationSessionV1`, `BackupSessionAssessmentV1`, `BackupCatalogItemV1`, `BackupSessionObservationV1`, `BackupTagV1` y `BackupSessionTagV1` son independientes de los modelos de contrato y de las entidades Room. Conservan IDs, nulabilidad, segundos, instantes, zona IANA, enums persistentes, `deletedAt`, procedencia y soft delete.

## Codificación y orden

Los JSONL son UTF-8, un objeto compacto por línea, con `explicitNulls`, defaults codificados y salto LF. El orden es determinista: sesiones por ID; assessments por sesión, momento e ID; catálogos por categoría, clave canónica e ID; observaciones por sesión, categoría e ID; tags por nombre normalizado e ID; relaciones por sesión y tag.

Los CSV son UTF-8 con BOM, RFC 4180 y CRLF. Se escapan comas, comillas y saltos de línea. Los campos derivados que comienzan con `=`, `+`, `-` o `@` reciben prefijo de apóstrofo; el JSONL conserva el texto original.

## Manifest y checksums

El manifest identifica formato `Ancla Portable Backup`, versión `1`, exportación, zona, aplicación, contrato `1.0.0`, Room `1`, hash Room validado, conteos, resumen de sesiones y descriptor SHA-256 de cada archivo distinto del manifest. SHA-256 detecta corrupción, pero no autentica una alteración maliciosa coordinada del paquete completo.

## Límites v1

64 entradas ZIP, 512 MiB de ZIP, 1 GiB descomprimido, 512 MiB por archivo, 250000 registros por entidad y 1 MiB por línea JSONL. Se rechazan entradas desconocidas, duplicadas, traversal, ZIP vacío, ratios sospechosos, JSON inválido, líneas vacías, IDs duplicados y referencias rotas.

## Restauración

El paquete se copia a almacenamiento privado, se valida, se carga en `ancla-restore-staging-<uuid>.db`, se cierra, se reabre y se compara antes del preview. La restauración productiva borra e inserta filas dentro de una sola transacción Room, en orden de foreign keys, sin reemplazar físicamente `ancla.db` y sin `REPLACE`. Antes exige un backup SAF verificado del estado actual.

El ZIP no incluye SQLite, WAL, SHM, preferencias, caché, logs, APK, rutas locales, serial del dispositivo, IMEI, cuentas, red ni datos de otras aplicaciones.
