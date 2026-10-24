# RadioDroid Modernization — Roadmap

> **Audit date:** 2026-10-24 · **Base recommendation:** `morckx/RadioDroid` (see `FORK_COMPARISON.md` §8)
> **Scope:** Android now. iOS and Last.fm scrobbling are *designed for* but **not started**.

---

## 1. Recommended base

### `morckx/RadioDroid` — as the long-lived base branch

| Criterion | Evidence |
|---|---|
| Play-publishable | `targetSdk 37`; Play requires ≥36 since 2026-08-31 and ≥37 from 2027-08-31 |
| Builds clean | **BUILD SUCCESSFUL** — 156 s, `RadioDroid-free-debug-DEV-0.86.905-morckx-8745ccb.apk` (16,633,003 bytes) |
| Upstream-mergeable | 145 commits ahead of upstream HEAD, **0 behind**, merge base `4325633a` |
| Modern player stack | Media3 1.11.0 — **zero `exoplayer2` imports remain** |
| Modern everything else | AGP 9.4.0 · Gradle 9.7.1 · JDK 17 · OkHttp 5.5.0 · Glide 5.0.9 · Room 2.7.2 · Paging 3.3.6 · Material 1.14.0 · **no `jcenter()`** |
| Reviewable delta | +13.7% lines, **only 2 new source files** in the whole fork |
| Test harness | 2 unit files + 11 instrumented classes, incl. a mock ICY stream generator |
| Adoption | 84 stars · 8 forks · published releases · GPL-3.0 |

**Why not the feature-heavier `xueshi86`:** orphan git history (no merge base with upstream → upstream fixes cannot be merged, only hand-ported), `targetSdk 33` (unpublishable), still on ExoPlayer 2.18.2 / OkHttp 3.12.13, and 43,910 lines of single-author unreviewed delta.

**Recommended repository topology**

```
radio-droid/                      ← new fork, GPL-3.0
  main                            ← tracks morckx (the modernization base)
  feature/…                       ← one branch per roadmap item
  vendor/xueshi86-port/…          ← ported xueshi86 packages, one commit per package
```

Keep **upstream `segler-alex/RadioDroid` as a second remote** so upstream fixes stay mergeable.

---

## 2. Fork improvements worth merging

Ordered by value ÷ risk. Every item is already implemented in some fork — this is *port work*, not invention.

### 2.1 Merge immediately — trivial, high value

| # | Item | From | Size | Risk | Why |
|---|---|---|---|---|---|
| M1 | **Mirror-host allowlist + availability probe** | morckx `RadioBrowserServerManager.java:34-69, 91-93` | ~15 lines | Very low | Fixes the #1 user complaint (upstream #1206 "Could not connect to radio browser server", 38 comments; #1265, 26 comments; #1205, 18 comments) **and** closes a rogue-DNS exposure (upstream accepts any reverse-DNS name) |
| M2 | **HTTPS Last.fm endpoint** | xueshi86 `LfmMetadataSearcher.java:31` | 1 line | Trivial | Upstream & morckx call `ws.audioscrobbler.com` over **cleartext HTTP** |
| M3 | **`AlarmReceiver` → `exported="false"`** | xueshi86 `AndroidManifest.xml:110` | 1 line | Trivial | Reduces attack surface |
| M4 | **Duplicate-`Country` fix in the Auto description** | fix in all three | 1 line | Trivial | `station.Country + " " + station.Country` — upstream, morckx `:157`, xueshi86 `:180` |
| M5 | **Remove `MaterialPopupMenu`/Picasso-transformations dead deps** | morckx / xueshi86 | 2 lines | Very low | The old JCenter coordinate `com.github.zawadz88.materialpopupmenu:material-popup-menu:3.4.0` **no longer resolves** — this is the exact reason upstream fails to build |

### 2.2 Merge early — meaningful, contained

