# RadioDroid Modernization — Audit Findings

> **Audit date:** 2026-10-24 · **Scope:** Phase 1 source/fork audit + Phase 2 gap analysis + Phase 3 roadmap
> **Upstream:** `segler-alex/RadioDroid` @ `4325633a` (v0.86, last upstream commit 2023-10-16)
> **Method:** read-only. 9 repositories cloned, source compared with `git merge-base`/`git diff`/`git grep`, **6 clean builds attempted**, 320 upstream issues mined for demand signal, competitor apps reviewed. **No application source, dependency, resource, signing, or Gradle file was modified in any audited repository.**

---

## 1. Executive summary

RadioDroid is not dead — it is **frozen at the worst possible moment**. Upstream's `master` has not moved since **2023-10-16**, and the app is now **two full Play Store target-API generations out of compliance**. Meanwhile a small, capable ecosystem of forks has quietly produced a modernized RadioDroid that upstream never merged.

**The single most important finding:** *upstream RadioDroid does not build at all today.* Its build fails on dependency rot — the coordinate `com.github.zawadz88.materialpopupmenu:material-popup-menu:3.4.0` (hosted on the sunset JCenter) no longer resolves, and neither does `jp.wasabeef:picasso-transformations:2.3.1`. Every fork that fixed those two coordinates builds. This is not theoretical: it was reproduced here.

**The second most important finding:** *upstream's Android Auto support is commented out in the manifest* (`AndroidManifest.xml:83-89` — the closing `-->` lands on line 89). Upstream RadioDroid has **no working Android Auto**, despite shipping the code and the `automotive_app_desc.xml`.

**The third:** *no RadioDroid fork, including the most active one, has ever scrobbled to Last.fm.* Every fork uses the Last.fm API for **album-art lookup only**. The project's scrobbling expectation is unmet everywhere.

**Recommendation: base the modernization on `morckx/RadioDroid`, and port `xueshi86`'s features in as a separate workstream.** `morckx` is the only candidate that is simultaneously Play-publishable (`targetSdk 37`), cleanly buildable (verified here, 156 s → 16.6 MB APK), on a modern stack (Media3 1.11.0 / AGP 9.4.0 / Gradle 9.7.1 / OkHttp 5.5.0 / Glide 5.0.9 / Room 2.7.2), **and** still mergeable with upstream (145 commits ahead, 0 behind, merge base = upstream HEAD). `xueshi86` has the richest feature set by a wide margin — a lyrics subsystem, WebDAV backup, an equaliser, a Room+FTS station database, WorkManager sync, an in-app updater — but an **orphan git history** (no merge base with upstream), `targetSdk 33` (unpublishable), and ExoPlayer 2.18.2.

Full reasoning: `FORK_COMPARISON.md`. Per-feature classification: `FEATURE_MATRIX.md`. Phased plan: `ROADMAP.md`.

---

## 2. Build verification (empirical)

Windows 11 x64 · Temurin JDK 17.0.20.1 · SDK platforms `android-33`, `android-35`, `android-36`, `android-37.0` · build-tools 35.0.0 / 36.1.0 / 37.0.0 · task `:app:assembleFreeDebug`.

| Repository | Result | Time | Artifact / cause |
|---|---|---|---|
| **`morckx`** | ✅ **SUCCESSFUL** | 156 s | `RadioDroid-free-debug-DEV-0.86.905-morckx-8745ccb.apk` — 16,633,003 bytes |
| **`xueshi86`** | ✅ **SUCCESSFUL** | 155 s | `RadioDroid-free-debug-DEV-1.12-e4ce6871.apk` — 14,713,402 bytes |
| **`sirstudly`** | ✅ **SUCCESSFUL** | 155 s | `RadioDroid-free-debug-DEV-0.86.903-morckx-8a34921.apk` — 14,887,008 bytes |
| **`atika`** | ✅ **SUCCESSFUL** | 104 s | `RadioDroid-DEV-1.0-a10b46b.apk` — 12,406,975 bytes |
| **`segler-alex` (upstream)** | ❌ **FAILED** | 64 s | `Could not find jp.wasabeef:picasso-transformations:2.3.1` · `Could not find com.github.zawadz88.materialpopupmenu:material-popup-menu:3.4.0` |
| **`fschroffner`** | ❌ **FAILED** | 19 s | `Class org.gradle.jvm.toolchain.JvmVendorSpec does not have member field '... IBM_SEMERU'` |

