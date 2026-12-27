"""100% synthetic test fixtures for ancla_analysis (zero real data or personal paths)."""

from __future__ import annotations

import hashlib
import json
import sqlite3
import zipfile
from dataclasses import dataclass
from pathlib import Path
from typing import Any

import pytest

from ancla_analysis.models import EXPECTED_ROOM_IDENTITY_HASH_V2
from ancla_analysis.reader import (
    LEGACY_PACKAGE_FORMAT_NAME,
    LEGACY_PACKAGE_FORMAT_VERSION,
    PORTABLE_BACKUP_DATA_CONTRACT_VERSION,
    PORTABLE_BACKUP_FORMAT_NAME,
    PORTABLE_BACKUP_FORMAT_VERSION,
    PORTABLE_BACKUP_NON_MANIFEST,
    PORTABLE_BACKUP_ROOM_SCHEMA_SHA256,
    PORTABLE_BACKUP_ROOM_SCHEMA_VERSION,
)

CANARY_SHORT_NOTE = "SECRETO_NOTA_CANARIO_XYZ_CONFIDENCIAL"
CANARY_GRATITUDE = "SECRETO_GRATITUD_CANARIO_999_PRIVADO"
CANARY_RAW_TEXT = "SECRETO_RAW_TEXT_OBS_777_PRIVADO"
CANARY_CUSTOM_TECH = "TecnicaPrivadaCanarioZeta"
CANARY_LEGACY_TECH = "TecnicaHistoricaSecretaABC"
CANARY_LEGACY_NOTE = "SECRETO_NOTA_LEGADA_OLD_555"


@dataclass(frozen=True)
class SyntheticDataset:
    db_path: Path
    backup_zip_path: Path
    legacy_zip_path: Path
    session_ids: dict[str, str]
    tech_ids: dict[str, str]


