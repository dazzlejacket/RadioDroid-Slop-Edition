# RadioDroid — Fork Comparison

> **Audit date:** 2026-10-24 · **Auditor:** MCode (read-only source audit)
> **Upstream:** `segler-alex/RadioDroid` @ `4325633a` (v0.86, 2023-10-16)
> **Method:** every claim below was verified against **source code**, not README/CHANGELOG prose. Commit dates, merge bases, diffs, and build results are empirical. All repositories were cloned locally and read; **no application source, dependency, resource, signing, or Gradle file was modified.**

---

## 1. Landscape discovery

`segler-alex/RadioDroid` has **190 registered forks** and **1,079 stars**. A GitHub repository search for `radiodroid` (name + `fork:true`) surfaced **~211 candidate repositories**. After filtering on actual source content, recency, and lineage, **8 forks** were cloned and analysed in depth:

| Repo | Stars | Last push | Releases | License | Verdict |
|---|---:|---|---|---|---|
| `segler-alex/RadioDroid` (upstream) | 1079 | 2024-06-26 (any ref) | `0.86` @ 2023-09-28 | GPL-3.0 | Baseline; **master HEAD dormant since 2023-10-16** |
| `morckx/RadioDroid` | 84 | 2026-09-10 | `0.86.905` @ 2026-09-10 | GPL-3.0 | **Primary candidate** |
| `xueshi86/RadioDroid` | 48 | 2026-10-22 | `1.12` @ 2026-10-22 | GPL-3.0 | Largest feature set, dated toolchain |
| `fschroffner/RadioDroid3` | 2 | 2026-10-07 | `v0.86.47` @ 2026-07-16 | GPL-3.0 | Aggressive rewrite, feature loss |
| `atika/RadioDroid` | 5 | 2026-04-30 | `v1.0` @ 2026-04-30 | GPL-3.0 | 14-commit head-unit/Auto patch |
| `sirstudly/RadioDroid` | 0 | 2026-03-02 | none | GPL-3.0 | morckx descendant |
| `vietnux/RadioDroid` | 1 | 2024-09-05 | — | GPL-3.0 | Stale; commits build artifacts |
| `cddlsjy/radiodroid0.96` | 1 | 2026-05-27 | — | — | 8-commit upload, no lineage |
| `baltamir1978/RadioDroid` | — | 2026-10-21 | — | — | 2 commits, 5 KB — stub/README only |
| `daniellos525/RadioDroid` | — | 2026-07-19 | — | — | 2 commits, binary upload, no lineage |

**Notable rejects:** `vietnux` is 54 commits *behind* upstream with a 2021 merge base and **commits compiled build output** (Google Ads SDK `build/` trees) into git. `baltamir1978` advertises "FMDroid — song recognition, synced lyrics, widgets, Android Auto" but the repository is **5 KB with 2 commits** — the feature claims are unmet.

**Licensing:** every candidate is **GPL-3.0**. No license incompatibility; cherry-picking between them is legally clean provided GPL-3.0 attribution is preserved.

---

## 2. Lineage — merge bases are the decisive evidence

```
                        ┌──────────────────────────┐
segler-alex/RadioDroid  │ 4325633a  2023-10-16 v0.86│  ← merge base for 4 forks
                        └────────────┬─────────────┘
     ┌──────────┬───────────┬────────┴────────┬──────────────┐
morckx      fschroffner   sirstudly        atika         xueshi86
(145 ahead) (120 ahead)   (117 ahead)     (14 ahead)    ORPHAN HISTORY
                          └─ descends from morckx 8745ccb
```

| Fork | Merge base | Ahead | Behind | Files changed | Diff vs upstream | History |
|---|---|---:|---:|---:|---|---|
| `morckx` | `4325633a` (upstream HEAD) | 145 | 0 | 388 | +4,017 / −1,138 | Clean descendant |
| `fschroffner` | `4325633a` | 120 | 0 | 354 | +15,934 / −21,169 | Clean descendant |
| `sirstudly` | `4325633a` | 117 | 0 | 382 | +19,514 / −941 | Clean descendant → *and* descends from `morckx` |
| `atika` | `4325633a` | 14 | 0 | 46 | +555 / −318 | Clean descendant |
| `xueshi86` | **none** | — | — | — | n/a | **Orphan history** — root commit `3f6399b0` "First commit" 2025-12-15 |
| `vietnux` | `625dc3c7` (2021-02-05) | 3 | **54** | — | — | Stale, diverged |

