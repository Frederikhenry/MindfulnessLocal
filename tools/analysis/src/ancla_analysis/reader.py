"""Strictly read-only readers and schema/contract validators for Ancla datasets."""

from __future__ import annotations

import hashlib
import json
import sqlite3
import uuid
import zipfile
from pathlib import Path
from typing import Any

from .errors import BackupValidationError, SchemaValidationError
from .models import (
    EXPECTED_ROOM_IDENTITY_HASH_V2,
    EXPECTED_SQLITE_TABLES,
    AnclaSnapshot,
    LegacyPackageSnapshot,
)

PORTABLE_BACKUP_FORMAT_NAME = "Ancla Portable Backup"
PORTABLE_BACKUP_FORMAT_VERSION = 1
PORTABLE_BACKUP_DATA_CONTRACT_VERSION = "1.0.0"
PORTABLE_BACKUP_ROOM_SCHEMA_VERSION = 1
PORTABLE_BACKUP_ROOM_SCHEMA_SHA256 = "CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6"

PORTABLE_BACKUP_NON_MANIFEST = (
    "data/meditation_sessions.jsonl",
    "data/session_assessments.jsonl",
    "data/catalog_items.jsonl",
    "data/session_observations.jsonl",
    "data/tags.jsonl",
    "data/session_tags.jsonl",
    "analytics/sessions.csv",
    "analytics/assessments.csv",
    "analytics/observations.csv",
    "analytics/catalog_items.csv",
    "analytics/tags.csv",
    "schemas/manifest.schema.json",
    "schemas/meditation_sessions.schema.json",
    "schemas/session_assessments.schema.json",
    "schemas/catalog_items.schema.json",
    "schemas/session_observations.schema.json",
    "schemas/tags.schema.json",
    "schemas/session_tags.schema.json",
    "metadata/data-dictionary.json",
    "metadata/README.txt",
)

LEGACY_PACKAGE_FORMAT_NAME = "Ancla Legacy Import Package"
LEGACY_PACKAGE_FORMAT_VERSION = 1


def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest()


def _canonical_domain_sha256(
    sessions: tuple[dict[str, Any], ...],
    assessments: tuple[dict[str, Any], ...],
    catalog_items: tuple[dict[str, Any], ...],
    observations: tuple[dict[str, Any], ...],
    tags: tuple[dict[str, Any], ...],
    session_tags: tuple[dict[str, Any], ...],
) -> str:
    payload = {
        "meditationSessions": list(sessions),
        "sessionAssessments": list(assessments),
        "catalogItems": list(catalog_items),
        "sessionObservations": list(observations),
        "tags": list(tags),
        "sessionTags": list(session_tags),
    }
    encoded = json.dumps(payload, ensure_ascii=False, separators=(",", ":"), sort_keys=True).encode("utf-8")
    return hashlib.sha256(encoded).hexdigest()


def _canonical_sort(
    sessions: list[dict[str, Any]],
    assessments: list[dict[str, Any]],
    catalog_items: list[dict[str, Any]],
    observations: list[dict[str, Any]],
    tags: list[dict[str, Any]],
    session_tags: list[dict[str, Any]],
) -> tuple[
    tuple[dict[str, Any], ...],
    tuple[dict[str, Any], ...],
    tuple[dict[str, Any], ...],
    tuple[dict[str, Any], ...],
    tuple[dict[str, Any], ...],
    tuple[dict[str, Any], ...],
]:
    return (
        tuple(sorted(sessions, key=lambda r: r["id"])),
        tuple(sorted(assessments, key=lambda r: (r["sessionId"], r["moment"], r["id"]))),
        tuple(sorted(catalog_items, key=lambda r: (r["category"], r["canonicalKey"], r["id"]))),
        tuple(sorted(observations, key=lambda r: (r["sessionId"], r["category"], r["id"]))),
        tuple(sorted(tags, key=lambda r: (r["normalizedName"], r["id"]))),
        tuple(sorted(session_tags, key=lambda r: (r["sessionId"], r["tagId"]))),
    )


