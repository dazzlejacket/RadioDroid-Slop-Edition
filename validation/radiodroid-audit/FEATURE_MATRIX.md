# RadioDroid — Feature Matrix

> **Audit date:** 2026-10-24 · **Upstream baseline:** `segler-alex/RadioDroid` @ `4325633a` (v0.86, 2023-10-16)
> **Candidates:** `morckx` · `xueshi86` · `fschroffner` · `sirstudly` · `atika`
> **Evidence rule:** every row cites a source file or is explicitly marked **UNVERIFIED**. Claims taken from README/CHANGELOG prose were re-derived in code before being accepted. Where an automated claim contradicted the source, **the source won**.

### Legend

| Code | Meaning |
|---|---|
| ✅ | Implemented and working in source |
| 🟡 | Partial / incomplete / limited scope |
| ❌ | Absent (verified by exhaustive search) |
| ⚠️ | Present but broken, mis-scoped, or unsafe |
| 🔶 | Present only in this fork (not upstream) |
| ❓ | UNVERIFIED — could not be confirmed within the audit budget |

---

## 1. Discovery & station database

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 1.1 | Radio Browser API client | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | upstream `Utils.java` static helpers; morckx `StationsFilter.java:122-139` |
| 1.2 | Mirror discovery via DNS round-robin | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `RadioBrowserServerManager.java:81` `InetAddress.getAllByName("all.api.radio-browser.info")` |
| 1.3 | **Mirror-host allowlist (security)** | ⚠️ | 🔶✅ | ❓ | ❓ | ❓ | ❓ | upstream `:33` accepts **any** reverse-DNS name; morckx `:91-93` requires `name.endsWith(".radio-browser.info")` |
| 1.4 | Mirror availability probe | ❌ | 🔶🟡 | ❓ | ❓ | ❓ | ❓ | morckx `:34-69` — **gated behind a pref defaulting to `false`** (`:38`) |
| 1.5 | Search by name / country / language / tag | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `StationsFilter.java:45-50` enum `ByName/ByLanguageExact/ByCountryCodeExact/ByTagExact` |
| 1.6 | **Codec / bitrate filters** | ❌ | ❌ | ❌ | ❓ | ❓ | ❓ | API supports `?codec=`/`?bitrateMin/Max=`; client never sends them. `DataRadioStation` has `Codec`/`Bitrate` fields — data only, never a filter |
| 1.7 | Fuzzy / typo-tolerant search | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `StationsFilter.java:59` `FUZZY_SEARCH_THRESHOLD = 55`; `fuzzywuzzy` dep |
| 1.8 | Genres / tags browsing | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `views/TagsView.java`, `FragmentCategories.java`, `ItemAdapterCategory.java` |
| 1.9 | Countries / languages browsing | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `res/raw/countries.json` (13 KB), `CountryCodeDictionary.java` |
| 1.10 | Geo / "stations near me" | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | Radio Browser exposes `hasGeoInfo`/`geoip`/`latitude` — **unused by every fork**. Radio Garden's signature feature |
| 1.11 | Country auto-sort by user location/IP | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | upstream #214 |
| 1.12 | **Full offline station database** | ❌ | 🟡 | 🔶✅ | ❓ | ❌ | ❌ | morckx: `res/raw/fallback_stations.json` ~10 stations only. xueshi86: `database/` Room + `RadioStationFts.java` FTS + `RadioStationRepository.java` (94 KB) |
| 1.13 | Full-DB background sync (WorkManager) | ❌ | ❌ | 🔶✅ | ❓ | ❌ | ❌ | xueshi86 `service/DatabaseUpdateWorker.java` (38 KB), `setProgress(total, progress, false)` `:92`,`:114` |
| 1.14 | Manual station add / edit | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `StationActions.java`, `DataRadioStation` |

