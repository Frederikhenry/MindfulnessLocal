from __future__ import annotations

import hashlib
import xml.etree.ElementTree as ET
from datetime import datetime
from pathlib import Path
from zipfile import ZipFile

import pytest
from openpyxl import Workbook

import ancla_legacy_import.xlsx_reader as xlsx_reader
from ancla_legacy_import.analyzer import analyze
from ancla_legacy_import.package_validator import InvalidPackage, verify_package
from ancla_legacy_import.package_writer import build_package
from ancla_legacy_import.raw_xml_reader import worksheet_raw_cells
from ancla_legacy_import.xlsx_reader import UnsafeWorkbook, validate_xlsx_path


def synthetic_workbook(path: Path) -> Path:
    workbook = Workbook()
    sheet = workbook.active
    sheet.title = "Sesion1"
    headers = ["index", "Fecha", "Duracion", "Tipo de meditacion", "Sensaciones", "Pensamientos", "Emociones", "Dificultades", "Agradecimientos"]
    sheet.append(headers)
    for index in range(10):
        sheet.append([index, f"2024-09-{index + 1:02d} 00:00:00", 10 if index != 1 else 10.5, "Atencion plena", "Respiracion profunda", "Falta de concentracion", "Serenidad", "Ninguna", "Linea uno\nLinea dos"])
    sheet.append([10, "2024-10-01 10:30:00", 20, "Atencion plena", "Tension", "Ideas creativas", "Paz", "Distracciones", "Unicode cafe"])
    sheet.append([11, "2024-10-01 18:30:00", 15, "Atencion plena", "Dolor", "Planes futuros", "Ansiedad", "Somnolencia", ""])
    sheet.append([12, "2024-10-02 18:30:00", None, "Atencion plena", None, None, None, None, None])
    workbook.create_sheet("Sesion2").append(headers)
    workbook.create_sheet("Sesion3").append(headers)
    workbook.save(path)
    return path


def synthetic_no_dimension_no_index_workbook(path: Path) -> Path:
    workbook = Workbook()
    sheet = workbook.active
    sheet.title = "Sesion1"
    headers = ["Fecha", "Duración", "Tipo de meditación", "Sensaciones", "Pensamientos", "Emociones", "Dificultades", "Agradecimientos"]
    sheet.append(headers)
    sheet.append([datetime(2025, 2, 10, 0, 0, 0), 12.0, "Técnica de prueba", "Calma", "Planes futuros", "Paz", "Ninguna", "Texto sintético de prueba"])
    sheet.append([datetime(2025, 2, 11, 14, 25, 19, 125000), 9.0, "Técnica de prueba", "Relajación", "Falta de concentración", "Gratitud", "Distracciones", "Otro texto sintético"])
    workbook.create_sheet("Sesion2").append(headers)
    raw_xlsx = path.with_suffix(".tmp.xlsx")
    workbook.save(raw_xlsx)

    # Strip <dimension> elements to mirror exports whose OOXML omits sheet dimensions (max_row/max_column == None)
    main_ns = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
    with ZipFile(raw_xlsx, "r") as src_zip, ZipFile(path, "w") as dst_zip:
        for info in src_zip.infolist():
            data = src_zip.read(info.filename)
            if info.filename.startswith("xl/worksheets/sheet") and info.filename.endswith(".xml"):
                root = ET.fromstring(data)
                for dim in root.findall(f"{main_ns}dimension"):
                    root.remove(dim)
                data = ET.tostring(root, encoding="utf-8", xml_declaration=True)
            dst_zip.writestr(info, data)
    raw_xlsx.unlink()
    return path


def test_analyze_detects_midnight_and_incomplete_row(tmp_path: Path) -> None:
    result = analyze(synthetic_workbook(tmp_path / "fixture.xlsx"))
    assert len(result["rows"]) == 13
    assert result["rows"][0].source_index_value == 0
    codes = [issue.code for issue in result["issues"]]
    assert "AMBIGUOUS_MIDNIGHT" in codes
    assert "MISSING_DURATION" in codes
    assert "ADDITIONAL_COLUMN" not in codes
    assert "Respiracion profunda" in result["distinctValues"]["Sensaciones"]


def test_analyze_handles_missing_dimension_and_optional_index(tmp_path: Path) -> None:
    workbook_path = synthetic_no_dimension_no_index_workbook(tmp_path / "no-dim.xlsx")
    result = analyze(workbook_path)
    assert len(result["rows"]) == 2
    assert all(row.source_index_value is None for row in result["rows"])
    codes = [issue.code for issue in result["issues"]]
    assert "MISSING_COLUMN" not in codes
    assert "ADDITIONAL_COLUMN" not in codes
    assert "AMBIGUOUS_MIDNIGHT" in codes
    assert result["distinctValues"]["Tipo de meditacion"] == ["Técnica de prueba"]


def test_worksheet_raw_cells_sorts_sheets_numerically(tmp_path: Path) -> None:
    path = tmp_path / "ten-sheets.xlsx"
    workbook = Workbook()
    workbook.active.title = "S1"
    workbook.active["A1"] = 100
    for idx in range(2, 11):
        ws = workbook.create_sheet(f"S{idx}")
        ws["A1"] = idx * 100
    workbook.save(path)

    raw = worksheet_raw_cells(path)
    assert raw[(0, "A1")]["raw_xml_value"] == "100"
    assert raw[(1, "A1")]["raw_xml_value"] == "200"
    assert raw[(9, "A1")]["raw_xml_value"] == "1000"


def test_streaming_row_limit_applies_even_when_dimension_omitted(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    workbook_path = synthetic_no_dimension_no_index_workbook(tmp_path / "limit.xlsx")
    monkeypatch.setattr(xlsx_reader, "MAX_ROWS", 2)
    with pytest.raises(UnsafeWorkbook):
        xlsx_reader.read_workbook(workbook_path)


def test_package_is_self_validating_and_excludes_workbook(tmp_path: Path) -> None:
    source = synthetic_workbook(tmp_path / "fixture.xlsx")
    package = tmp_path / "import.ancla-import.zip"
    manifest = build_package(source, package)
    verified = verify_package(package)
    assert verified["packageId"] == manifest["packageId"]
    with ZipFile(package) as archive:
        assert not any(name.endswith(".xlsx") for name in archive.namelist())


def test_build_package_is_deterministic_and_binarily_reproducible(tmp_path: Path) -> None:
    source = synthetic_no_dimension_no_index_workbook(tmp_path / "repro.xlsx")
    pkg_one = tmp_path / "one.ancla-import.zip"
    pkg_two = tmp_path / "two.ancla-import.zip"

    manifest_one = build_package(source, pkg_one)
    manifest_two = build_package(source, pkg_two)

    assert manifest_one["packageId"] == manifest_two["packageId"]
    assert manifest_one["createdAt"] == manifest_two["createdAt"]
    assert hashlib.sha256(pkg_one.read_bytes()).hexdigest() == hashlib.sha256(pkg_two.read_bytes()).hexdigest()


@pytest.mark.parametrize("name", ["fixture.xls", "fixture.xlsm", "fixture.xlsb", "fixture.ods", "fixture.csv"])
def test_rejects_unsupported_extensions(tmp_path: Path, name: str) -> None:
    path = tmp_path / name
    path.write_bytes(b"not a workbook")
    with pytest.raises(UnsafeWorkbook):
        validate_xlsx_path(path)
