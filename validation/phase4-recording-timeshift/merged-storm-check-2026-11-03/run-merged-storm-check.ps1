$ErrorActionPreference = 'Continue'
# The storm of the broken stream in the build of the merge.
#
# The one measurement of the phase that was still open (§5.6 of the report): the
# storm had a number for the tree of the morning (9091e949, 105 events) and for
# every build of the two branches, but not for the build of the merge.
#
# - The build of the merge is installed on the phone: the tree 558fe66d, the
#   prototype of the merge of the two branches with the repair of the buffer,
#   17,576,021 bytes, sha256 d3ed7574d9f2b783...
# - The broken copy of the server of the phase of the reliability on 8101, with
#   STREAM_SERVER_LOG set, so that the traffic of the window survives.
# - The tunnel of the phone at 8099 -> 8101 for the window, back at 8099 -> 8099
#   at the end.
# - The station "Xtream Radio 1", four minutes, the list of the history: the
#   search of the app failed twice on this build (§4.19).
# - No setting of the user is touched: the time shift keeps its five minutes.
# - The data of the user is measured before and after.
# - At the end: the app is stopped, the copy of the server is stopped and the
#   package of the phase of the reliability (0051cee9) is back on the phone.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\merged-storm-check-2026-11-03'
$log = Join-Path $dir 'run-merged-storm-check.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

$mergedApk = Join-Path $root 'merged-check-worktree\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-558fe66d.apk'
$phase5Apk = Join-Path $root 'validation\phase5-reliability\apk\RadioDroid-free-debug-DEV-0.86.912-morckx-0051cee9.apk'
$broken = Join-Path $root 'validation\phase5-reliability\stream-server-broken-ts.py'

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

function SayUserData([string]$when) {
    Say ('the data of the user, ' + $when)
    $q = 'SELECT COUNT(*), SUM(CASE WHEN favourite=1 THEN 1 ELSE 0 END), SUM(CASE WHEN imported=1 THEN 1 ELSE 0 END) FROM stations'
    & $py (Join-Path $root 'scripts\query-device-db.py') $q 2>&1 |
        Select-Object -Last 3 | ForEach-Object { Say ('    ' + $_.ToString().Trim()) }
    & $py (Join-Path $root 'scripts\pull-prefs.py') 2>&1 |
        Select-Object -Last 6 | ForEach-Object { Say ('    ' + $_.ToString().Trim()) }
}

New-Item -ItemType Directory -Force -Path $dir | Out-Null
[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the check of the storm in the build of the merge begins'

# --- the ports before the window ------------------------------------------------
$busy = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
if ($busy) {
    Say ('the port 8101 is held by pid ' + $busy[0].OwningProcess + ' - the window cannot begin')
    exit 1
}
$good = Get-NetTCPConnection -LocalPort 8099 -State Listen -ErrorAction SilentlyContinue
if ($good) {
    Say ('the server in order runs, pid ' + $good[0].OwningProcess)
} else {
    Say 'the server in order does not run - the window cannot begin'
    exit 1
}
Say ('the tunnel before the window: ' + ((& $adb reverse --list | Out-String).Trim()))

SayUserData 'before the window'

# --- the broken copy of the server on 8101 --------------------------------------
$env:STREAM_SERVER_LOG = Join-Path $dir 'broken-copy-log.txt'
Start-Process -FilePath $py -ArgumentList ('"' + $broken + '"') -WorkingDirectory $root -RedirectStandardOutput 'NUL' | Out-Null
Start-Sleep -Seconds 3
$listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
if (-not $listener) {
    Say 'the broken copy of the server did not start'
    exit 1
}
Say ('the broken copy of the server is started, pid ' + $listener[0].OwningProcess)
Say ('its log is kept in ' + $env:STREAM_SERVER_LOG)

# --- the build of the merge on the phone ----------------------------------------
Say ('the package of the merge is installed: ' + (Split-Path $mergedApk -Leaf))
& $adb install -r -d $mergedApk 2>&1 | Select-Object -Last 2 | ForEach-Object { Say ('    ' + $_.ToString().Trim()) }
Start-Sleep -Seconds 2
$version = (& $adb shell dumpsys package net.programmierecke.radiodroid2 2>&1 |
    Select-String 'versionName|lastUpdateTime' | ForEach-Object { $_.Line.Trim() }) -join ' | '
Say ('the package on the phone: ' + $version)

# --- the tunnel of the phone points at the broken copy --------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8101 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

# --- the screen of the phone ----------------------------------------------------
& $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
Start-Sleep -Seconds 2
& $adb shell wm dismiss-keyguard | Out-Null
Start-Sleep -Seconds 1
Say ('the phone is awake: ' + ((& $adb shell dumpsys power 2>&1 | Select-String 'mWakefulness=' | Select-Object -First 1).Line.Trim()))

# --- the run: the same station, the same four minutes --------------------------
$env:RD_SESSIONS_DIR = Join-Path $dir 'sessions-merged-storm'
Say 'session merged-storm begins'
& $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
    --list History --match exact --tag merged-storm 2>&1 | ForEach-Object { $_.ToString() } |
    Select-Object -Last 40 | ForEach-Object { Say $_ }
Say 'session merged-storm is over'

# --- the end state --------------------------------------------------------------
& $adb shell am force-stop net.programmierecke.radiodroid2 2>&1 | Out-Null
Say 'the app is stopped'

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

$listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
if ($listener) {
    Stop-Process -Id $listener[0].OwningProcess -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 2
    Say 'the broken copy of the server is stopped'
}

Say ('the package of the phase of the reliability goes back on the phone: ' + (Split-Path $phase5Apk -Leaf))
& $adb install -r -d $phase5Apk 2>&1 | Select-Object -Last 2 | ForEach-Object { Say ('    ' + $_.ToString().Trim()) }
Start-Sleep -Seconds 2
& $adb shell am force-stop net.programmierecke.radiodroid2 2>&1 | Out-Null
$version = (& $adb shell dumpsys package net.programmierecke.radiodroid2 2>&1 |
    Select-String 'versionName|lastUpdateTime' | ForEach-Object { $_.Line.Trim() }) -join ' | '
Say ('the package on the phone: ' + $version)

SayUserData 'after the window'
Say 'the check is over'
