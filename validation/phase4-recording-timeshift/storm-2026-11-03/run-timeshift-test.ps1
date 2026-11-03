$ErrorActionPreference = 'Continue'
# The decisive test for the question of the 3 November:
# is the storm of the broken stream caused by the time shift of this phase,
# or by the playback fixes of the other phase that this branch does not have?
#
# The same build, the same phone, the same broken server, the same four
# minutes, the same script - the only difference is the setting of the buffer
# of the time shift. The setting switches the spool off, so the feed of the
# bytes of the stream into the spool does nothing, and no new build is needed.
#
# The setting is the data of the user, so it is set back to 5 minutes at the
# end, and the file of the preferences is checked before and after.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\storm-2026-11-03'
$apk = Join-Path $root 'radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk'
$log = Join-Path $dir 'run-timeshift-test.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

function Run-Session([string]$tag) {
    $env:RD_SESSIONS_DIR = Join-Path $dir ('sessions-' + $tag)
    Say ("session " + $tag + " begins")
    & $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
        --list search --match exact --tag $tag 2>&1 | ForEach-Object { $_.ToString() } |
        Select-Object -Last 40 | ForEach-Object { Say $_ }
    Say ("session " + $tag + " is over")
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the test of the time shift begins'

# --- the broken copy of the server on 8101 -------------------------------------
$broken = Join-Path $root 'validation\phase5-reliability\stream-server-broken-ts.py'
$listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
if ($listener) {
    Say ('the broken copy of the server runs already, pid ' + $listener[0].OwningProcess)
} else {
    Start-Process -FilePath $py -ArgumentList ('"' + $broken + '"') -WorkingDirectory $root -RedirectStandardOutput 'NUL' | Out-Null
    Start-Sleep -Seconds 3
    $listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
    if ($listener) { Say ('the broken copy of the server is started, pid ' + $listener[0].OwningProcess) }
    else { Say 'the broken copy of the server did not start' ; exit 1 }
}

# --- the build of this phase on the phone --------------------------------------
Say 'the build of the recording phase (97f1d263) goes on the phone'
& $adb install -r -d $apk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 2

# --- the tunnel of the phone points at the broken copy ------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8101 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

# --- the screen of the phone ---------------------------------------------------
& $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
Start-Sleep -Seconds 2
& $adb shell wm dismiss-keyguard | Out-Null
Start-Sleep -Seconds 1
Say ('the phone is awake: ' + ((& $adb shell dumpsys power 2>&1 | Select-String 'mWakefulness=' | Select-Object -First 1).Line.Trim()))

# --- the first run: the time shift is on --------------------------------------
Say 'the setting of the time shift is 5 minutes (the setting of the user)'
Run-Session 'timeshift-on'

# --- the second run: the time shift is off ------------------------------------
Say 'the app is stopped and the setting of the time shift is set to 0'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $py (Join-Path $root 'scripts\set-timeshift.py') 0 2>&1 | ForEach-Object { $_.ToString() } |
    ForEach-Object { Say $_ }

Run-Session 'timeshift-off'

# --- the setting of the user goes back ----------------------------------------
Say 'the app is stopped and the setting of the time shift goes back to 5 minutes'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $py (Join-Path $root 'scripts\set-timeshift.py') 5 2>&1 | ForEach-Object { $_.ToString() } |
    ForEach-Object { Say $_ }

# --- the end state -------------------------------------------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the build of the recording phase stays on the phone'
Say 'the test is over'
