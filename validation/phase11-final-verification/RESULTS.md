# Phase 11 — Final reliability verification and UX cleanup

**Date:** 2026-10-27
**Device:** moto g power 5G (2024), Android 15 (SDK 35), 1080x2400, serial `ZD222N4S4K`
**Build:** `radiodroid-modern/app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-eb47018.apk`

This phase does not add features. It checks the work of the phases 9 and 10 on a
real device, repairs what the check found, and leaves the repository in a
state where every phase is a commit of its own.

Every claim below is either backed by a command and its result or marked as
**UNVERIFIED**. Nothing is claimed that was not run.

---

## 1. The critical finding: the live stream died silently and never came back

### 1.1 What the check found

The check played a station whose server closes the connection in the middle of
the stream. Before the repair of this phase the app behaved like this:

```
10-27 09:24:33.803 I/ExoPlayerWrapper: The stream is opened. url=http://127.0.0.1:8099/stream/disconnect
10-27 09:24:34.378 I/ExoPlayerWrapper: Buffering ended after 578 ms.
10-27 09:24:36.096 I/ExoPlayerWrapper: Buffering started.
```

… and then nothing. For 20 seconds and more there was no error, no
reconnection and no request at the server. The player stayed in
`STATE_BUFFERING` for ever and the radio was silent.

### 1.2 The cause

`RingBufferDataSource` reads the connection in a thread of its own and feeds
a ring buffer for the rewind. When the reader got the end of the data it
ended the thread **without telling anybody**:

```java
// before
if (n == C.RESULT_END_OF_INPUT || n < 0) {
    break;                       // the thread ends, no error is recorded
}
```

The player, which was waiting for the next bytes in `read()`, then waited for
ever:

```java
// before
while (true) {
    if (readerError != null) { throw readerError; }
    ...
    lock.wait();                 // nobody ever wakes the player up again
}
```

A live stream has no end. The end of the data means that the server, a proxy
or the network closed the connection, so it is a failure and has to be
reported as one.

### 1.3 The repair

* `players/exoplayer/LiveStreamEnd.java` (new) — the rule "the end of the data
  of a live stream is a failure", as a plain class without an Android
  dependency, so that it can be checked in a unit test.
* `players/exoplayer/RingBufferDataSource.java` — the reader records the end
  of the data as an error and wakes everybody that waits for data. A
  `RuntimeException` of the data source is caught as well, so that the reader
  thread cannot die without a word.
* `players/exoplayer/ExoPlayerWrapper.java` — a player that waits for data
  for more than 60 s is rescued, so that a stream which delivers bytes too
  slowly to ever start is opened again.

### 1.4 The result on the device

```
10-27 10:03:56.130 W/RingBufferDataSource: The reader of the live stream stopped: The live stream ended. The connection to the station was closed.
10-27 10:03:56.191 D/ExoPlayerWrapper: Player error: androidx.media3.exoplayer.ExoPlaybackException: Source error
   Caused by: java.io.IOException: The live stream ended. The connection to the station was closed.
10-27 10:03:56.197 I/ExoPlayerWrapper: Reconnecting in 1000 ms (attempt 1 of 5).
10-27 10:03:57.199 I/ExoPlayerWrapper: The stream is opened again.
10-27 10:03:57.219 I/ExoPlayerWrapper: Reconnecting in 2000 ms (attempt 2 of 5).
10-27 10:03:59.221 I/ExoPlayerWrapper: The stream is opened again.
10-27 10:03:59.235 I/ExoPlayerWrapper: Reconnecting in 4000 ms (attempt 3 of 5).
10-27 10:04:03.239 I/ExoPlayerWrapper: The stream is opened again.
10-27 10:04:03.266 I/ExoPlayerWrapper: Reconnecting in 8000 ms (attempt 4 of 5).
10-27 10:04:11.269 I/ExoPlayerWrapper: The stream is opened again.
10-27 10:04:11.291 W/ExoPlayerWrapper: The stream failed and the attempts are used up. Trying again later.
10-27 10:04:11.293 I/ExoPlayerWrapper: Trying again in 60000 ms (attempt 5).
```

The requests of the test server tell the same story:

```
+   0.0 s  /stream/disconnect
+   1.1 s  /stream/disconnect   (+1.1 s)
+   2.0 s  /stream/disconnect   (+2.0 s)
+   4.0 s  /stream/disconnect   (+4.0 s)
+   8.0 s  /stream/disconnect   (+8.0 s)
+  60.0 s  /stream/disconnect   (+60.0 s)   <- the periodic attempt
```

