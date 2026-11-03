$ErrorActionPreference = 'Continue'
# The A/B of this phase, the second time, in the order of the other phase:
# the half in order FIRST (the tunnel 8099 -> 8099), then the broken half
# (the tunnel 8099 -> 8101), and back to 8099 -> 8099 at the end.
#
# The first A/B of this phase (clean-ab-2026-11-03) ran the other way round:
# the broken half first, then the half in order. Both halves of it are pure
# runs with a witness in the log of the server that answered them, so the
# order is not a condition of the numbers - but the table of the other phase
# is written in this order, and this run gives the pair in that order.
#
# Same build, same phone, same station, same script, same four minutes per
# half. Nothing else touches the phone in the window, and no setting of the
# user is touched.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\clean-ab-2-2026-11-03'
$ownApk = Join-Path $root 'radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk'
$log = Join-Path $dir 'run-clean-ab-2.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

New-Item -ItemType Directory -Force -Path $dir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'sessions') | Out-Null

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

function Run-Session([string]$tag) {
    $env:RD_SESSIONS_DIR = Join-Path $dir 'sessions'
    Say ("session " + $tag + " begins")
    & $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
        --list search --match exact --tag $tag 2>&1 | ForEach-Object { $_.ToString() } |
        Select-Object -Last 45 | ForEach-Object { Say $_ }
    Say ("session " + $tag + " is over")
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the second clean A/B of this phase begins (the half in order first)'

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
Say ('the build of this phase goes on the phone: ' + (Split-Path $ownApk -Leaf))
Say ('the sha256 of the package: ' + (Get-FileHash -Algorithm SHA256 -Path $ownApk).Hash)
& $adb install -r -d $ownApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 3

# --- the first half: the server in order ---------------------------------------
Say 'the tunnel points at the server in order (8099 -> 8099)'
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Wake-Up
Run-Session 'clean-ab-2-in-order'

# --- the second half: the broken copy ------------------------------------------
Say 'the app is stopped and the tunnel points at the broken copy (8099 -> 8101)'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 3
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8101 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Wake-Up
Run-Session 'clean-ab-2-broken'

# --- the end -------------------------------------------------------------------
Say 'the app is stopped and the tunnel goes back to the server in order'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))

$listener = Get-NetTCPConnection -LocalPort 8101 -State Listen -ErrorAction SilentlyContinue
if ($listener) {
    Stop-Process -Id $listener[0].OwningProcess -Force
    Start-Sleep -Seconds 2
    Say 'the broken copy of the server is stopped'
} else {
    Say 'the broken copy of the server was already stopped'
}

$pkg = (& $adb shell pm path net.programmierecke.radiodroid2 2>&1 | Out-String).Trim()
$apkPath = ($pkg -replace '^package:', '').Trim()
Say ('the package of the phone: ' + ((& $adb shell ls -l $apkPath 2>&1 | Out-String).Trim()))
Say 'the second clean A/B is over'
