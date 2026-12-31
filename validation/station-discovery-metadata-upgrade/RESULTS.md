# Station Discovery Upgrade, Modular Music Recognition & Station Metadata Fixes — Validation Report

**Date:** 2026-12-30  
**Product Repo:** `radiodroid-modern/` (branch `feature/phase6-scheduled-recording`)  
**Device Verification:** Not verified on a physical device or emulator in this run (verified via JUnit 5 unit tests, live HTTP endpoint probes against actual published catalogs and playlists, Android lint, and full `free` + `play` APK builds).

---

## 1. Station Discovery Upgrade — Catalog Research & Live Verification

Radio Browser remains intact and fully functional. Seven additional scalable, legitimate, zero-external-server providers were researched, live-verified, and implemented under `net.programmierecke.radiodroid2.discovery.catalog`:

| Provider / Collection | Official Source Endpoint | Live Station Count | Latency | Radio Browser Baseline Comparison | Notes |
|---|---|---:|---:|---|---|
| **YouRadio / Exclusive Radio** | `https://manager.uber.radio/api/public/style/slug/all-stations` | **629** | 446 ms | `0` hits for `"exclusively beatles"` | Official JSON API behind `you.radio/style/all-stations`; includes artist, genre, and era channels with artwork (`manager.uber.radio/static/uploads/station/{logo}`). |
| **YouRadio Music Vault (1950–2026)** | `https://manager.uber.radio/api/public/style/slug/music-vault` | **77** | 98 ms | `0` hits for `"ticktock 1985"` | Official JSON API behind `you.radio/style/music-vault`; individual year stations 1950 through 2026. |
| **RADIO BOB!** | `https://www.radiobob.de/radiobob/empfang/livestream` | **62** | 864 ms | `136` fragmented/duplicate entries | Official livestream directory; prefers 192 kbps MP3 (`streams.radiobob.de/.../mp3-192`) with 64 kbps AAC fallback; covers rock, metal, decades, and dedicated artist channels. |
| **Miled Music** | `https://miledmusic.com/` | **40** | 611 ms | `3` entries (**+1,233% coverage**) | Official homepage stream directory (`miledmusic*-cybertec.radioca.st/stream`) with cover art and decade/genre metadata. |
| **SomaFM** | `https://somafm.com/channels.json` | **51** | 390 ms | Partial | Official public JSON catalog with 256px artwork and 128k AAC streams. |
| **Radio Paradise** | `https://api.radioparadise.com/api/list_chan` | **20** | 338 ms | Partial | Official channel list API (10 channels × FLAC + 128k AAC). |
| **NTS Radio & Infinite Mixtapes** | `https://www.nts.live/api/v2/mixtapes` | **18** | 121 ms | Partial | 2 live channels + 16 official Infinite Mixtapes from NTS v2 API. |
| **laut.fm** | `https://api.laut.fm/stations?limit=100` & `/search/stations` | **100** cached + **17,266** live-searchable | 632 ms | Partial | Official documented public REST API (`api.laut.fm`) covering thousands of niche, artist, decade, and genre stations. |

### Totals & Deduplication
- **Cached unique stations across 8 browsable collections:** **997** (0 intra-catalog duplicates after `CatalogDeduplicator`)
- **Live-searchable remote directory (laut.fm):** **17,266** stations
- **Total expanded coverage alongside Radio Browser:** **18,163+** stations
- **Deduplication (`CatalogDeduplicator`):** Canonicalizes stream URLs (normalizing `http`/`https`, default ports, trailing slashes) and `(normalized name + host)` across Radio Browser, imported/manual stations, and all additional catalogs. Preserves user favorites/imported stations first, enriches missing icons on existing Radio Browser entries, and records duplicate counts.
- **Caching & Resilience:** `CatalogCacheStore` writes atomic per-provider JSON files with 24-hour TTL (`DEFAULT_TTL_MS`). `StationCatalogManager` fetches providers in parallel with bounded timeouts; any unavailable provider degrades gracefully to its local cache (or empty list) without blocking Radio Browser or other providers.
- **UI & Search Integration:**
  - `StationsFilter.searchGlobal()` now merges Radio Browser + local imported/manual stations + all additional catalog providers, supporting artist, network, genre, decade/year (e.g., `80s`, `1985`, `80er`), and country queries.
  - New **Radio Networks** screen (`FragmentNetworks`, drawer item `nav_item_networks`, dedicated strings file `strings_networks.xml`) lets users browse all 8 collections, filter/search across networks, pull-to-refresh catalogs, and play/favorite any station directly.

---

## 2. Bonus: Apple ShazamKit for Android & Modular Music Recognition Resilience

### Apple ShazamKit Investigation (`https://developer.apple.com/shazamkit/android/`)
- **Compatibility:** Android API 23+, distributed as a closed-source proprietary `.aar` via the Apple Developer Portal.
- **Licensing:** Proprietary Apple SDK license — **not GPL-3.0 compatible** to bundle/redistribute inside a GPL-3.0 app without a linking exception.
- **Authentication & Cost:** Requires an **Apple Developer Program membership (\$99 USD/year)** to create a Media ID and private key and sign JWT developer tokens (`DeveloperTokenProvider`, max 6-month expiry). Apple does not publish per-request usage fees beyond program membership.
- **Continuous Recognition:** Supports `StreamingSession` fed with 16-bit mono PCM buffers directly (compatible with `SrmAudioTap` without requiring microphone permissions), subject to Android foreground service limits when backgrounded.

