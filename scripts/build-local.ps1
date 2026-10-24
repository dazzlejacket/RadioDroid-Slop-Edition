<#
.SYNOPSIS
    Runs a Gradle task for RadioDroid with the pinned local toolchain.

.DESCRIPTION
    Sets JAVA_HOME (JDK 17), ANDROID_HOME / ANDROID_SDK_ROOT and then
    delegates to the Gradle wrapper. All arguments are passed through to
    Gradle, e.g.

        scripts\build-local.ps1 :app:assembleFreeDebug
        scripts\build-local.ps1 :app:testFreeDebugUnitTest
        scripts\build-local.ps1 :app:assembleFreeDebug :app:assemblePlayDebug

    If the project has no local.properties yet, it is created automatically.

.PARAMETER Task
    Gradle task(s) to run. Defaults to ':app:assembleFreeDebug'.

.PARAMETER SdkDir
    Android SDK root. Auto-detected when omitted.

.PARAMETER JdkDir
    JDK 17 home. Auto-detected when omitted.

.PARAMETER LogFile
    Optional path for a full transcript of the build output.
#>
[CmdletBinding()]
param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$Task = @(':app:assembleFreeDebug'),

    [string]$SdkDir,
    [string]$JdkDir,
    [string]$LogFile
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

$setupScript = Join-Path $PSScriptRoot 'setup-local.ps1'
if (-not (Test-Path (Join-Path $projectRoot 'local.properties'))) {
    & $setupScript -SdkDir $SdkDir -JdkDir $JdkDir
}

# Reuse the auto-detection from setup-local.ps1 without rewriting the file.
$detected = & $setupScript -SdkDir $SdkDir -JdkDir $JdkDir 6>&1 | Out-String
$env:JAVA_HOME = ([regex]::Match($detected, 'JDK 17\s*:\s*(.+)')).Groups[1].Value.Trim()
$env:ANDROID_HOME = ([regex]::Match($detected, 'Android SDK\s*:\s*(.+)')).Groups[1].Value.Trim()
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

if (-not $env:JAVA_HOME) { throw 'Could not resolve JDK 17.' }
if (-not $env:ANDROID_HOME) { throw 'Could not resolve the Android SDK.' }

$gradlew = if ($IsWindows -or $env:OS -eq 'Windows_NT') { 'gradlew.bat' } else { 'gradlew' }
$gradleArgs = @('-p', $projectRoot) + $Task

Write-Host "JAVA_HOME    = $env:JAVA_HOME"
Write-Host "ANDROID_HOME = $env:ANDROID_HOME"
Write-Host "gradle       : $($Task -join ' ')"
Write-Host ''

$started = Get-Date
if ($LogFile) {
    $logDir = Split-Path -Parent $LogFile
    if ($logDir -and -not (Test-Path $logDir)) { New-Item -ItemType Directory -Force -Path $logDir | Out-Null }
    & (Join-Path $projectRoot $gradlew) @gradleArgs 2>&1 | Tee-Object -FilePath $LogFile
    $exitCode = $LASTEXITCODE
} else {
    & (Join-Path $projectRoot $gradlew) @gradleArgs
    $exitCode = $LASTEXITCODE
}

$elapsed = (Get-Date) - $started
Write-Host ''
Write-Host ("gradle exit code {0} after {1:hh\:mm\:ss}" -f $exitCode, $elapsed)
exit $exitCode
