<#
.SYNOPSIS
Rebuild AppForge Java helper DEX files and regenerate the embedded Kotlin wrappers.

.DESCRIPTION
Compiles the Java helpers under appforge-patches/tools with javac + d8, then runs
scripts/gen_dex_kt.py to refresh:
  - AppForgeSettingsDex.kt
  - CloneDiagDex.kt
  - SpoofStreamsDex.kt

Requires JDK (javac) and Android SDK (android.jar + build-tools d8).

.PARAMETER Target
all (default), settings, diag, or streams.

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1
powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1 -Target streams
#>
param(
    [ValidateSet('all', 'settings', 'diag', 'streams')]
    [string]$Target = 'all',
    [string]$AndroidSdk = '',
    [string]$JdkHome = '',
    [string]$Python = ''
)

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$workDir = Join-Path $repo 'appforge-patches\build\helper-dex'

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
    throw "JDK not found. Set JAVA_HOME or pass -JdkHome <jdk>."
}

function Resolve-AndroidSdk {
    param([string]$requested)
    $candidates = @()
    if ($requested) { $candidates += $requested }
    if ($env:ANDROID_HOME) { $candidates += $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { $candidates += $env:ANDROID_SDK_ROOT }
    if ($env:LOCALAPPDATA) { $candidates += (Join-Path $env:LOCALAPPDATA 'Android\Sdk') }
    foreach ($sdk in $candidates) {
        if ($sdk -and (Test-Path (Join-Path $sdk 'platforms')) -and (Test-Path (Join-Path $sdk 'build-tools'))) {
            return $sdk
        }
    }
    throw "Android SDK not found. Set ANDROID_HOME or pass -AndroidSdk <sdk>."
}

$jdk = Resolve-Jdk -requested $JdkHome
$javac = Join-Path $jdk 'bin\javac.exe'
if (-not (Test-Path $javac)) { $javac = Join-Path $jdk 'bin/javac' }
$sdk = Resolve-AndroidSdk -requested $AndroidSdk

$platformDir = Get-ChildItem (Join-Path $sdk 'platforms') -Directory |
    Where-Object { Test-Path (Join-Path $_.FullName 'android.jar') } |
    Sort-Object Name -Descending | Select-Object -First 1
if (-not $platformDir) { throw "No android.jar found under $sdk\platforms" }
$androidJar = Join-Path $platformDir.FullName 'android.jar'

$buildToolsDir = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory |
    Where-Object { (Test-Path (Join-Path $_.FullName 'd8.bat')) -or (Test-Path (Join-Path $_.FullName 'd8')) } |
    Sort-Object Name -Descending | Select-Object -First 1
if (-not $buildToolsDir) { throw "d8 not found under $sdk\build-tools" }
$d8 = Join-Path $buildToolsDir.FullName 'd8.bat'
if (-not (Test-Path $d8)) { $d8 = Join-Path $buildToolsDir.FullName 'd8' }

if (-not $Python) {
    $pyCmd = Get-Command python -ErrorAction SilentlyContinue
    if ($pyCmd) { $Python = $pyCmd.Source }
    else {
        $pyCmd = Get-Command py -ErrorAction SilentlyContinue
        if ($pyCmd) { $Python = $pyCmd.Source }
    }
}
if (-not $Python) { throw "Python not found in PATH" }

$env:JAVA_HOME = $jdk
$env:PATH = (Join-Path $jdk 'bin') + ';' + $env:PATH
Write-Host "JDK: $jdk"
Write-Host "Android SDK: $sdk"
Write-Host "Work dir: $workDir"

$classesDir = Join-Path $workDir 'classes'
New-Item -ItemType Directory -Force $workDir | Out-Null

function Reset-Dir([string]$path) {
    if (Test-Path $path) { Remove-Item -Recurse -Force $path }
    New-Item -ItemType Directory -Force $path | Out-Null
}

function Invoke-D8([string]$outDir, [string[]]$classFiles, [string]$extraClasspath) {
    Reset-Dir $outDir
    # Windows command lines are limited to ~8k characters; bundle the class
    # files into a temporary jar so d8 gets a single input argument.
    $root = $classFiles[0] -replace '\\dev\\.*$', ''
    $jarFile = Join-Path (Split-Path $outDir -Parent) ((Split-Path $outDir -Leaf) + '-input.jar')
    if (Test-Path $jarFile) { Remove-Item -Force $jarFile }
    & (Join-Path $jdk 'bin\jar.exe') cf $jarFile -C $root dev
    if ($LASTEXITCODE -ne 0) { throw "jar failed for $outDir" }
    $argsList = @('--release', '--min-api', '26', '--lib', $androidJar)
    if ($extraClasspath) { $argsList += @('--classpath', $extraClasspath) }
    $argsList += @('--output', $outDir, $jarFile)
    & $d8 @argsList
    if ($LASTEXITCODE -ne 0) { throw "d8 failed for $outDir" }
}

# Settings classes are always compiled because diag/streams compile against them.
Reset-Dir $classesDir
$settingsSources = @(Get-ChildItem (Join-Path $repo 'appforge-patches\tools\appforge-settings\dev\appforge\settings') -Filter '*.java' | ForEach-Object FullName)
if ($settingsSources.Count -eq 0) { throw 'No AppForge settings Java sources found' }
& $javac -source 8 -target 8 -Xlint:-options -classpath $androidJar -d $classesDir @settingsSources
if ($LASTEXITCODE -ne 0) { throw 'javac failed for appforge-settings' }

$targetsToBuild = if ($Target -eq 'all') { @('settings', 'diag', 'streams') } else { @($Target) }

if ($targetsToBuild -contains 'settings') {
    $settingsClasses = @(Get-ChildItem (Join-Path $classesDir 'dev\appforge\settings') -Filter '*.class' | ForEach-Object FullName)
    Invoke-D8 (Join-Path $workDir 'out-settings') $settingsClasses ''
}

if ($targetsToBuild -contains 'diag') {
    $diagClassesDir = Join-Path $workDir 'classes-diag'
    Reset-Dir $diagClassesDir
    $diagSources = @(Get-ChildItem (Join-Path $repo 'appforge-patches\tools\clone-diag\dev\appforge\diag') -Filter '*.java' | ForEach-Object FullName)
    & $javac -source 8 -target 8 -Xlint:-options -classpath "$androidJar;$classesDir" -d $diagClassesDir @diagSources
    if ($LASTEXITCODE -ne 0) { throw 'javac failed for clone-diag' }
    $diagClasses = @(Get-ChildItem $diagClassesDir -Recurse -Filter '*.class' | ForEach-Object FullName)
    Invoke-D8 (Join-Path $workDir 'out-diag') $diagClasses $classesDir
}

if ($targetsToBuild -contains 'streams') {
    $streamsClassesDir = Join-Path $workDir 'classes-streams'
    Reset-Dir $streamsClassesDir
    $streamsSources = @(Get-ChildItem (Join-Path $repo 'appforge-patches\tools\spoof-streams\dev\appforge\streams') -Filter '*.java' | ForEach-Object FullName)
    & $javac -source 8 -target 8 -Xlint:-options -classpath "$androidJar;$classesDir" -d $streamsClassesDir @streamsSources
    if ($LASTEXITCODE -ne 0) { throw 'javac failed for spoof-streams' }
    $streamsClasses = @(Get-ChildItem $streamsClassesDir -Recurse -Filter '*.class' | ForEach-Object FullName)
    Invoke-D8 (Join-Path $workDir 'out-streams') $streamsClasses $classesDir
}

& $Python (Join-Path $repo 'scripts\gen_dex_kt.py') --work-dir $workDir
if ($LASTEXITCODE -ne 0) { throw 'gen_dex_kt.py failed' }

Write-Host 'Helper DEX regeneration complete.'