def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _build_synthetic_rows() -> dict[str, Any]:
    # Deterministic UUIDv4-style IDs (lowercase, synthetic)
    sys_tech_id = "10000000-0000-4000-8000-000000000001"
    custom_tech_id = "10000000-0000-4000-8000-000000000099"
    obs_body_id = "20000000-0000-4000-8000-000000000001"
    obs_emo_id = "20000000-0000-4000-8000-000000000002"
    obs_diff_none_id = "20000000-0000-4000-8000-000000000003"
    obs_topic_id = "20000000-0000-4000-8000-000000000004"

    catalog_items = [
        {
            "id": sys_tech_id,
            "category": "TECHNIQUE",
            "canonicalKey": "system.technique.breath_awareness",
            "displayName": "TecnicaSistemaCanario",
            "description": None,
            "isSystem": True,
            "isActive": True,
            "sortOrder": 10,
            "createdAt": "2026-08-01T12:00:00Z",
            "updatedAt": "2026-08-01T12:00:00Z",
        },
        {
            "id": custom_tech_id,
            "category": "TECHNIQUE",
            "canonicalKey": f"user.technique.{custom_tech_id}",
            "displayName": CANARY_CUSTOM_TECH,
            "description": None,
            "isSystem": False,
            "isActive": True,
            "sortOrder": 100,
            "createdAt": "2026-08-02T12:00:00Z",
            "updatedAt": "2026-08-02T12:00:00Z",
        },
        {
            "id": obs_body_id,
            "category": "BODY_SENSATION",
            "canonicalKey": "system.observation.body_sensation.calm",
            "displayName": "Calma",
            "description": None,
            "isSystem": True,
            "isActive": True,
            "sortOrder": 1010,
            "createdAt": "2026-08-01T12:00:00Z",
            "updatedAt": "2026-08-01T12:00:00Z",
        },
        {
            "id": obs_emo_id,
            "category": "EMOTION",
            "canonicalKey": "system.observation.emotion.serenity",
            "displayName": "Serenidad",
            "description": None,
            "isSystem": True,
            "isActive": True,
            "sortOrder": 6010,
            "createdAt": "2026-08-01T12:00:00Z",
            "updatedAt": "2026-08-01T12:00:00Z",
        },
        {
            "id": obs_diff_none_id,
            "category": "DISTRACTION",
            "canonicalKey": "system.observation.difficulty.none",
            "displayName": "Ninguna",
            "description": None,
            "isSystem": True,
            "isActive": True,
            "sortOrder": 7050,
            "createdAt": "2026-08-01T12:00:00Z",
            "updatedAt": "2026-08-01T12:00:00Z",
        },
        {
            "id": obs_topic_id,
            "category": "CONTEXT",
            "canonicalKey": "system.observation.mental_topic.future_plans",
            "displayName": "Planes futuros",
            "description": None,
            "isSystem": True,
            "isActive": True,
            "sortOrder": 4090,
            "createdAt": "2026-08-01T12:00:00Z",
            "updatedAt": "2026-08-01T12:00:00Z",
        },
    ]

    s1 = "30000000-0000-4000-8000-000000000001"  # DATE_TIME + both D5 + zero score + MIXED canary
    s2 = "30000000-0000-4000-8000-000000000002"  # DATE_TIME + partial D5 + all-null D5 AFTER + custom tech
    s3 = "30000000-0000-4000-8000-000000000003"  # DATE_ONLY (must be excluded from hour/slot schedules!)
    s4 = "30000000-0000-4000-8000-000000000004"  # Trashed DELETED (excluded from active metrics)
    s5 = "30000000-0000-4000-8000-000000000005"  # DATE_TIME + null techniqueId + edited later

    sessions = [
        {
            "id": s1,
            "localDate": "2026-09-01",
            "startedAt": "2026-09-02T01:00:00Z",  # 21:00 in America/La_Paz (-04:00)
            "endedAt": "2026-09-02T01:05:00Z",
            "timePrecision": "DATE_TIME",
            "zoneId": "America/La_Paz",
            "plannedDurationSeconds": None,
            "actualDurationSeconds": 300,
            "techniqueId": sys_tech_id,
            "status": "COMPLETED",
            "shortNote": f"{CANARY_SHORT_NOTE} con ñ y tilde",
            "gratitudeText": f"{CANARY_GRATITUDE} completo",
            "source": "MANUAL",
            "sourceReference": "syn-ref-session-1",
            "createdAt": "2026-09-02T01:05:00.200Z",
            "updatedAt": "2026-09-02T01:05:00.200Z",
            "deletedAt": None,
            "schemaVersion": "1.0.0",
        },
        {
            "id": s2,
            "localDate": "2026-09-02",
            "startedAt": "2026-09-02T12:00:00Z",  # 08:00 in America/La_Paz
            "endedAt": "2026-09-02T12:12:00Z",
            "timePrecision": "DATE_TIME",
            "zoneId": "America/La_Paz",
            "plannedDurationSeconds": 720,
            "actualDurationSeconds": 720,
            "techniqueId": custom_tech_id,
            "status": "COMPLETED",
            "shortNote": "Nota sintetica breve",
            "gratitudeText": None,
            "source": "MANUAL",
            "sourceReference": None,
            "createdAt": "2026-09-02T12:12:00Z",
            "updatedAt": "2026-09-02T12:12:00Z",
            "deletedAt": None,
            "schemaVersion": "1.0.0",
        },
        {
            "id": s3,
            "localDate": "2026-08-20",
            "startedAt": None,
            "endedAt": None,
            "timePrecision": "DATE_ONLY",
            "zoneId": "America/La_Paz",
            "plannedDurationSeconds": None,
            "actualDurationSeconds": 480,
            "techniqueId": sys_tech_id,
            "status": "COMPLETED",
            "shortNote": None,
            "gratitudeText": None,
            "source": "MANUAL",
            "sourceReference": None,
            "createdAt": "2026-08-20T16:00:00Z",
            "updatedAt": "2026-08-20T16:00:00Z",
            "deletedAt": None,
            "schemaVersion": "1.0.0",
        },
        {
            "id": s4,
            "localDate": "2026-08-19",
            "startedAt": "2026-08-19T14:00:00Z",
            "endedAt": "2026-08-19T14:05:00Z",
            "timePrecision": "DATE_TIME",
            "zoneId": "America/La_Paz",
            "plannedDurationSeconds": None,
            "actualDurationSeconds": 300,
            "techniqueId": sys_tech_id,
            "status": "DELETED",
            "shortNote": "Papelera no debe sumar",
            "gratitudeText": None,
            "source": "MANUAL",
            "sourceReference": None,
            "createdAt": "2026-08-19T14:05:00Z",
            "updatedAt": "2026-08-19T14:06:00Z",
            "deletedAt": "2026-08-19T14:06:00Z",
            "schemaVersion": "1.0.0",
        },
        {
            "id": s5,
            "localDate": "2026-09-03",
            "startedAt": "2026-09-04T01:00:00Z",  # 21:00 La Paz
            "endedAt": "2026-09-04T01:06:00Z",
            "timePrecision": "DATE_TIME",
            "zoneId": "America/La_Paz",
            "plannedDurationSeconds": None,
            "actualDurationSeconds": 360,
            "techniqueId": None,
            "status": "COMPLETED",
            "shortNote": None,
            "gratitudeText": None,
            "source": "RESTORE",
            "sourceReference": None,
            "createdAt": "2026-09-04T01:06:00Z",
            "updatedAt": "2026-09-04T01:10:00Z",
            "deletedAt": None,
            "schemaVersion": "1.0.0",
        },
    ]

    assessments = [
        {
            "id": "40000000-0000-4000-8000-000000000001",
            "sessionId": s1,
            "moment": "BEFORE",
            "moodScore": 0,  # Valid zero! Must NOT become null!
            "stressScore": 6,
            "anxietyScore": 0,  # Valid zero!
            "energyScore": 4,
            "mentalNoiseScore": 7,
            "focusScore": 3,
            "scaleVersion": 1,
            "createdAt": "2026-09-02T01:05:30Z",
            "updatedAt": "2026-09-02T01:05:30Z",
        },
        {
            "id": "40000000-0000-4000-8000-000000000002",
            "sessionId": s1,
            "moment": "AFTER",
            "moodScore": 4,
            "stressScore": 2,
            "anxietyScore": 0,  # Valid zero!
            "energyScore": 7,
            "mentalNoiseScore": 3,
            "focusScore": 8,
            "scaleVersion": 1,
            "createdAt": "2026-09-02T01:06:00Z",
            "updatedAt": "2026-09-02T01:06:00Z",
        },
        {
            "id": "40000000-0000-4000-8000-000000000003",
            "sessionId": s2,
            "moment": "BEFORE",
            "moodScore": 5,
            "stressScore": None,
            "anxietyScore": None,
            "energyScore": None,
            "mentalNoiseScore": None,
            "focusScore": None,
            "scaleVersion": 1,
            "createdAt": "2026-09-02T12:13:00Z",
            "updatedAt": "2026-09-02T12:13:00Z",
        },
        {
            "id": "40000000-0000-4000-8000-000000000004",
            "sessionId": s2,
            "moment": "AFTER",
            "moodScore": None,
            "stressScore": None,
            "anxietyScore": None,
            "energyScore": None,
            "mentalNoiseScore": None,
            "focusScore": None,  # Preserved all-null row!
            "scaleVersion": 1,
            "createdAt": "2026-09-02T12:13:30Z",
            "updatedAt": "2026-09-02T12:13:30Z",
        },
    ]

    observations = [
        {
            "id": "50000000-0000-4000-8000-000000000001",
            "sessionId": s1,
            "category": "BODY_SENSATION",
            "catalogItemId": obs_body_id,
            "rawText": None,
            "isPrimary": False,
            "intensity": None,
            "source": "MANUAL",
            "createdAt": "2026-09-02T01:05:00.200Z",
        },
        {
            "id": "50000000-0000-4000-8000-000000000002",
            "sessionId": s1,
            "category": "CONTEXT",
            "catalogItemId": obs_topic_id,
            "rawText": CANARY_RAW_TEXT,
            "isPrimary": True,
            "intensity": 6,
            "source": "MANUAL",
            "createdAt": "2026-09-02T01:05:00.200Z",
        },
        {
            "id": "50000000-0000-4000-8000-000000000003",
            "sessionId": s2,
            "category": "EMOTION",
            "catalogItemId": None,
            "rawText": "Libre sin catalogo",
            "isPrimary": False,
            "intensity": None,
            "source": "MANUAL",
            "createdAt": "2026-09-02T12:12:00Z",
        },
    ]

    return {
        "sessions": sessions,
        "assessments": assessments,
        "catalog_items": catalog_items,
        "observations": observations,
        "tags": [],
        "session_tags": [],
        "ids": {"s1": s1, "s2": s2, "s3": s3, "s4": s4, "s5": s5},
        "tech_ids": {"sys": sys_tech_id, "custom": custom_tech_id},
    }


