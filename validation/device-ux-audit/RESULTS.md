# Results — the audit of the screens on a real device

**Date:** 2026-10-25
**Device:** `moto g power 5G (2024)` (Motorola `ZD222N4S4K`)
**System:** Android 15 (SDK 35)
**Screen:** 1080 × 2400 px at 400 dpi (≈ 411 × 915 dp)
**Build under test:** `RadioDroid-free-debug-DEV-0.86.912-morckx-2a2fd2b.apk`
(`versionCode` 108, `targetSdk` 37, `minSdk` 23)
**Screens:** `screenshots/`

The app was installed with `adb install -r -g`, so the data of the app was
kept. Nothing was uninstalled and no data was cleared.

---

## 1. The screens that were looked at

| File | What it shows |
|---|---|
| `01-main-list.png` | the list of the stations, the four tabs, the drawer button |
| `02-playing-mini.png` | the small player under the list, with a running station |
| `03-player-full.png` | the full player, the tab "Album art" |
| `04-player-info-tab.png` | the full player, the tab "Info" |
| `05-nav-drawer.png` | the navigation drawer |
| `06-import-screen.png` | the screen of the import, the four sources |
| `07-import-result.png` | the import of two channels of the SiriusXM service |
| `08-grateful-dead-xmplaylist.png` | the channel of the Grateful Dead, before the repair |
| `09-player-full-fixed.png` | the same channel, after the repair, with the history of the songs |
| `10-settings.png` | the settings |
| `10-player-menu.png` | the sheet of the lyrics |

---

## 2. What was found

### 2.1 The name of the station is drawn under the status bar — **visible, high**

`03-player-full.png` and `09-player-full-fixed.png`: the name of the station
in the upper left is drawn **over** the clock and the icons of the status
bar. The same is true of the small picture of the station, which stands in
the corner of the status bar.

The layout of the player is drawn edge to edge, and the space for the status
bar is not taken into account. The system bar of Android 15 is drawn over the
content.

**Why it matters:** the name of the station cannot be read, and the clock
cannot be read either. The first thing that the screen shows is broken.

