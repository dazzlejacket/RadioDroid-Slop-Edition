# AGENTS.md — RadioDroid (modern workspace)

Guidance for humans and AI agents working in this repository.

## What this repository is

RadioDroid is an internet-radio client for Android, licensed **GPL-3.0**.
This workspace is a modernized fork:

| Role              | Repository                        | Remote name in this repo |
|-------------------|-----------------------------------|---------------------------|
| Base / origin     | `github.com/morckx/RadioDroid`     | `origin`                  |
| Original upstream | `github.com/segler-alex/RadioDroid`| `upstream`                |
| Feature donor     | `github.com/xueshi86/RadioDroid`  | *not added yet* (ports go in `vendor/xueshi86-port/`) |

`upstream` is kept as a second remote so upstream fixes stay mergeable.
`main` tracks `origin/master` (morckx). Do **not** force-push over either
remote and do not rewrite published history.

## Ground rules

1. **GPL-3.0 and attribution are mandatory.** Keep `LICENCE`. Keep the
   upstream attribution in `README.md`. Any code ported from another fork must
   record its origin in the commit message and in the file header.
2. **Never change `applicationId`.** It is `net.programmierecke.radiodroid2`
   and must stay that way so existing installs can upgrade in place.
3. **No `jcenter` / `bintray`.** Those repositories are dead. The only
   allowed repositories are `google()`, `mavenCentral()`, `gradlePluginPortal()`
   and `https://jitpack.io`.
4. **No retired repository in the build.** Never add a dependency hosted on a
   fork that is no longer maintained.
5. **Media3 first.** Playback goes through `androidx.media3` (ExoPlayer +
   MediaSession). Do not add `android.media.MediaPlayer` or a raw
   `MediaSession` where Media3 already provides the feature. The existing
   `ExoPlayerWrapper` / ring-buffer implementation is the playback engine —
   do not rewrite it.
6. **Preserve the UX.** Do not remove, rename or re-key user-facing settings,
   strings or preferences. `settings_*` keys in `res/xml/preferences.xml` are
   persisted on users' devices. A new key may be added when a setting is
   needed. The key `settings_retry_delay` keeps its key and its title; since
   2026-10-26 it is the base delay of the automatic reconnection, and
   `settings_retry_max_delay` is the longest wait between two attempts.
7. **No secrets.** No API keys, tokens or passwords in the repository. The
   Last.fm key is read from the build config, not hard-coded.
8. **Target SDK policy.** `compileSdk` / `targetSdk` are **37**. When a new
   Android release arrives, bump `compileSdk` and `targetSdk` together in
   `app/build.gradle`, keep `minSdk` at 23 unless there is a concrete reason,
   and re-run the whole test suite. `targetSdk` ≥ 35 is mandatory for Google
   Play updates.
9. **Behaviour changes need a test.** Add or extend a unit test in
   `app/src/test/` for every logic change. Espresso tests live in
   `app/src/androidTest/`.
10. **Do not claim device verification** unless a build was actually installed
    and exercised on a device or emulator. Say "not verified on device" when
    it was not.
11. **Never switch the destructive fallback back on.** The database is at
    version 4 and every step has a hand written migration in
    `database/Migrations.java`. `fallbackToDestructiveMigration()` would drop
    the track history of the user on the next upgrade - a schema change
    without a migration has to fail loudly instead. The exported schemas live
    in `app/schemas/` and are committed, because the migration test validates
    against them.
12. **One decision, one place.** When a decision can be taken in more than one
    place, it is taken in exactly one class and the other places ask it. The
    retry decision lives in `players/exoplayer/ReconnectController`, the
    naming of a recorded file in `recording/RecordingFileNaming`, the rules
    of the import in `importing/M3uImportParser` and `importing/StationImporter`,
    the rules that turn the text of a station into a song and an artist in
    `station/live/metadata/TrackMetadataNormalizer`, and the finding of the
    channel of a SiriusXM station in
    `station/live/metadata/xmplaylist/XmPlaylistChannelResolver`. A second
    watchdog that competes with the first one is a bug, not a feature.
13. **Keep the logic out of the Android classes.** Anything that can be
    decided without Android belongs in a plain class without an Android
    dependency, so it can be checked in a unit test. The rule of the app
    (minSdk 23) also applies: `Map.getOrDefault`, `List.sort` and other
    methods of API 24 need a guard or a different way of writing it.
14. **One strings file per new screen.** A new screen puts its strings into
    its own file under `app/src/main/res/values/` (`strings_folders.xml`,
    `strings_search.xml`, `strings_near_me.xml`, `strings_lyrics.xml`,
    `strings_widget.xml`, `strings_recording.xml`, `strings_playback.xml`,
    `strings_imported.xml`). That keeps the big translation files of the app
    untouched and makes the screen easy to remove again.
15. **One retry budget, one owner.** `players/exoplayer/ReconnectController`
    owns the decision to open a broken stream again and the attempt budget.
    The load error policy of the player (`CustomLoadErrorHandlingPolicy`) must
    not decide a retry of its own and must not spend an attempt of the
    controller: a progressive live stream is never retried in place, because
    Media3 restarts its extractor and throws the buffered audio away. The rule
    lives in `players/exoplayer/InPlaceRetryPolicy`, the end of a live stream
    is recognised by `players/exoplayer/LiveStreamState`, and both are plain
    Java, so they can be checked in a unit test.
