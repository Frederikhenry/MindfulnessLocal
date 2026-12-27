from __future__ import annotations

import os
import zipfile
from pathlib import Path
from typing import Iterator

from openpyxl import load_workbook
from openpyxl.utils import get_column_letter

from .hashing import sha256_file
from .models import Issue, RawCell, SourceRow
from .raw_xml_reader import has_external_relationship, worksheet_raw_cells

MAX_FILE_SIZE = 128 * 1024 * 1024
MAX_SHEETS = 32
MAX_ROWS = 250_000
MAX_COLUMNS = 256
MAX_NON_EMPTY_CELLS = 2_000_000
MAX_CELL_TEXT = 1024 * 1024
ALLOWED_EXTENSION = ".xlsx"


class UnsafeWorkbook(ValueError):
    pass


def validate_xlsx_path(path: Path) -> None:
    if path.suffix.lower() != ALLOWED_EXTENSION:
        raise UnsafeWorkbook("UNSUPPORTED_XLSX")
    if not path.is_file() or path.stat().st_size > MAX_FILE_SIZE:
        raise UnsafeWorkbook("UNSAFE_WORKBOOK")
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        if len(names) != len(set(names)):
            raise UnsafeWorkbook("UNSAFE_WORKBOOK")
        total = 0
        for info in archive.infolist():
            if info.filename.startswith(("/", "\\")) or ".." in Path(info.filename).parts:
                raise UnsafeWorkbook("UNSAFE_WORKBOOK")
            if info.is_dir() or info.file_size < 0 or info.file_size > MAX_FILE_SIZE:
                raise UnsafeWorkbook("UNSAFE_WORKBOOK")
            if info.compress_size and info.file_size > 1024 * 1024 and info.file_size / info.compress_size > 1000:
                raise UnsafeWorkbook("UNSAFE_WORKBOOK")
            total += info.file_size
            if total > MAX_FILE_SIZE * 8:
                raise UnsafeWorkbook("UNSAFE_WORKBOOK")
        if "xl/vbaProject.bin" in names or has_external_relationship(path):
            raise UnsafeWorkbook("UNSAFE_WORKBOOK")


def read_workbook(path: Path) -> tuple[list[SourceRow], list[Issue], list[dict[str, object]]]:
    validate_xlsx_path(path)
    raw = worksheet_raw_cells(path)
    digest = sha256_file(path)
    size = path.stat().st_size
    issues: list[Issue] = []
    sheets: list[dict[str, object]] = []
    rows: list[SourceRow] = []
    workbook = load_workbook(path, read_only=True, data_only=True, keep_links=False)
    try:
        if len(workbook.worksheets) > MAX_SHEETS:
            raise UnsafeWorkbook("UNSAFE_WORKBOOK")
        date_system = "1904" if workbook.epoch.year == 1904 else "1900"
        non_empty = 0
        for sheet_index, worksheet in enumerate(workbook.worksheets):
            if worksheet.sheet_state != "visible":
                raise UnsafeWorkbook("UNSAFE_WORKBOOK")
            if (worksheet.max_row is not None and worksheet.max_row > MAX_ROWS) or (
                worksheet.max_column is not None and worksheet.max_column > MAX_COLUMNS
            ):
                raise UnsafeWorkbook("UNSAFE_WORKBOOK")
            values = []
            for row_count, row in enumerate(worksheet.iter_rows(values_only=False), start=1):
                if row_count > MAX_ROWS or len(row) > MAX_COLUMNS:
                    raise UnsafeWorkbook("UNSAFE_WORKBOOK")
                values.append(row)
            headers = [_display_value(cell.value) for cell in values[0]] if values else []
            data_rows = 0
            for row in values[1:]:
                cells: list[RawCell] = []
                row_non_empty = False
                for column_index, cell in enumerate(row):
                    if column_index >= len(headers):
                        continue
                    name = headers[column_index] or f"column_{column_index + 1}"
                    coordinate = getattr(cell, "coordinate", f"{get_column_letter(column_index + 1)}{row[0].row}")
                    raw_cell = raw.get((sheet_index, coordinate), {})
                    is_formula = raw_cell.get("formula_text") is not None
                    if is_formula:
                        issues.append(Issue("FORMULA_CELL", "WARNING", worksheet.title, cell.row, name))
                    parsed = _display_value(cell.value)
                    if isinstance(parsed, str) and len(parsed) > MAX_CELL_TEXT:
                        raise UnsafeWorkbook("UNSAFE_WORKBOOK")
                    if parsed not in (None, ""):
                        row_non_empty = True
                        non_empty += 1
                    cells.append(RawCell(name, coordinate, raw_cell.get("raw_xml_value"), parsed, raw_cell.get("data_type") or cell.data_type, cell.number_format, is_formula, raw_cell.get("formula_text")))
                if row_non_empty:
                    data_rows += 1
                    source_index = next(
                        (
                            cell.parsed_value
                            for cell in cells
                            if isinstance(cell.column_name, str) and cell.column_name.strip().lower() == "index"
                        ),
                        None,
                    )
                    rows.append(SourceRow(path.name, digest, size, date_system, worksheet.title, sheet_index, row[0].row, source_index, cells, f"legacy-xlsx:{digest}:{sheet_index}:{row[0].row}"))
            sheets.append({"sheetName": worksheet.title, "sheetIndex": sheet_index, "headerCount": len(headers), "nonEmptyRowCount": data_rows, "headers": headers})
            if non_empty > MAX_NON_EMPTY_CELLS:
                raise UnsafeWorkbook("UNSAFE_WORKBOOK")
    finally:
        workbook.close()
    return rows, issues, sheets


def _display_value(value: object) -> str | int | float | None:
    if value is None or isinstance(value, (str, int, float)):
        return value
    return str(value)