def _create_room_v2_sqlite(db_path: Path, data: dict[str, Any]) -> None:
    conn = sqlite3.connect(db_path)
    cur = conn.cursor()
    cur.executescript(
        """
        PRAGMA user_version = 2;
        PRAGMA foreign_keys = ON;
        CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT);
        INSERT INTO room_master_table VALUES (42, 'a9d61f387ee5edcab05f9017d1a650a9');

        CREATE TABLE catalog_items (
            id TEXT NOT NULL PRIMARY KEY,
            category TEXT NOT NULL,
            canonicalKey TEXT NOT NULL,
            displayName TEXT NOT NULL,
            description TEXT,
            isSystem INTEGER NOT NULL,
            isActive INTEGER NOT NULL,
            sortOrder INTEGER NOT NULL,
            createdAt TEXT NOT NULL,
            updatedAt TEXT NOT NULL
        );

        CREATE TABLE meditation_sessions (
            id TEXT NOT NULL PRIMARY KEY,
            localDate TEXT NOT NULL,
            startedAt TEXT,
            endedAt TEXT,
            timePrecision TEXT NOT NULL,
            zoneId TEXT NOT NULL,
            plannedDurationSeconds INTEGER,
            actualDurationSeconds INTEGER,
            techniqueId TEXT,
            status TEXT NOT NULL,
            shortNote TEXT,
            gratitudeText TEXT,
            source TEXT NOT NULL,
            sourceReference TEXT,
            createdAt TEXT NOT NULL,
            updatedAt TEXT NOT NULL,
            deletedAt TEXT,
            schemaVersion TEXT NOT NULL,
            FOREIGN KEY(techniqueId) REFERENCES catalog_items(id)
        );

        CREATE TABLE session_assessments (
            id TEXT NOT NULL PRIMARY KEY,
            sessionId TEXT NOT NULL,
            moment TEXT NOT NULL,
            moodScore INTEGER,
            stressScore INTEGER,
            anxietyScore INTEGER,
            energyScore INTEGER,
            mentalNoiseScore INTEGER,
            focusScore INTEGER,
            scaleVersion INTEGER NOT NULL,
            createdAt TEXT NOT NULL,
            updatedAt TEXT NOT NULL,
            FOREIGN KEY(sessionId) REFERENCES meditation_sessions(id) ON DELETE CASCADE
        );

        CREATE TABLE session_observations (
            id TEXT NOT NULL PRIMARY KEY,
            sessionId TEXT NOT NULL,
            category TEXT NOT NULL,
            catalogItemId TEXT,
            rawText TEXT,
            isPrimary INTEGER NOT NULL,
            intensity INTEGER,
            source TEXT NOT NULL,
            createdAt TEXT NOT NULL,
            FOREIGN KEY(sessionId) REFERENCES meditation_sessions(id) ON DELETE CASCADE,
            FOREIGN KEY(catalogItemId) REFERENCES catalog_items(id)
        );

        CREATE TABLE tags (
            id TEXT NOT NULL PRIMARY KEY,
            normalizedName TEXT NOT NULL,
            displayName TEXT NOT NULL,
            createdAt TEXT NOT NULL,
            updatedAt TEXT NOT NULL
        );

        CREATE TABLE session_tags (
            sessionId TEXT NOT NULL,
            tagId TEXT NOT NULL,
            createdAt TEXT NOT NULL,
            PRIMARY KEY(sessionId, tagId),
            FOREIGN KEY(sessionId) REFERENCES meditation_sessions(id) ON DELETE CASCADE,
            FOREIGN KEY(tagId) REFERENCES tags(id) ON DELETE CASCADE
        );

        CREATE TABLE legacy_import_batches (
            id TEXT NOT NULL PRIMARY KEY,
            packageId TEXT NOT NULL,
            packageSha256 TEXT NOT NULL,
            sourceFileName TEXT NOT NULL,
            sourceFileSha256 TEXT NOT NULL,
            sourceFormat TEXT NOT NULL,
            legacyImportFormatVersion INTEGER NOT NULL,
            importerVersion TEXT NOT NULL,
            profileId TEXT NOT NULL,
            profileVersion INTEGER NOT NULL,
            sourceZoneId TEXT NOT NULL,
            sourceSheetCount INTEGER NOT NULL,
            sourceRowCount INTEGER NOT NULL,
            newSessionCount INTEGER NOT NULL,
            linkedSessionCount INTEGER NOT NULL,
            skippedRowCount INTEGER NOT NULL,
            rejectedRowCount INTEGER NOT NULL,
            importedAt TEXT NOT NULL,
            createdAt TEXT NOT NULL
        );

        CREATE TABLE legacy_import_records (
            id TEXT NOT NULL PRIMARY KEY,
            batchId TEXT NOT NULL,
            sourceReference TEXT NOT NULL,
            sheetName TEXT NOT NULL,
            sheetIndex INTEGER NOT NULL,
            excelRowNumber INTEGER NOT NULL,
            sourceIndexValue TEXT,
            rowSha256 TEXT NOT NULL,
            rawRowJson TEXT NOT NULL,
            normalizedRowJson TEXT NOT NULL,
            mappingDecisionsJson TEXT NOT NULL,
            warningsJson TEXT NOT NULL,
            disposition TEXT NOT NULL,
            sessionId TEXT,
            createdAt TEXT NOT NULL,
            FOREIGN KEY(batchId) REFERENCES legacy_import_batches(id) ON DELETE CASCADE,
            FOREIGN KEY(sessionId) REFERENCES meditation_sessions(id) ON DELETE SET NULL
        );
        """
    )

    for c in data["catalog_items"]:
        cur.execute(
            "INSERT INTO catalog_items VALUES (?,?,?,?,?,?,?,?,?,?)",
            (
                c["id"],
                c["category"],
                c["canonicalKey"],
                c["displayName"],
                c["description"],
                1 if c["isSystem"] else 0,
                1 if c["isActive"] else 0,
                c["sortOrder"],
                c["createdAt"],
                c["updatedAt"],
            ),
        )
    for s in data["sessions"]:
        cur.execute(
            "INSERT INTO meditation_sessions VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            (
                s["id"],
                s["localDate"],
                s["startedAt"],
                s["endedAt"],
                s["timePrecision"],
                s["zoneId"],
                s["plannedDurationSeconds"],
                s["actualDurationSeconds"],
                s["techniqueId"],
                s["status"],
                s["shortNote"],
                s["gratitudeText"],
                s["source"],
                s["sourceReference"],
                s["createdAt"],
                s["updatedAt"],
                s["deletedAt"],
                s["schemaVersion"],
            ),
        )
    for a in data["assessments"]:
        cur.execute(
            "INSERT INTO session_assessments VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
            (
                a["id"],
                a["sessionId"],
                a["moment"],
                a["moodScore"],
                a["stressScore"],
                a["anxietyScore"],
                a["energyScore"],
                a["mentalNoiseScore"],
                a["focusScore"],
                a["scaleVersion"],
                a["createdAt"],
                a["updatedAt"],
            ),
        )
    for o in data["observations"]:
        cur.execute(
            "INSERT INTO session_observations VALUES (?,?,?,?,?,?,?,?,?)",
            (
                o["id"],
                o["sessionId"],
                o["category"],
                o["catalogItemId"],
                o["rawText"],
                1 if o["isPrimary"] else 0,
                o["intensity"],
                o["source"],
                o["createdAt"],
            ),
        )
    conn.commit()
    conn.close()