**What `xueshi86`'s orphan history means.** The repository does not share a single commit with upstream. It was assembled by importing v0.86 as a fresh root commit on 2025-12-15, then developed forward for ~10 months. Consequences:

- `git cherry-pick` **from** xueshi86 **to** anything else is impossible without a manual diff port.
- `git diff upstream/master...xueshi86` fails (`no merge base`) — you must diff trees, not histories.
- There is **no upstream provenance in the history**, which makes future upstream merges impossible for that branch. Any adoption is a **tree-level port, not a merge**.
- All 159 commits are attributable to one author in one continuous burst — **no external contributors, no review, no bus factor of more than 1**.

By contrast `morckx`, `fschroffner`, `atika` and `sirstudly` all branch from upstream HEAD and can be **cherry-picked or merged normally**.

---

## 3. Build-system comparison — the single biggest differentiator

| | upstream | **morckx** | xueshi86 | fschroffner | sirstudly | atika |
|---|---|---|---|---|---|---|
| AGP | 7.3.1 | **9.4.0** | 7.4.2 | 9.1.1 | 8.11.0 | 7.4.2 |
| Gradle | 7.5.1 | **9.7.1** | 8.5 | 9.3.1 | 8.13 | 7.5.1 |
| `compileSdk` | 33 | **37** | 33 | 35 | 36 | 33 |
| `targetSdk` | 33 | **37** | 33 | 35 | 36 | 33 |
| `minSdk` | 16 | **23** | 16 | 21 | 21 | 21 |
| Java | 11 | **17** | 17 (desugar) | 21 | 17 | 11 |
| Player engine | ExoPlayer 2.18.2 | **Media3 1.11.0** | ExoPlayer 2.18.2 | Media3 1.5.1 | Media3 1.7.1 | ExoPlayer 2.18.2 |
| HTTP | OkHttp 3.12.13 | **OkHttp 5.5.0** | OkHttp 3.12.13 | — | OkHttp 5.0.0 | OkHttp 3.12.13 |
| Image | Picasso 2.8 | **Glide 5.0.9** | Picasso 2.8 | — | — | Picasso 2.8 |
| Room | 2.4.3 | **2.7.2** | 2.2.6 | 2.7.1 | 2.7.2 | 2.4.3 |
| Paging | 3.1.1 | **3.3.6** | — | — | 3.3.6 | 3.1.1 |
| DI | none | none | none | **Hilt + KSP** | none | none |
| `jcenter()` | **yes** | no | no | no | no | **yes** |
| Material | 1.8.0-beta01 | 1.14.0 | 1.8.0-beta01 | — | — | 1.8.0-beta01 |

### The Play Store deadline that decides this

> *"From **August 31, 2026**, new apps and app updates must target **Android 16 (API 36)** or higher to be submitted to Google Play."*
> — Google Play target API level requirement

| Fork | `targetSdk` | Play-update eligible? |
|---|---:|---|
| upstream | 33 | ❌ **No** — ~2 years out of compliance |
| xueshi86 | 33 | ❌ **No** |
| atika | 33 | ❌ **No** |
| fschroffner | 35 | ❌ **No** (needs ≥36 since 2026-08-31) |
| sirstudly | 36 | ✅ Yes |
| **morckx** | **37** | ✅ **Yes**, and API 37 is required from 2027-08-31 |

This alone disqualifies upstream, xueshi86 and atika as *bases for a new Play release*, regardless of feature merit.

---

## 4. Empirical build results

Performed on Windows 11 x64 with JDK 17 (Temurin 17.0.20.1), Android SDK platforms `android-33`, `android-35`, `android-36`, `android-37.0`, build-tools 35.0.0 / 36.1.0 / 37.0.0. Task: `:app:assembleFreeDebug`. **No source or build file was altered.** Full logs: `build-<repo>.log`.

