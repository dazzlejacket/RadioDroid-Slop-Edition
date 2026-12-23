# PROJECT_STATUS.md — RadioDroid modernization

**Workspace:** `radiodroid-modern/` (separate Git repository)
**Base:** `morckx/RadioDroid` @ `8745ccb` (`origin`)
**Upstream remote:** `segler-alex/RadioDroid` @ `4325633a` (`upstream`)
**Lineage:** merge-base `4325633a` — 198 commits ahead of upstream, 0 behind.
**Licence:** GPL-3.0 (preserved, with upstream attribution).
**Status date:** 2026-12-23
**Branch of this phase:** `feature/phase6-scheduled-recording`
**Commits of the last phases:** `9474485` (phase 9) · `faface0` (phase 10) · `a8be189` (phase 11) · `2b5741f` (phase 12) · `891cfa47` (phase 13) · `ef990555` … `1d51077a` (phase 14) · `e19b2e5c` … `c9aa1eaa` (phase 15) · `e08e4239` (phase 20) · `5efe5c47` (phase 21) · `54fdae56` (phase 22) — nothing was pushed

This file mirrors the phase tracker of `validation/radiodroid-audit/ROADMAP.md`
§5. Every claim below is backed by an entry in
[`validation/modernization/RESULTS.md`](validation/modernization/RESULTS.md).

---

## Phase 0 — Base & reproducibility ✅

**Depends on:** — · **Risk**: Low · **Effort**: Small

| # | Item | State | Evidence |
|---|------|-------|----------|
| 0.1 | Separate workspace forked from morckx HEAD, `main` tracks `origin/master`, upstream kept as second remote | **Done** | `git remote -v`, merge-base `4325633a` |
| 0.2 | GPL-3.0 `LICENCE` + upstream attribution preserved | **Done** | `LICENCE`, `README.md` unchanged |
| 0.3 | `applicationId` preserved (`net.programmierecke.radiodroid2`); `versionCode` 101 > upstream 96 | **Done** | `aapt2 dump badging` on the built APK |
| 0.4 | Signing / upgrade compatibility documented **accurately** | **Done** | `docs/BUILD.md` § Signing — locally built APKs are signed with the local debug key, so they **cannot** upgrade a Play install |
| 0.5 | Toolchain pinned & documented (JDK 17, Gradle 9.7.1, AGP 9.4.0, SDK 37) | **Done** | `docs/BUILD.md`, `scripts/setup-local.ps1`, `scripts/build-local.ps1` |
| 0.6 | `:app:assembleFreeDebug` + `:app:assemblePlayDebug` reproduce | **Done** | `build-logs/phase0-baseline-build.log` — BUILD SUCCESSFUL, 1 m 29 s |
| 0.7 | Radio Browser mirror allowlist verified + availability checks on by default | **Done** | `RadioBrowserServerManager.java`, `preferences.xml` |
| 0.8 | Last.fm endpoint HTTP → HTTPS (+ artwork URL normalisation) | **Done** | `LfmMetadataSearcher.java` |
| 0.9 | `AlarmReceiver` → `android:exported="false"` (alarm delivery verified: explicit intent) | **Done** | `AndroidManifest.xml`, `RadioAlarmManager.java:193` |
| 0.10 | Duplicate `station.Country` removed from the Android Auto description | **Done** | `RadioDroidBrowser.java:157` |
| 0.11 | `AGENTS.md` + `PROJECT_STATUS.md` created | **Done** | this file |
| 0.12 | CI matrix on API 24/30/34/37 | **Not done** | *out of scope for this run — no CI runner is configured in this workspace; see "Known gaps"* |

**Milestone target:** a signed, installable `0.87.0` release with Play-eligible
`targetSdk 37`. The `targetSdk 37` part is met. A **Play-signed** release is
**not** produced — the Play upload key is not available in this environment.

---

## Phase 1 — Platform correctness ⏳ NOT STARTED

**Depends on:** Phase 0 · **Risk**: Medium-High · **Effort**: Medium

| # | Item | State | Evidence |
|---|------|-------|----------|
| 1.1 | Edge-to-edge / window insets corrected | **Done** | `EdgeToEdgeHelper`, `ActivityMain.applyEdgeToEdge()`, `layout_main.xml` (no more `fitsSystemWindows`) |
| 1.2 | `POST_NOTIFICATIONS` requested at runtime | **Done** | `NotificationPermissionHelper`, requested on the first playback |
| 1.3 | Modern audio focus (`AudioFocusRequest`) + foreground media service | **Done** | `PlayerService.acquireAudioFocus()`, `AudioFocusHelper` |
| 1.4 | Deprecated APIs repaired (`JobIntentService`, `onBackPressed`, `CONNECTIVITY_ACTION`, `requestPermissions`, `startActivityForResult`, sync `commit()`) | **Done** | `RESULTS.md` § Phase 1 |
| 1.5 | Playback, recording, alarms, timers, favourites, themes, shortcuts preserved | **Done** | no feature removed; `AsyncTask` left in place on purpose |
| 1.6 | Existing Media3 playback + ring buffer preserved | **Done** | `ExoPlayerWrapper` / `RingBufferDataSource` untouched |
| 1.7 | Regression tests added | **Done** | 25 unit tests, all green (was 5) |

**Milestone:** `0.88.0` — visually correct on API 35–37, no deprecated-API
warnings, no ANR on favourites write.

---

## Phase 2 — Metadata & notification quality ✅ (partially blocked, see 2.5)

**Depends on:** Phase 1 · **Risk**: Medium · **Effort**: Medium

| # | Item | State | Evidence |
|---|------|-------|----------|
| 2.1 | ICY, ID3 and HLS metadata parsed correctly | **Done** | `IcyMetadataParser`, `Id3MetadataParser`, `ExoPlayerWrapper.onMetadata` |
| 2.2 | Robust configurable artist/title splitting (no wrong guesses) | **Done** | `TrackTitleSplitter`, preference `settings_metadata_separators` |
| 2.3 | Notification main text `Track Title - Artist`, secondary text = station name | **Done** | `PlayerService.updateNotification(Playing)` |
| 2.4 | MediaSession `TITLE` and `ARTIST` separate (Pano Scrobbler) | **Done** | `MediaMetadataFactory`, `PlayerService` |
| 2.5 | Legacy MediaSession migrated to Media3 session/library service where practical | **Partially done** | The **data model** is migrated to Media3 (`MediaMetadata`, `MediaItem`). The **session class** could not be migrated — see the blocker in `RESULTS.md` § Phase 2.5 |
| 2.6 | Android Auto: Favourites, History, Genres, Top Stations, search where supported | **Done** | `RadioDroidBrowser`, `RadioDroidBrowserService.onSearch` |
| 2.7 | Bluetooth controls + background playback preserved | **Done** | `MediaButtonReceiver`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `START_STICKY` preserved |

**Milestone:** `0.89.0` — the lock screen, the car head unit and a Bluetooth
headset all show the same title/artist, correctly split.

**Milestone:** `0.89.0` — the lock screen, the car head unit and a Bluetooth
headset all show the same title/artist, correctly split.

---

## Stage tracker — the eight implementation stages

The eight stages of the implementation run are tracked here. The evidence for
every row is in [`validation/modernization/RESULTS.md`](validation/modernization/RESULTS.md).

| # | Stage | State | Evidence |
|---|-------|-------|----------|
| 1 | Port the xueshi86 features: WebDAV backup, lyrics, equalizer, settings backup, WorkManager, in-app updater | **Done** | `webdav/`, `lyrics/`, `backup/`, `updater/`, `ui/EqualizerActivity`, `service/WebDavBackupWorker`, `vendor/xueshi86-port/README.md` |
| 2 | Room station database + full text search, filters, sort, safe migration | **Done** | `database/station/StationEntity`, `StationDao`, `StationRepository`, `StationQueryBuilder`, `database/Migrations.java` (1→2) |
| 3 | Favourites folders, nested groups, no data loss | **Done** | `database/station/StationFolder`, `StationFolderDao`, `FolderManager`, `database/Migrations.java` (2→3) |
| 4 | Android Auto: folders, recent stations, genre pagination | **Done** | `service/RadioDroidBrowser.java` |
| 5 | Metadata + native Last.fm scrobbling with thresholds and de-duplication | **Done** (policy + API client + wiring) | `station/live/metadata/lastfm/LfmScrobblePolicy`, `LfmApiClient`, `LfmScrobbler` |
| 6 | Playback reliability + recording | **Done** | `players/exoplayer/ReconnectController`, `PlaybackStallDetector`, `recording/RecordingFileNaming`, `recording/RecordingProgress` |
| 7 | Discovery and polish: geo coordinates, home screen widget | **Done** | `utils/GeoUtils`, `station/FragmentNearMe`, `widget/StationWidgetProvider` |
| 8 | iOS readiness documentation | **Done** | `docs/ios-readiness.md` |

---

## Phase 3 — Wiring the features into the app ✅

**Branch:** `feature/next-phase-wiring` · **Depends on:** the eight stages · **Risk**: Medium

The stages above built the data layer and the helper classes. This phase
connected them to the app and added the features that were missing. The
evidence of every row is in
[`validation/modernization/RESULTS.md`](validation/modernization/RESULTS.md) § 6.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 3.1 | One authority for every retry (bounded backoff, no duplicate watchdog, user intent respected) | **Done** | `players/exoplayer/ReconnectController`, `PlaybackStallDetector`, `ExoPlayerWrapper` |
| 3.2 | A stream that goes silent is detected and recovered | **Done** | `PlaybackStallDetector`, `ExoPlayerWrapper.checkForStall()` |
| 3.3 | A manual reconnect (notification, AIDL, player) | **Done** | `IPlayerService.aidl`, `PlayerService.reconnect()`, `PlayerWrapper.reconnect()` |
| 3.4 | The scrobbling policy is used by the playback; Last.fm login, now playing, thresholds | **Done** | `lastfm/LfmScrobbler`, `LfmApiClient.getMobileSession/updateNowPlaying`, `LfmSettings` |
| 3.5 | Universal station import: M3U file, M3U address, Xtream Codes, with a preview the user picks from | **Done** | `importing/M3uImportParser`, `XtreamClient`, `FragmentImport` |
| 3.6 | **Imported stations play at all** (they are not known by the radio browser) | **Done** | `DataRadioStation.isImported()`, `PlayStationTask`, `GetRealLinkAndPlayTask`, `AlarmReceiver` |
| 3.7 | xmplaylist shows the track of the SiriusXM channels | **Done** | `station/live/metadata/xmplaylist/` |
| 3.8 | The playback fixes of the OpenStream reference (single PMT table, TS flags, HLS by the format in the address, read timeout) | **Done** | `ExoPlayerWrapper.createProgressiveExtractorsFactory()`, `Utils.urlIndicatesHlsStream()` |
| 3.9 | Favourites folders screen | **Done** | `station/FragmentFolders`, `FolderTreeBuilder` |
| 3.10 | Station search screen | **Done** | `station/FragmentSearch`, `SearchFilterController` |
| 3.11 | Stations near me screen | **Done** | `station/FragmentNearMe` |
| 3.12 | The widget shows the running station and can control the player | **Done** | `widget/StationWidgetProvider`, `widget/StationWidgetState` |
| 3.13 | The lyrics of the running track | **Done** | `lyrics/LyricsSheet` |
| 3.14 | The equalizer stays applied and is restored at the start of the app | **Done** | `utils/AppEqualizer` |
| 3.15 | The updater downloads and installs the package | **Done** | `updater/UpdateDownloader`, `updater/UpdateChecksum`, `app/src/free/AndroidManifest.xml` |
| 3.16 | The recording carries the artist and the track, shows the progress and refreshes the list | **Done** | `recording/RecordingsManager`, `recording/RecordingProgress` |
| 3.17 | The pre recording writes the bytes of the ring buffer into the file first | **Done** | `RingBufferDataSource.copyRecentBytes()`, `ExoPlayerWrapper.startRecording()` |

**Validation:** 293 unit tests (37 classes) green, lint **0 errors**, both
debug APKs (`RadioDroid-free-debug-*.apk`, `RadioDroid-play-debug-*.apk`)
assembled.

### What the stages changed in the database

The database went from version 1 to version 3. The destructive fallback was
removed, so an upgrade can never drop the track history of the user. A schema
change without a migration fails loudly instead.

| Version | What it added |
|---------|---------------|
| 1 | The table `track_history` (the state before this run) |
| 2 | The table `stations` and the full text index `station_fts` |
| 3 | The table `station_folders` |

The favourites of the user stay in the preferences of the app. The database
holds a searchable copy of them, so a change of the database can never lose a
favourite.

---

## Phase 3.1 — the SQLite full text crash (2026-10-24)

**Branch:** `feature/next-phase-wiring` · **Depends on:** Phase 3 · **Risk:** Low

The app could not start at all: `SQLiteException: virtual tables may not be
indexed` at `RadioDroidDatabase.java:71`. The full text index over the
stations is an FTS4 **virtual table**, and its creation ran
`CREATE INDEX ... ON station_fts (rowid)` — SQLite never allows an index over
a virtual table. The statement stood in the path of a fresh database *and* in
the path of the upgrade from version 1, so both were broken.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 3.1.1 | The invalid `CREATE INDEX` over the virtual table is gone; every statement of the full text index lives in one place | **Done** | `database/station/StationFts.java`, `database/Migrations.java` |
| 3.1.2 | Every `CREATE INDEX` and every `@Index` of the project was looked at — this one was the only invalid one, and no `@Index` sits on a full text entity | **Done** | [`validation/sqlite-fts-crash/RESULTS.md`](validation/sqlite-fts-crash/RESULTS.md) § 4 |
| 3.1.3 | The Room schema does not change: the full text index is not a Room entity, so the **version stays 3** and no migration was added | **Done** | `app/schemas/…/3.json` — the identity hash is unchanged |
| 3.1.4 | The destructive fallback stays off — no upgrade drops the track history of the user | **Done** | `database/RadioDroidDatabase.java` |
| 3.1.5 | A database that an interrupted start left behind is recovered without losing data: the index is created again when it is missing, and a file that holds no data of the user is removed | **Done** | `RadioDroidDatabase.onOpen()`, `database/DatabaseHealth.java` |
| 3.1.6 | The search itself was repaired: FTS4 has no `AND` operator, so a search with more than one word never found anything | **Done** | `database/station/StationQueryBuilder.java` |
| 3.1.7 | Regression tests against a real SQLite (unit tests, executed) and against the Room database of the app (device tests, **not executed** — no device in this environment) | **Done** | `app/src/test/…/StationFtsSqlTest.java`, `app/src/androidTest/…/StationFtsDatabaseTest.java` |
| 3.1.8 | `versionCode` 101 → **102**, so that the build installs over the old one | **Done** | `app/build.gradle` |

The full report — the reproduction against a real SQLite, the proof that the
rollback of the crash leaves the database in a state that the app recovers
from, and what is **not** verified on a device — is in
[`validation/sqlite-fts-crash/RESULTS.md`](validation/sqlite-fts-crash/RESULTS.md).

---

## Phase 3.2 — the fixes from the user feedback (2026-10-24)

**Branch:** `feature/next-phase-wiring` · **Depends on:** Phase 3.1 · **Risk:** Low

Five points of the feedback on the build of Phase 3.1 were fixed. Every point
was looked at in the code first, and the report with the cause of each of
them is in
[`validation/usability-fixes/RESULTS.md`](validation/usability-fixes/RESULTS.md).

| # | Item | State | Evidence |
|---|------|-------|----------|
| 3.2.1 | A station does not become a favourite of the user any more: the default of the setting was `true` while the code expected `false`, so every station that was played was starred. The setting has a new key, so the value of the older installations is not read either | **Done** | `res/xml/preferences.xml`, `players/PlayStationTask.java` |
| 3.2.2 | The notification shows "Song Title - Artist": FTS4 has no `AND` operator, so the words of the title were searched for like any other word, and only one separator was tried. The name of the station is not taken for the artist any more | **Done** | `station/live/TrackTitleSplitter.java`, `station/live/StreamLiveInfo.java`, `service/PlayerService.java` |
| 3.2.3 | The appearance follows the setting of the system: the theme has a third entry, "Follow the system", and it is the default | **Done** | `utils/AppTheme.java`, `Utils.java`, `RadioDroidApp.java` |
| 3.2.4 | The Last.fm API key stays optional and is explained: the account is **free**, the key belongs to the application, and the settings have an entry that opens the page of the registration | **Done** | `FragmentSettings.java`, `station/live/metadata/lastfm/LfmSettings.java` |
| 3.2.5 | The import of the stations (file, address, Xtream) is reachable: the drawer is hidden when the bottom navigation is used, so four destinations were lost. The check for SiriusXM moved from the settings into the import screen | **Done** | `ActivityMain.java`, `importing/FragmentImport.java`, `res/layout/fragment_import.xml` |
| 3.2.6 | `versionCode` 102 → **103** | **Done** | `app/build.gradle` |

The stations that the old behaviour added to the favourites are still in the
favourites of the user - they cannot be told apart from the ones the user
added himself.

---

## Phase 3.3 — the infinite recursion of the logger (2026-10-24)

**Branch:** `fix/applog-startup-recursion` · **Depends on:** Phase 3.2 · **Risk:** Low
**Priority:** P0 — the app could not start at all

The app died in `Application.onCreate()` with a `StackOverflowError` before
the first activity was created. Every start of the app was fatal, on every
device and every Android version.

The logger `logging/AppLog.java` is a drop-in for `android.util.Log`. Its
private method `log()` did **not** write the line into logcat — it called the
public methods of its own class again (`AppLog.java:283` → `AppLog.java:219`
→ `AppLog.java:251` → …). The first line of the app was enough to run the
stack out. `isLoggable()` (`AppLog.java:243`) and `getStackTraceString()`
(`AppLog.java:247`) called themselves in the same way.

The cause was a rewrite of the logger that turned the calls to
`android.util.Log` *inside* the logger into calls of the logger itself — the
leftover `import net.programmierecke.radiodroid2.logging.AppLog;` in the
file was the fingerprint of it.

`GoogleProviderHelper.use()` (`GoogleProviderHelper.java:8`) and
`RadioDroidApp.onCreate()` (`RadioDroidApp.java:97`) are **not** defective:
they write the first line of the app, and that was enough to kill it.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 3.3.1 | The logger has one way in and one way out: a line goes into `log()` and leaves it through the sink | **Done** | `logging/AppLog.java`, `logging/LogSink.java`, `logging/AndroidLogSink.java` |
| 3.3.2 | `isLoggable()` and `getStackTraceString()` do not call themselves any more | **Done** | `logging/AppLog.java`, `logging/LogStackTrace.java` |
| 3.3.3 | The in-app log (ring buffer + log file) is filled again — `capture()` was behind the cycle and was never reached | **Done** | `logging/AppLog.java` |
| 3.3.4 | A sink that logs while it logs cannot run the stack out any more; the line goes straight to logcat and the event is counted — the log is **not** silenced | **Done** | `logging/AppLog.java` (`dispatch()`, `AppLog.getReentrancyCount()`) |
| 3.3.5 | Regression tests for every level, every overload, the errors, a broken sink, a sink that logs while it logs and the start of the app | **Done** | `app/src/test/…/logging/AppLogRecursionTest.java`, `AppLogDispatchTest.java`, `AppLogInitTest.java`, `LogFileStoreTest.java` |
| 3.3.6 | The recursion is found **without** a device crash: the logger runs on a thread with a 256 KB stack, so a cycle fails the test in a moment | **Done** | `AppLogRecursionTest` — with the cycle put back, all 6 tests fail with `StackOverflowError` |
| 3.3.7 | `versionCode` 103 → **104**, so that the build installs over the broken one | **Done** | `app/build.gradle` |
| 3.3.8 | The start of the app on an **Android 17 device** | **Not done** | *no device and no emulator in this environment — the crash was reproduced and the fix was verified in a unit test, not on a phone* |

**Validation:** 390 unit tests (48 classes) green in the `free` flavour and
in the `play` flavour, lint **0 errors**, both debug APKs assembled. The full
report — the cause with the exact lines, the fix, the proof that the tests
catch the cycle and what is **not** verified on a device — is in
[`validation/applog-recursion/RESULTS.md`](validation/applog-recursion/RESULTS.md).

---

## Phase 3.4 — the import, the navigation and the metadata of the SiriusXM channels (2026-10-25)

Branch `feature/import-navigation-metadata`, based on `fix/applog-startup-recursion`.
The root causes, the evidence and the decisions are written down in
[`validation/import-navigation-metadata/ROOT_CAUSE.md`](validation/import-navigation-metadata/ROOT_CAUSE.md).

### The five defects and what was done

| # | Defect | Root cause | Where it is fixed |
|---|---|---|---|
| 1 | The drawer button disappears | `FragmentSettings` cleared `DISPLAY_HOME_AS_UP`, which empties the navigation slot of the toolbar, and nothing ever put it back | `ActivityMain.showDrawerButton()`, `FragmentSettings.refreshToolbar()` |
| 2 | "0 stations were imported" | the counter counted the new entries of the favorites list, not the stations that were written to the database | `importing/ImportSummary`, `importing/StationImporter`, `importing/ImportDecision` |
| 3 | No track of the SiriusXM channels | the stable identifier of the channel was thrown away, the mapping was by name only, the requests were not logged, and a late answer could overwrite the track of another station | `station/live/metadata/xmplaylist/XmPlaylistChannelResolver`, `XmPlaylistClient`, `XmPlaylistNowPlaying` |
| 4 | Malformed title and artist | the text of the station was split in two places, and the scrobbler and the history got the split artist and the raw title | `station/live/metadata/TrackMetadataNormalizer`, `NormalizedTrackMetadata` |
| 5 | The concert of the artist in the field of the artist | nothing knew that a station of an artist announces its concert in the field of the artist | `station/live/metadata/ConcertInfo`, `StationArtistIdentity` |

### What is new

* **The navigation** keeps its drawer button on every screen. Import, Near me, Folders and
  Search are in the drawer only, so the button may not go away. The bottom navigation
  colours that were left in `menu_bottom_navigation.xml` as a debug leftover are gone.
* **The import** reports `parsed`, `selected`, `added`, `updated`, `existing`, `skipped` and
  `failed` separately, writes the stations into the database with an update instead of a
  replace (the folder, the order and the play history survive a repeated import), does not
  mark imported stations as favorites, and puts them into an **Imported Playlists** area with
  one folder per source. The database is at **version 4** (`Migrations.MIGRATION_3_4`).
* **The SiriusXM lookup** finds the channel by the stable identifier, then by the number of
  the channel, and only as a last resort by the name. The identifier that was found is kept
  on the station. A channel that the service does not know is not asked for again, a service
  error leads to a backoff, and an answer that belongs to a station the user has left is
  thrown away.
* **The metadata** is made once by `TrackMetadataNormalizer` and is then given to the
  notification, to the media session, to the screens, to the scrobbler and to the history.
  The raw text and the rule that was used are kept next to the values. The media session gets
  the title, the artist and the album in their own fields, and the display title and the
  display subtitle for the lock screen and the car.
* **The log** is redacted on the way to the file: the user name and the password of a URL,
  the path of a stream address and every key and token are hidden. `Diagnostics.summary()`
  writes one line per operation with sorted keys.

### The state of the stations of the artist

The identity of every station of an artist was read from the xmplaylist service on the
25th of October 2026, so that the mapping does not rest on the name alone. The identifiers
are in the table in `ROOT_CAUSE.md` § 5.

### What was not done

* The identifier of the channel that was found at runtime is now written into the database at
  once, and only when the channel was found without a guess — see Phase 14.3.
* The instrumented tests were not executed — there is no device in this environment. The
  new case in `MigrationTest` (version 3 to 4) compiles but has not run.

---

## Phase 3.5 — the Android Auto experience (2026-10-25)

Branch `feature/android-auto-optimization`. The defects, the evidence and the
decisions are written down in
[`validation/android-auto-optimization/RESULTS.md`](validation/android-auto-optimization/RESULTS.md).

### The defects that were found in the tree of the car

| # | Defect | Root cause | Where it is fixed |
|---|---|---|---|
| 1 | A tap on a station of an older list does nothing | the map of the stations was cleared for every list, so only the list that was built last was known | `service/AutoStationRegistry.java`, `service/AutoStationResolver.java` |
| 2 | Every station had the same identifier | one prefix was used for every list, so a favourite and a station of a genre could not be told apart | `service/AutoBrowseIds.java` |
| 3 | The car waits up to two seconds for the icons | the result was only sent after all the icons were loaded | `service/RadioDroidBrowser.java` |
| 4 | The car fails on the long lists | the bitmap of every station was sent through the binder, which cannot hold fifty icons | `service/BrowserItemFactory.java` |
| 5 | The favorites are read on the thread of the car | `onLoadChildren()` read the whole list of the user itself | `service/RadioDroidBrowser.java` |
| 6 | More than fifty stations of a genre cannot be seen | the page number was in the identifier, but no node led to the next page | `service/RadioDroidBrowser.java` |
| 7 | The genre list is empty for seconds | `json/tags` is a download of megabytes that was waited for | `service/RadioDroidBrowser.java` |
| 8 | The search does not know the stations of the user | only the radio browser was asked | `service/RadioDroidBrowser.java` |
| 9 | The voice search cannot play a station that was never saved, and can crash | only the stations of the user were known, the closest name was always taken, and the station could be `null` | `service/MediaSessionCallback.java`, `station/StationNameMatcher.java` |
| 10 | Three roots of the tree have the star icon, two have the same name | the icons and the names were copied | `service/RadioDroidBrowser.java` |
| 11 | The tree of the car is never built when the app is in the background | `startService()` was called without a guard | `service/RadioDroidBrowserService.java` |

### What is new

* **The tree is fast.** Every list is built on a background thread and the
  result is sent as soon as the list is there. The items carry the address of
  the icon and not the icon itself, so the car shows the list at once and the
  transaction stays small.
* **A tap in the car always works.** The stations of every list stay known,
  and a station that the registry does not know is looked for in the local
  database and in the radio browser.
* **A long list can be walked through.** A full list ends with a node that
  leads to the next page.
* **The search knows the stations of the user as well**, and the voice
  search plays the station that was meant: the exact name of the user first,
  then the radio browser, then a close name of the user.
* **The genres come in two steps** — the genres of the stations of the user
  right away, the genres of the radio browser afterwards.

### What was not done

* The media session was not migrated to Media3 — the blocker of phase 2.5 is
  unchanged.
* The identifiers of the older versions of the app are still understood, so
  that a list that the car built before the update still plays.
* **Nothing was verified on a device.** There is no device and no emulator in
  this environment — neither the tree of the car, nor the voice search, nor
  the icons were checked on a car head unit.

---

## Phase 3.6 — the categories of an import, the SiriusXM lookup and the crash of the folders (2026-10-25)

Branch `feature/import-navigation-metadata`. The root causes, the evidence and
the decisions are written down in
[`validation/import-categories-xmplaylist/RESULTS.md`](validation/import-categories-xmplaylist/RESULTS.md).

### The defects that were found

