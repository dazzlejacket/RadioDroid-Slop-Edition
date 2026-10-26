# Runs a Gradle task for RadioDroid with the pinned local toolchain.
#
# The script sets JAVA_HOME (JDK 17) and ANDROID_HOME / ANDROID_SDK_ROOT and
# then delegates to the Gradle wrapper of the project.
#
#   scripts\run-gradle.ps1 :app:testFreeDebugUnitTest
#   scripts\run-gradle.ps1 :app:assembleFreeDebug
#
# The output of the build is written into build-logs\<name>.log, so that it can
# be read after the build and so that a build that only writes into the error
# stream does not stop the script.
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$Task,

    [string]$Name = 'gradle',

    [switch]$Quiet
)

$ErrorActionPreference = 'Continue'
$projectRoot = Split-Path -Parent $PSScriptRoot

# More than one task can be given at once, separated by a space.
$tasks = @($Task -split '\s+' | Where-Object { $_ -ne '' })

$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

if (-not (Test-Path $env:JAVA_HOME)) {
    Write-Error "JDK 17 was not found at $env:JAVA_HOME. Run scripts\setup-local.ps1 first."
    exit 1
}

$logDir = Join-Path $projectRoot 'build-logs'
if (-not (Test-Path $logDir)) {
    New-Item -ItemType Directory -Force -Path $logDir | Out-Null
}
$logFile = Join-Path $logDir ($Name + '.log')

$gradlew = Join-Path $projectRoot 'gradlew.bat'
$gradleArgs = @('-p', $projectRoot) + $tasks + @('--console=plain', '--stacktrace')

Write-Host "JAVA_HOME    = $env:JAVA_HOME"
Write-Host "ANDROID_HOME = $env:ANDROID_HOME"
Write-Host "gradle       : $($tasks -join ' ')"
Write-Host "log          : $logFile"
Write-Host ''

$started = Get-Date
& $gradlew @gradleArgs 2>&1 | Out-File -FilePath $logFile -Encoding utf8
$exitCode = $LASTEXITCODE

$elapsed = (Get-Date) - $started
Write-Host ''
Write-Host ("gradle exit code {0} after {1:hh\:mm\:ss}" -f $exitCode, $elapsed)

if (-not $Quiet) {
    Write-Host ''
    Write-Host '--- last 30 lines of the log ---'
    Get-Content $logFile -Tail 30 | ForEach-Object { Write-Host $_ }
}

exit $exitCode
