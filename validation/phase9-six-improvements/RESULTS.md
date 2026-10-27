# RESULTS — Phase 9: the six improvements of 2026-10-26

**Date:** 2026-10-26
**Branch:** `feature/metadata-pipeline-audit`
**Scope:** the six points of the report of the user, answered against the
RadioDroid fork (`radiodroid-modern/`).
**Reference:** `OpenRadioPlus-next` was read as a **reference only**. Nothing of
its playback engine and nothing of its song sources was ported. RadioDroid keeps
playing the stream of the station and nothing else, and it never substitutes a
song for a stream.

---

## 1. The report and what answered it

| # | The report | Where it is answered | State |
|---|------------|----------------------|-------|
| 1 | The favourites cannot be cleared, one cannot be removed, the list does not update at once | § 2 | done (a way to remove one and a way to clear all existed; both were broken in the details) |
| 2 | The playback of SiriusXM stops and does not come back | § 3 | done (the symptom); the engine is untouched |
| 3 | Automatic reconnection: backoff, maximum delay, bounded attempts, network restoration, lifecycle safety | § 3 | done |
| 4 | The imported stations cannot be browsed and do not appear in the search | § 4 | done (the search already found them; the browsing did not) |
| 5 | The import screen is hard to read in the dark mode | § 5 | done for the import screen; the other screens still have the defect |
| 6 | The live concert / track metadata of OpenRadio+ | § 6 | done (the rules of the artist channels and the rules of the concert date) |

---

## 2. The favourites

### What was found

* A way to remove one favourite existed (a swipe on the favourites screen) and a
  way to clear all of them existed (a toolbar action). Both were crude:
  * the clear-all rebuilt the whole screen (`recreate()`) to show the result,
  * there was no way back from either of them,
  * two crashes of the list were reachable: an empty list and a list with one
    item.
* **The real defect:** the copy of the favourites in the local database was never
  updated. `StationDao.markFavourite` and `StationDao.clearFavourite` had **no
  caller at all**. The search for the favourites
  (`StationFilter.setFavouritesOnly` → `favourite = 1`) and the list of the
  Android Auto read that copy, so a station that the user had removed was still
  found by the search and was still shown in the car.

### What was changed

* `FavouriteManager.FavouritesUndo` (new) keeps the removed stations; the toast
  of the clear-all action and the toast of a single removal offer "Undo".
* The rebuild of the screen is gone — the list is refreshed by the observer of
  the manager, so the change is visible at once.
* `FavouriteManager` writes the copy in the database after every change
  (`StationRepository.syncFavouriteFlags`, `StationDao.clearAllFavourites`,
  `StationDao.setFavourite`), on the thread of the database.
* **The imported stations are not touched.** The favourites live in the
  preferences; the imported stations live in the database and in the folders
  below "Imported Playlists" (`ImportSource.ROOT_FOLDER_NAME`). Clearing the
  favourites touches neither, and the new "Imported Stations" screen (§ 4)
  ignores a swipe, so an imported station cannot be deleted by accident.

### Tests

`FavouritesUndoTest` (10 tests) covers the undo of a single removal and of the
clear-all. The unchanged behaviour of the rest of the list is covered by the
tests that already existed.

---

## 3. The playback: why a SiriusXM stream stopped and did not come back

All three defects are in `players/exoplayer/ExoPlayerWrapper`.

### 3.1 The end of a live stream was not noticed

A live stream has no end. When the server of the station closes the
connection, Media3 reports `Player.STATE_ENDED`. The player handled only
`STATE_READY` and `STATE_BUFFERING`, so the radio went silent **while the
player still believed that it was playing**, and nothing else ever reported
it. This is the defect that made a stream "just stop".

**Fixed:** `LiveStreamState.isDead()` (new, plain Java) recognises the end of a
live stream and the player opens the stream again. `LiveStreamStateTest` (4
tests) covers the rule.

### 3.2 Two retry loops competed for the same budget

The load error policy of the player retried the failed load **in place**, every
`settings_retry_delay` milliseconds (100 ms by default), up to
`reconnectController.getMaxAttempts() + 1` times, and it spent the attempts of
the reconnect controller while doing so.

Two things are wrong with that:

* Media3 restarts the extractor of a **progressive** stream when it retries it,
  which throws the buffered audio away and leaves the playback silent. A stream
  that needed three seconds was given half a second and then died.
* The tight loop hammered the server of the station instead of waiting.

