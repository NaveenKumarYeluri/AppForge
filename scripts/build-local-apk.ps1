<#
.SYNOPSIS
Build and sign a local full patched clone APK for device testing.

.DESCRIPTION
Runs Gradle tests + jar build for appforge-patches, compiles tools/PatchRunner.java
against the runtime classpath, and patches the given YouTube APK into a
.appforge clone output at %TEMP%\<OutName>\patched.apk.

Requires JDK 17, Gradle, Android SDK (for d8/patcher internals), and a local
test keystore under signing/ (gitignored).

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/build-local-apk.ps1 `
  -Apk "temp-store\com.google.android.youtube_21.23.485-....apk" -OutName test-2123-ui9
#>
param(
    [string]$Apk = '',
    [string]$OutName = '',
    [string]$Keystore = '',
    [string]$KeystoreProperties = '',
    [string]$KeystorePassword = '',
    [string]$Suffix = '.appforge',
    [ValidateSet('full', 'patch')]
    [string]$Mode = 'full',
    [string]$Gradle = '',
    [string]$JdkHome = ''
)

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

function Resolve-Jdk {
    param([string]$requested)
    $candidates = @()
    if ($requested) { $candidates += $requested }
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }
    $gradleJdks = Join-Path $env:USERPROFILE '.gradle\jdks'
    if (Test-Path $gradleJdks) {
        $candidates += (Get-ChildItem $gradleJdks -Recurse -Filter 'javac.exe' -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending |
            ForEach-Object { Split-Path (Split-Path $_.FullName -Parent) -Parent })
    }
    $javacCmd = Get-Command javac.exe -ErrorAction SilentlyContinue
    if (-not $javacCmd) { $javacCmd = Get-Command javac -ErrorAction SilentlyContinue }
    if ($javacCmd) {
        $candidates += (Split-Path (Split-Path $javacCmd.Source -Parent) -Parent)
    }
    foreach ($root in $candidates) {
        if (-not $root) { continue }
        $exe = Join-Path $root 'bin\javac.exe'
        if (-not (Test-Path $exe)) { $exe = Join-Path $root 'bin/javac' }
        if (Test-Path $exe) { return $root }
    }
    throw 'JDK not found. Set JAVA_HOME or pass -JdkHome <jdk>.'
}

function Resolve-Gradle {
    param([string]$requested)
    if ($requested) { return $requested }
    $cmd = Get-Command gradle.bat -ErrorAction SilentlyContinue
    if (-not $cmd) { $cmd = Get-Command gradle -ErrorAction SilentlyContinue }
    if ($cmd) { return $cmd.Source }
    $dists = Join-Path $env:USERPROFILE '.gradle\wrapper\dists'
    if (Test-Path $dists) {
        $bat = Get-ChildItem $dists -Recurse -Filter 'gradle.bat' -ErrorAction SilentlyContinue |
            Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if ($bat) { return $bat.FullName }
    }
    throw 'Gradle not found. Add gradle to PATH or pass -Gradle <path>.'
}

$jdk = Resolve-Jdk -requested $JdkHome
$javac = Join-Path $jdk 'bin\javac.exe'
if (-not (Test-Path $javac)) { $javac = Join-Path $jdk 'bin/javac' }
$java = Join-Path $jdk 'bin\java.exe'
if (-not (Test-Path $java)) { $java = Join-Path $jdk 'bin/java' }
$gradleExe = Resolve-Gradle -requested $Gradle

if (-not $Apk) {
    $candidate = Get-ChildItem (Join-Path $repo 'temp-store') -Filter '*21.23.485*minAPI28*.apk' -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $candidate) {
        throw 'No -Apk supplied and no 21.23.485 APK found under temp-store/.'
    }
    $Apk = $candidate.FullName
}
if (-not (Test-Path $Apk)) { throw "APK not found: $Apk" }
$apkPath = (Resolve-Path $Apk).Path

if (-not $OutName) {
    $OutName = 'test-2123-' + (Get-Date -Format 'MMdd-HHmm')
}

if (-not $Keystore) {
    $Keystore = Join-Path $repo 'signing\appforge-release.keystore'
}
if (-not (Test-Path $Keystore)) {
    throw "Keystore not found: $Keystore (local signing/ is gitignored)"
}
$keystorePath = (Resolve-Path $Keystore).Path

if (-not $KeystoreProperties) {
    $KeystoreProperties = Join-Path $repo 'signing\keystore.properties'
}
if (-not $KeystorePassword -and (Test-Path $KeystoreProperties)) {
    Get-Content $KeystoreProperties | ForEach-Object {
        if ($_ -match '^\s*storePassword\s*=\s*(.*)$') { $KeystorePassword = $matches[1].Trim() }
    }
}
if (-not $KeystorePassword) {
    throw 'Keystore password not found. Pass -KeystorePassword or ensure signing/keystore.properties has storePassword.'
}

$env:JAVA_HOME = $jdk
$env:PATH = (Join-Path $jdk 'bin') + ';' + $env:PATH
Write-Host "JDK: $jdk"
Write-Host "Gradle: $gradleExe"
Write-Host "APK: $apkPath"
Write-Host "Out name: $OutName"

Push-Location (Join-Path $repo 'appforge-patches')
try {
    & $gradleExe test jar --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Gradle tests/jar failed' }
    $cpLines = & $gradleExe -q printRuntimeClasspath
    if ($LASTEXITCODE -ne 0) { throw 'Gradle printRuntimeClasspath failed' }
} finally {
    Pop-Location
}
$runtimeCp = ''
foreach ($line in $cpLines) {
    if ($line -match '^RUNTIME_CLASSPATH=(.*)$') { $runtimeCp = $matches[1] }
}
if (-not $runtimeCp) { throw 'Could not read RUNTIME_CLASSPATH from Gradle output' }

$runnerClasses = Join-Path $env:TEMP 'appforge-patchrunner-classes'
if (Test-Path $runnerClasses) { Remove-Item -Recurse -Force $runnerClasses }
New-Item -ItemType Directory -Force $runnerClasses | Out-Null
& $javac -source 8 -target 8 -Xlint:-options -classpath $runtimeCp -d $runnerClasses (Join-Path $repo 'tools\PatchRunner.java')
if ($LASTEXITCODE -ne 0) { throw 'Failed to compile tools/PatchRunner.java' }

$cp = "$runnerClasses;$runtimeCp"
& $java -Xmx512m -cp $cp PatchRunner $Mode $apkPath $OutName $keystorePath $Suffix $KeystorePassword
if ($LASTEXITCODE -ne 0) { throw "PatchRunner failed with exit code $LASTEXITCODE" }

$outApk = Join-Path $env:TEMP (Join-Path $OutName 'patched.apk')
Write-Host "Local test APK: $outApk"
