$ErrorActionPreference = 'Continue'
# The A/B of the fix: the build with the fix and the build without it, with
# the same steps and the same phone.
#
# The check of the mixing plays the station with the transport stream, then
# the station with the mpeg audio - without restarting the app - and then
# saves the whole buffer of the time shift as a clip. Without the fix the
# clip carries the bytes of both stations; with the fix it carries one.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\merged-build-check-2026-11-03'
$fixedApk = Join-Path $root 'radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-0ac08143.apk'
$oldApk = Join-Path $root 'old-build-worktree\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk'
$siblingApk = Join-Path $root 'validation\phase5-reliability\apk\RadioDroid-free-debug-DEV-0.86.912-morckx-0051cee9.apk'
$log = Join-Path $dir 'run-mixing-ab.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the A/B of the fix begins'

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

function Run([string]$apk, [string]$name) {
    $folder = Join-Path $dir ('mixing-' + $name)
    New-Item -ItemType Directory -Force -Path $folder | Out-Null
    Say ('--- ' + $name + ' ---')
    & $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
    Start-Sleep -Seconds 2
    & $adb install -r -d $apk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say ('    install: ' + $_) }
    Start-Sleep -Seconds 3
    Say ('    the package of the phone: ' + ((& $adb shell pm path net.programmierecke.radiodroid2 2>&1 | Out-String).Trim()))
    & $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
    Start-Sleep -Seconds 2
    & $py (Join-Path $dir 'mixing-check.py') $folder 2>&1 |
        ForEach-Object { $_.ToString() } | ForEach-Object { Say ('    ' + $_) }
}

Run $oldApk 'without-the-fix'
Run $fixedApk 'with-the-fix'

Say 'the app is stopped and the build of the reliability phase (0051cee9) goes back on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $siblingApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 2
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the A/B of the fix is over'
