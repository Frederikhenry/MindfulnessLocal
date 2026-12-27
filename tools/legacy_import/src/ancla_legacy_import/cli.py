from __future__ import annotations

import argparse
import csv
import json
from pathlib import Path

from .analyzer import analyze
from .hashing import sha256_file
from .package_validator import verify_package
from .package_writer import build_package


def main() -> int:
    parser = argparse.ArgumentParser(prog="ancla_legacy_import")
    commands = parser.add_subparsers(dest="command", required=True)
    analyze_parser = commands.add_parser("analyze")
    analyze_parser.add_argument("--input", required=True, type=Path)
    analyze_parser.add_argument("--output-dir", required=True, type=Path)
    build_parser = commands.add_parser("build-package")
    build_parser.add_argument("--input", required=True, type=Path)
    build_parser.add_argument("--profile", required=True, choices=["diario-meditacion-fdx-v1"])
    build_parser.add_argument("--output", required=True, type=Path)
    verify_parser = commands.add_parser("verify-package")
    verify_parser.add_argument("--input", required=True, type=Path)
    args = parser.parse_args()
    try:
        if args.command == "analyze":
            result = analyze(args.input)
            _write_analysis(args.output_dir, result)
            print(json.dumps({"sourceSha256": sha256_file(args.input), "sourceRows": len(result["rows"]), "warningCodes": sorted({issue.code for issue in result["issues"]}), "outputDir": str(args.output_dir)}, ensure_ascii=True))
        elif args.command == "build-package":
            manifest = build_package(args.input, args.output)
            print(json.dumps({"packageId": manifest["packageId"], "sourceSha256": manifest["sourceFileSha256"], "sourceRows": manifest["sourceRowCount"], "output": str(args.output)}, ensure_ascii=True))
        else:
            print(json.dumps(verify_package(args.input), ensure_ascii=True))
        return 0
    except ValueError as error:
        print(json.dumps({"error": str(error)}))
        return 2


def _write_analysis(output: Path, result: dict[str, object]) -> None:
    output.mkdir(parents=True, exist_ok=True)
    rows = result["rows"]
    issues = result["issues"]
    (output / "analysis-summary.json").write_text(json.dumps({"sourceRowCount": len(rows), "issueCount": len(issues)}, ensure_ascii=False, indent=2), encoding="utf-8")
    (output / "distinct-values.json").write_text(json.dumps(result["distinctValues"], ensure_ascii=False, indent=2), encoding="utf-8")
    with (output / "issues.jsonl").open("w", encoding="utf-8", newline="\n") as stream:
        for issue in issues:
            stream.write(json.dumps(issue.json(), ensure_ascii=False, separators=(",", ":")) + "\n")
    with (output / "sheets.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=["sheetName", "sheetIndex", "headerCount", "nonEmptyRowCount"])
        writer.writeheader(); writer.writerows({name: row[name] for name in writer.fieldnames} for row in result["sheets"])
    with (output / "rows.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=["sourceReference", "sheetName", "sheetIndex", "excelRowNumber", "sourceIndexValue"])
        writer.writeheader(); writer.writerows({name: getattr(row, {"sourceReference": "source_reference", "sheetName": "sheet_name", "sheetIndex": "sheet_index", "excelRowNumber": "excel_row_number", "sourceIndexValue": "source_index_value"}[name]) for name in writer.fieldnames} for row in rows)