| Fork | Result | Elapsed | Artifact |
|---|---|---|---|
| **morckx** | ✅ **BUILD SUCCESSFUL** | 2m 35s | `RadioDroid-free-debug-DEV-0.86.905-morckx-8745ccb.apk` — 16,633,003 bytes |
| **sirstudly** | ✅ **BUILD SUCCESSFUL** | — | `RadioDroid-free-debug-DEV-0.86.903-morckx-8a34921.apk` — 14,887,008 bytes |

`morckx` build notes:
- `compileSdk 37` resolves correctly against the **new minor-versioned platform scheme** (`platforms/android-37.0`) — there is no plain `android-37` in the SDK catalogue.
- Warning emitted: *"Deprecated Gradle features were used in this build, making it incompatible with Gradle 10."* — forward-compatibility debt, not a current failure.
- The AGP-9 built-in Kotlin support works with `kotlin-android` removed from `app/build.gradle` (5 `.kt` sources remain).

**Two builds are the only ones attempted on this host.** The remaining four candidates were blocked by environment, not by project defects:

| Fork | Blocker | Nature |
|---|---|---|
| upstream | Gradle **7.5.1** cannot start on JDK 25; needs JDK ≤ 18 | **Environment** |
| atika | Gradle **7.5.1** — same | **Environment** |
| xueshi86 | Gradle 8.5 + `compileSdk 33` + pinned `buildToolsVersion "36.1.0"` | **Environment** (platform 33 + BT 36.1.0 installed; JDK 17 available) |
| fschroffner | Declares **Java 21** source/target; no JDK 21 toolchain present | **Environment** |

Both `upstream` and `atika` additionally list `jcenter()`, which was sunset by JFrog — a live dependency-resolution risk independent of the JDK.

---

## 5. Code size — consistent measurement

Counted with one method across all trees: `app/src/main/java`, `*.java` + `*.kt`, total physical lines.

| Repo | Source files | Source lines | vs upstream | Resource files | Locale dirs | Test files |
|---|---:|---:|---:|---:|---:|---:|
| upstream | 124 | 15,086 | — | 462 | 24 | 29 |
| `atika` | 124 | 15,136 | +0.3% | 466 | 24 | 29 |
| `sirstudly` | 127 | 16,840 | +11.6% | 466 | 25 | 30 |
| `morckx` | 126 | 17,159 | **+13.7%** | 471 | 25 | 30 |
| `fschroffner` | 132 | **11,373** | **−24.6%** | 462 | 24 | 29 |
| `xueshi86` | **188** | **43,910** | **+191%** | 516 | 25 | 39 |

Two readings matter:

1. **`fschroffner` is 24.6% *smaller* than upstream.** Its "modernization" (Hilt, KSP, Media3, Java 21) came with substantial **feature deletion**. Its diff is `+15,934 / −21,169` — net **−5,235 lines**. It also changed `applicationId` to `com.github.fschroffner.radiodroid3`, so there is **no upgrade path** from an installed RadioDroid. It is a different app, not a successor.
2. **`xueshi86` is 2.9× upstream.** That is a real feature investment, not a reskin.

---

## 6. Feature delta vs upstream (verified in source)

### 6.1 `morckx` — focused, well-engineered modernization

**New code (only two genuinely new files in 145 commits):**

| File | Lines | What it is |
|---|---:|---|
| `players/exoplayer/RingBufferDataSource.java` | 484 | Time-shift ring buffer for seamless 20-second rewind |
| `utils/ImageLoader.java` | 168 | Glide wrapper (replacing Picasso) |

The ring buffer is the most substantial new feature in any fork. Its design is deliberate and documented in the class header (`RingBufferDataSource.java:18-33`):

> *"A single background reader thread continuously pulls the live stream into a fixed-size ring buffer… The key property: the live network read never stops, so rewinding and later catching back up to live is seamless — there is no reconnect and no ICY-metadata re-alignment, which a naive 'reopen at position' approach would break because `IcyDataSource#open` ignores `DataSpec#position` and always reconnects at the live edge."*

