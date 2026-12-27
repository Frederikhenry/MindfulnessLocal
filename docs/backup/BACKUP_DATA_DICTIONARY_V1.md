# Backup Data Dictionary V1

El diccionario portable se genera en `metadata/data-dictionary.json` y lista cada campo de los seis DTOs, su tipo, nulabilidad, unidad, rol de identidad y procedencia.

| Entidad | Campos | Procedencia |
| --- | --- | --- |
| MeditationSession | id, fechas, precisión temporal, zona, duraciones, técnica, estado, nota, agradecimiento, origen, timestamps, borrado y schemaVersion | ORIGINAL |
| SessionAssessment | id, sesión, momento, seis scores nullable, scaleVersion y timestamps | ORIGINAL |
| CatalogItem | id, categoría, canonicalKey, nombre, descripción, flags, sortOrder y timestamps | ORIGINAL |
| SessionObservation | id, sesión, categoría, catálogo nullable, texto nullable, principal, intensidad, origen y createdAt | ORIGINAL |
| Tag | id, nombre normalizado, nombre visible y timestamps | ORIGINAL |
| SessionTag | sesión, tag y createdAt | ORIGINAL |
| Manifest | formato, versiones, exportId, conteos, resumen, roles y descriptores | FORMAT_METADATA |
| Analytics | nombres resueltos, estado de catálogo y conteos derivados | DERIVED |

`null` no significa cero. Las unidades de duración son segundos y los scores/intensidad usan `0..10` cuando existen. Los CSV y los nombres resueltos no sustituyen el valor original JSONL.