**PASS.** The stream is opened again by itself, with a growing delay, and the
server of the station is asked less and less often.

---

## 2. The recovery of a broken stream on the device

The test server (`scripts/stream-server.py`) can break a stream in five ways.
The device reaches it through `adb reverse tcp:8099 tcp:8099`. The stations
were imported into the app with its own import screen.

| # | What was broken | Result | Evidence |
|---|---|---|---|
| 1 | The server closes the connection in the middle of the stream (the end of the data) | **PASS** | §1.4 |
| 2 | The server resets the connection (the connection is torn down) | **PASS** | the error is reported and the stream is opened again |
| 3 | The server keeps the connection open but stops sending (a silent stream) | **PASS** | `java.net.SocketTimeoutException: timeout` after 15 s, then the recovery |
| 4 | The endpoint is down (the server answers 503), the network is fine | **PASS** | the recovery with the backoff, then the periodic attempts |
| 5 | The endpoint refuses the connection (nothing listens on the port) | **PASS** | the recovery with the backoff, then the periodic attempts |

### 2.1 The silent stream (the case of the stall)

```
10-27 10:09:13.397 W/RingBufferDataSource: The reader of the live stream stopped: java.net.SocketTimeoutException: timeout
10-27 10:09:14.605 D/ExoPlayerWrapper: Player error:
10-27 10:09:14.610 I/ExoPlayerWrapper: Reconnecting in 2000 ms (attempt 2 of 5).
10-27 10:09:16.612 I/ExoPlayerWrapper: The stream is opened again. url=http://127.0.0.1:8099/stream/stall
```

### 2.2 The attempts that are used up

The budget of the attempts is 5. When it is used up, the stream is **not**
abandoned: it is tried again later, with a delay that grows.

```
10-27 10:09:43.935 W/ExoPlayerWrapper: The stream failed and the attempts are used up. Trying again later.
10-27 10:09:43.936 I/ExoPlayerWrapper: Trying again in 60000 ms (attempt 5).
```

The delay of the periodic attempts starts at a minute and doubles with every
attempt, until it reaches fifteen minutes. A station that stays down is
therefore asked once a minute at first and once in a quarter of an hour
later — **no hammering of the server of the station**.

**PASS**

### 2.3 The network was interrupted

The radio of the device was switched off and the tunnel to the test server
was removed, so that the stream broke and the device had no network. Then
both were brought back.

```
10-27 10:42:51.585 D/UpstreamNetworkMonitor: Lost default Internet network: 102
10-27 ...          I/ExoPlayerWrapper: The stream failed and there is no network. Waiting for the network.
10-27 ...          I/ExoPlayerWrapper: The stream failed and there is no network. Waiting for the network.
```

The failure does not burn an attempt of the budget: the playback waits for
the network. When the network comes back, the app continues by itself:

```
10-27 ...          I/NetworkMonitor: Network available, resuming.
10-27 ...          I/ExoPlayerWrapper: The stream is opened again. url=http://127.0.0.1:8099/stream/disconnect
```

**PASS**

### 2.4 The user pauses the playback

The station was broken on purpose, so that the app wanted to open it again
and again. The user paused the playback.

```
=== playing the broken station Recovery Disconnect ===
    the server was asked 19 times while the stream was broken
=== the user pauses the playback ===
    the server was asked 19 times at the moment of the action
=== waiting 40 s ===
    the server was asked 19 times now
    requests after the action: 0

=== the reconnections of the app ===
    Reconnecting in 1000 ms (attempt 1 of 5).
    Reconnecting in 2000 ms (attempt 2 of 5).
    Reconnecting in 4000 ms (attempt 3 of 5).
    Reconnecting in 8000 ms (attempt 4 of 5).
    total: 4

PASS: the server was not asked again after the pause.
```

**PASS.** The manual pause stops the recovery. The user is in charge.

---

## 3. The layout of the full player

### 3.1 What was wrong

* The station name of the full player was drawn under the status bar.
  Android 15 forces the windows of an app with `targetSdk` 35 to the edges
  of the screen, so the top of the player was under the status bar.
* The tabs of the player were `androidx.viewpager.widget.PagerTabStrip`.
  That strip is not scrollable: a long title or a large font scale cut the
  tabs off, and they could not be reached.