| # | Item | From | Size | Risk | Why |
|---|---|---|---|---|---|
| M6 | **Media3 session layer** (`media3-session`, `MediaLibraryService`) | fschroffner (reference), fschroffner/RadioDroid3 | Large | **Medium** | morckx migrated the *player* to Media3 but left the whole MediaSession on legacy `android.support.v4.media.*`. Needed for Android Auto breadth, Pano Scrobbler, and Wear/car integration |
| M7 | **Ring-buffer rewind** (if not already inherited) | morckx `RingBufferDataSource.java` | 1 file + 3 call sites | Low | Differentiator vs Transistor/Radiogram |
| M8 | **Track history (Room + Paging)** | morckx `history/` | Medium | Low | upstream #1113 |
| M9 | **Modern audio focus (`AudioFocusRequest` + `AudioAttributes`)** | write fresh | Medium | Medium | `PlayerService.java:886-890` uses the API-26-deprecated overload; focus changes are also **silently ignored for MPD/proxy** (`:378-383`) |
| M10 | **Android TV preview channels** | morckx `utils/TvChannelManager.kt` | Low | Low | Real TV support |

### 2.3 Port later — feature work, larger surface

| # | Item | From | Size | Risk | Notes |
|---|---|---|---|---|---|
| M11 | **WebDAV backup sync** | xueshi86 `webdav/` (7 files) | Medium | Medium | Satisfies the "backup/export/import" requirement with cross-device sync |
| M12 | **Equalizer** | xueshi86 `ui/EqualizerActivity.java` | Low-Med | Medium | upstream #445, #337 |
| M13 | **Room + FTS full station database** | xueshi86 `database/` | Medium-High | Medium | Satisfies "offline station database"; needs careful migration from the SharedPreferences favourites model |
| M14 | **WorkManager full-DB sync + progress** | xueshi86 `service/DatabaseUpdateWorker.java` | Medium | Medium | Depends on M13 |
| M15 | **Synced lyrics** | xueshi86 `lyrics/` (10 files) | Medium | Medium | Differentiation; needs a clear legal/ToS review of NetEase/LrcLib providers |
| M16 | **In-app self-update** | xueshi86 `updater/` | Low | Medium | Useful for F-Droid-style distribution; Play would use its own mechanism |
| M17 | **Settings backup helper** | xueshi86 `backup/SettingsBackupHelper.java` | Low | Low | — |
| M18 | **Station icon cache** | xueshi86 `service/StationIconCache.java` | Medium | Low | Perf/battery |
| M19 | **Audio device routing monitor** | xueshi86 `service/AudioDeviceMonitor.java` | Medium | Medium | Bluetooth/USB-audio correctness |
| M20 | **Reconnect health monitor + retry policy** | sirstudly `ExoPlayerWrapper.java` (+371 lines across 5 commits `e7dcb33`…`95812f9`), `PlayerService.java`, retry-delay preferences in `preferences.xml` | Medium | Medium | Directly targets upstream #561 "Streams stop randomly" and #771 "App Keeps Connecting to Broken Stations". **Copy the code, not the 15,848-line `keep_radio_running_vibe_transcript.md` that sirstudly committed to its repo root.** |
| M21 | **In-app debug log viewer** | sirstudly `FragmentDebugLog.java`, `AppLog.java`, `layout/fragment_debug_log.xml` | Low | Low | Genuine supportability win: lets users report a stream failure without a cable. Combine with the station-URL logging that is currently only `e.printStackTrace()` |

---

## 3. Missing features worth developing

Greenfield — **not present in any fork.**

### 3.1 Must-have (blocking for a "best modern RadioDroid")

