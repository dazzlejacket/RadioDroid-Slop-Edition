$ErrorActionPreference = 'Continue'
# The merged build on the phone - the features of the phase on the tree that
# the merge of the two branches produces.
#
# What the earlier run of the merged tree (merged-tree-check-2026-11-03) did
# NOT do: it measured the storm of the broken stream and the spool of the time
# shift, but it never ran the unit tests of the two branches on the tree (that
# is in the log of the build) and it never ran the features of the phase on
# the phone: the recording, the change of the station, the saving of a part of
# the stream, the head of the time shift after a reconnect.
#
# The tree is the one that `git merge-tree --write-tree` wrote into the object
# store (8a978193), with the one conflict - PROJECT_STATUS.md - resolved
# mechanically (my Phase 24 section, then the Phase 25 section) in the commit
# f22712e3. **No branch was moved, no merge was done, nothing was pushed.**
# The merge stays the decision of the owner of the workspace.
#
# The script installs the merged build, runs the three checks of the phase,
# measures the storm with the same station and the same four minutes, and puts
# the build of the reliability phase back on the phone afterwards. The setting
# of the user is not touched.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\merged-build-check-2026-11-03'
$mergedApk = Join-Path $root 'merged-check-worktree\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-f22712e3.apk'
$siblingApk = Join-Path $root 'validation\phase5-reliability\apk\RadioDroid-free-debug-DEV-0.86.912-morckx-0051cee9.apk'
$broken = Join-Path $root 'validation\phase5-reliability\stream-server-broken-ts.py'
$log = Join-Path $dir 'run-merged-build-check.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

New-Item -ItemType Directory -Force -Path $dir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'features') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'clip') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'reconnect') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'sessions') | Out-Null

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the check of the merged build begins'

# --- the build ------------------------------------------------------------------
if (-not (Test-Path $mergedApk)) { Say ('the package is not there: ' + $mergedApk); exit 1 }
Say ('the package: ' + (Split-Path $mergedApk -Leaf))
Say ('the size of the package: ' + (Get-Item $mergedApk).Length)
Say ('the sha256 of the package: ' + (Get-FileHash -Algorithm SHA256 -Path $mergedApk).Hash)

# --- the good server is on 8099 and stays there ---------------------------------
$listener = Get-NetTCPConnection -LocalPort 8099 -State Listen -ErrorAction SilentlyContinue
if ($listener) { Say ('the good server runs, pid ' + $listener[0].OwningProcess) }
else { Say 'the good server does not run - the checks need it on 8099'; exit 1 }

# --- the merged build goes on the phone -----------------------------------------
Say 'the app is stopped'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
Say 'the merged build goes on the phone'
& $adb install -r -d $mergedApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 3

# --- the package of the phone, pulled out and compared --------------------------
$pm = (& $adb shell pm path net.programmierecke.radiodroid2 2>&1 | Out-String).Trim()
Say ('the package of the phone: ' + $pm)
$real = $pm -replace '^package:',''
$pulled2 = Join-Path $dir 'base-apk-of-the-phone.apk'
& $adb pull $real $pulled2 2>&1 | Select-Object -Last 1 | ForEach-Object { Say ('the pull: ' + $_) }
if (Test-Path $pulled2) {
    Say ('the size of the package of the phone: ' + (Get-Item $pulled2).Length)
    Say ('the sha256 of the package of the phone: ' + (Get-FileHash -Algorithm SHA256 -Path $pulled2).Hash)
}
& $adb shell "dumpsys package net.programmierecke.radiodroid2 | grep lastUpdateTime" 2>&1 | ForEach-Object { Say ('the installation: ' + $_.ToString().Trim()) }

# --- the tunnel of the phone ----------------------------------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

# --- the screen of the phone ----------------------------------------------------
& $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
Start-Sleep -Seconds 2
Say ('the phone is awake: ' + ((& $adb shell "dumpsys power | grep mWakefulness=" 2>&1 | Out-String).Trim()))

# --- the check of the features of the phase -------------------------------------
Say 'the check of the features of the phase begins'
& $py (Join-Path $root 'scripts\phase4-check.py') (Join-Path $dir 'features') 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say $_ }
Say 'the check of the features of the phase is over'

# --- the check of the saving of a part of the stream ----------------------------
Say 'the check of the saving of a part of the stream begins'
& $py (Join-Path $root 'scripts\phase4-clip-check.py') (Join-Path $dir 'clip') 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say $_ }
Say 'the check of the saving of a part of the stream is over'

# --- the check of the head of the time shift after a reconnect -------------------
Say 'the check of the head of the time shift after a reconnect begins'
& $py (Join-Path $root 'scripts\phase4-reconnect-check.py') (Join-Path $dir 'reconnect') 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say $_ }
Say 'the check of the head of the time shift after a reconnect is over'

# --- the storm: the same station, the same four minutes, the broken copy --------
Say 'the copy of the broken server goes up on 8101'
$env:STREAM_SERVER_PORT = '8101'
$env:STREAM_SERVER_LOG = Join-Path $dir 'broken-copy-log.txt'
Start-Process -FilePath $py -ArgumentList ('"' + $broken + '"') -WorkingDirectory $root -RedirectStandardOutput 'NUL' | Out-Null
Start-Sleep -Seconds 3
$listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
if ($listener) { Say ('the copy of the broken server runs, pid ' + $listener[0].OwningProcess) }
else { Say 'the copy of the broken server did not start' }

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8101 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

$env:RD_SESSIONS_DIR = Join-Path $dir 'sessions'
Say 'the session of the merged build begins'
& $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
    --list search --match exact --tag merged-build 2>&1 | ForEach-Object { $_.ToString() } |
    Select-Object -Last 45 | ForEach-Object { Say $_ }
Say 'the session of the merged build is over'

# --- the log of the app, as it was at the end -----------------------------------
& $adb logcat -d -v time 2>&1 | Select-String 'RadioDroid|ExoPlayer|net.programmierecke' |
    Select-Object -Last 900 | ForEach-Object { $_.ToString() } |
    ForEach-Object { [System.IO.File]::AppendAllText((Join-Path $dir 'app-log-at-the-end.txt'), $_ + "`r`n", $enc) }

# --- the end state ---------------------------------------------------------------
Say 'the copy of the broken server is stopped'
Get-Process -Id $listener[0].OwningProcess -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
Start-Sleep -Seconds 2

Say 'the app is stopped and the build of the reliability phase (0051cee9) goes back on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $siblingApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 2

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the check is over'