## 2. Favorites, organization, backup

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 2.1 | Favourites list | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `FavouriteManager.java` |
| 2.2 | **Favourites folders / sub-groups** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | **No folder/group concept in any fork.** `folder` appears only as filesystem dirs. upstream #978, #1117, #126 |
| 2.3 | Drag-reorder favourites | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `RecyclerItemMoveAndSwipeHelper.java` |
| 2.4 | User-configurable sort | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | No sort preference in any fork |
| 2.5 | M3U export | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | morckx `StationSaveManager.java:553-572`, `#RADIOBROWSERUUID:` marker `:485` |
| 2.6 | M3U import | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | morckx `:659-712` `LoadM3UReader` |
| 2.7 | **PLS import/export** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | No `File1=` / PLS parser anywhere |
| 2.8 | Radio Browser account sync | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | `M3U_PREFIX` is a one-way UUID export, not sync |
| 2.9 | **WebDAV backup sync** | ❌ | ❌ | 🔶✅ | ❓ | ❌ | ❌ | xueshi86 `webdav/` — real `PROPFIND`/`PUT`/`MKCOL` (`WebDavClient.java:56`,`:65`,`:138`), `okhttp3.Credentials` basic auth |
| 2.10 | Settings backup | 🟡 | 🟡 | 🔶✅ | ❓ | 🟡 | 🟡 | xueshi86 `backup/SettingsBackupHelper.java` |
| 2.11 | MediaStore-scoped storage (API 29+) | 🟡 | ✅ | ✅ | ❓ | ✅ | 🟡 | morckx `StationSaveManager.java:499-501` `saveM3UUsingMediaStore` |
| 2.12 | Favourites persistence | ⚠️ | ⚠️ | ⚠️ | ❓ | ⚠️ | ⚠️ | Whole list serialised to one JSON string in SharedPreferences with **synchronous `commit()`** (`StationSaveManager.java:350-351`) — main-thread disk I/O |
| 2.13 | M3U import efficiency | ⚠️ | ⚠️ | ❓ | ❓ | ❓ | ❓ | morckx `StationSaveManager.java:675` — **one network call per UUID** inside the loop, *plus* a batch call at `:686` |

## 3. Playback engine & formats

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 3.1 | Player engine | ⚠️ ExoPlayer **2.18.2** | ✅ **Media3 1.11.0** | ⚠️ ExoPlayer 2.18.2 | ✅ Media3 1.5.1 | ✅ Media3 1.7.1 | ⚠️ ExoPlayer 2.18.2 | morckx: **zero `exoplayer2` imports remain** across all 7 files |
| 3.2 | Media3 **session** layer (`media3-session`) | ❌ | ❌ | ❌ | ✅ | ❓ | ❌ | morckx declares only `media3-exoplayer` + `media3-exoplayer-hls`; session stays on legacy `android.support.v4.media.*` |
| 3.3 | HLS support | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | morckx `ExoPlayerWrapper.java:35` `HlsMediaSource`, `:172-175` branch |
| 3.4 | MP3 / AAC / OGG / FLAC | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | Delegated to the extractor stack — **no explicit codec allowlist or MIME filter** in any fork |
| 3.5 | MPD (Music Player Daemon) client | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | morckx `players/mpd/` — 8 classes + 5 AIDL-backed tasks |
| 3.6 | External player / proxy | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `players/mediaplayer/StreamProxy.java`, `proxy/ProxySettingsDialog.java` |
| 3.7 | Player selector UI | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `players/selector/PlayerSelectorDialog.java` |
| 3.8 | **Reconnect / retry on drop** | 🟡 | 🟡 | 🟡 | ❓ | 🔶🟡 | 🟡 | upstream #561 "streams stop randomly", #771 "App Keeps Connecting to Broken Stations". sirstudly markets "uninterrupted radio 24/7" |
| 3.9 | **Time-shift ring buffer (rewind)** | ❌ | 🔶✅ | ❌ | ❓ | ✅ | ❌ | morckx `RingBufferDataSource.java` (484) — new file, 20 s window, ICY frame-boundary state machine `:68-79`, `:331` |
| 3.10 | HLS excluded from rewind | — | ⚠️ | — | — | — | — | morckx `ExoPlayerWrapper.java:168` — `rewindBufferBytes` forced to 0 for HLS |
| 3.11 | **Audio focus (modern API)** | ⚠️ | ⚠️ | ⚠️ | ❓ | ❓ | ⚠️ | `PlayerService.java:886-890` uses deprecated `requestAudioFocus(listener, streamType, durationHint)` — no `AudioFocusRequest` anywhere |
| 3.12 | Audio focus ignored for MPD/proxy | ⚠️ | ⚠️ | ⚠️ | ❓ | ❓ | ⚠️ | morckx `PlayerService.java:378-383` silently drops focus changes when `!radioPlayer.isLocal()` — an MPD stream can play over another app |
| 3.13 | Becoming-noisy / headset auto-pause | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `BecomingNoisyReceiver.java`, `HeadsetConnectionReceiver.java:46-58` |

