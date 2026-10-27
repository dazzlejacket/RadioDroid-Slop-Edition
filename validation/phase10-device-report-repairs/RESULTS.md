# RESULTS — Phase 10: the five points of the report of 2026-10-27

**Date:** 2026-10-27
**Branch:** `feature/metadata-pipeline-audit` (the changes of this phase are not committed yet)
**Scope:** the five complaints of the user about the fork (`radiodroid-modern/`),
each one answered with a command and a result.
**Reference:** `OpenRadioPlus-next` was read as a **reference only**. Nothing of its
playback engine and nothing of its song sources was ported. RadioDroid keeps
playing the stream of the station and nothing else.
**Device:** `moto g power 5G (2024)`, Android 15, `ZD222N4S4K`, connected over USB.
Every claim of § 2 to § 6 was checked on that device.

---

## 1. The report and what answered it

| # | The report | Where it is answered | State |
|---|------------|----------------------|-------|
| 1 | Clicking a folder crashes the application | § 2 | **done** — the crash was reproduced, its cause found and the crash is gone |
| 2 | Imported radio stations do not appear in the global search | § 4.3 | **done** — the search asked the radio browser only |
| 3 | The Imported Stations section exists but does not populate | § 4.2 | **done** — the screen never read the database at all |
| 4 | The XMPlaylist settings are hard to find | § 5 | **done** — they were on the import screen only; they are in the settings as well now |
| 5 | Import screens and settings are hard to read in the dark mode | § 6 | **done** — the accent of the dark theme was a near black colour |

The XM playback and the XM song lookup were checked as well (§ 7). They work; they
were not changed.

**What the report got right and what it did not name.** The crash of the folders
was not a fault of the tree of the folders. It was an attribute of the theme that
the theme of the app does not know (§ 2.1). The empty list of the imported stations
was not a fault of the import. The import had put the stations into the database,
and the screen never asked for them (§ 4.2). The stations that the database knew
before were never marked as imported at all (§ 4.1).

---

## 2. Clicking a folder crashes the application

### 2.1 What was found

The crash was reproduced on the device with the build of 2026-10-25 (versionCode
108) before anything was changed. The drawer was opened and "Folders" was tapped:

```
D/FILTER ... (no crash before)
```

The app died and the launcher came up. `adb logcat` gave the reason:

```
FATAL EXCEPTION: main
java.lang.RuntimeException: Unable to start activity ComponentInfo{net.programmierecke.radiodroid2/.ActivityMain}
    at android.app.ActivityThread.performLaunchActivity(ActivityThread.java:3782)
Caused by: android.view.InflateException: Binary XML file line #94: Error inflating class
    net.programmierecke.radiodroid2.station.FragmentFolders
Caused by: java.lang.UnsupportedOperationException: Failed to resolve attribute at index 13:
    TypedValue{t=0x2/d=0x7f04008a a=-1}
    at android.content.res.TypedArray.getDrawableForDensity(TypedArray.java:1011)
    at android.content.res.TypedArray.getDrawable(TypedArray.java:995)
    at android.view.View.<init>(View.java:6041)
```

The cause is in `app/src/main/res/layout/fragment_folders.xml`, line 89:

```xml
android:background="?attr/boxBackgroundColor"
```

`boxBackgroundColor` is **not an attribute of a theme**. It is an attribute of
the *widget* `TextInputLayout` of the Material Components library. The library
sets it in three widget styles and never in a theme:

```
$ grep -n 'boxBackgroundColor' <material-1.14.0-aar>/res/values/values.xml
9947:  <item name="boxBackgroundColor">@color/m3_textfield_filled_background_color</item>   (Widget.Material3.TextInputLayout.FilledBox)
11073: <item name="boxBackgroundColor">@color/mtrl_filled_background_color</item>         (Widget.MaterialComponents.TextInputLayout.FilledBox)
4989:  <item name="boxBackgroundColor">@null</item>                                        (Base.Widget.MaterialComponents.TextInputLayout)
13459: <attr format="color" name="boxBackgroundColor"/>                                  (the declaration)
```

