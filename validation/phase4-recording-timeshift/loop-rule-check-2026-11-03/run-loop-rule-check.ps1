$ErrorActionPreference = 'Continue'
# An independent check of the rule of the loop of the reliability phase, with
# the build that is on the phone (f649c77e), against the broken copy of the
# server on 8101.
#
# Nothing is installed: the build on the phone is the one of the reliability
# phase and it stays there. The setting of the user is not touched either: the
# file of the preferences is not written at all, and the time shift keeps its
# five minutes. The same station, the same four minutes and the same script
# as the runs of the storm of this phase, so that the numbers stand next to
# them.
#
# At the end: the tunnel is back at 8099 -> 8099, the copy of the server is
# stopped, and the build on the phone is untouched.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\loop-rule-check-2026-11-03'
$log = Join-Path $dir 'run-loop-rule-check.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

New-Item -ItemType Directory -Force -Path $dir | Out-Null
[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the check of the rule of the loop begins'

# --- the build on the phone is only read, never written ------------------------
$version = (& $adb shell dumpsys package net.programmierecke.radiodroid2 2>&1 |
    Select-String 'versionName' | Select-Object -First 1).Line
Say ('the build on the phone is only read: ' + $version.Trim())

# --- the broken copy of the server on 8101 -------------------------------------
$broken = Join-Path $root 'validation\phase5-reliability\stream-server-broken-ts.py'
$listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
$started = $false
if ($listener) {
    Say ('the broken copy of the server runs already, pid ' + $listener[0].OwningProcess)
} else {
    Start-Process -FilePath $py -ArgumentList ('"' + $broken + '"') -WorkingDirectory $root -RedirectStandardOutput 'NUL' | Out-Null
    Start-Sleep -Seconds 3
    $listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
    if ($listener) {
        $started = $true
        Say ('the broken copy of the server is started, pid ' + $listener[0].OwningProcess)
    } else {
        Say 'the broken copy of the server did not start'
        exit 1
    }
}

# --- the tunnel of the phone points at the broken copy -------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8101 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

# --- the screen of the phone ---------------------------------------------------
& $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
Start-Sleep -Seconds 2
& $adb shell wm dismiss-keyguard | Out-Null
Start-Sleep -Seconds 1
Say ('the phone is awake: ' + ((& $adb shell dumpsys power 2>&1 | Select-String 'mWakefulness=' | Select-Object -First 1).Line.Trim()))

# --- the run: the same station, the same four minutes -------------------------
$env:RD_SESSIONS_DIR = Join-Path $dir 'sessions-loop-rule-check'
Say 'session loop-rule-check begins'
& $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
    --list search --match exact --tag loop-rule-check 2>&1 | ForEach-Object { $_.ToString() } |
    Select-Object -Last 40 | ForEach-Object { Say $_ }
Say 'session loop-rule-check is over'

# --- the end state -------------------------------------------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

if ($started) {
    $listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
    if ($listener) {
        Stop-Process -Id $listener[0].OwningProcess -ErrorAction SilentlyContinue
        Start-Sleep -Seconds 2
        Say 'the broken copy of the server is stopped'
    }
}

$version = (& $adb shell dumpsys package net.programmierecke.radiodroid2 2>&1 |
    Select-String 'versionName' | Select-Object -First 1).Line
Say ('the build on the phone is untouched: ' + $version.Trim())
Say 'the check is over'
