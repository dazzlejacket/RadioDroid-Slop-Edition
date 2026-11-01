# The results of the third phase — the modernization of the interface

*2026-11-01*

Every claim of this phase has a command and a result here. The report that
says what the app does now is [`UI_UX_MODERNIZATION.md`](../../UI_UX_MODERNIZATION.md).

---

## 1. What was measured before the change

The device: a **moto g power 5G**, Android 15, 1080 × 2400 pixels, 400 dpi.
The app was the one that was committed before this phase.

The bounds were read out of the screen of the device, not out of the XML:

```
adb -s ZD222N4S4K shell uiautomator dump /sdcard/ui.xml
```

| View | Bounds | What it means |
|------|--------|---------------|
| `main_content` | `[0,0][1080,2400]` | the screen |
| `coordinatorLayout` | `[0,0][1080,2200]` | the app, without the navigation bar |
| `app_bar_layout` | `[0,0][1080,117]` | **117 pixels — less than a status bar and a toolbar together** |
| `containerView` | `[0,117][1080,2060]` | the content of the screen |
| `bottom_sheet` | `[0,2060][1080,2200]` | the row of the mini player, always 140 pixels high |
| `bottom_navigation` | `[0,2200][1080,2400]` | the navigation bar |

The status bar of the device is 63 pixels high, and the title of the screen
stood between y 0 and y 54. **The title and the clock were in the same
place.**

The row of the mini player was always 140 pixels high, also when there was no
station at all, so the user saw an empty bar above the navigation bar and
every list of the app ended above a strip that had nothing to show.

---

## 2. The build

```
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' `
    ':app:testFreeDebugUnitTest' ':app:lintFreeDebug' `
    ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain'
```

| What | Result |
|------|--------|
| Unit tests | **1244 tests in 147 classes, 0 failures, 3 skipped** |
| Lint | **0 errors**, 921 findings (warnings and notes) |
| `assembleFreeDebug` | **BUILD SUCCESSFUL** |
| `assemblePlayDebug` | **BUILD SUCCESSFUL** |

The tests of the phase:

| Test | What it holds |
|------|---------------|
| `MiniPlayerLayoutTest` | the row is hidden without a station, the sheet and the content leave the same room, a row that grows with the font is not cut off |
| `SettingsSectionsResourcesTest` | the seven sections are there, and every one of the 74 keys of the settings stands in the settings exactly once |

Two tests of the earlier phases were changed, because they named the group
that the settings of the services stand in: the services that look up the
name of the track moved from the group *Other* to the group *Metadata*. The
meaning of the tests did not change: the settings have to be easy to find and
they must not stand in a group of their own with a single switch in it.

### The packages

| Package | Bytes | SHA-256 |
|---------|-------|---------|
| `RadioDroid-free-debug-DEV-0.86.912-morckx-54fdae56.apk` | 17 521 585 | `8A25AFBCDCDD542BF8DB698043BC9792F38D36628222D8BE696A28C6953DF1F8` |
| `RadioDroid-play-debug-DEV-0.86.912-morckx-54fdae56.apk` | 18 924 508 | `CAE218F2A3E0121EE23CCB58A7EE9D83C0F6A63FB6119A80DC728DCF96CDA7E3` |

The name of the package is `net.programmierecke.radiodroid2`, as before, so
that the installations of the users are updated in place.

---

## 3. The keys of the settings

The keys were compared before and after the change:

```
git show HEAD:app/src/main/res/xml/preferences.xml   # before
# and the file in the working tree                      # after
```

| | |
|---|---|
| Keys of the settings before | 74 (the file held 75, `last_fm_api_key` stood twice) |
| Keys of the settings after | **74, every one of them the same** |
| The keys of the groups | 13 → 7 |

The key `last_fm_api_key` stood twice in the old file: once in the group of
Last.fm and once in the group *Other*. The second one won silently, so the
setting of Last.fm was the one of the group *Other*. It stands now once, in
the group *Metadata*.

---

## 4. The walk through the screens

The walk is `scripts/phase3-check.py` in the outer workspace. It opens every
screen, takes a picture of it, and measures the parts that were broken.

```
python scripts\phase3-check.py validation\ui-ux-modernization\screenshots\light light
python scripts\phase3-check.py validation\ui-ux-modernization\screenshots\dark  dark
```

| Theme | Checks | Failed |
|-------|--------|--------|
| light | 33 | **0** |
| dark | 39 | **0** |