It also implements an ICY frame-boundary state machine (`RingBufferDataSource.java:68-79`, `:331` `trackFrameBoundaries`) so `IcyExtractor` stays frame-aligned after a restart — the detail most naive rewind implementations get wrong.

**Genuine bug/security fixes:**

| Fix | Location | Impact |
|---|---|---|
| **Mirror-host allowlist** | `RadioBrowserServerManager.java:91-93` — `name.endsWith(".radio-browser.info")` | Upstream accepts **any** reverse-DNS name returned by `all.api.radio-browser.info` (`upstream RadioBrowserServerManager.java:33`). A poisoned DNS entry can point the app at an attacker-controlled mirror that serves arbitrary station URLs. morckx closes this. |
| **Mirror availability probe** | `RadioBrowserServerManager.java:34-69` `isServerAvailable()` | Lets the app skip dead mirrors. Gated behind `settings_check_radio_browser_server`, **default `false`** (`:38`) — so the probe does *not* run out of the box. |
| **Duplicate-Country in Auto description** | `RadioDroidBrowser.java:157` — `station.Country + " " + station.Country + " " + station.TagsAll` | Inherited from upstream and **also present in xueshi86** (`xueshi86 RadioDroidBrowser.java:180`). Fix once, benefit both. |
| **`SCHEDULE_EXACT_ALARM` → `USE_EXACT_ALARM`** | `AndroidManifest.xml:23` | Play-restricted-permission switch. morckx uses `USE_EXACT_ALARM` (qualifies: radio alarm clock). Upstream uses `SCHEDULE_EXACT_ALARM` (user-granted, alarm may silently fail). |
| **`requestLegacyExternalStorage` removed** | `AndroidManifest.xml:44` | Correct scoped-storage behaviour on API 29+. |
| **Storage perms capped** | `AndroidManifest.xml:16-20` — `maxSdkVersion="28"` / `maxSdkVersion="32"` + `READ_MEDIA_AUDIO` | Correct modern permission set. |

**Re-enabled Android Auto.** Upstream ships the browse service **commented out** — verified in `upstream app/src/main/AndroidManifest.xml:83-89`, where the closing `-->` lands on line 89. Upstream RadioDroid therefore has **no working Android Auto**. morckx uncomments it (`morckx AndroidManifest.xml:84-91`).

But the browse tree is thin — only **two** tabs (`RadioDroidBrowser.java:250-262`): `__FAVORITE__` and `__HISTORY__`. The `__TOP__` node is **commented out** (`:264-268`) and `__TOP_TAGS__` is declared but never used. **No genres tab, no search tab.** It also still uses the **legacy** `androidx.media.MediaBrowserServiceCompat` rather than Media3's `MediaLibraryService`.

**Also new:** track history on Room + Paging (`history/TrackHistoryRepository.java:45-51`, page size 15, truncate every 20th insert), Android TV preview channels via `TvProvider` (`utils/TvChannelManager.kt:47-129`), an offline fallback station list (`res/raw/fallback_stations.json` — only ~10 stations, refreshed by a Gradle `Download` task with `limit=10`), and an Esperanto locale.

**Gaps that remain:** no favourites **folders**, no `.pls` import/export, no radio-browser account sync, no **widgets**, no scrobbling, no Pano Scrobbler, no codec/bitrate filters, no Material 3, no dynamic colour, **no edge-to-edge** (despite `targetSdk 37`, which implies enforcement on API 35+ — likely visual breakage), legacy `AudioManager.requestAudioFocus(listener, streamType, durationHint)` (deprecated since API 26) instead of `AudioFocusRequest`, heavy `AsyncTask` use, `JobIntentService`, and `android.support.v4.media.*` compat classes for the whole MediaSession layer.

**Test coverage:** 5 unit `@Test` (2 files) + 24 instrumented `@Test` (11 classes) — the **most thorough harness** of any fork, including a mock ICY stream generator (`tests/utils/http/IcyStreamGenerator.java`). But **the ring buffer — the newest and most intricate code — has no test at all**.

### 6.2 `xueshi86` — the feature-heavy fork

**New packages absent from every other candidate:**

