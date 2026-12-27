from __future__ import annotations

import json
import tempfile
import uuid
import zipfile
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

from . import __version__
from .analyzer import analyze
from .hashing import sha256_bytes, sha256_file
from .profiles import PROFILE

FORMAT_NAME = "Ancla Legacy Import Package"
FORMAT_VERSION = 1
PACKAGE_ID_NAMESPACE = uuid.UUID("7f3d5a12-4b6c-4a1e-9d2f-10c8e7a6b543")
REPRODUCIBLE_ZIP_DATE_TIME = (2026, 1, 1, 0, 0, 0)
PACKAGE_FILES = (
    "source/workbook.json", "source/source_rows.jsonl", "analysis/summary.json",
    "analysis/distinct_values.json", "analysis/issues.jsonl", "analysis/suggested_mappings.json",
    "profiles/applied_profile.json", "schemas/manifest.schema.json", "schemas/workbook.schema.json",
    "schemas/source_row.schema.json", "schemas/issue.schema.json", "schemas/mapping.schema.json",
    "metadata/data-dictionary.json", "metadata/README.txt",
)


def build_package(input_path: Path, output_path: Path, created_at: str | None = None) -> dict[str, Any]:
    result = analyze(input_path)
    rows = result["rows"]
    issues = result["issues"]
    payloads: dict[str, bytes] = {}
    workbook = {"sourceFileName": input_path.name, "sourceFileSha256": sha256_file(input_path), "sourceFileSize": input_path.stat().st_size, "workbookDateSystem": rows[0].workbook_date_system if rows else "unknown", "sheetCount": len(result["sheets"]), "sheets": result["sheets"]}
    payloads["source/workbook.json"] = _json(workbook)
    payloads["source/source_rows.jsonl"] = _jsonl([row.json() for row in rows])
    payloads["analysis/summary.json"] = _json({"sourceRowCount": len(rows), "nonEmptyRowCount": len(rows), "issueCounts": _issue_counts(issues)})
    payloads["analysis/distinct_values.json"] = _json(result["distinctValues"])
    payloads["analysis/issues.jsonl"] = _jsonl([issue.json() for issue in issues])
    payloads["analysis/suggested_mappings.json"] = _json({"timePolicyRecommendation": "DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT", "techniquesRequireConfirmation": True, "observationsRequireConfirmation": True})
    payloads["profiles/applied_profile.json"] = _json(PROFILE)
    for name in ("manifest", "workbook", "source_row", "issue", "mapping"):
        payloads[f"schemas/{name}.schema.json"] = _json({"$schema": "https://json-schema.org/draft/2020-12/schema", "title": name, "type": "object"})
    payloads["metadata/data-dictionary.json"] = _json({"originalAndNormalizedAreSeparate": True, "sourceReference": "legacy-xlsx:<sourceFileSha256>:<sheetIndex>:<excelRowNumber>"})
    payloads["metadata/README.txt"] = "Ancla Legacy Import Package v1\n\nEste paquete contiene datos personales sin cifrar. Guardalo en un lugar seguro.\nEl XLSX original no esta incluido.\n".encode("utf-8")
    files = [{"relativePath": name, "mediaType": _media_type(name), "byteSize": len(value), "sha256": sha256_bytes(value), "recordCount": _record_count(name, rows, issues), "required": True} for name, value in sorted(payloads.items())]
    package_id = _deterministic_package_id(workbook, files)
    manifest_created_at = created_at or _deterministic_created_at(input_path)
    manifest = {"formatName": FORMAT_NAME, "legacyImportFormatVersion": FORMAT_VERSION, "packageId": package_id, "createdAt": manifest_created_at, "sourceFileName": input_path.name, "sourceFileSha256": workbook["sourceFileSha256"], "sourceFileSize": workbook["sourceFileSize"], "workbookDateSystem": workbook["workbookDateSystem"], "sheetCount": workbook["sheetCount"], "sourceRowCount": len(rows), "nonEmptyRowCount": len(rows), "profileId": PROFILE["profileId"], "profileVersion": PROFILE["profileVersion"], "importerVersion": __version__, "sourceZoneId": PROFILE["sourceZoneId"], "files": files}
    output_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(output_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        _write_reproducible_entry(archive, "manifest.json", _json(manifest))
        for name in sorted(payloads):
            _write_reproducible_entry(archive, name, payloads[name])
    from .package_validator import verify_package
    verify_package(output_path)
    return manifest


def _deterministic_package_id(workbook: dict[str, Any], files: list[dict[str, Any]]) -> str:
    seed = {
        "formatName": FORMAT_NAME,
        "legacyImportFormatVersion": FORMAT_VERSION,
        "sourceFileSha256": workbook["sourceFileSha256"],
        "workbookDateSystem": workbook["workbookDateSystem"],
        "sheetCount": workbook["sheetCount"],
        "profileId": PROFILE["profileId"],
        "profileVersion": PROFILE["profileVersion"],
        "importerVersion": __version__,
        "sourceZoneId": PROFILE["sourceZoneId"],
        "files": files,
    }
    return str(uuid.uuid5(PACKAGE_ID_NAMESPACE, sha256_bytes(_json(seed))))


def _deterministic_created_at(input_path: Path) -> str:
    mtime_seconds = int(input_path.stat().st_mtime)
    return datetime.fromtimestamp(mtime_seconds, tz=UTC).isoformat().replace("+00:00", "Z")


def _write_reproducible_entry(archive: zipfile.ZipFile, name: str, data: bytes) -> None:
    info = zipfile.ZipInfo(filename=name, date_time=REPRODUCIBLE_ZIP_DATE_TIME)
    info.compress_type = zipfile.ZIP_DEFLATED
    info.external_attr = 0o644 << 16
    archive.writestr(info, data, compresslevel=9)


def _json(value: object) -> bytes:
    return (json.dumps(value, ensure_ascii=False, separators=(",", ":"), sort_keys=True) + "\n").encode("utf-8")


def _jsonl(values: list[object]) -> bytes:
    return b"".join(_json(value) for value in values)


def _issue_counts(issues: list[object]) -> dict[str, int]:
    result: dict[str, int] = {}
    for issue in issues:
        result[issue.code] = result.get(issue.code, 0) + 1
    return result


def _record_count(name: str, rows: list[object], issues: list[object]) -> int | None:
    return len(rows) if name.endswith("source_rows.jsonl") else len(issues) if name.endswith("issues.jsonl") else None


def _media_type(name: str) -> str:
    return "application/jsonl" if name.endswith(".jsonl") else "text/plain" if name.endswith(".txt") else "application/json"