**How to repair it:** the player has to take the insets of the system into
account. The guide for that is
[the insets of Android](https://developer.android.com/develop/ui/views/layout/insets)
and [the screen to the edge](https://developer.android.com/develop/ui/views/layout/edge-to-edge).
The place to do it is `layout_player_full.xml` and `layout_player_small.xml`,
with `android:fitsSystemWindows="true"` on the container, or the insets read
in `FragmentPlayerFull.java`.

### 2.2 The tabs of the player are cut off on the right — **visible, medium**

`03-player-full.png`: the tab "Info" of the pager of the player stands with
its right edge outside of the screen, and the tab "Recordings" of the pager of
the history is cut in the same way. The bounds that the system reported for
the tab "Info" are `[…][1048, …]` in a screen of 1080 px, and the text is
longer than that.

**Why it matters:** the last letter of the tab is missing, and a finger
cannot land on the middle of the word.

**How to repair it:** the pager of the player uses a `TabLayout` that is
filled with the tabs. Either the tabs are made scrollable
(`app:tabMode="scrollable"`) or the text of the tabs is made shorter.

### 2.3 The source of the name is on another tab — **visible, medium**

`04-player-info-tab.png`: the label that says where the name of the song came
from (`textViewMetadataSource`) stands on the tab **"Info"**, and not next to
the name of the song. The user has to know that the label is there, and has
to change the tab to see it, and the name of the song changes while the
audio plays.

The repair is written down in `docs/ux-research-and-proposal.md`, proposal 1.

### 2.4 "Lyrics" has no icon in the settings — **visible, low**

`10-settings.png`: every entry of the settings has an icon, and the entry
"Lyrics" is the only one without. The list of the settings is
`FragmentSettings.java` with `res/xml/preferences.xml`.

### 2.5 The log of the app is hard to find — **visible, low**

The log of the app — the place where the reason of a name is written down —
is behind **Settings → (a section of the diagnostics) → "Show log"**
(`FragmentSettings.java`, the preference `show_log`). There is no entry in
the list of the settings that is called "Log" or "Diagnostics", and nothing
points to it.

**How to repair it:** the entry of the diagnostics deserves a name that says
what it is, and the name of the source of the song should be a link to the
log.

### 2.6 The log is the only place that says why a name looks the way it looks — **fixed in this round**

Before this round the log had a line with the name of the song, but not the
text that the source sent and not the rule that was used. The line that was
added says all of it:

```
I/PLAY: DIAG what=metadata source=stream rule=station_suffix+by_artist confidence=high
        freshness=verified mapping=unmapped
        raw_title=Just in Time by Dick Hyman - Classic Vinyl on walmradio.com
        title=Just in Time artist=Dick Hyman album=Classic Vinyl HD event=-
```

### 2.7 A text of the stream that is not a song is shown as a song — **visible, medium**

On the channel of the Grateful Dead the stream sends texts like
`donate 2 gdradio - Grateful Dead`, `Walk a Mile PSA` and
`End Hunger PSA` (see the history of the songs in `09-player-full-fixed.png`).
They are texts of the channel and not songs, and they go into the history of
the songs and into the scrobbler like a song.

This is the known shape "a text of a station is not a song" and it was not
touched in this round, because a rule that throws such texts away must not
throw a song away with them. A shape that is safe to recognise: a text that
names a public service announcement, a donation or a show.

### 2.8 The name of the artist was empty on a channel of an artist — **fixed in this round**

See `validation/metadata-pipeline-audit/RESULTS.md`, section 5.4. Before the
repair the media session of the device carried
`title=1992-12-16 Not Fade Away artist=null`. After the repair it carries
`title=Morning Dew artist=Grateful Dead`.

Both states are visible in one picture, `09-player-full-fixed.png`: the older
entries of the history of the songs have no name of the artist, the newer
ones have it.

---

## 3. What worked well

* The **small player** (`02-playing-mini.png`) shows the name of the station
  and the name of the song in two lines, and the name of the song is already
  split into the song and the artist. That is the most important thing on the
  screen and it is right.
* The **history of the songs** (`09-player-full-fixed.png`) shows the song and
  the artist in two lines each, which is what the user needs to find a song
  again.
* The **import** (`06-import-screen.png`, `07-import-result.png`) is clear:
  the four sources, the switch of the SiriusXM channels, the filter, the
  number of the stations that are picked, and a button that says what it
  does.
* The **settings** (`10-settings.png`) are in the AndroidX preference
  framework and are grouped into sections that a person can follow.
* The sheet of the **lyrics** (`10-player-menu.png`) opens over the player
  and says when there is nothing to show.

---

## 4. The measurements of the run

* The app started without an error in the log of the system
  (`adb logcat -d *:E` showed nothing of the app).
* The name of the song of a station that is playing arrives **once**, and not
  once every few seconds: over more than a minute of playing there were
  **2** lines in the log for **2** songs, while the tags of the stream
  repeated themselves all the time.
* The service of xmplaylist answered from the device:
  `GET https://xmplaylist.com/<redacted> -> 200, 165 channels` and
  `-> 200, 24 tracks`. The address is redacted in the log.
* The channel was found by the identifier that the playlist names:
  `'Grateful Dead' is the channel 'Grateful Dead' (id=067801cb-…, deeplink=gratefuldead), found by stable_id`.
* The newest entry of the channel of the Grateful Dead was **6 hours and 14
  minutes** old. The app did **not** show it as the song that plays now.
* The media session carried the name of the song, the name of the artist and
  the album: the bundle of the metadata had 8 keys, and the log of the app
  wrote `MEDIASESSION title=Just in Time artist=Dick Hyman album=Classic Vinyl HD`.
