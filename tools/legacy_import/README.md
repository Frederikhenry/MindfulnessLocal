# Ancla legacy XLSX tool

This isolated, offline-only tool reads a historical `.xlsx` workbook in read-only
mode and writes an Ancla Legacy Import Package. It never writes to the workbook,
does not include it in the output ZIP, and does not send workbook content over the
network.

Create the local environment with the repository's existing Python installation:

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.lock
```

Use only a user-provided path for a real workbook. The test suite generates its
own synthetic workbook; do not store real input under this repository.

```powershell
.\.venv\Scripts\python.exe -m ancla_legacy_import analyze --input "C:\private\Diario Meditacion FDX.xlsx" --output-dir "C:\private\analysis"
.\.venv\Scripts\python.exe -m ancla_legacy_import build-package --input "C:\private\Diario Meditacion FDX.xlsx" --profile diario-meditacion-fdx-v1 --output "C:\private\Ancla-legacy-import.zip"
.\.venv\Scripts\python.exe -m ancla_legacy_import verify-package --input "C:\private\Ancla-legacy-import.zip"
```