## 4. Stream metadata & track info

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 4.1 | ICY `StreamTitle` extraction | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | morckx `players/exoplayer/IcyDataSource.java:113` `addHeader("Icy-MetaData","1")`; `:168-169` Shoutcast decode |
| 4.2 | **Separate artist/track split** | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `station/live/StreamLiveInfo.java:16-26` — `title.split(" - ", 2)`; `hasArtistAndTrack()` `:35-37` |
| 4.3 | **ID3 frame parsing (TIT2/TPE1)** | ❌ | ❌ | ❌ | ❓ | ❓ | ❓ | morckx `ExoPlayerWrapper.java:389-390` — `else if (entry instanceof Id3Frame id3Frame) { Log.d(TAG, "id3 metadata: " + id3Frame); }` — **logged, never parsed** |
| 4.4 | **HLS track metadata** | ❌ | ❌ | ❌ | ❓ | ❓ | ❌ | `IcyDataSource.java:164-165` short-circuits on `application/vnd.apple.mpegurl` / `application/x-mpegurl` — metadata never reaches `onMetadata` |
| 4.5 | Artist names containing a hyphen | ⚠️ | ⚠️ | ⚠️ | ❓ | ⚠️ | ⚠️ | Literal `" - "` separator, not configurable. upstream #1209 "in-stream Metadata not shown" |
| 4.6 | Last.fm album-art lookup | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `station/live/metadata/lastfm/LfmMetadataSearcher.java` |
| 4.7 | Last.fm over **HTTPS** | ⚠️ | ⚠️ | 🔶✅ | ❓ | ❓ | ⚠️ | xueshi86 `:31` `https://ws.audioscrobbler.com/...`; upstream & morckx use `http://` (cleartext) |
| 4.8 | Last.fm API key handling | 🟡 | 🟡 | 🟡 | ❓ | 🟡 | 🟡 | User-supplied pref only — `FragmentPlayerFull.java:676` `sharedPref.getString("last_fm_api_key","")`; **no bundled key, no pref entry in `preferences.xml`** |
| 4.9 | **Last.fm scrobbling** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | No `track.scrobble` / `user.updateNowPlaying` in any fork |
| 4.10 | **Pano Scrobbler compatibility** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | No reference to "Pano" anywhere in any fork's source. (Pano reads *our* MediaSession — see §4.12) |
| 4.11 | Station icon / artwork | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | upstream #1120 "why you keep removing icons from radio stations?"; #533; #1219 |
| 4.12 | Icon caching | 🟡 | 🟡 | 🔶✅ | ❓ | 🟡 | 🟡 | xueshi86 `service/StationIconCache.java` (21 KB) |
| 4.13 | Synced lyrics | ❌ | ❌ | 🔶✅ | ❓ | ❌ | ❌ | xueshi86 `lyrics/` — 3 providers (LrcLib, NetEase, LrcApi) + Room cache + matcher + sheet dialog |

## 5. Notification, MediaSession, lock screen

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 5.1 | Foreground service, `mediaPlayback` type | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `AndroidManifest.xml:72-76` upstream; `:76` morckx; `FOREGROUND_SERVICE_MEDIA_PLAYBACK` declared |
| 5.2 | **MediaSession separate TITLE + ARTIST** | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | upstream `PlayerService.java:1013-1022`; morckx `:1104-1113`; xueshi86 `:1823-1831` — `METADATA_KEY_TITLE` ≠ `METADATA_KEY_ARTIST` |
| 5.3 | Redundant metadata writes | ⚠️ | ⚠️ | ⚠️ | ❓ | ⚠️ | ⚠️ | `METADATA_KEY_ALBUM` written twice; TITLE/ARTIST written then overwritten — upstream, morckx, xueshi86 all share this |
| 5.4 | **Notification text = "Track Title - Artist"** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | Notification is `setContentTitle(theTitle)` / `setContentText(theMessage)`. Upstream `PlayerService.java:1005` `sendMessage(currentStation.Name, title, title)` → **title = station name, text = raw ICY string**. The `" - "` comes from the *stream*, not the app |
| 5.5 | **Station subtitle in notification** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | **No `setSubText()` call in any fork.** The station name is the notification *title*, and `METADATA_KEY_ALBUM` in the session |
| 5.6 | MediaStyle notification | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | morckx `PlayerService.java:1037-1041` compact-view indices |
| 5.7 | Notification actions | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | upstream: stop, previous. morckx adds **rewind (-15 s)** `:1011`, play/pause `:1021`/`:1029`, next `:1036` |
| 5.8 | Media button handling | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `PlayerService.java:579-595`; `MediaSessionCallback.java:32-51` HEADSETHOOK. `MEDIA_STOP` / `MEDIA_FAST_FORWARD` unhandled |
| 5.9 | `POST_NOTIFICATIONS` runtime request | ❓ | ❓ | ❓ | ❓ | ❓ | ❓ | Declared in manifest in the modern forks; **no explicit runtime request located in any fork**. Treated as **UNVERIFIED** |