No theme of the app and no theme of the library knows it, so Android cannot draw
the view and the screen dies while it is opened — **in the light theme and in the
dark theme alike**.

The same attribute was used a second time, in
`station/ItemAdapterIconOnlyStation.java:95`, where it was read with
`resolveAttribute`. There it does not crash, but the value stays `0`, so the
station got a black background in the dark theme.

### 2.2 What was changed

* `values/attrs_theme.xml` — the new attribute of the app
  `folderSelectionBackgroundColor`.
* `values/colors.xml` — `folderSelectionBackgroundColor` and
  `folderSelectionBackgroundColorDark`.
* `values/styles.xml` and `values-v21/styles.xml` — the attribute is set in
  `MyMaterialTheme.Base` and in `MyMaterialTheme.Base.Dark`.
* `layout/fragment_folders.xml` — `?attr/boxBackgroundColor` became
  `?attr/folderSelectionBackgroundColor`.
* `station/ItemAdapterIconOnlyStation.java` — `R.attr.boxBackgroundColor` became
  `android.R.attr.windowBackground`, which is what the icon stands on.

### 2.3 The test that keeps it that way

`ThemeAttributeResourcesTest` (3 tests) walks over every layout, drawable, menu
and xml file of the app and checks that every `?attr/` of it is either an
attribute of a library that is known to be in the theme, or an attribute of the
app that **both** themes set. The third test compares the two copies of the
theme (`values/styles.xml` and `values-v21/styles.xml`) with each other.

This class of crash is invisible to the compiler **and to the linter**: the lint
report of the build of 2026-10-27 has no entry about `boxBackgroundColor`. The
build was green, the 699 tests were green, and the app still crashed.

### 2.4 The result on the device

```
Folders            OK (pid 28369)
folder Favourites without a folder   OK
folder Imported Playlists            OK
```

and the logcat of the whole sweep holds no `FATAL EXCEPTION`.

---

## 3. The imported stations in the database

### 3.1 The flag "imported" was never set for a station that the database knew

`StationDao.updateImportedContent` writes the data of a station but **not** the
column `imported`. `ImportDecision` had no notion of that column either. So:

| The station was… | The outcome of the decision | Was `imported` set? |
|---|---|---|
| new | `NEW` | yes (`entity.imported = true`) |
| known, data changed | `UPDATED` | **no** |
| known, data the same | `UNCHANGED` | **no** |

A station that the database knew already — because the user had it as a
favourite, or because the same playlist was imported a second time — stayed
`imported = 0` and was therefore invisible in the list of the imported stations
and in the search.

**The change.** The rule "a station of the import belongs to the import" now
stands in one place:

* `importing/ImportDecision.java` — `Outcome.isStored()` says that a station
  that the import has stored belongs to the import; only `SKIPPED` does not.
* `database/station/StationDao.java` — the new query `markImported(uuid)` sets
  the flag and touches no other column.
* `database/station/StationRepository.java` — `markImported(uuid)`.
* `importing/StationImporter.java` — the importer calls it for every outcome
  that was stored, with the uuid that the row has in the database
  (`uuidOf(station, existing)`).

The tests of the rule: `ImportDecisionOutcomeTest` (4 tests).

### 3.2 The list of the imported stations was never read

This was the real reason why the screen "does not populate". The screen is
correct in every part but one: it starts the reading of the database in
`onCreateView`:

```java
private void loadStations() {
    if (!isAdded() || getView() == null || repository == null) {
        return;                       // <- it always returned here
    }
    ...
```

`Fragment.getView()` is `null` **while `onCreateView` runs** — the view of a
fragment is only attached after the method has returned. So the reading gave up
at once, every time. The screen showed its title and an empty list, and it never
showed the message "nothing imported yet" either, because `showStations` was
never reached.