| # | Feature | Demand evidence | Technical approach | Difficulty | Regression risk | Dependencies |
|---|---|---|---|---|---|---|
| **F1** | **Edge-to-edge** | Mandatory at `targetSdk 36+` (API 35 enforces it) | `enableEdgeToEdge()` + `WindowInsetsCompat` on `ActivityMain` / `FragmentPlayerFull` / bottom-sheet; replace `android:fitsSystemWindows="true"` (`layout_main.xml:28,34`) | **Medium** | **High** — visual regressions across the player, bottom sheet, dialogs, and the IME path (`ActivityMain.java:742-743` uses `show(WindowInsets.Type.ime())`) | none — do it **first**, before any UI work |
| **F2** | **Notification "Track Title - Artist" + station subtitle** | Explicit project requirement; upstream #1209 | Compose the title from `liveInfo.getTrack()` / `getArtist()`; put the **station name in `setSubText()`**; keep `METADATA_KEY_TITLE`/`ARTIST`/`ALBUM` aligned so car screens and Pano agree | Low | Low — string formatting only | F4 (needs a reliable artist/track split) |
| **F3** | **Real ID3 + HLS metadata parsing** | upstream #788, #822, #1209 | Parse `TIT2`/`TPE1` from `Id3Frame` (currently **logged and discarded** at `ExoPlayerWrapper.java:389-390`); surface HLS variant metadata instead of short-circuiting at `IcyDataSource.java:164-165` | **Medium-High** | Medium | Media3 extractor work |
| **F4** | **Robust artist/track splitting** | upstream #1209, #65 | Configurable separators; handle artist names containing hyphens; strip SHOUTcast ad prefixes; fall back gracefully | Low | Low | — |
| **F5** | **Favourites folders / groups** | upstream #978, #1117, #126 (the most-requested organisation feature) | A `folder` column on the station model + a folder manager UI + drag-to-folder; migrate the flat JSON list | **High** | **High** — touches favourites, the adapter, the station dialog, and the M3U round-trip | M13 (Room model) strongly preferred; a JSON-blob approach is possible but repeats the current scaling problem |
| **F6** | **Full Android Auto: genres + search** | upstream #1150 (24 comments), #436 | Add `__TOP_TAGS__` and a search node to the browse tree; implement `onSearch`; use Media3 `MediaLibraryService` | Medium | Medium | M6 |
| **F7** | **`POST_NOTIFICATIONS` runtime request** | Required for API 33+; **declared but never requested** in every fork | Request at first playback, with a rationale dialog | Low | Low | — |
| **F8** | **Widgets** | upstream #313 | `AppWidgetProvider` + `RemoteViews` showing favourites + playback state | Low-Med | Low | F5 (folders make widgets useful) |

### 3.2 High-value, clearly wanted

| # | Feature | Demand evidence | Technical approach | Difficulty | Regression risk | Dependencies |
|---|---|---|---|---|---|---|
| **F9** | **Codec / bitrate filters** | Radio Browser API supports `?codec=`, `?bitrateMin/Max=`; the data is already in `DataRadioStation` | Extend the `SearchStyle` enum (`StationsFilter.java:45-50`) + filter UI | Low | Low | — |
| **F10** | **Geo discovery / "stations near me"** | Radio Garden's signature feature; API exposes `hasGeoInfo`, `latitude`, `geoip` | Radio Browser geo endpoints + a map or country-distance view | Medium | Low | M13 |
| **F11** | **Pre-recording (capture the *current* track)** | upstream #437, #1213 | **Reuse M7's ring buffer** — write the ring to disk when recording starts | Medium | Medium | M7 |
| **F12** | **Reconnect / retry policy** | upstream #561, #771, #869 (buffering) | Exponential backoff, health-check the resolved URL before playing, detect a dead stream and auto-advance | Medium | Medium | M7 |
| **F13** | **PLS import/export** | — | `File1=`/`Title1=`/`Length1=` parser alongside the M3U reader (`StationSaveManager.java:659-712`) | Low | Low | — |
| **F14** | **Radio Browser account sync** | — | Two-way sync via the radio-browser favourites API using the UUID marker already emitted (`#RADIOBROWSERUUID:`) | Medium | Medium | M13 |
| **F15** | **Station dedup (stream variants)** | upstream #65 | Canonicalise URLs (strip redundant path/query) before adding to favourites | Low | Low | — |
| **F16** | **User-configurable sorting** | — | Sort favourites by name/country/tag/bitrate/recently-added; persist the choice | Low | Low | F5 |
| **F17** | **Material 3 + dynamic colour** | — | Migrate `styles.xml` to `Theme.Material3.*`; `DynamicColors.applyToActivitiesIfAvailable` | Medium | **High** — a full visual re-skin; do it as an isolated, opt-in theme | — |
| **F18** | **Google Assistant / voice control** | upstream #428 | Strengthen `onPlayFromSearch`; support "play jazz from Berlin" → tag + country filters | Medium | Low | F6 |

### 3.3 Nice-to-have

| # | Feature | Notes |
|---|---|---|
| F19 | Podcast / RSS support | upstream #369 — a different product; defer |
| F20 | "Track history favourites" | upstream #1113 — pin a history entry to favourites |
| F21 | Compact/dense layout options | upstream #1018 — `compact_style` exists; extend |
| F22 | AMOLED theme | upstream #577 |
| F23 | Per-station audio device routing | M19 |
| F24 | Google Home / Cast via Media3 Cast | `media3-cast`; legacy Cast SDK is end-of-life |

