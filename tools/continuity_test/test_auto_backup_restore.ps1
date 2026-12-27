param(
    [Parameter(Mandatory = $true)]
    [string] $Serial,
    [Parameter(Mandatory = $true)]
    [string] $ApkPath,
    [string] $PackageName = "bo.com.fdx.mindfulnesslocal.continuitytest",
    [string] $ExpectedAvdName = "Ancla_D7B_Clone",
    [switch] $RequireEmulator
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$ExpectedPackage = "bo.com.fdx.mindfulnesslocal.continuitytest"
$LocalTransport = "com.android.localtransport/.LocalTransport"
$HarnessActivity = "$ExpectedPackage/bo.com.fdx.mindfulnesslocal.ContinuityTestHarnessActivity"

if ($Serial -match "^R58" -or $Serial -notmatch "^emulator-[0-9]+$") {
    throw "This script only accepts an explicitly addressed emulator serial, never a physical device."
}
if ($RequireEmulator -and $Serial -notmatch "^emulator-[0-9]+$") {
    throw "-RequireEmulator requires an emulator-* serial."
}
if ($PackageName -ne $ExpectedPackage) {
    throw "This script only accepts $ExpectedPackage. The production package is forbidden."
}
if (-not (Test-Path -LiteralPath $ApkPath -PathType Leaf)) {
    throw "APK was not found: $ApkPath"
}

function Get-AndroidSdkRoot {
    $properties = Join-Path $PSScriptRoot "..\..\local.properties"
    if (-not (Test-Path -LiteralPath $properties -PathType Leaf)) { throw "local.properties was not found." }
    $line = Get-Content -LiteralPath $properties | Where-Object { $_ -match "^sdk\.dir=" } | Select-Object -First 1
    if ([string]::IsNullOrWhiteSpace($line)) { throw "sdk.dir was not found in local.properties." }
    return $line.Substring("sdk.dir=".Length).Trim().Replace("\:", ":").Replace("\\", "\")
}

$sdkRoot = Get-AndroidSdkRoot
$adb = Join-Path $sdkRoot "platform-tools\adb.exe"
$aapt = Get-ChildItem -LiteralPath (Join-Path $sdkRoot "build-tools") -Directory |
    Sort-Object Name -Descending |
    ForEach-Object { Join-Path $_.FullName "aapt.exe" } |
    Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } |
    Select-Object -First 1
if (-not (Test-Path -LiteralPath $adb -PathType Leaf) -or [string]::IsNullOrWhiteSpace($aapt)) {
    throw "Repository Android SDK tools were not found."
}

function Invoke-Adb {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]] $Arguments)
    $previousErrorActionPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $output = & $adb -s $Serial @Arguments 2>&1
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }
    if ($exitCode -ne 0) { throw "adb command failed: adb -s $Serial $($Arguments -join ' ')`n$output" }
    return @($output | ForEach-Object { $_.ToString() })
}

function Invoke-AdbBestEffort {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]] $Arguments)
    $previousErrorActionPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $output = & $adb -s $Serial @Arguments 2>&1
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }
    if ($exitCode -ne 0) {
        Write-Warning "Cleanup command failed: adb -s $Serial $($Arguments -join ' ')`n$output"
        return $false
    }
    return $true
}

function Read-Setting([string] $Name) {
    return (Invoke-Adb -Arguments @("shell", "settings", "get", "secure", $Name) | Select-Object -Last 1).Trim()
}

function Restore-Setting([string] $Name, [string] $Value) {
    if ([string]::IsNullOrWhiteSpace($Value) -or $Value -eq "null") {
        return Invoke-AdbBestEffort -Arguments @("shell", "settings", "delete", "secure", $Name)
    }
    return Invoke-AdbBestEffort -Arguments @("shell", "settings", "put", "secure", $Name, $Value)
}

function Wait-ForHarnessMarker([string] $Marker, [int] $TimeoutSeconds = 45) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    do {
        $lines = Invoke-Adb -Arguments @("logcat", "-d", "-v", "brief", "-s", "ContinuityTest:I")
        $match = $lines | Where-Object { $_ -match $Marker } | Select-Object -Last 1
        if ($null -ne $match) { return $match }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw "Timed out waiting for harness marker: $Marker"
}

$apkBadging = & $aapt dump badging $ApkPath 2>&1
if ($LASTEXITCODE -ne 0 -or -not ($apkBadging -match "package: name='$ExpectedPackage'")) {
    throw "The APK does not declare the isolated package $ExpectedPackage."
}
if ((Invoke-Adb -Arguments @("get-state") | Select-Object -Last 1).Trim() -ne "device") {
    throw "The requested emulator is not ready."
}
$actualAvdName = (Invoke-Adb -Arguments @("emu", "avd", "name") | Where-Object { $_ -and $_ -notmatch "^OK$" } | Select-Object -First 1).Trim()
if ($actualAvdName -ne $ExpectedAvdName) {
    throw "Expected AVD $ExpectedAvdName but connected target is $actualAvdName."
}