def _check_uuid(value: str, err_cls: type[Exception]) -> None:
    try:
        parsed = uuid.UUID(value)
    except Exception as exc:
        raise err_cls(f"Invalid UUID: {value!r}") from exc
    if str(parsed) != value or value != value.lower():
        raise err_cls(f"Non-canonical UUID: {value!r}")


def load_from_sqlite(db_path: Path, expected_schema_version: int = 2) -> AnclaSnapshot:
    resolved = db_path.resolve()
    if not resolved.is_file():
        raise SchemaValidationError(f"SQLite file does not exist: {resolved.name}")
    with resolved.open("rb") as f:
        header = f.read(16)
    if header != b"SQLite format 3\x00":
        raise SchemaValidationError(f"Not a valid SQLite 3 database header: {resolved.name}")

    source_sha = _sha256_file(resolved)
    uri = f"file:{resolved.as_posix()}?mode=ro"
    try:
        conn = sqlite3.connect(uri, uri=True)
    except sqlite3.Error as exc:
        raise SchemaValidationError(f"Cannot open SQLite database read-only: {exc}") from exc

    try:
        conn.row_factory = sqlite3.Row
        cur = conn.cursor()

        # Verify schema version
        user_ver = cur.execute("PRAGMA user_version").fetchone()[0]
        if int(user_ver) != expected_schema_version:
            raise SchemaValidationError(
                f"Unexpected SQLite user_version={user_ver}; expected {expected_schema_version}."
            )

        # Verify SQLite structural integrity
        integrity = cur.execute("PRAGMA integrity_check").fetchone()[0]
        if str(integrity).lower() != "ok":
            raise SchemaValidationError(f"SQLite integrity_check failed: {integrity}")

        # Verify foreign keys (check table structure & orphaned rows)
        cur.execute("PRAGMA foreign_keys = ON")
        fk_rows = cur.execute("PRAGMA foreign_key_check").fetchall()
        if fk_rows:
            raise SchemaValidationError(f"Foreign key violations detected: {len(fk_rows)}")

        # Verify tables & columns match Schema v2 strictly
        existing_tables = {
            row[0]
            for row in cur.execute("SELECT name FROM sqlite_master WHERE type='table'").fetchall()
        }
        for table_name, expected_cols in EXPECTED_SQLITE_TABLES.items():
            if table_name not in existing_tables:
                raise SchemaValidationError(f"Missing expected table: {table_name}")
            actual_cols = [row["name"] for row in cur.execute(f"PRAGMA table_info({table_name})").fetchall()]
            if set(actual_cols) != set(expected_cols):
                raise SchemaValidationError(
                    f"Unexpected columns in table {table_name}: got {actual_cols}, expected {list(expected_cols)}"
                )

        if "room_master_table" in existing_tables:
            row = cur.execute("SELECT identity_hash FROM room_master_table WHERE id=42").fetchone()
            if row is not None and row[0] != EXPECTED_ROOM_IDENTITY_HASH_V2:
                raise SchemaValidationError(
                    f"Unexpected Room identity_hash: {row[0]} != {EXPECTED_ROOM_IDENTITY_HASH_V2}"
                )

        def fetch_dicts(table: str) -> list[dict[str, Any]]:
            return [dict(r) for r in cur.execute(f"SELECT * FROM {table}").fetchall()]

        sessions_raw = fetch_dicts("meditation_sessions")
        assessments_raw = fetch_dicts("session_assessments")
        catalog_raw = fetch_dicts("catalog_items")
        observations_raw = fetch_dicts("session_observations")
        tags_raw = fetch_dicts("tags")
        session_tags_raw = fetch_dicts("session_tags")
        batches_raw = fetch_dicts("legacy_import_batches")
        records_raw = fetch_dicts("legacy_import_records")
    finally:
        conn.close()

    for row in catalog_raw:
        row["isSystem"] = bool(row["isSystem"])
        row["isActive"] = bool(row["isActive"])
    for row in observations_raw:
        row["isPrimary"] = bool(row["isPrimary"])

    s, a, c, o, t, st = _canonical_sort(
        sessions_raw,
        assessments_raw,
        catalog_raw,
        observations_raw,
        tags_raw,
        session_tags_raw,
    )
    canonical_sha = _canonical_domain_sha256(s, a, c, o, t, st)

    return AnclaSnapshot(
        source_kind="sqlite_isolated",
        source_label=resolved.name,
        source_sha256=source_sha,
        schema_version=expected_schema_version,
        data_contract_version=PORTABLE_BACKUP_DATA_CONTRACT_VERSION,
        sessions=s,
        assessments=a,
        catalog_items=c,
        observations=o,
        tags=t,
        session_tags=st,
        legacy_import_batches=tuple(sorted(batches_raw, key=lambda r: r["id"])),
        legacy_import_records=tuple(sorted(records_raw, key=lambda r: r["id"])),
        canonical_sha256=canonical_sha,
        manifest=None,
    )