def _create_portable_d7_zip(zip_path: Path, data: dict[str, Any]) -> None:
    entries: dict[str, bytes] = {}
    jsonl_map = {
        "data/meditation_sessions.jsonl": sorted(data["sessions"], key=lambda r: r["id"]),
        "data/session_assessments.jsonl": sorted(data["assessments"], key=lambda r: (r["sessionId"], r["moment"], r["id"])),
        "data/catalog_items.jsonl": sorted(data["catalog_items"], key=lambda r: (r["category"], r["canonicalKey"], r["id"])),
        "data/session_observations.jsonl": sorted(data["observations"], key=lambda r: (r["sessionId"], r["category"], r["id"])),
        "data/tags.jsonl": [],
        "data/session_tags.jsonl": [],
    }
    file_descs: list[dict[str, Any]] = []
    for rel in PORTABLE_BACKUP_NON_MANIFEST:
        if rel in jsonl_map:
            rows = jsonl_map[rel]
            body = "".join(json.dumps(r, ensure_ascii=False, separators=(",", ":")) + "\n" for r in rows).encode("utf-8")
            entries[rel] = body
            file_descs.append(
                {
                    "relativePath": rel,
                    "mediaType": "application/jsonl",
                    "byteSize": len(body),
                    "sha256": _sha256_bytes(body),
                    "recordCount": len(rows),
                    "category": "CANONICAL_DATA",
                }
            )
        else:
            body = b"{}\n" if rel.endswith(".json") else b"synthetic\n"
            entries[rel] = body
            file_descs.append(
                {
                    "relativePath": rel,
                    "mediaType": "text/plain",
                    "byteSize": len(body),
                    "sha256": _sha256_bytes(body),
                    "recordCount": None,
                    "category": "ANALYTICS" if rel.startswith("analytics/") else ("SCHEMA" if rel.startswith("schemas/") else "METADATA"),
                }
            )

    manifest = {
        "formatName": PORTABLE_BACKUP_FORMAT_NAME,
        "backupFormatVersion": PORTABLE_BACKUP_FORMAT_VERSION,
        "dataContractVersion": PORTABLE_BACKUP_DATA_CONTRACT_VERSION,
        "roomSchemaVersion": PORTABLE_BACKUP_ROOM_SCHEMA_VERSION,
        "roomSchemaSha256": PORTABLE_BACKUP_ROOM_SCHEMA_SHA256,
        "exportId": "90000000-0000-4000-8000-000000000001",
        "createdAt": "2026-09-05T12:00:00Z",
        "counts": {
            "meditationSessions": len(data["sessions"]),
            "sessionAssessments": len(data["assessments"]),
            "catalogItems": len(data["catalog_items"]),
            "sessionObservations": len(data["observations"]),
            "tags": 0,
            "sessionTags": 0,
        },
        "files": file_descs,
    }
    entries["manifest.json"] = (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")

    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("manifest.json", entries["manifest.json"])
        for rel in PORTABLE_BACKUP_NON_MANIFEST:
            zf.writestr(rel, entries[rel])


def _create_synthetic_legacy_zip(zip_path: Path) -> None:
    rows = [
        # Row 2: already imported by sourceReference ("syn-ref-session-1") -> ALREADY_IMPORTED
        {
            "sheet_index": 0,
            "sheet_name": "Meditaciones",
            "excel_row_number": 2,
            "source_reference": "syn-ref-session-1",
            "cells": [
                {"column_name": "Fecha", "parsed_value": "2026-09-01 21:00:00"},
                {"column_name": "Duracion", "parsed_value": "5"},
                {"column_name": "Tipo de meditacion", "parsed_value": "TecnicaSistemaCanario"},
            ],
        },
        # Row 3: semantic duplicate (same localDate 2026-09-02 & duration 720s, diff sourceReference)
        {
            "sheet_index": 0,
            "sheet_name": "Meditaciones",
            "excel_row_number": 3,
            "source_reference": "syn-legacy-ref-3",
            "cells": [
                {"column_name": "Fecha", "parsed_value": "2026-09-02 09:00:00"},
                {"column_name": "Duracion", "parsed_value": "12"},
                {"column_name": "Tipo de meditacion", "parsed_value": "TecnicaSistemaCanario"},
            ],
        },
        # Row 4: new safe row with ambiguous 00:00 midnight & unmapped private tech & ignored "Ninguna"
        {
            "sheet_index": 0,
            "sheet_name": "Meditaciones",
            "excel_row_number": 4,
            "source_reference": "syn-legacy-ref-4",
            "cells": [
                {"column_name": "Fecha", "parsed_value": "2025-05-10 00:00:00"},
                {"column_name": "Duracion", "parsed_value": "10"},
                {"column_name": "Tipo de meditacion", "parsed_value": CANARY_LEGACY_TECH},
                {"column_name": "Sensaciones", "parsed_value": "Calma"},
                {"column_name": "Dificultades", "parsed_value": "Ninguna"},
                {"column_name": "Nota", "parsed_value": CANARY_LEGACY_NOTE},
            ],
        },
        # Row 5: invalid missing duration -> blocked
        {
            "sheet_index": 0,
            "sheet_name": "Meditaciones",
            "excel_row_number": 5,
            "source_reference": "syn-legacy-ref-5",
            "cells": [
                {"column_name": "Fecha", "parsed_value": "2025-05-11 00:00:00"},
                {"column_name": "Duracion", "parsed_value": ""},
                {"column_name": "Tipo de meditacion", "parsed_value": CANARY_LEGACY_TECH},
            ],
        },
    ]
    issues = [
        {"sheet_name": "Meditaciones", "excel_row_number": 4, "code": "AMBIGUOUS_MIDNIGHT"},
        {"sheet_name": "Meditaciones", "excel_row_number": 5, "code": "MISSING_DURATION"},
    ]
    subfiles = {
        "source/source_rows.jsonl": "".join(json.dumps(r) + "\n" for r in rows).encode("utf-8"),
        "analysis/issues.jsonl": "".join(json.dumps(i) + "\n" for i in issues).encode("utf-8"),
        "analysis/summary.json": b"{}",
        "analysis/distinct_values.json": b"{}",
        "profiles/applied_profile.json": b"{}",
    }
    manifest = {
        "formatName": LEGACY_PACKAGE_FORMAT_NAME,
        "legacyImportFormatVersion": LEGACY_PACKAGE_FORMAT_VERSION,
        "packageId": "80000000-0000-4000-8000-000000000001",
        "sourceZoneId": "America/La_Paz",
        "files": [
            {"relativePath": k, "byteSize": len(v), "sha256": _sha256_bytes(v)}
            for k, v in subfiles.items()
        ],
    }
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("manifest.json", json.dumps(manifest).encode("utf-8"))
        for k, v in subfiles.items():
            zf.writestr(k, v)


@pytest.fixture
def synthetic_dataset(tmp_path: Path) -> SyntheticDataset:
    data = _build_synthetic_rows()
    db_path = tmp_path / "synthetic_restored.db"
    backup_zip_path = tmp_path / "synthetic_d7_backup.zip"
    legacy_zip_path = tmp_path / "synthetic_legacy_pkg.zip"
    _create_room_v2_sqlite(db_path, data)
    _create_portable_d7_zip(backup_zip_path, data)
    _create_synthetic_legacy_zip(legacy_zip_path)
    return SyntheticDataset(
        db_path=db_path,
        backup_zip_path=backup_zip_path,
        legacy_zip_path=legacy_zip_path,
        session_ids=data["ids"],
        tech_ids=data["tech_ids"],
    )
