$ErrorActionPreference = 'Continue'
# The A/B of the clip after a reconnect: the build of this phase against the
# merged build, with the same script and the same station.
#
# In the second pass of the merged build (3rd of November) the check of the
# reconnect saved a clip that is a mixture: the first bytes are a frame of
# mpeg audio and the rest of the file is a transport stream (the packets are
# 188 bytes apart). The run of the build of this phase (rc6, in the morning)
# saved a clip with 9,114 whole frames - but that run played the station with
# the icy stream, and the run of the merged build played the station of the
# xtream route, which carries a transport stream.
#
# This script runs the same check with the build of this phase, with the phone
# in the same state as the run of the merged build (the app plays the station
# of the xtream route), so that the two runs can be compared.
#
# It measures the reading of the screen with both builds as well, because the
# readings that failed in the two passes of the merged build were all readings
# of the screen.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\merged-build-check-2026-11-03'
$ownApk = Join-Path $root 'radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk'
$mergedApk = Join-Path $root 'merged-check-worktree\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-f22712e3.apk'
$siblingApk = Join-Path $root 'validation\phase5-reliability\apk\RadioDroid-free-debug-DEV-0.86.912-morckx-0051cee9.apk'
$log = Join-Path $dir 'run-clip-ab.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the A/B of the clip after a reconnect begins'

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

# --- the build of this phase ------------------------------------------------------
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'reconnect-own') | Out-Null
Say 'the build of this phase goes on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $ownApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say ('    install: ' + $_) }
Start-Sleep -Seconds 3
Say ('    the package of the phone: ' + ((& $adb shell pm path net.programmierecke.radiodroid2 2>&1 | Out-String).Trim()))
& $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
Start-Sleep -Seconds 2

Say 'the check of the head of the time shift after a reconnect begins, with the build of this phase'
& $py (Join-Path $root 'scripts\phase4-reconnect-check.py') (Join-Path $dir 'reconnect-own') 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say ('    ' + $_) }
Say 'the check is over'

# --- the reading of the screen with the build of this phase -----------------------
Say 'the reading of the screen with the build of this phase'
& $py (Join-Path $dir 'dump-reliability.py') (Join-Path $dir 'dump-own') 20 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say ('    ' + $_) }

# --- the reading of the screen with the merged build ------------------------------
Say 'the merged build goes on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $mergedApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say ('    install: ' + $_) }
Start-Sleep -Seconds 3
& $adb shell am start -n net.programmierecke.radiodroid2/.ActivityMain | Out-Null
Start-Sleep -Seconds 6
& $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
Start-Sleep -Seconds 2
Say 'the reading of the screen with the merged build'
& $py (Join-Path $dir 'dump-reliability.py') (Join-Path $dir 'dump-merged') 20 2>&1 |
    ForEach-Object { $_.ToString() } | ForEach-Object { Say ('    ' + $_) }

# --- the end state ---------------------------------------------------------------
Say 'the app is stopped and the build of the reliability phase (0051cee9) goes back on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $siblingApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 2
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the A/B is over'