| # | Defect | Root cause | Where it is fixed |
|---|---|---|---|
| 1 | The categories of a playlist are thrown away | the importer wrote the group into the database and put every station into the folder of the source | `importing/ImportCategories.java`, `importing/StationImporter.java` |
| 2 | The top categories of the radio browser cannot be imported | there was no source of the import for them | `importing/RadioBrowserCategories.java`, `importing/FragmentImport.java` |
| 3 | The track of a SiriusXM channel never shows | the setting was off by default and lived only in the screen of the import | `station/live/metadata/xmplaylist/XmPlaylistSettings.java` |
| 4 | A channel whose name does not carry the name of the service is not found | the gate of the lookup only let the brands through | `station/live/metadata/xmplaylist/XmPlaylistNowPlaying.java` |
| 5 | The app does not say where the name of the song came from | there was no sign of the source of the metadata | `FragmentPlayerFull.java` |
| 6 | Opening a folder takes the app down | `DataRadioStation.TagsAll` had no initial value and the row of a station is drawn with it | `station/DataRadioStation.java`, `station/ItemAdapterStation.java` |
| 7 | The favourites are lost after a restart | a favourite without the field of the genres was read with `getString`, which throws | `station/DataRadioStation.java` |
| 8 | The favourites that are in no folder never show at the top level | the query compared the folder with a value that can be nothing | `database/station/FolderManager.java` |

### What is new

* **An import has categories.** The `group-title` of an M3U entry and the
  `category_name` of an Xtream stream become folders of the import, under
  the folder of the source. The order of the stations is counted for every
  folder on its own.
* **The top categories of the radio browser can be imported.** The screen of
  the import has a new button *Top categories*, which reads the stations with
  the most votes, the stations that changed lately, the stations that are
  heard the most and the stations that are heard right now, and puts them
  into a folder of their own.
* **The lookup of the SiriusXM track is on by default** and its gate lets a
  station that came in with a playlist through, so that a channel like
  *The Pulse* is found. The now playing screen names the source of the name
  of the song: *Song info · xmplaylist*.

### What was not done

* **Nothing was verified on a device.** There is no device and no emulator in
  this environment — the crash of the folders was found in the code and
  fixed there, but it was not reproduced on a device.
* The categories of a playlist are one level deep; a group that is a path
  (`Radio | Sirius XM`) becomes one folder with that name.
* The buffer of the player is still not measured (the idea of the report of
  the other app).

---

## Phase 8 — The metadata of the radio streams (device-verified) ✅

**Date:** 2026-10-25 · **Device:** `moto g power 5G (2024)`, Android 15 (SDK 35) ·
**`versionCode`:** 106 → **108** · **`versionName`:** `0.86.910-morckx` → `0.86.912-morckx`
**Full report:** [`validation/metadata-pipeline-audit/RESULTS.md`](validation/metadata-pipeline-audit/RESULTS.md)

| # | Item | State | Evidence |
|---|------|-------|----------|
| 8.1 | All four sources of a name of a song traced end to end (ICY, ID3, xmplaylist, station name) | **Done** | `validation/metadata-pipeline-audit/RESULTS.md` § 1 |
| 8.2 | The field of the artist of the xmplaylist service is read into its shapes (artist / concert / album / handle) — it is **not** always an artist | **Done** | `ExplicitArtist.java`, `ExplicitArtistTest` (12 tests) |
| 8.3 | The concert of the artist is found in the field of the artist **and** in the title | **Done** | rules `concert_info`, `concert_title`, `concert_date_prefix` |
| 8.4 | The album that the service names is used instead of the name of the station | **Done** | rule `explicit_album`, `resolvedAlbum` in `NormalizedTrackMetadata` |
| 8.5 | A channel of an artist no longer shows an **empty** name of the artist | **Done** | rule `station_artist`; on the device: `title=Morning Dew artist=Grateful Dead` (was `artist=null`) |
| 8.6 | The app says how fresh a name is: `VERIFIED` / `RECENT` / `STALE` / `UNKNOWN` | **Done** | `TrackFreshness.java`, three strings, `FragmentPlayerFull.metadataSourceText()` |
| 8.7 | A stable identity of a track: the same song told again is not a new song, but a song played a second time is | **Done** | `TrackEventTracker.java`, `TrackEventTrackerTest` (10 tests) |
| 8.8 | The tags of an HLS stream are told apart from the title of an ICY stream | **Done** | `MetadataSource.STREAM_ID3` is used now |
| 8.9 | The log says the raw text, the normalised values, the rule, the freshness and the state of the mapping | **Done** | `PlayerService.logMetadataDecision()`; line `DIAG what=metadata …` on the device |
| 8.10 | The endpoints of the xmplaylist service read **live**, not taken on faith; the five channel identifiers of the app compared with the live list | **Done** | `RESULTS.md` § 4 — all five identifiers are right; the free tier covers the endpoints that the app uses |
| 8.11 | The whole path proven on the device: channel resolved, 165 channels and 24 tracks fetched, the name shown, the log written | **Done** | `RESULTS.md` § 5, `validation/device-ux-audit/RESULTS.md` |
| 8.12 | The unit tests of the app are green | **Done** | **626 tests, 0 failures, 0 errors** — `validation/metadata-pipeline-audit/TEST-RESULTS.md` |
| 8.13 | The screens of the app looked at on the device; the defects that were found are written down | **Done** | `validation/device-ux-audit/RESULTS.md` + 12 screenshots |
| 8.14 | What the other apps do, and what RadioDroid should do about it | **Done** | [`docs/ux-research-and-proposal.md`](docs/ux-research-and-proposal.md) — 12 proposals, every link checked |

**Still open in this phase** (they are in the reports, they are not fixed):

* The name of the station is drawn **under the status bar** of the full player
  (`validation/device-ux-audit/RESULTS.md` § 2.1).
* The tabs of the player are cut off on the right edge (§ 2.2).
* The label that says where the name of the song came from stands on the tab
  "Info" and not next to the name of the song (§ 2.3).
* A text of the stream that is not a song (a public service announcement, a
  donation, a show) is written into the history of the songs like a song
  (§ 2.7).

The first two points and the third point of that list were repaired in
**Phase 11** (the full player). The last one is still open.

---

## Phase 9 — The six improvements (device-verified) ✅

**Date:** 2026-10-26 · **Branch:** `feature/metadata-pipeline-audit` · **Commit:** `9474485`
**Full report:** [`validation/phase9-six-improvements/RESULTS.md`](validation/phase9-six-improvements/RESULTS.md)

| # | Item | State | Evidence |
|---|------|-------|----------|
| 9.1 | The favourites can be removed one by one and all at once, and both can be taken back | **Done** | `FavouritesUndo.java`, `FavouritesUndoTest.java` |
| 9.2 | The copy of the favourites in the database is written again after every change, so the search and the list of the car see the same stations | **Done** | `StationRepository.syncFavouriteFlags`, `StationDao.clearAllFavourites`, `StationDao.setFavourite` |
| 9.3 | The imported stations get a screen of their own, next to "Import" in the drawer | **Done** | `FragmentImported.java`, `fragment_imported.xml` |
| 9.4 | The imported stations are found by the global search | **Done** | `StationFtsSqlTest.anImportedStationIsFoundByTheGlobalSearch` |
| 9.5 | A broken stream is opened again by itself, with a backoff that grows | **Done** | `ReconnectController`, `InPlaceRetryPolicy`, `LiveStreamState` |
| 9.6 | A failure without a network waits for the network instead of burning an attempt | **Done** | `ReconnectController.Decision.WAIT_FOR_NETWORK` |
| 9.7 | The import screen is readable in the dark mode | **Done** | `validation/phase9-six-improvements/RESULTS.md` § 5 |
| 9.8 | The date and the place of a concert are kept, the artist of a channel is resolved | **Done** | `ConcertInfo.java`, `StationArtistIdentity.java` |
| 9.9 | The unit tests of the tree of this phase alone are green | **Done** | **699 tests, 0 failures** |

---

## Phase 10 — The repairs of the device report ✅

**Date:** 2026-10-27 · **Commit:** `faface0`
**Full report:** [`validation/phase10-device-report-repairs/RESULTS.md`](validation/phase10-device-report-repairs/RESULTS.md)

| # | Item | State | Evidence |
|---|------|-------|----------|
| 10.1 | Tapping a folder crashed the app — the theme did not know an attribute of the app | **Done** | `folderSelectionBackgroundColor`, `RESULTS.md` § 2 |
| 10.2 | The imported stations do not appear in the global search — the search asked the radio browser only | **Done** | `StationRepository.searchImported`, `ImportedStationMerge.java` |
| 10.3 | The screen of the imported stations was empty — it never read the database | **Done** | `StationDao.markImported`, `StationRepository.markImported` |
| 10.4 | The settings of the SiriusXM channels were hard to find | **Done** | `pref_category_siriusxm` in `preferences.xml` |
| 10.5 | The import screen and the settings were hard to read in the dark mode | **Done** | `colorPrimaryOnDark`, `PreferenceThemeOverlay.Dark` |
| 10.6 | The unit tests of the tree of this phase alone are green | **Done** | **721 tests, 0 failures** |

---

## Phase 11 — The final reliability verification and the cleanup ✅

**Date:** 2026-10-27 · **Device:** `moto g power 5G (2024)`, Android 15 (SDK 35) ·
**Commit:** `a8be189`
**Full report:** [`validation/phase11-final-verification/RESULTS.md`](validation/phase11-final-verification/RESULTS.md)

| # | Item | State | Evidence |
|---|------|-------|----------|
| 11.1 | The end of the data of a live stream is a failure — before, the radio was silent for ever with no error and no recovery | **Done** | `LiveStreamEnd.java`, `RingBufferDataSource.recordReaderError`, `RESULTS.md` § 1 |
| 11.2 | The stream is not given up when the attempts are used up: it is tried again later, with a delay that grows | **Done** | `Decision.RETRY_PERIODIC`, `RetryPolicy.delayForPeriodicAttempt` |
| 11.3 | The server of the station is not hammered — the delay starts at a minute and grows to a quarter of an hour | **Done** | 8 requests in 285 s on the device, `RESULTS.md` § 2.2 |
| 11.4 | A player that waits for data for more than a minute is rescued | **Done** | `ExoPlayerWrapper.checkForStuckBuffering` |
| 11.5 | The network was interrupted — the app waits for the network and continues by itself | **Done** | `RESULTS.md` § 2.3 |
| 11.6 | A manual pause stops the recovery — the server was not asked again | **Done** | `RESULTS.md` § 2.4 |
| 11.7 | The full player: the station is not under the status bar, both tab sets are completely visible | **Done** | `RESULTS.md` § 3, `screens-dark/player_full.png` |
| 11.8 | The dark mode of the lists, of the search, of the folders, of the near-me list, of the import and of the settings is readable | **Done** | `RESULTS.md` § 4, the nine pictures in `screens-dark/` |
| 11.9 | The favourites: clearing with a confirmation and an undo, the imported stations survive, the favourites are still there after a restart | **Done** | `RESULTS.md` § 5 |
| 11.10 | The metadata of the SiriusXM channels: the track is found, the concert date and the venue are kept, nothing is made up | **Done** | `RESULTS.md` § 6 |
| 11.11 | The playback goes on while the screen is off | **Done** | 64 s of audio while the device was dozing, `screen-off-playback.log` |
| 11.12 | The unit tests, the lint and both packages are green on the tree of this phase | **Done** | **721 tests, 0 failures**, `build-logs/phase11-final-build.log` |
| 11.13 | **Android Auto** | **UNVERIFIED** | There is no car head unit and no Android Auto emulator on the machine; the tree of the car was not walked on a device (`RESULTS.md` § 9) |
| 11.14 | The app bar ends up under the status bar when the list is scrolled | **reported, not repaired** | The defect is older than this phase and is not the layout of the full player (`RESULTS.md` § 4.5) |

---

## Phase 12 — The fixes of the report of the user (2026-10-27) ✅

**Date:** 2026-10-27 · **Device:** `moto g power 5G (2024)`, Android 15 (SDK 35) ·
**Commit:** `2b5741f`
**Full report:** [`validation/phase12-report-fixes/RESULTS.md`](validation/phase12-report-fixes/RESULTS.md)

The report had two points: the mini player was completely white on some
stations, and the setting of the channels was named after a brand.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 12.1 | **The white mini player.** The loader of the logo cut the picture into a square (`CenterCrop`, which came in with the change from Picasso to Glide), so a wide logo lost its sides and a white logo became a white square on the white mini player of the light theme. The logo is loaded with `CenterInside` now, the view of a logo has a height of its own, and the logo of the mini player stands on a tile of the theme | **Done** | `ImageLoader.loadStationIconOfflineFirst`, `list_item_station.xml`, `layout_player_small.xml`, `drawable/player_icon_background.xml` |
| 12.2 | The name of the brand is not in the app any more: the group of the settings is gone, the switch stands in the group **Other** and it is called **xmplaylist** | **Done** | `preferences.xml`, `strings.xml`, `FragmentSettings.java`, `RESULTS.md` § 2 |
| 12.3 | The key of the preference (`xmplaylist_enabled`) did not change, so the choice of the user survives the update | **Done** | the switch was still on after the update on the device, `RESULTS.md` § 2.2 |
| 12.4 | The format of a playlist still reads the attributes `x-siriusxm-id` and `x-siriusxm-channel`, and the example of a playlist is left as it is written in the world — that is the format of the data, not the name of the app | **Done** | `M3uImportParser.java` |
| 12.5 | The logos are whole: the loader keeps the whole picture, and the three lists (the stations, the near-me list and the list of the import) show it with `fitCenter`. Checked on the device with the list of the history, in the light and in the dark theme | **Done** | `screens/01-list-logos-light.png`, `screens/06-list-logos-dark.png` |
| 12.6 | The unit tests of the tree of this phase alone are green | **Done** | **746 tests in 84 suites, 0 failures**, lint **0 errors**, `build-logs/phase12-final-build.log` |
| 12.7 | **The mini player of the device of the user** | **UNVERIFIED** | The stations of the report are not on the device of the check (`moto g power 5G`). The cause was found in the code and the fix was checked with the logos of the test list. The stations of the report should be looked at once (`RESULTS.md` § 4) |
| 12.8 | **The mini player is covered by the bar of the navigation of the app** | **reported, not repaired** | The defect is older than this phase — the picture of phase 11 (`screens-dark/player_small.png`) shows the same. The sheet of the player has to end above the bar of the navigation of the app; that is a phase of its own (`RESULTS.md` § 4) |

---

## Phase 13 — The mini player and the XM playback (2026-10-27) ✅

**Date:** 2026-10-27 · **Device:** `moto g power 5G (2024)`, Android 15 (SDK 35)
**Full report:** [`validation/phase13-miniplayer-xmplayback/RESULTS.md`](validation/phase13-miniplayer-xmplayback/RESULTS.md) ·
[`PHASE13_UI_VERIFICATION.md`](validation/phase13-miniplayer-xmplayback/PHASE13_UI_VERIFICATION.md) ·
[`PHASE13_PLAYBACK_INVESTIGATION.md`](validation/phase13-miniplayer-xmplayback/PHASE13_PLAYBACK_INVESTIGATION.md)

Two reports: the mini player was drawn over by the bar of the navigation and
showed a white gap, and the XM streams stuttered.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 13.1 | **The cause of the white gap and of the covered mini player.** The padding of the status bar was computed from the position of the view of the mini player. The view lives inside the bottom sheet, and the sheet is moved by the behaviour of the sheet, so the position says nothing about the state of the player. At the moment the insets arrived the sheet was not placed yet, the view reported the position 0, and the collapsed row kept 117 px of padding inside a 140 px row. The content was pushed out of the row and only 23 px of the logo were drawn | **Done** | `ui-before.xml`, the pixel analysis of the screenshot, `FragmentPlayerFull.applySystemBarInsets` |
| 13.2 | **The fix.** The padding is decided from the role of the mini player (`HEADER` when the sheet is open, `PLAYER` when it is closed) and not from its position. The decision is a plain class, `utils/PlayerSheetInsets`, so that it can be checked in a unit test | **Done** | `PlayerSheetInsets.java`, `FragmentPlayerSmall.java`, 5 tests |
| 13.3 | **The mini player on every screen, in the light and in the dark theme.** The row is 56 dp, stands directly on the bar of the navigation and shows the logo of the station in full | **Done** | `phase13-ui-check.py`, `screenshots/miniplayer-*.png`, `miniplayer-geometry.json` |
| 13.4 | **The cause of the stutter of the XM streams.** A XM feed delivers its audio in bursts and pauses for up to 20 s in between. The read timeout of the socket of a stream was 15 s, so every pause of the feed tore the connection down, threw the buffered audio away and started the extractor again | **Done** | `before-xm-hits1-exoplayer.log`: `SocketTimeoutException` 15.0 s after the last read, two reconnects |
| 13.5 | **The fix of the stutter.** The read timeout and the threshold of the stall detector are 30 s, so that a pause of the feed is waited out. The buffer of the player is 30 s … 60 s, so that the reserve of the player bridges a pause. All the numbers are in one place, `players/exoplayer/StreamDeliveryPolicy` | **Done** | `after-xm-hits1-exoplayer.log`, `after-xm-hits1-diag.log` |
| 13.6 | **The numbers of a playback.** The player writes one line into the log every minute: the time to the first audio, the time that was audible, the buffers and how long they lasted, the failures by kind, the reconnects, the time from a failure to the audio that plays again, the silences and the bytes. The numbers are counted in a plain class, `players/exoplayer/PlaybackMetrics` | **Done** | `DIAG what=playback_metrics …`, 9 tests |
| 13.7 | **The unit tests of the tree of this phase alone are green** | **Done** | see `RESULTS.md` § 3 |
| 13.8 | **OpenRadio+ was not run on the device.** The comparison is a comparison of the sources plus the measurements OpenRadio+ itself published | **UNVERIFIED** | `PHASE13_PLAYBACK_INVESTIGATION.md` § 6 |
| 13.9 | **The buffer of the player is a fixed value.** OpenRadio+ sizes its buffer from the gap it measures on the feed that is playing. That adaptive part is not in RadioDroid yet | **open** | `PHASE13_PLAYBACK_INVESTIGATION.md` § 6 |

---

## Phase 14 — The synchronisation with the upstreams (2026-10-27) ✅

**Date:** 2026-10-27 · **Branch:** `feature/metadata-pipeline-audit`
**Full report:** [`validation/upstream-sync/RESULTS.md`](validation/upstream-sync/RESULTS.md) ·
[`FEATURE_AUDIT.md`](validation/upstream-sync/FEATURE_AUDIT.md) ·
the report of the workspace in `../validation/upstream-sync/UPSTREAM_SYNC_REPORT.md`

The three upstreams were read on the day: `segler-alex/RadioDroid`,
`morckx/RadioDroid` and `xueshi86/RadioDroid`. The first two have not moved,
and the third gave three defects of ours that it has already fixed.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 14.1 | **The length byte of the metadata of an icy stream was read as a signed number.** `IcyDataSource` computed `buffer[offset] * 16 + 1` from a `byte`, so a length byte of `0x80` became −128 and the number of bytes to skip became negative. The offset in the buffer then moved backwards and the source handed over bytes from before the start of the buffer. `RingBufferDataSource` and `StreamProxy` already read that byte the right way — `IcyDataSource` was the only place that did not | **Done** | `players/exoplayer/IcyMetadataBlock.java`, `IcyDataSource.java`, 7 tests |
| 14.2 | **The name of a recording file was limited by characters and not by bytes.** 120 characters of a Chinese or Japanese name are 360 bytes, which the file system refuses, so the recording was lost. The same cut could also cut a character that is written with two characters in half | **Done** | `recording/RecordingFileNaming.java`, 13 tests |
| 14.3 | **The identity of the channel of a station was never kept.** The stable number of the channel was only written into the object of the station in memory, so it was lost when the app closed and the strongest rule of the resolver was dead in practice. It is now written into the database — but only when the channel was found **without a guess**, because a guess cannot be taken back | **Done** | `station/live/metadata/xmplaylist/ChannelIdentity.java`, `StationDao.java`, `StationRepository.java`, `PlayerService.java`, 24 tests |
| 14.4 | **The seam for a second service.** The question "is this track from a service outside of the stream?" was answered with the name of the one service. `MetadataSource.isExternalService()` answers it without naming the service. The order of the values of the enum did not change, because the enum is written into the saved state by its place in the list | **Done** | `station/live/metadata/MetadataSource.java`, `MetadataSourceTest.java` |
| 14.5 | **The identifiers of the two services are the same values.** The `guid` of a channel of StellarTunerLog is the same UUID as the `id` of a channel of xmplaylist — 165 of 165 — and the 23 channels of `StationArtistIdentity` are in both catalogues with no drift in the number. A second service therefore needs no new field at the station and no migration | **Done** | the report of the workspace, § 4.3 |
| 14.6 | **StellarTunerLog was not wired in.** Its API needs a key, its terms forbid the keyless use, and the free tier is for personal use. The interfaces and the terms were verified against the live service, and nothing was implemented | **done in phase 15** | the report of the workspace, § 6 — the object of the phase was withdrawn by the owner of the project, because the app is free and non-commercial and stays free |
| 14.7 | **Nothing was verified on a device.** The changes were checked by the unit tests and by the build only | **UNVERIFIED** | `validation/upstream-sync/RESULTS.md` § 8 |

The build of the phase, run again on the committed state:

```
suites=91  tests=799  failures=0  errors=0    (768 before the phase)
lint: 0 errors
APK free and APK play 0.86.912-morckx-3df29828
```

---

## Phase 15 — The StellarTunerLog integration (2026-10-27) ✅

**Date:** 2026-10-27 · **Branch:** `feature/metadata-pipeline-audit`
**Full report:** [`validation/stellartuner-integration/RESULTS.md`](validation/stellartuner-integration/RESULTS.md) ·
the report of the workspace in `../validation/stellartuner-integration/RESULTS.md`

StellarTunerLog is a second service that can name the track that plays on a
channel. It is **optional** and it is **free**: the user brings the key, the
app asks the service only when the key is there, and the default order of the
services is still xmplaylist, so nothing changes for the user who does
nothing.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 15.1 | **The rule of the order of the services is plain Java.** `MetadataProviderChoice.choose()` decides, and `PlayerService.showBestTrack()` is the only place that calls it. The service that the user put first wins; the other one is the way out | **Done** | `station/live/metadata/MetadataProviderChoice.java`, `MetadataProviderTest`, `MetadataProviderChoiceTest`, 11 tests |
| 15.2 | **The talk to the service.** The key of the user is sent in the header `X-API-Key`, only to the address of the service. The key never stands in the log | **Done** | `stellartuner/StellarTunerClient.java`, `StellarTunerKeyTest` |
| 15.3 | **The identity of a channel is the one that is already there.** The `guid` of StellarTunerLog is the same UUID as the `id` of xmplaylist (165 of 165 measured). No new field, no new rule of the import, no migration. The number of the channel is only a way out, and only when it belongs to one channel | **Done** | `stellartuner/StellarTunerChannelMap.java`, 10 tests |
| 15.4 | **The rules of the lookup.** The list of the channels is fetched once and kept in the cache of the app for 12 h. The tracks are fetched at most every 30 s — the time that the service itself asks for. A failure doubles the wait up to 5 min, a refused key waits 15 min and tells the user once, too many calls wait 5 min | **Done** | `stellartuner/StellarTunerNowPlaying.java`, 15 tests |
| 15.5 | **The key belongs to the user.** No key of the app is shipped. The key lives in the preferences of the app, is never shown in the list of the settings and never leaves the device | **Done** | `stellartuner/StellarTunerSettings.java`, `FragmentSettings.java` |
| 15.6 | **Both flavours.** Every new class stands in `app/src/main/`, and the `free` and the `play` flavour differ only in the Cast and the Google helpers. So the integration is in both, and there is no work that is done twice | **Done** | `app/src/main/`, the two APKs of § 15.8 |
| 15.7 | **The terms of the service were read, and the app stays inside them.** No scraping, no keyless use, no resale, no redistribution of the database. The remaining question of the "personal use" is written down with the address that the terms give for it | **Done** | the report of the workspace, `../validation/stellartuner-integration/RESULTS.md` |
| 15.8 | **The build of the phase, run again on the committed state** | **Done** | see below |
| 15.9 | **Nothing was verified on a device, and the service was never called with a key.** No account was created, by design: the key belongs to the user. The reader of the answers is covered by the tests, the talk to the service is not | **UNVERIFIED** | `validation/stellartuner-integration/RESULTS.md` § 10 |

The build of the phase, run again on the committed state:

```
suites=98  tests=850  failures=0  errors=0    (799 before the phase)
lint: 0 errors
APK free and APK play 0.86.912-morckx-c9aa1eaa
```

---

## Known gaps / not verified

These are **not** claimed as done anywhere in this repository.

* **No device or emulator verification for Phase 3.4 either.** The five defects of
  Phase 3.4 were reproduced from the log and the screenshots of the user of the 24th of
  October 2026 and were fixed with the unit tests and by reading the code. Nothing was run
  on a device: the drawer button, the counts of the import, the track of the SiriusXM
  channels and the new metadata have to be checked on the phone of the user.
* **The screen of the full player is no longer broken.** The name of the
  station was drawn under the status bar and the tabs of the player were cut
  off on the right edge. Both were repaired in **Phase 11** and checked on the
  device (`validation/phase11-final-verification/RESULTS.md` § 3).
* **Android Auto was not checked on a device.** There is no car head unit and
  no Android Auto emulator on the machine, so the tree of the car was not
  walked on a device in Phase 11
  (`validation/phase11-final-verification/RESULTS.md` § 9). The tree of the
  car is built by the same code as the screen of the imported stations
  (`BrowserItemFactory`, `RadioDroidBrowser`), and the Android Auto track of
  the workspace (`validation/android-auto-optimization/`) is a separate
  research track.
* **The app bar of the list ended up under the status bar when the list was
  scrolled.** The title was then drawn over the clock and the button of the
  drawer could not be tapped. The defect was older than Phase 11 — the code that
  applies the insets (`utils/EdgeToEdgeHelper.java`) was not touched by the
  phases 9, 10 or 11. It was reported and deliberately not repaired, because
  it is not the layout of the full player
  (`validation/phase11-final-verification/RESULTS.md` § 4.5). **It was repaired
  by Phase 22** (the flags `scroll|enterAlways` are gone) **and verified on a
  device in Phase 23**: `app_bar_layout` stands at `[0,0][1080,257]` before,
  during and after the list is scrolled.
* **The mini player of the app was covered by the bar of the navigation of the
  app.** Only the upper part of the mini player could be seen in the portrait
  mode. The defect was older than Phase 12 — the picture of Phase 11
  (`validation/phase11-final-verification/screens-dark/player_small.png`) shows
  the same — and it was reported, not repaired, because the sheet of the player
  has to end above the bar of the navigation of the app and that is a change of
  the layout of the app
  (`validation/phase12-report-fixes/RESULTS.md` § 4). **It was repaired by
  Phase 22 and verified on a device in Phase 23**: the row of the player ends
  at 2200 and the navigation bar starts at 2200.
