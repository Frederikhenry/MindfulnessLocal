"""Command-line interface for strictly read-only isolated Ancla usage analysis."""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Sequence

from .charts import generate_private_charts
from .errors import BackupValidationError, SchemaValidationError
from .legacy_compare import compare_and_simulate_legacy_import
from .metrics import (
    build_field_value_evaluation,
    build_ux_friction_audit,
    compute_usage_metrics,
)
from .prioritizer import prioritize_product_fronts
from .privacy import (
    assert_sanitized_text,
    sanitize_legacy_comparison_for_export,
    sanitize_metrics_for_export,
)
from .reader import load_from_backup_zip, load_from_sqlite, load_legacy_package_zip
from .reports import render_private_report, render_sanitized_report


def run_analysis(
    db_path: Path | None,
    backup_zip_path: Path | None,
    legacy_zip_path: Path | None = None,
    out_private: Path | None = None,
    out_sanitized: Path | None = None,
    out_metrics_dir: Path | None = None,
    charts_dir: Path | None = None,
    reference_date: str | None = None,
) -> dict[str, object]:
    if db_path is None and backup_zip_path is None:
        raise SchemaValidationError("Must provide --db (isolated SQLite) and/or --backup-zip (D7 ZIP). Never accepts live phone.")

    db_snapshot = load_from_sqlite(db_path) if db_path is not None else None
    backup_snapshot = load_from_backup_zip(backup_zip_path) if backup_zip_path is not None else None

    if db_snapshot is not None and backup_snapshot is not None:
        if db_snapshot.canonical_sha256 != backup_snapshot.canonical_sha256:
            raise BackupValidationError(
                "Canonical parity mismatch between isolated SQLite DB and D7 backup ZIP."
            )

    primary_snapshot = db_snapshot if db_snapshot is not None else backup_snapshot
    assert primary_snapshot is not None

    legacy_snapshot = load_legacy_package_zip(legacy_zip_path) if legacy_zip_path is not None else None

    metrics = compute_usage_metrics(primary_snapshot, reference_date=reference_date)
    field_eval = build_field_value_evaluation(metrics)
    friction_audit = build_ux_friction_audit(metrics)
    legacy_comp = (
        compare_and_simulate_legacy_import(primary_snapshot, legacy_snapshot, reference_date=reference_date)
        if legacy_snapshot is not None
        else None
    )
    priorities = prioritize_product_fronts(metrics, legacy_comp)

    charts_created: list[str] = []
    if charts_dir is not None:
        charts_created = generate_private_charts(metrics, charts_dir)

    if out_metrics_dir is not None:
        out_metrics_dir.mkdir(parents=True, exist_ok=True)
        private_payload = {
            "metrics": metrics,
            "fieldValueEvaluation": field_eval,
            "uxFrictionAudit": friction_audit,
            "priorities": priorities,
            "legacyComparison": legacy_comp,
            "chartsCreated": charts_created,
        }
        (out_metrics_dir / "metrics_private.json").write_text(
            json.dumps(private_payload, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )
        sanitized_metrics = sanitize_metrics_for_export(metrics)
        sanitized_legacy = sanitize_legacy_comparison_for_export(legacy_comp)
        sanitized_payload = {
            "metrics": sanitized_metrics,
            "fieldValueEvaluation": field_eval,
            "uxFrictionAudit": friction_audit,
            "priorities": priorities,
            "legacyComparison": sanitized_legacy,
        }
        sanitized_json_text = json.dumps(sanitized_payload, ensure_ascii=False, indent=2) + "\n"
        assert_sanitized_text(sanitized_json_text, primary_snapshot, legacy_snapshot)
        (out_metrics_dir / "metrics_sanitized.json").write_text(sanitized_json_text, encoding="utf-8")

    if out_private is not None:
        out_private.parent.mkdir(parents=True, exist_ok=True)
        priv_md = render_private_report(
            primary_snapshot,
            metrics,
            field_eval,
            friction_audit,
            priorities,
            legacy_comp,
            charts_created,
        )
        out_private.write_text(priv_md, encoding="utf-8")

    if out_sanitized is not None:
        out_sanitized.parent.mkdir(parents=True, exist_ok=True)
        san_md = render_sanitized_report(
            primary_snapshot,
            legacy_snapshot,
            metrics,
            field_eval,
            friction_audit,
            priorities,
            legacy_comp,
        )
        out_sanitized.write_text(san_md, encoding="utf-8")

    return {
        "canonicalSha256": primary_snapshot.canonical_sha256,
        "activeSessions": metrics["sessions"]["active"],
        "chartsCreated": len(charts_created),
    }


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        prog="ancla-analysis",
        description="Read-only local analyzer for isolated Ancla SQLite DBs and portable D7 backups.",
    )
    parser.add_argument("--db", type=Path, help="Path to isolated restored ancla.db (opened read-only).")
    parser.add_argument("--backup-zip", type=Path, help="Path to isolated portable D7 backup .zip.")
    parser.add_argument("--legacy-zip", type=Path, help="Optional path to validated legacy import package .zip.")
    parser.add_argument("--out-private", type=Path, help="Output path for private Markdown report (never in Git).")
    parser.add_argument("--out-sanitized", type=Path, help="Output path for sanitized Markdown report.")
    parser.add_argument("--out-metrics-dir", type=Path, help="Output directory for private & sanitized metrics JSON.")
    parser.add_argument("--charts-dir", type=Path, help="Output directory for private PNG charts.")
    parser.add_argument("--reference-date", type=str, default=None, help="ISO reference date YYYY-MM-DD for determinism.")

    args = parser.parse_args(argv)
    summary = run_analysis(
        db_path=args.db,
        backup_zip_path=args.backup_zip,
        legacy_zip_path=args.legacy_zip,
        out_private=args.out_private,
        out_sanitized=args.out_sanitized,
        out_metrics_dir=args.out_metrics_dir,
        charts_dir=args.charts_dir,
        reference_date=args.reference_date,
    )
    print(json.dumps(summary, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
