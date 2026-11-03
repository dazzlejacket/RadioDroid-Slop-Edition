$ErrorActionPreference = 'Continue'
# The second pass of the merged build on the phone.
#
# The first pass (run-merged-build-check.ps1) left four questions open:
#
#   1. four checks of the full check of the phase failed, and every one of
#      them was a reading of the screen that came back empty - the log of the
#      phone shows `uiautomator` complaining ("UiAutomationService ... already
#      registered"). The reading of the screen is done by the tool of the
#      workspace, not by the app.
#   2. the check of the head of the time shift after a reconnect failed on
#      four checks as well, and the picture of the phone shows an app that
#      was not playing and a buffer that was empty.
#   3. the session of the storm did not run: "could not open the search".
#   4. the storm of the broken stream had no number of its own for this
#      build - the tree of the merge changed since the run of the morning.
#
# This script runs the same steps a second time, with the same build, and it
# takes the number of the storm. No setting of the user is touched.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\merged-build-check-2026-11-03'
$mergedApk = Join-Path $root 'merged-check-worktree\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-f22712e3.apk'
$siblingApk = Join-Path $root 'validation\phase5-reliability\apk\RadioDroid-free-debug-DEV-0.86.912-morckx-0051cee9.apk'
$broken = Join-Path $root 'validation\phase5-reliability\stream-server-broken-ts.py'
$log = Join-Path $dir 'run-merged-build-check-2.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

New-Item -ItemType Directory -Force -Path (Join-Path $dir 'features-2') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'reconnect-2') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'sessions-2') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'dump') | Out-Null

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the second pass of the merged build begins'

# --- the merged build goes on the phone -----------------------------------------
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
Say 'the merged build goes on the phone'
& $adb install -r -d $mergedApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 3
& $adb shell "dumpsys package net.programmierecke.radiodroid2 | grep lastUpdateTime" 2>&1 | ForEach-Object { Say ('the installation: ' + $_.ToString().Trim()) }

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

& $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
Start-Sleep -Seconds 2

# --- the reading of the screen, on its own --------------------------------------
Say 'the reading of the screen, twenty times in a row'
& $py (Join-Path $dir 'dump-reliability.py') (Join-Path $dir 'dump') 20 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say $_ }

# --- the check of the features of the phase, a second time ----------------------
Say 'the check of the features of the phase begins, the second time'
& $py (Join-Path $root 'scripts\phase4-check.py') (Join-Path $dir 'features-2') 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say $_ }
Say 'the check of the features of the phase is over'

# --- the check of the head of the time shift after a reconnect, a second time ----
Say 'the check of the head of the time shift after a reconnect begins, the second time'
& $py (Join-Path $root 'scripts\phase4-reconnect-check.py') (Join-Path $dir 'reconnect-2') 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say $_ }
Say 'the check of the head of the time shift after a reconnect is over'

# --- the storm: the same station, the same four minutes, the broken copy --------
Say 'the copy of the broken server goes up on 8101'
$env:STREAM_SERVER_PORT = '8101'
$env:STREAM_SERVER_LOG = Join-Path $dir 'broken-copy-log-2.txt'
Start-Process -FilePath $py -ArgumentList ('"' + $broken + '"') -WorkingDirectory $root -RedirectStandardOutput 'NUL' | Out-Null
Start-Sleep -Seconds 3
$listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
if ($listener) { Say ('the copy of the broken server runs, pid ' + $listener[0].OwningProcess) }
else { Say 'the copy of the broken server did not start' }

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8101 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

$env:RD_SESSIONS_DIR = Join-Path $dir 'sessions-2'
for ($attempt = 1; $attempt -le 2; $attempt++) {
    Say ('the session of the merged build begins, attempt ' + $attempt)
    & $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
        --list search --match exact --tag merged-build-2 2>&1 | ForEach-Object { $_.ToString() } |
        Select-Object -Last 45 | ForEach-Object { Say $_ }
    if (Test-Path (Join-Path $dir 'sessions-2\merged-build-2.json')) { Say 'the session wrote its report'; break }
    Say 'the session did not write a report, it is tried again'
    Start-Sleep -Seconds 10
}
Say 'the session of the merged build is over'

# --- the log of the app, as it was at the end -----------------------------------
& $adb logcat -d -v time 2>&1 | Select-String 'RadioPlayer|ExoPlayerWrapper|Timeshift|RadioDroid|PLAY:' |
    Select-Object -Last 600 | ForEach-Object { $_.ToString() } |
    ForEach-Object { [System.IO.File]::AppendAllText((Join-Path $dir 'app-log-at-the-end-2.txt'), $_ + "`r`n", $enc) }

# --- the end state ---------------------------------------------------------------
Say 'the copy of the broken server is stopped'
if ($listener) { Get-Process -Id $listener[0].OwningProcess -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue }
Start-Sleep -Seconds 2

Say 'the app is stopped and the build of the reliability phase (0051cee9) goes back on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $siblingApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 2

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the second pass is over'
