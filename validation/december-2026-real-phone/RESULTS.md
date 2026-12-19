# December 2026 — real-phone QA results

**Date:** 2026-12-19
**Device:** Motorola moto g power 5G (2024), Android 15 (API 35), arm64-v8a, serial `ZD222N4S4K`
**QA package:** `net.programmierecke.radiodroid2.qa` (`qa` product flavor, applicationIdSuffix `.qa`, label `RadioDroid QA`)
**Production package:** `net.programmierecke.radiodroid2` — untouched (hashes below)
**Branch:** `feature/phase6-scheduled-recording` — local commits only, nothing pushed

Every device check below ran on the user's connected phone through the isolated
QA package and an `adb reverse tcp:8099 tcp:8099` mock server. The user's
installed RadioDroid package was never installed over, started, stopped or
edited.

---

## 1. Isolation of the user's install

The original package's preference file, metadata-binding file and database
were hashed before the QA run and again after the QA run (the cleanup script
printed the same values):

| File (original package) | SHA-256 |
|---|---|
| `shared_prefs/net.programmierecke.radiodroid2_preferences.xml` | `947cda420e105547d45256501da44b24e1a7b61224aa15593643cccd21852039` |
| `shared_prefs/metadata_source_bindings.xml` | `79f601b71f71930fbd2679305480f7c71b7d3dd89be62181c64a79221d59ff42` |
| `databases/radio_droid_database` | `6b098a40ed2a62e3870e6ce5eb87b6eba574d7a92743e2840d86a81577a96efb` |

`app/build.gradle` keeps the production `applicationId` at
`net.programmierecke.radiodroid2`; only the `qa` flavor adds `.qa`. The QA
package was installed with `adb install -r` of
`app/build/outputs/apk/qa/debug/RadioDroid-qa-debug-DEV-0.86.912-morckx-f73a9f93.apk`.

---

## 2. Material 3 Expressive UI and adaptive layout

Verified by screenshots and UI hierarchy on the device:

* Light list (tonal cards, dividers removed): `final-light-list.png`
* Dark list and dark settings: `final-dark-list.png`, `final-dark-settings.png`
* Adaptive layout at `sw600dp` (`wm size 1800x3200`, `wm density 400`, then
  both reset to physical 1080x2400 / 400): `final-rail-tablet3.png` shows the
  left `NavigationRailView` and the content pane.
* Full player with metadata, artwork, provenance chip and history:
  `fresh-full.png`, `fresh-mini.png`.

**Bug found and fixed during this run:**
`layout-sw600dp/layout_main.xml` nested the `DrawerLayout` inside a weighted
vertical `LinearLayout`, so Android threw
`IllegalArgumentException: DrawerLayout must be measured with MeasureSpec.EXACTLY`
when the adaptive layout was inflated (recorded in logcat, build fixed). The
layout was restructured to a `ConstraintLayout` and the rail layout now opens
without a crash.

---

## 3. Custom metadata and artwork (real CHIRP JSON feed)

Station `qa-custom` was configured with a real CHIRP Radio JSON endpoint
(`https://chirpng-prod-cms.chirpradio.org/api/tracks-played?sort=-playedAt&limit=1&page=1`),
30 s refresh / 180 s max age, mapped fields including `docs.0.albumArtUrl`.

Evidence from logcat:

```
I/PLAY: DIAG what=metadata album=Sometimes I Wish We Were An Eagle artist=Bill Callahan confidence=high freshness=recent source=stream title=Faith/Void
I/PLAY: MEDIASESSION title=... artist=Bill Callahan album=Sometimes I Wish We Were An Eagle ...
```

and later a fresh CHIRP track:

```
I/PLAY: MEDIASESSION title=Death Valley '69 feat. Lydia Lunch* artist=Sonic Youth album=Bad Moon Rising
```

Screenshots `fresh-full.png` and `fresh-mini.png` show the real album cover
from the feed, the title, artist, album, the "Song info · Custom URL" chip and
track history with the same cover. `MediaMetadataFactory` publishes the
bitmap as `DISPLAY_ICON`, `ALBUM_ART` and `ART` for notification / Android
Auto / Bluetooth clients. When the CHIRP record aged past the 180 s maximum
the app correctly stopped presenting it as current metadata.

