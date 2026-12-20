param(
    [string]$Name = "capture",
    [string]$OutDir = $env:TEMP,
    [switch]$ActivityTop,
    [int]$LogLines = 20
)

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
New-Item -ItemType Directory -Force $OutDir | Out-Null
$adbExe = (Get-Command adb -ErrorAction Stop).Source

& $adbExe shell input keyevent KEYCODE_WAKEUP | Out-Null

$png = Join-Path $OutDir "$Name.png"
$xml = Join-Path $OutDir "$Name.xml"
$remotePng = "/sdcard/$Name.png"
$remoteXml = "/sdcard/$Name.xml"

& $adbExe shell screencap -p $remotePng | Out-Null
& $adbExe pull $remotePng $png | Out-Null
if (Test-Path $png) {
    Write-Host "=== OCR ($png) ==="
    & python (Join-Path $repo 'scripts\ocr.py') $png
}

& $adbExe shell rm -f $remoteXml | Out-Null
$prevEap = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
$dumpOut = & $adbExe shell uiautomator dump $remoteXml 2>&1
$ErrorActionPreference = $prevEap
if (($dumpOut -join "`n") -match 'dumped to') {
    & $adbExe pull $remoteXml $xml | Out-Null
    if (Test-Path $xml) {
        Write-Host "=== UI nodes ($xml) ==="
        & python (Join-Path $repo 'scripts\ui_dump.py') $xml | Select-Object -First 60
    }
} else {
    Write-Host "=== UI dump failed (use dumpsys activity top fallback) ==="
}

Write-Host "=== Focus ==="
& $adbExe shell dumpsys window windows | Select-String -Pattern 'mCurrentFocus' | Select-Object -First 1

if ($LogLines -gt 0) {
    Write-Host "=== Filtered logcat (last $LogLines) ==="
    & $adbExe logcat -d -v time | Select-String -Pattern 'AppForgeSpoof|rc\.403|net\.badstatus|I18N_REGION' |
        Select-Object -Last $LogLines | ForEach-Object { $_.Line }
}

if ($ActivityTop) {
    $topFile = Join-Path $OutDir "$Name-acttop.txt"
    & $adbExe shell dumpsys activity top > $topFile
    Write-Host "Activity top saved: $topFile"
}

Write-Host "Captured: $png"