* **The stations of the report of the user (the "akl" stations) were not on the
  device of the check.** The cause of the white mini player was found in the
  code — the crop of the logo that came in with the change from Picasso to
  Glide — and the repair was checked on the device with the logos of the test
  list. The stations of the report themselves were **not** seen on a device, so
  that point stays **UNVERIFIED**
  (`validation/phase12-report-fixes/RESULTS.md` § 4).
* **The device run of Phase 8 covered one channel of the SiriusXM service.** The
  channel of the Grateful Dead was played, the channel was found by the identifier
  of the playlist, the list of the channels and the list of the tracks were read
  from the device, and the name of the song was shown. The newest entry of that
  channel was six hours old, so the guard against old names was the thing that
  decided the result, and the path that shows a *fresh* name of the service was
  **not** seen on a device. It is covered by the unit tests, not by a device run.
* **The rules for a text of the stream that is not a song were not written.** A
  public service announcement or a donation of a channel of an artist still goes
  into the history of the songs like a song.
* **No device or emulator verification.** No instrumented (Espresso) test was
  executed; there is no connected device in this environment. All instrumented
  tests under `app/src/androidTest/` remain unexecuted. Everything in Phase 3
  is backed by the build, the unit tests and lint — **not** by a device run.
  This includes the crash of the logger of Phase 3.3: it was reproduced and
  fixed in a unit test, the start of the app on an Android 17 phone is
  **still to be checked**.
* **The MediaSession class was not migrated to Media3's `MediaSession`.** The
  session *data model* was migrated (Media3 `MediaMetadata` / `MediaItem`), but
  Media3's session classes require a Media3 `Player`, and RadioDroid's player
  abstraction has three different back-ends. Converting it would be a rewrite
  of the playback engine, which the task forbids. The exact reasoning is in
  [`validation/modernization/RESULTS.md`](validation/modernization/RESULTS.md)
  § Phase 2.5.
* **No CI runner.** The API 24/30/34/37 matrix from ROADMAP §5 Phase 0 is not
  wired up here.
* **No Play-signed release build.** The Play upload key is not available.
  Locally built APKs use the machine debug key.
* **No upstream push / no pull request.** The task explicitly forbids it.
* **xueshi86 features are not ported.** Deliberately deferred; the branch
  layout `vendor/xueshi86-port/` is reserved for them.
* **The playback engine was not rewritten.** `ExoPlayerWrapper` and the ring
  buffer keep their existing structure. The continuous TS recovery of the
  OpenStream reference was not ported.
* **AsyncTask was not removed.** ~15 call sites remain; replacing them is a
  large refactor with no user visible benefit and a real regression risk. The
  new code in this workspace does not use it.
* **The Last.fm scrobbling needs an API key of the user** — RadioDroid ships
  no key of its own. The **xmplaylist** lookup is off by default. The
  **StellarTunerLog** lookup is off by default and needs a key of the user.
  The **pre recording** needs the rewind to be switched on.
* **The "personal use" of the terms of StellarTunerLog is not defined by the
  service.** RadioDroid is free and non-commercial, it is not paid and it does
  not resell anything, but a service that is widely distributed is not
  clearly a "personal" use. § 4 and § 9 of the terms give an address for the
  question of a licence (`api@stellarlog.com`); nothing was asked there, so
  the question is open. The reading of the terms is in
  [`validation/stellartuner-integration/RESULTS.md`](validation/stellartuner-integration/RESULTS.md)
  of the outer repository.

---

## Next steps

1. ~~**Repair the app bar of the list**~~ — **done in Phase 22 and verified on
   a device in Phase 23**: `app_bar_layout` stands at `[0,0][1080,257]` while
   the list is scrolled
   ([`validation/phase11-final-verification/RESULTS.md`](validation/phase11-final-verification/RESULTS.md)
   § 4.5).
2. **Look at the mini player of the stations of the report of the user** on
   the phone of the user — those stations were not on the device of the check,
   so that point is still **UNVERIFIED**
   ([`validation/phase12-report-fixes/RESULTS.md`](validation/phase12-report-fixes/RESULTS.md)
   § 4). The layout of the mini player itself is repaired and checked on the
   device since Phase 13.
3. **Size the buffer of the player from the measured gap of the feed.** The
   read timeout and the stall threshold are 30 s now and the buffer is
   30 s … 60 s, all derived from the measured pause of the XM feed
   ([`validation/phase13-miniplayer-xmplayback/PHASE13_PLAYBACK_INVESTIGATION.md`](validation/phase13-miniplayer-xmplayback/PHASE13_PLAYBACK_INVESTIGATION.md)).
   OpenRadio+ measures the longest silence of the feed that is playing and
   sizes its buffer after it (`BufferPreset.AUTO`). That adaptive part is the
   open point of the playback.
4. **Check Android Auto on a device.** There is no car head unit on the
   machine, so the tree of the car was not walked on a device in Phase 11
   ([`validation/phase11-final-verification/RESULTS.md`](validation/phase11-final-verification/RESULTS.md)
   § 9).
5. **Put the source of the name next to the name of the song** and give it a
   composed label for the screen reader — proposals 1, 2, 3 and 4 of
   [`docs/ux-research-and-proposal.md`](docs/ux-research-and-proposal.md).
6. **Write the rules for a text of the stream that is not a song** (a public
   service announcement, a donation, the name of a show), so that they do not
   go into the history of the songs and into the scrobbler.
7. Install the build of Phase 3.4 on the Android 17 device and check that the
   drawer button is on every screen, that the import reports the counts of the stations,
   that a SiriusXM channel shows its track and that the title and the artist of a song
   are right. Then check that the app opens and that the log is written (see
   [`validation/applog-recursion/RESULTS.md`](validation/applog-recursion/RESULTS.md)
   § 7).
8. Run the instrumented test suite on an emulator (API 24 / 30 / 34 / 37).
9. Wire up CI with the same matrix and `lint { abortOnError true }`.
10. Produce a release build signed with the upstream Play upload key so that
    existing installations can upgrade in place.
11. Phase 4 — the continuous recovery of a broken MPEG-TS stream (the part of
    the OpenStream reference that needs a rewrite of the playback).
12. Phase 5 — the Android Auto tree for the imported stations and the folders.

## Phase 16 — Corrective forensic audit (2026-10-27, functional repairs verified)

Product commits: `00cac0f5` (Xtream/identity/search/HLS/diagnostics) and `9ed2d0cd`
(network-restoration thread repair). No push or pull request; frozen outer app untouched.

The real account authenticates, enumerates 13,600 channels, imports the three target
stations and plays them from normal global search. Private results appear first;
same-name distinct sources stay distinct. Real reimport across separate filters and
final-APK restart preserve identities and zero deleted flags. All 185 original
station UUIDs and original Favorite/History UUIDs remain; all 113 track-history rows
are exactly unchanged. Current deliberate totals: 188 imports, 10 Favorites, 19 History.

Light/dark screen captures verify the mini-player above navigation. Fresh xmplaylist
metadata was observed. Offline imported search passes. A controlled interruption
found a Media3 wrong-thread crash; the repair passes a repeated 45-second interruption
in the same process with automatic reconnect and sustained sampled media progress.
Recovery remains slow (first recovered metric within 35.555 seconds of restoration).

894 JVM tests / 105 suites and 17 selected non-clearing Android contracts pass;
lint has no Error/Fatal issues, with existing warnings. Both debug APKs are built;
the free 9ed2d0cd APK is installed in place. Original theme/rotation restored.

Playback is not declared stutter-free: three long RadioDroid samples exposed buffering,
HTTP errors and Pearl Jam timestamp discontinuities. The exact Pearl Jam URL in the
installed reference also showed HTTP 509 and timestamp errors, then left live mode
for ClosedRadio fallback at 394.454 seconds; post-fallback output is excluded.
Hardware/API-matrix/release checks not run remain explicitly UNVERIFIED.

Workspace reports: `validation/forensic-audit/` (outer repository).
Product logs, sanitized metrics and screenshots: `radiodroid-modern/validation/forensic-audit/`
from the workspace root. See REGRESSION_RESULTS.md for the PASS/FAIL/UNVERIFIED matrix.


## Phase 17 — Automatic metadata discovery, Phase 1 (2026-10-31)

Implemented in the product with exact stream identity, bounded public status/API discovery,
versioned source registry, cancellation, cache/backoff, timestamp/content validation,
embedded-tag priority and publication deduplication. The exact measured Melodía endpoint
was explicitly authorized by the owner. A device-found `type=master.m3u8` format-detection
bug now selects the existing HLS player, with a plain-Java regression test.

935 JVM tests / 112 suites pass; lint has no Error/Fatal issues (900 warnings); both debug
APKs build. Three selected non-clearing Android contracts pass. Final Melodía device sample:
automatic recent tags and 50,014 ms rendered audio progress, zero errors/reconnects/underruns.
All 188 saved station identity/source/favorite/import tuples retain the same fingerprint.
Two validation history entries were added (Prince/XM); no new-discovery song was scrobbled
or added to history. Playback was paused after verification.

**Partial acceptance:** recent discovery records remain audio-timing-unverified and do not
populate MediaSession song fields, Last.fm or listening history. Variable audio-delay
calibration, undated SHOUTcast publication, verified Infomaniak mappings, broad coverage,
and real Android Auto/Pano checks remain open. No universal or synchronized detection claim.

Report: [implementation](METADATA_DISCOVERY_IMPLEMENTATION.md).
Evidence: [phase results](validation/auto-metadata/RESULTS.md).
No push/PR; frozen outer product baseline unchanged.


## Phase 18 — Generic metadata coverage and audio corroboration (2026-10-31)

Generic AzuraCast/Icecast/SHOUTcast routes now discover sources without new station registry entries. Exact advertised mounts/SIDs are mandatory; unproven proxy-port aliases need three distinct audio transitions. External records can use the existing VERIFIED publication path only when they agree with this player's rendered native song tags. Learned source delays are diagnostic and never predict songs.

Measured on Android 15 with an empty registry: Viqui Radio, ViPS Radio, MansionNET Radio and Arabesk FM supplied matching external fields to real Android controller callbacks, plus one unbranded Caster AutoDJ mount. All nine sampled endpoints rendered audio with zero player errors. Ibero stayed blank; Sillylaird's divergent proxy candidate was withheld. LFM/One FM native ICY worked, but no safe Infomaniak API ID mapping was found. No new external Infomaniak coverage claim.

950 JVM tests / 115 suites pass; lint zero errors (900 warnings); Free/Play debug APKs build. Nine-stream instrumentation and three final non-clearing Android contracts pass. Final installed APK digest matches delivered binary. All 188 saved station tuples, 115 history rows, table counts and credential fingerprint remain unchanged. No live scrobbles, push or PR.

Limits: component integration uses a separate real Android test session; full PlayerService UI selection, Pano app/head unit and long-duration delay calibration remain unverified. Melodía manifests expose no standard programme-date-time clock; its external feed remains timing-unverified.

Report: [coverage expansion](METADATA_COVERAGE_EXPANSION.md). Evidence: [results](validation/metadata-coverage/RESULTS.md).


## Phase 19 — The proof of the timing of an outside service (2026-10-31 / 2026-11-01)

An outside service may name the song that plays now without the stream carrying a tag. The proof of that is now **anchored on the announcement of the stream**: the stream announces a song at a place in the audio, the outside service names the same song, and the two have to have agreed at two different song changes of the station. No native tag is needed at the moment of the question. A second proof lines the exact start time of a platform up with the measured delay of the station. A third proof is the agreement with the tags of the stream. The name of the proof is written into the log of the player (`proof=native_tag|announcement|delay|none`). Unproven outside records stay `RECENT`, are never marked verified and never reach the MediaSession, the notification, the scrobbler or the history (`NormalizedTrackMetadata.mayPublishSongTags()`).

Measured on Vintage Obscura Radio (Icecast 2.4.4, the stream announces its songs, the platform names them): the change of the name in the stream and the change of the name in the platform are **the same event**, seen within +0.626 / −0.446 / −1.344 / −1.540 s. The same for Street Sounds Radio (+0.269 / −1.380 / +0.743 s). On the device (Android 15, the free debug build) the outside name reached the notification (`Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984)` / `Hammers Rule`) and the MediaSession of the system (`metadata: size=8`). The confirmation run with the final binary caught the **announcement proof as the proof that published a song** (21:41:40, `proof=announcement source=discovery`, while the tag of the stream was already gone), the counter of the corroborations rose to 5 over five song changes and six different songs of the platform reached the MediaSession.

Two defects were found **only** on the device and are fixed: the escaped quotes of a name (`It\'s`) made two shapes of the same song into two songs, and the counter of the corroborations only looked at the moment the platform changed its name, so an agreement was lost when the platform named the song a moment before the stream announced it.

A third defect was found in the **database of the device**: the unique index of the number of the station had lost the row of the test station, so SQLite refused every change of that number and the app wrote the station of its memory back over every change of the database. The index was rebuilt from the table (`REINDEX`), the address of the station and the preferences were changed together while the app was stopped, and `PRAGMA integrity_check` says `ok` again. The script that does it is `scripts/set-station-everywhere.py` of the workspace.

980 JVM tests / 119 suites pass; lint zero errors (900 warnings); Free/Play debug APKs build. Melodía: the feed gives the exact epoch of every song on the wall clock, but the streams carry nothing at all and the clock of the provider in the address of the segments (`elp`) is 18 688 s away from UTC, so the station stays **recent / timing unverified**; the lag could not be measured (the offline detector found 1 of 6 song changes). Infomaniak: the number in `/api/radio/<n>/metadata` is the station id **inside the account of the owner** — the service's own support pages say so — there is no public directory and the radio streams of Infomaniak are not in the Radio Browser catalogue, so **no Infomaniak coverage is claimed**.

Limits: the delay proof was measured on the host (the platform of AzuraCast is 2.4 … 3.6 s away from the change in the stream, which is inside the tolerance of 3 s) but was **not** published on the device: the demo station of AzuraCast was down (HTTP 521) for the length of the attempt, and a station whose stream carries **no** name at all needs the tap on the decoded audio, which was not made. No live scrobble, no Panoscrobbler run, no Android Auto head unit, no push or PR. All 188 saved stations and the 115 history rows are back at their original values.

Report: [the proof of the timing](METADATA_TIMING_PROOF.md). Evidence: [results](validation/timing-proof/RESULTS.md).

## Phase 20 — Generalized metadata discovery for every station (2026-11-01)

The search for the place that names the songs is now **one ladder that runs for every station**, and no station is written into the code: the tags of the stream, the place that was proven for this stream before, the few places the app ships with, the platform of the stream (Icecast, SHOUTcast, AzuraCast, Infomaniak, the shipped registries), the **site of the station** (found from the homepage the station record already carries), a service outside of the station, and the place the user gave. The walk of the site of a station is bounded (ten documents), stays on the site, never follows a link whose relation says it has nothing to do with the songs, and only reads a place of another host when it names a file of data. The place that was proven is kept on the device in a file of preferences (not in the database, so that no migration of the stations is needed).

