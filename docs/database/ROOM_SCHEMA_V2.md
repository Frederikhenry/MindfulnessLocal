# Room Schema V2

Schema file:

```text
core/database/schemas/bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/2.json
```

Database:

- Name: `ancla.db`
- Version: `2`
- Room class: `bo.com.fdx.mindfulnesslocal.database.AnclaDatabase`
- Identity hash: `a9d61f387ee5edcab05f9017d1a650a9`
- Migration: `MIGRATION_1_2` from version 1 to 2.

## Tablas Preservadas de Schema V1

1. `meditation_sessions`
2. `session_assessments`
3. `catalog_items`
4. `session_observations`
5. `tags`
6. `session_tags`

## Tablas Nuevas en Schema V2 (Procedencia de Importación)

### `legacy_import_batches`

Almacena metadatos y conteos de lotes de importación histórica ejecutados:

- `id`: TEXT NOT NULL (Primary Key, UUID)
- `packageId`: TEXT NOT NULL (Índice único)
- `packageSha256`: TEXT NOT NULL
- `sourceFileName`: TEXT NOT NULL
- `sourceFileSha256`: TEXT NOT NULL (Índice)
- `sourceFormat`: TEXT NOT NULL
- `legacyImportFormatVersion`: INTEGER NOT NULL
- `importerVersion`: TEXT NOT NULL
- `profileId`: TEXT NOT NULL
- `profileVersion`: INTEGER NOT NULL
- `sourceZoneId`: TEXT NOT NULL
- `sourceSheetCount`: INTEGER NOT NULL
- `sourceRowCount`: INTEGER NOT NULL
- `newSessionCount`: INTEGER NOT NULL
- `linkedSessionCount`: INTEGER NOT NULL
- `skippedRowCount`: INTEGER NOT NULL
- `rejectedRowCount`: INTEGER NOT NULL
- `importedAt`: TEXT NOT NULL
- `createdAt`: TEXT NOT NULL

### `legacy_import_records`

Almacena la trazabilidad fila por fila de cada registro procesado en un lote:

- `id`: TEXT NOT NULL (Primary Key, UUID)
- `batchId`: TEXT NOT NULL (Foreign Key a `legacy_import_batches` con `ON DELETE CASCADE`, Índice)
- `sourceReference`: TEXT NOT NULL (Índice único: `legacy-xlsx:<fileSha256>:<sheetIndex>:<rowNumber>`)
- `sheetName`: TEXT NOT NULL
- `sheetIndex`: INTEGER NOT NULL
- `excelRowNumber`: INTEGER NOT NULL
- `sourceIndexValue`: TEXT NULL
- `rowSha256`: TEXT NOT NULL
- `rawRowJson`: TEXT NULL
- `normalizedRowJson`: TEXT NULL
- `mappingDecisionsJson`: TEXT NULL
- `warningsJson`: TEXT NULL
- `disposition`: TEXT NOT NULL (`IMPORTED_NEW`, `LINKED_EXISTING`, `SKIPPED_BY_USER`, `REJECTED_INVALID`, `ALREADY_IMPORTED`)
- `sessionId`: TEXT NULL (Foreign Key a `meditation_sessions` con `ON DELETE SET NULL`, Índice)
- `createdAt`: TEXT NOT NULL

## Trigger

```sql
CREATE TRIGGER IF NOT EXISTS delete_legacy_import_payload_after_session_purge
AFTER DELETE ON meditation_sessions
BEGIN
    DELETE FROM legacy_import_records WHERE sessionId = OLD.id;
END
```