## 6. Android Auto & Android TV

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 6.1 | `automotive_app_desc.xml` | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `res/xml/automotive_app_desc.xml` present in all |
| 6.2 | **Browser service active (not commented out)** | ⚠️ **BROKEN** | ✅ | ✅ | ❓ | ✅ | ✅ | upstream `AndroidManifest.xml:83-89` — the `<service>` block is inside `<!-- … -->` (closing `-->` on line 89). **Upstream has no working Android Auto.** morckx `:84-91`, xueshi86 `:101-109` |
| 6.3 | Browse tree API | ✅ `MediaBrowserServiceCompat` | ✅ `MediaBrowserServiceCompat` | ✅ `MediaBrowserServiceCompat` | ❓ | ✅ | ✅ | Legacy compat API in both; Media3 `MediaLibraryService` used by **none** |
| 6.4 | Android Auto → **Favourites** | ⚠️ | ✅ | ✅ | ❓ | ✅ | ✅ | `RadioDroidBrowser.java` `__FAVORITE__` |
| 6.5 | Android Auto → **Recent / History** | ⚠️ | ✅ | ✅ | ❓ | ✅ | ✅ | `__HISTORY__` |
| 6.6 | Android Auto → **Top stations** | ⚠️ | ❌ | ✅ | ❓ | ❓ | ❓ | morckx: node **commented out** (`RadioDroidBrowser.java:264-268`), `__TOP__` constant unused. xueshi86: **added** (`:302-305`) |
| 6.7 | Android Auto → **Genres / tags** | ❌ | ❌ | ❌ | ❓ | ❓ | ❓ | `__TOP_TAGS__` declared but **never used** in either fork. upstream #1150 (24 comments), #436 |
| 6.8 | Android Auto → **Search** | ❌ | ❌ | ❌ | ❓ | ❓ | ❓ | Voice-search path exists (`MediaSessionCallback.onPlayFromSearch`) but **no browsable search node** |
| 6.9 | Auto item description correctness | ⚠️ | ⚠️ | ⚠️ | ❓ | ❓ | ❓ | **Duplicated country** in all three: `station.Country + " " + station.Country + " " + station.TagsAll` — upstream, morckx `:157`, xueshi86 `:180` |
| 6.10 | Auto service exported without permission | ⚠️ | ⚠️ | ⚠️ | ❓ | ⚓ | ❓ | `android:exported="true"` with only `tools:ignore="ExportedService"` |
| 6.11 | Android TV LEANBACK launcher | 🟡 | ✅ | 🟡 | ❓ | 🟡 | 🟡 | `AndroidManifest.xml:65` LEANBACK_LAUNCHER; `android.software.leanback` required=false |
| 6.12 | **Android TV preview channels (TvProvider)** | ❌ | 🔶✅ | ❌ | ❓ | ❌ | ❌ | morckx `utils/TvChannelManager.kt:47-129` — `PreviewChannel` + per-favourite `PreviewProgram`, `TYPE_STATION`, `setLive(true)` |

