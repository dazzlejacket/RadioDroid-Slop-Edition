<div align="center">
  <img src="https://user-images.githubusercontent.com/38007519/39290477-e1bac174-4959-11e8-9229-836355a74a7c.png" alt="RadioDroid" />
  <h1>RadioDroid — Slop Edition (Android)</h1>
  <p><strong>An AI-assisted personal fork of RadioDroid with Material 3 Expressive, Radio Archives, Recognition Mode, on-device metadata connectors, artwork, scrobbling, recording timelines, and auto-folders.</strong></p>
  <p>
    <a href="LICENCE"><img src="https://www.gnu.org/graphics/gplv3-with-text-84x42.png" alt="GPL-3.0 License" /></a>
  </p>
  <p>
    <strong>Desktop companion (Windows / macOS / Linux):</strong>
    <a href="https://github.com/dazzlejacket/RadioDroid-Slop-Edition-Desktop">RadioDroid-Slop-Edition-Desktop</a>
  </p>
</div>

---

## Disclaimer (Why "Slop Edition"?)

This is a **heavily AI-assisted personal fork** of [RadioDroid](https://github.com/segler-alex/RadioDroid) (built on top of [morckx/RadioDroid](https://github.com/morckx/RadioDroid)). It adds the features and fixes I wanted in an Android internet radio player, shared openly in case anyone else finds it useful.

- **Free, open-source (GPL-3.0), and non-commercial.**
- **100% on-device** — no proxy server, no telemetry, no bundled personal API keys.
- Provided as-is with zero warranty.

---

## Screenshots

| Home (Light) | Now Playing & Artwork | Radio Archives | Recognition Mode |
|---|---|---|---|
| ![Home Light](validation/december-2026/home-light.png) | ![Now Playing](validation/artwork-refresh/now-playing-live.png) | ![Archives Hub](validation/december-2026-archives/archives-hub.png) | ![Recognition Mode](validation/december-2026-archives/archive-kalx-recognized.png) |

| Recording Timeline | Scheduled Recordings (Dark) | Settings (Dark) | Track History (Dark) |
|---|---|---|---|
| ![Recording Timeline](validation/artwork-refresh/saved-timeline.png) | ![Scheduled Recordings](validation/december-2026/scheduled-recordings-dark.png) | ![Settings Dark](validation/december-2026/settings-dark.png) | ![History Dark](validation/artwork-refresh/history-dark.png) |

---

## Features

### Radio Archives & Recognition Mode
- **Radio Archives** — browse and play archived shows from **WFMU**, **KEXP**, and the **Internet Archive** with real song start-time playlists and seek-to-track support.
- **Recognition Mode** — opt-in on-device audio fingerprinting (two-window confirmation) for streams and archive shows that do not broadcast track metadata.

### Metadata, Artwork & Scrobbling
- **On-device automatic track metadata discovery (119 bundled connectors)** for stations whose audio streams do not send ICY/ID3 tags:
  - **Spinitron** (38 college & independent stations including KALX 90.7FM, WPRB, WHRB, WCBN, KXLU, WRIR, WZBC, KBOO, KFAI, KRCL, KUOM, KUVO, etc.)
  - **NPR Cadence** (KUTX, WYEP, WFPK, WEXT, WCBE, WUKY, Novaphonic.fm) & **NPR Composer** (KALW, WRUR)
  - **Live365, Radio.co, RadioJar, RadioKing, TuneGenie, KEXP, KCRW, CHIRP, BBC, SomaFM, Melodía, Icecast, SHOUTcast, AzuraCast, Infomaniak**, and more
- **Automatic station matching** by exact stream URL or unambiguous homepage host, while **preserving per-station manual custom metadata URLs** (JSON/XML/TEXT).
- **Verified album artwork** across Now Playing, mini-player, MediaSession, track history, and recording timelines.
- **Notification & MediaSession tags for Pano Scrobbler** — publishes separate `TITLE`, `ARTIST`, `ALBUM`, and album artwork to the Android notification and `MediaSession` for Pano Scrobbler, lock screens, Bluetooth displays, and Android Auto.
- **Built-in Last.fm & ListenBrainz scrobbling** (optional — bring your own account/credentials) with threshold and duplicate-scrobble protection.
- **Optional xmplaylist & StellarTunerLog** metadata support for imported SiriusXM channels.

### Navigation, Organization & Import
- **Material 3 Expressive UI** with Light, Dark, and Follow-System themes and `sw600dp` navigation rail.
- **Favorites first** in both the bottom navigation bar and drawer.
- **Favorites folders & Auto-Folders** — nested folders, Undo on removal, and **Create from...** to automatically file unfiled favorites by **Genre**, **Location**, or **Language** without touching user-made folders.
- **Universal station import** — import from M3U files, M3U URLs, Xtream Codes, or Radio Browser top categories, with a dedicated **Imported Stations** screen and global search integration.
- **Android Auto** — Favorites, History, Imported Stations, Folders, Genres, and search.

### Playback Reliability, Recording & Backups
- **Modernized Android stack** — Media3 (`androidx.media3` 1.11.0), Room with hand-written migrations (no destructive history wipe), Glide, OkHttp, `compileSdk`/`targetSdk` 37, `minSdk` 23.
- **Stream recovery** — single bounded reconnect controller with exponential backoff, stall detection, live-stream-end detection, and automatic resume when the network returns.
- **Recording, time-shift & schedules** — stream recording with track naming, pre-recording from the ring buffer, scheduled recordings (`RTC_WAKEUP`), `.cue.txt` song timelines, and recording playback scrobbling.
- **Portable Backup (`.rdbackup`)** — export/import favorites, folders, settings, custom metadata sources, track history, and schedules across Android devices and **[RadioDroid Desktop](https://github.com/dazzlejacket/RadioDroid-Slop-Edition-Desktop)**.
- **Extras** — WebDAV backup, equalizer, LRCLIB lyrics sheet, Near Me discovery, home screen widget, and redacted in-app Diagnostics log.

---

## Installation

1. Download the signed release APK from [GitHub Releases](https://github.com/dazzlejacket/RadioDroid-Slop-Edition/releases):
   - **`RadioDroid-free-release-*.apk`** — standalone / F-Droid-style build (no Google Play Services).
   - **`RadioDroid-play-release-*.apk`** — adds Google Cast support.
2. Verify the download against `SHA256SUMS.txt`.
3. Install on Android 6.0+ (`minSdk 23`).

> **Upgrade note:** Because this fork uses its own release signing key (not the upstream Play Store or F-Droid key), Android cannot upgrade an existing Play Store or F-Droid installation in place. Export a **Portable Backup** (`.rdbackup`) first, uninstall the previous build, install this APK, and import your backup.

---

## Building Locally

Requires **JDK 17** and **Android SDK 37**.

```powershell
# Run unit tests (JUnit 5, with timeout watchdogs)
.\gradlew.bat :app:testFreeDebugUnitTest

# Run Android Lint
.\gradlew.bat :app:lintFreeDebug

# Build release APKs (excluding local.properties secrets)
.\gradlew.bat :app:assembleFreeRelease :app:assemblePlayRelease -PexcludeLocalSecrets=true
```

To sign release APKs locally, set `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` in your environment (never commit keystores or passwords). See [docs/BUILD.md](docs/BUILD.md) and [GITHUB_RELEASE.md](GITHUB_RELEASE.md) for full instructions.

---

## Known Limitations

- **Signing / Play Store:** Signed release APKs require a release keystore supplied via environment variables or GitHub Actions secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`). Never publish debug or QA builds as stable releases.
- **Last.fm / ListenBrainz:** Real third-party accounts are not bundled; sign in with your own account in Settings.
- **Recognition Mode:** Depends on the external Shazam recognition endpoint; no offline song matching is claimed.
- **Android Auto:** Verified on the Android Auto Desktop Head Unit (browse + playback + pause/play); not verified on a physical car head unit.
- **Portable Backup:** Recorded audio files are not bundled inside `.rdbackup` archives.

---

## Related Repository

- **Desktop App (Windows / macOS / Linux):** [dazzlejacket/RadioDroid-Slop-Edition-Desktop](https://github.com/dazzlejacket/RadioDroid-Slop-Edition-Desktop)

---

## Credits & Acknowledgements

This fork stands entirely on the shoulders of upstream open-source projects and community efforts:

- **Alex Segler ([segler-alex/RadioDroid](https://github.com/segler-alex/RadioDroid))** — original creator and maintainer of RadioDroid (GPL-3.0).
- **[morckx/RadioDroid](https://github.com/morckx/RadioDroid)** — modernized Media3 / AndroidX base fork this build is built on.
- **[xueshi86/RadioDroid](https://github.com/xueshi86/RadioDroid)** — feature inspiration and ports (WebDAV backup, lyrics, equalizer, settings backup, WorkManager, in-app updater; see `vendor/xueshi86-port/README.md`).
- **James Harris ([jbwharris/scrobblerad.io](https://github.com/jbwharris/scrobblerad.io))** — MIT-licensed station metadata connector catalogue, Spinitron, NPR Composer, and NPR Cadence endpoint/parsing patterns.
- **[SongRec](https://github.com/marin-m/SongRec)** — GPL-3.0 audio fingerprinting engine used by Recognition Mode.
- **[Radio Browser](https://www.radio-browser.info/)** — open community radio station directory.
- **[OpenRadio+](https://github.com/openradio)** — streaming reliability & buffer-sizing reference.
- **[xmplaylist](https://xmplaylist.com/)** & **[StellarTunerLog](https://stellartunerlog.com/)** — optional channel track metadata services.
- **All upstream RadioDroid contributors & translators.**

---

## License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENCE](LICENCE) for the full text.
Ported connector logic and metadata mappings from `jbwharris/scrobblerad.io` are used under the **MIT License** (Copyright © 2025 James Harris).
