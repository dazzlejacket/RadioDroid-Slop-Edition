$ErrorActionPreference = 'Continue'
# The base of the two branches on the phone.
#
# The question of the 3rd of November: the storm of the broken stream follows
# the build - 663 rebuffering events with the build of the recording phase,
# 111 with the build of the reliability phase. The base of the two branches
# (0209ef73) has never been on the phone, so the third point of the
# comparison was missing.
#
# This script puts the base on the phone, plays the same station for the same
# four minutes against the same broken copy with the same script, and puts
# the build of the recording phase back on the phone afterwards.
#
# No setting of the user is touched. The tunnel goes back to 8099 -> 8099.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\base-build-check-2026-11-03'
$baseApk = 'C:\Users\grego\Documents\Codex Projects\radiodroid-base-check\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-0209ef73.apk'
$ownApk = Join-Path $root 'radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk'
$log = Join-Path $dir 'run-base-check.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

New-Item -ItemType Directory -Force -Path $dir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'sessions') | Out-Null

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the check of the base build begins'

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

# --- the base build on the phone ----------------------------------------------
Say ('the base build goes on the phone: ' + (Split-Path $baseApk -Leaf))
$hash = (Get-FileHash -Algorithm SHA256 -Path $baseApk).Hash
Say ('the sha256 of the package: ' + $hash)
& $adb install -r -d $baseApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 3
$installed = (& $adb shell pm path net.programmierecke.radiodroid2 2>&1 | Out-String).Trim()
Say ('the package of the phone: ' + $installed)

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

# --- the session: the same station, the same four minutes --------------------
$env:RD_SESSIONS_DIR = Join-Path $dir 'sessions'
Say 'the session of the base build begins'
& $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
    --list search --match exact --tag base-build 2>&1 | ForEach-Object { $_.ToString() } |
    Select-Object -Last 45 | ForEach-Object { Say $_ }
Say 'the session of the base build is over'

# --- the log of the app, as it was at the end --------------------------------
& $adb logcat -d -v time 2>&1 | Select-String 'RadioDroid|ExoPlayer|net.programmierecke' |
    Select-Object -Last 900 | ForEach-Object { $_.ToString() } |
    ForEach-Object { [System.IO.File]::AppendAllText((Join-Path $dir 'app-log-at-the-end.txt'), $_ + "`r`n", $enc) }

# --- the build of the recording phase goes back on the phone ------------------
Say 'the app is stopped and the build of the recording phase (97f1d263) goes back on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $ownApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 2

# --- the end state ------------------------------------------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the check is over'
