# finalize_build.ps1 — copy converted models into assets and build the release-ready debug APK.
# Run after catair_fp32_256.tflite and yolov8n_fp32.tflite exist in Cat-AIR/export/out/.
# Usage:  powershell -File finalize_build.ps1

$ErrorActionPreference = "Stop"
$exportOut = "D:\2026.1\PTUD\Cat-AIR\export\out"
$assets = "D:\2026.1\PTUD\CatAirApp\app\src\main\assets"

Write-Host "=== checking models ==="
$catair = Join-Path $exportOut "catair_fp32_256.tflite"
$yolo = Join-Path $exportOut "yolov8n_fp32.tflite"
$missing = @()
if (-not (Test-Path $catair)) { $missing += $catair }
if (-not (Test-Path $yolo)) { $missing += $yolo }
if ($missing.Count -gt 0) {
    Write-Host "MISSING MODEL FILES:"
    $missing | ForEach-Object { Write-Host "  $_" }
    exit 1
}

Write-Host "=== copying models to assets ==="
Copy-Item $catair $assets -Force
Copy-Item $yolo $assets -Force
Get-ChildItem $assets | Select-Object Name, @{N='MB';E={[math]::Round($_.Length/1MB,1)}} | Format-Table

Write-Host "=== building APK ==="
Set-Location "D:\2026.1\PTUD\CatAirApp"
.\gradlew.bat assembleDebug --no-daemon
if ($LASTEXITCODE -ne 0) { Write-Host "BUILD FAILED"; exit 1 }

$apk = "app\build\outputs\apk\debug\app-debug.apk"
Write-Host "=== DONE ==="
Get-Item $apk | Select-Object FullName, @{N='MB';E={[math]::Round($_.Length/1MB,1)}}
Write-Host "APK ready: $apk"
