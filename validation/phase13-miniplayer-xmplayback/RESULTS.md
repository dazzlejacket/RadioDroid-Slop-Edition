# Phase 13 — The mini player and the XM playback

**Date:** 2026-10-27
**Device:** `moto g power 5G` (ZD222N4S4K), Android 15 (SDK 35), 1080×2400,
density 400
**Build:** `radiodroid-modern` @ `05ad955` + the changes of this phase
**Toolchain:** JDK 17.0.20.1+1, AGP 9.4.0, Gradle 9.7.1, Media3 1.11.0

The phase has two parts: the report about the mini player, and the question
why the XM streams stutter. The reasoning is in
`PHASE13_UI_VERIFICATION.md` and `PHASE13_PLAYBACK_INVESTIGATION.md`. This
file holds the commands and the results.

---

## 1. The mini player

### 1.1 The reproduction

```
adb shell screencap -p /sdcard/p13.png
adb pull /sdcard/p13.png screenshots/00-current-state.png
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml ui-before.xml
```

The bounds of the views before the fix (`ui-before.xml`):

| View | Bounds |
|---|---|
| `containerView` | `[0,377][1080,2200]` |
| `bottom_sheet` | `[0,2060][1080,2200]` |
| `fragment_player_small` | `[0,2060][1080,2200]` |
| `playerRadioImage` | `[10,2177][100,2200]` |
| `bottom_navigation` | `[0,2200][1080,2400]` |

The logo of the mini player was 90 px wide but only 23 px high: 74 % of it
was outside the 56 dp row. A pixel analysis of rows 2000–2210 of the
screenshot put the border of the row at y=2177 and the bottom navigation at
y=2200, with 117 px of white in between.

### 1.2 The fix

* `app/src/main/java/net/programmierecke/radiodroid2/utils/PlayerSheetInsets.java`
  (new) — the padding of the mini player, decided from the state of the
  sheet and not from the position of the view.
* `app/src/main/java/net/programmierecke/radiodroid2/FragmentPlayerSmall.java`
  — uses the new decision and applies it again when the role changes.
* `app/src/test/java/net/programmierecke/radiodroid2/utils/PlayerSheetInsetsTest.java`
  (new) — 5 tests.

### 1.3 The check on the device

```
python scripts/phase13-ui-check.py radiodroid-modern/validation/phase13-miniplayer-xmplayback/screenshots
```

```
OK   light/Stations               sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   light/Favorites              sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   light/History                sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   light/Alarms                 sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   light/Settings               sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   dark/Stations                sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   dark/Favorites               sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   dark/History                 sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   dark/Alarms                  sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   dark/Settings                sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)
OK   restart/again                sheet=(0, 2060, 1080, 2200) logo=(10, 2085, 100, 2175)

11 checks, 0 failed
```

On every screen, in the light theme and in the dark theme, and after the app
was left and opened again:

* the sheet of the player is `[0,2060][1080,2200]` — 56 dp, and
* the bottom navigation begins at 2200, so the row stands **directly on** it,
  and
* the logo of the station is `[10,2085][100,2175]` — 90 px of 90 px, in full,
  in the middle of the row.

The pictures are in `screenshots/miniplayer-light-*.png`,
`screenshots/miniplayer-dark-*.png` and
`screenshots/miniplayer-after-restart.png`. The numbers of every check are in
`screenshots/miniplayer-geometry.json`.

---

## 2. The XM playback

### 2.1 The measurement of the feed

```
python scripts/probe-stream.py http://cdn.stackpop.io:80/arF57nVU27144/fwzxYD5Tdg/522277 159
python scripts/probe-stream.py http://cdn.stackpop.io:80/arF57nVU27144/fwzxYD5Tdg/522275 154
python scripts/probe-stream.py http://cdn.stackpop.io:80/arF57nVU27144/fwzxYD5Tdg/522259 158
```

| Channel | Content type | Average | Rate per second | Longest silence |
|---|---|---|---|---|
| SiriusXM Hits 1 (522277) | `video/mp2t` | 42.1 kB/s | 12.7 … 261 kB/s | > 5 s |
| The Pulse (522275) | `video/mp2t` | 18.2 kB/s | 4.9 … 21.8 kB/s | none > 25 s |
| Pearl Jam Radio (522259) | `video/mp2t` | 19.3 kB/s | 19.6 … 21.8 kB/s | none > 25 s |

