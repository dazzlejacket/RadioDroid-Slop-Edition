$ErrorActionPreference = 'Continue'
# The one writer of the file of the preferences, on the device.
#
# The rules of the file of the preferences - the atomic write, the copy that
# is put back when a key is lost, the check of the keys, the reading of the
# file after the app was stopped - are in scripts/prefs_file.py, and the five
# scripts that write the file go through that one place.
#
# The check writes the file with the value the setting of the user already
# has (5 minutes), so the content of the file does not change. It proves that
# the new writer puts the file back the way it was, with every key of the
# user in it.
#
# The phone was announced before it was touched. No install, no change of the
# tunnel, no setting of the user changed.

$root = 'C:\Users\grego\Documents\Codex Projects\RadioDroid'
$py = 'C:\Users\grego\AppData\Local\Programs\Python\Python314\python.exe'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$dir = Join-Path $root 'validation\phase4-recording\prefs-one-writer-2026-11-03'
$log = Join-Path $dir 'one-writer-check.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

New-Item -ItemType Directory -Force -Path $dir | Out-Null
$lines = New-Object System.Collections.Generic.List[string]

function Say([string]$text) {
    $lines.Add(('{0}  {1}' -f (Get-Date -Format 'HH:mm:ss'), $text))
}

function Add-Output($result) {
    foreach ($line in $result) {
        $lines.Add([string]$line)
    }
}

Say 'the check of the one writer of the file of the preferences begins'
Say '--- the file before the write ---'
Add-Output (& $py (Join-Path $root 'scripts\pull-prefs.py') 2>&1)
Say '--- the write: the setting of the user is 5, the file gets the same content ---'
Add-Output (& $py (Join-Path $root 'scripts\set-timeshift.py') 5 2>&1)
Say '--- the file after the write ---'
Add-Output (& $py (Join-Path $root 'scripts\pull-prefs.py') 2>&1)
Say '--- the data of the user ---'
Add-Output (& $py (Join-Path $root 'scripts\query-device-db.py') 'SELECT (SELECT COUNT(*) FROM stations) AS stations, (SELECT COUNT(*) FROM stations WHERE favourite=1) AS favourites, (SELECT COUNT(*) FROM stations WHERE imported=1) AS imported' 2>&1)
Say '--- the app and the tunnel ---'
Say ('the app runs: ' + ((& $adb shell pidof net.programmierecke.radiodroid2 2>&1 | Out-String).Trim()))
Say ('the tunnel: ' + ((& $adb reverse --list | Out-String).Trim()))
Say 'the check is over'

[System.IO.File]::WriteAllText($log, ($lines -join "`r`n") + "`r`n", $enc)
$lines | ForEach-Object { $_ }