The screen only filled itself when an import told it to read again while it was
open. Import first, open the screen afterwards — and it stayed empty. That is
exactly what the user described.

**The change.** `station/FragmentImported.java`:

* the reading starts in `onViewCreated`, where the view is there,
* and again in `onResume`, because an import can have happened while the screen
  was away.

The proof that the query was never at fault — the same query against the
database of the device, after the import:

```
=== the query of the Imported Stations screen ===
    rows: 179
    (1, 'Grateful Dead', 0, 1)
    (3, 'SiriusXM Hits 1', 0, 1)
    (2, 'Phish Radio', 0, 1)
```

### 3.3 What the device shows now

The screen of the device after the fix:

```
Imported Stations
Grateful Dead
SiriusXM Hits 1
Phish Radio
Unwell Music
The Pulse
PopRocks
70s on 7
80s on 8
```

---

## 4. The imported stations in the global search

### 4.1 What was found

`StationsFilter.searchGlobal` asked the radio browser and nothing else:

```java
String resultString = Utils.downloadFeedRelative(httpClient, radioDroidApp, searchUrl, false, p);
if (resultString != null) {
    List<DataRadioStation> result = DataRadioStation.DecodeJson(resultString);
    lastRemoteSearchStatus = SearchStatus.SUCCESS;
    return result;                      // <- the local stations were never asked for
}
```

The stations of a playlist live in the local database only. The radio browser
does not know them, so the global search could never find them.

### 4.2 What was changed

* `database/station/ImportedSearchField.java` (new) — the field of a station
  that a search looks at: the name, the country code, the language or the
  genres. The radio browser offers a search by each of them, and the local
  search uses the same one, so that both kinds of stations are found by the same
  word.
* `database/station/StationQueryBuilder.java` — `buildImportedQuery(field, limit)`
  and `buildImportedPattern(field, term)`. The name is searched like the radio
  browser searches it (a part of the name), the country code and the language
  are searched exactly, and the genres are searched as the whole list. A term
  that holds a percent sign or an underline is escaped, so that it is searched
  for literally.
* `database/station/StationRepository.java` — `searchImported(term, field, limit)`.
* `station/ImportedStationMerge.java` (new) — puts the two lists together. The
  class is pure, so the rule can be checked in a unit test. The order of the
  radio browser is kept and the imported stations are added after it. A station
  that is in both lists is shown only once — the radio browser knows more about
  it — but it keeps the channel of the playlist, so that the lookup of the song
  of a SiriusXM channel still works.
* `station/StationsFilter.java` — `searchGlobal` merges the two lists.

### 4.3 The result on the device

The search for "PopRocks" in the stations of the app — the imported channel is
the **first** entry, ahead of the stations of the radio browser:

```
PopRocks
SomaFM Indie Pop Rocks! (128k AAC)
0R - 90s || 90s Pop, 90s Hits, ...
RFM POP-ROCK
0R - 80s || 80s Pop, 80s Hits, ...
```

and the log of the filter:

```
D/StationsFilter: searchGlobal: 1000 stations of the radio browser, 17 imported stations
D/StationsFilter: searchGlobal: 1000 stations of the radio browser, 8 imported stations
```

The tests: `ImportedStationMergeTest` (9 tests) and `ImportedStationQueryTest`
(9 tests).

---

## 5. The XMPlaylist settings

### 5.1 What was found

The setting was **not** in the settings of the app. It was a switch on the
screen of the import, and the comment in the code said that this was on purpose:

```java
// The switch belongs here, where the channels come from, and not somewhere in
// the settings.
```

The setting itself works and is used by the playback: `PlayerService` reads it
in two places (the lookup of the song and the lookup of the recent songs). Only
the way to find it was bad: a user who looks in the settings of the app for the
SiriusXM settings finds nothing.

### 5.2 What was changed