def load_from_backup_zip(zip_path: Path) -> AnclaSnapshot:
    resolved = zip_path.resolve()
    if not resolved.is_file() or resolved.suffix.lower() != ".zip":
        raise BackupValidationError(f"Not a backup ZIP file: {resolved.name}")
    raw_bytes = resolved.read_bytes()
    if raw_bytes[:4] != b"PK\x03\x04":
        raise BackupValidationError("Invalid ZIP magic header.")
    source_sha = _sha256_bytes(raw_bytes)

    try:
        zf = zipfile.ZipFile(resolved, "r")
    except zipfile.BadZipFile as exc:
        raise BackupValidationError(f"Corrupt ZIP archive: {exc}") from exc

    with zf:
        if zf.testzip() is not None:
            raise BackupValidationError("ZIP CRC check failed.")
        names = zf.namelist()
        expected = {"manifest.json", *PORTABLE_BACKUP_NON_MANIFEST}
        if len(names) != len(set(names)) or set(names) != expected:
            raise BackupValidationError("Backup ZIP entries do not match D7 v1 specification.")
        if any(
            n.startswith(("/", "\\")) or "\\" in n or "../" in n or "//" in n or n.endswith("/")
            for n in names
        ):
            raise BackupValidationError("Unsafe path detected inside ZIP.")

        manifest = json.loads(zf.read("manifest.json").decode("utf-8"))
        if (
            manifest.get("formatName") != PORTABLE_BACKUP_FORMAT_NAME
            or manifest.get("backupFormatVersion") != PORTABLE_BACKUP_FORMAT_VERSION
        ):
            raise BackupValidationError("Unsupported portable backup format.")
        if manifest.get("dataContractVersion") != PORTABLE_BACKUP_DATA_CONTRACT_VERSION:
            raise BackupValidationError(
                f"Unsupported data contract version: {manifest.get('dataContractVersion')!r}"
            )
        if (
            manifest.get("roomSchemaVersion") != PORTABLE_BACKUP_ROOM_SCHEMA_VERSION
            or manifest.get("roomSchemaSha256") != PORTABLE_BACKUP_ROOM_SCHEMA_SHA256
        ):
            raise BackupValidationError("Unsupported backup schema declaration.")

        files = {item["relativePath"]: item for item in manifest.get("files", [])}
        if set(files) != set(PORTABLE_BACKUP_NON_MANIFEST):
            raise BackupValidationError("Manifest file descriptors mismatch.")
        for rel, desc in files.items():
            payload = zf.read(rel)
            if len(payload) != desc.get("byteSize") or _sha256_bytes(payload) != desc.get("sha256"):
                raise BackupValidationError(f"Checksum or size mismatch for {rel}")

        def read_jsonl(rel: str) -> list[dict[str, Any]]:
            txt = zf.read(rel).decode("utf-8")
            rows = [json.loads(line) for line in txt.splitlines() if line]
            if files[rel].get("recordCount") != len(rows):
                raise BackupValidationError(f"Record count mismatch for {rel}")
            return rows

        sessions_raw = read_jsonl("data/meditation_sessions.jsonl")
        assessments_raw = read_jsonl("data/session_assessments.jsonl")
        catalog_raw = read_jsonl("data/catalog_items.jsonl")
        observations_raw = read_jsonl("data/session_observations.jsonl")
        tags_raw = read_jsonl("data/tags.jsonl")
        session_tags_raw = read_jsonl("data/session_tags.jsonl")

    s, a, c, o, t, st = _canonical_sort(
        sessions_raw,
        assessments_raw,
        catalog_raw,
        observations_raw,
        tags_raw,
        session_tags_raw,
    )
    counts = manifest.get("counts", {})
    if counts != {
        "meditationSessions": len(s),
        "sessionAssessments": len(a),
        "catalogItems": len(c),
        "sessionObservations": len(o),
        "tags": len(t),
        "sessionTags": len(st),
    }:
        raise BackupValidationError("Manifest counts mismatch.")

    for row in s:
        _check_uuid(row["id"], BackupValidationError)
        if row.get("techniqueId") is not None:
            _check_uuid(row["techniqueId"], BackupValidationError)

    canonical_sha = _canonical_domain_sha256(s, a, c, o, t, st)
    return AnclaSnapshot(
        source_kind="backup_zip",
        source_label=resolved.name,
        source_sha256=source_sha,
        schema_version=int(manifest["roomSchemaVersion"]),
        data_contract_version=str(manifest["dataContractVersion"]),
        sessions=s,
        assessments=a,
        catalog_items=c,
        observations=o,
        tags=t,
        session_tags=st,
        legacy_import_batches=(),
        legacy_import_records=(),
        canonical_sha256=canonical_sha,
        manifest=manifest,
    )


