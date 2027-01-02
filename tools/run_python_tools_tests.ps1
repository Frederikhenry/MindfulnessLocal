Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
$venvDir = Join-Path $repoRoot ".local\py-tools-venv"
$venvPython = Join-Path $venvDir "Scripts\python.exe"

if (-not (Test-Path -LiteralPath $venvPython)) {
    Write-Host "Creating isolated Python tooling venv under .local\py-tools-venv..."
    & python -m venv $venvDir
}

& $venvPython -m pip install --quiet --upgrade pip
& $venvPython -m pip install --quiet pytest "openpyxl==3.1.5" "Pillow>=10.0.0" "tzdata>=2024.1"

$env:PYTHONPATH = "$(Join-Path $repoRoot 'tools\legacy_import\src');$(Join-Path $repoRoot 'tools\analysis\src');$(Join-Path $repoRoot 'tools\ancla_mcp\src')"
Write-Host "Running tools/legacy_import/tests..."
& $venvPython -m pytest (Join-Path $repoRoot "tools\legacy_import\tests") -v
Write-Host "Running tools/analysis/tests..."
& $venvPython -m pytest (Join-Path $repoRoot "tools\analysis\tests") -v
Write-Host "Running tools/ancla_mcp/tests..."
& $venvPython -m pytest (Join-Path $repoRoot "tools\ancla_mcp\tests") -v