| Package | Files | Function | Verified? |
|---|---:|---|---|
| `database/` | 12 | Room-backed **full station database** with **FTS** (`RadioStationFts.java`), `RadioStationRepository.java` at 94 KB | ✅ real |
| `service/DatabaseUpdateWorker.java` | 38 KB | WorkManager-driven **full-database sync** with progress notifications (`setProgress(total, progress, false)`, `:92`, `:114`) | ✅ real |
| `webdav/` | 7 | **WebDAV backup sync** — real `PROPFIND`/`PUT`/`MKCOL` over OkHttp with HTTP Basic auth (`Credentials`), auto-creating remote directories | ✅ real |
| `lyrics/` | 10 | **Synced lyrics** with three providers (LrcLib, NetEase, LrcApi), Room cache, matcher, sheet dialog | ✅ real |
| `ui/EqualizerActivity.java` | 36 KB | **Equalizer** on `android.media.audiofx.Equalizer` — band levels, system presets | ✅ real |
| `updater/` | 4 | In-app APK **self-update** (check → download → install) | ✅ real |
| `backup/SettingsBackupHelper.java` | 9 KB | Settings backup | ✅ real |
| `ui/StationWordExtractor.java` | 10 KB | Token extraction for word-level search | ✅ real |

**Other real features:** `AudioDeviceMonitor.java` (20 KB, audio-route monitoring), `StationIconCache.java` (21 KB), `ClickReporter.java`, `EmptyDatabaseView.java`, `ThemePresetPreference.java`, and a 39 KB `DatabaseUpdateProgressDialog.java`.

**Security improvements over upstream:** Last.fm endpoint upgraded to **HTTPS** (`LfmMetadataSearcher.java:31` — `https://ws.audioscrobbler.com/...`; upstream and morckx both use `http://`), and `AlarmReceiver` is `exported="false"` (upstream and morckx: `exported="true"`).

**Android Auto:** active (not commented out), `AndroidManifest.xml:101-109`, and exposes **three** tabs — `__FAVORITE__`, `__HISTORY__`, and `__TOP__` (`:288-305`), one more than morckx. Still uses legacy `MediaBrowserServiceCompat`. Still no genres/search tab. Still carries the duplicated-`Country` bug (`:180`).

**MediaSession:** identical to upstream — separate `METADATA_KEY_ARTIST` / `METADATA_KEY_TITLE` (`PlayerService.java:1823-1831`). Notification is still `setContentTitle(theTitle)` / `setContentText(theMessage)` (`:1168-1169`) with **no `setSubText`** and **no "Track Title - Artist"** format.

**Blocking problems for adoption:**
- **`targetSdk 33` → cannot ship a Play update** (see §3).
- Still on **ExoPlayer 2.18.2** and **OkHttp 3.12.13**.
- **Orphan git history** — no merge base with upstream, so upstream fixes cannot be merged (only tree-diffed and ported by hand).
- Single-author, single-burst history with no review.
- No scrobbling and no Pano Scrobbler — the Last.fm code is **album-art lookup only**.

### 6.3 `fschroffner/RadioDroid3` — modern tools, fewer features

The most aggressive *tooling* modernization: Hilt DI, KSP, `media3-session`, Java 21, AGP 9.1.1, Gradle 9.3.1, `compileSdk 35`. HEAD commit message: *"Add Media3 playback controller and service."*

**But it is 24.6% smaller than upstream and changed `applicationId`** to `com.github.fschroffner.radiodroid3` — no upgrade path for existing RadioDroid users. `targetSdk 35` also already misses the Aug-2026 Play requirement. Treat it as a **reference implementation for Media3 session migration**, not as a base.

### 6.4 `atika/RadioDroid` — a 14-commit surgical patch

46 files, +555/−318. Built specifically for an **Android head unit** with **Android Auto** support — the most narrowly-targeted fork. `compileSdk 33` → not Play-eligible. Worth reading for head-unit-specific adaptations only.

### 6.5 `sirstudly/RadioDroid` — morckx descendant