---

## 4. Features to avoid

| Avoid | Why |
|---|---|
| **Rewriting the app in Kotlin** | upstream #901 asks for it, but the code is 95% Java and stable. A rewrite discards 15 k lines of battle-tested behaviour, the M3U/ICYC/Alarm edge cases, and the test harness. **Port forward, don't rewrite.** |
| **Replacing ExoPlayer/Media3 with a custom player** | Media3 is the reference implementation for every format and edge case the app needs |
| **Full offline database *before* the favourites model is right** | Ship folders/sync *on* a Room model, or the migration cost doubles |
| **A proprietary sync backend / account system** | Kills the F-Droid-sideload story and adds a running cost. WebDAV gives users sync with **zero infrastructure** |
| **Synced lyrics via unofficial Chinese providers as a headline feature** | xueshi86's NetEase provider carries licensing/ToS risk. Ship it as an *optional*, clearly-labelled pluggable provider behind a `LyricsProvider` interface |
| **Built-in "recommendation engine" / AI curation** | Out of scope for a radio client, no clear accuracy bar, and a privacy liability |
| **In-app APK sideloading for Play builds** | Play rejects it. Keep the updater for F-Droid builds only, behind a build-type flag |
| **Bundling a hardcoded Last.fm API key** | upstream requires a *user-supplied* key. Bundling one is a ToS violation and leaks your key to every install |
| **Adding more flavors** | `play`/`free` already exist; adding more multiplies build matrix cost for no user benefit |
| **Removing the MPD / external-player / proxy paths** | Niche but beloved by power users; they are also the fallback when the bundled player fails |
| **Chrome/Android Auto "search" that isn't supported** | Better to expose genres + Top + Recent properly than to ship a search node that returns nothing |
| **A 0-byte or dead source file** | morckx still carries `ActivityRadioStationDetail.java` at 0 bytes and a dead `playlist/PlaylistM3U.java` — remove these in a cleanup pass |

---

## 5. Phased roadmap

Each phase lists **dependencies**, **tests**, and a **milestone** that is independently shippable.

### Phase 0 — Base & reproducibility *(no new features)*
**Depends on:** — | **Risk**: Low | **Effort**: Small

- Fork `morckx/RadioDroid` → `main`; add `segler-alex/RadioDroid` as `upstream`.
- Pin the toolchain in the repo: JDK 17, Gradle 9.7.1, AGP 9.4.0, SDK platform 37.
- Reproducible-build script; document the exact `local.properties` / SDK path.
- CI: build `:app:assembleFreeDebug` + `:app:assemblePlayDebug` + unit tests on the API 24/30/34/37 matrix; add a **release** build with proper signing.
- **Merge M1–M5** (trivial fixes) immediately.
- **Tests**: CI must be green before anything else starts.
- **Milestone**: a signed, installable `0.87.0` release with Play-eligible `targetSdk 37`.

### Phase 1 — Platform correctness *(must precede all UI work)*
**Depends on:** Phase 0 | **Risk**: Medium-High | **Effort**: Medium

- **F1 Edge-to-edge** — `enableEdgeToEdge()`; replace `fitsSystemWindows`; migrate insets.
- **F7 `POST_NOTIFICATIONS`** runtime request.
- **M9 Modern audio focus** + stop ignoring focus changes for MPD/proxy.
- Remove the deprecated `JobIntentService`, `onBackPressed()`, `CONNECTIVITY_ACTION`; migrate `requestPermissions` → `ActivityResultContracts`.
- Fix `StationSaveManager` synchronous `commit()` → `apply()` + background serialisation.
- Fix the redundant per-UUID network call in M3U import (`StationSaveManager.java:675`).
- **Tests**: instrumented test asserting the notification appears on API 33+ without a crash; a unit test for the favourites serialiser.
- **Milestone**: `0.88.0` — visually correct on API 35–37, no deprecated-API warnings, no ANR on favourites write.

### Phase 2 — Metadata & notification quality
**Depends on**: Phase 1 | **Risk**: Medium | **Effort**: Medium

