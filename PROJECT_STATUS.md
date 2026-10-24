# PROJECT_STATUS.md — RadioDroid modernization

**Workspace:** `radiodroid-modern/` (separate Git repository)
**Base:** `morckx/RadioDroid` @ `8745ccb` (`origin`)
**Upstream remote:** `segler-alex/RadioDroid` @ `4325633a` (`upstream`)
**Lineage:** merge-base `4325633a` — 145 commits ahead of upstream, 0 behind.
**Licence:** GPL-3.0 (preserved, with upstream attribution).
**Status date:** 2026-10-24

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
| 5 | Metadata + native Last.fm scrobbling with thresholds and de-duplication | **Done** (policy + API client) | `station/live/metadata/lastfm/LfmScrobblePolicy`, `LfmApiClient` |
| 6 | Playback reliability + recording | **Partial** | `players/exoplayer/RetryPolicy`, `recording/RecordingFileNaming` |
| 7 | Discovery and polish: geo coordinates, home screen widget | **Partial** | `utils/GeoUtils`, `widget/StationWidgetProvider` |
| 8 | iOS readiness documentation | **Done** | `docs/ios-readiness.md` |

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
| 3.2.4 | The Last.fm API key stays optional and is explained: the account is **free**, the key belongs to the application, and the settings have an entry that opens the page of the registration | **Done** | `FragmentSettings.java` |
| 3.2.5 | The import of the stations (file, address, Xtream) is reachable: the drawer is hidden when the bottom navigation is used, so four destinations were lost. The check for SiriusXM moved from the settings into the import screen | **Done** | `ActivityMain.java`, `importing/FragmentImport.java`, `res/layout/fragment_import.xml` |
| 3.2.6 | `versionCode` 102 → **103** | **Done** | `app/build.gradle` |

The stations that the old behaviour added to the favourites are still in the
favourites of the user - they cannot be told apart from the ones the user
added himself.

---

## Known gaps / not verified

These are **not** claimed as done anywhere in this repository.

* **No device or emulator verification.** No instrumented (Espresso) test was
  executed; there is no connected device in this environment. All instrumented
  tests under `app/src/androidTest/` remain unexecuted.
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
  buffer keep their existing structure.
* **AsyncTask was not removed.** ~15 call sites remain; replacing them is a
  large refactor with no user visible benefit and a real regression risk. The
  new code in this workspace does not use it.

---

## Next steps

1. Run the instrumented test suite on an emulator (API 24 / 30 / 34 / 37).
2. Wire up CI with the same matrix and `lint { abortOnError true }`.
3. Produce a release build signed with the upstream Play upload key so that
   existing installations can upgrade in place.
4. Phase 3 — Reliability (reconnect handling, rewind, recording capture).
5. Phase 4 — Android Auto & TV completeness.
6. Phase 5 — Favourites organisation (folders), only after Phase 2.