The redirect chain of every channel: `301 → https://cdn.stackpop.io/...` and
`302 → https://sanc-05.backblaze-cdn.gd/live/play/...`.

OpenRadio+ measured the same feed on the device
(`OpenRadioPlus-next/DEVICE_QA_REPORT.md`): bursts of ~196,608 bytes inside
~50 ms, silence of 7.6 s … 20.0 s, 20,921 B/s on average, 1.02× realtime.

### 2.2 The cause, measured on the device

The build with the timers of 15 s, playing *SiriusXM Hits 1*:

```
adb logcat -c
python scripts/ui.py restart
python scripts/ui.py tap "SiriusXM Hits 1"
```

```
14:22:23.425  The stream is opened. url=http://cdn.stackpop.io:80/.../522277
14:23:38.942  Buffering started.
14:23:48.632  Buffering ended after 9690 ms.
14:23:48.762  Player error: ExoPlaybackException: Source error
    Caused by: HttpDataSource$HttpDataSourceException: java.net.SocketTimeoutException: timeout
        at IcyDataSource.readInternal(IcyDataSource.java:247)
        at RingBufferDataSource.lambda$startReaderThread$0(RingBufferDataSource.java:153)
        at okhttp3.internal.http2.Http2Stream$StreamTimeout.newTimeoutException(Http2Stream.kt:731)
14:23:48.773  Reconnecting in 1000 ms (attempt 1 of 5).
14:23:49.785  Reconnecting in 2000 ms (attempt 2 of 5).
```

The log of the run is `before-xm-hits1-exoplayer.log`.

### 2.3 The fix

* `app/src/main/java/net/programmierecke/radiodroid2/players/exoplayer/StreamDeliveryPolicy.java`
  (new) — the read timeout (30 s), the stall threshold (30 s) and the buffer
  of the player, all in one place.
* `app/src/main/java/net/programmierecke/radiodroid2/players/exoplayer/PlaybackMetrics.java`
  (new) — the numbers of a playback.
* `app/src/main/java/net/programmierecke/radiodroid2/players/exoplayer/ExoPlayerWrapper.java`
  — uses the policy, counts the numbers, writes them into the log.
* `app/src/test/java/net/programmierecke/radiodroid2/players/exoplayer/StreamDeliveryPolicyTest.java`
  (new) — 6 tests.
* `app/src/test/java/net/programmierecke/radiodroid2/players/exoplayer/PlaybackMetricsTest.java`
  (new) — 9 tests.

### 2.4 The measurement after the fix

The same station, the same device, the same network, the build with the
timers of 30 s, at 15:06:

```
15:06:59.991  Buffering started.
15:07:03.485  The audio output ran dry.
15:07:03.578  Buffering ended after 3587 ms.
15:08:30.520  The audio output ran dry.
15:09:43.824  Buffering started.
15:09:47.548  The audio output ran dry.
15:09:47.628  Buffering ended after 3804 ms.
```

```
DIAG what=playback_metrics audible_ms=293165 buffering_events=3
buffering_longest_ms=3804 buffering_total_ms=11068 bytes=11686272 decoder_errors=3
duration_ms=304364 errors=3 extractor_errors=0 first_audio_ms=3810
longest_position_jump_ms=164039 longest_stall_ms=0 position_jumps=2
reconnect_successes=0 reconnects=0 recovery_ms=276 stalls=0 transport_errors=0
unexpected_stops=0
```

| Number | Before | After |
|---|---|---|
| The length of the run | 75 s (it broke down) | **304 s** |
| The time that was audible | — | **293 s of 304 s (96 %)** |
| Time to the first audio | 3.6 s | 3.8 s |
| Buffering events | 2 | 3 |
| Buffering in total | — | 11.1 s |
| Longest buffer | 9.7 s | 3.8 s |
| Failures of the transport | 2 (`SocketTimeoutException`) | **0** |
| Failures of the extractor | 0 | 0 |
| Times the stream was opened again | 2 | **0** |
| Silences of the stream (stalls) | — | **0** |
| Unexpected ends of the playback | — | **0** |
| The buffered audio | thrown away twice | kept |

The raw logs are `after-xm-hits1-exoplayer.log` and `after-xm-hits1-diag.log`.