## 7. Recording, alarms, timers, history

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 7.1 | Recording to file | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `recording/RecordingsManager.java`, `Recordable.java` |
| 7.2 | MediaStore-based recording listing (API 29+) | 🟡 | ✅ | ✅ | ❓ | ✅ | 🟡 | morckx `RecordingsManager.java:283-297` |
| 7.3 | Filename template with artist/track | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `res/values/strings.xml:211-214` `${station}_${artist}_${track}_${date}_${time}` |
| 7.4 | **Pre-recording / ring-buffer capture** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | upstream #437, #1213 "support for recording the *current* track" |
| 7.5 | Alarms (radio wake-up) | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `alarm/RadioAlarmManager.java`, `AlarmReceiver.java` |
| 7.6 | Alarm persistence across reboot | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `BootReceiver.java` in all |
| 7.7 | Exact-alarm permission model | 🟡 | ✅ | 🟡 | ❓ | 🟡 | 🟡 | upstream `SCHEDULE_EXACT_ALARM`; morckx `USE_EXACT_ALARM` (`AndroidManifest.xml:23`) — the Play-restricted but **qualifying** choice for a radio alarm |
| 7.8 | **Sleep timer — actually stops playback** | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | upstream `PlayerService.java:415-436` `CountDownTimer` → `onFinish() { stop(); }` — **verified implemented, not UI-only** |
| 7.9 | Sleep timer UI + default | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `ActivityMain.java:1100-1136`, default 10 min `sleep_timer_default_minutes` |
| 7.10 | Track history | 🟡 | 🔶✅ | ✅ | ❓ | ✅ | ❌ | morckx `history/` Room + Paging, page 15, truncate every 20th insert. upstream #1113 |
| 7.11 | **Widgets** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | **No `AppWidgetProvider` in any fork.** upstream #313 "add widget" |

## 8. UI, theme, accessibility

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 8.1 | Material 2 theme | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `styles.xml:9` `Theme.MaterialComponents.Light` |
| 8.2 | **Material 3 / dynamic colour** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | No `Theme.Material3`, `DynamicColors`, or `dynamicColor` in any fork |
| 8.3 | Theme picker (multiple themes) | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `preferences.xml:13-20` `theme_name` + `@array/theme_entries` |
| 8.4 | AMOLED / dark themes | 🟡 | 🟡 | 🟡 | ❓ | 🟡 | 🟡 | upstream #577 |
| 8.5 | Compact / dense list mode | ✅ | ✅ | ✅ | ❓ | ✅ | ✅ | `compact_style` pref. upstream #1018 |
| 8.6 | Content descriptions | 🟡 | ✅ 31 | ✅ | ❓ | ✅ | 🟡 | morckx 31 across layouts; one `tools:ignore="ContentDescription"` at `layout_player_full.xml:157` |
| 8.7 | **Edge-to-edge** | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | No `enableEdgeToEdge`/`WindowCompat`/`setDecorFitsSystemWindows` in any fork — **but `targetSdk 36+` implies enforcement on API 35+, so this is a latent breakage** |
| 8.8 | Localisation breadth | 24 locales | 25 (+ Esperanto) | 25 | ❓ | 25 | 24 | `values-xx` directory count |
| 8.9 | Equalizer | ❌ | ❌ | 🔶✅ | ❓ | ❌ | ❌ | xueshi86 `ui/EqualizerActivity.java` — real `android.media.audiofx.Equalizer`, band levels + system presets. upstream #445, #337 |

## 9. Platform compatibility & hygiene