* The pager of the history and the recordings had the height `0dp` with
  only one constraint, so its tabs had no room at all.

### 3.2 The repair

* `FragmentPlayerFull` / `FragmentPlayerSmall` — the insets of the system
  bars are read with `WindowInsetsCompat` and the content that would be
  under a system bar is moved down by the height of that bar. The insets
  are not consumed, so the rest of the app keeps them.
* `layout_player_full.xml` — the `PagerTabStrip` was replaced by a
  `TabLayout` of the material library with `tabMode="scrollable"`, bound
  to the pager with a `TabLayoutMediator`. The underline of the tabs keeps
  the colour of the app (`?attr/colorTabUnderline`).
* `layout_player_bottom_sheet.xml` and `layout_player_small.xml` — the
  header of the sheet is the small player. When the sheet is open, the
  header is at the top of the screen, so its height has to grow with the
  inset of the status bar. Both views can now grow (`wrap_content` with a
  `minHeight`), so that the content of the header is not squeezed.

### 3.3 The result on the device

The picture `screens-dark/player_full.png` shows the player in the dark mode:

* The header of the sheet with the name of the station is completely
  visible below the status bar.
* The title "The Other One - Grateful Dead" is clear of the status bar.
* Both tab sets are completely visible: **ALBUM ART | INFO** and
  **TRACK HISTORY | RECORDINGS**, each with its underline.

**PASS**

---

## 4. The dark mode

### 4.1 What was wrong

The app has no `values-night` folder. It has its own two themes: the
attributes of the app in `values/attrs_theme.xml` are given a light and a
dark colour in `values/colors.xml` and are mapped in the two themes in
`values/styles.xml` (and in `values-v21/styles.xml`, which is the copy
that wins at runtime). The colours that were not written that way were
fixed colours of the light theme and therefore unreadable in the dark
theme.

### 4.2 The repair

* `values/attrs_theme.xml` — the new attributes `secondaryTextColor`,
  `separatorColor`, `stationStatusDeleted`, `stationStatusBroken` and
  `stationStatusPlaying`.
* `values/colors.xml` — `secondaryTextColor` is `#757575` in the light
  theme and `#c0c0c1` in the dark one; `separatorColor` is `#dcdcdc` and
  `#7a7a7d`.
* `values/styles.xml` and `values-v21/styles.xml` — the attributes are
  mapped in both themes. The accent of the dark theme is
  `colorPrimaryOnDark` (`#5aaae0`) and not the dark blue of the light
  theme, which was invisible on the dark background. The overlay of the
  preferences gets its own dark variant
  (`PreferenceThemeOverlay.Dark`), so that the settings are readable.
* The list items of the stations, of the near-me list, of the folders, of
  the history, of the import, of the alarms and of the statistics use the
  attribute of the theme instead of a fixed colour.
* `color/menu_text_color.xml` — the entries of the drawer that are not
  selected use `?attr/secondaryTextColor` instead of the fixed `#777`.
* `values/colors.xml` — `colorTabUnderlineDark` is the light blue of the
  dark theme and not the dark blue of the light theme.

### 4.3 The contrast

| What | Colour | On | Contrast |
|---|---|---|---|
| The second text of a station | `#c0c0c1` | `#2c2c2e` | 7.7 : 1 |
| The line between two rows | `#7a7a7d` | `#2c2c2e` | 3.3 : 1 |
| The accent of the dark theme | `#5aaae0` | `#2c2c2e` | 5.5 : 1 |
| The underline of the tabs | `#5aaae0` | `#2c2c2e` | 5.5 : 1 |

The text needs 4.5 : 1, the lines and the icons 3 : 1. All of them are
above the limit.

### 4.4 The result on the device

The pictures in `screens-dark/` show the nine screens in the dark mode:
the list of the stations, the imported stations, the search, the folders,
the near-me list, the import, the settings, the favourites and the full
player. The text is readable everywhere, the long names of the stations
are cut with an ellipsis and not in half, and nothing was hidden to make
the screen look better.

**PASS**

### 4.5 A defect that was found and not repaired

The bar at the top of the app (the app bar) ends up under the status bar
when the list is scrolled and the bar collapses. The title is then drawn
over the clock of the status bar and the button of the drawer cannot be
tapped.