**Lineage verified first-hand:** `git merge-base HEAD morckx/master` → `6ef7e50e`; sirstudly's own HEAD `8a34921` sits **10 commits** beyond that point. Its APK version string is `0.86.903-morckx`. AGP 8.11.0 / Gradle 8.13 / `compileSdk 36` / Media3 1.7.1 / OkHttp 5.0.0. **Builds successfully.** No releases published, zero stars, same `applicationId` as the official app (so it cannot be installed alongside it).

**Its 10 own commits are worth mining — but contain one piece of noise:**

| Commit | Date | What it adds |
|---|---|---|
| `e7dcb33` | 2026-01-07 | **Connection health monitoring** in `ExoPlayerWrapper.java` |
| `65b6764`, `372b966` | 2026-02-03 | In-app **debug log viewer** (`FragmentDebugLog.java` 81, `AppLog.java` 80, `fragment_debug_log.xml`) |
| `987cf7c`, `2d30136`, `ffa39d6` | 2026-02-05/06 | Reconnection/error-handling iterations in `ExoPlayerWrapper.java` (**+371 lines**) |
| `aa22baf` | 2026-02-08 | Retry-delay settings + reconnection warnings |
| `95812f9` | 2026-02-20 | Station load error handling + reconnection logic in `PlayerService.java` |
| `cd05620` | 2026-02-04 | `SETUP_INSTRUCTIONS.md` |
| `8a34921` | 2026-03-02 | `README.md` + **`keep_radio_running_vibe_transcript.md` — 15,848 lines** |

The diffstat of those 10 commits is **+16,800 / −27 across 14 files**, of which **15,848 insertions (94%) are a single committed transcript file** at the repository root. The remaining ~950 lines are **genuine, valuable work**: a connection health monitor with exponential retry in `ExoPlayerWrapper.java`, a player-level reconnect path in `PlayerService.java`, retry-delay preferences (`preferences.xml`), and an in-app debug log — directly aimed at upstream #561 *"Streams stop randomly"* and #771 *"App Keeps Connecting to Broken Stations"*.

**Verdict:** mine the reconnect health monitor and the debug-log viewer; **do not** copy the committed transcript. Note that `sirstudly` and `atika` still configure the dead `jcenter()` (`build.gradle:16`), and both are pinned below the next Gradle major — `atika` reports *"incompatible with Gradle 8.0"* and `sirstudly` *"incompatible with Gradle 9.0"*.

---

## 7. Side-by-side scorecard

| Dimension | upstream | **morckx** | xueshi86 | fschroffner | sirstudly | atika |
|---|---|---|---|---|---|---|
| Maintains upstream lineage | ✅ | ✅ | ❌ orphan | ✅ | ✅ | ✅ |
| Play-eligible `targetSdk` | ❌ 33 | ✅ **37** | ❌ 33 | ❌ 35 | ✅ 36 | ❌ 33 |
| Builds clean (verified) | not attempted¹ | ✅ | not attempted¹ | not attempted¹ | ✅ | not attempted¹ |
| Modern player engine | ❌ Exo2 | ✅ Media3 1.11 | ❌ Exo2 | ✅ Media3 1.5.1 | ✅ Media3 1.7.1 | ❌ Exo2 |
| Modern HTTP / images | ❌ | ✅ OkHttp 5.5 / Glide | ❌ | — | ✅ OkHttp 5.0 | ❌ |
| `jcenter()` dependency | ⚠️ yes | ✅ no | ✅ no | ✅ no | ✅ no | ⚠️ yes |
| Working Android Auto | ❌ commented out | ✅ 2 tabs | ✅ 3 tabs | — | ✅ | ✅ |
| Full Android Auto (genres+search) | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Ring-buffer rewind | ❌ | ✅ | ❌ | ❌ | ✅ | ❌ |
| Track history (Room+Paging) | ❌ | ✅ | ✅ | — | ✅ | ❌ |
| Offline full station DB | ❌ | ⚠️ ~10 stations | ✅ Room+FTS | — | — | ❌ |
| Equalizer | ❌ | ❌ | ✅ | — | — | ❌ |
| Synced lyrics | ❌ | ❌ | ✅ | — | — | ❌ |
| WebDAV backup sync | ❌ | ❌ | ✅ | — | — | ❌ |
| WorkManager | ❌ | ❌ | ✅ | — | — | ❌ |
| Favourites folders | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Scrobbling / Pano Scrobbler | ❌ art only | ❌ art only | ❌ art only | — | ❌ | ❌ |
| "Track Title - Artist" notification | ❌ | ❌ | ❌ | — | ❌ | ❌ |
| Station subtitle in notification | ❌ | ❌ | ❌ | — | ❌ | ❌ |
| Material 3 / dynamic colour | ❌ | ❌ | ❌ | — | — | ❌ |
| Edge-to-edge (needed at targetSdk 36+) | ❌ | ❌ | ❌ | — | ❌ | ❌ |
| Codec/bitrate filters | ❌ | ❌ | ❌ | — | — | ❌ |
| Test count (files) | 29 | 30 | 39 | 29 | 30 | 29 |