| # | Feature | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika | Evidence |
|---|---|---|---|---|---|---|---|---|
| 9.1 | `targetSdk` | ⚠️ 33 | ✅ **37** | ⚠️ 33 | ⚠️ 35 | ✅ 36 | ⚠️ 33 | **Play requires ≥36 since 2026-08-31** |
| 9.2 | `minSdk` | 16 | 23 | 16 | 21 | 21 | 21 | |
| 9.3 | Scoped-storage permissions | 🟡 | ✅ | 🟡 | ❓ | ✅ | 🟡 | morckx `AndroidManifest.xml:16-20` `maxSdkVersion` caps + `READ_MEDIA_AUDIO`; `requestLegacyExternalStorage` removed |
| 9.4 | `jcenter()` in build | ⚠️ **yes** | ✅ no | ✅ no | ✅ no | ✅ no | ⚠️ **yes** | JFrog sunset jcenter — live resolution risk |
| 9.5 | `AsyncTask` usage | ⚠️ heavy | ⚠️ heavy | ⚠️ | ❓ | ⚠️ | ⚠️ | Deprecated since API 30; e.g. `StationSaveManager.java:285,376,402,428,459` |
| 9.6 | `JobIntentService` | ⚠️ | ⚠️ | ❓ | ❓ | ❓ | ⚠️ | `PlayerService.java:36` — deprecated since API 26 |
| 9.7 | `Activity.onBackPressed()` | ⚠️ | ⚠️ | ⚠️ | ❓ | ⚠️ | ⚠️ | Deprecated since API 33 |
| 9.8 | `CONNECTIVITY_ACTION` | ⚠️ | ⚠️ | ⚠️ | ❓ | ⚠️ | ⚠️ | `ConnectivityChecker.java:69`, `ExoPlayerWrapper.java:188` — deprecated since API 24, unreliable for N+ targets |
| 9.9 | Platform `PreferenceManager` | ⚠️ | ⚠️ | ⚠️ | ❓ | ⚠️ | ⚠️ | `StationSaveManager.java:14,322,344` uses deprecated `android.preference.*` while other files use androidx — **inconsistent within the same codebase** |
| 9.10 | `ActivityResultContracts` | ❌ | ❌ | ❌ | ❓ | ❌ | ❌ | Only legacy `requestPermissions` |
| 9.11 | WorkManager | ❌ | ❌ | ✅ | ❓ | ❌ | ❌ | xueshi86 only |
| 9.12 | Modern DI (Hilt/KSP) | ❌ | ❌ | ❌ | ✅ | ❌ | ❌ | fschroffner only |
| 9.13 | Dead / zero-byte files | ⚠️ | ⚠️ | ❓ | ❓ | ❓ | ❓ | morckx `ActivityRadioStationDetail.java` = **0 bytes**; dead `playlist/PlaylistM3U.java` (88 lines, unreferenced) |
| 9.14 | Empty catch blocks | ⚠️ | ⚠️ | ❓ | ❓ | ❓ | ❓ | morckx `playlist/PlaylistM3U.java:35-37,79-81` `catch (...) {}` |
| 9.15 | `e.printStackTrace()` as error handling | ⚠️ | ⚠️ | ❓ | ❓ | ❓ | ❓ | morckx `MediaSessionCallback.java` — 8 occurrences; `RadioBrowserServerManager.java:103-105` |
| 9.16 | Exported components without permission | ⚠️ | ⚠️ | 🟡 | ❓ | ❓ | ❓ | upstream/morckx: `PlayerService`, `RadioDroidBrowserService`, `AlarmReceiver` exported with no guard. **xueshi86 sets `AlarmReceiver` `exported="false"`** (`AndroidManifest.xml:110`) |
| 9.17 | Cleartext traffic allowed | ⚠️ | ⚠️ | ⚠️ | ❓ | ⚠️ | ⚠️ | `network_security_config.xml` → `cleartextTrafficPermitted="true"` — *needed* for plain-HTTP radio streams, but it also permits the Last.fm `http://` call |

## 10. Testing

| Metric | upstream | morckx | xueshi86 | fschroffner | sirstudly | atika |
|---|---:|---:|---:|---:|---:|---:|
| Test source files | 29 | 30 | **39** | 29 | 30 | 29 |
| Unit `@Test` | 2 files | 2 files (5 tests) | — | — | — | — |
| Instrumented `@Test` | 9 classes (24) | 11 classes (24) | — | — | — | — |
| Mock ICY stream generator | ✅ | ✅ | — | — | — | — |
| MockWebServer | — | ✅ `okhttp3:mockwebserver:5.5.0` | — | — | — | — |
| JUnit platform | JUnit 4 | **JUnit 5 + vintage** `5.13.3` | — | — | — | — |
| Ring-buffer tests | n/a | ❌ **none for the newest, most complex code** | — | — | — | — |

