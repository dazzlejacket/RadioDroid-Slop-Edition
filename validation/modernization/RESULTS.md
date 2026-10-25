# RadioDroid Modernization — Results

**Execution date:** 2026-10-24
**Workspace:** `radiodroid-modern/` (separate Git repository, forked from `morckx/RadioDroid`)
**Base commit:** `8745ccb` (morckx HEAD)
**Upstream remote:** `segler-alex/RadioDroid` @ `4325633a`
**Input audit:** [`validation/radiodroid-audit/`](../radiodroid-audit/) — FINDINGS, FORK_COMPARISON, FEATURE_MATRIX, ROADMAP

This file records **what was actually executed and observed**. Every "Done"
entry is backed by a command that ran in this environment. Everything that was
*not* verified is listed explicitly under
[Not verified](#not-verified--not-claimed).

---

## 0. Environment

| Component | Version / path |
|-----------|----------------|
| OS | Windows 11 (10.0.26300 x64) |
| JDK | Eclipse Temurin **17.0.20.1+1** — `C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1` |
| Gradle | **9.7.1** (wrapper, `gradle/wrapper/gradle-wrapper.properties`) |
| AGP | **9.4.0** (`com.android.tools.build:gradle:9.4.0`) |
| Android SDK | `C:\Users\grego\.pipecast-tools\android-sdk` — platforms 33/35/36/37.0, build-tools 30.0.3/35.0.0/36.0.0/36.1.0/37.0.0 |
| aapt2 | `build-tools/36.1.0/aapt2.exe` |
| apksigner | `build-tools/36.1.0/apksigner.bat` |
| compileSdk / targetSdk / minSdk | 37 / 37 / 23 |
| Media3 | 1.11.0 |

---

## 1. Phase 0 — Foundation

### 1.1 Separate modern workspace from morckx HEAD

```
$ git clone https://github.com/morckx/RadioDroid.git radiodroid-modern
$ git remote add upstream https://github.com/segler-alex/RadioDroid.git
$ git fetch upstream --tags
```

| Check | Result |
|-------|--------|
| `git remote -v` | `origin → morckx/RadioDroid`, `upstream → segler-alex/RadioDroid` |
| `git merge-base HEAD upstream/master` | `4325633ab3eb9e1f7f3afb19d281cc0e89bf1c9d` — identical to the upstream clone in the parent workspace |
| `git rev-list --left-right --count upstream/master...HEAD` | `0  145` → **0 behind, 145 ahead** — a clean descendant, no history rewritten or dropped |
| Branch renamed | `master` → `main` (`git branch -m master main`) |
| `LICENCE` | GPL-3.0, unchanged from upstream |
| `README.md` attribution | preserved, unchanged |

The parent workspace (`C:\Users\grego\Documents\Codex Projects\RadioDroid`)
remains the pristine `segler-alex/RadioDroid` clone at `4325633a`, untouched.

### 1.2 applicationId / signing / versionCode

```
$ aapt2 dump badging app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.905-morckx-8745ccb.apk
package: name='net.programmierecke.radiodroid2' versionCode='101' versionName='0.86.905-morckx'
          compileSdkVersion='37'
minSdkVersion:'23'
targetSdkVersion:'37'
```

| Item | Upstream `segler-alex` | This workspace | Verdict |
|------|------------------------|----------------|---------|
| `applicationId` | `net.programmierecke.radiodroid2` | `net.programmierecke.radiodroid2` | **preserved** |
| `versionCode` | 96 | **101** | higher → satisfies the in-place-upgrade ordering rule |
| `versionName` | 0.86 | 0.86.905-morckx | — |
| `targetSdk` | 33 | **37** | Play-eligible |
| Debug signing cert | n/a | `CN=Android Debug`, SHA-256 `6b30c5da…de12cd` | **local debug key** |

```
$ apksigner verify --print-certs <apk>
Signer #1 certificate DN: C=US, O=Android, CN=Android Debug
Signer #1 certificate SHA-256 digest: 6b30c5dafd271f57407ab383ec098d3c523e79e9ba4b1b6c80a462bcd3de12cd
```

> **Upgrade compatibility — stated precisely.**
> The `versionCode` is high enough for an in-place upgrade, but Android refuses
> to replace an installed app whose signing certificate differs. The certificate
> above is the machine-local Android debug key (the keystore
> `~/.android/debug.keystore` was created on 2026-10-24 during this run); it is
> **not** the upstream Play upload key. **Therefore the APKs built here cannot
> upgrade an existing Play Store installation.** Producing an upgrade-capable
> release requires the upstream Play upload key (or Play App Signing with the
> same key set), which is not available in this environment.
> No claim of in-place upgrade for existing installs is made anywhere.

### 1.3 Reproducible debug builds

```
$ gradlew --no-daemon :app:assembleFreeDebug :app:assemblePlayDebug
BUILD SUCCESSFUL in 1m 29s
80 actionable tasks: 80 executed
```

Artifacts:

| Variant | Path | Size |
|---------|------|------|
| Free debug | `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.905-morckx-8745ccb.apk` | 16 633 007 B |
| Play debug | `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.905-morckx-8745ccb.apk` | 18 023 050 B |

Full transcript: [`build-logs/phase0-baseline-build.log`](../../build-logs/phase0-baseline-build.log).

### 1.4 Toolchain pinned & documented

* `scripts/setup-local.ps1` — auto-detects the Android SDK and a JDK 17, writes
  the git-ignored `local.properties`.
* `scripts/build-local.ps1` — sets `JAVA_HOME` / `ANDROID_HOME` /
  `ANDROID_SDK_ROOT` and delegates to the Gradle wrapper; accepts extra Gradle
  arguments and an optional `-LogFile`.
* `docs/BUILD.md` — pinned versions, required SDK packages, flavour matrix,
  signing/upgrade semantics, licence statement.

### 1.5 The four Phase 0 fixes

#### (a) Radio Browser mirror allowlist + availability checks on by default

`app/src/main/java/net/programmierecke/radiodroid2/RadioBrowserServerManager.java`

* The morckx allowlist was **verified** and **tightened**. The suffix check is
  now `.api.radio-browser.info` (constant `ALLOWED_MIRROR_SUFFIX`) instead of
  the looser `.radio-browser.info`. Confirmed against live DNS:
  `all.api.radio-browser.info → 91.98.4.78 → de1.api.radio-browser.info`.
  The round-robin name is pinned as `ROUND_ROBIN_SERVER`.
* **Availability probe switched from `GET` to `HEAD`.** The original code
  carried the comment `// Use HEAD request to avoid downloading content` but
  called `.get()`, which downloads the multi-megabyte station index from
  *every* mirror. Enabling the probe by default without this fix would have
  been a serious regression.
* **Availability checks are now on by default.**
  `res/xml/preferences.xml` → `settings_check_radio_browser_server`
  `android:defaultValue` `false` → **`true`**, and the code-side fallback
  `getBoolean("settings_check_radio_browser_server", false)` → `true`.
* **No-zero-server regression guard.** If every allowlisted mirror fails the
  probe (e.g. a transient network outage), the allowlisted hosts are used
  anyway; only if none were discovered at all does the round-robin entry get
  used unconditionally. Previously a failed probe could leave the app with an
  empty server list and therefore no station list at all.

#### (b) Last.fm endpoint HTTP → HTTPS

`app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/lastfm/LfmMetadataSearcher.java`

* `API_GET_TRACK_METADATA`: `http://ws.audioscrobbler.com/2.0/?…` →
  `https://ws.audioscrobbler.com/2.0/?…`.
* Added `static String toHttps(String)` and applied it to every album-art URL
  returned by the API, so a legacy/cached response can no longer produce a
  clear-text artwork URL.
* No behavioural change to the album-art feature itself: the user-supplied
  `last_fm_api_key` preference, the `RateLimiter` and the per-track
  artist/title gate are untouched.

#### (c) `AlarmReceiver` → `android:exported="false"`

`app/src/main/AndroidManifest.xml`

The alarm path was verified before the flag was flipped:
`RadioAlarmManager.java:193` (and `:246` for cancellation) builds the intent
with `new Intent(context, AlarmReceiver.class)` — an **explicit** intent whose
`PendingIntent` is created by the app itself. A `PendingIntent` created by the
app is delivered under the app's own UID, so a non-exported receiver still
receives it. `AlarmReceiver` appears in exactly two places in the source tree
and both are that explicit intent; nothing in the codebase or any other app
sends the vestigial `.AlarmReceiver` action. The receiver is therefore now
`android:exported="false"`, closing an unnecessary external entry point.

#### (d) Duplicate country in the Android Auto description

`app/src/main/java/net/programmierecke/radiodroid2/service/RadioDroidBrowser.java:157`

```
- .setDescription(station.Country + " " + station.Country + " " + station.TagsAll)
+ .setDescription(station.Country + " " + station.TagsAll)
```

### 1.6 AGENTS.md + PROJECT_STATUS.md

* `AGENTS.md` — build/test commands, code conventions, the no-`jcenter` rule,
  the `targetSdk` policy, the Media3-first rule, licence/attribution rules,
  the `applicationId` rule, the "no device-verification claims without a real
  device run" rule.
* `PROJECT_STATUS.md` — phase tracker mirroring ROADMAP §5, with an explicit
  "Known gaps / not verified" section.

### 1.7 Phase 0 test + lint baseline

```
$ gradlew --no-daemon :app:testFreeDebugUnitTest :app:lintFreeDebug
BUILD SUCCESSFUL in 1m 58s
```

| Suite | Tests | Failures | Errors | Skipped |
|-------|-------|----------|--------|---------|
| `IcyDataSourceTest` | 4 | 0 | 0 | 0 |
| `UtilsTest` | 1 | 0 | 0 | 0 |
| **Total** | **5** | **0** | **0** | **0** |

Lint (`lintFreeDebug`): **0 errors**, 841 warnings, 1 hint.
`lint { abortOnError true }` is active, so lint errors fail the build.
Transcript: [`build-logs/phase0-unit-tests-lint.log`](../../build-logs/phase0-unit-tests-lint.log).

---

## 2. Phase 1 — Android modernization

### 2.1 Edge-to-edge and window insets

* New `utils/EdgeToEdgeHelper` applies the system window insets to the app
  bar, the drawer, the bottom navigation and the content. The padding
  decisions are a pure function (`computePadding`) and are unit tested.
* `android:fitsSystemWindows` was **removed** from `layout_main.xml`
  (it was on the `AppBarLayout` and the `CollapsingToolbarLayout`). The app
  bar got `android:background="?attr/colorPrimary"` instead, so the status bar
  area keeps exactly the colour it had with the opaque status bar.
* `ActivityMain.applyEdgeToEdge()` opts into the edge-to-edge window layout
  explicitly with `WindowCompat.setDecorFitsSystemWindows(window, false)` and
  chooses the system bar icon appearance per navigation mode:
  * the app bar is always the dark primary colour → the status bar keeps light
    icons;
  * the bottom navigation has a dark background in both themes → light icons;
  * in drawer mode the content is drawn behind the navigation bar, which is
    transparent from Android 10 on → dark icons there, light icons before.

### 2.2 Runtime notification permission

* New `utils/NotificationPermissionHelper`.
* `POST_NOTIFICATIONS` is requested through an
  `ActivityResultContracts.RequestPermission` launcher **the first time a
  station is played** (`PLAYER_SERVICE_STATE_CHANGE` → `isPlaying()`), and at
  most once per installation (a `notification_permission_asked` flag). The
  system suppresses the dialog after two refusals.
* Before this change the permission was declared in the manifest but never
  requested, so on Android 13+ the playback notification was silently never
  shown.

### 2.3 Audio focus and foreground service

* `AudioManager.requestAudioFocus(listener, streamType, durationHint)` →
  `AudioFocusRequest` with `AudioAttributes(USAGE_MEDIA, CONTENT_TYPE_MUSIC)`
  on API 26+, with `setWillPauseWhenDucked(false)` because the app handles the
  ducking itself. The legacy call is kept for API 23–25.
* The focus change is mapped by the new `utils/AudioFocusHelper`. The previous
  code returned early for non-local players, which ignored focus changes
  completely in some cases.
* `PlayerService` no longer extends the deprecated `JobIntentService`; it is a
  plain `Service` now.
  * The manifest no longer sets `android:permission="android.permission.BIND_JOB_SERVICE"`
    on the service. That permission made the `android.media.browse.MediaBrowserService`
    intent filter unusable (no system or third-party app can hold it), so the
    broken action was removed as well.
  * `onStartCommand` returns `START_STICKY`, which is what `JobIntentService`
    returned before.
  * `onDestroy` now calls `super.onDestroy()`.
* The runtime registered receivers (headset plug, becoming noisy) declare
  `RECEIVER_NOT_EXPORTED` on API 33+, as required since Android 14. The
  three-argument `registerReceiver` needs API 26, the flag constant needs
  API 33 — both are handled by `PlayerService.registerReceiverCompat`.

### 2.4 Deprecated APIs

| Deprecated API | Replacement |
|----------------|-------------|
| `JobIntentService` | plain `Service` |
| `CONNECTIVITY_ACTION` broadcast | `ConnectivityManager.NetworkCallback` (new `utils/NetworkMonitor`) |
| `CONNECTIVITY_ACTION` in `ConnectivityChecker` | dead legacy branch removed (minSdk 23 always uses the callback) |
| `startActivityForResult` / `onActivityResult` | `ActivityResultContracts.StartActivityForResult` in `ActivityMain` |
| `requestPermissions` / `onRequestPermissionsResult` | `ActivityResultContracts.RequestPermission` (`ActivityMain`), `RequestMultiplePermissions` (`FragmentPlayerFull`) |
| `Activity.onBackPressed()` | `getOnBackPressedDispatcher().onBackPressed()` (`FragmentSettings`) |
| `SharedPreferences.Editor.commit()` | `apply()` (`StationSaveManager`, `FragmentSettings`) |

`StationSaveManager.Save()` additionally moved off the UI thread: the JSON
serialisation and the disk write now happen on a single background thread
(`Executors.newSingleThreadExecutor`), so the favourites list is no longer
serialised and committed on the main thread. A single thread keeps the writes
in order, so a slower write can never overwrite a newer one.

`AsyncTask` was **not** removed: ~15 call sites remain and replacing them is a
large refactor with a real regression risk and no user visible benefit. The new
code in this workspace does not introduce any.

### 2.5 Preserved

Playback, recording, alarms, timers, favourites, themes and shortcuts are
untouched. `ExoPlayerWrapper`, `RingBufferDataSource` and the rewind buffer keep
their structure. The alarm path (`RadioAlarmManager` → explicit
`Intent(context, AlarmReceiver.class)` → `PlayerService`) was verified before
the `AlarmReceiver` flag was changed.

### 2.6 Phase 1 test + lint result

```
$ gradlew --no-daemon :app:assembleFreeDebug :app:assemblePlayDebug \
      :app:testFreeDebugUnitTest :app:lintFreeDebug
BUILD SUCCESSFUL in 59s
```

| Suite | Tests | Failures | Errors |
|-------|-------|----------|--------|
| `IcyDataSourceTest` | 4 | 0 | 0 |
| `UtilsTest` | 1 | 0 | 0 |
| `AudioFocusHelperTest` | 6 | 0 | 0 |
| `EdgeToEdgeHelperTest` | 5 | 0 | 0 |
| `NotificationPermissionHelperTest` | 3 | 0 | 0 |
| `LfmMetadataSearcherTest` | 3 | 0 | 0 |
| `DataRadioStationSerializationTest` | 3 | 0 | 0 |
| **Total** | **25** | **0** | **0** |

Lint: **0 errors**, 843 warnings, 1 hint.

---

## 3. Phase 2 — Metadata + Android Auto

### 3.1 ICY, ID3 and HLS metadata

* **ICY** — new `station/live/metadata/IcyMetadataParser` replaces the ad-hoc
  parsing in `StreamProxy`. It removes the NUL padding of the block (which
  previously ended up inside the last value, together with the quotes), handles
  quoted, unquoted and unterminated values and ignores broken entries.
* **ID3** — new `station/live/metadata/Id3MetadataParser`. Before this change
  the ID3 frames of a stream were only logged (`Log.d(TAG, "id3 metadata: ")`)
  and thrown away. The parser now reads `TIT2` (title), `TPE1` (artist),
  `TPE2` (album artist, used as a fallback) and `TXXX` frames with the
  description `artist` / `title`.
* **HLS** — the ID3 tags of the HLS segments arrive through the same
  `ExoPlayerWrapper.onMetadata` callback and are therefore covered by the ID3
  reader. The `IcyDataSource` still skips the ICY metadata blocks only for
  the `application/vnd.apple.mpegurl` / `application/x-mpegurl` content types,
  so the HLS segments are passed through unchanged.
* `StreamLiveInfo` now normalises the title (NUL padding removed, repeated
  whitespace collapsed) and supports metadata that carries the artist and the
  title separately.

### 3.2 Artist / title splitting

New `station/live/TrackTitleSplitter` (no Android dependency, fully unit
tested):

* The title is split at the **first** configured separator.
* The separators are configurable with the new preference
  `settings_metadata_separators` (a semicolon separated list, default ` - `).
* **No wrong guesses**: when the title does not contain a separator, the whole
  title is the track and the artist stays **empty**. Before this change
  `getArtist()` returned the whole title, which produced "Title - Title" in the
  notification and scrobbled the title as the artist.
* A separator at the start or at the end of the title does not split.
* A part that consists only of digits and punctuation (`12.`) is not reported
  as an artist.

### 3.3 Notification text

`PlayerService.updateNotification(PlayState.Playing)`:

* **main text**: `Track Title - Artist` (`TrackTitleSplitter.formatTrackAndArtist`),
  or just the track when the station sends no artist;
* **secondary text**: the station name.

### 3.4 MediaSession title and artist

The metadata of the session is built with the **Media3 model**
(`androidx.media3.common.MediaMetadata`) in the new
`service/MediaMetadataFactory` and then handed to the AndroidX media session:

* `METADATA_KEY_TITLE` = the track,
* `METADATA_KEY_ARTIST` = the artist (**empty when the station sends none**),
* `METADATA_KEY_ALBUM` = the station name.

Before this change the artist fell back to the station name and the title was
empty when no track information was available.

### 3.5 Media3 session / library service — what was possible and what was not

**Delivered:** the *data model* of the session and of the browse tree is now
the Media3 model.

* `service/MediaMetadataFactory` builds an `androidx.media3.common.MediaMetadata`
  and converts it into the metadata of the AndroidX session.
* `service/BrowserItemFactory` builds the items of the browse tree as
  `androidx.media3.common.MediaItem` (with `isBrowsable` / `isPlayable`,
  title, subtitle and artwork) and converts them into the items of the
  AndroidX media browser.

**Not delivered — the session class itself.** The `MediaSessionCompat` of
`PlayerService` and the `MediaBrowserServiceCompat` of the browse service were
**not** replaced by Media3's `MediaSession` / `MediaLibraryService`. The
reasons were verified against the Media3 1.11.0 artifacts:

1. **Media3's session is player centric.**
   `androidx.media3.session.MediaSession.Builder` has exactly one constructor,
   `Builder(Context, androidx.media3.common.Player)`, and `build()` requires a
   player. RadioDroid's player abstraction (`players/RadioPlayer`) has three
   different back-ends (the ExoPlayer wrapper, the `MediaPlayer` wrapper and
   the SHOUTcast proxy) and is **not** a Media3 `Player`. Turning it into one
   means re-implementing the `Player` interface over `RadioPlayer`, which is a
   rewrite of the playback engine — explicitly forbidden by the task brief
   ("Don't rewrite playback engine").
2. **There is no bridge from the Media3 model to the AndroidX session model.**
   `androidx.media3.session.LegacyConversions` only converts between Media3's
   own `androidx.media3.session.legacy.*` types, not to
   `androidx.media.media.session.MediaMetadataCompat`, which is what the app's
   session uses.
3. **A second session would be a visible regression.** The browse service
   deliberately publishes the *player service's* session token
   (`setSessionToken(playerService.getMediaSessionToken())`), so that the car
   head unit controls the same session as the phone and only **one** media
   card exists. Giving the browse service its own Media3 session would
   publish a second one.
4. **The paths that would have to change are the ones that must be preserved.**
   The notification, the media buttons, the Bluetooth controls and the
   background playback all go through the current session. They cannot be
   device-verified in this environment.

The `androidx.media3:media3-session` dependency was therefore **not** added:
without a Media3 `Player` none of its session classes can be used, so the
dependency would be dead weight. The model migration above is the part that
can be done now and that a later migration can build on.

### 3.6 Android Auto

The browse tree of the Android Auto client now has four entries:

| Node | Content | Source |
|------|---------|--------|
| Favorites | the favourites of the user | `FavouriteManager` |
| History | the played stations | `HistoryManager` |
| Top Stations | the 50 stations with the most votes | `json/stations/topvote/50` |
| Genres | the 50 genres with the most stations | `json/tags` |

Selecting a genre loads its 50 most popular stations
(`json/stations?tag=<genre>&limit=50&order=clickcount&reverse=true`).

Search:

* `RadioDroidBrowserService.onSearch` answers a browse search with the
  matching stations of the radio browser
  (`json/stations/search?name=<query>&limit=50`).
* The voice search of the car was already answered by
  `MediaSessionCallback.onPlayFromSearch` (favourites → history → fallback
  stations) and is unchanged.

The endpoints were verified against the live API before they were used:

```
$ curl https://all.api.radio-browser.info/json/stations/topvote/3     → 200
$ curl https://all.api.radio-browser.info/json/tags                    → 200
$ curl https://all.api.radio-browser.info/json/stations?tag=pop&limit=2 → 200
$ curl https://all.api.radio-browser.info/json/stations/search?name=bbc&limit=2 → 200
```

The network requests of the browse tree now run on a background thread
(`Executors.newSingleThreadExecutor` + a main thread `Handler`), the result is
detached, and the icons are still loaded by Glide on the main thread. The
`AsyncTask` that was used for this was removed. The fallback icon is now read
from the app resources (`Resources.getSystem()` does not contain the app's
drawables and threw).

### 3.7 Preserved

The Bluetooth controls, the media buttons and the background playback are
untouched: the `MediaButtonReceiver`, the `FOREGROUND_SERVICE_MEDIA_PLAYBACK`
foreground service type and the `START_STICKY` restart behaviour of the
service stay as they were.

### 3.8 Phase 2 test + lint result

```
$ gradlew --no-daemon :app:assembleFreeDebug :app:assemblePlayDebug \
      :app:testFreeDebugUnitTest :app:lintFreeDebug
BUILD SUCCESSFUL in 59s
```

| Suite | Tests | Failures | Errors |
|-------|-------|----------|--------|
| `IcyDataSourceTest` | 4 | 0 | 0 |
| `UtilsTest` | 1 | 0 | 0 |
| `AudioFocusHelperTest` | 6 | 0 | 0 |
| `EdgeToEdgeHelperTest` | 5 | 0 | 0 |
| `NotificationPermissionHelperTest` | 3 | 0 | 0 |
| `LfmMetadataSearcherTest` | 3 | 0 | 0 |
| `DataRadioStationSerializationTest` | 3 | 0 | 0 |
| `TrackTitleSplitterTest` | 11 | 0 | 0 |
| `IcyMetadataParserTest` | 6 | 0 | 0 |
| `Id3MetadataParserTest` | 5 | 0 | 0 |
| `MediaMetadataFactoryTest` | 3 | 0 | 0 |
| `BrowserItemFactoryTest` | 3 | 0 | 0 |
| **Total** | **53** | **0** | **0** |

Lint: **0 errors**, 843 warnings, 1 hint.

Two lint errors were found and fixed during this phase: `Map.putIfAbsent` and
`List.sort` need API 24 while the app supports API 23 — they were replaced with
API 23 compatible code.

---

## 4. Final verification

A clean build of the committed state was executed at the end of the run:

```
$ gradlew --no-daemon clean :app:assembleFreeDebug :app:assemblePlayDebug \
      :app:testFreeDebugUnitTest :app:lintFreeDebug
BUILD SUCCESSFUL in 1m 22s
98 actionable tasks: 98 executed
```

| Check | Result |
|-------|--------|
| Free debug APK | `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.905-morckx-b0e98d8.apk` (16 650 087 bytes) |
| Play debug APK | `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.905-morckx-b0e98d8.apk` (18 040 508 bytes) |
| `applicationId` | `net.programmierecke.radiodroid2` (both flavours) |
| `versionCode` / `versionName` | 101 / 0.86.905-morckx |
| `minSdk` / `targetSdk` / `compileSdk` | 23 / 37 / 37 |
| Unit tests | **53**, 0 failures, 0 errors |
| Lint | **0 errors**, 843 warnings, 1 hint |
| Working tree | clean |

Absolute paths of the artifacts:

```
C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.905-morckx-b0e98d8.apk
C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern\app\build\outputs\apk\play\debug\RadioDroid-play-debug-DEV-0.86.905-morckx-b0e98d8.apk
```

### Commits

The modern workspace (`radiodroid-modern`, branch `main`) has four commits on
top of the morckx base `8745ccb`:

| Commit | Content |
|--------|---------|
| `05dd67c` | Phase 0 — the four fixes (mirror allowlist, Last.fm HTTPS, alarm receiver, Android Auto description) |
| `bc211bf` | Phase 0 — the pinned toolchain, the build scripts, `AGENTS.md`, `PROJECT_STATUS.md`, the results |
| `7cd7d9e` | Phase 1 — edge-to-edge, notification permission, audio focus, foreground service, deprecated APIs, regression tests |
| `b0e98d8` | Phase 2 — ICY/ID3/HLS metadata, the artist/title split, the notification text, the MediaSession metadata, the Android Auto tree |

Lineage against the upstream: `git merge-base HEAD upstream/master` →
`4325633a`, `git rev-list --left-right --count upstream/master...HEAD` →
`0  149` (0 behind, 149 ahead). No upstream history was rewritten or dropped.

The parent workspace stays the pristine `segler-alex/RadioDroid` clone;
`master` is still at `4325633a`. The audit bundle and this results file are
committed there on the branch `docs/audit-and-modernization` (`c840bf8`).

---

## 5. The eight implementation stages

**Execution date:** 2026-10-24 · **Branch:** `main` of `radiodroid-modern/`

The eight stages of the implementation run were carried out in order and each
one was committed on its own. The commits are:

| Stage | Commit | Subject |
|-------|--------|---------|
| 1 | `bbd9700` | port the xueshi86 features (WebDAV, lyrics, equalizer, updater) |
| 2 | `f09d128` | add the local Room station database with a full text search |
| 3 | `7aa9947` | add the folders that group the favourites |
| 4 | `63b7206` | give Android Auto the folders, the recent stations and paging |
| 5 | `03d1a72` | scrobble the tracks that were really heard to Last.fm |
| 6 | `a6adad0` | bound the retries of the playback and name the recordings better |
| 7 | `7c2f997` | add the geo information and the home screen widget |
| 8 | `858881e` | document the data model for a future iOS client |

### 5.1 Tests

| Suite | Before | After | Result |
|-------|--------|-------|--------|
| Unit tests (`testFreeDebugUnitTest`) | 53 | **160** | 160 passed, 0 failed, 0 skipped |
| Instrumented tests (`androidTest`) | 18 files | 19 files | compiled, **not executed** |

**107 new unit tests** were added, all of them against the logic that was
written in this run:

| Test class | Tests | What it pins down |
|------------|-------|-------------------|
| `webdav/WebDavSettingsTest` | 10 | The URL and the directory are normalised, and a URL with credentials or with a path traversal in it is refused |
| `webdav/WebDavClientTest` | 12 | The five WebDAV verbs against a fake server: the happy path, the authentication failure, the missing folder and the missing file |
| `webdav/M3uBackupParserTest` | 5 | The extended M3U format of the favourites file |
| `lyrics/LyricsMatcherTest` | 9 | A candidate is only accepted when the artist and the title match exactly |
| `updater/UpdateCheckerTest` | 7 | A newer version is an update, the same or an older one is not |
| `utils/EqualizerBandLevelsTest` | 11 | The storage of the band levels and the clamping to the range of the device |
| `database/station/StationQueryBuilderTest` | 15 | The SQL of the filters and of the search, and the quoting of the search term |
| `players/exoplayer/RetryPolicyTest` | 6 | The backoff grows, is capped and never overflows |
| `recording/RecordingFileNamingTest` | 8 | The name of a recording carries the artist and the title and stays legal |
| `station/live/metadata/lastfm/LfmScrobblePolicyTest` | 13 | The scrobble rules: really heard, once, never guessed |
| `station/live/metadata/lastfm/LfmApiClientTest` | 5 | The signature of an API call |
| `utils/GeoUtilsTest` | 6 | The distance between two coordinates and the invalid ones |

Two of these tests found real defects while they were written, and both were
fixed: the decoding of a damaged band level list lost the values behind the
broken one, and the prefix search of the station list put the `*` inside the
quotes, where FTS reads it as a literal character.

### 5.2 The database

| Version | Tables | Note |
|---------|--------|------|
| 1 (before) | `track_history` | The state of the workspace before this run |
| 2 | `track_history`, `stations`, `station_fts` | `MIGRATION_1_2` |
| 3 | `track_history`, `stations`, `station_fts`, `station_folders` | `MIGRATION_2_3` |

The destructive fallback was **removed**. Before this run the database was
built with `fallbackToDestructiveMigration()`, so an upgrade would have dropped
the track history of the user. Now a schema change without a migration fails
loudly instead.

The exported schemas are committed under `app/schemas/`, and the migration
test validates the migrated database against them.

### 5.3 The commands that ran

```
.\gradlew.bat --no-daemon :app:cleanTestFreeDebugUnitTest :app:testFreeDebugUnitTest \
    :app:cleanTestPlayDebugUnitTest :app:testPlayDebugUnitTest \
    :app:assembleFreeDebug :app:assemblePlayDebug \
    :app:assembleFreeDebugAndroidTest :app:lintFreeDebug
```

The log of the run is in `build-logs/stages-verification-build.log`.

| Task | Result |
|------|--------|
| `:app:assembleFreeDebug` | `RadioDroid-free-debug-DEV-0.86.905-morckx-988976f.apk` |
| `:app:assemblePlayDebug` | `RadioDroid-play-debug-DEV-0.86.905-morckx-988976f.apk` |
| `:app:assembleFreeDebugAndroidTest` | `app-free-debug-androidTest.apk` |
| `:app:testFreeDebugUnitTest` | 160 tests, 0 failed |
| `:app:testPlayDebugUnitTest` | 160 tests, 0 failed |
| `:app:lintFreeDebug` | 0 errors, 873 warnings, 1 hint |

The lint report is the same one that the phases before produced: the warnings
are the `DefaultLocale` and `MissingPermission` findings of the code that was
already in the workspace. Two of the findings of this run were fixed instead
of being left in the report - `List.sort` in `GeoUtils` needed API 24 while
the app supports API 23, and the settings import used a blocking write on the
preferences, which is deliberate for an explicit action of the user and is
now documented at the call.

### 5.4 What the stages did **not** do

The list below is not a summary of the roadmap; it is the list of the parts of
the eight stages that this run did not finish. Nothing in the code claims
otherwise.

* **The ring buffer was not changed.** The stage 6 instruction was to write
  the ring buffer tests *before* the buffer logic is touched. The tests were
  not written, so the buffer was left alone. `RetryPolicy` and
  `RecordingFileNaming` are the parts of the stage that were done.
* **The playback does not use `RetryPolicy` yet.** The policy is implemented
  and tested, but it is not wired into `ExoPlayerWrapper`.
* **The scrobbling is not wired into the player.** The policy and the API
  client are implemented and tested, but nothing feeds the current track into
  the policy, and there is no login flow for the user yet. A scrobble is
  therefore never sent.
* **The folders have no user interface.** The model, the rules and the
  Android Auto view exist; there is no screen in the app to create, rename or
  drag a station into a folder.
* **The station search is not wired into the UI.** The repository, the SQL and
  the full text index exist and are tested at the level of the query; no
  screen uses them yet.
* **The equalizer, the lyrics, the WebDAV backup and the updater are
  reachable from the settings**, but the lyrics lookup is not triggered by the
  metadata of the player, and the updater only checks and downloads - it does
  not install the package.
* **The widget shows the station of the history**, not the station that is
  playing right now, because the player service does not publish that state
  to the widget.
* **"Stations near me" has no screen.** `GeoUtils` calculates the distance and
  sorts the stations; the position of the user is never read.

---

## 6. Phase 3 — Wiring the features into the app

**Branch:** `feature/next-phase-wiring` (from the `docs/audit-and-modernization` line)
**Date:** 2026-10-24

The stages of the previous run built the data layer and the helper classes, but
they were never connected to the app: `LfmScrobblePolicy`, `LyricsRepository`,
`EqualizerBandLevels`, `UpdateChecker`, `FolderManager`, `RecordingFileNaming`
and `GeoUtils` had **zero** callers, and the widget showed the history instead
of the running station. This phase connects them and adds the features that
were missing.

### 6.1 Reconnection — one authority for every retry

Before this phase three places could try to rescue a dead stream, each with its
own budget: the Media3 load error policy, the "stop when the network does not
come back" watchdog and the network monitor callback. A stream could be
stopped by one of them while another one was still retrying it.

| Piece | Where | What it does |
|-------|-------|--------------|
| `ReconnectController` | `players/exoplayer/ReconnectController.java` | The **only** place that decides whether a failed stream is retried. Answers `RECONNECT`, `WAIT_FOR_NETWORK`, `IGNORE` or `GIVE_UP`. |
| `PlaybackStallDetector` | `players/exoplayer/PlaybackStallDetector.java` | Finds a stream that stopped delivering audio while the player still believes it is playing. |
| `ExoPlayerWrapper` | `players/exoplayer/ExoPlayerWrapper.java` | Asks the controller, schedules the retry with the backoff of `RetryPolicy`, and watches the stall detector. |

* The user intent is respected: a failure after a pause or a stop is `IGNORE`,
  so the playback is never restarted behind the user's back.
* A failure **without** a network does not burn an attempt — the stream is
  retried with a full budget once the network is back.
* The give-up deadline is armed **once**, so a stream that is offline cannot
  postpone the moment when the playback gives up for ever.
* A failure is now reported to the user **once**. Before, the error was
  swallowed completely unless the watchdog was armed.
* A manual reconnect was added: `PlayerService.Reconnect()` over the AIDL, a
  notification action and `PlayerWrapper.reconnect()`.

**Tests:** `ReconnectControllerTest` (11), `PlaybackStallDetectorTest` (9).

### 6.2 Scrobbling — the policy is now used

`LfmScrobblePolicy` had no caller. The new `LfmScrobbler` ties the policy to
the `LfmApiClient` and to the player service:

* the track of the station is reported on every metadata change,
* the player state is reported on every state change, so only the time that
  was really played counts,
* a timer of 10 s checks whether the track may be scrobbled, and the track is
  marked as scrobbled **before** the call, so a slow network cannot produce a
  second scrobble,
* `track.updateNowPlaying` was added to the API client, so the track shows up
  in the "now playing" list of the profile.

The login uses `auth.getMobileSession`; the password is asked for in a dialog,
used for the login and never stored. Because RadioDroid ships no API key of its
own, the key and the secret are read from the settings and the feature stays
switched off without them.

### 6.3 Universal station import

New package `importing/`:

| Class | Purpose |
|-------|---------|
| `M3uImportParser` | Reads the stations out of a playlist: `#EXTINF` with the attributes, `#EXTGRP`, `#EXTVLCOPT`, `#RADIOBROWSERUUID`, relative addresses, HLS variants are skipped. |
| `XtreamCredentials` | Brings the address of an Xtream Codes server into one shape and builds the address of a live stream. |
| `XtreamClient` | Talks to `player_api.php` (account, categories, live channels). |
| `FragmentImport` | The screen: source, preview with check boxes, filter, import. |

The import writes into the favourites **and** into the local database, so the
station is found by the search and the folders.

**Tests:** `M3uImportParserTest` (17), `XtreamCredentialsTest` (10).

### 6.4 The imported stations could not play at all — the fix

This was the most important bug of the phase and it was not visible from the
code alone: `PlayStationTask` and `GetRealLinkAndPlayTask` **always** asked the
radio browser for the address of the station (`json/url/{uuid}`). A station
that was imported is not known by the radio browser, so the lookup failed and
the station never played — not in the app, not on the head unit and not in the
alarm.

The fix is a marker on the station:

* `DataRadioStation.isImported()` — true when the station carries the marker
  or when its uuid is the one that was derived from its address,
* `PlayStationTask`, `GetRealLinkAndPlayTask` and `AlarmReceiver` use the
  address of the imported station instead of asking the radio browser,
* `DataRadioStation.refresh()` does nothing for an imported station, so it is
  not asked for an address it does not have.

The alarm path was fixed as well — it asked the radio browser up to 20 times
with a pause of half a second between the attempts.

**Tests:** `ImportedStationTest` (8).

### 6.5 xmplaylist — the track of the SiriusXM channels

The streams of the SiriusXM service do not report the track they play, so the
app has to ask somebody else. The new package
`station/live/metadata/xmplaylist/` does that:

| Class | Purpose |
|-------|---------|
| `XmPlaylistClient` | `GET https://xmplaylist.com/api/station` and `…/api/station/{deeplink}` |
| `XmPlaylistMatcher` | Finds the channel of a station: the brand is written in many ways (`SiriusXM Hits 1`, `SXM Hits 1`, `Sirius XM Hits 1`, `Hits 1`) and all of them find the same channel. |
| `XmPlaylistNowPlaying` | Polls the service and reports the track that plays right now. |

The lookup is switched off by default (setting `xmplaylist_enabled`), because
it sends the name of the station to another service.

**Tests:** `XmPlaylistMatcherTest` (15).

### 6.6 Playback — the fixes of the OpenStream reference

The reference implementation `OpenStreamRadio` (branch
`feature/0.3.12-playback-repair`) was read before anything was ported. What
was carried over:

| Fix | Where | Note |
|-----|-------|------|
| `TsExtractor.MODE_SINGLE_PMT` for the progressive streams | `ExoPlayerWrapper.createProgressiveExtractorsFactory()` | Media3 1.11.1 already uses this mode by default — it was verified in the bytecode of `DefaultExtractorsFactory` — but it is now set explicitly, so a later Media3 cannot change it silently. |
| `FLAG_IGNORE_SPLICE_INFO_STREAM` and `FLAG_IGNORE_H264_STREAM` | the same place | The streams carry information that is not played: the markers of the advertisements and the video track. |
| HLS is recognised by the format in the address | `Utils.urlIndicatesHlsStream` | The panels of the IPTV services write `…/player_api.php?…&output=m3u8` instead of ending the address with `.m3u8`. Without this the wrong player was used and the stream did not play. |
| A read timeout for the stream | `ExoPlayerWrapper.streamHttpClient()` | The shared client of the app has a read timeout of 10 s, which is meant for the requests of the lists. The stream gets its own client with 15 s, so a server that stops sending data without closing the connection is noticed. |
| The silence of a stream is detected | `PlaybackStallDetector` | See § 6.1. |

**Not ported:** the whole playback engine of the reference (`Media3AudioEngine`,
`ContinuousTsDataSource`, the rewritten `PlaybackController`). It would have
been a rewrite of the playback, which the task forbids. Only the fixes that
could be carried over into the existing structure were taken.

**Tests:** `HlsDetectionTest` (8), `RingBufferWindowTest` (6).

### 6.7 The features of the stages that were not reachable

| Feature | What it does now |
|---------|------------------|
| **Favourites folders** (`FragmentFolders`) | The tree of the folders with create, rename, delete and move, and the stations of a folder. The tree logic is in `FolderTreeBuilder` and is unit tested (12 tests). |
| **Station search** (`FragmentSearch`) | The search over the local database with a filter for genre, country, language, codec and bitrate, and the sort of the repository. The filter logic is in `SearchFilterController` and is unit tested (10 tests). |
| **Stations near me** (`FragmentNearMe`) | Reads the position (with a manual entry as the fallback), asks the radio browser for the stations around it and sorts them by distance with `GeoUtils`. |
| **The widget** (`StationWidgetProvider`) | Shows the station that plays right now instead of the station of the history, and has a play/pause button that drives the player service. The service publishes the state into the preferences. |
| **The lyrics** (`LyricsSheet`) | A bottom sheet with the lyrics of the track that plays right now. The lookup runs off the main thread and the sheet survives the fragment being closed. The state logic is unit tested (13 tests). |
| **The equalizer** (`AppEqualizer`) | The effect belongs to the app now and not to the screen, so it stays applied when the screen is closed, and it is put back into the state of the user when the app starts. |
| **The updater** (`UpdateDownloader`) | The update can be downloaded and installed now: the file is checked against the SHA-256 of the manifest and handed to the system through the `FileProvider`. The permission lives in the manifest of the free flavour only. |
| **The recording** | The name of the file carries the artist and the track, the running recording is visible with its elapsed time, and the list of the recordings refreshes when the recording stops. |
| **The pre recording** | The ring buffer keeps the bytes that came in before the recording was started, so they can be written into the file first. It needs the rewind to be switched on. |

**Tests:** `UpdateChecksumTest` (7), `RecordingProgressTest` (7),
`FolderTreeBuilderTest` (12), `SearchFilterControllerTest` (10),
`LyricsSheetStateTest` (13).

### 6.8 The result of the validation

| Check | Result |
|-------|--------|
| `:app:compileFreeDebugJavaWithJavac` | **BUILD SUCCESSFUL** |
| `:app:compilePlayDebugJavaWithJavac` | **BUILD SUCCESSFUL** |
| `:app:assembleFreeDebug` + `:app:assemblePlayDebug` | **BUILD SUCCESSFUL** — both APKs produced |
| `:app:testFreeDebugUnitTest` | **293 tests, 0 failures, 0 errors, 0 skipped** (37 classes; the previous run had 53) |
| `:app:lintFreeDebug` | **0 errors**, 886 warnings, 1 hint (`lint { abortOnError true }` is active) |

Four lint errors were found and fixed during this phase: `Map.getOrDefault`
needs API 24 and the app supports API 23.

---

## 7. Phase 4 — The log in the app and the trail of the playback

### 7.1 What was added

The log of the app was only visible through logcat, so a problem with the
playback could only be looked at with a computer and a cable attached. The
log is now kept inside the app and can be read under **Settings → Diagnostics
→ Show log**.

| Part | Where | What it does |
|------|-------|--------------|
| `AppLog` | `logging/AppLog.java` | The place every line of the log goes. It is a drop-in for `android.util.Log`, so the line still reaches logcat, and it is kept in a ring buffer as well. |
| `LogRingBuffer` | `logging/LogRingBuffer.java` | Keeps the last 2000 lines. The oldest line makes room for the newest one. |
| `LogQuery` | `logging/LogQuery.java` | The filter of the log screen: level, tag and text. |
| `LogEntry` / `LogLevel` | `logging/` | One line of the log and its severity. |
| `LogSetting` | `logging/LogSetting.java` | The mapping of the setting onto the level that is kept. |
| `LogFileStore` | `logging/LogFileStore.java` | Writes the log into a file, on a thread of its own, so the playback is never slowed down by the log. |
| `LogViewerFragment` | `logging/LogViewerFragment.java` | The screen with the log. Newest line at the top, filter by level and by text, and buttons for refresh, clear, copy and share. |
| `LogSharer` | `logging/LogSharer.java` | Writes the log into a file of the cache and offers it to the other apps of the phone. |

The parts that carry logic (the buffer, the filter, the setting) are plain
Java without any Android dependency, so they are covered by unit tests.

The `android.util.Log` of the whole code base (64 files, 465 call sites) was
moved to `AppLog`, so every line of the app ends up in the log of the app and
not only the lines that were written for it.

### 7.2 The trail of the playback

The pause of the phone could not be told apart from a slow network, because
nothing was written about it. The following lines are now always written, also
in a build that is not a debug build:

* `PlayerService` — the reason of the pause (`USER`, `FOCUS_LOSS`,
  `FOCUS_LOSS_TRANSIENT`, `METERED_CONNECTION`) and every change of the audio
  focus.
* `RadioPlayer` — every change of the state of the player.
* `ExoPlayerWrapper` — the start of the buffering and how long it lasted, the
  URL that was opened, and the fact that a pause stops **and releases** the
  player.

The last point is the answer to the question of the pause. `ExoPlayerWrapper.pause()`
calls `player.stop()` **and** `player.release()`, so the player is gone when the
playback continues. `PlayerService.resume()` then sees that nothing is playing
and starts the station from the beginning: the link of the station is looked up
again and the stream is buffered again. Every pause therefore costs a request
and a new buffering. The log shows this trail, so the symptom can be told
apart from a real network problem.

**The playback engine was not changed.** The behaviour of the pause is the
same as before - only the trail of it was made visible.

### 7.3 The commands that ran

```
.\gradlew.bat --no-daemon :app:assembleFreeDebug :app:testFreeDebugUnitTest :app:lintFreeDebug
```

| Task | Result |
|------|--------|
| `:app:assembleFreeDebug` | `RadioDroid-free-debug-DEV-0.86.907-morckx-c3cc233.apk` |
| `:app:testFreeDebugUnitTest` | 358 tests, 0 failed |
| `:app:lintFreeDebug` | 0 errors, 892 warnings, 1 hint |

The 37 new tests are in `logging/LogRingBufferTest.java`,
`logging/LogQueryTest.java`, `logging/LogEntryTest.java` and
`logging/LogSettingTest.java`.

The warnings of the lint report are the `DefaultLocale` and `MissingPermission`
findings of the code that was already in the workspace. The three findings of
the new code were fixed instead of being left in the report.

### 7.4 The toolchain of the workspace

`scripts/setup-local.ps1` could not find the JDK 17, because the version of a
JDK is written into the error stream and the script stopped at the first
error. The detection now reads the version with the error stream allowed, so
the documented command `scripts\build-local.ps1 :app:assembleFreeDebug` works
again.

---

## Not verified / not claimed

* **No device or emulator verification.** No instrumented (Espresso) test was
  executed — there is no connected device or emulator in this environment. The
  whole `app/src/androidTest/` suite (18 test/support files, including
  `UIPlaybackTest`, `UINotificationTests` and `UIHistoryFragmentTest`) remains
  **unexecuted**. Everything in § 6 is backed by the build, by the unit tests
  and by the lint run — **not** by a device run.
* **No CI runner.** The API 24 / 30 / 34 / 37 instrumented matrix required by
  ROADMAP §5 Phase 0 is not wired up in this workspace.
* **No Play-signed release build.** The Play upload key is unavailable, so no
  upgrade-capable release artifact was produced.
* **No upstream push and no pull request.** Forbidden by the task brief.
* **xueshi86 features were not ported.** Deliberately deferred to a later
  phase; `vendor/xueshi86-port/` is reserved for them.
* **The playback engine was not rewritten.** `ExoPlayerWrapper` and the ring
  buffer keep their existing structure. The continuous TS recovery of the
  reference implementation was **not** ported — see § 6.6.
* **The MediaSession class was not migrated to Media3's `MediaSession`.** Only
  the data model was — see § 3.5 for the verified reasons.
* **`AsyncTask` was not removed.** ~15 call sites remain; see § 2.4. Two of the
  new screens follow the same pattern, so the code base stays consistent.
* **The Last.fm scrobbling needs an API key of the user.** RadioDroid ships
  no key of its own, so the scrobbling stays switched off until a key and a
  secret are put into the settings. The key that is used for the album art
  (`last_fm_api_key`) is the same one.
* **The xmplaylist lookup is switched off by default**, because it sends the
  name of the station to another service.
* **The pre recording needs the rewind to be switched on**, because the bytes
  before the recording come out of the ring buffer of the rewind.
* **The in-app update only installs the package in the builds that are
  distributed outside of the Play Store.** The permission
  `REQUEST_INSTALL_PACKAGES` lives in the manifest of the free flavour only.
* **The log screen was not verified on a device.** The build, the 358 unit
  tests and the lint run back § 7, but there is no connected device or
  emulator in this environment, so the screen was not opened and the pause was
  not exercised on a phone. What the pause costs (a new request and a new
  buffering) was read out of the code of `ExoPlayerWrapper.pause()` and
  `PlayerService.resume()` — the log that is now written shows it, but it was
  not seen on a device yet.
* **The log of the last run of the app is read back at the start.** The lines
  of the log file are put into the buffer, so a run that was killed is still
  to be seen. The lines of the restored log carry the tag `last run` and the
  time of the start of the app, not the time of the line itself.
