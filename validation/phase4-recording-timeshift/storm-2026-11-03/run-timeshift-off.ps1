$ErrorActionPreference = 'Continue'
# The second half of the test of the time shift: the same build, the same
# phone, the same broken server and the same four minutes, but the buffer of
# the time shift is switched off (the setting 0 minutes), so that the feed of
# the bytes of the stream into the spool does nothing.
#
# The setting is the data of the user, so it goes back to 5 minutes at the end.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\storm-2026-11-03'
$log = Join-Path $dir 'run-timeshift-off.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

function Wake-Up {
    & $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
    Start-Sleep -Seconds 2
    & $adb shell wm dismiss-keyguard | Out-Null
    Start-Sleep -Seconds 1
    Say ('the phone is awake: ' + ((& $adb shell dumpsys power 2>&1 | Select-String 'mWakefulness=' | Select-Object -First 1).Line.Trim()))
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the second half of the test begins'

# --- the broken copy of the server on 8101 -------------------------------------
$listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
if ($listener) {
    Say ('the broken copy of the server runs, pid ' + $listener[0].OwningProcess)
} else {
    $broken = Join-Path $root 'validation\phase5-reliability\stream-server-broken-ts.py'
    Start-Process -FilePath $py -ArgumentList ('"' + $broken + '"') -WorkingDirectory $root -RedirectStandardOutput 'NUL' | Out-Null
    Start-Sleep -Seconds 3
    $listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
    if (-not $listener) { Say 'the broken copy of the server did not start' ; exit 1 }
    Say ('the broken copy of the server is started, pid ' + $listener[0].OwningProcess)
}

# --- the tunnel of the phone points at the broken copy ------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8101 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

# --- the setting of the time shift goes to 0 ----------------------------------
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $py (Join-Path $root 'scripts\set-timeshift.py') 0 2>&1 | ForEach-Object { $_.ToString() } |
    ForEach-Object { Say $_ }

# --- the session ---------------------------------------------------------------
Wake-Up
$env:RD_SESSIONS_DIR = Join-Path $dir 'sessions-timeshift-off'
Say 'session timeshift-off begins'
& $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
    --list search --match exact --tag timeshift-off 2>&1 | ForEach-Object { $_.ToString() } |
    Select-Object -Last 40 | ForEach-Object { Say $_ }
Say 'session timeshift-off is over'

# --- the setting of the user goes back ----------------------------------------
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $py (Join-Path $root 'scripts\set-timeshift.py') 5 2>&1 | ForEach-Object { $_.ToString() } |
    ForEach-Object { Say $_ }

# --- the end state -------------------------------------------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the build of the recording phase stays on the phone'
Say 'the second half is over'