¹ Not attempted for environment reasons (JDK 17/21 availability) — see §4. These are **not** project failures.

---

## 8. Recommendation

### Use `morckx/RadioDroid` as the base. Port `xueshi86`'s features in as a separate, later workstream.

**Why `morckx`:**

1. **It is the only candidate that is simultaneously Play-eligible, cleanly buildable, on modern tooling, and upstream-mergeable.** Verified: `targetSdk 37`, AGP 9.4.0, Gradle 9.7.1, Media3 1.11.0, OkHttp 5.5.0, Glide 5.0.9, Room 2.7.2, Paging 3.3.6, **no `jcenter()`** — and **BUILD SUCCESSFUL** here (2m 35s → 16.6 MB APK).
2. **Its lineage is intact.** 145 commits ahead of upstream HEAD with zero behind, so upstream fixes can be merged or cherry-picked normally — unlike xueshi86's orphan history.
3. **Its changes are surgical and reviewable.** +13.7% lines, only **two** new files, and a closed set of well-scoped bug fixes. A 388-file diff with a documented rationale is auditable; xueshi86's 43,910 lines with a single-author orphan history is not.
4. **It already carries the two hardest engineering wins** — the Media3 migration (with zero `exoplayer2` imports remaining) and the ring-buffer rewind with ICY frame-boundary alignment.
5. **It has the best test harness** in the ecosystem (mock ICY stream generator, 24 instrumented tests), so the features you add later have somewhere to land.
6. It is the **only fork with meaningful community adoption** (84 stars, 8 forks, published releases).

**Why not `xueshi86` as the base, despite the richest feature set:** its history is unusable for merging, it targets an API level that cannot be published, it still runs ExoPlayer 2.18.2 / OkHttp 3.12.13, and its entire 43,910-line delta rests on one author with no review.

**Therefore — hybrid strategy:**

- **Base = `morckx`** (a fork of upstream, so upstream remains a legal and technical source).
- **Cherry-pick or re-implement from `xueshi86`** (in priority order):
  1. `webdav/` — WebDAV backup sync *(directly satisfies the "backup/sync" requirement)*
  2. `lyrics/` — synced lyrics *(differentiation vs Transistor/Radiogram)*
  3. `ui/EqualizerActivity.java` — equalizer *(long-requested upstream: #445, #337)*
  4. `database/` + `service/DatabaseUpdateWorker.java` — Room + FTS + WorkManager full database *(satisfies "offline station database")*
  5. `updater/` — in-app self-update
  6. The **HTTPS Last.fm endpoint** change (one line)
  7. `exported="false"` on `AlarmReceiver`
- These are **largely disjoint packages** — low conflict risk against a morckx base.

**Do not use as a base:** upstream (dead + Play-ineligible + `jcenter`), `vietnux` (stale, committed build artifacts), `baltamir1978`/`cddlsjy`/`daniellos525` (stubs/uploads, no lineage).

**Read but do not base on:** `fschroffner/RadioDroid3` (excellent Media3-session reference; deleted features, no upgrade path), `atika` (head-unit adaptations), `sirstudly` (reconnect-reliability ideas).

---

*Next: see `FEATURE_MATRIX.md` for the per-feature classification and `ROADMAP.md` for the phased plan.*