---

## 4. Deleted-station safety / repair

The fixture `qa-legacy` was seeded with `DeletedOnServer="1"` in the QA
preferences. Pull-to-refresh on Favorites produced:

```
D/FragmentStarred: Download relativeUrl OK
D/FragmentStarred: Found items: 8
```

The station stayed in the list (not removed) and its preference was repaired to
`DeletedOnServer="0"` (`device_legacy_check.py`). Screenshots:
`legacy-before-refresh.png`, `legacy-after-refresh.png`.

---

## 5. Last.fm and ListenBrainz scrobbling through the mock server

Debug-only base-URL overrides (`lastfm_api_base_debug`,
`listenbrainz_api_base_debug`) pointed the real app clients at the local QA
server through `adb reverse`. The QA stream `/stream/qa` changes
`QA Artist NN - QA Song NN` every 25 s. With a 5 s minimum listening time, the
mock server recorded (raw log: `qa_server_requests.jsonl`):

* Last.fm `track.updateNowPlaying` and `track.scrobble` for `QA Song 01`,
  `QA Song 02`, `QA Song 03`, `QA Song 04` with `api_key`, `sk`, `artist`,
  `track`, `timestamp` and a generated `api_sig`; one scrobble per track,
  timestamp equal to the track event start (`1797718267`, `1797718291`,
  `1797718316`, `1797718341`), no duplicate for repeated ICY tags.
* ListenBrainz `POST /1/submit-listens` with `Authorization: Token qa_token`,
  payload type `playing_now` and `single`; every `single` listen carried
  `listened_at` equal to the same track start timestamp and matching artist /
  title; no duplicate listen.

App logs:

```
I/LfmScrobbler: Last.fm scrobble accepted=true
I/ListenBrainzScrobbler: ListenBrainz submission accepted=true
```

Screenshot while scrobbling: `scrobble-playing.png`.

**Not verified:** submission to real Last.fm / ListenBrainz accounts, because
no user credentials were available in this environment. The real endpoint
protocol is covered by unit tests (`LfmApiClientTest`, `ListenBrainzApiClientTest`,
and the scrobbler policy tests).

---

## 6. Real ARM64 Suzuki Recognition (SRM)

Station `qa-rp` (Radio Paradise, real music stream) was configured with
`["SRM_ONLY", ...]` and `settings_srm_enabled=true`; the device is arm64-v8a.
Logcat (`srm_device_log.txt`):

```
D/nativeloader: Load /data/user/0/net.programmierecke.radiodroid2.qa/code_cache/srm-....so ... ok
I/PLAY: DIAG what=srm window=ready samples=529200 rate=44100
I/PLAY: DIAG what=srm result=match id=1
I/PLAY: DIAG what=srm candidate_waiting id=1
I/PLAY: DIAG what=srm result=match id=2
I/PLAY: DIAG what=srm confirmed id=2
I/PLAY: DIAG what=metadata album= artist=Neil Halstead confidence=high freshness=verified raw_artist=Neil Halstead raw_title=Seasons source=stream title=Seasons
I/PLAY: MEDIASESSION title=Seasons artist=Neil Halstead album=Sleeping on Roads
```

The app confirmed the real song after two independent windows (~30 s apart)
and loaded the album artwork; see `srm-playing.png` and `srm-result.png`
(mini-player shows "Seasons - Neil Halstead" with cover).

**Screen-off SRM:** after the confirmation the screen was turned off for 42 s;
logcat showed continued `window=ready` / match windows every 30 s and
`dumpsys media_session` still reported `state=PLAYING(3)`. The screen was
turned back on afterwards.

**Not measured:** exact battery drain over a longer screen-off SRM window.

---

## 7. Recording, scheduled firing and recording timeline

Test stream: `/stream/qa` (QA Recording), ICY metadata changes every 25 s.

### 7.1 Recording with the screen off (first run, before fixes)

Started through **Scheduled recordings → Add a recording → Record now**, worked
lockscreen: screen turned off (`mWakefulness=Dozing`), recording continued:

