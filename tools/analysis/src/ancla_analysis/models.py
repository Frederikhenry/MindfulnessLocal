"""Immutable domain models for strictly read-only isolated Ancla usage analysis."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Any


EXPECTED_SQLITE_TABLES: dict[str, tuple[str, ...]] = {
    "meditation_sessions": (
        "id",
        "localDate",
        "startedAt",
        "endedAt",
        "timePrecision",
        "zoneId",
        "plannedDurationSeconds",
        "actualDurationSeconds",
        "techniqueId",
        "status",
        "shortNote",
        "gratitudeText",
        "source",
        "sourceReference",
        "createdAt",
        "updatedAt",
        "deletedAt",
        "schemaVersion",
    ),
    "session_assessments": (
        "id",
        "sessionId",
        "moment",
        "moodScore",
        "stressScore",
        "anxietyScore",
        "energyScore",
        "mentalNoiseScore",
        "focusScore",
        "scaleVersion",
        "createdAt",
        "updatedAt",
    ),
    "catalog_items": (
        "id",
        "category",
        "canonicalKey",
        "displayName",
        "description",
        "isSystem",
        "isActive",
        "sortOrder",
        "createdAt",
        "updatedAt",
    ),
    "session_observations": (
        "id",
        "sessionId",
        "category",
        "catalogItemId",
        "rawText",
        "isPrimary",
        "intensity",
        "source",
        "createdAt",
    ),
    "tags": (
        "id",
        "normalizedName",
        "displayName",
        "createdAt",
        "updatedAt",
    ),
    "session_tags": (
        "sessionId",
        "tagId",
        "createdAt",
    ),
    "legacy_import_batches": (
        "id",
        "packageId",
        "packageSha256",
        "sourceFileName",
        "sourceFileSha256",
        "sourceFormat",
        "legacyImportFormatVersion",
        "importerVersion",
        "profileId",
        "profileVersion",
        "sourceZoneId",
        "sourceSheetCount",
        "sourceRowCount",
        "newSessionCount",
        "linkedSessionCount",
        "skippedRowCount",
        "rejectedRowCount",
        "importedAt",
        "createdAt",
    ),
    "legacy_import_records": (
        "id",
        "batchId",
        "sourceReference",
        "sheetName",
        "sheetIndex",
        "excelRowNumber",
        "sourceIndexValue",
        "rowSha256",
        "rawRowJson",
        "normalizedRowJson",
        "mappingDecisionsJson",
        "warningsJson",
        "disposition",
        "sessionId",
        "createdAt",
    ),
}

EXPECTED_ROOM_IDENTITY_HASH_V2 = "a9d61f387ee5edcab05f9017d1a650a9"

ASSESSMENT_DIMENSIONS: tuple[tuple[str, str, str], ...] = (
    ("moodScore", "Ánimo", "HIGHER_BETTER"),
    ("stressScore", "Estrés", "LOWER_BETTER"),
    ("energyScore", "Energía", "HIGHER_BETTER"),
    ("anxietyScore", "Ansiedad", "LOWER_BETTER"),
    ("mentalNoiseScore", "Ruido mental", "LOWER_BETTER"),
    ("focusScore", "Enfoque", "HIGHER_BETTER"),
)


@dataclass(frozen=True)
class AnclaSnapshot:
    source_kind: str  # "sqlite_isolated" | "backup_zip"
    source_label: str  # Sanitized basename only (no full user paths)
    source_sha256: str
    schema_version: int
    data_contract_version: str
    sessions: tuple[dict[str, Any], ...]
    assessments: tuple[dict[str, Any], ...]
    catalog_items: tuple[dict[str, Any], ...]
    observations: tuple[dict[str, Any], ...]
    tags: tuple[dict[str, Any], ...]
    session_tags: tuple[dict[str, Any], ...]
    legacy_import_batches: tuple[dict[str, Any], ...]
    legacy_import_records: tuple[dict[str, Any], ...]
    canonical_sha256: str
    manifest: dict[str, Any] | None = None


@dataclass(frozen=True)
class LegacyPackageSnapshot:
    package_label: str
    package_sha256: str
    manifest: dict[str, Any]
    source_rows: tuple[dict[str, Any], ...]
    normalized_sessions: tuple[dict[str, Any], ...]
    observations: tuple[dict[str, Any], ...]