def load_legacy_package_zip(zip_path: Path) -> LegacyPackageSnapshot:
    resolved = zip_path.resolve()
    if not resolved.is_file() or resolved.suffix.lower() != ".zip":
        raise BackupValidationError(f"Not a legacy import ZIP: {resolved.name}")
    raw_bytes = resolved.read_bytes()
    package_sha = _sha256_bytes(raw_bytes)
    with zipfile.ZipFile(resolved, "r") as zf:
        if zf.testzip() is not None:
            raise BackupValidationError("Legacy import ZIP CRC check failed.")
        manifest = json.loads(zf.read("manifest.json").decode("utf-8"))
        if (
            manifest.get("formatName") != LEGACY_PACKAGE_FORMAT_NAME
            or manifest.get("legacyImportFormatVersion") != LEGACY_PACKAGE_FORMAT_VERSION
        ):
            raise BackupValidationError("Unsupported legacy import package format.")
        for desc in manifest.get("files", []):
            rel = desc["relativePath"]
            payload = zf.read(rel)
            if len(payload) != desc["byteSize"] or _sha256_bytes(payload) != desc["sha256"]:
                raise BackupValidationError(f"Legacy ZIP entry checksum mismatch: {rel}")
        rows = [
            json.loads(line)
            for line in zf.read("source/source_rows.jsonl").decode("utf-8").splitlines()
            if line
        ]
        issues = [
            json.loads(line)
            for line in zf.read("analysis/issues.jsonl").decode("utf-8").splitlines()
            if line
        ]
        summary = json.loads(zf.read("analysis/summary.json").decode("utf-8"))
        distinct = json.loads(zf.read("analysis/distinct_values.json").decode("utf-8"))
        profile = json.loads(zf.read("profiles/applied_profile.json").decode("utf-8"))
    return LegacyPackageSnapshot(
        package_label=resolved.name,
        package_sha256=package_sha,
        manifest={
            **manifest,
            "_issues": issues,
            "_summary": summary,
            "_distinct": distinct,
            "_profile": profile,
        },
        source_rows=tuple(sorted(rows, key=lambda r: (r["sheet_index"], r["excel_row_number"]))),
        normalized_sessions=(),
        observations=(),
    )