```
D/ScheduledRecording: The processor of the phone stays awake while the recording runs.
D/ScheduledRecording: The capture of the recording is CONNECTING
D/ScheduledRecording: The capture of the recording is RECORDING
D/ScheduledRecording: The recording has a new song: QA Song 01
... QA Song 02 ... QA Song 03 ...
D/ScheduledRecording: The capture of the recording is STOPPED
```

The MP3 in `/sdcard/Music/Recordings` was 984,321 bytes (128 kbps, 1 minute).
That run exposed a real bug: the `.cue` sidecar could not be written
(`The file next to the recording could not be written: ...`). Fixing it led to
two more real findings, all fixed and retested:

1. **MediaStore storage of the cue sheet.** Android 15 rejects `text/plain` in
   `MediaStore.Audio` and rejects the `Music/Recordings` directory in
   `MediaStore.Files` (`allowed directories are [Download, Documents]`). The
   sidecar is now inserted into `MediaStore.Files` under
   `Documents/Recordings` and read back from the files collection by name.
   MediaStore appends `.txt` to `text/plain`, so the canonical sidecar name is
   `<recording>.cue.txt` (`RecordingSideCar`).
2. **Duplicate timeline rows.** Repeated ICY tags every 2 s were added as new
   rows because the old dedup window was exactly 2 s. Consecutive identical
   titles/artists are now ignored for up to 5 minutes
   (`RecordingTimeline.THE_SAME_SONG`), with a regression test.
3. **Cue-sheet time format.** The writer/reader dropped the seconds field
   (writing hours/minutes/frames instead of the standard `MM:SS:FF`). Fixed in
   `RecordingTimeline.formatForACueSheet` and `CueSheetReader`, with tests
   covering second-level and frame-level round trips.

### 7.2 Scheduled recording firing (final run, real alarm)

Created from the UI: **Scheduled recordings → Add a recording**, station
`QA Recording`, **Only once**, duration **1 minute**, time `18:00`, saved.
`dumpsys alarm` showed an `RTC_WAKEUP` alarm for the QA package. At the minute
the alarm fired and the log (`schedule_device_log.txt`) shows:

```
12-19 18:00:00.021 I/ScheduleAlarm: The schedule 1 begins, the alarm came 0 s late.
12-19 18:00:00.053 D/ScheduledRecording: The processor of the phone stays awake while the recording runs.
12-19 18:00:00.068 D/ScheduledRecording: The capture of the recording is CONNECTING
12-19 18:00:00.115 D/ScheduledRecording: The capture of the recording is RECORDING
12-19 18:00:00.141 D/ScheduledRecording: The recording has a new song: QA Song 01
12-19 18:00:25.116 D/ScheduledRecording: The recording has a new song: QA Song 02
12-19 18:00:50.115 D/ScheduledRecording: The recording has a new song: QA Song 03
12-19 18:01:00.074 D/ScheduledRecording: The capture of the recording is STOPPED
12-19 18:01:00.202 D/ScheduledRecording: The list of the songs of the recording is written into QA Recording___2026-12-19_18-00.mp3.cue.txt
```

The audio file was 968,321 bytes and the sidecar 425 bytes. The final cue sheet
(`recording_cue_sheet_final.txt`) is:

```
FILE "QA Recording___2026-12-19_18-00.mp3" WAVE
  TRACK 01 AUDIO
    TITLE "QA Song 01"
    PERFORMER "QA Artist 01"
    INDEX 01 00:00:00
    DURATION 25
  TRACK 02 AUDIO
    TITLE "QA Song 02"
    PERFORMER "QA Artist 02"
    INDEX 01 00:25:32
    DURATION 24
  TRACK 03 AUDIO
    TITLE "QA Song 03"
    PERFORMER "QA Artist 03"
    INDEX 01 00:50:26
```

After a restart the Scheduled recordings screen shows the one-time schedule
`Switched off`, `Next: not planned`, `The file: QA Recording___2026-12-19_18-00.mp3`
(`sched-02-saved.png`, `sched-05-after-restart.png`). Opening the recording in
the player's Recordings tab opens the timeline screen
(`rec-07-timeline-final.png`), which shows `00:00 QA Song 01`, `00:25 QA Song 02`,
`00:50 QA Song 03` (`device_verify_schedule_result.py`).

