# tools/check_devices.ps1
# Script de guarda de aislamiento de dispositivos para Ancla
# Verifica que solo existan emuladores desechables conectados antes de pruebas instrumentadas.

param (
    [switch]$EnforceEmulatorOnly = $true
)

$devices = adb devices | Select-String -Pattern "\b(device|offline|unauthorized)\b" | ForEach-Object {
    $parts = $_.Line -split "\s+"
    [PSCustomObject]@{
        Serial = $parts[0]
        State  = $parts[1]
        IsEmulator = ($parts[0] -like "emulator-*")
    }
}

Write-Host "=== Dispositivos Detectados por ADB ===" -ForegroundColor Cyan
$physicalDevices = @()
foreach ($d in $devices) {
    if ($d.IsEmulator) {
        Write-Host " [EMULADOR PERMITIDO] $($d.Serial) ($($d.State))" -ForegroundColor Green
    } else {
        Write-Host " [DISPOSITIVO FISICO BLOQUEADO] $($d.Serial) ($($d.State))" -ForegroundColor Red
        $physicalDevices += $d
    }
}

if ($EnforceEmulatorOnly -and ($physicalDevices.Count -gt 0)) {
    Write-Warning "ALERTA DE SEGURIDAD: Se detectaron $($physicalDevices.Count) dispositivo(s) físico(s) conectado(s)."
    Write-Host "Desconectando dispositivos no autorizados para preservar datos personales..." -ForegroundColor Yellow
    foreach ($p in $physicalDevices) {
        adb disconnect $p.Serial
    }
    Write-Host "Dispositivos físicos desconectados. Validando de nuevo..." -ForegroundColor Yellow
    $remaining = adb devices | Select-String -Pattern "device$" | Where-Object { $_.Line -notmatch "^emulator-" }
    if ($remaining) {
        Write-Error "ERROR: Aún hay dispositivos físicos conectados. Bloqueo de seguridad activado."
        exit 1
    }
}

Write-Host "Guarda de hardware superada: entorno aislado correctamente." -ForegroundColor Green
exit 0
