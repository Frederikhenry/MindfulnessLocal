from __future__ import annotations

from dataclasses import asdict, dataclass
from typing import Any


@dataclass(frozen=True)
class Issue:
    code: str
    severity: str
    sheet_name: str | None = None
    excel_row_number: int | None = None
    column_name: str | None = None

    def json(self) -> dict[str, Any]:
        return asdict(self)


@dataclass(frozen=True)
class RawCell:
    column_name: str
    cell_address: str
    raw_xml_value: str | None
    parsed_value: str | int | float | None
    data_type: str | None
    number_format: str | None
    is_formula: bool
    formula_text: str | None

    def json(self) -> dict[str, Any]:
        return asdict(self)


@dataclass(frozen=True)
class SourceRow:
    source_file_name: str
    source_file_sha256: str
    source_file_size: int
    workbook_date_system: str
    sheet_name: str
    sheet_index: int
    excel_row_number: int
    source_index_value: str | int | float | None
    cells: list[RawCell]
    source_reference: str

    def json(self) -> dict[str, Any]:
        return {
            **asdict(self),
            "cells": [cell.json() for cell in self.cells],
        }