- **F2** notification = `Track Title - Artist` + station subtitle; keep MediaSession TITLE/ARTIST/ALBUM consistent with it.
- **F4** robust artist/track splitting (configurable separators, hyphen-safe).
- **F3** real ID3 (`TIT2`/`TPE1`) parsing; surface HLS metadata.
- **M6** migrate the MediaSession to **Media3** (`media3-session`, `MediaLibraryService`).
- **Tests**: extend the existing mock-ICY generator (`tests/utils/http/IcyStreamGenerator.java`) with hyphen-advert and ID3 fixtures; assert `MediaMetadataCompat.TITLE`/`ARTIST` values; assert the notification text format.
- **Milestone**: `0.89.0` — the lock screen, the car head unit, and a Bluetooth headset all show *the same* title/artist, correctly split.

### Phase 3 — Reliability
**Depends on**: Phase 1 | **Risk**: Medium | **Effort**: Medium

- **M7** ring-buffer rewind (if not already in the base) — **and write the missing unit tests for it**.
- **F12** reconnect/backoff policy + dead-stream detection.
- **F11** pre-recording (capture the current track) built on the ring buffer.
- **M20** merge sirstudly's "uninterrupted" ideas.
- **Tests**: a `RingBufferDataSourceTest` (wraparound, frame-boundary snap, rewind clamping) — **this code is currently untested**; a reconnect test against a mock server that drops the connection.
- **Milestone**: `0.90.0` — survives network drops; −15 s rewind; recording captures the track you actually heard.

### Phase 4 — Android Auto & TV completeness
**Depends on**: Phase 2 | **Risk**: Medium | **Effort**: Medium

- **F6** genres + search nodes in the browse tree; Top/Recent/Favourites all live.
- Replace the legacy `MediaBrowserServiceCompat` with Media3 `MediaLibraryService`.
- Fix the duplicated-`Country` description; use the correct icon for History.
- Add `onSetRating` so the car UI can favourite a station (supported by `MediaSession`).
- **M10** TV preview channels (if not already in base).
- **Tests**: an instrumented `MediaBrowserServiceCompat`/`MediaLibraryService` test asserting the root exposes the expected node ids and children.
- **Milestone**: `0.91.0` — a fully browsable Android Auto experience: Favourites, Genres, Top, Recent, Search.

### Phase 5 — Favourites organisation & discovery
**Depends on**: Phase 4 | **Risk**: High | **Effort**: Large

- **M13** Room + FTS station model, replacing the SharedPreferences JSON blob.
- **F5** folders/groups + folder manager UI + drag-to-folder.
- **F16** user-configurable sorting.
- **F15** station dedup.
- **F9** codec/bitrate filters.
- **M14** WorkManager full-DB sync with progress; **M18** station icon cache.
- **F10** geo discovery.
- **M11** WebDAV backup sync + **F14** radio-browser account sync.
- **F13** PLS import/export.
- **Tests**: Room migration test; a favourites round-trip test (add → folder → sort → export → import → identical); a WebDAV test against a mock server.
- **Milestone**: `1.0.0` — folders, real backup/sync, a searchable offline database.

### Phase 6 — Extras & delight
**Depends on**: Phase 5 | **Risk**: Medium | **Effort**: Medium

- **M12** equalizer; **F8** widgets; **M15** synced lyrics behind a pluggable `LyricsProvider`; **M16** self-update (non-Play builds only); **F17** Material 3 + dynamic colour **as an opt-in theme**; **M19** audio-device routing.
- **Tests**: an equalizer round-trip test (band levels persist); a widget smoke test.
- **Milestone**: `1.1.0`.

### Phase 7 — Scrobbling (Last.fm) — *designed here, built later*
**Depends on**: Phase 2 | **Risk**: Medium | **Effort**: Medium — see §7.

### Phase 8 — iOS readiness — *design only*
**Depends on**: Phase 5 | See §6. **No iOS code in this roadmap.**

---

## 6. Future iOS architecture — considerations only, no implementation

**Constraint:** iOS is explicitly *not now*. The goal here is to avoid decisions in Phases 1–6 that would make iOS expensive later.

1. **Keep the domain model platform-neutral.** Station / genre / country / language / codec / bitrate are plain data. Mirror them 1:1 with the Radio Browser API field names so an iOS client can reuse the same API calls without a translation layer.
2. **Extract pure logic into a shared library.** The highest-value shared code is *not* UI — it is:
   - **ICY `StreamTitle` parsing and artist/track splitting** (fix F4 in a way that is language-agnostic and unit-testable)
   - **ID3 frame extraction**
   - **Last.fm signing and scrobble timing**
   - **M3U / PLS parsing**
   These are pure functions with no Android dependencies → a **Kotlin Multiplatform** shared module is the pragmatic route (Swift has no equivalent maturity). Do **not** attempt shared UI.