**Fixed:** the load error policy no longer decides a retry and no longer spends
an attempt. `InPlaceRetryPolicy` (new, plain Java) holds the rule: a progressive
stream is never retried in place, an HLS stream may ask for the next segment
again a few times (`MAX_IN_PLACE_LOAD_RETRIES = 2`), and every other failure
goes to the reconnect controller. `InPlaceRetryPolicyTest` (5 tests) covers it.

### 3.3 The error killed the recovery

`onPlayerErrorChanged` stopped the player and reported the error at once, so
the decision of the reconnect controller was never asked and the backoff of
1 s / 2 s / 4 s / 8 s / 16 s never ran.

**Fixed:** `onPlayerErrorChanged` now asks the reconnect controller. The error
is reported to the user **only** when the controller gives up, so the user gets
exactly one message per broken stream and not one per attempt.

### 3.4 The rest of the requirements

* **One decision, one place.** Every failure path — the player error, the end
  of the stream, the data source that gave up, the silence watchdog — asks the
  reconnect controller. The decision is made on the thread of the player.
* **No double attempt.** The same failure is usually reported twice (the data
  source gives up *and* the player reports the error). The second report finds a
  recovery that is already running and is ignored, so one failure costs one
  attempt.
* **Lifecycle safety.** A failure that arrives while the user stops or pauses
  the playback is ignored (`IGNORE` from the controller), and the pending
  reconnect is cancelled by `pause()` and `stop()`.
* **Exponential backoff, configurable maximum, bounded attempts.**
  `settings_retry_delay` is the base delay of the backoff (at least one second),
  `settings_retry_max_delay` is the longest wait (new setting, 30 s by default),
  and the number of the attempts is bounded (5).
* **Resume when the network is back.** Without a network the controller waits
  (`WAIT_FOR_NETWORK`) instead of looping; the stream is opened again when the
  connection is back, within the timeout of `settings_resume_within`.
* **A status for the user.** The toast "The stream was interrupted.
  Reconnecting…" appears once per recovery, not once per attempt.
* **No resource leak.** The player is not released on a recoverable error; it
  is reused for the reconnect. A new stream gets a new silence clock, so a
  stream that was silent before the reconnect is not reported as stalled right
  away.

### What was NOT ported

The continuous MPEG-TS recovery of the OpenRadio+ reference was not ported: it
needs a rewrite of the playback engine, which AGENTS.md rule 5 forbids. The
reference itself does not resume a progressive MPEG-TS stream byte by byte
either — it opens the stream again from the live head, which is what RadioDroid
now does.

---

## 4. The imported stations

### What was found

The imported stations are in the local database (column `imported`) and in the
folders below "Imported Playlists". **The global search already found them**:
the full text index is built from the whole table of the stations
(`StationFts.INSERT_ALL` has no filter on `imported`). This was checked with a
test against a real SQLite (`StationFtsSqlTest.anImportedStationIsFoundByTheGlobalSearch`).

What was missing was the way in: the user had to walk through the tree of the
folders.

### What was changed

* A new screen **"Imported Stations"** (`FragmentImported`, `fragment_imported.xml`)
  shows all the imported stations of all the playlists and of all the Xtream
  accounts in one flat list. It is in the navigation drawer, next to "Import".
* The tree of the car has the same list (`BrowserItemFactory.IMPORTED_STATIONS`,
  `RadioDroidBrowser.loadImportedStations`), so a user in the car reaches the
  imported stations too.
* `ImportedStationQuery` (new, plain Java) holds the filter and the order that
  the screen and the tree of the car share, so that both show the same list.
* `StationFilter` learned the flag `importedOnly`, and `StationQueryBuilder`
  turns it into `imported = 1`.
* The screen reads the database on a thread of its own, shows an empty state
  and refreshes itself when an import is done.

### Tests

`ImportedStationQueryTest` (5 tests), `StationQueryBuilderTest` (21 tests, the
imported filter and the "the search does not hide the imported stations" rule)
and `StationFtsSqlTest` (12 tests, the query against a real SQLite).

---

## 5. The import screen in the dark mode

### What was found

The app has **no `values-night`**: the dark mode is a second theme
(`MyMaterialTheme.Base.Dark`, parent `Theme.MaterialComponents`) that is chosen
at runtime. Two things in the import screen fought that theme:

* `@color/textColorSecondary` is a fixed `#777`. On the dark window
  (`@color/windowBackgroundDark`, `#2c2c2e`) it has a contrast of 3.1:1 — below
  the 4.5:1 that the WCAG asks for. It was used for the address of the stream
  and for the details of an imported station.