$originalEnabled = Read-Setting "backup_enabled"
$originalAutoRestore = Read-Setting "backup_auto_restore"
$originalLocalParameters = Read-Setting "backup_local_transport_parameters"
$originalTransport = Read-Setting "backup_transport"
$originalTransportList = Invoke-Adb -Arguments @("shell", "bmgr", "list", "transports")
if ($originalTransportList -notcontains $LocalTransport -and -not ($originalTransportList -join "`n" -match [regex]::Escape($LocalTransport))) {
    throw "The official local transport was not reported; no destructive test was started."
}
if ([string]::IsNullOrWhiteSpace($originalTransport)) {
    throw "Could not capture the current Backup Manager transport; no destructive test was started."
}

$cleanupFailures = [System.Collections.Generic.List[string]]::new()
try {
    Invoke-Adb -Arguments @("logcat", "-c") | Out-Null
    Invoke-Adb -Arguments @("install", "-r", $ApkPath) | Out-Null
    Invoke-Adb -Arguments @("shell", "am", "start", "-W", "-n", $HarnessActivity) | Out-Null
    $seeded = Wait-ForHarnessMarker "CONTINUITY_DATASET_SEEDED SHA256=[0-9A-F]{64}"
    $preHash = [regex]::Match($seeded, "SHA256=([0-9A-F]{64})").Groups[1].Value
    if ([string]::IsNullOrWhiteSpace($preHash)) { throw "The seeded dataset did not emit a logical SHA-256." }

    Invoke-Adb -Arguments @("shell", "bmgr", "enable", "true") | Out-Null
    Invoke-Adb -Arguments @("shell", "settings", "put", "secure", "backup_enabled", "1") | Out-Null
    Invoke-Adb -Arguments @("shell", "bmgr", "autorestore", "true") | Out-Null
    Invoke-Adb -Arguments @("shell", "settings", "put", "secure", "backup_local_transport_parameters", "is_encrypted=true") | Out-Null
    Invoke-Adb -Arguments @("shell", "bmgr", "transport", $LocalTransport) | Out-Null
    if ((Read-Setting "backup_transport") -ne $LocalTransport) {
        throw "The local transport was not activated."
    }
    $backupOutput = (Invoke-Adb -Arguments @("shell", "bmgr", "backupnow", $ExpectedPackage)) -join "`n"
    if ($backupOutput -match "Full backup not currently possible") {
        Invoke-Adb -Arguments @("shell", "bmgr", "run") | Out-Null
        $backupOutput = (Invoke-Adb -Arguments @("shell", "bmgr", "backupnow", $ExpectedPackage)) -join "`n"
    }
    if ($backupOutput -notmatch "Success|success") {
        throw "Local transport backup did not report success: $backupOutput"
    }

    Invoke-Adb -Arguments @("shell", "am", "force-stop", $ExpectedPackage) | Out-Null
    Invoke-Adb -Arguments @("uninstall", $ExpectedPackage) | Out-Null
    Invoke-Adb -Arguments @("install", "-r", $ApkPath) | Out-Null
    Start-Sleep -Seconds 10
    Invoke-Adb -Arguments @("shell", "am", "start", "-W", "-n", $HarnessActivity, "--ez", "verify", "true") | Out-Null
    $verified = Wait-ForHarnessMarker "CONTINUITY_DATASET_VERIFIED SHA256=[0-9A-F]{64} CONTINUITY_EXCLUSIONS_VERIFIED"
    $postHash = [regex]::Match($verified, "SHA256=([0-9A-F]{64})").Groups[1].Value
    if ($preHash -ne $postHash) { throw "Logical SHA-256 mismatch after automatic restore: $preHash != $postHash" }

    Write-Output "D7B_C3_AUTO_BACKUP_VALIDATED preSha256=$preHash postSha256=$postHash"
}
finally {
    if (-not (Invoke-AdbBestEffort -Arguments @("shell", "bmgr", "transport", $originalTransport))) { $cleanupFailures.Add("transport") }
    if (-not (Restore-Setting "backup_enabled" $originalEnabled)) { $cleanupFailures.Add("backup_enabled") }
    if (-not (Restore-Setting "backup_auto_restore" $originalAutoRestore)) { $cleanupFailures.Add("backup_auto_restore") }
    if (-not (Restore-Setting "backup_local_transport_parameters" $originalLocalParameters)) { $cleanupFailures.Add("backup_local_transport_parameters") }
    Invoke-AdbBestEffort -Arguments @("uninstall", $ExpectedPackage) | Out-Null
    if ($cleanupFailures.Count -gt 0) {
        throw "Backup Manager cleanup failed for: $($cleanupFailures -join ', ')"
    }
}
