$ErrorActionPreference = 'Continue'
# The A/B of the reading of the screen: the merged build against the build of
# this phase, one after the other, on the same phone.
#
# The reading of the screen is done by `uiautomator dump`. In the two runs of
# the merged build of the 3rd of November it came back empty several times,
# and every check that failed was a check that reads the screen. This script
# measures the reading twenty times with the merged build and twenty times
# with the build of this phase, so that the tool and the build can be told
# apart.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$dir = Join-Path $root 'validation\phase4-recording\merged-build-check-2026-11-03'
$mergedApk = Join-Path $root 'merged-check-worktree\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-f22712e3.apk'
$ownApk = Join-Path $root 'radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk'
$siblingApk = Join-Path $root 'validation\phase5-reliability\apk\RadioDroid-free-debug-DEV-0.86.912-morckx-0051cee9.apk'
$log = Join-Path $dir 'run-dump-ab.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

function Say([string]$text) {
    $line = ('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text)
    Write-Output $line
    [System.IO.File]::AppendAllText($log, $line + "`r`n", $enc)
}

[System.IO.File]::WriteAllText($log, '', $enc)
Say 'the A/B of the reading of the screen begins'

& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null

function Measure([string]$apk, [string]$name) {
    Say ('--- ' + $name + ' ---')
    & $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
    Start-Sleep -Seconds 2
    & $adb install -r -d $apk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say ('    install: ' + $_) }
    Start-Sleep -Seconds 3
    & $adb shell am start -n net.programmierecke.radiodroid2/.ActivityMain | Out-Null
    Start-Sleep -Seconds 6
    & $adb shell input keyevent KEYCODE_WAKEUP | Out-Null
    Start-Sleep -Seconds 2
    Say ('    the app is open: ' + ((& $adb shell "dumpsys activity activities | grep -c ActivityMain" 2>&1 | Out-String).Trim()))
    & $py (Join-Path $dir 'dump-reliability.py') (Join-Path $dir ('dump-' + $name)) 20 2>&1 |
        ForEach-Object { $_.ToString() } | ForEach-Object { Say ('    ' + $_) }
}

Measure $mergedApk 'merged'
Measure $ownApk 'own'

Say 'the app is stopped and the build of the reliability phase (0051cee9) goes back on the phone'
& $adb shell am force-stop net.programmierecke.radiodroid2 | Out-Null
Start-Sleep -Seconds 2
& $adb install -r -d $siblingApk 2>&1 | Select-Object -Last 1 | ForEach-Object { Say $_ }
Start-Sleep -Seconds 2
& $adb reverse --remove tcp:8099 2>&1 | Out-Null
& $adb reverse tcp:8099 tcp:8099 2>&1 | Out-Null
Say ('the tunnel is now: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the A/B is over'