This defect is **older than this phase**: the code that applies the insets
(`utils/EdgeToEdgeHelper.java`) was not touched by the phases 9, 10 or 11.
It is not the layout of the full player, which is what this phase was
asked to repair, so it is reported here instead of being repaired
silently. It is worth a phase of its own.

**UNVERIFIED / reported, not repaired**

---

## 5. The favourites

The check was run with the script `scripts/check-favourites.py` on the
device.

```
--- add three favourites ---
    favourites in the database: 7
--- open the favourites screen ---
--- clear all favourites ---
    dialog: ['NO', 'YES']
    favourites in the database right after the clearing: 0
    stations in the database right after the clearing: 185
    imported stations right after the clearing: 185
--- undo the clearing ---
    undo at (965,1980)
    favourites in the database after the undo: 7
    stations in the database: 185
```

The picture `screens-dark/08_favorites.png` and the message of the app
("3 favorites have been cleared" with the button **UNDO**) are the
evidence of the message.

After the restart of the app the favourites are still there:

```
1 | Grateful Dead | 1
2 | Phish Radio | 1
3 | SiriusXM Hits 1 | 1
4 | Unwell Music | 1
180 | Recovery Normal | 1
181 | Recovery Disconnect | 1
182 | Recovery Reset | 1
(7 rows)
```

| Question | Result |
|---|---|
| Is there a confirmation before the clearing? | **PASS** |
| Can the clearing be undone? | **PASS** |
| Do the favourites leave the list? | **PASS** |
| Do the favourites leave the storage? | **PASS** |
| Do the imported stations survive? | **PASS** (185 of 185) |
| Are the favourites still there after a restart? | **PASS** |

---

## 6. The metadata of the SiriusXM channels

The service of the channels was reached during the check and it is alive.
It knows 165 channels.

| Artist | The channel of the service | Found by |
|---|---|---|
| Grateful Dead | `gratefuldead`, number 23 | the stable id of the channel |
| Bruce Springsteen | `estreetradio` (E Street Radio), number 20 | the name of the channel |
| Pearl Jam | `pearljamradio`, number 22 | the name of the channel |

The log of the app on the device:

```
I/XmPlaylistNowPlaying: 'Grateful Dead' is the channel 'Grateful Dead'
  (id=067801cb-bb3f-1707-dd21-d77e06bb27c0, deeplink=gratefuldead), found by stable_id
I/XmPlaylistClient: GET https://xmplaylist.com/api/station/gratefuldead -> 200, 24 tracks
I/PLAY: DIAG what=metadata artist=Grateful Dead raw_artist=12.9.79 St. Louis, MO
  raw_title=Shakedown Street rule=concert_info source=xmplaylist
  title=Shakedown Street (12.9.79 St. Louis, MO)

I/XmPlaylistNowPlaying: 'E Street Radio' is the channel 'E Street Radio'
  (id=727fa612-6e53-458e-720d-b662dc974e5d, deeplink=estreetradio), found by normalized_name
I/XmPlaylistClient: GET https://xmplaylist.com/api/station/estreetradio -> 200, 24 tracks
I/PLAY: DIAG what=metadata artist=Bruce Springsteen raw_artist=Bruce Springsteen, E Street Band
  raw_title=One Minute You're Here rule=explicit_artist source=xmplaylist
I/PLAY: DIAG what=metadata artist=Bruce Springsteen raw_artist=From "The River"
  raw_title=Cadillac Ranch REMASTERED rule=explicit_album source=xmplaylist

I/XmPlaylistNowPlaying: 'Pearl Jam Radio' is the channel 'Pearl Jam Radio'
  (id=cdc9bee8-9317-37fa-ec8e-464096670c60, deeplink=pearljamradio), found by normalized_name
I/XmPlaylistClient: GET https://xmplaylist.com/api/station/pearljamradio -> 200, 24 tracks
I/PLAY: DIAG what=metadata artist=Pearl Jam raw_artist=10.31.00 Mt. View, CA
  raw_title=Soon Forget rule=concert_info source=xmplaylist
  title=Soon Forget (10.31.00 Mt. View, CA)
```