16. **A check of the workspace never writes into the data of the user.** The
    marker file `files/the_database_of_the_checks` in the sandbox of the app
    says that the checks of the workspace run. While it is there, the app
    works in the **database of the checks**
    (`radio_droid_database_check`) **and in a file of the lists of the
    checks** (`radiodroid_stations_of_the_checks` in the preferences), so
    that neither the rows nor the favourites, the history and the copy of the
    radio browser of the user are touched. The decision is in
    `database/DatabaseSelection`, and the marker is read in that one place
    only. The marker is **not scratch**: `ActivityMain` empties the files of
    the app at the start, and the marker has to survive that. A run of the
    checks without the marker empties the favourites of the user - the tests
    of the screen clear them on purpose.

## Toolchain

JDK **17** (Temurin 17.0.20.1+1), Gradle **9.7.1**, AGP **9.4.0**,
compileSdk/targetSdk **37**, minSdk **23**, Media3 **1.11.0**.

Full details: [`docs/BUILD.md`](docs/BUILD.md).

## Build and test commands

```powershell
# one-time per clone: writes local.properties (git-ignored)
scripts\setup-local.ps1

# debug APKs
scripts\build-local.ps1 :app:assembleFreeDebug
scripts\build-local.ps1 :app:assemblePlayDebug

# unit tests (JUnit 5 via the Jupiter engine, JUnit 4 kept alive by the
# vintage engine)
scripts\build-local.ps1 :app:testFreeDebugUnitTest

# lint (the build aborts on lint errors: `lint { abortOnError true }`)
scripts\build-local.ps1 :app:lintFreeDebug

# instrumented tests - needs a connected device/emulator
scripts\build-local.ps1 :app:connectedFreeDebugAndroidTest
```

All commands accept extra Gradle arguments, e.g.
`scripts\build-local.ps1 :app:assembleFreeDebug --no-daemon`.

APK output locations:

```
app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-<version>-<gitHash>.apk
app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-<version>-<gitHash>.apk
```

## Code conventions

* The codebase is **Java** (170 files under `app/src/main`) with a small
  Kotlin minority (3 files). Keep new code in Java unless there is a clear
  reason to use Kotlin; do not rewrite Java files as Kotlin.
* 4-space indentation, no tabs. Existing brace style: braces on the same line.
* Package layout follows the feature area:
  `alarm/`, `cast/`, `data/`, `database/`, `history/`, `interfaces/`,
  `players/`, `playlist/`, `proxy/`, `recording/`, `service/`, `station/`,
  `utils/`, `views/`.
* `station/live/metadata/` holds the metadata pipeline (ICY, ID3, Last.fm,
  TTS lyrics). `players/exoplayer/` holds the Media3 wrapper and the ring
  buffer.
* **The song and the artist are made once.** `station/live/metadata/TrackMetadataNormalizer`
  turns the text of a station into the name of the song, the name of the artist
  and the information about a concert. It is plain Java without any Android
  dependency, so it can be checked in a unit test. `PlayerService` calls it once
  and gives the result to the notification, to the media session, to the
  screens, to the scrobbler and to the history. Do not split a title a second
  time somewhere else, and do not put the name of the station into the artist.
* Network code goes through the shared `HttpClient` / OkHttp instances; do not
  create new `HttpURLConnection` stacks.
* Images go through Glide (5.0.9) with the OkHttp integration.
* UI is XML + ViewBinding (`buildFeatures { viewBinding true }`).
* Logging uses `AppLog` (`net.programmierecke.radiodroid2.logging.AppLog`) with a
  per-class `TAG` constant. It is a drop-in for `android.util.Log`: every line
  still goes to logcat, and it is kept in a ring buffer as well, so the log
  can be read inside the app under Settings → Diagnostics. Do not use
  `android.util.Log` directly, or the line stays out of the in-app log.
  The parts of the logging that carry logic (the ring buffer, the filter and
  the setting) are plain Java in the same package, so they can be checked in
  a unit test.
* **Nothing secret reaches the log.** Every line that is written goes through
  `logging/LogRedactor`, which takes the user name and the password out of a
  URL, reduces a stream address to the host and hides the keys and the tokens.
  A structured summary of an operation is written with
  `logging/Diagnostics.summary(tag, what, values)`; it writes one line, the
  keys are sorted, and the values are redacted.
* Resources: user-visible strings in `res/values/strings.xml` and the
  translated `res/values-<lang>/strings.xml` folders. Never hard-code a
  user-visible string in Java.

## Git workflow

* One logical change per commit; the commit message explains *why*.
* Phase boundaries are commit boundaries: Phase 0, Phase 1 and Phase 2 each
  end with a commit.
* Branches: `main` for the integration line, `feature/<item>` for a single
  roadmap item, `vendor/xueshi86-port/` with one commit per ported package.
* Do **not** push and do **not** open pull requests from this workspace
  without an explicit instruction.

## Current phase tracker

See [`PROJECT_STATUS.md`](PROJECT_STATUS.md) for what is done, what is in
flight and what is explicitly out of scope. It carries the tracker of the
phases 0–3 and the tracker of the eight implementation stages.

The ported code of the feature donor lives in `vendor/xueshi86-port/` - see
[`vendor/xueshi86-port/README.md`](vendor/xueshi86-port/README.md) for what was
ported and what was deliberately left out. Every ported file carries a header
that names the original author.

## Validation evidence

Phase results, build logs and the list of verified/unverified claims live in
[`validation/modernization/RESULTS.md`](validation/modernization/RESULTS.md).
The last entry (§ 6) covers the phase that wired the features of the stages
into the app.
