param(
    [switch]$SkipTests,
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root

function Invoke-Step {
    param([string]$Name, [scriptblock]$Action)
    Write-Host "==> $Name"
    & $Action
    if ($LASTEXITCODE -ne 0) {
        Write-Host "[X] $Name gagal (exit $LASTEXITCODE)"
        exit $LASTEXITCODE
    }
    Write-Host "[OK] $Name"
}

Invoke-Step "Audit simbol JNI" { python tools\check_jni_symbols.py }
Invoke-Step "Audit parity string" { python tools\check_strings.py }

if (-not $SkipTests) {
    Invoke-Step "Unit test debug" {
        & .\gradlew.bat :app:testDebugUnitTest --max-workers=2 --build-cache --console=plain
    }
}

if (-not $SkipBuild) {
    Invoke-Step "Build debug APK" {
        & .\gradlew.bat :app:assembleDebug --max-workers=2 --build-cache --console=plain
    }
    $apk = Join-Path $root "app\build\outputs\apk\debug\exsamp.apk"
    if (-not (Test-Path -LiteralPath $apk)) {
        Write-Host "[X] APK tidak ditemukan: $apk"
        exit 1
    }
    $hash = Get-FileHash -LiteralPath $apk -Algorithm SHA256
    Write-Host "[OK] APK: $apk"
    Write-Host "SHA-256: $($hash.Hash)"
}

Write-Host "Smoke test selesai."