| Question | Result |
|---|---|
| Is the track of the Grateful Dead found? | **PASS** |
| Is the track of Bruce Springsteen found? | **PASS** (E Street Radio) |
| Is the track of Pearl Jam found? | **PASS** |
| Is the date and the place of the concert kept? | **PASS** ("12.9.79 St. Louis, MO", "10.31.00 Mt. View, CA") |
| Is the artist of the channel kept? | **PASS** ("Grateful Dead", "Bruce Springsteen", "Pearl Jam") |
| Is the metadata refreshed? | **PASS** (the app asks every 30 s and the track changes) |
| Is anything made up? | **PASS** — every value comes from the service; the artist comes from the table of the channels of the app, and the album of a track is only used when the service names one |

There is no MetroList and no YouTube in the sources: only the service of
the channels of SiriusXM.

---

## 7. The background and the screen off

The station was played with the media button of the system, so that the test
does not need the screen of the device. Then the screen was switched off and
the device was left for a minute.

The log of the app cannot be used for this: the report of the buffer of the
stream (`D/RadioPlayer: buffered N ms.`) stands on the main thread of the
app, and the main thread of the app is idle while the device is dozing. The
frames that the audio server has written are counted instead, because they
show that the data of the stream reaches the speaker.

The log of the check is in `screen-off-playback.log`:

```
=== the screen is switched off ===
    mWakefulness=Dozing

=== waiting 60 s ===
    the session: state=PlaybackState {state=PLAYING(3), ...}
    the frames written by the server: 651033 -> 3490368
    the errors of the player: 0

PASS: the stream went on while the screen was off: the audio server wrote
2839335 frames more, the track stayed active, there were no underruns, the
session stayed PLAYING and there was no error.
```

2839335 frames of 44100 Hz are 64 seconds of audio. The device was dozing
during that time.

| Question | Result |
|---|---|
| Does the playback go on while the screen is off? | **PASS** (64 s of audio were written while the device was dozing) |
| Does the session stay in the state PLAYING? | **PASS** |
| Does the player report an error? | **PASS** (no error) |
| Are there underruns of the audio? | **PASS** (none) |

---

## 8. The commits and the build

The work of the phases 9, 10 and 11 is now three commits of its own, one for
each phase, on the branch `feature/metadata-pipeline-audit`. Nothing was
pushed.

| Commit | Phase | Content |
|---|---|---|
| `9474485` | 9 | the six improvements: the favourites with undo, the recovery of a broken stream, the screen of the imported stations, the metadata of the concert |
| `faface0` | 10 | the repairs of the device report: the crash of the folders, the search of the imported stations, the settings of the SiriusXM channels, the dark mode of the import and of the settings |
| (this phase) | 11 | the final verification: the end of a live stream is a failure, the periodic recovery, the rescue of a player that waits for data, the layout of the full player, the dark mode of the lists |

Every phase was built and checked on its own, without the changes of the
later phases:

| Phase | Build | Unit tests |
|---|---|---|
| 9 | `BUILD SUCCESSFUL` | 699 tests, 0 failures |
| 10 | `BUILD SUCCESSFUL` | 721 tests, 0 failures |
| 11 | `BUILD SUCCESSFUL` | 721 tests, 0 failures, lint without an error |

The command of the last build (the log is in
`build-logs/phase11-final-build.log`):

```powershell
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' `
    ':app:testFreeDebugUnitTest' ':app:lintFreeDebug' `
    ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain'
```

The two packages are built:

* `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-*.apk`
* `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.912-morckx-*.apk`

---

## 9. What was **not** verified

The following points are open. They are listed here so that nobody reads a
"pass" where there is none.

| Point | State | Why |
|---|---|---|
| **Android Auto** | **UNVERIFIED** | There is no car head unit and no Android Auto emulator on the machine. The tree of the car was not walked on a device. The tree of the car is built by the same code as the screen of the imported stations (`BrowserItemFactory`, `RadioDroidBrowser`), and the Android Auto track of the workspace (`validation/android-auto-optimization/`) is a separate research track that was not part of this phase. |
| **The app bar under the status bar** | **reported, not repaired** (§4.5) | The defect is older than this phase and is not the layout of the full player. |
| **The player of a station that is not a live stream** | **UNVERIFIED** | The checks of this phase used live streams. A file that is played from the local storage was not checked on the device. |
| **The Bluetooth and the headset** | **UNVERIFIED** | No headset was connected to the device. The session of the app answered the media button of the system, which is the same path a headset uses, but the sound of a headset was not listened to. |
| **The picture of the album art of a station that has none** | **UNVERIFIED** | Not part of the checks of this phase. |

