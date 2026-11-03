$ErrorActionPreference = 'Continue'
# The tree that the merge would produce, on the phone.
#
# The question of the 3rd of November: does the rule of the loop of the
# reliability phase repair the storm of the broken stream on top of the
# recording code of this phase?
#
# The tree is the one that `git merge-tree --write-tree` wrote into the
# object store (9091e949). It was unpacked with `git archive` into a folder
# outside the workspace and built there. **No branch was moved, no commit was
# made, no merge was done** - the merge stays the decision of the owner.
#
# The script plays the same station for the same four minutes against the
# same broken copy with the same script, and puts the build of the recording
# phase back on the phone afterwards. No setting of the user is touched.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\merged-tree-check-2026-11-03'
$mergedApk = 'C:\Users\grego\Documents\Codex Projects\radiodroid-merged-check\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-No commit hash.apk'
$ownApk = Join-Path $root 'radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk'
$log = Join-Path $dir 'run-merged-check.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

New-Item -ItemType Directory -Force -Path $dir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $dir 'sessions') | Out-Null

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the check of the merged tree begins'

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

# --- the merged build on the phone ---------------------------------------------
Say ('the build of the merged tree goes on the phone: ' + (Split-Path $mergedApk -Leaf))
$hash = (Get-FileHash -Algorithm SHA256 -Path $mergedApk).Hash
Say ('the sha256 of the package: ' + $hash)
& $adb install -r -d $mergedApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 3
Say ('the package of the phone: ' + ((& $adb shell pm path net.programmierecke.radiodroid2 2>&1 | Out-String).Trim()))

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

# --- the session: the same station, the same four minutes ---------------------
$env:RD_SESSIONS_DIR = Join-Path $dir 'sessions'
Say 'the session of the merged tree begins'
& $py (Join-Path $root 'scripts\long-session.py') --station 'Xtream Radio 1' --minutes 4 `
    --list search --match exact --tag merged-tree 2>&1 | ForEach-Object { $_.ToString() } |
    Select-Object -Last 45 | ForEach-Object { Say $_ }
Say 'the session of the merged tree is over'

# --- the log of the app, as it was at the end ---------------------------------
& $adb logcat -d -v time 2>&1 | Select-String 'RadioDroid|ExoPlayer|net.programmierecke' |
    Select-Object -Last 900 | ForEach-Object { $_.ToString() } |
    ForEach-Object { [System.IO.File]::AppendAllText((Join-Path $dir 'app-log-at-the-end.txt'), $_ + "`r`n", $enc) }

# --- the build of the recording phase goes back on the phone -------------------
Say 'the app is stopped and the build of the recording phase (97f1d263) goes back on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $ownApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 2

# --- the end state -------------------------------------------------------------
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the check is over'
