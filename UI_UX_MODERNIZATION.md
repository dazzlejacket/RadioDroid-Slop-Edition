# The modernization of the interface

*Phase 3 of the modernization — 2026-11-01*

This report says what the app looks like now, what was broken before, and what
the app promises and what it does not promise. The measurements are in
[`validation/ui-ux-modernization/RESULTS.md`](validation/ui-ux-modernization/RESULTS.md).

The app was not rewritten. It is still Java, still XML, still minSdk 23, and
the engine of the playback was not touched at all: this phase changed the
surfaces and the decisions of the layout, not the way a stream is played.

---

## 1. The three defects that were measured

The defects were found by looking at the screen of a real phone
(`moto g power 5G`, Android 15, 1080 × 2400, 400 dpi) and by reading the
bounds of the views out of the screen, not by reading the XML.

### 1.1 The title of the screen slid under the clock

The bar at the top of the app carried the flags `scroll|enterAlways`. The
child of the bar was marked `pin`, so the bar could never fold itself away —
the only thing it could do was to slide up. The space for the status bar is
the padding of the bar (`EdgeToEdgeHelper`), and that padding scrolled away
with it.

Measured before the change, after a scroll of the list:

| View | Bounds |
|------|--------|
| `app_bar_layout` | `[0,0][1080,117]` |
| the title of the screen | y 0 … 54 |
| the status bar | y 0 … 63 |

The bar was **117 px high** — less than the height of a status bar and a
toolbar together. The title and the clock stood in the same place.

### 1.2 The mini player was always there, even with nothing to play

The bottom sheet had a fixed peek height, and the content of the screen
reserved the same room with a fixed margin. Both of them were constants, so
the row was on the screen **always**: with no station at all the user saw an
empty bar above the navigation bar, and every list of the app ended above a
strip that had nothing to show.

### 1.3 The row of the mini player was cramped and cut off

| What | Before | After |
|------|--------|-------|
| the picture of the station | 36 dp | **44 dp** |
| the buttons of the row | 36 dp | **48 dp** |
| the name of the station | 12 sp, the colour of the accent | **13 sp, the colour of the text** |
| the song under the name | 12 sp | 12 sp, the colour of the text |

The buttons were smaller than the 48 dp that the guidance of Android asks
for, so they were hard to hit with a finger.

There was a second, worse problem with the height. The sheet shows the row
**only as far as its peek height reaches**, and the row grows with the font
of the system. With a big font the row was taller than the peek height, and
the bottom of the row — the play button — was cut off.

---

## 2. The mini player

### 2.1 The row is shown when there is something to show

The decision is now taken in one place, `utils/MiniPlayerLayout.java`, and it
is plain Java without an Android dependency, so it can be checked in a unit
test:

```java
MiniPlayerLayout.compute(hasStation, minimumHeightPx, measuredHeightPx)
```

* **No station at all** — nothing plays and the history is empty — the row is
  hidden: the peek height and the room that the content leaves are both `0`.
  The sheet is pushed out of the screen and the list of the app uses the room
  that the row would have taken.
* **A station** — the one that plays, or the last one that played — the row
  is shown. A stream that was **stopped** keeps its station, so the user can
  start it again from the row.

The sheet and the room that the content of the screen leaves use **the same
number**, so the three cannot disagree: the row is neither cut off at the
bottom nor hidden behind the navigation bar.

### 2.2 The row grows with the font of the system

The row reports the height that it needs to the activity, and the activity
sets the peek height of the sheet to that height. A row that is taller
because the font of the system is bigger is shown whole.

### 2.3 The row is one thing for the screen reader

The row used to be a list of separate views for the screen reader. It is now
one thing that is read out as one thing:

```
<station name>. <song>. Open the player.
```

The play button says **Play** or **Pause** and follows the playback, and the
rewind button keeps its own name.

### 2.4 The row is never behind the navigation bar

The sheet is a child of the `CoordinatorLayout`, and the navigation bar is
below it, so the row stands **on** the navigation bar and never behind it.
The system bars are handled by `EdgeToEdgeHelper` and by `PlayerSheetInsets`,
which were not changed by this phase.

Measured on the phone while a station played:

| View | Bounds |
|------|--------|
| `fragment_player_small` | `[0,2060][1080,2200]` |
| `bottom_navigation` | `[0,2200][1080,2400]` |
| `playerRadioImage` | `[20,2075][130,2185]` — 44 dp |
| `buttonPlay` | `[950,2070][1070,2190]` — 48 dp |