**Reading the two failures:**

- **Upstream fails on real, fixable rot.** The old JCenter coordinate `com.github.zawadz88.materialpopupmenu:material-popup-menu:3.4.0` no longer resolves. The forks that fixed it use the JitPack coordinate `com.github.zawadz88:MaterialPopupMenu:3.4.0` (`morckx app/build.gradle:223`, `sirstudly:188`, `atika:171`, `fschroffner:161`). Upstream also still lists `jcenter()` twice (`build.gradle:4`, `:15`). **Upstream cannot be built without dependency surgery.**
- **fschroffner fails on its own configuration, not on its source.** Its `settings.gradle:2` pins `org.gradle.toolchains.foojay-resolver-convention` **0.10.0**; the resolver selected a **Semeru** JDK, and Gradle 9.3.1's `JvmVendorSpec` enum has no `IBM_SEMERU` member. AGP 9.1.1 otherwise evaluated the entire build script successfully — `android.applicationVariants.all` (`app/build.gradle:213`) is accepted. The log shows only AGP-10 deprecation warnings for its legacy `gradle.properties` flags (`android.newDsl=false`, `android.builtInKotlin=false`, `android.nonFinalResIds=false`, …). This is a **fixable 1-line version bump**, but as shipped the fork does not build.

**Forward-compatibility note:** every successful build reports *"Deprecated Gradle features were used in this build, making it incompatible with Gradle 9.0 / 10."* — `morckx` is on Gradle 9.7.1 and is already flagged for Gradle 10. Plan the DSL migration before Gradle 10 lands.

**Build blocker discovery worth recording:** API 37 ships as the **minor-versioned** platform `platforms/android-37.0` — there is no plain `android-37` in the SDK catalogue. `compileSdk 37` resolves correctly against it under AGP 9.4.0.

---

## 3. Top 10 recommended improvements — ranked by impact ÷ risk

### Tier 1 — Quick wins (low risk, immediate user-visible value)

**1 · Mirror-host allowlist + availability probe** — *impact: HIGH · risk: VERY LOW · ~15 lines*
morckx `RadioBrowserServerManager.java:91-93` requires `name.endsWith(".radio-browser.info")`; `:34-69` probes each mirror. Upstream `:33` accepts **any** reverse-DNS name, so a poisoned DNS entry can point the app at an attacker-controlled mirror serving arbitrary station URLs. This simultaneously fixes the **#1 user complaint** — upstream #1206 *"Could not connect to radio browser server"* (**38 comments**), #1265 (26), #1205 (18) — and closes a real security hole. *Caveat: morckx gates the probe behind a pref defaulting to `false` (`:38`); turn it on by default.*

**2 · Notification = "Track Title - Artist" + station subtitle** — *impact: HIGH · risk: LOW*
Currently the notification is `setContentTitle(stationName)` / `setContentText(rawIcyTitle)` (`PlayerService.java:988-989`, `:1096`) and **no fork calls `setSubText()`**. The `" - "` you see today comes from the *stream*, not the app. Compose the title from the parsed artist/track and put the **station name in `setSubText()`** — then the lock screen, the car head unit, a Bluetooth headset, and Pano Scrobbler all show the same thing.

**3 · Request `POST_NOTIFICATIONS` at runtime** — *impact: HIGH · risk: LOW*
Declared in the manifest by the modern forks but **no explicit runtime request exists in any fork** (verified across all six). On API 33+ the notification is therefore **silently never shown** unless the user finds it in system settings. A one-dialog fix for a feature that looks completely broken.

**4 · Three one-line security fixes** — *impact: MEDIUM · risk: TRIVIAL*
(a) Last.fm endpoint → **HTTPS** (xueshi86 `LfmMetadataSearcher.java:31`; upstream & morckx use cleartext `http://`). (b) `AlarmReceiver` → `exported="false"` (xueshi86 `AndroidManifest.xml:110`; upstream & morckx: `true`). (c) Fix the duplicated `station.Country + " " + station.Country` in the Android Auto description — present in upstream, morckx `:157`, and xueshi86 `:180`.