The reports of the walks are in `screenshots/light/report-light.txt` and
`screenshots/dark/report-dark.txt`.

### What the walk measured

| Claim | How it was measured |
|-------|---------------------|
| The bar of the app does not slide under the clock | the bounds of `app_bar_layout` on every screen |
| The row of the player is above the navigation bar | the bounds of `fragment_player_small` and of `bottom_navigation` |
| The picture of the station is 44 dp | the bounds of `playerRadioImage`: 110 pixels |
| The buttons of the row are 48 dp | the bounds of `buttonPlay`: 120 pixels |
| The button of the row follows the playback | the name of the button is *Pause* while the station plays |
| The row is one thing for the screen reader | the name of the row: `102.7 KIIS FM. Open the player.` |
| The station keeps playing while the user navigates | the state of the media session of the app |
| The seven sections of the settings are there | the names on the screen of the settings |

### The numbers after the change

| View | Before | After |
|------|--------|-------|
| `app_bar_layout` | `[0,0][1080,117]` | **`[0,0][1080,257]`** |
| `fragment_player_small` | always `[0,2060][1080,2200]` | `[0,2060][1080,2200]`, and **gone** when there is no station |
| `playerRadioImage` | 36 dp (90 pixels) | **44 dp (110 pixels)** |
| `buttonPlay` | 36 dp (90 pixels) | **48 dp (120 pixels)** |

### The landscape

The device was turned into the landscape (`user_rotation 1`):

| View | Bounds |
|------|--------|
| `app_bar_layout` | `[0,0][2400,200]` |
| `fragment_player_small` | ends at 880 |
| `bottom_navigation` | starts at 880 |

The row stands **on** the navigation bar and never behind it.

### The big font

The font of the system was set to 150 and to 200 percent while a station with
a song was playing:

| Font | The row | The name of the station | The song |
|------|---------|------------------------|----------|
| 100 % | `[0,2060][1080,2200]` — 140 pixels | `[160,2078][950,2123]` | `[160,2142][950,2182]` |
| 150 % | `[0,2060][1080,2200]` — 140 pixels | `[160,2096][950,2164]` | inside the row |
| 200 % | **`[0,2035][1080,2200]` — 165 pixels** | `[160,2035][950,2120]` | `[160,2120][950,2200]` |

At 200 percent the two lines need more room than the smallest height of the
row, so **the row grew by 25 pixels and the sheet followed it**: the song ends
exactly at the lower edge of the row and is not cut off. When the font was set
back to 100 percent, the row went back to 140 pixels. The picture of the
station and the play button were inside the row at every size.

Before this phase the row had a fixed height of 140 pixels, so at 200 percent
the lower line — the song — was cut off by the lower edge of the screen.

### The restart of the app

The app was stopped and started again. The bar stands where it is, the row is
there with the station of the user (`102.7 KIIS FM`), and the button says
*Play*, so the playback can be started again. The playback itself is stopped
by the restart, which is what a stopped app is supposed to do.

---

## 5. What was not checked

* **The Android Auto tree.** There is no head unit and no Android Auto
  emulator on the machine. The tree of the car reads the same folders from
  the same database, and this phase did not touch that code.
* **A tablet.** The device is a phone. The layouts of the app are the same on
  a tablet, but they were not measured on one.
* **The metadata of a station that sends machine text.** A station that sends
  a text like `- text="Spot Block End" amgTrackId="9876543" length=…` is
  shown as it was sent. The decision whether a text is the name of a song
  belongs to the normalisation of the metadata, which was delivered in the
  first phase and was not changed by this one.

---

## 6. The data of the user

The app was installed over the app that was already on the device
(`adb install -r`), so the database, the settings, the favourites and the
imported stations were not touched. The database was read out of the device
after the walk with `scripts/pull-db.py`:

| | After the walk |
|---|----------------|
| Rows in `stations` | 2287 |
| Rows with `imported = 1` | 2270 |
| Rows with `favourite = 1` | 30 |
| Rows with a state (the stations that are marked as deleted) | **0** |
| Rows in `track_history` | 120 |
| Folders | 46 |

The tree of the imported stations is untouched: the folders still read
*Imported Playlists → Source → Category*, for example

```
imported-playlists                                          'Imported Playlists'
imported-playlists:3caf982a-…                                'msf:1000004023'
imported-playlists:3caf982a-…:category:460bf3c2-…            'Radio | Sirius XM'
```

The imported stations are still **not** favourites: the 2270 imported rows
are a different set than the 30 favourite rows.