* The address of the stream was set to **11 sp**, which is below a size that can
  be read comfortably.

The AppCompat text appearances themselves were **not** the problem: with
AppCompat 1.8.0 `@style/TextAppearance.AppCompat.Body1` uses
`?android:textColorPrimary` and is therefore already theme-aware. The
investigated claim that it hardcodes `#DE000000` was checked against the
library and is wrong for this version.

### What was changed

* The import screen and the list of the imported stations use the attributes of
  the theme (`?attr/textAppearanceBody1`, `?attr/textAppearanceBody2`,
  `?attr/textAppearanceCaption`), and the secondary text uses
  `?android:attr/textColorSecondary`. The light theme looks the same as before:
  `?attr/textAppearanceBody1` resolves to `#DE000000` in the light theme.
* The address of the stream is 14 sp and keeps the middle of a long address
  visible (`ellipsize="middle"`).

### Still open

The **same** fixed `@color/textColorSecondary` is used by the screens of the
search, of the folders, of the stations near me and by the list of the stations.
Those were **not** changed here — they are outside the scope of this phase and
are listed in the "Next steps" of `PROJECT_STATUS.md`.

---

## 6. The metadata of the concert channels

### What was found

The reference reads the now playing of the channels of SiriusXM from the same
service that RadioDroid uses (**xmplaylist**) and has a table of the artist
channels, a rule that derives the act from the name of the station, and rules
for the date of a concert that RadioDroid did not have.

### What was changed

* The table of the artist channels grew from **5 to 23**. The new channels were
  taken from the live catalogue of xmplaylist — the same service that the five
  existing identifiers came from — and the five existing identifiers matched
  that catalogue byte for byte. **No identifier was invented.**
* A station name now yields an act when the act is known: "Pearl Jam Radio" →
  "Pearl Jam", "Phish Radio HD" → "Phish", "The Beatles Channel" → "The Beatles".
  A station whose name does not lead to a known act ("Classic Rock Radio")
  yields **no** artist — the app never invents one.
* The date of a concert understands more forms:
  * the name of the month ("Oct 22 2003", "22 Oct 2003"),
  * the day before the month when the day can be one ("22.10.03"),
  * a year with a place ("1990 Honolulu").
  The dates that cannot exist ("13.45.99", "Feb 30 2003") are still refused, and
  a lone year is still an artist — that is what keeps "The 1975" a band.
* `ConcertInfo.parse` and `ConcertInfo.datePrefixLength` now share **one**
  reader, so that the two cannot drift apart.

### Tests

`StationArtistIdentityTest` (15, new), `ConcertInfoTest` (27),
`ExplicitArtistTest` and `TrackMetadataNormalizerTest` (end-to-end).

### Deliberately not ported

The rules of the reference that split the text of the stream and that correct
the title a second time are not ported: RadioDroid owns that job in
`TrackMetadataNormalizer`, and a second split would be a second title.

---

## 7. The evidence

| Check | Command | Result |
|-------|---------|--------|
| Unit tests | `:app:testFreeDebugUnitTest` | **699 tests in 76 suites, 0 failures** |
| Lint | `:app:lintFreeDebug` | **BUILD SUCCESSFUL** (`lint { abortOnError true }`) |
| Free APK | `:app:assembleFreeDebug` | **BUILD SUCCESSFUL** — `RadioDroid-free-debug-DEV-0.86.912-morckx-eb47018.apk` |
| Play APK | `:app:assemblePlayDebug` | **BUILD SUCCESSFUL** — `RadioDroid-play-debug-DEV-0.86.912-morckx-eb47018.apk` |

The logs of the runs are in `build-logs/`. The stack traces that lint writes
while it computes the quick fixes of the `TypographyEllipsis` warning in
`res/values-pt-rBR/strings.xml` are a defect of lint itself, not an error of the
build: the build ends with `BUILD SUCCESSFUL`.

### What is NOT verified

**Nothing was run on a device or on an emulator.** There is no connected device
in this environment, and no instrumented (Espresso) test was executed. Every
statement in this file is backed by the code, the unit tests, lint and the build
— **not** by a device run.

In particular, the following have to be seen on a phone of the user:

* that a SiriusXM stream that breaks comes back on its own,
* that the favourites can be cleared and brought back with "Undo",
* that the imported stations are in the drawer and in the tree of the car,
* that the import screen can be read in the dark mode,
* that a concert channel shows its act and its date.