---

## 3. The bar at the top of the app

The flags that let the bar slide away are gone. The bar stands where it is,
and the content of the screen scrolls **under** it, so the title of the screen
is always there and always says where the user is.

Measured after the change, on the home screen, on the imported stations and
after a restart of the app:

| View | Before | After |
|------|--------|-------|
| `app_bar_layout` | `[0,0][1080,117]` | `[0,0][1080,257]` |

The bar is now as high as the status bar, the toolbar and the tabs together,
and the title stands below the clock.

---

## 4. The list of the stations

The row of a station was rebuilt:

* the picture of the station is **56 dp** (it was 70 dp in a frame of 90 dp
  that was not square and not filled);
* the button that opens the actions of the station is **48 dp**;
* the name of the station is **16 sp** and the line that describes it is
  **13 sp**, so that the two do not shout at each other;
* a **long press** opens the actions of the station, so that they can be
  reached without hunting for the small button.

### 4.1 The density of the row

The setting `compact_style` gives the **compact** or the **comfortable**
density. Two defects of it are fixed:

* the compact density set the **width** of the picture but not its height, so
  the logo of the station was stretched;
* the density was only applied when the pictures were loaded, so a row
  without a picture was never compact.

The numbers of both densities come from the resources, and the row of the
layout and the row of the adapter use the same ones.

---

## 5. The full player

* The name of the **song** and the name of the **artist** have their own
  lines now. Before they were one text, `Song - Artist`, that was put into a
  field that shrank to the size of the text.
* The **state of the stream** is shown under the song: *Playing*, *Buffering*
  or *Paused*. Without that line a screen that is silent looks broken.
* The name of the **station** stands in the head of the sheet, as before.
* The song of the **station** that plays and the **artist** come from the
  normalised metadata, as before. The engine of the playback was not touched.

---

## 6. The settings

The settings had **thirteen** groups; they have **seven** now, and the groups
follow the way the user thinks about the app:

| Section | What is in it |
|---------|---------------|
| **Playback** | how the stream is opened, the equalizer, what the app does when it starts, the alarm |
| **Metadata** | the words of the song, Last.fm, the services that look up the name of the track, the discovery |
| **Imports & Stations** | the pictures, the lists of the radio browser, the backup of the favourites, the MPD servers |
| **Recording & Rewind** | the name of a recording, the seconds before the recording, the rewind |
| **Android Auto** | the proxy of the phone, the check of the radio browser, the favourites of the user |
| **Appearance** | the theme, the round pictures, the density of the rows, the navigation bar |
| **Advanced** | the times of the network, the update of the app, the log, the information about the app |

**No key of a setting changed.** The value of a setting is stored under its
key, so a new or a renamed key would reset the setting of the user. The keys
were compared before and after the change: the 74 keys of the settings are
the same, and the key `last_fm_api_key` — which stood **twice** in the old
file, in the group of Last.fm and in the group *Other*, where the second one
silently won — stands now once.

The search of the settings still works, and it finds the settings of every
section.

---

## 7. The states of the lists

A list of the app has three states: the list itself, the spinner while the
list is read, and the text that says that there is nothing to show. The
screens of the imported stations, of the search and of the folders had them
already; the **favourites** and the **history** had none — an empty list
looked like a broken screen.

The three states are now one layout (`view_list_state.xml`) and one class
(`utils/ListStateHelper.java`), and the favourites and the history say what
the user can do:

> No station is a favourite yet. Open a station and mark it as a favourite,
> and it shows up here.

---

## 8. What was **not** changed

* **The engine of the playback.** `ExoPlayerWrapper`, the ring buffer, the
  reconnection controller and the recording are the same as before this phase.
  The rewind button of the mini player is the same one as before.
* **The tree of the imported stations.** *Imported Playlists → Source →
  Category → Station* is untouched, and the imported stations are still not
  favourites.
* **The settings of the user.** Every key is the same; see § 6.
* **The name of the package.** `net.programmierecke.radiodroid2`, so that the
  installations of the users are updated in place.
* **The database.** No migration, nothing destroyed.

---

## 9. What the app promises and what it does not

**It promises** that the row of the mini player is there while a station
plays, that it is never behind the navigation bar, that it is never cut off
by a big font, and that the title of the screen is never under the clock.

**It does not promise** that the Android Auto tree of a car head unit was
checked — there is no head unit and no Android Auto emulator on the machine.
The tree of the car reads the same folders from the same database, and this
phase did not touch it.
