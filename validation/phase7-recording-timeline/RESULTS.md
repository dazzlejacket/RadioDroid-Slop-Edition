# PHASE 7 — The evidence of the product

The story of the phase is in
[`PHASE7_FINAL_RESULTS.md`](PHASE7_FINAL_RESULTS.md). The commands and the
results of the workspace are in
`validation/phase7-recording-timeline/RESULTS.md` of the outer repository.

## The commits

| The commit | What it holds |
|------------|---------------|
| `6d15f471` | Tell the observers of the lists of the stations on the thread of the user interface |
| `d418b7f6` | Keep the checks of the workspace away from the data of the user |
| `b80510db` | Show the songs of a recording in the app, at the place where they are heard |

## The files of the measurement

| The file | What it is |
|----------|------------|
| `measure_station.py` | Reads a stream the way the app reads it and writes down the places of the songs, the distance between two blocks of the metadata and the bit rate. |
| `dump_the_blocks.py` | Shows the raw blocks of the metadata — the proof that Ibero 90.9 sends an empty name and then nothing. |
| `ibero90-measurement.json` | The measurement of Ibero 90.9. |
| `radioparadise-measurement.json` | The measurement of Radio Paradise. |

## The commands

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' ':app:testFreeDebugUnitTest' ':app:lintFreeDebug' ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain'

cd radiodroid-modern\validation\phase7-recording-timeline
python measure_station.py 'Ibero 90.9' 'http://noasrv.caster.fm:10182/live' 90 ibero90-measurement.json
python measure_station.py 'Radio Paradise' 'http://stream.radioparadise.com/mp3-128' 120 radioparadise-measurement.json
```

## The results

| The command | The result |
|-------------|-----------|
| `:app:testFreeDebugUnitTest` | 1525 tests, 0 failed, 3 skipped |
| `:app:lintFreeDebug` | BUILD SUCCESSFUL, 0 errors |
| `:app:assembleFreeDebug` | BUILD SUCCESSFUL |
| `:app:assemblePlayDebug` | BUILD SUCCESSFUL |
| the measurement of Ibero 90.9 | `icy-metaint: 16000`, **no name of a song**, the uncertainty of a song 483.7 ms |
| the measurement of Radio Paradise | 3 songs in 120 s, the uncertainty of a song 465.1 ms |