The **proof of the identity** of every place is modelled explicitly (MetadataIdentityProof). A service outside of the station may never say that a song plays now: it is a hint in the app ("Possible: ... • from a third party; it may be another channel of the station") and it never reaches the notification, the MediaSession, Android Auto or the scrobbler. This rule was needed for Ibero 90.9, whose third-party list follows the /autodj mount and not the /live mount (measured: the list of the third party and the metadata_updated of the platform name the same song at the same second, and neither of them ever names a song of the station's own list). The notification now shows the same song as the MediaSession, so that a name that was looked up and not heard in the audio cannot appear outside of the app.

Three things were added to the app for the stations whose site keeps the songs in a **table** (SomaFM): a reader of tables that is strict about the head of the table and about the moment of a row, a reader of a time that is only a time of the day (20:46:38 (Now)), and a reader of a list of words in several languages. The chain of the certificate of a site is now closed where the server does not send it whole (Ibero 90.9 sends the certificate of the site and the root, but not the certificate of the office that signed it): the client of the search asks for the missing certificate at the place that the certificate of the server names, and the way still has to end in a certificate of the store of the platform. **Only the client of the search** uses this trust; the client of the stream, the client of the scrobbler and the client of the service of the channels keep the trust of the platform alone.

Measured against the real internet with 18 stations: the list of Ibero 90.9 is found automatically (https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist, proof station-self) — but the list of the station is published **in bursts**, with a hole of about an hour in it, so its head is 20–30 min old at one moment and 11 seconds old at the next; the app shows what it found as *plausible* and never as verified; the table of SomaFM is found and read (https://somafm.com/groovesalad/songhistory.html), but the page that the cache of the network served was two hours old; Melodía Stereo and Viqui Radio are found through their platform (proof platform-mount), and the list of Melodía Stereo stands still for minutes at a time, so one run found nothing there and the next found a song of 2.4 minutes; Ibero 90.9.1 falls to the third party, which is only a hint. Of the 13 streams that could be read, **11 carry no usable song tag at all**, and **five of the eighteen** stations reached a place that names songs.

The reader of a time without a zone was made stricter after the measurement: a reading that lies far in the future of the observation (the list of Ibero 90.9 read in a zone one hour behind Greenwich) used to win over the reading in the past, and the song got an age of **minus ten minutes**. A song cannot have started after the moment in which it was seen, so a reading that lies far in the future is now kept only when no reading lies in the past. The age of a song is never negative, and the list of Ibero 90.9 is read in the time of Greenwich, which is the only reading that makes the whole list go from the newest song to the oldest one.

The three classes of the timing are unchanged, and the promise of no false scrobble is unchanged: only a song that the audio of the player confirms (VERIFIED) reaches the MediaSession, the notification, Android Auto and the scrobbler. The alignment of a completely tagless stream with a list of songs is **not** solved and is documented in the report of the phase; the path of the playback was not touched.

Limits: nothing was installed on a phone (no device and no emulator in this workspace), so the MediaSession, Android Auto and the scrobbler are argued from the code, not observed; the store of certificates of Android was not compared with the store of the JVM of the measurement machine; the Infomaniak platform needs the number of a station **inside the account of the owner**, so no Infomaniak coverage is claimed. No push, no pull request, and the frozen baseline of the outer repository is untouched.

Report: [the search that runs for every station](METADATA_GENERALIZED_DISCOVERY.md). Evidence: [results](validation/generalized-discovery/RESULTS.md).

## Phase 21 — Smart station adding and modern importing (2026-11-01)

Adding **one** station and adding a **list** of stations are two different things now, and both of them are easy. The drawer has a new entry, **Add station**: the user writes the address of a stream or the address of the page of a station, optionally a name, and presses one button. Another app can share an address with RadioDroid (the share of a text is understood and the first address of it is taken out; the address of the web is understood as well) and the address lands in the field of that screen. The tree **Imported Playlists → Source → Category → Station** is untouched, and the identity of a station (`ImportDecision`), the decision about a station and the writing of a station (`StationImporter`) are untouched: this phase did not add a second way of writing a station. A station that the user adds is a **favourite** with an identifier made out of its address (`radiodroid-added:`), with `imported = false` — it never appears under *Imported Playlists* and is never marked as deleted.

The **search for a stream** follows the stages of Freqcast with a bound on every stage: the address itself (HEAD first, then a GET of at most 64 bytes, the kind of the content as the gate, the first bytes looked at as well), the radio browser (only a station whose home page has the same host as the address of the user), the page of the station, the scripts of the page, the known public interfaces of the radio servers (AzuraCast, Icecast, SHOUTcast — read and parsed, never played, because a panel names the streams and does not serve them), and the players of other sites (the places that carry a video or an advertisement are never used). Every candidate is asked again before it is shown, and **more than one candidate is a question to the user** — the app never picks one on its own. No JavaScript is run in a headless browser, no host of the private network is asked on the app's own (the address of the user is always asked, but an address that the app found by itself is only asked when it is a place of the internet or the same door — the same host and the same port — that the user opened; a chain of redirects is at most five hops long and may not leave that door), and nothing of the account of the user leaves the device.

The **import** finds the format of a playlist by its **content** (PLS, OPML and JSON are read properly; the name of the file is only a tie-breaker), and the radio browser fills the **gaps** of a playlist in the background — country, language, genres, codec and logo — while the playlist wins where it knows something. The stations that are in the list twice are not written twice. The preview can be looked through by a text and by a category, can be picked in parts, shows the progress, can be stopped, and says **why** a station could not be imported (the reason never holds the name of the user, a password or an address with a name in it). A reimport keeps the favourite mark, the folder, the order, the history and the words that the playlist does not bring.

Two defects of the app were found and fixed while the phase was measured. The first is the **"DELETED" mark on every favourite of the radio browser**: the question to the radio browser was sent with a body in JSON, and the radio browser does not read such a body — it answered `[]` with the status 200, and an empty list is not "these stations are gone" but "the question was not read". Measured live with 25 real identifiers: the JSON body answered `[]`, the form body answered with 25 rows. The app now writes the parameters as a form body, asks in batches of 100 identifiers, and treats a failed or empty answer as "unknown" and never as "deleted" — the merge keeps its contract ("no answer means not known") and is still covered by `SavedStationRefreshTest`. The same body was used for the search, where a search for `BBC` with a limit of 3 answered with a thousand unfiltered rows; the filters work again now. The second defect is the **name that the app tells the servers of the internet**: some servers of streams keep a list of the names of the clients they do not serve, and the older name of the app is on that list — the server of SomaFM closed the connection of every question of the app, so that a station of the internet could not be added at all. The app now sends the name it has (`RadioDroid`, the name in the resources, in the README and in the name of its package); the name of the *package* stays `net.programmierecke.radiodroid2`, so that the installations of the users are updated in place. The player was never affected: it speaks with the client of the media framework.

A **second reading of the whole change** found a third defect of the same kind: the name of a station was written into the question of the radio browser **twice** (`name=classic%2Bfm`), so that the name of a station of more than one word was never found — the stage of the directory of the search and the filling of the gaps of an import had nothing to work with. Measured live: written twice the question answers with 0 rows, written once with 3. The review found and fixed twelve more things, among them the mark at the beginning of a file that made a playlist unreadable, a field of a JSON list that holds nothing that became the word "null" in the name of a station, a line of an M3U that is not an address that became a station, the address of a station that went to the radio browser even when it named a host of the network of the user or carried the name of an account, and the fact that a station that the user adds by hand and a station of a playlist that plays the same stream were **two** stations in the app — they are one station now.

The phase was built and checked: **1233 unit tests, 0 failures, 3 skipped**, lint with **0 errors**, both debug packages built (free and play). On a real phone (moto g power 5G, Android 15) the app was installed over the app that was already there, so that the data of the user stayed untouched: a stream that is written down was added as a favourite, the stream of a page of a station was found, a page with two streams asked the user which one was meant, a shared address reached the new screen, the playlists of every format were read and written, the same playlist a second time left the stations alone, and an account of 2000 channels was read and written without a freeze. The walk through the screens has 19 steps and ended with **0 steps failed**: a station of a playlist that the user adds by hand stays **one** row of the database (`1 | 1 | 1` — one row, a favourite, imported) and is in the list of the favourites once, after a restart the device held 2279 stations, 27 favourites and 2264 imported, and **0 stations were marked as deleted**.

Limits: **Android Auto** was not checked on a car head unit (the tree of the car reads the same folders from the same database, and the numbers of the folders are part of the check); the **JavaScript of a page** is still not run, so a page that names its stream only in a script that has to be run is not read — this is the open part of the phase, and the part that can do harm; the account of a **real Xtream server** was not used, the check used a server of the checks that speaks the same protocol with 2000 channels; the certificates of the store of Android and the scrobbler were not touched by this phase. No push and no pull request.

Report: [the adding of a station and the import](STATION_IMPORT_MODERNIZATION.md). Evidence: [results](validation/station-import-modernization/RESULTS.md).


## Phase 22 — The modernization of the interface (2026-11-01)

The bar at the top of the app **slid under the clock of the system**, and the row of the mini player was **always on the screen**, also when there was nothing to play. Both were measured on a phone and not read from the XML: the bar was **117 pixels** high — less than a status bar and a toolbar together — and the title of the screen stood between y 0 and y 54, in the same place as the clock. The bar carried the flags `scroll|enterAlways` and its only child was marked `pin`; a bar whose child is pinned can never fold itself away, so the only thing it could do was to slide up — and the space for the status bar is the padding of the bar, which slid away with it. The flags are gone, the bar stands where it is and the content of the screen scrolls under it: **`app_bar_layout` is now `[0,0][1080,257]`** on every screen.

The row of the mini player is shown **when there is something to show**. The decision is taken in one place, `utils/MiniPlayerLayout.java`, and it is plain Java, so it can be checked in a unit test: without a station the row is hidden and the sheet and the content of the screen take **no room** at all; a stream that was stopped keeps its station, so that the user can start it again from the row. The sheet and the room that the content leaves use **the same number**, so the three cannot disagree. The row grows with the font of the system and the sheet follows it: at a font of 200 percent the row grew from 140 to **165 pixels** and the two lines of the row stand inside it — before this phase the lower line was cut off by the edge of the screen. The picture of the station is **44 dp** and the buttons are **48 dp** (they were 36 dp, smaller than a finger can hit), and the row is one thing for the screen reader: `102.7 KIIS FM. Open the player.`

The list of the stations was rebuilt: the picture of the station is **56 dp**, the button that opens the actions of the station is **48 dp**, a **long press** opens those actions, and the name of the station is stronger than the line that describes it. Two defects of the compact density are fixed: it set the width of the picture but not its height, so the logo of the station was stretched, and it was applied only when the pictures were loaded, so a row without a picture was never compact. The full player gives the **song** and the **artist** a line of their own and shows the state of the stream — playing, buffering, paused — because a screen that is silent looks broken.

The settings had **thirteen** groups and have **seven** now: Playback, Metadata, Imports & Stations, Recording & Rewind, Android Auto, Appearance and Advanced. **No key of a setting changed** — the value of a setting is stored under its key, so a new or a renamed key would reset the setting of the user. The 74 keys were compared before and after the change, and the key `last_fm_api_key`, which stood **twice** in the old file (in the group of Last.fm and in the group *Other*, where the second one silently won), stands now once. The favourites and the history had no state for an empty list, so an empty list looked like a broken screen; the three states of a list are one layout and one class now.

The engine of the playback was **not** touched, the tree of the imported stations is untouched, the database was not migrated, and the name of the package stays `net.programmierecke.radiodroid2`, so that the installations of the users are updated in place.

The phase was built and checked: **1244 unit tests in 147 classes, 0 failures, 3 skipped**, lint with **0 errors**, both debug packages built (free and play). On a real phone (moto g power 5G, Android 15) the app was installed over the app that was already there, so that the data of the user stayed untouched. The walk through the screens has 33 checks in the light theme and 39 in the dark one, and both ended with **0 checks failed**: the bar stands below the clock on every screen, the row of the player is above the navigation bar and is never cut off, the button of the row follows the playback, the station keeps playing while the user walks through the imported stations, the favourites, the folders and the search, and the seven sections of the settings are there. The database held 2287 stations, 30 favourites and 2270 imported stations, **0 stations were marked as deleted**, and the tree *Imported Playlists → Source → Category* is intact.

Limits: **Android Auto** was not checked on a car head unit (the tree of the car reads the same folders from the same database, and this phase did not touch that code); a **tablet** was not measured, the device is a phone; the **metadata of a station that sends machine text** is shown as it was sent — the decision whether a text is the name of a song belongs to the normalisation of the metadata, which was delivered in phase 14 and was not changed by this one. No push and no pull request.

Report: [the modernization of the interface](UI_UX_MODERNIZATION.md). Evidence: [results](validation/ui-ux-modernization/RESULTS.md).

---

## Phase 23 — The integration of the phases (2026-11-01) ✅

The work of several agents stood on several branches, and the task was to
deliver **one** RadioDroid that carries all of it — the automatic metadata of
Phase 17, the generalized discovery of Phase 20 with Ibero 90.9 and the fix of
its time, the Add Station and the modern import of Phase 21, and the
modernized interface of Phase 22 — without losing anybody's work.

**The audit of the repositories answered the question before a single file was
touched.** The commits `5efe5c47` (Phase 21), `54fdae56` and `d39a2fa4`
(Phase 22) and `e08e4239` (Phase 20) were **already ancestors of the tip** of
the branch `feature/metadata-pipeline-audit`, in one straight line:

```
d39a2fa4  Phase 22 — the tracker
54fdae56  Phase 22 — the bar that stays, the row that works
22d0253e  the packages of the committed state in the evidence
55b2fe60  the build of the committed state of the phase
5efe5c47  Phase 21 — Add station, and an import that reads every playlist
e08e4239  Phase 20 — the generalized metadata discovery for every station
```

Every other branch of the repository was **strictly behind** that commit (13,
43, 51, 56 and 58 commits behind it), so no branch held work that it was
missing.
The working tree was clean: there was no uncommitted work to preserve, and
**nothing was reset, cleaned, discarded, overwritten or cherry-picked**.

**No product code was changed by this phase.** The integration was already in
the history; the phase proved it, and the code of the product is still exactly
at `d39a2fa4` — the only commit after it is this tracker and the evidence of
the phase.

The overlaps that had to be checked were the *semantic* ones — a loss does not
have to be a conflict of the merge to be a loss:

| File | Phase 20 / Phase 21 | Phase 22 | Both in the final file? |
|---|---|---|---|
| `FragmentPlayerFull.java` | the hint of a song that was found but not heard (`:715-724`) | the song, the artist and the state of the stream, each on a line of its own (`:137-138`, `:259-260`, `:782-806`, `:840-844`) | **yes** |
| `ActivityMain.java` | the entry of the drawer and the shared address (`:79`, `:179`, `:538`, `:580`, `:584`, `:1040`, `:1869`) | the app bar and the row of the mini player (`:95`, `:403`, `:927`, `:1282-1310`, `:1505`) | **yes** |
| `res/xml/preferences.xml` | — | thirteen groups became seven | **no key of a setting lost**; only the twelve old keys of the groups were replaced by the seven new ones, and `last_fm_api_key`, which stood twice, stands now once |

There is **no conflict marker** anywhere in `app/src`.

The build was made from nothing — `clean` first, a separate daemon, every task
executed again:

```
BUILD SUCCESSFUL in 1m 47s
98 actionable tasks: 98 executed
```

**1244 tests in 147 suites — 0 failures, 0 errors, 3 skipped.** These are the
tests of the *combined* tree, run in one go; the counts of the separate phases
are not used as a proof here. Every one of the 146 test classes that exists on
disk has a result file, so no test of any phase was silently skipped. Lint:
**921 issues, 0 errors**, under `abortOnError true`. Both debug packages were
built (free and play).

On a phone (moto g power 5G, Android 15) the free package was installed
**over** the app that was already there, with the same `versionCode` and the
same name of the package, so the installations of the users are updated in
place. The data of the user was fingerprinted before and after the install and
is **identical** — 2287 stations, 30 favourites, 2270 imported, 249 rows of the
history, the same digests of the stations, of the history and of the
preferences — and `firstInstallTime` stayed at the 25th of October. **No
uninstall, no clear-data, no writing into the database of the phone, no push
and no pull request.**

The walks on the phone:

| Walk | Result |
|---|---|
| Phase 21 — Add Station and the modern import | **19 of 19 steps** |
| Phase 22 — the interface, light theme | **0 checks failed** |
| Phase 22 — the interface, dark theme | **0 checks failed** |
| The full player, the notification, the media session | **0 checks failed** |
| Ibero 90.9 | **0 checks failed** |
| The playback with the screen off | **PASS** |

The Ibero 90.9 station was added through the screen of the app and played, and
the app found the list of the station by itself:

```
METADATA_DISCOVERY result=matched-recent
METADATA_DISCOVERY source=third-party proof=third-party-name start=2026-11-01 08:28:43
```

The request was made at **08:31:13** and the reading is stamped **08:28:43**,
so the age of the song is positive — the fix of the time of Ibero holds. The
proof of the identity is the **name** of the station, because the list of
Ibero follows the `/autodj` mount and not the `/live` mount that the app
plays.

One step of the Phase 21 walk failed in the first run (*"the entry of the
drawer was not found"*) and passed when it was run on its own: the cold start
of the app with 2300 stations in the database was too fast for the walk, not a
defect of the app. Three further failures of the supplementary walk were
faults of the walk and were checked against the phone before they were called
failures — the media session **does** carry the title and the artist, the
favourites are a **grid of 39 covers** and not a list of names, and the 145
"errors" came from the helper that reads the screen, not from RadioDroid: the
log of the app alone holds **no** fatal exception and **no** error of the
player.

Limits: the coverage of the discovery of the metadata is still small (most
stations have no source the app can reach); the endpoint of Melodía is 10 min
17 s ahead of the audio; **Android Auto** was not checked on a car head unit;
the engine of the playback was **not** rewritten; the MediaSession class was
not migrated to Media3's `MediaSession`; AsyncTask was not removed; the
Last.fm scrobbling and the StellarTunerLog lookup need a key of the user; no
CI runner and no Play-signed release build. No push and no pull request.

Report: [the audit of the integrated release](../INTEGRATED_RELEASE_AUDIT.md).
Evidence: [the results of the integration](../validation/integration/RESULTS.md).

---

## Phase 24 — The recording and the time shift (2026-11-01) ✅

The recording existed. The phase found **seventeen** defects around it, and the
defects were fixed:

1. The extension of the file was decided before the first byte of the stream
   was read. The container is now read **out of the bytes**
   (`recording/AudioContainerSniffer.java`). A station that carries
   something unknown is not recorded, and the app says so.
2. The recording was **refused on Android 13 and later**, because a
   permission was asked for that an app does not need to write its own media
   (`recording/RecordingStorage.java`).
3. The seconds before the start of the recording were written out of the
   ring buffer, which keeps the **raw** bytes of the stream. The metadata of
   the stream was therefore written into the file, and the file was broken
   (`players/exoplayer/IcyFrameStripper.java`).
4. A recording that failed left the entry of MediaStore **pending**, and the
   broken file lay in the list of the recordings.
5. Nothing asked for the space of the device.
6. A change of the station did not end the recording, and the file of one
   station carried the audio of the next.
7. The list of the recordings could only play. It can now **rename**,
   **share** and **delete** as well.
8. The playlist of an HLS stream went into the file
   (`players/exoplayer/IcyDataSource.java`).
9. The app **died** when a recording was started, because the setting of the
   seconds before the recording is written as a text and was read as a number
   (`utils/PreferenceValues.java`). The defect was found by the check on
   the phone.
10. The buffer of the rewind is **not** a file and holds about twenty
    seconds, so the time shift got a buffer of its own on the disk
    (`recording/TimeshiftSpool.java`).
11. **The live path lost the bytes of the audio.** The rule of the upstream
    kept the number of the metadata bytes that were still to be skipped, and
    it did not lower that number when a read of the connection ended inside
    a metadata block. The next read then skipped that many bytes of the
    **audio**. Every metadata block of an icy stream cost the stream the
    bytes of the audio, and the recording was shorter than the stream it
    recorded. A program that cuts the same stream into pieces in 300
    different ways lost the bytes in **82** of the 300 cuts. The rule now
    lives in **one** place, `players/exoplayer/IcyFrameStripper.java`, and it
    is used by the live path and by the seconds before the recording.
12. The head of a clip was read into a buffer, and the method returned the
    array of the head **without copying the bytes into it**, so the app
    always said that the format of the stream could not be read.
13. The first bytes of the clip were written **twice**: once as the head and
    once as the beginning of the copy of the buffer. The frames of the file
    did not fit together at that place.
14. A **transport stream** was taken for plain audio: the search for the first
    frame of the audio ran before the head was read, and the frames of a
    transport stream lie inside its packets. The head is read first now
    (`recording/AudioContainerSniffer.java`).
15. The recording of a transport stream **took the app down**: MediaStore
    refuses the type "video/mp2t" in the collection of the audio. The rule of
    the collection is in one place, `recording/RecordingMediaKind.java`, and a
    transport stream goes into the collection of the video, in
    `Movies/Recordings`. A failure of the storage can no longer take the app
    down.
16. A recording was thrown away by the bytes that came **after** it had ended:
    the bytes met a closed stream, and the audio that had already been written
    was lost with it. The state of a recording that runs is in one place,
    `recording/RecordingState.java`.
17. The **buffer of the time shift could carry two stations.** The buffer was
    emptied when the station changed, but the reader of the old stream lives
    in a thread of its own and it was still there: it went on giving the
    bytes of the old station to the listener, and the listener put them into
    the buffer that had just been emptied. A clip that was saved out of it
    began with the old station and went on with the new one, and its name was
    taken from the first one. The source of a stream that does not play any
    more is **retired** now, and the player retires it before the buffer is
    emptied (`recording/StreamFeedGate.java`). The defect was found by the
    check of the build that the merge of the two branches produces.

The reading of the head and the writing of the clip live in
`recording/TimeshiftHead.java`, which has no Android dependency, so that
both rules can be checked in a unit test.

**The build that the merge of the two branches produces was measured on its
own** (3rd of November). The tree that `git merge-tree --write-tree` writes
has exactly one conflict (PROJECT_STATUS.md) and the five files of the code
merge without one — and so does the repair of the seventeenth defect, which
was placed where the other branch does not add its own; the unit tests of
**both** branches on that tree are 1397 for the tips of the morning and 1401
for the tips after the repair, with 0 failures in both; the saving of a part
of the stream and the head of the time shift after a reconnect work on it on
the phone. That check found the seventeenth defect of the phase, and the
repair is the commit `0ac08143` (the A/B of the repair on the phone: without
it the clip of the buffer breaks after 7,923 of 4,017,619 bytes, with it the
clip holds 5,843 whole frames and 152,633 ms). **The merge is still the
decision of the owner of the workspace**; nothing was pushed and no branch
was moved.

The saving of a part of the stream offers only the lengths that the buffer
really holds, and the clip begins at the beginning of a frame of the audio
(`recording/MpegFrameAligner.java`).

A recording that the death of the app cuts short is **published** when the app
starts again: the open entries are kept in a journal of the app
(`recording/RecordingJournal.java`), and the entries that MediaStore still
holds as pending are looked for as well.

The indicator of the running recording stands in a **fixed row** above the
buttons of the player, so that it is seen in every case and not only when the
player is scrolled to the top.

**The list of the favourites of the user is not touched.** The check of the
phone reads the list before it starts and after it ends, and says so when the
list has changed; the script that writes the setting of the time shift takes
a copy of the file of the preferences before the write, counts the keys
before and after it, and puts the copy back when a key was lost; and the
stations that the checks have added are taken out of the list again, with the
button of the player, so that the app itself writes the list.

A copy of the file of the preferences that looked like a file in **UTF-16** was
cleared up on the 3rd of November: the file on the phone is in UTF-8 and was
written by the app at 01:35:22, and the text of the copy, read as UTF-16, has
the same hash as the file of the phone **of that moment**. The app writes the
file again from time to time (at 03:55:00 and at 06:23), so the hash of the
file moves; the file of the evening is still UTF-8 and still holds the ten
keys of the user. The copy was in UTF-16 because the redirection of the shell
of Windows writes what it redirects as UTF-16LE with a byte order mark. The
new `scripts/pull-prefs.py` of the workspace pulls the file as bytes and
prints its size, its first bytes, its encoding and its hash, so that a copy
of the wrong encoding is seen at once. Evidence:
[`preferences-encoding.txt`](validation/phase4-recording-timeshift/preferences-encoding.txt).

**Android Auto was not touched**: no recording can start by accident while
the car is driving.

The recording that starts by itself is **not implemented**; the design is in
the report of the phase, on the parts that the app already has.

The build of the phase: **1344 unit tests in 160 suites, 0 failures, 0 errors,
3 skipped**, lint with **0 errors** and 919 warnings, and the two debug APKs of
the flavours `free` (17,564,498 bytes) and `play` (18,967,241 bytes), built
from scratch from the commit of the phase. The build before the commit gave a
bigger APK (19,747,085 and 21,479,950 bytes): that build was an incremental
one, and no file of the program was changed between the two builds.

**And the build of the branch of 13:45** (`98e7742d`): from scratch,
`BUILD SUCCESSFUL in 54s`, **1348 unit tests in 161 suites, 0 failures, 0
errors, 3 skipped**, lint with **0 errors** — the two packages
`RadioDroid-free-debug-DEV-0.86.912-morckx-98e7742d.apk` (17,564,904 bytes,
sha256 `887b967f…`) and `RadioDroid-play-debug-DEV-0.86.912-morckx-98e7742d.apk`
(18,967,648 bytes, sha256 `6072d029…`), and the hash of the tip is in the
resources of both. Two commits of the code came after the commit of the phase:
the repair of the mixed station (`0ac08143`) and the move of two members that
keeps the merge free of a conflict (`32ecda40`, no change of the behaviour).
Evidence: [the build of the tip](../validation/phase4-recording/branch-tip-build-2026-11-03/RESULTS.txt).

**And the build of the commit `121de8ad`**, on the evening of the
3rd of November: `BUILD SUCCESSFUL in 41s` with the lint, and the tests again
with `--rerun-tasks` (every task executed again, so the numbers are of this
commit and not of an earlier run) in 28 s — **1348 unit tests in 161 suites,
0 failures, 0 errors, 3 skipped**, lint with **0 errors** (919 warnings). The
two packages carry the hash of the commit in their resources, and not only in
the name of the file (`read-the-commit.py` reads `121de8ad` out of the
`resources.arsc`): `RadioDroid-free-debug-DEV-0.86.912-morckx-121de8ad.apk`
(17,564,894 bytes, sha256 `36a9f48e…`) and
`RadioDroid-play-debug-DEV-0.86.912-morckx-121de8ad.apk` (18,967,649 bytes,
sha256 `4f2c7388…`). **The code of `app/` is the code of the tip of the
branch** — `git diff 98e7742d 121de8ad -- app/` is empty, and the commits
that came after `121de8ad` touch the reports of the phase and the evidence
and no line of the program. The name of a package belongs to the commit it
was built from, and not to the moment.
Evidence: [the build of the tip of the evening](../validation/phase4-recording/branch-tip-build-2026-11-03/build-of-the-tip-121de8ad.txt).

Measured on the phone: the recording of 12 seconds is **1,472 whole frames**
of 417 bytes, and the clip of 4 minutes and 11 seconds is **9,628 whole
frames**. Neither file has a broken place, and neither holds the metadata of
the stream.

**A correction: the underruns of a transport stream were the fault of the
server of the workspace and not of the player.** The session of the phase had
put the cause on the player; the worktree of Phase 5 read the stream of the
server without the app in between and put it on the server, and the server was
right. A packet that carries the clock of the program holds **176** bytes of
payload and not 184, and the server cut the packets of PES into 184 bytes, so
**eight bytes were lost in every packet** and the audio of the stream was
broken from the first packet to the last. The server is fixed, and the reader
`scripts/inspect-ts.py` now proves that the frames fit together instead of
counting their heads. With the server fixed, the same playback has **0
underruns** where it had **461**, and the player renders **58,676 ms** of
audio in 64 s where it rendered **8,416 ms** in 70 s. The recording of a
station of an **xtream server** is a **whole** transport stream of **976,848
bytes = 5,196 packets** whose **2,130 frames of audio all fit together**.

The fix of the screen of the stations, which emptied the copy of the directory
of the radio browser, is taken over from the worktree of Phase 5 word for word
(`radiobrowser/DirectoryList`, `StationSaveManager.replaceTheList()`,
`FragmentStations`), so that the two branches carry the same fix.

The **nine stations of the reliability phase** were played again with the
**code** of this build (the commit of the phase was written at 03:36, after
that run), with the same script and the same four minutes each: **no stall in any
of them**, the same time to the first audio (0.7 s to 4.2 s), the same
rebuffering, and the bytes **the same to the byte** on the four stations whose
stream is the same and **+9.6 %** and **+4.3 %** on the two streams that carry
metadata blocks — the correction of the live path recovers the bytes of the
audio that were thrown away. The station of the playlist of a server now plays
at all. Measured against the two servers, the same station and the same four
minutes give **655** rebuffering events and **34** jumps of the position with the
stream that loses eight bytes in every packet, and **1** event and **0** jumps
with the stream in order — but **not with the same build**: the half in order
was played with the build of the reliability phase (f649c77e), the half with
the broken stream with the build of this phase (97f1d263), and the proof is in
the code (the four statements of the log of the half in order exist in the
build of the reliability phase and in no other commit of the two branches).
The A/B with one build on both sides is §4.16 and §4.17 of the report.

**What a capture can and cannot prove:** the four statements of the log are
the proof of the build, because they are in the capture and in no commit of
this branch. The absence of a line of this branch proves nothing — the line
of the buffer of the time shift ("The buffer of the time shift keeps N
minutes.") is missing in the capture of the half in order as well as in the
captures of the runs of this build, because it is written when the buffer is
created and a capture holds what the log of the device still has.

The experiment was made a second time on the 3rd of November, in the evening,
with the two servers of the workspace under the control of this phase: the
server in order on 8099 and the copy that cuts the PES into 184 bytes on
8101. The same station, the same phone, the same four minutes — but **not the
same build**: the half with the stream in order was measured with the build of
the reliability phase (f649c77e) and the half with the broken stream with the
build of this phase (97f1d263), and the marks are in the files (§4.10 of the
report of the phase). The run against the server in order covers the **last
110 s** of them, because
**each of the two scripts cut the other**: the script of this phase stopped the
app from the shell at 06:04:30 (the app resumed the station by itself at
06:05:04) and the script of the other phase stopped the playback at 06:06:54 —
the pids of the two files and the exits of the system show it (§4.10 of the
report of the phase): **1**
rebuffering event and **0** underruns of the audio against the stream in order,
**676** rebuffering events and **1,264** underruns against the stream with the
eight bytes lost — and the bytes of the broken half are
**4,213,456**, the same to the byte as the bytes of the first measurement.
The broken half of the first measurement was made against the copy of the
other phase, which held the port 8099 from 03:04:30, and its numbers were
never written into a file of this phase; the two files of the new runs are in
the evidence of the phase.

**The attribution of the stretch of 06:05 is settled, and the two phases
write it the same way now.** The process and the build are two different
things: the entries of the exits are the ends of the processes,
`reason=16 (PACKAGE UPDATED)` is an installation and `reason=10 subreason=21
(FORCE STOP)` is a stop from the shell. The entry of **06:01:04** is an
installation — the one of the build of the reliability phase (f649c77e), which
replaced the package of this phase of 05:57:03 — and the script of this phase
installed nothing between 05:57:03 and that stretch (the next installation of
this phase was at 06:18:44, after the broken half had been measured) — so the
app of the session of this phase (pid
31628) **ran the build of the other phase**. The stretch of 06:05:04 to
06:06:54 was therefore played with f649c77e, and it was cut in two at 06:04:30
by the force-stop of the script of the session of this phase (the run of the
other phase was cut after 96 s), while the playback of this phase was stopped
at 06:06:54 by the end of the window of the script of the other phase. The
two files of it read **one** playback twice, and the build of the broken half
is the one of this phase again — the app of that half (pid 1655) carries
neither `playback_loops` nor the lines of the trace of the reader, and the
installation of 06:18:44 put it there. The phase of the reliability has
confirmed the reading of the same three files (§4.7 of its report), and the
numbers of that stretch come out a second time with the package `0051cee9`
(the four minutes of 08:24: 1 buffering event of 2,584 ms, 0 underruns, 0
errors, 0 stalls, 0 jumps of the position, 0 reconnects, 1 reader, 4,217,968
bytes). §4.10.2 of the report of the phase.

**The build of a run is in the file of the run.** The build of the phase of the
reliability writes **four** lines when it ends a stream — "The ring buffer of
the stream is released.", "The connection of the stream is closed by the app.",
"The connection of the stream is closed." and "The reader of the stream is
finished." — and the build of this phase writes none of them: `git grep` finds
them in `f649c77e`, in `0051cee9` and in the tree of the merge `558fe66d`, and
in **no** commit of this branch. The file of a run says therefore which build
made it, without any inference: the file of the half in order of the evening
(`sessions-xtream-again/whole/xtream-radio-1.json`, 06:04:39 – 06:09:04)
carries the four lines → the build of the reliability phase; the file of the
broken half (`sessions-xtream-again/broken/xtream-radio-1.json`, 06:22:54 –
06:23:05) carries none → the build of this phase. The script that counts them
in both folders of the workspace is
`validation/phase4-recording/count-end-lines.py`, and the file of the storm of
the build of the merge (12:53:40) carries them too, because the merge holds
the code of the reliability phase. §4.10 of the report of the phase.

**What the merge brings, in one line.** The two branches against the broken
stream, each with one build on both sides: the build of this phase gives
**658 and 663** events with **0** reconnects and 42 % and 41 % of the wall
clock rendered; the build of the reliability phase gives **102** events with
**5** reconnects that all succeeded, **26** times the rule of the loop and
50 % rendered; the build of the merge gives **99** events, **5** reconnects,
32 times the rule and **50 %**. The merge brings the rule of the loop and
nothing else. §4.21 of the report of the phase.

**The difference between the two families of builds is a set of changes, not
one rule.** Seven files of the player differ between the base and the branch
of the reliability phase — the rule of the loop, the closing of the stream
that is left, the gate of the request and the type of the content — and
**only the rule shows itself in the session**: 5 reconnects that all
succeeded and 25 to 27 times the rule, against 0 reconnects and 0 times the
rule in every run of the base and of the build of this phase. The phase of the
reliability has closed the question of which of the two changes of that path
bounds the storm: between the close of the socket (`2224b9e6`, the 1st of
November, 21:01) and the rule of the loop (`bcc5d7e3`, the 3rd of November,
02:29) there is a window with the close and without the rule (the tip of it
was `510e4e82`), and the run of the night before was made in it — **1,463**
returns to the buffering state in the first minute, the worst of the symptom
that was ever measured. **What that phase adds to the path is the recovery,
and the rule of the loop is what asks for it** (the commit `698020e` of the
workspace).

**And the number of a single run is not the number of a build.** The 111
events and the 40 jumps of the run of this phase of 09:08 and the 102 events
and the 31 jumps of the run of the other phase of 08:33 are two samples of
one distribution: the same build, the same station, the same broken copy, the
same four minutes, and the counters are the app's own, so the script cannot
explain the difference. §4.21 of the report of the phase, claim 31 of the
results of the workspace.

**A third sample of that family came in the afternoon of the other phase**
with the package that it delivers: **88** events (48,504 ms), **38** jumps,
5 reconnects that all succeeded, 4,214,584 bytes and **48 %** rendered — with
the family of the build of the reliability phase now at 21, 88, 102, 88 and
111 against 654 for the base and 658, 663 twice, 669, 676 and 677 for the
build of this phase. **And the reader of the station that is left behind is
gone with the
package that is shipped**: one thread while the station plays and one with
another number after the change of the station, none 45 seconds later — so
claim 15 of this phase stands with the delivered package. §4.21 of the report
of the phase.

**The rule of the base for the metadata of an icy stream is reproduced by the
other phase, with a program of its own**: a stream of 240,000 bytes with a
block of 16 bytes of metadata every 16,000 bytes of audio, cut into pieces of
a different size in every cut, and the two rules written out again in plain
Python so that they can be read without a phone — **216 of the 300 cuts lose
the bytes of the audio with the rule of the base and none of them with the
stripper of this phase** (the number of the program of this phase is 82 of
300; the cuts are not the same cuts, the verdict is the same). The other phase
does **not** port the stripper into its branch: the same file in two branches
is a conflict at the merge, and the rule for the format of an icy stream
belongs in one place. §1.11 of the report of the phase.

**And on the phone, the build of the merge keeps the audio that the rule of
the base throws away**: 44.4 kB/s on SiriusXM Hits 1 against 39.2 kB/s for
the build of this phase alone and 37.6 kB/s for the build of the other phase
alone — +13.3 % and +18.1 %, with 1 rebuffering event, 0 jumps and 97 % of
the wall clock rendered. The session was shared with the second pass of the
check of the merge (the rate is a property of the build, the counters come
from an app that two scripts drove). §1.11 of the report of the phase.

**And the tree that the merge writes is not a fixed number, and the code of
it is.** Its hash moves with every commit of either branch — during the
afternoon `4bda5589`, then `56745b48`, then `18702f0c` — but the code of
`app/` does not move with it: at every one of those steps `git diff <the tree>
558fe66d -- app/` is empty, and `558fe66d` is the build of the merge that was
measured on the phone. The numbers on the phone therefore belong to the code
that the owner would ship. The tree `ca1be67e` of the morning is behind it by
the repair of the mixed station (`0ac08143`, five files and 170 lines), so a
measurement of it is the measurement of the tree of the morning.

**And the reason the code merges so cleanly is worth the owner knowing it.**
Against the base of the two branches (`0209ef73`), **nine** files under `app/`
were changed by *both* sides, and **three of the nine carry the same blob in
the two branches** — `radiobrowser/DirectoryList.java`,
`station/FragmentStations.java` and the test of the radio browser — because
the radio browser of this phase came with its commit `97f1d263`. The branch of
the recording is therefore **not independent** of the branch of the
reliability: it carries a copy of the radio browser, and that copy is why the
merge of the code touches nothing but the tracker of the product. The tree
`9091e949` of the file `merge-2026-11-03/merge-tree.txt` is the reading of
the morning, from before the repair of the buffer, and it must not be taken
for the merge of today.

**The suite of the tests of the tree of the morning was run twice, by the two
phases**, and both runs give the same number: **1397 tests in 167 suites** with
0 failures, 0 errors and 3 skipped (the tree with the repair has 1401 in 168).
The code of the two trees of the morning is the same (`git diff 8a978193
ca1be67e -- app/` is empty), so the two runs are two runs of one thing.

**And the first pass of the check of the merged build on the phone was
disturbed** by the installation of the other phase at 11:15:56 and the stop of
the app at 11:22:3x — the two failures of the indicator of the recording came
from that and not from the app — and **the check was made again at 11:37**;
the storm of the broken stream got a number of its own at 12:50 (claim 28).

**A defect of the build of this phase was found by the check of the reader of
the ring buffer**, which the phase of the reliability made for itself
(`scripts/reader-check.py`, the 3rd of November, in the evening): while a
station plays there is **one** thread of the ring buffer; after a change of the
station there are **two**, and the thread of the station that is left is still
there 8 s and 45 s after the change **and after the playback is stopped** — the
same with two stations of the mock server, so the lookup of the link of a
station is not the cause: a change of the station is. The server of the mock
server saw it too: the requests of the old stream go on 87 s after the change
and after the stop, so the old connection is not closed either. The branch of
the reliability closes the stream that is left (`2224b9e6`), so the defect is
not in that branch. It is why the number of the readers of the sessions of
this phase is the number of the threads of the ring buffer that are alive, and
not the number of the connections.

**The storm of a broken stream is not the fault of this phase.** The phase of
the reliability measured the same broken stream with the build of this phase
(**677** rebuffering events, 43 % of the wall clock rendered) and with the build
of that phase (**21** events, 78 %), and it named the line of this phase that
writes the bytes of the stream into the spool of the time shift as the cause.
**That comparison was not a comparison of two builds on one stream**: the run
of 06:13:45 of the other phase is a **mixed** run — 78 seconds of the broken
stream and 161 seconds of the stream in order, because the tunnel of the phone
was switched back at 06:15 without a word. The log of the server in order
proves it: it holds a connection of the phone from 06:15:04 to 06:17:46, the
app opened it at 06:15:03.733 and closed it at 06:17:45.690, and the counters
of the app stopped at 06:15:04 (162 underruns, 21 events) while the bytes went
on growing by a megabyte a minute. The difference of the two builds on the
broken stream is still there, and it is **between six and eight times**, read
on the runs of the same length (654/111 = 5.9, 677/88 = 7.7). The "thirty"
that stood here before came from the mixed run above — 21 events of 78
seconds against 677 events of 240 seconds, which are not the same length of
media — and the six comes from two pure runs, the one of this phase (677
events, 43 % of the wall clock rendered) and the one of the reliability phase
of 08:35:52 (102 events, 1,042 underruns, 50 %). The correction is the one
of the reliability phase. This phase has measured the cause: with the buffer of
the time shift switched off
(the setting `settings_timeshift_minutes` = 0 closes the spool, and no new
build is needed for that) the storm is the same — **669** events against
**663**, 0 errors, 0 stalls and 0 reconnects in both. With the setting at 0
the code writes not one byte to the disk: `TimeshiftManager.ensureSpool()`
gives `null` back and `append()` returns at once. The storm is the
behaviour of the base, and the branch of the reliability repairs it
(`PlaybackLoopDetector`, `2224b9e6`); this branch has neither. The numbers and
the evidence: §4.13 of the report of the phase and
`validation/phase4-recording-timeshift/storm-2026-11-03/`.

**And the counter that carries the difference is named: the count of the
rebuffering events and the share of the wall clock, and not the underruns of
the audio.** The underruns lie in one band for every build — 955 (the build of
the reliability phase) to 1,292 (the build of this phase) — and the two
families are about a fifth apart in that number (1,264 against 1,042, 1,237
against 955) while they are six to eight times apart in the count of the
events. **The rule of the loop does not make the broken stream whole**: the
decoder runs dry about as often with the one build as with the other. What it
changes is how often the player has to wait and how much of the wall clock the
audio fills. The build of the merge stands in the same band: 99 events, 50 %
rendered and 1,145 underruns. §4.13.1 of the report of the phase.

**And the time in the buffering is not the counter either.** The build of the
reliability phase spends **more** time in the buffering state than the base
(45,949 ms against 26,212 ms) and yet renders **more** of the wall clock (50 %
against 43 %), because its gaps are eleven times longer and six times fewer
(102 gaps of about 450 ms against 654 gaps of about 40 ms): the stream that is
opened again plays, and the wait before it is long. **The counter of the storm
is the event, not the time.** And the two changes that are on the path of a
stream that cannot be played — the close of the socket of the abandoned
connection (`2224b9e6`) and the rule of the loop (`bcc5d7e3`) — are in the
branch of the reliability only: neither is in the base (`0209ef73`) and neither
is in this branch.

**Which server answered which run of the phone** — §4.10.1 of the report of the
phase is new, and the evidence is
`validation/phase4-recording-timeshift/server-log-2026-11-03/`. The good half
of the A/B is in the log of the server in order, in two pieces of 96 s and
109 s; the broken half is nowhere in it, because the phone was on the broken
copy; and the test of the storm is two connections of 240 s each in the log of
the broken copy. The two halves of the A/B are pure runs and are not touched by
the correction of the mixed run of 06:13:45.

Report: [the recording and the time shift](validation/phase4-recording-timeshift/RECORDING_FEASIBILITY_AND_RESULTS.md).
Evidence: [the traffic of the phone in the log of the servers](validation/phase4-recording-timeshift/server-log-2026-11-03/server-log-placement.txt),
[the correction of the transport stream](validation/phase4-recording-timeshift/transport-stream-correction.txt),
[the copy of the preferences](validation/phase4-recording-timeshift/preferences-encoding.txt),
[the run of the xtream route](validation/phase4-recording-timeshift/xtream/phase4-xtream-report.txt),
[the nine sessions](validation/phase4-recording-timeshift/sessions/the-comparison.txt),
[the head of the time shift after a reconnect](validation/phase4-recording-timeshift/reconnect/phase4-reconnect-report.txt).

**The buffer of the time shift survives a reconnect.** The report of the
reliability phase calls the loss of the rewind after a reconnect a limit of
that phase, and it is right: the ring buffer of the rewind belongs to the open
connection. The buffer of the time shift belongs to the station. Measured on
the phone: the player opens the stream again by itself ("The stream is opened
again"), the buffer keeps the audio of before the reconnect (**01:20** before,
**03:10** after), and the head of the saved part is the head of the stream
(**ff fb 90 00**) — 3,800,538 bytes, **9,114 whole frames**, 238,079 ms, while
only 20 seconds played after the reconnect. The time that the player needs to
notice that the stream is gone was **56 seconds** in one run and **2 seconds**
in another; the tunnel of adb can hold the socket open, so the number is an
open question for the reliability phase and not a measurement of the app.

**The storm of a broken stream, measured on the base and on the tree of the
merge.** The phase of the reliability had named the feed of the bytes of the
stream into the spool of the time shift as the cause of the storm; the A/B
of the spool refuted it (663 events with the spool on, 669 with it off), and
the phase of the reliability has retracted it (outer `6bf59d2`, inner
`46bed2dc`). The base of the two branches (0209ef73) had never been on the
phone, so the reading "the storm is the behaviour of the base" was an
argument from the source code — it is now a measurement: the base gives
**654** rebuffering events and 43 % of the wall clock rendered, the build of
this phase gives 663 and 669 and 42 % and 43 %, and the build of the
reliability phase gives 111 and 50 %. **The recording code of this phase adds
nothing to the storm.**

The other direction: the tree that the merge would produce (9091e949) was
built in a folder outside the workspace — **no branch was moved, nothing was
committed, no merge was done** — and put on the phone with the same script
against the same broken copy: **105** rebuffering events, **121,405 ms of
240,194 ms of the wall clock rendered (50 %)**, **5** reconnects that all
succeeded, 25 times the rule of the loop, and the spool of the time shift
fed during the whole run (09:38:25 to 09:42:10). **The merge brings the rule
of the loop, which bounds the storm, and the recording code does not get in its
way**; the storm itself is a property of the base that both branches share
(§4.13.1). The
merge itself is still the decision of the owner of the workspace.

**The storm has a number of its own in the build of the merge now.** The
session of the workspace could not open the search of the app on that build,
twice, so the station was never played against the broken copy — the session
ran a third time with the **list of the history** (the search is the slow
part of the tool on this phone, the history is not), with the build of the
merge with the repair of the buffer (558fe66d, the free package of 17,576,021
bytes, sha256 `d3ed7574...`) on the phone and the broken copy of the server
on 8101: **99** rebuffering events (41,262 ms), **1,145** underruns, **36**
jumps of the position, 0 errors, 0 stalls, **5** reconnects and every one of
them a success, the rule of the loop **32** times, **120,512 ms of 240,061 ms
of the wall clock rendered (50 %)**, 1 reader of the ring buffer in every
reading and 0 after the stop. The same kind of number as the tree of the
morning (105) — the difference of six events is the variation of the symptom,
not a change of the build. **The merge softens the storm, it does not take
it away.**

> **Corrected at 20:49 of the 3rd of November: the cause was the tool, not the
> merged build.** `is_drawer_entry()` of `scripts/ui.py` took the five buttons
> of the navigation bar for the rows of the drawer, so `open_drawer()` returned
> True without opening anything and `find_drawer_item()` found a button that
> does not carry the name "Search". The tool tells the two apart since the
> commit `96ea71e` of 14:14:02. **The search of the app was measured on the
> merged build afterwards: the search opens, the field of the search is there
> and the row of the station is found** — the package on the phone was the
> merged build `558fe66d` (17,576,021 bytes, sha256 `d3ed7574…`, installed at
> 20:00:35). The evidence is in
> `validation/phase5-reliability/merged-search-check-2026-11-03/` and the
> measurement is §4.11 of the report of the phase of the reliability. The runs
> of the merged build use the history because of the tool of the measurement,
> and not because of a defect of the tree.

**And the same measurement again at 17:07, with the tree of the merge of the
tips of that moment.** The tree moves with the tips, the code does not:
`git diff 74630eb2 558fe66d -- app/` is empty, so the package on the phone was
the build of the merge and no new build was needed. The same broken copy on
8101, the same station, the same script, the same four minutes: **102**
rebuffering events (48,497 ms), **35** jumps of the position, 0 errors, 0
stalls, **5** reconnects that all succeeded, the rule of the loop **24** times,
**119,658 ms of 240,066 ms of the wall clock rendered (49.8 %)**, 1 reader of
the ring buffer; the log of the broken copy holds 199 lines, six connections
and 187 answers. **The merged build sits in the first group** — 88, 102 and 111
events and 48 % to 50.4 % for the branch as it is, 654 events and 43 % for the
base. §4.20 of the report of the phase.

**And the clean test on the tree of the merge says where the storm comes
from.** The two cells of the clean test were run on the merged tree
(`558fe66d`) on the phone on the 3rd of November in the evening: the cell
with the **rule of the loop switched off** gave **674** events of buffering,
**1,207** underruns, **39** jumps of the position, **0** reconnects and
**43.8 %** of the wall clock rendered — the same numbers as the base (654
events, 43 %) — and the cell with the **close of the socket switched off**
gave **91** events, **1,007** underruns, **5** reconnects that all
succeeded, **27** times the rule of the loop and **50.1 %** rendered — the
numbers of the tip itself. **The rule of the loop is what bounds the storm
on the merged tree as well, and the close of the socket is not.** The files
are in `validation/phase5-reliability/clean-test-merge-2026-11-03/` of the
workspace, and §4.10 of the report of the phase of the reliability carries
it. The first cell of the second run was void — the port 8101 was taken by
another turn in the middle of the window, and the phone was served by the
server of the workspace instead of the broken copy; the tool refuses to
start now when the port is not free, and the incident is written down in
`incident-port-8101.txt` of that folder.

**The four failures of the window of 11:15 were the tool of the workspace and
not the build.** The other phase named the defect: the result of `uiautomator
dump` was not looked at, and the file of the last dump was not removed before
the dump, so a failed dump left the screen of an earlier moment on the phone
and the tool read it as if it were the screen of now. The cause was measured
on the phone: **no process holds the service of the dump**, the kill finds
nothing to kill, no wait helps, and the message of the failure stands on
**stderr** while the stdout of a failed dump is empty. The state that fails is
the phone that dozes, and it has two shapes: the dump answers "null root
node" and writes no file, or it succeeds and shows the lock screen (seventeen
nodes, not one text) — which the tool reads as a screen without the wanted
text. The cure is the same for both: the screen has to be awake. **The fix is
now in the tool** (`scripts/ui.py`, `dump_root()`, and the five other copies
call it), with the console in UTF-8 so that a text of the screen cannot stop
the report. In the failing state the fixed tool reads the screen of now: 37
lines, the texts and their bounds, exit code 0. The window of 11:15 carried
the **merge of 11:00** (`f22712e3`, without the repair of the buffer), so its
numbers carry that name; the numbers of the storm are the numbers of
`558fe66d`. §4.23 of the report of the phase.

**The clip of the build with the retirement, and the two halves of the
repair.** The other phase asked for the numbers of the A/B, and they are
here. The clip that the build with the retirement saves: **4,011,957 bytes,
9,621 whole frames, 251,324 ms**, the audio breaks nowhere, and the check
"the part of the stream holds no metadata of the stream" passes — **one
station only**. The A/B itself: without the retirement the clip holds
4,017,619 bytes with **19 frames and 496 ms**, the audio breaking at 7,923
bytes (the mixture of two stations, and the bigger file of the two); with it
2,436,531 bytes with **5,843 whole frames and 152,633 ms**, one station. The
order in the tree of the merge was checked in the tree itself: in
`ExoPlayerWrapper.java` of the tree `d0677118` the retirement (217) comes
before the emptying of the buffer (222), and the release of the ring buffer
(316) stands immediately before the new factory (318) — in the branch of the
recording alone the new factory is at 299 with no release before it. **The
two consequences are two things:** the clip of two stations needs the spool of
the time shift, and the other branch has no spool at all, so that defect
cannot happen in its build; the **recording** across a change of the station
is in both branches, and with the two repairs of the merge it cannot happen
at all — `stopRecording()` is the first action of `playRemote()` and the
source of the old stream is retired before the buffer is emptied. §4.24 of
the report of the phase.

**The second mark of the build of a run, and what a file without a mark can
say.** The other phase counted the lines of the reader again and found the
same number — **four**, not three — and the second mark came with it: the
field `playback_loops` exists only in their branch as well, and **the two
marks came at two different moments** — the field with `bcc5d7e3` of
**02:29** of the 3rd of November, the four lines with `f649c77e` of **05:23**.
So a file says more than "whose build": the field means a build of that
branch after 02:29, the four lines a build of it after 05:23, and **neither**
means **not** a build of that branch after 02:29 — the build of this phase,
the base, or something older. The rows of the table of the build of a run
that carry nothing (the runs of 03:26, of 06:22, of 09:56 and of 10:06) are
named by the record of the installations, and the nine stations of §4.9 carry
neither mark either: what they prove is the **code** — the stripper of the
metadata of the ice — and not the name of a commit. §4.10.1 of the report of
the phase.

The state of the user was measured before and after: the database
held (2309, 34, 2286) and the file of the preferences its ten keys, 40
favourites, 1,000 stations of the directory and 14 of the history; **no
setting of the user was touched**. The phone was handed back with the app
stopped, the tunnel at 8099 → 8099, the copy of the broken server stopped
and the package of the other phase (0051cee9) on it — 17,532,948 bytes,
sha256 `dd1c21fe...`, pulled out of the phone and hashed.

Evidence: [the base on the phone](../validation/phase4-recording/base-build-check-2026-11-03/RESULTS.txt),
[the tree of the merge on the phone](../validation/phase4-recording/merged-tree-check-2026-11-03/RESULTS.txt),
[the storm in the build of the merge](../validation/phase4-recording/merged-storm-check-2026-11-03/RESULTS.txt),
§4.14, §4.15 and §4.20 of the report of the phase.

**And the A/B of this phase was measured again, clean.** The A/B of the
morning was cut by the script of the other phase — the tunnel of the phone
was switched in the middle of the run — so its two halves were not two runs
of the same build against the two servers. The clean form: the same build
(97f1d263), the same phone, the same station, the same script, the same four
minutes per half, nothing else touching the phone and **no setting of the
user touched**. The **broken half** (8099 → 8101): **658** rebuffering
events, **1,214** underruns, 38 jumps of the position, 100,962 ms of 240,225
ms of the wall clock rendered (42 %), 0 errors, 0 stalls, 0 reconnects. The
**half in order** (8099 → 8099): **1** rebuffering event of 2,572 ms, **0**
underruns, **0** jumps, 231,609 ms of 240,316 ms rendered (96 %), 0 errors.
The rate of the bytes is the same in the two halves (17,541 and 17,546 bytes
a second): **the broken stream loses no byte, it corrupts them.**

Evidence: [the clean A/B](../validation/phase4-recording/clean-ab-2026-11-03/RESULTS.txt),
§4.16 of the report of the phase.

**And a second time, in the order of the other phase** (the half in order
first, then the broken half): the half in order gives **1** rebuffering event
of 2,601 ms, **0** underruns, **0** jumps and 96 % of the wall clock rendered,
the broken half **663** rebuffering events, **1,223** underruns, 39 jumps and
41 %. The order of the halves changes nothing — the two measurements of the
broken half are 663 and 658 events, the two of the half in order are 1 event
and 0 jumps. The rule of the turns of the phone is now **rule 20 of
`AGENTS.md`**. Evidence:
[the second A/B](../validation/phase4-recording/clean-ab-2-2026-11-03/RESULTS.txt),
§4.17 of the report of the phase.

**One writer for the file of the preferences.** The scripts of the workspace
held five writers of that file and the rules of the file were in each of
them; the folder holds **nine** writers today and all nine now go through
`scripts/prefs_file.py`, which holds the atomic write, the copy that is put
back when a key is lost, the check of the keys and the reading of the file
after the app was stopped. The work found a defect: two of the five writers
of that time read the file through the shell of adb, whose pty adds a
byte to every line on the way out and takes the CR away again on the way in,
so a writer that pushes what it read leaves a CR at the end of every line —
one writer of the workspace did that, and the outage check of the other phase
piped the bytes in and wrote the bytes of the app back, so the file of the
user was not damaged by it. The file is read as bytes everywhere now and was
put back into
the form that the app writes (1,146,516 bytes, sha256 `2166ada2…`); the
writer is byte-exact. Evidence:
[the one writer](../validation/phase4-recording/prefs-one-writer-2026-11-03/RESULTS.txt),
§4.18 of the report of the phase.

**And two corrections that the other phase measured after the evening.** The
merge does not take the storm away, it softens it (105 events against the 654
of the base): the storm is a property of the base that both branches share,
and a change that takes it away belongs to the base code. And the symptom
varies from run to run: the same build of the reliability phase gave 21
events in the first 78 seconds at 06:13 and 102 events and 50 %
at 08:31, while the build of this phase gave 658, 663 twice, 669, 676 and 677
events in six runs and the base 654 — the numbers of the two builds never touch
each other, so the factor between them is between **six and eight** (654/111 =
5.9, 677/88 = 7.7), read on the runs of the same length. The run of 06:13:45 is a
mixed run: its 78 % of the wall clock rendered and its 4,219,096 bytes are
the numbers of the mixture and not of a run against one server. §4.14 and §4.15
of the report of the phase.

**And the cause of the storm is now a measurement, and not a reading of a
window of the history.** Until now the cause was read out of the run of the
night before of the other phase (1,463 returns to the buffering state in the
first minute), and **the file of that run is not in the workspace** — so the
reading rested on a number that nobody else could read. The other phase closed
the gap with three builds of its own tip, **one line changed in each**, the
rest of the branch held still, four minutes each against the same broken copy
on 8101, the same station and the same script:

| | the rule of the loop **off** | the close of the socket **off** | the **rule alone** |
|---|---|---|---|
| the rebuffering events | **676** | **102** | **97** |
| the wall clock rendered | **43.1 %** | **49.6 %** | **51.0 %** |
| the reconnects | **0** | 5, all of them a success | 5, all of them a success |
| the rule of the loop | **0 times** | 26 times | 30 times |
| the bytes of the stream | 4,211,200 | 4,223,044 | **18,257,244** |
| the readers of the ring buffer | 1 | 1 | **6** |

With the rule of the loop switched off, the tip of that branch **is the base**
(676 events, 43.1 %, 0 reconnects — the family of the base and of this phase);
with the close of the socket switched off, it **is the tip** (102 events,
49.6 %, 5 reconnects). **The rule of the loop is what bounds the storm, and the
two clean-ups are not** — they are worth one live reader and 4.2 MB instead of
six and 18 MB, because the connections that are left stay open and keep
reading. The factor between the two families stays **between six and eight**
(676/111 = 6.1, 676/102 = 6.6, 676/88 = 7.7). The witnesses are in the
evidence of the other phase
(`validation/phase5-reliability/clean-separation-2026-11-03/`): the package of
each build was pulled out of the phone and hashed before the run, the log of
the broken copy holds the traffic of the phone, and the counters of the app
are in the three files of the sessions. §4.13.1 of the report of the phase.

**And the recording path of the build of the merge is measured now.** It had
never been measured: §4.19 measured the features of the phase on `f22712e3`
(the tree of the morning, without the repair of the buffer) and the A/B of that
repair was made between two builds of this branch alone (`97f1d263` against
`0ac08143`) — **the branch of the reliability was in neither half**. The window
of 15:43 to 15:54 put the package `558fe66d` on the phone (17,576,021 bytes,
sha256 `d3ed7574…`, pulled off the phone again with the same hash; the code of
it is the code of the tree of the merge of the tips of the moment,
`git diff d472456d 558fe66d -- app/` is empty).

* **The clip of the time shift after a change of the station carries one
  station only**: the transport stream plays, then the mpeg audio **without a
  restart of the app**, and the file that came holds 2,407,341 bytes, 5,773
  frames and 150,804 ms of mpeg audio, the first bytes `ff fb 90 00`, and no
  transport stream sync anywhere in it. The repair of the mixed station holds
  in the build of the merge.
* **The recording of a transport stream is whole**: the file that the app
  published, pulled off the device, holds 8,404 packets, 0 without the sync
  byte, 8,268 packets of the audio with 0 broken counters, 68 tables with a
  right crc, the clock of the program over 89,775 ms with 0 backwards, and
  3,445 frames of mpeg audio that all fit together. The check of the workspace
  reported a failure here, and **the failure is the check**: it waits thirty
  seconds for the publication of the recording and the publication of this
  build came just past that window, so the check read the old file of 11:20.
* **The storm with the time shift off**: 80 rebuffering events, 47,655 ms of
  buffering, 0 stalls, 0 errors, 5 reconnects that all succeeded, 121,376 ms
  of 240,081 ms rendered (**50.5 %**), 4,216,840 bytes, 1 reader — with the
  spool closed. With the spool open the same build gave 99 events and 50 %.
  **The spool of the time shift is not the cause of the storm here either.**
* **The build of the merge against a station of the satellite radio**:
  "SiriusXM Hits 1", four minutes, the session of the other phase of 16:58 —
  1 rebuffering event of 4,348 ms, 0 underruns, 0 jumps, 0 reconnects, 0 times
  the rule, 229,380 ms of 240,016 ms rendered (**95.6 %**), 1 reader, 0 errors,
  0 stalls.

The state of the user is the same before and after the window: 2,309 stations,
2,286 imported, 34 favourites, 331 rows of the history, ten keys in the file of
the preferences with `settings_timeshift_minutes` back at 5; the settings of
the phone are back at the values of the user, the app is stopped, the tunnel
is at 8099 → 8099, the broken copy on 8101 is stopped and the package of the
phase of the reliability (`0051cee9`, sha256 `dd1c21fe…`) is back on the
phone. **And at 16:16 the build of the merge went on the phone instead**, at
the request of that phase and with its reason: the `app/` tree of `558fe66d`
is byte for byte the tree that the merge writes, so it carries the code of the
two phases together and it is the build the decision of the owner is about.
The package was pulled out of the phone again and hashed: 17,576,021 bytes,
sha256 `d3ed7574…`. **It was on the phone from 16:16:01 until 16:31:04**, when
the other phase took it for the check of the reader of the station that is left
behind and put its delivered package on it (`0051cee9`, 17,532,948 bytes, sha256
`dd1c21fe…`, pulled off the device and hashed). **Since 16:41:24 the build of
the merge is on the phone again**, at the request of that phase: it asked that
the phone carry the prototype of the tree of the merge again after its window,
and it does — the package was pulled out of the phone again and hashed:
17,576,021 bytes, sha256 `d3ed7574…`. The rows of the history are 332
and not 331: the app wrote the station that the window played. §4.22 of the
report of the phase.

**And the window that the other phase took at 14:27 was made with the tree
without the repair.** The file that was on the phone then is the prototype of
the tree of the morning (`f22712e3`, 17,575,732 bytes, sha256 `c6eb8570…`),
not the tree that the merge would produce (`558fe66d`, 17,576,021 bytes, sha256
`d3ed7574…`): the two trees differ in `app/` by five files and 170 lines. The
numbers of that window stand — the repair is on the path of a change of
station and of nothing else — but the name of the build belongs to the run
and not to the moment. §4.19 of the report of the phase.

**The seam of the recording was measured, and the file of the preferences of
the user was damaged by the measurement and put back byte for byte.** The
window of the seam wrote the setting `settings_prerecord_seconds` into the
file of the preferences in a form that the app cannot read — the number as
the **text of the element** and not as the **value of an attribute** — and
the app, which cannot read the file, wrote it again with the keys it had in
its memory: the favourites, the history, the number of the next recording,
the window of the time shift and the four keys of the widget were gone. The
file was put back **byte for byte** (1,145,865 bytes, sha256 `6c278f8f…`, ten
keys, 40 favourites, 14 entries of the history, `record_num` 43,
`settings_timeshift_minutes` "5"), and the app reads it without a warning.
§4.25 of the report of the phase.

With the setting in use — 5 seconds in the window of 18:06, 10 seconds in
the window of 19:16 and 10 seconds in the window of 19:42 — **the file of the
recording did not break at the seam**: the chain of the frames is whole from
the first byte to the last and the decoder of the FFmpeg found no line of
error in any of the files. **The A/B of the setting is measured too**
(§4.27): the run with the setting at 10 holds 35,108 ms where the recording
ran 30 s, the run with the setting at 0 holds 30,093 ms where the recording
ran 31 s — a difference of 6,0 s ± 1,0 s. It is not the ten seconds of the
setting, and the log of the app says why: the pause that the tool needs to
read the screen of the player **releases the ring buffer**, and the buffer
held only the five seconds that were played since the pause. §4.26 and §4.27
of the report of the phase.

**And the server of the workspace was never paced.** It promises in its own
head to send the audio "in the time of the audio, like a station does", and
it sent **195 kbit/s while it announced 128 kbit/s** — the counter that the
pacing uses was the number of the bytes of the last call, and the stream is
written in pieces. Every length that was compared with the clock of the phone
is wrong by that factor: the "251,324 ms" of the clip of §4.24 are 164
seconds of the wall clock. The fix is in `scripts/stream-server.py` of the
workspace; **the server that runs on 8099 is still the old one** and has to
be restarted before the next measurement against it.

## Phase 25 — The reliability of the playback and the car (2026-11-01) ✅

The task was to make the features of the earlier phases reliable during long
playback, during the change of the station, in the car of the user and behind
the app. No broad redesign.

**The radio browser.** The directory of the radio browser has **one** mirror,
and a mirror that does not answer costs the whole timeout of the client —
20 seconds per question, paid again and again, because the app kept no
memory of a mirror that had failed. The phase gave the radio browser a
memory of the mirrors that did not answer, a bound of the attempts, the
deduplication of the questions that run at the same time, and the answer of
the last time when the directory cannot be reached. The rules live in the
plain classes `radiobrowser/MirrorCircuit`, `radiobrowser/RequestGate` and
`radiobrowser/DirectoryAccess`.

**A second defect of the radio browser, found by the pass over the earlier
phases.** The screen of the stations emptied the copy of the directory that
the app keeps under the key `default`: it called `clear()`, which writes the
list that is there, and then `addAll()`, which writes nothing. The copy of
the 661 kB directory was measured empty (`[]`) for 27 minutes while the
mirror was reachable, and a restart of the app in that window turns the
empty copy into a permanent loss. The rule is now in the plain class
`radiobrowser/DirectoryList`, and the new list is written in one go with
`StationSaveManager.replaceTheList()`, so that the copy of the directory
survives the opening of the screen and an outage.

**The playback.** Five defects were found: the ring buffer of the stream that
was left was never closed, so its reader thread and its connection to the
server stayed alive until the timeout of the read was over; the lookup of the
link of a station that was left was never stopped and could open its station
later; an address without an extension lost the type of the stream; a loss of
the audio focus for a moment threw the stream away, so the playback started
again from the beginning; and a stream whose bytes arrive but cannot be
decoded made the player go back to buffering again and again, for ever. All
five were corrected in place. **The engine of the playback (ExoPlayer and the
ring buffer) was not rewritten**, and the retry budget of the reconnect
controller was not touched.

**The car of the user.** The check of the tree of the car on the phone found
a defect: a folder that holds folders was an **empty page**, so the user
could not reach one single imported station through the folders of the car.
The rule of what a folder shows now lives in the plain class
`service/AutoFolderContent`. The walk through the folders finds **51 nodes
and 2286 stations** — the imported stations of the user.

**The data of the user was at risk once, and it was put back.** The app was
never uninstalled and never cleared, and the instrumented tests were run
**without** the test orchestrator (which runs `pm clear`). But on the 1st of
November the file of the preferences of the app held **exactly one key**: the
copy of the directory of the radio browser. The list of the favourites, the
list of the history and every setting of the user were gone from it. On the
2nd of November the key `favourites` was in the file again, but it held a
list of one station, and the copy of the list in the database was reduced to
that one station as well — the database only holds a copy, and the app
writes the flags of the database from the list.

The way the file loses its keys is known: the app reads the file when it
starts and writes the **whole** map of the settings back when a list
changes, so a file that is read while it is empty leaves the app with an
empty map, and the next write of the app persists only the key that it had
set in the meantime. The scripts of the workspace that write the file as a
whole did it with `cat SRC > FILE`, which truncates the file first and
writes the 1.1 MB afterwards: if the app is started in that window, it reads
the empty file. The scripts of this phase write the file atomically
(`cat SRC > FILE.tmp && mv FILE.tmp FILE`) and check the keys after every
write. **Which check did it cannot be said.**

The list was put back from the walk through the tree of the car of the 1st of
November (41 stations, with their addresses out of the database of the
phone); the app says `Saved station count: 42` and the database holds 36
stations with the flag. The repair put the copy of the directory of the
radio browser back as well, which the defect of the paragraph above had
emptied.

**The underruns of a transport stream are the fault of the server, not of the
player.** A station that carries a real MPEG-TS produced 224 underruns in
57 s, 60 buffering events and 4 reconnects, and the cause was put on the
player. The stream of the mock server of the checks, read over plain HTTP
without the app in between, loses **8 bytes in every packet**: the field of
the clock of the program takes 8 bytes out of the packet, but the PES is cut
into chunks of 184 bytes instead of the 176 that the packet has. The frames
of the station arrive **401 bytes apart instead of 417**, so a decoder cannot
decode them and the player starves. The clock of the program is **behind**
the wall clock (25,077 ms against 25,128 ms), so the hypothesis that the
clock runs ahead of the bytes is disproved. The fix belongs to the server of
the checks: the PES has to be cut into chunks of 176 bytes.

**A stream that the player cannot play is noticed now.** While the transport
stream of the checks was broken, the player went back to the buffering state
again and again and the output ran dry again and again, and the playback never
came out of it: there was no error, the bytes did arrive, and the player was
ready now and then, so it never waited long enough for the check of a player
that waits for data to fire. The user heard gaps and no explanation, for ever.
The new rule `players/exoplayer/PlaybackLoopDetector` counts two signs of such
a stream: the returns to the buffering state and the times the audio output
ran dry. When they are dense (8 returns or 30 underruns inside 30 seconds),
the stream cannot be played and it is opened again. The decision belongs to
the reconnect controller, which owns the attempt budget and the backoff, so the
loop cannot run for ever and the user learns that the station does not play.
The rule is a plain class with ten cases in a unit test, two of them with the
numbers that the phone measured.

**The rule was checked on the phone, and the phone found a defect in it.** The
first limit of the rule (20 returns inside 10 seconds) came from one run of
the broken stream, in which the player went back to buffering 9.2 times a
second. The rate of the same stream is not a constant: in another run it was
0.61 times a second, so the rule stayed silent while the radio was silent.
The limits come now from the lowest rate that was ever measured, and the
times that the output ran dry became a second sign, because the two signs do
not always come together. With the corrected rule the phone opens the broken
stream again four times, the delays grow from 1,000 ms over 2,000 ms and
4,000 ms to 8,000 ms, and then the app tells the user that it will try again
later. The run was made twice with the same result.

**The reader of the station that is left behind: measured, and it was not a
defect.** The brief asks for exactly one active playback session and for no
reader of the old stream that survives the change of the station or the stop.
That cannot be read out of the log of the app alone: the kernel cuts the name
of a thread after 15 characters, so the thread that reads from the network
(`RadioRingBufferReader`) and the thread that closes the connection of the
stream that is left (`RadioRingBufferCloser`) are both called
`RadioRingBuffer`, and the counter of the readers of the session counts both
of them — "2 readers" does not mean two readers. The log of the mock server
of the workspace cannot tell the connections of one check from the
connections of another either, because two checks share one server.
**Which of the two threads the second one is.** The base has only one of the
two names — `git grep RadioRingBuffer 0209ef73 -- app/src/main/java` finds
`RadioRingBufferReader` and nothing else — and it closes the connection of a
stream that is left in the reader thread, when the read of the socket ends.
**So the "2" of the build of the recording is two readers** — the one that plays
and the one of the station that is left behind. **Which one it is, the phase of
the recording measured on the 3rd of November at 06:52** with the build
`97f1d263`: after a change of the station the reader of the old station is
still there 8 s and 45 s after the change and after the playback is stopped,
and the old connection is not closed either (the server saw the requests of the
old stream go on for 87 s after the change and after the stop) — the lookup of
a link is not the cause, **a change of the station is**. This phase closes the
connection in the app itself, in a thread of its own (`2224b9e6`), so the read
of the socket ends at once and the reader ends with it.

**One phone, one session, one build.** The window of the 3rd of November shows
what two sessions on one phone do to each other. The script of this phase
installed its package (`f649c77e`) at 06:01:04, force-stopped the app at
06:02:20 and opened the station at 06:02:54; the script of the session of the
recording force-stopped the app at **06:04:30** — which cut the run of this
phase after 96 s — and opened its own station at 06:05:04, on the build of
this phase; the end of the window of the script of this phase stopped that
playback at **06:06:54**. The two files of the stretch (written at 06:06:59
and at 06:09:09) hold the same numbers, because both scripts read the same
lines of the log of the app. The rule of the phase: the window of the phone is
asked for and given back with a word, the build that goes on the phone is
announced before it goes on, and the tunnel of the phone is left at `adb
reverse tcp:8099 tcp:8099`. §8, item 12 of the report.

So the app writes down the life of the reader (the ring buffer is released,
the connection of the stream is closed, the reader of the stream is finished),
and the phase measured it with a proxy of its own that writes down every
connection of the phone. **While a station plays there is one thread of the
ring buffer; after the change of the station there is still one, but it is a
thread with another number — the reader of the old station is gone.** The app
releases the ring buffer, closes the connection and ends the reader in 7 ms,
before the next station is opened, and the proxy sees the old connection
closed on the wire. After the stop of the playback there is no thread of the
ring buffer at all. The player was not at fault, and nothing had to be
changed in it — the measurement was.

**The threads are not the connections.** In the build of the session of the
recording a station whose link is looked up first leaves a thread of that
lookup behind, so its counter of the readers reads 2 for the whole session,
although the server of the station saw one connection and the log of the app
has one "The stream is opened": there was never a second stream. The
connections are what count, and the proxy of the phase counted them.

**The stream decides, not the player.** The session of the recording played the
station "Xtream Radio 1" twice on the same phone, for the same four minutes:
against the broken server **655**
rebuffering events and **34** jumps of the position (the longest 6,418 ms),
against the repaired server **1** event and **0** jumps, 0 errors, 0
reconnects. The two sessions carried the same volume of bytes on the wire
(4,213,456 against 4,215,712 — 2,256 bytes or 0.05 % apart, at the same rate
of 17.5 kB a second): the broken stream lost no byte on the wire, it
**corrupted** them.
(The two halves were not played with the same build: the half that is in order
is the stretch of 06:05:04 of the build of **this** phase — the three lines of
the log of the reader are in it, and they are in no other branch — and the
broken halves are the build of the session of the recording. The proof with the
same build on both sides is the A/B of this phase of the 3rd of November at
08:24 and 08:31.) **The A/B rests on the counters of the app and not on the log of
the server**: there is no copy of the log of the server in order for that window
(the oldest one on disk is the one of 09:56:38 of the session of the recording),
and the counters say whether a run is pure — the counters of the mixture of 06:13
froze at 06:15:49 (162 underruns, 21 events) while the bytes went on growing to
4,219,096, and the two halves of the A/B give 1 event and 0 underruns against 102
events, 1,042 underruns, 31 jumps, 5 reconnects and 26 firings of the rule of the
loop. The map of the server logs that are on disk is in §4.7 of the report — it is the output of the tool,
**fourteen windows and twenty-six copies** (the same copy stands in the folder of the workspace, in the
fork and in the worktree of the check of the merge) — and the question is a command of the workspace
now: `python scripts\map-server-logs.py --from 08:10:00 --to 08:45:00` answers "NO copy of the log of a
server holds the window", and `python scripts\map-server-logs.py --from 00:00:00 --to 23:59:59` names
every copy of the day.

**The rule was checked a third time with the build that was on the phone then**
(`f649c77e`), against the broken server of the session of the recording: the
rule fired **14 times, and every time because the output ran dry** — the
buffering of that run was 0.32 times a second, below the limit of the rule on
its own, so a rule that counted only the returns to the buffering state would
have stayed silent again. The stream was opened again 4 times, the delays grew
1,000 → 2,000 → 4,000 → 8,000 ms, the attempts were used up, and the app told
the user that it would try again later (`playback_loops=7`,
`audio_underruns=316`, 0 errors, 0 stalls).

**How long the app needs to notice that a stream is gone is bounded.** When
the socket is closed, the reader thread sees the end of the stream at once
and the first attempt of the reconnect follows after 1,000 ms. When the
tunnel of adb holds the socket open after the server on the host is gone,
the notice comes with the read timeout of **30 seconds**
(`StreamDeliveryPolicy.READ_TIMEOUT_SECONDS` = the 20 seconds of the longest
silence of a feed plus 10 seconds of headroom), and after that the ladder of
the attempts runs with 4 seconds of connect timeout each (1, 2, 4, 8 s). The
56 seconds that the session of the recording measured are 30 seconds of the
read timeout plus that ladder — not an app that does not notice.

**The buffer of the time shift survives a reconnect; the ring buffer of the
rewind does not.** The session of the recording measured the first one: the
buffer held 01:20 before the reconnect and 03:10 after it, the head of the
saved part is the head of the stream, and the file holds 3,800,538 bytes and
9,114 whole frames with the seconds of before the reconnect in it. The ring
buffer of the rewind belongs to the open connection and is gone with it; the
buffer of the time shift belongs to the station and stays.

**The build of this phase plays the stream of an Xtream server in order for
four minutes without an underrun.** The station "Xtream Radio 1" against the
server in order on the 3rd of November, 07:05:30 to 07:09:40, in one run:
**0** underruns, **1** rebuffering event of 2,567 ms, **0** jumps of the
position, **0** errors, **0** reconnects, **0** stalls, **1** live reader and
**4,215,712** bytes — the same bytes to the byte as the run of the phase of the
recording against the repaired server. The first attempt of that run was cut
short after 73 s by a stop that came from outside the app while the other
session was measuring on the same phone; the app gave the reader up and
closed the connection in 35 ms, and the run is kept as it was. The build that
the phase delivers (`0051cee9`) played the same station the same way on the
3rd of November at 08:24: **0** underruns, **1** rebuffering event of 2,584 ms,
**0** jumps, **0** errors, **0** reconnects, **0** stalls, **1** live reader,
**4,217,968** bytes and **96 %** of the wall clock rendered.

Against the broken server — the copy that cuts the payload of the packets into
184 bytes instead of 176 — the same build gives 162 underruns, 21 rebuffering
events and 7 jumps in the **78 s** that it had against that server, and the
rule of the phase opens the stream again three times and recovers every time.
**The symptom of the broken stream
varies from run to run**: the same build against the same broken server gave
**102** events, **31** jumps, **5** reconnects and **50 %** rendered in the run
of 08:31, with the bytes the same to the byte, while the build of the recording
gave 658–677 events in six runs and the **base** of the two branches gave
**654**. The gap between the two families of builds is between **6** and **8**
times — read on the runs of the same length: 88, 102 and 111 events of the build
of this phase in three pure runs of four minutes against 654 to 677 in seven runs
of the other family (654/111 = 5.9, 677/88 = 7.7) — and the numbers never touch
each other. The earlier "ten", which was the rate of the broken part of the mixed
run of 06:13, is not a number of the build: the same build counts 0.43 events a
second in a pure run of four minutes, and not the 0.27 of those 78 seconds.
**The counter of the gap is the rebuffering event, and the underruns
of the audio tell another story**: **1,042** with the build of this phase against
**1,216**, **1,237**, **1,264** and **1,292** with the build of the phase of
the recording — **a fifth to a third more** (1,264 against 1,042 and 1,292
against 955) and not six to eight times. The band of 955 to 1,292 holds for
every build, and the three runs of the merge and of the tree of the morning
stand at **1,145**, **964** and **1,057** underruns — all three inside the band
and below every number of the other family, whose lowest is **1,214**. The rule
of the loop does not make the broken stream whole; it makes the waits rarer and
the wall clock fuller (50 % against 43 %). The bytes of the broken stream
are the same to the byte as the bytes of the good stream: it corrupts them, it
does not lose them. The player is not the cause of it; the way the bytes come
in is the same in the two builds, and the difference is in the policy of the
player — the rule of the loop with the budget of the reconnects, the closing
of the stream that is left, the gate of the request, the type of the content
and the repair of the focus of the audio.
**And the attribution is closed: what bounds the storm is the recovery, and not
the closing of the stream that is left.** The base of the two branches has
neither the closing of the socket of the abandoned connection nor the rule of the
loop, and it is in the family of the storm — **654** events, **43 %** of the wall
clock rendered and **0** reconnects, measured by the session of the recording at
09:32 of the 3rd of November (`validation/phase4-recording/base-build-check-2026-11-03/`).
Between the two commits of this branch there is a window — the tip of the branch
was `510e4e82`, with the closing and without the rule — and the run of the night
before (2nd of November, 02:11) was made in that window and shows the symptom at
its worst: **1463** returns to the buffering state in the first minute and **9.2 to
9.6** a second afterwards. The rule of the loop is what asks for the recovery.
§8, item 11 of the report.

**And the clean test says it with the rest of the branch held still.** Three
builds of the tip of the branch (`8bd4349e`), each with **one line changed**
and each four minutes against the broken copy of the server on 8101: the rule
of the loop switched off gives **676** rebuffering events, **43.1 %** of the
wall clock rendered, **0** reconnects and **0** times the rule — the numbers
of the base (654 events, 43 %), so the close of the socket, the gate of the
request, the type of the content and the repair of the focus do not bound the
storm; the close of the socket switched off gives **102** events, **49.6 %**
rendered, **5** reconnects that all succeeded and **26** times the rule — the
numbers of the tip itself; and the rule **alone** — the release of the ring
buffer before a new stream and the close of the socket both off — gives
**97** events, **51.0 %** rendered, **5** reconnects and **30** times the rule:
the storm is bounded, a little better than the tip. **So the rule of the loop
is what bounds the storm and the two clean-ups are not.** What the clean-ups
are worth shows in the same run: with them off the phone holds **6** live
readers at the end instead of one and pulls **18,257,244** bytes off the wire
in the same four minutes instead of 4,221,728. The package of each build was
pulled out of the phone and hashed before its run; the files are in
`validation/phase5-reliability/clean-separation-2026-11-03/` of the workspace.

**And the counter of the clean test says the same.** The underruns of the three
cells are **1,261** (the rule of the loop off), **1,009** (the close of the
socket off) and **1,071** (the rule alone) — a fifth apart and inside the band
of 955 to 1,292 that the session of the recording read out of the runs of both
phases (its claim 40) — while their events are **676**, **102** and **97**.
What the rule changes is how often the player has to wait and how much of the
wall clock the audio fills, and not how often the decoder runs dry.

**The clean A/B of the session of the recording, with the file every number
comes from, and the answer in one line.** The session of the recording measured
its own build (`97f1d263`) with one build on both sides
(`validation/phase4-recording/clean-ab-2026-11-03/sessions/clean-ab-in-order.json`,
`clean-ab-broken.json`, `clean-ab-2-2026-11-03/sessions/clean-ab-2-in-order.json`,
`clean-ab-2-broken.json`): against the server in order **1** event, **0**
underruns, **0** jumps, 0 errors, 0 stalls, 0 reconnects, **96 %** rendered and
**1** reader; against the broken copy on 8101 **658** and **663** events,
**1,214** and **1,223** underruns, **38** and **39** jumps, 0 errors, 0 stalls,
**0** reconnects, **42 %** and **41 %** rendered and **1** reader.
**The merge brings the rule of the loop and nothing else**: against the stream
in order the two branches are the same, against the broken stream they are not
(658 and 663 events and 0 reconnects against 102 events and 5 reconnects with
26 times the rule), and the build of the merge gives **99** events, **5**
reconnects, 32 times the rule and **50 %** rendered (§4.9 of the report).

**And the storm is not a pile of leftover streams.** The file of the session of
the recording
(`validation/phase4-recording/storm-2026-11-03/connections-and-threads.txt`)
holds, while the build of the session of the recording (`97f1d263`) plays the
broken stream: **one** thread of the ring buffer and **three** established
connections to the broken copy, flat, from 07:21:56 to 07:23:01, with 0
reconnects and the reader counted at **1** in every one of the twelve
readings. The player opens the stream once and the extractor runs dry again
and again on that one stream. **The reader of a stream that is left behind is a
defect of the base, and it belongs to the change of the station and not to the
storm** — two different cases, and the base has both.

**The storm is the behaviour of the base, and the repair of it arrives with the
merge.** The phase of the recording put the base of the two branches
(`0209ef73`) on the phone: **654** events, 26,212 ms of buffering, **0**
reconnects, **43 %** of the wall clock rendered — the same as the build of the
recording phase (663 events, 42 %; 669 events and 43 % with the spool of the
time shift off). The recording code adds nothing to the storm. The tree that
the merge would produce (`9091e949`), built outside the workspace without
moving a branch, gave **105** events, 5 reconnects, 25 times the rule of the
loop and **50 %** rendered: the recording code does not get in the way of the
repair. What the difference between the two families of builds is, is not one
line — but on the path of a stream that cannot be played the rule of the loop
alone is the difference, and the clean test of §8.11 measures it.

**The key `proxySettings` of the file of the preferences is not a loss of
data, and no copy was restored by the scripts of this phase — but the outage
check of this phase did write the file.** Every copy of the file on the machine
was read: the only copy that ever held the key holds the dead proxy of the
outage check of this phase, and the full copies of the preferences of the user
(43 keys, 31.10.) never held it. A missing key means "no proxy" for the app:
`ProxySettings.fromPreferences()` reads the key with the default `""`, Gson
gives `null` back for it, and the app then talks to the network directly. The
file on the phone holds **ten** keys. The check of the outage wrote the file on
the 1st of November (the dead proxy in and out again), so the sentence that
nothing was written by the scripts of this phase was wrong; what it wrote were
the bytes the app had written, because the bytes went into the phone through
the stdin of the shell of adb, and its pty takes the CR away again on that way
(the measurement: `validation/phase5-reliability/prefs-pty-2026-11-03/`). The
app writes the file itself whenever it saves a setting or the directory of the
radio browser (on the 3rd of November at 03:55 and at 06:23), so the file does
change and a sentence that said that it "did not change afterwards" would be
wrong; what the hash of the evening proves is that the text of the file is the
text of the copy of 01:35. The tool that could have rolled the file back
(`scripts/check-directory-kept.py` of the workspace) was changed: the reading
and the writing of that file now stand in one place, `scripts/prefs_file.py`.

**One writer for the file of the preferences, and the merge is the moment to
make it one.** The phase of the recording has three writers of its own
(`scripts/set-timeshift.py`, `scripts/set-favourite-url.py`,
`scripts/set-station-everywhere.py`), and they were given the same rules:
pull with `adb exec-out … binary=True` without a redirection of the shell of
Windows, write on the phone with `cat FILE > FILE.tmp && mv FILE.tmp FILE`,
and read the file back before the app is allowed to start. Five writers of one
file in one folder is one writer too many; the four `set-*` scripts should
call `prefs_file.py` when the two branches are merged.

The suite of the app: **1299 cases in 155 classes, 0 failures, 3 skipped**.
The instrumented test of the car: **5 tests, OK**.

The build of the phase, run on the committed state:

```
classes=155 tests=1299 failures=0 errors=0 skipped=3
lint: 0 errors
RadioDroid-free-debug-DEV-0.86.912-morckx-f649c77e.apk   (17,532,947 bytes)
RadioDroid-play-debug-DEV-0.86.912-morckx-f649c77e.apk   (18,935,996 bytes)
```

The free flavour is the one that was measured on the phone (the 3rd of November, 05:25),
installed over the build before it with `adb install -r -d`, so the data of the
user stayed in place: 2309 stations, 34 favourites, 2286 imported, and the
file of the preferences is UTF-8 with its 10 keys.

**The package that the phase delivers was measured on the phone as well.** In
the window of the session of the recording (the 3rd of November, 10:35 to
10:55) the package of the deliverable (`0051cee9`) was installed over the
package that was on the phone — `adb install -r -d`, nothing uninstalled and
nothing cleared — and the `base.apk` that was pulled off the phone is byte for
byte the package of the deliverable (sha256 `dd1c21fe…`, installed at
10:37:03). With it, the reader of the station that is left behind behaves as
the report says: **one** thread of the ring buffer while a station plays,
**one** with **another number** after the change of the station, **none** after
the stop. The broken transport stream gives **88** rebuffering events,
**38** jumps of the position, **5** reconnects that all succeeded, 0 errors,
0 stalls and **48 %** of the wall clock rendered — the second sample of this
build on the broken stream (102 at 08:31, 88 now, and 111
measured by the session of the recording; the run of 06:13 is a **mixed** run
and is not a sample of four minutes). The data of the user was the same
before and after: 2,309 stations, 34 favourites, 2,286 imported, 323 rows of
the history and the ten keys of the file of the preferences.

The check found a defect of the tool of the workspace as well, and the reading
of this phase about it was wrong: the drawer of the app does not have two
layouts. **The five ids `nav_item_stations`, `nav_item_starred`,
`nav_item_history`, `nav_item_alarm` and `nav_item_settings` are the
navigation bar at the bottom of the app** — they lie at y=2200 of 2400 in
every state of the app, they never move, and they are in the dump with the
drawer closed and with it open; the rows of the drawer carry the id
`design_menu_item_text` (eleven rows, from "Stations" to "Settings") and they
are in the dump **only while the drawer is open**. The measurement of the
session of the recording on the phone says it, with the log of
`scripts/drawer-check.py` and two pictures
(`validation/phase4-recording/drawer-tool-check-2026-11-03/`, the claim 33 of
the results of that phase); the truth was in the workspace all along, in the
usability work of Phase 3. **The tool of this phase therefore said "the
drawer is open" in every state of the app**, and the scripts that open a list
of the app found the navigation bar at the bottom instead: it holds five of
the names of the drawer ("Stations", "Favorites", "History", "Alarm",
"Settings") and not the other six ("Add station", "Import", "Imported
Stations", "Near me", "Folders", "Search"), which is why the checks of this
phase worked for the history and would have failed for the search. The tool
tells the two apart now (`is_drawer_entry()`, `is_bottom_bar_item()`,
`is_app_chrome()`, `drawer_entries()`, `drawer_rows()`, `find_drawer_item()`,
`wake_screen()`), and the seven scripts ask the tool instead of knowing the
ids themselves. **No measurement of this phase depends on the way the list was
opened** — the reader check of §2.7 and the sessions of §4 are the same
whatever the way in. A tap on a screen that is asleep does nothing either:
the screen of this phone sleeps after 30 seconds, and the tool wakes it now.

**The rule of the base for the metadata of an icy stream loses the bytes of the audio, and this phase has checked it in the code and in a program of its own** (§4.9 of the report). The rule of the base skips the bytes of a metadata block with `canSkip` without lowering the count of the bytes that are still to be skipped, so a read of the connection that ends inside a metadata block costs the stream the bytes of the audio: in **216 of 300** cuts of the same stream the rule of the base loses bytes, and the rule of the stripper of the phase of the recording loses none. The rule of the base is in this branch as well, and the package that this phase delivers has it; the merge is what brings the fix. **The question is closed from both sides**: the phase of the recording answered it in its own phase with its own test (`IcyFrameStripperTest`) and its own measurement (§4.9 of its report) - the bytes of the nine stations of this phase are the same to the byte on four of them, **+9.6 %** on Classic Rewind and **+4.3 %** on SiriusXM Hits 1, the two streams that carry metadata blocks. **The storm on the broken transport stream is a different question**: a transport stream carries no icy metadata, so the stripper cannot be the cause of it, and the four lines that belong to it are the four of this phase (§8.11).

**The tree that the merge would produce** (`ca1be67e`, computed with `git merge-tree --write-tree`, unpacked outside the workspace and built there — no branch was moved, nothing was committed, no merge was done) **builds and its whole unit test suite is green: 167 classes, 1397 tests, 0 failures, 0 errors, 3 skipped**. Its first measurement on the stations that carry metadata blocks was **thrown away**: it collided with the window of the session of the recording, and the two failures of that check at 11:22:55 are very probably the result of the installation of this phase. It was measured again in the window of 12:32 to 12:41 of the 3rd of November — the paragraph below.

**The name is a name of a moment.** The tree of the merge moves with
the tips, and the two tips moved all day: this phase computed `ca1be67e`
in the morning, the session of the recording computed `8a978193` at
11:00. **At 15:25 on the 3rd of November the merge of the two tips is
`b112fdd3`** (`f85136bc` of this phase and `01435fb0` of the phase of the
recording), and its code of `app/` is byte for byte the code of the
prototype `558fe66d` — the package with sha256 `d3ed7574…`, 17,576,021
bytes, still on the disk of the workspace. The tree of 11:00
(`8a978193`) does not hold the repair of the buffer — `StreamFeedGate.java`
is not in it — and it has 170 test files against the 171 of the merge of
now. So "the tree that the merge would produce" names a moment and not a
build: the build of the merge of today is the one with the repair, and it
is the package with sha256 `d3ed7574…`.

**The tree that the merge would produce was measured on a station that carries metadata blocks** (§4.9 of the report). The package of the merged build that was on the phone — the prototype of the session of the recording (`f22712e3`) — holds the **same code** as the tree `ca1be67e` of this phase (`git diff ca1be67e f22712e3 -- app/` is empty), and this phase installed nothing for the measurement. On SiriusXM Hits 1 the tree gives **10,278,712 bytes in 231.2 s (44.4 kB/s) with 1 rebuffering event, 0 stalls, 0 errors, 0 jumps and 97 % rendered**, against 9,029,456 bytes in 240.2 s (37.6 kB/s) with the branch of this phase and 9,414,668 bytes in 240.2 s (39.2 kB/s) with the branch of the phase of the recording: the audio that the rule of the base throws away at every metadata block is kept. The two other stations were measured afterwards, in the window of 12:32 to 12:41 of the 3rd of November, with the prototype of the merge of the session of the recording (`558fe66d`, the tree of the merge with the repair of the buffer, sha256 `d3ed7574...`, byte for byte the package that was installed): **"Xtream Radio 1" gives 1 rebuffering event, 0 underruns, 0 reconnects, 0 jumps, 0 errors, 4,213,456 bytes and 96 % rendered with 1 reader** - and the log of the server holds one connection of 240 s for it - and **"Classic Rewind" gives 3 events, 26 errors, 1 reconnect that succeeded, 4,596,788 bytes and 94 % rendered**: the errors are the I/O of the internet host of that station, the app reconnected after 1,000 ms and carried on, as the build of the phase of the recording did on the same station. **The third station was measured with the code of the afternoon as well**, in the window of 16:54 that the session of the recording offered: SiriusXM Hits 1, the station that carries metadata blocks, gives **9,410,344 bytes in 240.0 s (39.2 kB/s), 1 rebuffering event of 4,348 ms, 0 underruns, 0 stalls, 0 errors, 0 reconnects, 0 jumps, 0 firings of the rule of the loop, one reader through the whole run and 96 % rendered**, with the metadata of two songs ("Boston" by STELLA LEFTY, "Lavender Haze" by Taylor Swift) — **+4.2 %** of bytes against the branch of this phase and **0.05 %** away from the branch of the session of the recording. **This phase installed nothing and changed no tunnel**: the build was already on the phone (`558fe66d`, installed 16:41:24), the tunnel stayed at **8099 → 8099**, and the app was stopped at the end. The number of the morning (44.4 kB/s) did not come again, and the repair of the mixed station cannot take bytes off the wire of a single station: the column of the bytes is a lower bound in every row. **The stripper explains the +4.3 % of the branch of the recording against the branch of this phase and not the extra +9.2 % of the tree of the morning against the branch of the recording** - `IcyFrameStripper` is in `97f1d263`, `ca1be67e`, `f22712e3`, `558fe66d` and the tree of the merge, and not in the base `0209ef73`, and the tree of the afternoon carries the stripper as well and reads 0.05 % away from the branch of the recording. Evidence: `validation/phase5-reliability/merged-tree-sessions/merged-siriusxm-hits-1-2.json` and `validation/phase5-reliability/phone-state-2026-11-03-1659/state.txt`.

**The build of a run is written in the file of the run.** The build of this
phase writes **four** lines into the log of the app when it gives up a stream
and the count of the rule of the loop into the metrics of the playback as
`playback_loops`; the build of the phase of the recording (`97f1d263`) and the
base (`0209ef73`) write neither (`git grep -c 'playback_loops' <rev> --
app/src/main/java` gives 1 for `f649c77e` and `0051cee9` and no line for the
other two). The verdict of every file of the night of the 3rd of November is
read out of the file itself: the runs of 06:02, of 06:13, of 07:05, of 08:24
and of 08:31 carry the markers of this phase, the run of 07:18:38 and the
broken half of the session of the recording carry neither — so the **676** and
the **677** events of the broken stream are the numbers of the build of the
session of the recording, and the stretch of 06:05 is a run of the build of
this phase, whatever script wrote the file. **Two files of the morning cannot
be named** (the runs of 04:17 and of 04:39 carry no `playback_loops` in the
metrics of the playback, and the trace of the reader is not judged in them),
so their rows in the table of §4 are runs of the phone and not runs of a named
build (§4.7 of the report).

**What a capture can and cannot prove: the presence of a line is a proof, the
absence of a line is not.** A capture holds what the log of the device still
has, the buffer of the device rotates, and the script of the session keeps
only the first 400 lines of the app — so the end of a run, where the app gives
up the stream and writes the lines of the reader, is often not in the file.
The field of the metrics is the exception that holds: the app writes the
numbers of the playback as a map of keys, and `playback_loops` is one of them
in every build of this branch after 02:29 of the 3rd of November, so **its
absence in a metrics line that is in the file is a proof that the app was not
such a build** — the line is there, the key is not. The session of the
recording found the rule on the line of the buffer of the time shift (§4.10 of
the report of the phase of the recording) and this phase has taken it over.
**The hash in the resources of a package names the commit that was built, and
not the tip of the branch of the hour** (`app/build.gradle` writes
`git rev-parse --short HEAD`), so the attributions of this phase are of runs
that came after the commit they name: `bcc5d7e3` at 02:29:03, `f649c77e` at
05:23:51 and `0051cee9` at 08:19:41.

**The cross-check of the merge is in the file.** The file of the storm of the
build of the merge (the process 22420 of the 3rd of November, 12:53:40) carries
the **four** lines of the reader of this phase and the field `playback_loops`:
the merge holds the code of this phase, and the file says so rather than an
inference about the tree. `git grep` says the same — the four lines are in
`f649c77e`, in `0051cee9` and in `558fe66d`, and in no commit of the branch of
the session of the recording. A stream that ends leaves **four** lines, not
three, and the count is a count of whole lines.

**The search of the app does not work on the merged build.** The session of the
recording found it (§4.19 of the report of the phase of the recording): the
search of the app failed twice on that build — the two runs of the morning died
on "could not open the search" — while the list of the history, which the app
wrote itself, finds the station in a moment and does not restart the app. **The
runs of the merged build use the history and not the search** (`--list History
--match exact`), and that is how the numbers of §4.9 of the report were taken.
It is a defect of the merged tree that the owner has to know about before the
package goes on the phone of the user.

> **Corrected at 20:49 of the 3rd of November: the cause was the tool, not the
> merged tree, and the search was measured on the merged build afterwards.**
> `is_drawer_entry()` of `scripts/ui.py` took the five buttons of the navigation
> bar for the rows of the drawer, so `open_drawer()` returned True without
> opening anything and `find_drawer_item()` found a button that does not carry
> the name "Search". The tool tells the two apart since the commit `96ea71e` of
> 14:14:02. **The search of the app was measured on the merged build at
> 20:49: the search opens, the field of the search is there, the row of the
> station is found** — the package on the phone was the merged build `558fe66d`
> (17,576,021 bytes, sha256 `d3ed7574…`, installed at 20:00:35, the commit read
> out of its resources). The evidence is in
> `validation/phase5-reliability/merged-search-check-2026-11-03/` and the
> measurement is §4.11 of the report of the phase. The runs of the merged build
> use the history because of the tool of the measurement, and not because of a
> defect of the tree.

**What the reader of the station that is left behind can still reach.** The
check of the merged build of the session of the recording found on the 3rd of
November a clip of the time shift that carried two stations. **The A/B of the
repair of the mixed station is measured**: the clip of the new station after the
change holds 4,017,619 bytes and **496 ms** of audio without the repair — its
frames break at 7,923 bytes — and 2,436,531 bytes and **152,633 ms** of whole
frames with it (§2.7 of the report). The cause is the
reader of the old stream: it lives in a thread of its own, and the listener of
the old stream is still attached when the station changes. **The symptom needs
the buffer of the time shift, and this branch has none** (`git ls-tree
feature/phase5-playback-reliability -- app/src/main/java | grep -i timeshift`
gives nothing). **The cause is in this branch as well**, and its consequence is
the recording: `playRemote()` of this branch does not stop the recording at the
change of the station, and the bytes of the old stream go to the listener of
the recording. The window is short here — the reader of the old station is gone
7 ms after the change — but it is not zero. The branch of the recording stops
the recording and retires the source of the old stream before the buffer is
emptied, and the merge has both halves in that order (§2.7 of the report).

Report: [the results of the phase](validation/phase5-reliability/RESULTS.md).
Evidence: [the report of the phase](../validation/phase5-reliability/RADIO_RELIABILITY_RESULTS.md).

**What came from the session of the recording after this phase wrote its
record.** Three things, and what this phase checked of each of them.

* **The size of the change of the player.** Between the base (`0209ef73`) and
  the tip of this branch (`639b17ea`) the player is **seven** files under
  `players/exoplayer/` and two more under `players/` — nine files, **+634**
  lines and **-15** — and with `service/PlayerService.java` ten files on the
  path of the playback (+651 / -17). The whole branch is **22** files of Java
  and **+1,776** lines.
  `git -C radiodroid-modern diff --numstat 0209ef73 639b17ea -- app/src/main/java`
  is the command. §2.2 of the report.
* **The price of the spool of the time shift.** With the spool on: **663**
  events and **24,286 ms** of buffering; with it off: **669** events and
  **21,143 ms**. The events move by **six**, inside the spread of the family
  of that build (654 to 677 events in six runs) — so the spool is not the
  cause of the storm. **It is a note for the merge**, and the owner of the
  merge should have it. §4.9 of the report.
* **One writer for the file of the preferences.** The session of the recording
  put every writer of the file behind one script (`scripts/prefs_file.py`,
  the commit `779d094` of the workspace): the read is byte-exact (`exec-out`)
  and the pull reads it the same way. **The list was checked against the
  scripts of the workspace and it is right, with two additions**:
  `check-directory-kept.py` and `prefs-file-restore.py` write the file as
  well, so the count is **seven** and not five; `set-station-url.py` writes
  the database and nothing else. §7.2 and §7.7 of the report.
* **The run of 08:31 and the run of 08:35:52 are one run** — the file
  `sessions/xtream-radio-1-broken-fixed-build.json`, **102** events, **1,042**
  underruns, **5** reconnects and **50 %** rendered. Both sides name it that
  way now.
* **The build of the run of the night of the 1st of November is known, and its
  file is not**: `510e4e82`, the tip between the close of the socket
  (`2224b9e6`) and the rule of the loop (`bcc5d7e3`), and the tip at the
  moment of the run (the next commit after it is `e3fb2472` of the 2nd of
  November at 23:20, after the run). That run (**1,463**
  returns to the buffering state in the first minute) is the worst of the
  symptom that was ever measured, and it is the one run of it whose file is
  not in the workspace. §2.5.1 of the report.
* **The tip of the branch of the recording builds from scratch and is green**:
  **1,348** tests in **161** suites with 0 failures, 0 errors and 3 skipped,
  the lint with **0** errors, and the two packages carry the hash of the tip
  in their resources. The commit that keeps the merge free of a conflict
  (`32ecda40`) moves one member and reorders one import, and changes **no
  behaviour**. A note for the merge — the merge, the merged build and the pass
  of the tests on the merged tree stay with the owner. §4.9 of the report.
* **The check of the reader of the station that is left behind, on the
  delivered package, on the phone** (the window of the 3rd of November, 16:31
  to 16:33): one thread of the ring buffer while the first station plays, one
  thread 8 s and 30 s after the change of the station — and it is a thread
  with **another number**, so the reader of the old station is gone — and zero
  after the stop of the playback; the old connection is closed by the app and
  the old reader is finished **6 ms** after the change. **The claim 15 of the
  session of the recording needs no correction.** §2.7 of the report.
* **The tree of the afternoon has run its own suite — the piece the merge was
  missing.** The two branches do not hold the same classes (**158** test files
  in the branch of this phase, **164** in the branch of the session of the
  recording, **171** in the tree of the merge), so the tests of the tree are
  the only answer to that question. The tree was built and tested in the
  worktree `merged-check-worktree` (detached at `558fe66d`, the code of the
  tree of the merge): **BUILD SUCCESSFUL in 1m 22s**, the unit tests **168
  suites, 1,401 tests, 0 failures, 0 errors, 3 skipped**, the lint **0 errors**
  (919 warnings and one hint), and the packages of the tree were not touched
  by the run. The evidence is in
  `validation/phase5-reliability/merged-tree-tests-2026-11-03/`. The
  measurement of the stations with metadata blocks is the measurement of the
  **code of the morning** (`ca1be67e`), and the code of the afternoon is the
  code of `558fe66d`, which was measured on the phone at 12:32 to 12:41 and
  again at 16:54. §4.9 of the report.
* **The third station with the code of the afternoon: SiriusXM Hits 1.** The
  window of 16:54 that the session of the recording offered was used for the
  station that carries metadata blocks, and **this phase installed nothing and
  changed no tunnel**: the merged build with the repair of the buffer
  (`558fe66d`) was already on the phone, the tunnel stayed at **8099 → 8099**,
  and the app was stopped at the end of the window. The station gives
  **9,410,344 bytes in 240.0 s (39.2 kB/s), 1 rebuffering event of 4,348 ms,
  0 underruns, 0 stalls, 0 errors, 0 reconnects, 0 jumps, 0 firings of the
  rule of the loop, one reader through the whole run and 96 % rendered**,
  with the metadata of two songs — **+4.2 %** of bytes against the branch of
  this phase and **0.05 %** away from the branch of the session of the
  recording. The number of the morning (44.4 kB/s) did not come again, and the
  repair of the mixed station cannot take bytes off the wire of a single
  station: the column of the bytes is a lower bound in every row. **The phone
  has moved on since that hand-back**: the session of the recording took it at
  **17:07:27** for its own turn (the tunnel at **8099 → 8101**), and the state
  that this phase handed back is the state of **17:02**. §4.9 of the
  report.
* **The control of the four stations: Phish Radio, with the code of the tree
  that the merge writes.** The session of the recording named four stations for
  the window of 14:27; three of them are measured with the code of the afternoon
  (SiriusXM Hits 1 at 16:54, Classic Rewind and Xtream Radio 1 at 12:32 to
  12:41) and the fourth — a station that carries no metadata of the ice — was
  measured now with the same build. The station reads **5,806,707 bytes in 240.1 s
  (24.2 kB/s)**, with 1 rebuffering event of 865 ms, 0 stalls, 0 errors, 0
  reconnects, 0 jumps, 0 underruns, one reader through the whole run and **98.3 %**
  rendered — **the same number of bytes to the byte** as the run of the 1st of
  November with the branch of this phase. **The merge changes nothing on a station
  that carries no metadata blocks.** The witness of the server that is in order stands beside the run of
  12:32: **one** connection on the path of the station, 12:32:47 to 12:36:47, 240 s, 184 answers - the app
  did not open the stream a second time in the four minutes (§4.9 of the report).
  The package of the tree that the merge writes
  was installed over the deliverable of this phase for the window (nothing
  uninstalled, nothing cleared) and the deliverable was put back at the end: the
  app is stopped, the tunnel is at **8099 → 8099**, **8099** is the pid **45660**,
  and the data of the user is untouched. §4.9 of the report.
* **The clean test on the tree of the merge: the rule of the loop is what
  bounds the storm there as well.** The two windows of the 3rd of November, 19:26
  to 19:37 and 19:55 to 20:03, put the tree of the merge (`558fe66d`) on the
  phone with one line changed per build (the package pulled off the phone and
  hashed before every run) and played the station "Xtream Radio 1" against the
  broken copy of the server for four minutes. With the **rule of the loop
  switched off** the merged code falls into the storm as well: **674** events of
  buffering, **1,207** underruns, **43.8 %** of the wall clock rendered, **0**
  reconnects and **0** times the rule — against the 99 to 105 events and the
  50 % of the merged tip itself. With the **close of the socket switched off**
  the merged code stays the tip: **91** events, **1,007** underruns, **5**
  reconnects that all succeeded, **27** times the rule of the loop and **50.1 %**
  rendered — the numbers of the tip (88 to 111 events, 1,042 to 1,045
  underruns, 48 % to 50.4 %) and of the branch of this phase without the close
  (102 events, 1,009 underruns, 49.6 %). So the attribution is the same on the
  merged tree: **the rule of the loop is what bounds the storm, and the close of
  the socket is not**. The merge takes the storm away neither by itself nor by
  replacing the rule of the loop — a note for the owner of the merge. The second
  cell of the first window was served by a foreign server on the port 8101 and
  is void; the cell was run again on a free port, and the tool of the cell now
  refuses a port that is not free and proves afterwards that the broken copy of
  the server served the session. The hand-back left the package of the session
  of the recording on the phone byte for byte (sha256 `d3ed7574…`), the app
  stopped, the tunnel at **8099 → 8099**, **8099** the pid **45660**, and the
  data of the user untouched. §4.10 of the report.


---

## Phase 26 — The integration of the recording phase and the reliability phase (2026-11-03 / 2026-11-04) ✅

The task of this phase: integrate the two closed phases — the recording and
the time shift (phase 24) and the reliability of the playback (phase 25) —
validate the combined application on a real device, settle the question of
the pre recording that phase 24 could not settle, verify the recording and
the metadata of a stream together, and write a report of readiness for the
release. **No feature was added: the only change of the code is the merge
itself.**

### 26.1 The merge

| | |
|---|---|
| the branch | `integration/phase4-phase5-2026-11-03` |
| the commit of the merge | `1e7c7a5a8e5c8a66d91ee6d6ae975f83d4eb070a` |
| the parents | `e29f4b93` (phase 24) and `3d942d44` (phase 25) |
| the tree | `1e0c90c666f4520f9b85beb3fc1343ea546d70e7` |
| the tree of `app/` | `d369c768b8608bd1ea84082e49129597ef774eb9` |
| the evidence | `validation/phase26-final-integration/` |

The tree of `app/` of the merge is the tree of `app/` of the reference tree
`558fe66d`, the tree that was measured on the phone in the windows of the
3rd of November:

```
git rev-parse '558fe66d:app'   ->  d369c768b8608bd1ea84082e49129597ef774eb9
git rev-parse '1e7c7a5a:app'   ->  d369c768b8608bd1ea84082e49129597ef774eb9
```

Seventeen paths differ between the tree of the merge and the reference tree:
the tracker of this file, the evidence of phase 24 and the evidence of
phase 25. **Not one line of the code of the app differs** — the product code
of the merge is byte for byte the code that was measured.

The only conflict of the merge was this tracker, and it was settled as the
**union** of the two sections of the phases, so that neither phase loses a
line of its own record. The reference tree `558fe66d` is a prototype on a
line of its own, so the identity between it and the merge is the identity of
the **tree**, not of the history.

### 26.2 The build and the tests

The build was made from the commit of the merge, so that the package carries
the commit of the merge in it:

```
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' clean \
    ':app:testFreeDebugUnitTest' ':app:lintFreeDebug' \
    ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain'
```

**BUILD SUCCESSFUL in 59 s**, 98 tasks executed, **168 suites with 1 401
tests, 0 failures, 0 errors, 3 skipped**, and the lint with **920 issues and
0 errors** (919 warnings and one hint).

The packages of the merge:

| the flavour | the file | the size | the sha256 |
|---|---|---|---|
| free | `RadioDroid-free-debug-DEV-0.86.912-morckx-1e7c7a5a.apk` | 17 576 013 B | `fba881c65c2b53c4d4af352fed2b7b6b9e2ce3a3c3247bf950562bd8708bbb3a` |
| play | `RadioDroid-play-debug-DEV-0.86.912-morckx-1e7c7a5a.apk` | 18 978 761 B | `a7f021182e898d3d457e5c051a858b3fa450fb5c21e7e71c1aa22a5619326c4d` |

The `base.apk` of the package that was on the phone has the sha256 of the
free package, and the resource `GIT_HASH` of the app says `1e7c7a5a`.

### 26.3 The checks on the phone

The sweep of the screens — the search, the favourites, the imported stations,
the folders, the player, the small player, the notification, the media
session — ended with **0 checks failed**. The other checks of the phase:

| the check | the result |
|---|---|
| the change of the station during the playback | one reader before, one reader after, **none** after the stop — the reader of the old stream is gone before the next station is opened |
| the focus of the audio | `FOCUS_LOSS_TRANSIENT` → *"Pause for a moment: the player stays alive"* → the reader of the ring buffer stays **1** → the playback continues at the same place → `AUDIO_BECOMING_NOISY` is received |
| the recovery after an interruption of the connection | *"The stream failed and there is no network. Waiting for the network."* → *"The stream is opened again"* → the player plays again |
| the metadata of an icy stream | the app takes the title and the artist apart: `title=My Name Is Prince artist=Prince` |
| the metadata of xmplaylist | `METADATA_DISCOVERY source=third-party proof=third-party-name`, and the session then shows `title=Coming Up Roses artist=Harry Styles` |
| a station whose stream says nothing | the session shows the name of the station and **no song** — no song of an outside service takes the place of a missing one |

**A defect of the tool of the workspace was found by these checks**: the
`logcat -c` of the phone does not clear the log, so the tool read the lines
of the station before it as the lines of the station after it. The app was
right and the tool was wrong. The tool now tells the lines of a station
apart by their time.

### 26.4 The question of the pre recording, settled

Phase 24 measured about six seconds of extra material with a setting of ten
seconds, and its own log says why: the reading of the screen of the player
paused the playback, and **the pause empties the ring buffer**. The copy is
bounded by the bytes that the ring buffer still holds.

The procedure of this phase reads **nothing** of the screen between the
moment the ring buffer is full and the moment the recording stops: the size
of the file is read by the phone itself, in a loop that runs on the phone.
The copy is written into the file in one piece, so the size of the file
**jumps** by the whole of it, and the jump is the copy in bytes. The audio
of a mpeg layer 3 file at 128 kbit/s runs at 15 966 bytes per second
(417 bytes and 26.1224 ms a frame), and the measurement is exact:

| the setting | the copy | the audio of the copy | the file | the whole frames | the decoder |
|---|---|---|---|---|---|
| 0 s | 0 bytes | 0 ms | 1 949 058 B, 122 096 ms | yes | no error |
| 10 s | 175 912 B | **11 019 ms** | 657 192 B, 41 168 ms | yes | no error |
| 20 s | 320 673 B | **20 088 ms** | 827 745 B, 51 853 ms | yes | no error |

**The answer: the setting of ten seconds does what it says, and it puts
between ten and eleven seconds in front of the recording.** The copy begins
at the beginning of an audio segment of the stream, so that the metadata of
the stream can still be found while the bytes are read
(`RingBufferDataSource.copyRecentAudioBytes`), and the segment of the stream
of the workspace is 16 000 bytes long. The six seconds of the old measurement
were the ring buffer that the reading of the screen had emptied.

### 26.5 The recording and the metadata of a stream together

A copy of the stream server of the workspace was added
(`scripts/stream-server-changing-metadata.py`, port 8105, its own tunnel)
that sends the same audio in the same pace, but with the name of the song
changed **every second**. The station was added through the screen of the
app itself. A recording of 100 seconds against that station:

* the file holds **whole frames from the first byte to the last**, and the
  bytes of the file are the audio of the stream byte for byte — the metadata
  of the stream is in no place of the file,
* the log holds **108 lines** of the media session and **108 different songs**
  during the recording, and every line carries a title and an artist of its
  own (`title='Track 006' artist='Artist 006'`),
* the row of the media store says `album=Recordings` — the folder — and
  `artist=<unknown>`: **the name of the station is in no field of the
  recording**,
* the name of the file carries the artist and the title of the song:
  `Artist 006 - Track 006 (2026-11-04_00-08-07).mp3`,
* the file holds 1 138 ms more than the wall clock of the recording: the
  player had already received that audio when the recording began,
* the first line of the session comes 450 ms after the beginning of the
  recording, and 102 of the lines lie inside the time of the recording.

The first run of this check found a defect in the **mock of the workspace**:
the mock sent the same block of 16 000 bytes again and again, so that the
block ended in the middle of a frame, and the recording wrote exactly what
the stream sent. The mock was corrected, and the second run holds whole
frames. **A mock of the workspace has to be checked against a real stream
before it is used to measure something.**

### 26.6 The data of the user

The data of the user was read before and after the phase:

| | the fingerprint of the beginning | the fingerprint of the end |
|---|---|---|
| the stations | 2 309 | **2 309** |
| the favourites | 34 | **34** |
| the imported | 2 286 | **2 286** |
| the digest of the stations | `bc049ddea7c0c66f` | **`bc049ddea7c0c66f`** |
| the folders | 0 | **0** |
| the digest of the folders | `e3b0c44298fc1c14` | **`e3b0c44298fc1c14`** |
| the rows of the history | 341 | 118 |

**The stations, the favourites, the imported stations and the folders of the
user are exactly as they were.** The file of the preferences is **not** byte
for byte the file of the beginning, and the reason is the app itself: it
writes the default values of its settings into the file when the screen of
the settings is opened, and the checks of the phase opened it. The file
holds 35 keys more. **No key of the user was lost**, the two lists of the
user are the same (40 favourites, 14 stations played last), and the one key
that this phase wrote by hand — the setting of the pre recording — was taken
out again.

**The rows of the history are not the same, and this is a loss.** The table
of the history holds at most 1 000 rows (`TrackHistoryEntry.
MAX_HISTORY_ITEMS_IN_TABLE`) and the app prunes the oldest rows when there
are more. The app writes a row for every song that plays, and the station
of the test of this phase changes its song **every second** — so the checks
wrote 997 rows for that one station and **the app pushed 226 rows of the
user out of the table**. The copy of the database in the cache of the app
(the backup of the tables of the user of the 31st of October) still held 115
rows; they were put back (`scripts/repair-history-from-backup.py`) and the
rows of the test station were taken out. **The 226 rows that are between the
backup and the beginning of the phase are gone, and there is no copy of them
in the workspace.** The lesson: a station of a test whose song changes every
second fills the history of the user, and the limit of that table is a thing
that a check of the metadata has to know about.

### 26.7 What is left

1. **The storm on the broken transport stream is smaller, but it is there.**
   The merge takes the storm of the broken copy of "Xtream Radio 1" down by
   a factor of six to eight (654 to 677 events against 99, 102 and 105), but
   964 to 1 145 underruns remain. The broken copy corrupts the bytes on the
   wire; the merge cannot repair them.
2. **The pre recording is the setting plus up to one metadata interval.**
3. **A recording is not the wall clock** — it holds the audio that the player
   had already received, and a recording that is stopped can end in the
   middle of a frame.
4. **The screen of the player cannot be read while the playback runs** — a
   station that changes its song every second writes the screen every second,
   and a screen that is written never comes to rest.
5. **The rows of the history of the user**: 226 rows were pushed out of the
   table by the app itself, 115 of them were put back from the backup of the
   31st of October, and 226 are lost (§26.6).
6. Only the **free flavour** was measured on the phone; the play flavour was
   built and hashed, but not installed.

### 26.8 The next milestone

**Scheduled recording on the phone alone**: a recording that runs at a time
that the user names, with the audio saved on the phone, the metadata of the
song synchronized with it, the playback of the recording without a network,
and a list of the tracks of a recording that can be walked through. No
recording on a server, no cloud, no recording on a desktop and no
synchronization between devices.

This phase prepares it and does not begin it. The three things that the
milestone needs and that this phase has measured:

1. the recording writes the audio of the stream without the metadata of the
   stream in its body, and the file is whole,
2. the metadata of the stream arrives with the time of the system, and the
   recording carries the time of its start, so that the song that plays at
   a place of the recording can be found afterwards,
3. the name of the file of a recording carries the artist and the title of
   the song, and the name of the station is in no field of it.

What the milestone has to build: a recording that runs for hours needs a
list of the songs of the recording with the time of each of them, and the
metadata of a stream is only as good as the stream that sends it.

## Phase 27 — The scheduled recording: the data safety of the checks and the reliability of the recording (2026-11-04) ✅

The evidence of the phase is in `validation/phase6-scheduled-recording/`:
[`RESULTS.md`](validation/phase6-scheduled-recording/RESULTS.md) holds the
commands and the results of every claim, and
[`PHASE6_FINAL_RESULTS.md`](validation/phase6-scheduled-recording/PHASE6_FINAL_RESULTS.md)
holds the table of what is done and what is not.

The folder is called `phase6-scheduled-recording` after the task that the
phase answered; the number of the phase in this document is 27, because the
phases of the fork were counted to 26 by the integration of the recording
phase and the reliability phase.

The commits of the phase are `9246f3b5`, `a3f3329b` and `0a8137b6`.

### 27.1 The data of the user is safe again

A check of the workspace writes into the app of the phone, and the database
of the app is the database of the user. On the 3rd of November 2026 a check
wrote about a thousand rows of a synthetic history into it, and the app
pushed 226 rows of the real history out of the table (§26.6).

The app works now in a **second file** when the marker of the checks is
there (`files/the_database_of_the_checks`), and the decision is in a class
of its own without Android (`database/DatabaseSelection.java`), so that it
can be checked in a unit test. The checks of the workspace can therefore
never write into the data of the user.

The server of the test changed the name of the song in **every** block of
metadata, and a block of metadata comes every second. The name changes now
every three minutes — the length of a song — and the length can be given
with `--song-seconds` or with `STREAM_SONG_SECONDS`.

The tools of the checks write through a temporary name and a rename, read
the copy back and compare it with the original, and stop with an error when
they cannot do what they were asked. Two of them did not work at all before
(`push-db.py` and `remove-test-stations.py` stopped with an
`AttributeError`); both work now and both have a dry run.

**The backup of the tables of the user is never a scratch space any more.**
`scripts/verify-backup.py` copies it out of the phone, proves that the copy
is the same file with the size and with the hash, and writes the copy
outside the app and outside the repository. The backup is 305 989 bytes with
the hash `c6c7c1f2f37a58e016f8d3288ae895a2eb1fd6a65a2a682dfc060422bf7ed783`,
the same before and after the phase.

### 27.2 A tool that told a lie

The tool that reads the database of the phone left the write ahead log of
an earlier run in the folder of its copy and never wrote over it, because
the log of the phone was empty. SQLite applies the frames of the log that
lies next to a database to that database, so the log of the run of the 3rd of
November was applied to the file of the 4th of November and a schedule that
had been deleted came back. The tool reported a schedule of the recording
that fires every day at 02:07, and the row was taken for a fact.

**The database of the phone holds no schedule at all.** The tool empties
its folder before every run now, and it names the tables as they are called
in the database.

### 27.3 The recording of a schedule no longer dies silently

Three defects of the code are closed:

1. **The flag `inProgress` was never cleared** when the service of a
   recording was killed. Every schedule of the user was then put back every
   five minutes and never recorded again. The flag is cleared when the app
   starts, when the phone was started and when the time of the phone
   changed.
2. **The service returned `START_STICKY`** and promised in its own
   documentation that the recording would go on when the system starts it
   again. A sticky restart brings no intent back. The service asks now for
   `START_REDELIVER_INTENT` and takes the recording up where it stopped.
3. **The app fell back to an inexact alarm** when it may not set exact
   alarms, and Android 12 refused the service in the background with an
   exception that nobody saw. The app uses the alarm of the alarm clock of
   the system now — the same way that the alarm clock of the app does — and
   a recording that the system refuses is written into the schedule as a
   failure.

The user sees more as well: a recording that is stopped with the button of
the notification has a result of its own, the name of the file of the
recording is kept in the schedule, the name that the user gave to the
programme is in the name of the file, and the screen says that a recording
runs at the moment.

### 27.4 The database of the app has a version 6, and it has run on the phone

The version 6 adds the table `scheduled_recording_runs` — the history of
the firings of the schedules — and touches nothing else.

The migration was checked three ways before the build went on the phone:

* a new test of the machine (`MigrationChainTest`) builds the schema of the
  version 1 out of the schema that the room exported, runs every migration
  of the app on it in a real SQLite and compares the result with the schema
  that the room exported for the version 6 — with the rows of the user in it;
* a test of the phone (`MigrationTest`) runs the same chain and opens the
  upgraded file with the room itself — **8 tests, all green**;
* `scripts/dry-run-migration.py` runs the statements of the migration on a
  copy of the database of the phone, read only, and compares the copy with
  the schema of the room.

After that the build went on the phone and the database of the user made the
migration itself:

| | before | after |
|---|---|---|
| the version of the schema | 5 | **6** |
| the identity of the room | `d7f0ba70d596fbdd60aa51e876041792` | **`7e15df5b9b010b8e8dd5b0c78c165509`** |
| the integrity | ok | **ok** |
| the stations | 2 309 | **2 309** |
| the folders | 52 | **52** |
| the rows of the history | 118 | **118** |

The test of the phone ran with the app in the database of the checks, and
the database of the user was not touched by the test: it stayed at the
version 5 with the same rows while the test ran.

### 27.5 What is left

1. **The recording has no timeline of the songs.** The metadata of the
   station is read by the capture and thrown away. There is no list of the
   songs on the screen, none in the file and nothing to export. The
   arithmetic of a timeline and of its alignment is in the tree
   (`ExternalSongTimeline`, `ExternalTimelineAligner`,
   `ExternalTimingVerifier`, `AudioSongBoundaryDetector`); the wiring is
   not.
2. **The screen of the schedules shows no list of the firings.** The table
   is there and every firing is written into it; the screen is not built.
3. **The Ibero target was not measured again** in this phase. The framework
   of the discovery is in the tree; the evidence of the Ibero stations is in
   `validation/generalized-discovery/`.
4. **The lint of the build crashes in the tool itself**, after the analysis
   has finished with **0 errors**. The crash was checked on the tree
   without the changes of this phase and happens there in the same way.
5. **The recording has no wake lock.** The effect on a recording of hours
   was not measured.

---

## 28. The day of the data of the user: the accident with the favourites, and the lists in a file of their own

The first run of the whole suite of the phone ran against the database of the
user, and the tests of the screen cleared the favourites and the history of
the user. The rows of the database were not touched, but the lists of the
stations live in the **preferences** of the app, and those were emptied
there. The copy of the radio browser was replaced by the stations of the mock
server of the check.

The data of the user came back from the copy of the hand-back of phase 26,
which was in the workspace the whole time. The copy was checked against the
copy of the database of the user **before** anything was written: all the 34
favourites that the database held at the hand-back are in the list of the
copy. With LF at the end of its lines the copy is 1 146 929 bytes, which is
exactly the size that the hand-back recorded. The state of the hand-back was
checked afterwards on the screen of the phone: all the 40 entries of the list
are there, and the database holds the 34 favourites.

### 28.1 The lists of the stations are in a file of their own while the checks run

The second file of the database was not enough: the favourites of the user
and the stations that were played last live in the preferences of the app.
While the checks of the workspace run, the lists of the stations now live in
a file of their own, `radiodroid_stations_of_the_checks`, and the
preferences of the app are not touched.

The decision is in `DatabaseSelection`, so that the marker of the checks is
read in one place only and can be checked in a unit test, and
`StationSaveManager` opens the file.

### 28.2 The app deleted the marker of the checks itself

The first attempt did not hold, and the reason is worth writing down.
`ActivityMain` empties the files of the app at the start - they are the
scratch space of the app - and **the marker of the checks was one of the
files that were deleted**. The app went back to the database and to the
preferences of the user in the middle of the run: the managers that were made
at the start of the app had already read the marker, and the screen of the
radio browser, which was opened later, did not find it any more.

The marker is not scratch any more (`DatabaseSelection.isScratchOfTheApp`).

### 28.3 Two crashes of the app that the run of the suite found

* `ItemAdapterStation.notifyChangedByStationUuid` read the list of the
  screen twice - once for the length and once for the station. The list is
  put in place again while the screen is alive, and a list that is read twice
  can be of one length in the check and of another length in the access:
  `IndexOutOfBoundsException`. The place of the station is now looked up in
  `StationListLookup`, a class without Android.
* The adapter of the screen held the **live** list of the manager of the
  favourites and of the history. That list is changed in place when a station
  is added, and the recycler was told nothing of it: "Inconsistency detected.
  Invalid view holder adapter position". The adapter keeps a copy now.

A third crash is **not** fixed: the notification of the list while the
recycler is laying out. It takes the run of the whole suite with it, and it
is written down in `validation/phase6-scheduled-recording/RESULTS.md` §11.6.

### 28.4 The state of the user after the run of the whole suite

| | before the run | after the run |
|---|---|---|
| the stations of the database | 2 309 | **2 309** |
| the folders of the database | 52 | **52** |
| the rows of the history | 118 | **118** |
| the stations with `favourite=1` | 34 | **34** |
| the favourites of the preferences | 40 | **40** |
| the history of the preferences | 14 | **14** |
| the copy of the radio browser | 1 000 stations | **1 000 stations** |

The whole suite of the phone: 66 tests, **34 green, 32 failed**. The tests
that failed want the data of the user or the network, and they cannot be
green while the checks are kept away from the data of the user. The list of
the failures and the reason of each of them is in
`validation/phase6-scheduled-recording/RESULTS.md` §11.4.

### 28.5 What is left

1. **The crash of the rotation of the screen** - the notification of the list
   while the recycler is laying out. It takes the run of the suite with it.
2. **The tests of the screen want the data of the user.** They cannot be
   green while the checks are kept away from it.
3. **The recording has no timeline of the songs on the screen**, the screen
   of the schedules shows no list of the firings, the Ibero target was not
   measured again, the lint of the build crashes in the tool itself, and the
   recording has no wake lock. These five are the ones of §27.5, and they are
   still open.

---

## 29. The turning of the screen, the checks that touch nothing, and the songs of a recording (2026-11-05)

The evidence of the phase is in `validation/phase7-recording-timeline/`:
[`PHASE7_FINAL_RESULTS.md`](validation/phase7-recording-timeline/PHASE7_FINAL_RESULTS.md)
holds the story of the phase, and the workspace holds the commands and the
results in `validation/phase7-recording-timeline/RESULTS.md`.

The commits of the phase are `6d15f471`, `d418b7f6` and `b80510db`.

### 29.1 The two crashes of the turning of the screen are gone

The first crash was the **wrong thread**: the list of the history was changed
by the thread of the checks of the workspace, and the observers of the list
went straight into the recycler of the screen. The rule that decides on which
thread the observers of a list are called now lives in one place,
`utils/UiDelivery.java`, and both the managers of the stations and the
manager of the recordings use it.

The second crash was the **row that was not in the list any more**: the list
of the screen had become shorter while a row was open, and the recycler was
told about a place behind the end of the list.
`StationListLookup.mayBeNotified()` says now which rows may be told about a
change.

The list of a manager belonged to nobody: the screens read the list of the
manager itself while the manager changed it. `station/StationListOwner.java`
holds the list with a lock around it and hands out copies. The screens of
the history and of the favourites take their observer out **before** they let
go of their view and take it in **after** the view is there.

### 29.2 The checks of the workspace cannot touch the data of the user

The marker that says "the checks run" was put in place by the scripts of the
workspace, and the orchestrator of the tests clears the data of the app after
every test: the marker was gone with it, and the app went back to the
database of the user in the middle of the run. **The runner of the tests puts
the marker there itself now**, before the app starts, and it stops the run
when the marker cannot be put in place.

The settings of the app are the choices of the user, and the app writes into
them while it starts. They live in a file of their own while the checks run
(`utils/AppPreferences.java`), and the screen of the settings tells the
library of AndroidX which file is to be used.

The checks that wanted the data of the user now put the data there
themselves (`tests/utils/CheckFixtures.java`): four stations, three of them
favourites, two of them imported, two folders, the genres and the history.
The check of the language of the app makes the instance of Lingver once and
changes the language afterwards, and a language that the system of the phone
cannot show is **skipped** instead of passing without having done anything.
The check of the real stations of the internet carries the mark `LiveNetwork`
and is left out of the hermetic run.

### 29.3 The songs of a recording are shown in the app

The app wrote the list of the songs of a recording as a cue sheet next to
the recording, and there was no screen that showed it. The screen of the songs
is in the app now (`ui/ActivityRecordingTimeline.java`), with its own strings
file and its own layouts, and a tap on a song goes to the place where the
song begins.

The moments were the moments of the clock of the phone. The clock counts the
seconds that a stream that broke is missing from the file, and the file does
not have them. The place of a song in the file is kept while the recording
runs, and the time of a song is taken from the frames of the file
(`recording/AudioFrameTiming.java`).

The file of the recording carries a tag that names it
(`recording/Id3v2Tag.java`), and the name and the length of the recording go
into the collection of the media of the system. **The audio itself is not
touched: every byte of the broadcast of the station stays in the file.**

The recording had no lock on the processor of the phone. The service takes a
lock of `PARTIAL_WAKE_LOCK` while the recording runs and lets it go of it
when the recording ends.

### 29.4 Ibero 90.9 was measured again

`http://noasrv.caster.fm:10182/live`, Icecast 2.4.0-kh9, 128 kbit/s, 44100 Hz,
`icy-metaint: 16000` (one second of audio between two blocks of the
metadata), the uncertainty of a song **483.7 ms** — and **no name of a song
at all**: the first block carries `StreamTitle=''` and every other block is
empty. A recording of Ibero 90.9 therefore has no list of the songs, and the
app must not invent any.

Radio Paradise (`http://stream.radioparadise.com/mp3-128`) was measured as
well: 3 songs in 120 s with their places to the half of a block.

### 29.5 The state of the tests

| | before | after |
|---|---|---|
| the tests of the unit | 1466 | **1525** (59 more), 0 failed, 3 skipped |
| the lint of the build | 0 errors, the tool crashes at the end | **0 errors**, BUILD SUCCESSFUL |
| the checks of the phone | 66 tests, 34 green, **32 failed** | not run in this phase — see §29.6 |

### 29.6 What is left

1. **The instrumented suite was not run against the phone.** The phone is
   shared state and a turn of the phone has to be announced before it
   begins. No turn was announced in this session, so the 32 checks that
   failed are fixed in the code but **not proven on a device**.
2. **There are no screenshots of the screen of the songs.** The screen was
   not opened on a phone.
3. **The screen of the schedules shows no list of the firings.** It was not
   touched in this phase.
4. **A recording of an hour with the screen off was not measured.** The lock
   of the processor is in the code and is let go of when the recording ends.
5. **The name of the song is in the cue sheet and in the screen of the app,
   and not in the tag of the file.** The tag is written in front of the audio
   before the recording begins, and a file in the collection of the media of
   the system cannot be changed afterwards: writing the names of the songs
   into the file would mean writing the whole file a second time, and that
   would put the recording at risk.

## December 2026 implementation

Saved favorites no longer take deletion status from incomplete directory replies.
Manual stream overrides retain station identity and are used when existing
schedules fire. Custom source-only metadata, opt-in Suzuki Recognition (SRM),
and a Views-based Expressive refresh are in the Free and Play debug APKs.
The disposable emulator and the hardware gaps are recorded with the build and
regression results. [December evidence](validation/december-2026/RESULTS.md)

## Artwork and Material 3 refresh — 2026-12-19

Verified album artwork now flows through the playback session, Now Playing,
the mini-player, track history, and recording timelines. KEXP, CHIRP, and
KCRW use exact stream-to-metadata mappings. The refreshed player and denser
station list run on Material 3 Expressive. See the
[build and emulator evidence](validation/artwork-refresh/RESULTS.md).

## Real-phone QA — 2026-12-19

The isolated `qa` flavor (`net.programmierecke.radiodroid2.qa`) was verified on
the user's moto g power 5G (2024), Android 15 arm64-v8a, without touching the
production package or its data (prefs/metadata bindings/database SHA-256
unchanged). Verified: Material 3 Expressive light/dark UI and `sw600dp`
navigation rail; real CHIRP custom metadata and artwork; deleted-station
repair; Last.fm + ListenBrainz scrobbling to a mock server with matching
timestamps and no duplicates; real ARM64 SRM confirmation ("Seasons" by Neil
Halstead) including screen-off continuation; screen-off recording capture; and
a real `RTC_WAKEUP` scheduled recording firing on time with MP3 + corrected
`MM:SS:FF` cue sidecar and timeline display.

Real-phone QA found and fixed: the `sw600dp` DrawerLayout MeasureSpec crash,
API-26 `Matcher.group(String)` lint failure (minSdk 23), MediaStore sidecar
storage and `.cue.txt` naming, duplicate timeline rows from repeated tags, cue
time formatting, and Material 3 Expressive dialog / time-picker theme crashes.

Final build: `testFreeDebugUnitTest` / `testQaDebugUnitTest` 1560 tests,
0 failed (3 skipped); `lintFreeDebug` / `lintQaDebug` 0 errors; free, play and
qa debug APKs built. Full logs, screenshots and check scripts:
[real-phone RESULTS](validation/december-2026-real-phone/RESULTS.md).
Not verified: real Last.fm/ListenBrainz accounts (no credentials), a real
Android Auto head unit, battery-delta over a long screen-off session, and the
instrumented suite on the phone.

## Final acceptance — 2026-12-19

The 0.86.913-morckx release candidate is version code 109, rebuilt from local
commit `01886c6b`. Final acceptance covered the revised Material 3 player and
lists (phone shots re-checked in light and dark; no UI code changes needed),
the bundled ScrobbleRadio catalogue (final parser 50 of 56 live snapshots
accepted; CHMA now-playing mapping, decimal/scientific epoch timestamps and
long-song duration leases fixed; WHSN XML verified via its dedicated parser),
a real-phone recording with consecutive SRM matches, Android Auto Desktop Head
Unit browse + five-minute playback + head-unit pause/play (PASS), and a signed
in-place upgrade rehearsal on a disposable emulator. Final build: Free and QA
each 1,566 unit tests, 0 failures, 3 skipped; lint 0 errors; all five app
variants and QA instrumentation APK built. The production package stayed at
v108 with unchanged hashes and was never overwritten; local debug/QA APKs use
the same debug certificate as the phone's installed production APK, while
release outputs remain unsigned and the Play upload key is unavailable. Real
Last.fm/ListenBrainz credentials do not exist here, so real account submission
stays unverified. See the
[final acceptance evidence](validation/final-acceptance/RESULTS.md).

## Portable backup milestone — 2026-12-20

The portable backup milestone adds the local backup format, encrypted optional
credentials, duplicate-free merge restoration, automatic local copies with
retention, settings export/share/import UI, and regression tests. Physical QA
migrated a byte-verified archive from the Motorola phone to the BOOX Page:
wrong-passphrase failure atomicity, custom metadata endpoint preservation,
encrypted fake scrobbling credentials, timed song history, schedules, folders
and duplicate prevention all passed on-device. The system share sheet showed
`radiodroid-backup.rdbackup` with LocalSend present. Device QA exposed and
fixed two real startup/runtime defects: WorkManager initialization in
`Application.onCreate` and dynamic-shortcut crashes when ONYX/user state has
disabled the launcher component. Final verification: 1,591 unit tests, 0
failures, 3 skipped; lint and the free/play debug builds successful. Recorded audio
bytes remain explicitly deferred; see
[portable backup evidence](validation/portable-backup/RESULTS.md).

### Portable backup storage regression — fixed 2026-12-20

A real user backup exposed one post-commit device regression: BOOX external
app storage can reject `FileDescriptor.sync()` with `SyncFailedException`, so
the pre-restore safety copy could not be written there and the restore aborted
before changing anything. The durability sync is now best-effort while the
write, close and atomic rename remain mandatory. The exact supplied archive
then imported successfully in the isolated QA package: 12 favourites, 23
unique listening-history entries, 177 stations, 3 folders, 288 unique timed
songs and 51 settings. Final verification stayed green: 1,591 unit tests, 0
failures, 3 skipped; lint and free/play builds successful. Details are in
[the portable backup evidence](validation/portable-backup/RESULTS.md#9-post-commit-regression-found-with-a-real-user-backup--fixed).

---

## Phase 28 - The Radio Archives, the desktop recognition tap and the rename (2026-12-22/23) **✅ verified**

**Depends on:** the phases 25-27 · **Risk**: medium · **Effort**: large

The Archives section, on Android and on the desktop, with the two fixes
that the work uncovered and the rename of the recognition.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 28.1 | **The Archives section**: the directory (WFMU, KEXP, KALX, WXYC, WUVT, the Internet Archive collections, genres), the search over the historical broadcasts, a random vintage broadcast, continue listening, favourites and remembered positions | **Done** | alidation/december-2026-archives/RESULTS.md §1, rchives-hub.png |
| 28.2 | **Three working connectors**, fixture-tested against real answers: the Internet Archive (search + item), WFMU (directory, MP3 feeds, `listen.m3u`, playlist pages), KEXP (streaming archive, shows/hosts/programs, plays) | **Done** | pp/src/test/resources/archives/, InternetArchiveJsonTest, WfmuHtmlTest, KexpArchiveJsonTest |
| 28.3 | **The playlist carries the songs' real times**: WFMU's "Approx. start time" column (with the station's own jump links) and KEXP's airdates become places in the audio; a song without a time is listed but cannot be jumped to, and the screen says why | **Done and verified on the phone** | walk §5b: tapped 3:21, 	argetMs=201000, the position followed |
| 28.4 | **Play, pause, seek, resume, favourite** on a real broadcast, with the progress remembered in the database (version 7, hand-written migration 6→7) | **Done and verified on the phone** | walk §4-§7:  :10 / 3:06:16 → paused → resumed at 3:48 |
| 28.5 | **Recognition on archive audio**: the same tap, provider and confirmation as live radio, armed when the source documents no songs | **Done** — windows verified on the device (window=ready samples=576000 rate=48000); the two confirmed real songs of this phase came from the desktop pipeline of the same code | RESULTS §4 |
| 28.6 | **The rename**: every user-facing "Suzuki Recognition"/"SRM" is **Recognition Mode**; keys, modes and saved settings unchanged, no migration | **Done and verified on the phone** | walk §9c1/§10 |
| 28.7 | **Nothing existing broke** | **Done** | 212 suites / 1644 tests / 0 failures, lint 0 errors, free/play/qa APKs |
| 28.8 | **The walk on the phone** (QA package only, the user's package untouched) | **Done: DONE, exit 0** | device_archives_check.py, 16 screenshots |

### What the work found and fixed

* **KEXP hour chunk selection**: the endpoint answers for a timestamp
  with the chunk that contains it, which at a boundary can be the chunk
  that is ending; the connector asks at the middle of the hour first and
  falls back toward the start, and rejects a `sg-url` of JSON `null`
  (the JSON reader of Android turns such a null into the text `"null"`).
* **The QA package's preferences** held `<int>` values in two
  string-typed settings from an earlier phase's check; the settings
  screen crashed when opened. Repaired in the QA package only.
* **A playing screen could not be read by `uiautomator`**: the show
  screen now writes the position and the seek bar only when the shown
  value changes (whole seconds) - fewer relayouts, a quieter screen for a
  screen reader - and the driver retries the dump patiently.

### Honest limits

The captures of the Internet Archive name no songs - the app says so
instead of inventing a playlist, and the recognition is the source for
those when it confirms. KEXP chunks have gaps; the connector refuses
honestly when the archive holds nothing for an hour. `stream_only`
recordings are streamed from the archive's own servers; the app offers no
download and keeps no copy. Android Auto does not carry the Archives
tree this phase. The desktop screens were verified headless through the
backend the screens call plus screenshots of the running packaged app.

## Phase 29 - Folders for the favourites, built from what the stations say (2026-12-23) **done**

The favourites folders screen gained a **"Create from…"** button next
to "New folder": it files the favourites that are in no folder into
folders built from one fact of the stations - their **genres**, their
**country** or their **language**. The rules live in one plain class,
`station/AutoFolders.java`, which the desktop port runs word for word.

| # | Item | State | Evidence |
|---|------|-------|----------|
| 29.1 | The planner: first tag wins, spelling variants merge, no empty folders, sorted proposals, deterministic ids, reuse of an existing root with the same name | **Done, both platforms, same file** | AutoFoldersTest 9/0 on Android and desktop |
| 29.2 | The button and the menu on the phone (Genre / Location / Language) | **Done** | strings_folders.xml, fragment_folders.xml, `FragmentFolders` |
| 29.3 | The button and the menu on the desktop | **Done, compiled** | `UiActions.createFoldersFrom`, `DesktopBackend`, FoldersScreen |
| 29.4 | On the device (QA package): create, file, and a second run that creates nothing | **Done: verified on `ZD222N4S4K`** | validation/december-2026-auto-folders/RESULTS.md + 3 screenshots |
| 29.5 | Nothing existing broke | **Done** | 213 suites / 1653 tests / 0 failures, lint 0 errors, free/play/qa APKs |

Rules of the workspace that shaped it: rule 13 (the planner is plain
Java; lint caught `List.sort` on minSdk 23, moved to
`Collections.sort`), rule 12 (id and name-key decisions live in
`AutoFolders`, both UIs ask it), rule 14 (the strings are in
`strings_folders.xml`, the screen's own file), rule 16 (the run
touched only the QA package; the marker file keeps the checks in the
database of the checks).

Honest limits: the device run exercised the **genre** axis (the starred
stations carried genres); location and language are covered by the same
code path and the unit tests, not by a separate device run. The desktop
Compose screen was compiled and the shared planner tested there; no
click-through automation on this host.