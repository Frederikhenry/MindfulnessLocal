"""Tests for strict read-only access, parity, and schema/backup validation failures."""

from __future__ import annotations

import hashlib
import json
import sqlite3
import zipfile
from pathlib import Path

import pytest

from ancla_analysis.cli import main, run_analysis
from ancla_analysis.errors import BackupValidationError, SchemaValidationError
from ancla_analysis.reader import load_from_backup_zip, load_from_sqlite


def _sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def test_sqlite_and_backup_canonical_parity(synthetic_dataset):
    db_snap = load_from_sqlite(synthetic_dataset.db_path)
    zip_snap = load_from_backup_zip(synthetic_dataset.backup_zip_path)

    assert db_snap.canonical_sha256 == zip_snap.canonical_sha256
    assert len(db_snap.sessions) == 5
    assert len(db_snap.assessments) == 4
    assert len(db_snap.observations) == 3


def test_inputs_remain_strictly_unmodified(synthetic_dataset, tmp_path: Path):
    db_sha_before = _sha256(synthetic_dataset.db_path)
    zip_sha_before = _sha256(synthetic_dataset.backup_zip_path)
    leg_sha_before = _sha256(synthetic_dataset.legacy_zip_path)
    db_mtime_before = synthetic_dataset.db_path.stat().st_mtime_ns
    zip_mtime_before = synthetic_dataset.backup_zip_path.stat().st_mtime_ns

    run_analysis(
        db_path=synthetic_dataset.db_path,
        backup_zip_path=synthetic_dataset.backup_zip_path,
        legacy_zip_path=synthetic_dataset.legacy_zip_path,
        out_private=tmp_path / "out_priv.md",
        out_sanitized=tmp_path / "out_san.md",
        out_metrics_dir=tmp_path / "metrics",
        charts_dir=tmp_path / "charts",
        reference_date="2026-09-10",
    )

    assert _sha256(synthetic_dataset.db_path) == db_sha_before
    assert _sha256(synthetic_dataset.backup_zip_path) == zip_sha_before
    assert _sha256(synthetic_dataset.legacy_zip_path) == leg_sha_before
    assert synthetic_dataset.db_path.stat().st_mtime_ns == db_mtime_before
    assert synthetic_dataset.backup_zip_path.stat().st_mtime_ns == zip_mtime_before


def test_unexpected_sqlite_schema_fails(synthetic_dataset, tmp_path: Path):
    # Wrong user_version
    bad_ver = tmp_path / "v1.db"
    bad_ver.write_bytes(synthetic_dataset.db_path.read_bytes())
    conn = sqlite3.connect(bad_ver)
    conn.execute("PRAGMA user_version = 1")
    conn.commit()
    conn.close()
    with pytest.raises(SchemaValidationError, match="user_version"):
        load_from_sqlite(bad_ver)

    # Wrong Room identity_hash
    bad_hash = tmp_path / "bad_hash.db"
    bad_hash.write_bytes(synthetic_dataset.db_path.read_bytes())
    conn = sqlite3.connect(bad_hash)
    conn.execute("UPDATE room_master_table SET identity_hash = 'deadbeef' WHERE id = 42")
    conn.commit()
    conn.close()
    with pytest.raises(SchemaValidationError, match="identity_hash"):
        load_from_sqlite(bad_hash)

    # Missing required table
    bad_tbl = tmp_path / "missing_tbl.db"
    bad_tbl.write_bytes(synthetic_dataset.db_path.read_bytes())
    conn = sqlite3.connect(bad_tbl)
    conn.execute("DROP TABLE session_tags")
    conn.commit()
    conn.close()
    with pytest.raises(SchemaValidationError, match="Missing expected table"):
        load_from_sqlite(bad_tbl)

    # Non-SQLite file
    garbage = tmp_path / "not_sqlite.db"
    garbage.write_bytes(b"not sqlite bytes")
    with pytest.raises(SchemaValidationError, match="SQLite 3"):
        load_from_sqlite(garbage)


def test_corrupt_or_tampered_backup_zip_fails(synthetic_dataset, tmp_path: Path):
    # Tampered data entry without updating manifest checksum
    tampered = tmp_path / "tampered.zip"
    with zipfile.ZipFile(synthetic_dataset.backup_zip_path, "r") as src:
        with zipfile.ZipFile(tampered, "w", compression=zipfile.ZIP_DEFLATED) as dst:
            for item in src.infolist():
                payload = src.read(item.filename)
                if item.filename == "data/tags.jsonl":
                    payload = b'{"id":"tampered"}\n'
                dst.writestr(item.filename, payload)
    with pytest.raises(BackupValidationError, match="Checksum or size mismatch"):
        load_from_backup_zip(tampered)

    # Unsupported dataContractVersion
    bad_contract = tmp_path / "bad_contract.zip"
    with zipfile.ZipFile(synthetic_dataset.backup_zip_path, "r") as src:
        with zipfile.ZipFile(bad_contract, "w", compression=zipfile.ZIP_DEFLATED) as dst:
            for item in src.infolist():
                payload = src.read(item.filename)
                if item.filename == "manifest.json":
                    m = json.loads(payload.decode("utf-8"))
                    m["dataContractVersion"] = "9.9.9"
                    payload = json.dumps(m).encode("utf-8")
                dst.writestr(item.filename, payload)
    with pytest.raises(BackupValidationError, match="contract version"):
        load_from_backup_zip(bad_contract)


def test_cli_requires_isolated_input():
    with pytest.raises(SchemaValidationError):
        main([])