### Tier 2 — High value, moderate risk

**5 · Edge-to-edge** — *impact: HIGH · risk: MEDIUM-HIGH*
No fork calls `enableEdgeToEdge()`, `WindowCompat`, or `setDecorFitsSystemWindows`. But `targetSdk 36+` **implies enforcement on API 35+**, so this is a latent visual breakage on the devices the project is trying to reach. Insets are handled legacy-style via `android:fitsSystemWindows="true"` (`layout_main.xml:28,34`). **Do this first, before any UI work** — every later UI change inherits the result.

**6 · Real ID3 + HLS metadata parsing** — *impact: HIGH · risk: MEDIUM*
`ExoPlayerWrapper.java:389-390` binds `Id3Frame` and **logs it without parsing** — so `TIT2`/`TPE1` are never read. And `IcyDataSource.java:164-165` short-circuits on `application/vnd.apple.mpegurl` / `application/x-mpegurl`, so **HLS variant metadata never surfaces at all**. Both are explicitly requested upstream (#788, #822, #1209). xueshi86 has the same empty branch (`ExoPlayerWrapper.java:461-463`).

**7 · Robust artist/track splitting** — *impact: MEDIUM-HIGH · risk: LOW*
`StreamLiveInfo.java:16-26` splits on the literal `" - "`, so artists with hyphens mis-split and SHOUTcast ad prefixes leak through. Make the separator configurable and the fallback graceful. This is the **prerequisite** for #2 and #6 to actually be right.

**8 · Migrate the MediaSession to Media3** — *impact: HIGH · risk: MEDIUM*
`morckx` migrated the *player* to Media3 1.11.0 but left the entire session layer on legacy `android.support.v4.media.*` (`PlayerService.java:33,40,41`; `RadioDroidBrowser.java:18-20`; `RadioDroidBrowserService.java:12`) and declares **no `media3-session` dependency**. This is the prerequisite for a proper Android Auto tree (`MediaLibraryService`), for Wear/Car integration, and for Pano Scrobbler.

### Tier 3 — Structural

**9 · Full Android Auto: genres + search** — *impact: HIGH · risk: MEDIUM*
Upstream's service is **commented out entirely**. morckx re-enables it but exposes only **two** tabs — `__FAVORITE__` and `__HISTORY__` (`RadioDroidBrowser.java:250-262`); `__TOP__` is commented out (`:264-268`) and `__TOP_TAGS__` is declared but **never used**. xueshi86 adds `__TOP__` (3 tabs) but still has **no genres and no search**. Upstream #1150 has **24 comments**. No fork has search, genres, or more than three tabs.

**10 · Reconnect policy + pre-recording** — *impact: MEDIUM-HIGH · risk: MEDIUM*
upstream #561 *"Streams stop randomly"*, #771 *"App Keeps Connecting to Broken Stations"*, #869 (buffering). Two independent implementations exist and should be combined:
- **`sirstudly`** adds a **connection health monitor with exponential retry** in `ExoPlayerWrapper.java` (**+371 lines** across commits `e7dcb33`…`95812f9`), a player-level reconnect path in `PlayerService.java`, and retry-delay preferences.
- **`morckx`**'s `RingBufferDataSource` solves the *other* half — a 20 s time-shift buffer with ICY frame-boundary alignment (`RingBufferDataSource.java:68-79, 331`) — and that same mechanism unlocks **pre-recording, capturing the track you actually heard** (upstream #437, #1213).

⚠️ *The ring buffer is the most intricate code in any fork and has **zero tests** — write `RingBufferDataSourceTest` first.* ⚠️ *Copy sirstudly's reconnect code, but not `keep_radio_running_vibe_transcript.md` — a 15,848-line transcript it committed to its repository root.*

**Honourable mention — favourites folders** (#11): the **single most-requested organisation feature** in the entire upstream tracker (#978, #1117, #126) and **absent from every fork**. But it is the **highest-risk** item on the list — it requires changing the favourites data model, the adapter, the station dialog, and the M3U round-trip. It is the right *Phase 5* project, not a quick win. Do it **on** a Room model, not on the current SharedPreferences JSON blob.

---

## 4. Verified code-level findings

### 4.1 What upstream got right (and must be preserved)

| Behaviour | Evidence |
|---|---|
| Separate MediaSession TITLE and ARTIST | upstream `PlayerService.java:1013-1022` — `METADATA_KEY_TITLE` ≠ `METADATA_KEY_ARTIST` |
| Full ICY metadata pipeline | `IcyDataSource.java` (ICY request header + Shoutcast header decode) |
| Working sleep timer | `PlayerService.java:415-436` — `CountDownTimer` → `onFinish() { stop(); }` — **verified implemented, not UI-only** |
| Dynamic + pinned launcher shortcuts | `FavouriteManager.java:85-87` `setDynamicShortcuts`; `ItemAdapterStation.java:449-451` `requestPinShortcut` |
| Alarm clock with boot re-registration | `alarm/RadioAlarmManager.java`, `BootReceiver.java` |
| Recording with artist/track filenames | `res/values/strings.xml:211-214` |
| MPD, proxy and external-player paths | `players/mpd/`, `players/mediaplayer/StreamProxy.java` |
| Real test harness | mock ICY stream generator + 9 instrumented UI classes |
| 24 locales, 15,086 lines of mature Java | — |

### 4.2 What is broken, degraded, or missing — with evidence

| # | Finding | Evidence | Severity |
|---|---|---|---|
| 1 | **Upstream does not build** | dead JCenter coordinates; `build-original.log` | **Critical** |
| 2 | **Upstream's Android Auto is commented out** | `AndroidManifest.xml:83-89` | **Critical** |
| 3 | **Mirror host not validated** (rogue-DNS exposure) | upstream `RadioBrowserServerManager.java:33` | **High** |
| 4 | **`targetSdk 33`** in upstream, xueshi86, atika | Play needs ≥36 since 2026-08-31 | **Blocker** |
| 5 | **No notification artist/subtitle; not "Track Title - Artist"** | `PlayerService.java:988-989`, `:1096` | High |
| 6 | **ID3 frames parsed nowhere** | `ExoPlayerWrapper.java:389-390` (empty branch) | High |
| 7 | **HLS metadata never surfaced** | `IcyDataSource.java:164-165` | High |
| 8 | **No edge-to-edge** despite `targetSdk 36+` | no `enableEdgeToEdge`/`WindowCompat` anywhere | High |
| 9 | **No scrobbling / no Pano Scrobbler** in any fork | 5 `scrobbl` hits in xueshi86's tree are all false positives (`espanol` ×4, `audioscrobbler` ×1) | High |
| 10 | **Legacy audio-focus API**; focus changes **ignored for MPD/proxy** | `PlayerService.java:886-890`, `:378-383` | Medium-High |
| 11 | **Favourites written with synchronous `commit()`** on the main thread | `StationSaveManager.java:350-351` | Medium-High |
| 12 | **One network call per UUID** during M3U import, *plus* a redundant batch call | `StationSaveManager.java:675`, `:686` | Medium |
| 13 | **No widgets** in any fork | no `AppWidgetProvider` anywhere | Medium |
| 14 | **No codec/bitrate filters** in any fork | `StationsFilter.java:45-50` — 4 enum members only | Medium |
| 15 | **No favourites folders** in any fork | no folder/group concept; only filesystem dirs | Medium (high demand) |
| 16 | **Deprecated APIs throughout** | `AsyncTask` (deprecated API 30), `JobIntentService` (26), `onBackPressed()` (33), `CONNECTIVITY_ACTION` (24), platform `PreferenceManager` (29) | Medium |
| 17 | **`requestLegacyExternalStorage="true"`** in upstream | `AndroidManifest.xml:44` | Medium |
| 18 | **`SCHEDULE_EXACT_ALARM`** in upstream (alarm may silently fail) | morckx correctly uses `USE_EXACT_ALARM` | Medium |
| 19 | **`POST_NOTIFICATIONS` declared, never requested** | no runtime request in any fork | Medium |
| 20 | **Duplicated `Country`** in the Auto description | upstream, morckx `:157`, xueshi86 `:180` | Low |
| 21 | **Dead / zero-byte sources** | morckx `ActivityRadioStationDetail.java` = 0 bytes; unreferenced `playlist/PlaylistM3U.java` | Low |
| 22 | **`e.printStackTrace()` as error handling; empty catch blocks** | morckx `MediaSessionCallback.java` ×8; `PlaylistM3U.java:35-37,79-81` | Low |
| 23 | **Global cleartext traffic permitted** | `network_security_config.xml:4` — *necessary* for plain-HTTP streams, but it also permits the cleartext Last.fm call | Low (documented) |
| 24 | **All `ExportedService` lint findings suppressed** | xueshi86 `lint-baseline.xml` with `abortOnError true` — hides the exported-service warnings | Low-Medium |
| 25 | **A 15,848-line AI transcript committed to a repository root** | sirstudly `keep_radio_running_vibe_transcript.md` — **94% of that fork's own 10-commit delta** (+16,800 / −27 across 14 files). The remaining ~950 lines are genuine reconnect work | Low (hygiene) |
| 26 | **fschroffner's `RadioPlaybackService` is never declared in the manifest** | `player/Media3PlayerController.kt:56` targets it as the session-token receiver — dead, broken code | Medium (that fork) |
| 27 | **`atika` + `sirstudly` still configure the dead `jcenter()`** and are pinned below the next Gradle major | `build.gradle:16`; atika → *"incompatible with Gradle 8.0"*, sirstudly → *"incompatible with Gradle 9.0"* | Medium (those forks) |

### 4.3 The three "CLAIMED BUT NOT FOUND IN CODE" traps

Documentation in the forks overstates what is implemented. Verified by reading the code:

| Claim | Reality |
|---|---|
| xueshi86: "ID3 / HLS metadata extraction" | The branch exists but is **empty** — `ExoPlayerWrapper.java:461-463` binds `Id3Frame` and does nothing with it |
| xueshi86 / all forks: "Last.fm / Pano Scrobbler" | **Not present.** The Last.fm integration is `track.getInfo` (album art) only |
| xueshi86: "codec / bitrate filtering" | **Never implemented** — `SearchStyle` has no codec/bitrate member |
| xueshi86: "pre-seeded offline station database in the APK" | The bundled fallback list holds **10 stations**; the "pre-downloaded database" is an external release attachment, not an in-APK asset |
| xueshi86: "Android 14/15/16 foreground-service compliance" | **Entirely inherited legacy behaviour** — `targetSdk 33`, 3-arg `startForeground` never used |

---

## 5. Competitive landscape (Phase 2)

| App | Model | Has that RadioDroid lacks |
|---|---|---|
| **Transistor** | Minimal, file-based station list, no discovery | Deliberate simplicity; good playback reliability; no account, no sync, no widgets |
| **Radiogram** | Account-based, Chromecast, Android Auto | **Account sync** and a **curated/edited station list**; heavier and closed-source in places |
| **Radio Garden** | Web + iOS, globe UI | **Map/geo discovery** — uses Radio Browser's `hasGeoInfo`/`latitude`/`geoip`, which **no RadioDroid fork uses**; the single biggest discovery gap |
| **Open Open Radio** | F-Droid, `webradiodb` | Clean Android Auto support; a **curated offline list**; honest battery guidance |
| **Open Android Radio** | Experimental, no bundled stations | **Automatic reconnection after dropout** — the reliability behaviour RadioDroid users complain about (#561) |

**Three capabilities that RadioDroid is genuinely missing and that its competitors prove are wanted:**

1. **Geo discovery** — Radio Garden's signature. The API data already exists; RadioDroid simply never asks for it.
2. **Account-based sync** — Radiogram's model. RadioDroid has a flat local list plus a one-way M3U UUID export. **WebDAV (xueshi86) is the zero-infrastructure answer** and, unlike a proprietary backend, it also works for a future iOS client.
3. **Automatic reconnection** — Open Android Radio ships it; upstream RadioDroid has ~30 issues asking for it.

---

## 6. Base recommendation

### Use `morckx/RadioDroid` as the base; port `xueshi86`'s features in a separate workstream.

| Requirement | `morckx` | `xueshi86` |
|---|---|---|
| Play-publishable (`targetSdk`) | ✅ **37** | ❌ 33 |
| Builds clean (verified) | ✅ | ✅ |
| Upstream-mergeable | ✅ 145 ahead, 0 behind | ❌ **orphan history — no merge base** |
| Modern player / HTTP / images | ✅ Media3 1.11.0 / OkHttp 5.5.0 / Glide 5.0.9 | ❌ ExoPlayer 2.18.2 / OkHttp 3.12.13 / Picasso |
| Dead `jcenter()` | ✅ removed | ✅ removed |
| Security fixes present | ⚠️ partial (Last.fm still cleartext) | ✅ more (HTTPS, `exported=false`) |
| Feature breadth | 17,159 lines | ✅ **43,910 lines** — lyrics, WebDAV, equaliser, Room+FTS, WorkManager, updater |
| Reviewability | ✅ 2 new files, +13.7% | ⚠️ 2.9× size, single author, unreviewed |
| Test harness | ✅ 5 unit + 24 instrumented, mock ICY generator | ✅ 12 unit + 9 instrumented classes |
| Community adoption | ✅ 84 stars, 8 forks, published releases | ✅ 48 stars, published releases |

**The verdict:** take `morckx`'s *foundation* and `xueshi86`'s *features*. They are largely **disjoint packages** (`webdav/`, `lyrics/`, `ui/EqualizerActivity.java`, `database/`, `updater/`, `backup/`), so porting is low-conflict against a morckx base.

**Do not use as a base:** upstream (doesn't build, Play-ineligible, dead `jcenter`), `vietnux` (stale; commits compiled build artifacts), `baltamir1978` / `cddlsjy` / `daniellos525` (stubs and uploads with no lineage).
**Read but don't base on:** `fschroffner` (best Media3-session reference; 24.6% *smaller* than upstream, changed `applicationId`, build broken by its foojay pin), `atika` (head-unit adaptations), `sirstudly` (reconnect ideas; confirmed a morckx descendant).

### Repository layout for the new project

```
radio-droid/            ← new fork of morckx, GPL-3.0
  main                  ← tracks morckx
  feature/<item>        ← one branch per roadmap item
  vendor/xueshi86-port/ ← one commit per ported package
```
Keep `segler-alex/RadioDroid` as a second remote so upstream fixes stay mergeable.

> When the new project workspace is created (Phase 0), it should also receive an `AGENTS.md` (build/test commands, code conventions, the no-`jcenter` rule, the `targetSdk` policy) and a `PROJECT_STATUS.md` (phase tracker). Both are deliberately **not** created now — this audit did not create a new project workspace.

---

## 7. Recommended next implementation prompt

> Copy the block below as the next task. It is scoped to **Phase 0 + Phase 1** — deliberately small, because Phase 1 is where the regression risk lives.

---

### PROMPT — Phase 0: establish the modern base

```
Create the RadioDroid modernization workspace and establish a buildable,
Play-publishable baseline. Read the audit first:
  validation/radiodroid-audit/FINDINGS.md
  validation/radiodroid-audit/FORK_COMPARISON.md
  validation/radiodroid-audit/FEATURE_MATRIX.md
  validation/radiodroid-audit/ROADMAP.md

STEP 1 — Establish the base
  Create a new repository from morckx/RadioDroid (GPL-3.0, keep the licence
  and attribution). Branch `main` from its HEAD (8745ccb, v0.86.905).
  Add https://github.com/segler-alex/RadioDroid as a second remote named
  `upstream` so upstream fixes stay mergeable. Do NOT rebase onto upstream.

STEP 2 — Make the build reproducible
  - Pin and document: JDK 17, Gradle 9.7.1, AGP 9.4.0, compileSdk/targetSdk 37,
    minSdk 23.
  - Note: API 37 ships as the minor-versioned platform `platforms/android-37.0`;
    there is no plain `android-37` in the SDK catalogue.
  - Add a script that writes local.properties for the SDK path and runs a
    clean build. Verify `:app:assembleFreeDebug` succeeds and produces an APK.
  - Do NOT introduce jcenter() or any other retired repository.

STEP 3 — CI
  GitHub Actions on push and PR:
  - build :app:assembleFreeDebug and :app:assemblePlayDebug
  - run the unit tests
  - run the instrumented tests on an API 24 / 30 / 34 / 37 matrix
  - fail the build on lint errors
  CI must be green before anything else starts.

STEP 4 — Land the trivial fixes (Phase 0 merge set)
  a) morckx's mirror-host allowlist + availability probe
     (RadioBrowserServerManager.java), AND change the
     settings_check_radio_browser_server preference default to TRUE.
  b) HTTPS for the Last.fm endpoint in LfmMetadataSearcher.java.
  c) AlarmReceiver -> android:exported="false".
  d) Fix the duplicated station.Country in the Android Auto description.

STEP 5 — Documentation
  Add AGENTS.md (build/test commands, code conventions, the no-jcenter rule,
  the targetSdk policy, the Media3-first rule) and PROJECT_STATUS.md (a
  phase tracker mirroring ROADMAP.md §5).

CONSTRAINTS
  - Preserve the existing UX and all existing features. Do not remove or
    rename user-facing settings, strings, or preferences.
  - Do not change the applicationId, so existing installs upgrade in place.
  - Keep GPL-3.0. Attribute upstream, morckx, and any xueshi86 ported code.
  - No feature work in this phase beyond STEP 4.

ACCEPTANCE
  1. A clean checkout builds :app:assembleFreeDebug and :app:assemblePlayDebug
     with zero errors.
  2. CI is green, including the instrumented test matrix.
  3. The four STEP 4 fixes are present, each with a test where one is possible.
  4. AGENTS.md and PROJECT_STATUS.md exist and are accurate.
  5. No retired repository is referenced anywhere in the build.
```

---

### After that, the natural next prompt is Phase 1 (edge-to-edge, `POST_NOTIFICATIONS`, modern audio focus, deprecated-API removal) — **not** Phase 5 (favourites folders). Phase 1 is where the platform-correctness debt lives, and Phase 5's data-model change should be done *after* Phase 2 so it isn't built twice.

---

## 8. Confidence and limitations

**High confidence (empirically verified here):** build outcomes and artifacts for all 6 candidates; merge bases and commit counts for all forks; dependency-resolution failures; SDK/API-level constraints; the Play `targetSdk` deadline; every file:line citation in the companion documents.

**Medium confidence (static analysis only):** runtime behaviour of the MediaSession, the Android Auto browse trees, the ring buffer, the WebDAV restore path, the Room FTS search, and the lyrics providers. **No instrumented test was executed** — only builds.

**Known limitations of this audit:**
1. **No APK was installed or run.** No runtime behaviour was observed.
2. **`lint-baseline.xml` was not audited** in depth — xueshi86 sets `abortOnError true` with a baseline that suppresses findings including the exported-service warnings, so there may be more suppressed issues than the tables list.
3. **Automated report claims were cross-checked but not blindly trusted.** Two claims from automated analysis were **corrected against the source**: the upstream sleep timer *is* implemented (`PlayerService.java:415-436`), and upstream *does* ship dynamic + pinned shortcuts (`FavouriteManager.java:85-87`). A third claim — that fschroffner's `applicationVariants` block breaks AGP 9 — was also corrected: AGP 9.1.1 accepts it; the real fault is the foojay-resolver version pin.
4. **Translation quality was not assessed** — only locale counts.
5. **`ui_review/` in xueshi86 (2.1 MB of HTML) was inventoried, not parsed.**

---

## 9. Document index

| File | Contents |
|---|---|
| **`FINDINGS.md`** *(this file)* | Executive summary · build evidence · **top 10 ranked improvements** · code-level findings · base recommendation · **next implementation prompt** |
| **`FORK_COMPARISON.md`** | 211-repo landscape · merge-base lineage · build-system matrix · empirical build results · code-size metrics · per-fork feature deltas · scorecard |
| **`FEATURE_MATRIX.md`** | 130+ features × 6 repositories, classified ORIGINAL / FORK-ONLY / PARTIAL / BROKEN / MISSING / UNVERIFIED with file:line citations · "missing everywhere" list |
| **`ROADMAP.md`** | Base choice · fork improvements to merge · features to develop · **features to avoid** · 9 phases with dependencies, tests, milestones · iOS considerations · Last.fm options |
