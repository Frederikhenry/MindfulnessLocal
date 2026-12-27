from __future__ import annotations

from collections import Counter
from pathlib import Path
from typing import Any

from .models import Issue, SourceRow
from .profiles import PROFILE
from .xlsx_reader import read_workbook


def analyze(path: Path) -> dict[str, Any]:
    rows, issues, sheets = read_workbook(path)
    for sheet in sheets:
        normalized = [_normalize_header(value) for value in sheet["headers"]]
        required = [_normalize_header(value) for value in PROFILE["requiredHeaders"]]
        optional = {_normalize_header(value) for value in PROFILE.get("optionalHeaders", ())}
        allowed = set(required) | optional
        missing = [value for value in required if value not in normalized]
        extra = [value for value in normalized if value and value not in allowed]
        if missing:
            issues.extend(Issue("MISSING_COLUMN", "BLOCKING", sheet["sheetName"], column_name=value) for value in missing)
        issues.extend(Issue("ADDITIONAL_COLUMN", "WARNING", sheet["sheetName"], column_name=value) for value in extra)
    for row in rows:
        values = _cells_by_header(row)
        duration = values.get("Duracion")
        date = values.get("Fecha")
        if duration in (None, ""):
            issues.append(Issue("MISSING_DURATION", "BLOCKING", row.sheet_name, row.excel_row_number, "Duracion"))
        elif not _valid_duration(duration):
            issues.append(Issue("INVALID_DURATION", "BLOCKING", row.sheet_name, row.excel_row_number, "Duracion"))
        if date in (None, ""):
            issues.append(Issue("INVALID_DATE", "BLOCKING", row.sheet_name, row.excel_row_number, "Fecha"))
        elif _contains_midnight(date):
            issues.append(Issue("AMBIGUOUS_MIDNIGHT", "REVIEW", row.sheet_name, row.excel_row_number, "Fecha"))
    distinct: dict[str, list[str]] = {}
    for header in ("Tipo de meditacion", "Sensaciones", "Pensamientos", "Emociones", "Dificultades"):
        values = Counter(str(value).strip() for row in rows for name, value in _cells_by_header(row).items() if name == header and value not in (None, ""))
        distinct[header] = sorted(values)
    return {"rows": rows, "issues": issues, "sheets": sheets, "distinctValues": distinct}


def _normalize_header(value: object) -> str:
    text = str(value or "").strip()
    return PROFILE["headerAliases"].get(text, text)


def _cells_by_header(row: SourceRow) -> dict[str, object]:
    return {_normalize_header(cell.column_name): cell.parsed_value for cell in row.cells}


def _valid_duration(value: object) -> bool:
    try:
        return float(value) > 0
    except (TypeError, ValueError):
        return False


def _contains_midnight(value: object) -> bool:
    text = str(value)
    return "00:00:00" in text or text.endswith("T00:00")