3. **Do not use Compose Multiplatform.** It would put the Android UI at the mercy of an iOS-quality UI layer. Keep Android's UI native (Views → Compose when ready) and write a separate iOS UI in SwiftUI. Share the data and logic layers only.
4. **Map the session model, not the code.** `MediaSession` TITLE/ARTIST/ALBUM map to `MPNowPlayingInfoCenter` (`MPMediaItemPropertyTitle` / `...Artist` / `...AlbumTitle`) and `MPRemoteCommandCenter`. Designing F2 to emit *separate* title/artist/album fields (rather than one composed string) means iOS can present them natively.
5. **The Android Auto browse tree maps to `MPMediaLibrary`/CarPlay browse roots.** Designing F6's node model with stable string ids (`__FAVORITE__`, `__GENRE__`, `__RECENT__`, `__SEARCH__`) — as the existing code already does — makes a CarPlay browse tree a port, not a redesign.
6. **Keep the sync protocol platform-neutral.** WebDAV (M11) is chosen partly because **iOS has mature WebDAV clients** — a first-party sync backend would be pure overhead. This is a strong, concrete reason to prefer WebDAV over a custom backend.
7. **Do not use the radio-browser UUID prefix as a sync protocol.** `#RADIOBROWSERUUID:` is a one-way export marker; a real sync protocol must be defined once and shared (define it in the shared library).
8. **iOS constraints to design around now:** background audio requires the `AVAudioSession` category + a proper background mode; ICY metadata needs a custom `AVAssetResourceLoader` or an `AVPlayer` item with `timedMetadata`; there is **no equivalent of Android's `MediaBrowserService`** — CarPlay is the analogue; and the iOS app cannot read another app's Now Playing info the way Pano Scrobbler does on Android, so **direct scrobbling is the only path on iOS** — which makes Phase 7's shared scrobbling module valuable for iOS too.
9. **Licence:** GPL-3.0 is GPL-3.0 for the whole work. Any iOS app derived from this codebase must comply with the GPL (Apple's App Store distribution terms have historically been incompatible with GPL §6 anti-circumvention requirements — this needs legal review *before* any iOS work, and may independently force a **clean-room reimplementation** of the shared logic from a specification rather than shared source).

---

## 7. Last.fm integration options

### The honest starting point

**No RadioDroid fork has ever scrobbled to Last.fm.** All of them use the Last.fm API for **album-art lookup only** — `LfmMetadataSearcher.java` calls `track.getInfo` and extracts image URLs. The `last_fm_api_key` is a **user-supplied** preference (`FragmentPlayerFull.java:676`), with no bundled key and no entry in `preferences.xml`.

That existing behaviour must be **preserved** — it is the only Last.fm feature users have today.

### Option A — Rely on Pano Scrobbler *(recommended default; zero code)*

Pano Scrobbler (v4.47, 2026-10-13) is explicitly designed to *"scrobble from anything which produces audio with metadata"* — it **reads other apps' `MediaSession` metadata** rather than requiring an integration.

For RadioDroid to be Pano-compatible, the requirement is therefore **not** a Pano API — it is that RadioDroid emits **correct, separate `MediaSession` TITLE and ARTIST fields**. It already does (`PlayerService.java:1104-1113`), which is why Pano works with RadioDroid today for the metadata it can parse.

**Action:** complete **F2** (title/artist/subtitle) and **F3/F4** (correct artist/track splitting and ID3), and the Pano path is materially improved with **no API key, no scrobble logic, and no privacy cost**. Add a one-line help note pointing users at Pano.

**Cost:** Low. **Risk:** Low. **Privacy:** Best — the user chooses whether to scrobble.

### Option B — Direct scrobbling inside RadioDroid *(opt-in)*

Implement the Last.fm API directly:
- `user.updateNowPlaying` → `track.updateNowPlaying` with `artist`, `track`, `album`, `chosenByUser=0` (radio streams are station-chosen, not user-chosen — a detail that matters for Last.fm's rules)
- `track.scrobble` after **half the track duration** or 4 minutes, whichever comes first; for radio, a fixed dwell rule (e.g. 30 s) is the practical approach
- API signature: MD5 of sorted parameter keys + shared secret; session key from `auth.getMobileSession` (or token auth); store the session key in EncryptedSharedPreferences
- Rate limiting is already available — `utils/RateLimiter.java` is used by the Last.fm searcher

**Cost:** Medium-High (session management, signature, retry, offline queue). **Risk:** Medium (a queue for offline scrobbles is required; getting it wrong pollutes users' Last.fm profiles). **Privacy:** The user must explicitly opt in, and the existing album-art key becomes a real credential.

### Option C — Hybrid *(recommended end state)*

- **Default:** Option A (Pano) — no key, no account, zero privacy cost.
- **Opt-in:** Option B, behind an explicit toggle, for users who do not want Pano.
- Share the scrobble-formatting logic (track duration rules, `chosenByUser`, signature) in the **shared library** so iOS can reuse it later (§6.8).
- Keep the **album-art lookup** exactly as-is, with only the HTTPS upgrade (M2) applied.

### Preserving existing functionality — explicit requirements

1. **Album-art lookup must not regress.** It is the only Last.fm feature that exists today. Any refactor must keep `LfmMetadataSearcher` working — including the `RateLimiter` behaviour and the per-track artist/title gate at `FragmentPlayerFull.java:678-679`.
2. **Never bundle an API key.** Keep the user-supplied key model. A bundled key is a ToS violation and a leaked credential.
3. **Upgrade to HTTPS** (M2) without changing the API surface.
4. **Do not require an account for core playback.** Scrobbling must remain strictly optional.
5. **Keep the existing `last_fm_api_key` preference key** so users' saved keys survive the upgrade.

---

## 8. Dependency graph

```
Phase 0 (base + M1–M5)
   │
   ├─► Phase 1 (edge-to-edge, permissions, audio focus, deprecations)
   │      │
   │      ├─► Phase 2 (F2 notification, F4 splitting, F3 ID3/HLS, M6 Media3 session)
   │      │      │
   │      │      ├─► Phase 4 (F6 Android Auto genres+search, TV channels)
   │      │      │
   │      │      └─► Phase 7 (scrobbling)
   │      │
   │      └─► Phase 3 (M7 rewind, F12 reconnect, F11 pre-record)
   │             │
   │             └─► (M11 WebDAV sync port from xueshi86)
   │
   └─► Phase 5 (M13 Room+FTS, F5 folders, F16 sort, F9 filters, M14 sync, F10 geo, F14 sync)
            │
            ├─► Phase 6 (equalizer, widgets, lyrics, updater, Material 3)
            └─► Phase 8 (iOS design only)
```

**Critical path:** Phase 0 → Phase 1 → Phase 2 → Phase 5 → Phase 6.
Phase 3 and Phase 4 branch off Phase 1/2 and can run in parallel.
Phase 5 is the largest and highest-risk phase — **do not start it before Phase 2 lands**, or the Room migration will be redone.

---

## 9. Test strategy

| Layer | Target | Notes |
|---|---|---|
| Unit (JVM) | **≥ 60% of `app/src/main` lines** | Priority targets: `StreamLiveInfo` splitting, `RingBufferDataSource`, M3U/PLS parsers, Last.fm signing, the favourites serialiser, `RadioBrowserServerManager` allowlist |
| Instrumented (Espresso) | Every major screen + the service | The existing 11-class harness is a good base; add notification, widget, and MediaSession assertions |
| Mock infrastructure | Keep and extend | `MockHttpDispatcher`, `HttpToMockInterceptor`, `IcyStreamGenerator` already exist — add ID3 and HLS fixtures |
| Media-library test | New | Assert the Android Auto browse tree's node ids and children |
| Build matrix | API 24 / 30 / 34 / 37 | Existing morckx CI already runs an instrumented matrix — extend it |
| **Regression gate** | **Every phase** | A phase is not "done" until CI is green on the full matrix |

---

*Companion documents: `FINDINGS.md` (executive summary + ranked top-10 + next prompt) · `FORK_COMPARISON.md` (lineage, build evidence, base decision) · `FEATURE_MATRIX.md` (per-feature classification).*
