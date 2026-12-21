<div align="center">
  <img src="https://user-images.githubusercontent.com/38007519/39290477-e1bac174-4959-11e8-9229-836355a74a7c.png" alt="RadioDroid" />
  <h1>RadioDroid — Slop Edition</h1>
  <p><strong>An AI-assisted personal fork of RadioDroid with the features I wanted added.</strong></p>
  <p>
    <a href="LICENCE"><img src="https://www.gnu.org/graphics/gplv3-with-text-84x42.png" alt="GPL-3.0 License" /></a>
  </p>
</div>

---

## Disclaimer (Why "Slop Edition"?)

This is a **heavily AI-assisted personal fork** of [RadioDroid](https://github.com/segler-alex/RadioDroid) (built on top of [morckx/RadioDroid](https://github.com/morckx/RadioDroid)). I built it to add the features and fixes I personally wanted in an Android internet radio player, and I'm sharing it openly in case anyone else finds it useful.

- It is **free, open-source (GPL-3.0), and non-commercial**.
- Everything runs **on-device** — no proxy server, no telemetry, no bundled API keys.
- Provided as-is with zero warranty.

---

## What Was Added & Changed

### Metadata, Artwork & Scrobbling
- **On-device automatic track metadata discovery** for stations whose audio streams don't send ICY/ID3 tags — 119 bundled connectors including:
  - **Spinitron** (38 college & independent stations including **KALX 90.7FM**, WPRB, WHRB, WCBN, KXLU, WRIR, WZBC, KBOO, KFAI, KRCL, KUOM, KUVO, etc.)
  - **NPR Cadence** (KUTX, WYEP, WFPK, WEXT, WCBE, WUKY, Novaphonic.fm) & **NPR Composer** (KALW, WRUR)
  - **Live365, Radio.co, RadioJar, RadioKing, TuneGenie, KEXP, KCRW, CHIRP, BBC, SomaFM, Icecast, SHOUTcast, AzuraCast, Infomaniak**, and more
- **Automatic station matching** by exact stream URL or unambiguous station homepage host (so alternate bitrates/mounts match automatically), while **preserving per-station manual custom metadata URLs**.
- **Artist, title, album, artwork, timestamps, and stale-data detection** — old/stale entries are rejected instead of showing yesterday's song.
- **Notification & MediaSession tags for Pano Scrobbler** — fresh discovered tracks publish separate `TITLE`, `ARTIST`, `ALBUM`, and album artwork to the Android notification and `MediaSession` so Pano Scrobbler, lock screens, Bluetooth displays, and Android Auto all see the real track instead of just the station name.
- **Built-in Last.fm & ListenBrainz scrobbling** (optional — sign in with your own account; API credentials can be supplied in Settings or injected at build time via git-ignored `local.properties`) with threshold & duplicate-scrobble protection.
- **Optional xmplaylist & StellarTunerLog** metadata support for imported SiriusXM channels.

### Navigation, Organization & Import
- **Favorites first** — Favorites sits in the first slot ahead of Stations in both the bottom bar and navigation drawer.
- **Favorites folders & Undo** — organize favorites into nested folders, with confirmation + Undo on removal.
- **Universal station import** — import from M3U files, M3U URLs, Xtream Codes, or Radio Browser top categories, with a dedicated **Imported Stations** screen and global search integration.
- **Android Auto** — Favorites, History, Imported Stations, Folders, Genres, and search.

### Playback Reliability & Utilities
- **Modernized Android stack** — Media3 (`androidx.media3` 1.11.0), Room with safe hand-written migrations (no destructive history wipe), Glide, OkHttp, `compileSdk`/`targetSdk` 37, edge-to-edge layouts, and Follow-System / Dark Mode themes.
- **Stream recovery** — single bounded reconnect controller with exponential backoff, stall detection, live-stream-end detection, and automatic resume when the network returns.
- **Recording & time-shift** — stream recording with track naming, pre-recording from the ring buffer, scheduled recordings with `.cue.txt` song timelines, and playback scrobbling (publishes active timeline tracks to `MediaSession` for Pano Scrobbler as well as Last.fm / ListenBrainz).
- **Backup & extras** — portable backup/restore for device migration, WebDAV backup, equalizer, lyrics sheet, Near Me discovery, home screen widget, and in-app Diagnostics log.

---

## Credits & Acknowledgements

This fork stands entirely on the shoulders of upstream open-source projects and community efforts. Huge thanks to:

- **Alex Segler ([segler-alex/RadioDroid](https://github.com/segler-alex/RadioDroid))** — original creator and maintainer of RadioDroid (GPL-3.0).
- **[morckx/RadioDroid](https://github.com/morckx/RadioDroid)** — modernized Media3 / AndroidX base fork this build is built on.
- **[xueshi86/RadioDroid](https://github.com/xueshi86/RadioDroid)** — feature inspiration and ports (WebDAV backup, lyrics, equalizer, settings backup, WorkManager, in-app updater; see `vendor/xueshi86-port/README.md`).
- **James Harris ([jbwharris/scrobblerad.io](https://github.com/jbwharris/scrobblerad.io))** — MIT-licensed station metadata connector catalogue, Spinitron, NPR Composer, and NPR Cadence endpoint/parsing patterns.
- **[Radio Browser](https://www.radio-browser.info/)** — open community radio station directory.
- **[OpenRadio+](https://github.com/openradio)** — streaming reliability & buffer-sizing reference.
- **[xmplaylist](https://xmplaylist.com/)** & **[StellarTunerLog](https://stellartunerlog.com/)** — optional channel track metadata services.
- **All upstream RadioDroid contributors & translators.**

---

## Building Locally

Requires **JDK 17** and **Android SDK 37**.

```powershell
# Run unit tests (JUnit 5)
.\gradlew.bat :app:testFreeDebugUnitTest

# Run Android Lint
.\gradlew.bat :app:lintFreeDebug

# Build debug APKs
.\gradlew.bat :app:assembleFreeDebug :app:assemblePlayDebug
```

See [docs/BUILD.md](docs/BUILD.md) for full build details and [GITHUB_RELEASE.md](GITHUB_RELEASE.md) for packaging a GitHub release.

---

## License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENCE](LICENCE) for the full text.
Ported connector logic and metadata mappings from `jbwharris/scrobblerad.io` are used under the **MIT License** (Copyright © 2025 James Harris).