### Modular Architecture & Isolation (`station/live/metadata/recognition/`)
- Defined `MusicRecognitionProvider` interface with four independently toggleable providers:
  1. `SongRecRecognitionProvider` (wraps existing on-device `SrmProvider`)
  2. `AudDRecognitionProvider` (official `https://api.audd.io/` with user-supplied API token + pure-Java `PcmWavEncoder`)
  3. `AcrCloudRecognitionProvider` (official `https://<host>/v1/identify` with HMAC-SHA1 signing and user-supplied host/key/secret)
  4. `ShazamKitRecognitionProvider` (runtime reflection check for proprietary ShazamKit AAR + user-supplied developer JWT; cleanly reports `isConfigured() == false` when the closed-source AAR is not linked)
- `MusicRecognitionManager` isolates every provider behind per-provider exponential backoff / circuit breakers and a `Throwable` catch-all (catching `IOException`, `RuntimeException`, and `LinkageError`), guaranteeing that **radio playback and recording NEVER stop because a recognition provider fails**.
- Wired into `PlayerService.pollSrm()`, supporting both explicit `SRM_ONLY` mode and optional fallback when authoritative station metadata is unavailable.

---

## 3. Station-Specific Metadata Investigation & Architecture Fix

### Root Causes Found Across the 4 Stations
| Station | Live ICY Stream Behavior | Official Playlist / Now-Playing Source | Previous Failure Mode | Fix Implemented |
|---|---|---|---|---|
| **The Current (89.3 KCMP)** | Sends reversed `Song-Artist` with no spaces (`StreamTitle='Rock Me-Sister Rosetta Tharpe'`) | `https://www.thecurrent.org/playlist` (Next.js RSC embeds `data.plays[]` with `played_at`, `duration`, `song.title`, `song.artist`, `song.album`, `song.art_url`) | `metadata_sources.json` pointed at retired `nowplaying.publicradio.org` (timed out) and only matched `current.aac`; ICY fell back to unsplit/reversed title | Added `TheCurrentPlaylistParser` (`kind="the-current"`), updated `metadata_sources.json` for `.mp3`/`.aac`/HLS + `thecurrent.org`, removed dead `scrobbleradio-thecurrent`, and added safe reversed-hyphen ICY fallback. |
| **KOOP Radio (91.7 FM Austin)** | Empty `StreamTitle=''` | Official Dubbletrack API (`koop.org/archives/` -> `dubbletrack.com/api/public/v1/launch` -> `/stations/{id}/tracks?sort=-played_at` & `/airings?include=show`) | Missing from `metadata_sources.json` (KOOP left Spinitron; `spinitron.com/KOOP/` returns 404) | Added `KoopNowPlayingClient` (`kind="koop-dubbletrack"`), parsing live tracks (`played_at`, `stopped_at`, `duration`, album, cover) and active show/host (`show_title`, `host_line`), clearing songs cleanly during DJ chatter/airbreaks. |
| **WWOZ (90.7 FM New Orleans)** | Empty ICY metadata | `https://spinitron.com/WWOZ/` (200 OK with `data-spin`, `spin-time` in `America/Chicago`, `show-title`, `dj-name`) | `metadata_sources.json` pointed at dead `wwoz.org/api/playlists` (`scrobbleradio-wwoz`); `widgets.spinitron.com` returns HTTP 400 for WWOZ | Enhanced `SpinitronParser` to extract `showName` & `hostName` and reject show-as-song; replaced broken `scrobbleradio-wwoz` with live `wwoz` entry pointing to `https://spinitron.com/WWOZ/` for all WWOZ streams + `wwoz.org`. |
| **WFMU** | Sentence format: `"Mofé" by Kaleta and Super Yamba Band on Transpacific Sound Paradise on WFMU` or bare show title | `https://www.wfmu.org/currentliveshows.php?c=1&json=1` (freeform) and `c=4` (Give the Drummer Radio) | Missing `homepages: ["wfmu.org"]` and `c=4` entry; `programTitle` not split into `showName`/`hostName`; `stripStationOnSuffix` missed `"WFMU"` when station name was `"WFMU Freeform Radio"`; show titles could leak as song titles | Added `ShowTitleGuard` (`RULE_SHOW_NOT_SONG`), added first-class `showName`/`hostName` to `DiscoveryTrack`, `ProviderTrack`, and `NormalizedTrackMetadata`, updated `WfmuNowPlaying` (show/host split, show-as-song guard, `c=4` `"Artist - Song"` parsing), fixed `TrackMetadataNormalizer.stripStationOnSuffix`, and added `wfmu.org` homepage + `wfmu-drummer` to `metadata_sources.json`. |

---

## 4. Verification & Build Results

Command executed:
```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' ':app:testFreeDebugUnitTest' ':app:lintFreeDebug' ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain'
```

| Check | Result |
|---|---|
| `:app:testFreeDebugUnitTest` | **PASS** — **1,785 tests completed, 0 failures** (including new `StationDiscoveryCatalogTest`, `MusicRecognitionResilienceTest`, and `StationMetadataAdaptersTest`) |
| `:app:lintFreeDebug` | **PASS** — 0 errors (`abortOnError true`) |
| `:app:assembleFreeDebug` | **BUILD SUCCESSFUL** |
| `:app:assemblePlayDebug` | **BUILD SUCCESSFUL** |
| Device / Android Auto runtime | **Not verified on device** in this run |

---

## 5. Remaining Limitations
- **Miled Music:** The public homepage lists 40 direct streams; if Miled Music publishes additional streams only inside their closed mobile app, those are not exposed via public web endpoints.
- **Apple ShazamKit:** Cannot bundle Apple's closed-source `.aar` in a GPL-3.0 repository; the modular adapter is ready for local/private builds that link the SDK and supply a developer JWT.
- **Device & Car Testing:** Not installed or exercised on a physical phone or Android Auto head unit in this run.
