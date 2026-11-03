$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\grego\.pipecast-tools\android-sdk\platform-tools\adb.exe'
$dir = 'C:\Users\grego\Documents\Codex Projects\RadioDroid\validation\phase4-recording\storm-2026-11-03'
$out = Join-Path $dir 'connections-and-threads.txt'
$enc = New-Object System.Text.UTF8Encoding($false)

$header = @(
    'The connections to the broken server and the threads of the ring buffer',
    'while the build of the recording phase (97f1d263) plays the broken stream.',
    '',
    'The tunnel of the phone points at 8101 (the copy that cuts the PES into 184 bytes).',
    'The connections are counted on the machine: adb holds the sockets of the phone.',
    'The threads are read out of /proc/<pid>/task/*/comm of the app on the phone.',
    'The kernel cuts the name of a thread after 15 characters, so the reader of a stream',
    'and the thread that closes the connection of a stream that is left are counted',
    'under the name RadioRingBuffer.',
    ''
) -join "`r`n"
[System.IO.File]::WriteAllText($out, $header, $enc)

for ($i = 0; $i -lt 44; $i++) {
    $appPid = (& $adb shell pidof net.programmierecke.radiodroid2 2>$null | Out-String).Trim()
    $c8101 = (Get-NetTCPConnection -RemotePort 8101 -State Established -ErrorAction SilentlyContinue | Measure-Object).Count
    $c8099 = (Get-NetTCPConnection -RemotePort 8099 -State Established -ErrorAction SilentlyContinue | Measure-Object).Count
    $ringThreads = 0
    $allThreads = 0
    if ($appPid) {
        $names = & $adb shell "cat /proc/$appPid/task/*/comm 2>/dev/null" 2>$null
        $allThreads = ($names | Measure-Object).Count
        $ringThreads = ($names | Where-Object { $_ -match 'RadioRingBuffer' } | Measure-Object).Count
    }
    $line = "{0}  pid={1}  established->8101: {2}  ->8099: {3}  threads of the ring buffer: {4}  threads of the app: {5}" -f `
        (Get-Date -Format 'HH:mm:ss'), $appPid, $c8101, $c8099, $ringThreads, $allThreads
    Write-Output $line
    [System.IO.File]::AppendAllText($out, $line + "`r`n", $enc)
    Start-Sleep -Seconds 10
}

# The lines of the app about the failure of the stream, at the end of the run.
$log = Join-Path $dir 'app-log-at-the-end.txt'
& $adb logcat -d -s ExoPlayerWrapper:V ExoPlayerImpl:V 2>&1 |
    Select-Object -Last 120 |
    ForEach-Object { $_.ToString() } |
    Out-String -Width 400 |
    ForEach-Object { [System.IO.File]::WriteAllText($log, $_, $enc) }
Write-Output ('=== end: ' + (Get-Date -Format 'HH:mm:ss'))
