from __future__ import annotations

import json
import zipfile
from pathlib import Path

from .hashing import sha256_bytes, sha256_file
from .package_writer import FORMAT_NAME, FORMAT_VERSION, PACKAGE_FILES


class InvalidPackage(ValueError):
    pass


def verify_package(path: Path) -> dict[str, object]:
    if not path.is_file() or path.suffix.lower() != ".zip":
        raise InvalidPackage("INVALID_PACKAGE")
    with zipfile.ZipFile(path) as archive:
        infos = archive.infolist()
        names = [info.filename for info in infos]
        expected = {"manifest.json", *PACKAGE_FILES}
        if len(names) != len(set(names)) or set(names) != expected:
            raise InvalidPackage("INVALID_PACKAGE")
        if any(name.startswith(("/", "\\")) or ".." in Path(name).parts for name in names):
            raise InvalidPackage("INVALID_PACKAGE")
        manifest = json.loads(archive.read("manifest.json"))
        if manifest.get("formatName") != FORMAT_NAME or manifest.get("legacyImportFormatVersion") != FORMAT_VERSION:
            raise InvalidPackage("UNSUPPORTED_IMPORT_FORMAT")
        files = {item["relativePath"]: item for item in manifest.get("files", [])}
        if set(files) != set(PACKAGE_FILES):
            raise InvalidPackage("INVALID_PACKAGE")
        for name in PACKAGE_FILES:
            value = archive.read(name)
            descriptor = files[name]
            if len(value) != descriptor["byteSize"] or sha256_bytes(value) != descriptor["sha256"]:
                raise InvalidPackage("CHECKSUM_MISMATCH")
        if any(name.lower().endswith(".xlsx") for name in names):
            raise InvalidPackage("INVALID_PACKAGE")
    return {"packageSha256": sha256_file(path), "packageId": manifest["packageId"], "sourceRowCount": manifest["sourceRowCount"]}