**Net test posture:** the harness is decent (a real mock ICY stream generator exists upstream), but the fork that adds the most intricate code (morckx's ring buffer) adds **no test for it**. xueshi86 has the most test files, but its feature surface is 2.9× larger — coverage per feature is thinner.

---

## 11. Classification summary

### 11.1 Features that exist **only in a fork** (must be ported, not rebuilt)

| Feature | Source | Port difficulty | Why port it |
|---|---|---|---|
| Media3 migration (ExoPlayer 2.18.2 → 1.11.0) | morckx | Medium (already done — take it wholesale) | Mandatory for API 34+ correctness and long-term maintenance |
| Time-shift ring buffer (20 s rewind) | morckx | Low (1 self-contained file + 3 call sites) | Genuine differentiator; elegantly solved |
| Reverse-DNS mirror allowlist + availability probe | morckx | **Very low** (~15 lines) | Fixes the #1 user complaint *and* closes a real security hole |
| Room+Paging track history | morckx | Low | upstream #1113 |
| Android TV preview channels | morckx | Low | Genuine TV support |
| Full offline station DB (Room + FTS) | xueshi86 | Medium-High | Satisfies the "offline station database" requirement outright |
| WorkManager full-DB sync w/ progress | xueshi86 | Medium | Enables offline-first behaviour |
| WebDAV backup sync | xueshi86 | Medium | Satisfies "backup/export/import" + cross-device sync |
| Synced lyrics (3 providers) | xueshi86 | Medium | Strong differentiator vs Transistor/Radiogram |
| Equalizer | xueshi86 | Low-Medium | Long-requested upstream (#445, #337) |
| In-app APK self-update | xueshi86 | Low | Especially useful for F-Droid-sideloaded builds |
| HTTPS Last.fm endpoint | xueshi86 | **Trivial** (1 line) | Fixes cleartext credential/API-key exposure |
| `AlarmReceiver exported="false"` | xueshi86 | **Trivial** (1 line) | Reduces attack surface |

### 11.2 Features **broken or degraded in upstream** (upstream is not a viable base)

| Defect | Location | Severity |
|---|---|---|
| **Android Auto service commented out** | upstream `AndroidManifest.xml:83-89` | **Critical** — upstream has no Android Auto at all |
| Mirror host not validated | upstream `RadioBrowserServerManager.java:33` | **High** — rogue-DNS exposure + wrong-mirror failures |
| No "Track Title - Artist" notification; no subtitle | upstream `PlayerService.java:1005`, `:928-938` | Medium — the exact thing most requested |
| ID3 frames logged, never parsed | morckx `ExoPlayerWrapper.java:389-390` (same upstream) | Medium |
| HLS metadata never surfaced | `IcyDataSource.java:164-165` | Medium |
| Duplicated `Country` in Auto description | upstream / morckx `:157` / xueshi86 `:180` | Low — cosmetic but visible |
| Legacy audio-focus API | `PlayerService.java:886-890` | Medium — API 26+ |
| No edge-to-edge despite `targetSdk 36+` | all forks | **High** — visual breakage on API 35+ |
| `targetSdk 33` | upstream, xueshi86, atika | **Blocker** — cannot publish a Play update |
| `jcenter()` | upstream, atika | High — dead repository |
| Synchronous `commit()` on the favourites list | `StationSaveManager.java:350-351` | Medium — jank/ANR risk |
| One network call per UUID on M3U import | `StationSaveManager.java:675` | Medium — slow import |
| `requestLegacyExternalStorage="true"` | upstream manifest | Medium — scoped-storage violation |
| `SCHEDULE_EXACT_ALARM` | upstream manifest | Medium — alarm may silently fail |

### 11.3 Features **missing everywhere** — the true greenfield list

| # | Missing feature | Demand evidence | Notes |
|---|---|---|---|
| M1 | **Favourites folders / groups** | upstream #978, #1117, #126 | The single most-requested *organisation* feature. No fork has it |
| M2 | **Full Android Auto: genres + search** | upstream #1150 (24 comments), #436 | Every fork exposes ≤3 flat tabs |
| M3 | **Scrobbling / Pano Scrobbler** | Pano v4.47 "scrobble from anything which produces audio with metadata" | Pano reads **our MediaSession** — so the honest fix is (a) correct TITLE/ARTIST, and (b) optional direct scrobbling |
| M4 | **Widgets** | upstream #313 | Absent from every fork |
| M5 | **Codec / bitrate filters** | Radio Browser API supports them | Data exists, filter doesn't |
| M6 | **Geo discovery / stations near me** | Radio Garden's signature | API exposes `hasGeoInfo`, `latitude`, `geoip` — unused everywhere |
| M7 | **PLS import/export** | — | M3U-only today |
| M8 | **Pre-recording (capture the current track)** | upstream #437, #1213 | The ring buffer makes this tractable — it's the same mechanism |
| M9 | **Material 3 + dynamic colour** | — | All forks still Material 2 |
| M10 | **Edge-to-edge** | Mandatory at `targetSdk 36+` | — |
| M11 | **Radio Browser account sync** | — | M3U UUID export is one-way only |
| M12 | **Google Assistant / voice control** | upstream #428 | Voice-search path exists but is thin |
| M13 | **Podcast / RSS support** | upstream #369 | — |
| M14 | **Station dedup (stream variants)** | upstream #65 | — |
| M15 | **Equalizer** *(only xueshi86)* | upstream #445, #337 | Portable from xueshi86 |

---

*See `ROADMAP.md` for the sequenced implementation plan and `FINDINGS.md` for the executive summary and build evidence.*