### 7.3 Bugs found in the schedule editor during the device run

* Tapping the **time** button or opening the Add-a-recording dialog crashed
  with `InflateException: ... alert_dialog_button_bar_material: Error inflating
  class Button` / `Failed to resolve attribute ... containerPaddingTop`. Root
  cause: the app forced the legacy `AppCompatViewInflater` with a Material 3
  Expressive theme, and the legacy MaterialComponents dialog overlays used by
  the time picker did not carry the Material 3 Expressive button attrs.
  **Fixed** by removing the legacy `viewInflaterClass` override (now the
  MaterialComponents inflater for Material 3 Expressive) and pointing
  `DialogTheme`/`AlertTheme` and `android:timePickerDialogTheme` /
  `android:datePickerDialogTheme` at the Material 3 Expressive dialog themes.
  The time picker now opens and accepts text input.

---

## 8. Build, unit tests and lint

Command (inside `radiodroid-modern/`, JDK 17 / Android SDK 37):

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
.\gradlew.bat :app:testFreeDebugUnitTest :app:testQaDebugUnitTest :app:lintFreeDebug :app:lintQaDebug :app:assembleFreeDebug :app:assemblePlayDebug :app:assembleQaDebug --console=plain
```

Result: **BUILD SUCCESSFUL** — see §8.1 for the exact test counts of the final
run. Earlier lint caught one minSdk 23 error in the new text named-group
regex (`Matcher.group(String)` is API 26); replaced by an API-23-safe
named->numbered group compiler, then lint passed for both flavors.
`assembleFreeDebug`, `assemblePlayDebug` and `assembleQaDebug` all succeeded
and the QA APK was installed on the phone for the checks above.

### 8.1 Final test / lint / build numbers

Final run (2026-12-19, after all fixes above): **BUILD SUCCESSFUL in 1m**.

| Item | Result |
|---|---|
| `:app:testFreeDebugUnitTest` | **1560 tests, 0 failures, 0 errors, 3 skipped** |
| `:app:testQaDebugUnitTest` | **1560 tests, 0 failures, 0 errors, 3 skipped** |
| `:app:lintFreeDebug` | **0 errors** (935 warnings, 1 hint), lint task passed |
| `:app:lintQaDebug` | **0 errors** (warnings), lint task passed |
| `:app:assembleFreeDebug` | `RadioDroid-free-debug-DEV-0.86.912-morckx-f73a9f93.apk` (20,667,269 bytes) |
| `:app:assemblePlayDebug` | `RadioDroid-play-debug-DEV-0.86.912-morckx-f73a9f93.apk` (22,437,546 bytes) |
| `:app:assembleQaDebug` | `RadioDroid-qa-debug-DEV-0.86.912-morckx-f73a9f93.apk` (20,492,181 bytes) |

Production `applicationId` remains `net.programmierecke.radiodroid2`; the
`qa` flavor only adds the `.qa` suffix.

---

## 9. Phone cleanup / state left behind

After the checks (`device_cleanup_phone.py`):

* QA app stopped (`pidof net.programmierecke.radiodroid2.qa` empty).
* Mock server stopped; `127.0.0.1:8099` closed.
* `adb reverse --list`: `UsbFfs tcp:8099 tcp:8099` (tunnel left as required).
* `wm size`: physical 1080x2400; `wm density`: physical 400.
* QA-created files in shared `Music/Recordings` and `Documents/Recordings`
  removed; the temporary `Documents/Recordings` folder removed; the user's
  own files were not touched.
* Original package hashes unchanged (see §1).

## 10. Explicitly not verified

* Real Last.fm / ListenBrainz accounts (no credentials supplied) — only the
  mock-server end-to-end flow and protocol unit tests.
* Real Android Auto head unit / car display.
* Battery drain delta of a long screen-off SRM or recording session.
* Instrumented (`connected*AndroidTest`) suite; only unit tests, lint, builds
  and the manual device checks in this file were run.
* Android versions below 15 / devices other than this arm64 phone; minSdk 23
  compatibility is checked by lint/unit tests, not by a device run.
