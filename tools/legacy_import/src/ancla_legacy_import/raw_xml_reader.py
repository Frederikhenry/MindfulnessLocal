from __future__ import annotations

import re
import zipfile
from pathlib import Path
from xml.etree import ElementTree

MAIN_NS = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
REL_NS = "{http://schemas.openxmlformats.org/package/2006/relationships}"


def worksheet_raw_cells(path: Path) -> dict[tuple[int, str], dict[str, str | None]]:
    """Return raw cell data indexed by worksheet (zero based) and address."""
    result: dict[tuple[int, str], dict[str, str | None]] = {}
    with zipfile.ZipFile(path) as archive:
        sheets = sorted(
            (
                name for name in archive.namelist()
                if re.fullmatch(r"xl/worksheets/sheet[0-9]+\.xml", name)
            ),
            key=lambda item: int(re.search(r"([0-9]+)\.xml$", item).group(1)),
        )
        for sheet_index, name in enumerate(sheets):
            root = ElementTree.fromstring(archive.read(name))
            for cell in root.iter(f"{MAIN_NS}c"):
                address = cell.attrib.get("r")
                if not address:
                    continue
                formula = cell.find(f"{MAIN_NS}f")
                value = cell.find(f"{MAIN_NS}v")
                inline = cell.find(f"{MAIN_NS}is/{MAIN_NS}t")
                result[(sheet_index, address)] = {
                    "raw_xml_value": value.text if value is not None else (inline.text if inline is not None else None),
                    "formula_text": formula.text if formula is not None else None,
                    "data_type": cell.attrib.get("t"),
                }
    return result


def has_external_relationship(path: Path) -> bool:
    with zipfile.ZipFile(path) as archive:
        for name in archive.namelist():
            if not name.endswith(".rels"):
                continue
            root = ElementTree.fromstring(archive.read(name))
            for relation in root.iter(f"{REL_NS}Relationship"):
                if relation.attrib.get("TargetMode") == "External":
                    return True
    return False