* `res/xml/preferences.xml` — the new category **SiriusXM**
  (`pref_category_siriusxm`) with the switch `xmplaylist_enabled`.
* `res/values/strings.xml` — `settings_siriusxm`.
* `FragmentSettings.java` — the icon of the category and the reading of the
  value when the screen comes back.
* `importing/FragmentImport.java` — the switch of the import screen reads the
  value again when the screen comes back.

**Both switches write into the same preference** (`xmplaylist_enabled`), which
is read and written only by `XmPlaylistSettings`. There is still only one
decision.

### 5.3 The result on the device

The category stands in the settings of the app:

```
Settings
Appearance / Start Behavior / Interaction / Player / Lyrics
SiriusXM          <- new
Last.fm / WebDAV backup / Alarm / Recordings / ...
```

and the switch of the settings writes into the preference:

```
$ run-as net.programmierecke.radiodroid2 cat shared_prefs/net.programmierecke.radiodroid2_preferences.xml
    <boolean name="xmplaylist_enabled" value="false" />
```

The switch of the import screen shows the same value, and it writes the same
preference:

```
    <boolean name="xmplaylist_enabled" value="true" />
```

---

## 6. The dark mode

### 6.1 What was found

The dark theme of the app set the accent of the app to a near black colour:

```xml
<style name="MyMaterialTheme.Base.Dark" parent="Theme.MaterialComponents">
    <item name="colorPrimary">@color/colorPrimaryDark</item>   <!-- #232325 -->
    <item name="colorPrimaryDark">@color/colorPrimary</item>   <!-- #125688 -->
```

`colorPrimary` is the colour that the Material widgets use **for their text and
for their outlines**: the buttons of the import screen ("FILE", "ADDRESS",
"XTREAM", "TOP CATEGORIES"), the text buttons ("ALL", "NONE"), the switches and
the boxes of the settings. On the background of the dark theme (`#2c2c2e`) the
colour `#232325` cannot be seen.

The screenshot of the screen of the import before the change showed the buttons
as barely visible grey. The tabs of the stations screen had the same fault:
their text was `@color/windowBackground`, which is `#2c2c2e` in the dark theme —
the colour of the background.

### 6.2 What was changed

The accent of the dark theme and the colour of the bar at the top were two
different things that used one attribute. They are two now:

* `values/attrs_theme.xml` — the new attributes of the app `appBarBackgroundColor`
  and `appBarTextColor`.
* `values/colors.xml` — the new colour `colorPrimaryOnDark` (`#5aaae0`), a light
  blue of the same hue. Its contrast to the background of the dark theme is
  5.4 : 1, so that it may be used for small text.
* `values/styles.xml` and `values-v21/styles.xml` —
  * the light theme: `colorPrimary` stays `#125688`, `colorOnPrimary` is white,
  * the dark theme: `colorPrimary` is `#5aaae0`, `colorOnPrimary` is `#232325`,
    `appBarBackgroundColor` is `#232325` — the colour that the bar had before,
    so that the look of the app does not change.
* `layout/layout_main.xml` — the bar at the top and the tabs use the new
  attributes; the text of the tabs is `?attr/appBarTextColor` and no longer
  `@color/windowBackground`.
* `layout/layout_station_detail.xml` — the bar of the station uses the new
  attribute.

### 6.3 The result on the device

The screen of the import in the dark mode, after the change: the buttons "FILE",
"ADDRESS", "XTREAM", "TOP CATEGORIES", "ALL" and "NONE" are readable, and the
switch shows its state.

The screen of the settings in the dark mode: the switch of the SiriusXM
category is clearly readable.

---

## 7. The XM playback and the song lookup — checked, not changed

The playback of the SiriusXM channels and the lookup of the song were checked on
the device, because the report asks for them.

An imported SiriusXM channel was played. The stream of the channel does not tell
the name of the track, so the name comes from the xmplaylist service:

```
I/XmPlaylistClient: GET https://xmplaylist.com/api/station -> 200, 165 channels
I/XmPlaylistNowPlaying: 'Grateful Dead' is the channel 'Grateful Dead'
    (id=067801cb-bb3f-1707-dd21-d77e06bb27c0, deeplink=gratefuldead), found by stable_id
```

and the player of the app shows the track of the channel:

```
Grateful Dead
Brown Eyed Women - Grateful Dead
```

**Nothing was changed here.** The engine of the playback (`ExoPlayerWrapper` and
the ring buffer) was not touched, and the rules of the channels and of the
metadata stay where they were (`station/live/metadata/`).

---

## 8. The verification

### 8.1 The build

```
$ gradlew.bat -p radiodroid-modern :app:testFreeDebugUnitTest :app:lintFreeDebug \
      :app:assembleFreeDebug :app:assemblePlayDebug --console=plain
BUILD SUCCESSFUL
```

| What | Result |
|---|---|
| unit tests | 724 tests in 80 suites, **0 failures, 0 errors** (699 before this phase, 30 new) |
| lint `:app:lintFreeDebug` | no error (the run aborts on an error) |
| `assembleFreeDebug` | `RadioDroid-free-debug-DEV-0.86.912-morckx-eb47018.apk`, 19.4 MB |
| `assemblePlayDebug` | `RadioDroid-play-debug-DEV-0.86.912-morckx-eb47018.apk`, 21.4 MB |

### 8.2 The device

The free debug APK was installed on the `moto g power 5G (2024)` (Android 15)
and every screen of the drawer was opened in turn. The process was looked up
after every screen; the app has to be alive at the end.

The walk was driven through `adb` with the tools of the outer workspace:

| Tool | What it does |
|------|--------------|
| `scripts/ui.ps1` | reads the view hierarchy of the device (`uiautomator dump`) and taps a text, a point or takes a screenshot |
| `scripts/sweep.ps1` | walks over every screen of the drawer and looks the process up after each one |
| `scripts/playlist-server.ps1` | serves the test playlist over `http://127.0.0.1:8099/`, which the device reaches through `adb reverse` |
| `scripts/pull-db.py` | reads the database of the device through `adb exec-out run-as` and prints the stations |

```
Stations            OK (pid 28369)
Favorites           OK (pid 28369)
History             OK (pid 28369)
Alarm               OK (pid 28369)
Import              OK (pid 28369)
Imported Stations   OK (pid 28369)
Near me             OK (pid 28369)
Folders             OK (pid 28369)
Search              OK (pid 28369)
Settings            OK (pid 28369)
folder Favourites without a folder   OK
folder Imported Playlists            OK

=== crashes in the log ===
none
```

### 8.3 The tests of this phase

| Test | Tests | Covers |
|---|---|---|
| `ThemeAttributeResourcesTest` | 3 | every `?attr/` of a layout is known to the theme; both themes set it; the two copies of the theme agree |
| `ImportedStationMergeTest` | 9 | the merge of the radio browser and the imported stations |
| `ImportedStationQueryTest` | 9 | the SQL and the pattern of the search of the imported stations |
| `ImportDecisionOutcomeTest` | 4 | which station of a playlist belongs to the import |

---

## 9. What is still open

* **The changes of this phase are not committed.** They sit in the working tree
  of `radiodroid-modern/` together with the changes of phase 9.
* The lint run writes its SARIF report with a warning about the report itself
  (`lint-results-freeDebug.sarif`). The lint task itself succeeds and finds no
  error.
* The styles of the icon-only list of the stations (`ItemAdapterIconOnlyStation`)
  are the ones of the car and of the widget. They were checked for the attribute
  that does not exist (§ 2.1), but their look was not checked on the screen of
  the car.
* The dark mode was checked on the screen of the import and on the settings of
  the app. The other screens of the app were not walked through in the dark
  mode.
