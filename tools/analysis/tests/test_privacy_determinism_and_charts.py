"""Tests for strict privacy sanitization, determinism across repeated runs, and PNG chart rendering."""

from __future__ import annotations

from pathlib import Path

import pytest
from conftest import (
    CANARY_CUSTOM_TECH,
    CANARY_GRATITUDE,
    CANARY_LEGACY_NOTE,
    CANARY_LEGACY_TECH,
    CANARY_RAW_TEXT,
    CANARY_SHORT_NOTE,
)

from ancla_analysis.cli import run_analysis
from ancla_analysis.errors import PrivacyViolationError
from ancla_analysis.privacy import assert_sanitized_text
from ancla_analysis.reader import load_from_sqlite, load_legacy_package_zip


def test_privacy_canary_secrets_absent_in_sanitized_outputs(synthetic_dataset, tmp_path: Path):
    out_priv = tmp_path / "private.md"
    out_san = tmp_path / "sanitized.md"
    out_metrics = tmp_path / "metrics"
    charts_dir = tmp_path / "charts"

    run_analysis(
        db_path=synthetic_dataset.db_path,
        backup_zip_path=synthetic_dataset.backup_zip_path,
        legacy_zip_path=synthetic_dataset.legacy_zip_path,
        out_private=out_priv,
        out_sanitized=out_san,
        out_metrics_dir=out_metrics,
        charts_dir=charts_dir,
        reference_date="2026-09-10",
    )

    san_md = out_san.read_text(encoding="utf-8")
    san_json = (out_metrics / "metrics_sanitized.json").read_text(encoding="utf-8")

    # Sanitized outputs must contain ZERO canary secrets, custom/system technique names, UUIDs or filenames
    for secret in (
        CANARY_SHORT_NOTE,
        CANARY_GRATITUDE,
        CANARY_RAW_TEXT,
        CANARY_CUSTOM_TECH,
        CANARY_LEGACY_TECH,
        CANARY_LEGACY_NOTE,
        "TecnicaSistemaCanario",
        synthetic_dataset.session_ids["s1"],
        synthetic_dataset.backup_zip_path.name,
        synthetic_dataset.legacy_zip_path.name,
    ):
        assert secret not in san_md
        assert secret not in san_json

    # Private report may include private breakdown info (techniques) WITHOUT raw note sentences
    priv_md = out_priv.read_text(encoding="utf-8")
    assert CANARY_CUSTOM_TECH in priv_md
    assert CANARY_SHORT_NOTE not in priv_md
    assert CANARY_GRATITUDE not in priv_md
    assert CANARY_RAW_TEXT not in priv_md


def test_assert_sanitized_text_blocks_leaks(synthetic_dataset):
    snap = load_from_sqlite(synthetic_dataset.db_path)
    leg = load_legacy_package_zip(synthetic_dataset.legacy_zip_path)

    for forbidden in (
        f"Texto con {CANARY_SHORT_NOTE}",
        f"Tecnica {CANARY_CUSTOM_TECH}",
        f"Historico {CANARY_LEGACY_TECH}",
        r"C:\Users\canary_user\canary_archivo.xlsx",
        "Respaldo Ancla-auto-20990101-120000.zip",
        "Serial adb-12345678._adb-tls-connect._tcp",
    ):
        with pytest.raises(PrivacyViolationError):
            assert_sanitized_text(forbidden, snap, leg)


def test_determinism_and_png_chart_generation(synthetic_dataset, tmp_path: Path):
    run1_dir = tmp_path / "run1"
    run2_dir = tmp_path / "run2"

    for out_dir in (run1_dir, run2_dir):
        run_analysis(
            db_path=synthetic_dataset.db_path,
            backup_zip_path=synthetic_dataset.backup_zip_path,
            legacy_zip_path=synthetic_dataset.legacy_zip_path,
            out_private=out_dir / "private.md",
            out_sanitized=out_dir / "sanitized.md",
            out_metrics_dir=out_dir / "metrics",
            charts_dir=out_dir / "charts",
            reference_date="2026-09-10",
        )

    for rel in ("private.md", "sanitized.md", "metrics/metrics_private.json", "metrics/metrics_sanitized.json"):
        assert (run1_dir / rel).read_bytes() == (run2_dir / rel).read_bytes()

    charts1 = sorted(p.name for p in (run1_dir / "charts").glob("*.png"))
    charts2 = sorted(p.name for p in (run2_dir / "charts").glob("*.png"))
    assert len(charts1) == 11
    assert charts1 == charts2
    for fname in charts1:
        raw = (run1_dir / "charts" / fname).read_bytes()
        assert raw.startswith(b"\x89PNG\r\n\x1a\n")
        assert len(raw) > 5000