### 2.5 The controlled reproduction

The feed of the SiriusXM CDN was reproduced by the local server of the
workspace, so that the pause could be made as long as it should be. The
server sends a burst of 196,608 bytes (the size that was measured on the
wire) and then stays silent for 20 s:

```
python scripts/stream-server.py          # XM_SILENCE_SECONDS=20
adb reverse tcp:8099 tcp:8099
python scripts/set-station-url.py "Recovery Normal" http://127.0.0.1:8099/stream/xmburst
python scripts/ui.py tap "Recovery Normal"
```

The log is `controlled-xmburst-exoplayer.log`:

```
15:00:48.873  The stream is opened. url=http://127.0.0.1:8099/stream/xmburst
15:00:49.390  Buffering ended after 521 ms.
15:01:01.806  Buffering started.
15:01:09.998  Buffering ended after 8192 ms.
15:01:22.514  Buffering started.
15:01:31.027  Buffering ended after 8514 ms.
15:01:43.560  Buffering started.
15:01:52.034  Buffering ended after 8474 ms.
```

```
DIAG what=playback_metrics audible_ms=38368 buffering_events=4
buffering_longest_ms=8514 buffering_total_ms=25705 bytes=786432 decoder_errors=3
duration_ms=64229 errors=3 extractor_errors=0 first_audio_ms=682
longest_position_jump_ms=21038 longest_stall_ms=0 position_jumps=3
reconnect_successes=0 reconnects=0 recovery_ms=212 stalls=0 transport_errors=0
unexpected_stops=0
```

**Not one reconnect.** The pause of 20 s was bridged: the read waited for the
bytes of the next burst instead of tearing the connection down. With the
timers of 15 s the same stream would have lost the connection in every
cycle.

The mock is harsher than the real feed: it sends 12.3 s of audio and then
20 s of nothing, which is 0.6× realtime, so the player cannot build a
reserve and it buffers in every cycle. That is why the buffers are 8 s long.
The real feed delivers at 1.02× realtime, and there the buffers of the
player stood between 10 s and 21 s.

The address of the test station was set back to `/stream/normal` after the
test.

---

## 3. The build and the tests

```
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
& radiodroid-modern\gradlew.bat -p radiodroid-modern `
    ':app:assembleFreeDebug' ':app:testFreeDebugUnitTest' `
    ':app:lintFreeDebug' ':app:assemblePlayDebug' '--console=plain'
```

```
BUILD SUCCESSFUL in 29s
```

| | Result |
|---|---|
| Unit tests | **768 tests in 87 suites, 0 failures** (746 before this phase, 22 new) |
| Lint | **0 errors** (`app/build/reports/lint-results-freeDebug.xml`) |
| `free` package | `RadioDroid-free-debug-DEV-0.86.912-morckx-05ad955.apk`, 19,456,683 bytes |
| `play` package | `RadioDroid-play-debug-DEV-0.86.912-morckx-05ad955.apk`, 18,729,845 bytes |

The new tests:

| File | Tests | What it checks |
|---|---|---|
| `utils/PlayerSheetInsetsTest.java` | 5 | the padding of the collapsed row, of the header, and of a negative inset |
| `players/exoplayer/StreamDeliveryPolicyTest.java` | 6 | the timers against the measured pause, and that the player accepts the buffer |
| `players/exoplayer/PlaybackMetricsTest.java` | 9 | the numbers of a playback |

The log of the build is `build-08-final.log`, the earlier ones are
`build-01-miniplayer.log` … `build-07-playback.log`.

---

## 4. What is not verified

* OpenRadio+ was **not** run on the device in this phase. The comparison with
  it is a comparison of the sources plus the measurements OpenRadio+ itself
  published. The two players were not measured side by side.
* The feed was measured on the host and, in the report of OpenRadio+, on the
  device. The shape of the delivery agrees, the networks do not.
* The buffer of the player is a fixed value that is derived from the measured
  pause of the feed. OpenRadio+ sizes its buffer from the gap it measures on
  the feed that is playing. That adaptive part is not in RadioDroid yet.
* The 30 s ceiling is the same as the one of OpenRadio+. A feed that pauses
  for more than 30 s is taken for a broken connection by both players.
* The app bar of the list still goes under the status bar when the list is
  scrolled. That is the open point of phase 12 and it was not touched here.
