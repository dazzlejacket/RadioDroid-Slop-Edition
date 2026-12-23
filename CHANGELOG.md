# Changelog
All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

## [0.86.914-slop] - 2026-12-23

### Added
- **Radio Archives**: browse and play archived shows from WFMU, KEXP, and the Internet Archive with real song start-time playlists and seek-to-track support.
- **Recognition Mode**: opt-in on-device audio fingerprinting (two-window confirmation) for streams and archive audio without track tags.
- **Auto-Folders ("Create from...")**: automatically file unfiled favorites into folders by Genre, Location, or Language while preserving user-made folders.
- **Portable Backup (`.rdbackup`)**: cross-device backup/restore of favorites, folders, settings, custom metadata bindings, history, and schedules, interoperable with RadioDroid Desktop.
- **Material 3 Expressive UI & Verified Artwork**: refreshed light/dark/follow-system themes, `sw600dp` navigation rail, and verified album artwork across Now Playing, mini-player, MediaSession, history, and recording timelines.
- **On-device metadata connectors (119 bundled stations)**: Spinitron, NPR Cadence/Composer, KEXP, KCRW, CHIRP, BBC, SomaFM, Melodía, Icecast/SHOUTcast/AzuraCast, plus custom per-station endpoints and stale-data rejection.
- **Scheduled recordings & `.cue.txt` timelines**: `RTC_WAKEUP` scheduled recording, pre-recording, and cue-sheet playback scrobbling.
- **Release signing & test safety**: optional environment-based release signing config, `-PexcludeLocalSecrets=true` flag for clean public builds, and Gradle/JUnit test timeout watchdogs.

### Fixed
- Fixed GitHub Actions workflows so `android-ci.yml` runs on `main` with JDK 17, `release-apk.yml` requires signing secrets and refuses to publish debug/unsigned APKs as stable releases, and `publish-debug.yml` is manual-only.
- Fixed portable backup `FileDescriptor.sync()` compatibility on devices whose external storage rejects fsync.
- Fixed screen rotation crashes, `sw600dp` DrawerLayout crash, MediaStore cue sidecar storage, and duplicate timeline rows.

## Development snapshot [0.86.912-morckx] - 2026-10-25

### Fixed

- The name of the artist of a SiriusXM channel is no longer empty. The stream of
  a channel of an artist often sends the text of the concert in front of the
  name of the song ("1992-12-16 Not Fade Away") and sends no name of the artist
  at all, so the song was shown with an empty artist
- The field of the artist of the xmplaylist service is read into its shapes.
  The service copies the field of the artist of the channel into its own field,
  and that field holds a concert ("5.21.10 New York, NY"), the name of the
  album ("From \"Born To Run\"") or a handle of a network ("@GratefulDead") as
  well. These texts were shown as the name of the artist
- The concert of the artist is now also found in the title of the track, where
  some channels put it ("10.25.89 Miami, FL")
- The album that the xmplaylist service names is used instead of the name of
  the station
- A station of a genre is left alone: a text in the field of the artist is only
  read as a concert, an album or a handle when the station is known to be the
  station of an artist

### Added

- The app now says how fresh the name of the song is. A name that came out of
  the audio of the stream is the song that plays now, a name that came from the
  xmplaylist service is shown as recent, and a name that is too old is shown as
  the last known song. The screen of the player says "Song info · xmplaylist
  (recent)" or "Last known song · xmplaylist" accordingly
- A track has a stable identity. The tags of a stream repeat themselves every
  few seconds, and the app asks the xmplaylist service every 30 seconds; the
  same song is no longer sent to the scrobbler and to the history again and
  again. A song that a channel really plays a second time is told apart from
  the first time, because the service writes the time into every entry
- The log of the app now says, for every new song, the text that the source
  sent, the name of the song and of the artist that the app made of it, the
  rule that was used, how fresh the name is and the state of the mapping of
  the station to the SiriusXM service

### Changed

- The tags of an HLS stream are now told apart from the title of an ICY
  stream, because the tags carry the artist in a field of its own

## Development snapshot [0.86.905-morckx] - 2026-09-06

### Added

- Rewind live radio: a time-shift buffer lets you jump back (−15 s) while listening, e.g. to re-hear something in a talk/news programme, and a "go to live" button to jump back to the live edge
  - Available on phones for progressive (non-HLS) streams, both as buttons in the full player and as actions in the media notification / lock screen
  - Retains up to ~120 s of audio; rewind is aligned to ICY metadata boundaries so playback stays clean

## Development snapshot [0.86.904-morckx] - 2026-09-05

### Fixed

- Only accept radio-browser.info mirrors from reverse DNS lookups, so hosts outside that domain are no longer used as API servers (#243)

### Changed

- Upgraded to compileSdk/targetSdk 37 (Gradle 9.7.1, Android Gradle Plugin 9.4.0)
- Raised minSdk from 21 to 23 (Android 6.0)
- Updated Media3 to 1.11.0
- Updated OkHttp to 5.5.0
- Updated Glide to 5.0.9
- Updated Iconics to 5.6.0
- Updated AppCompat, Material, ConstraintLayout, Tracing and Gson
- Dropped the redundant androidx.multidex dependency (native at minSdk 23)

## Development snapshot [0.86.903-morckx] - 2025-07-05

### Fixed

- Fixed app crash when importing playlists with failed network requests
- Fixed fragment context crash in FragmentPlayerFull when called after detachment
- Fixed fragment deselection behavior for all devices (not just TV)
- Migrated back navigation to AndroidX OnBackPressedDispatcher for Android 16+ compatibility
- Resolved lint errors for gesture back navigation compatibility

### Added

- New setting to enable/disable radio-browser server availability checking
  - You can try this if your connection to the radio-browser server is is broken. It helps, however, only when the problem is that mirrors are listed in the DNS record, which do not work.

### Changed

- Updated OkHttp to version 5.0.0
- Updated Iconics library to version 5.4.0
- Updated Gradle to version 8.13
- Updated all other dependencies to latest versions
- Improved radio-browser server management: skip unavailable servers automatically
- Improved error handling in playlist import functionality
- Updated back button handling to use modern AndroidX APIs
- Enhanced TV remote control compatibility for drawer navigation

## Development snapshot [0.86.902-morckx] - 2025-06-11

- Fixed recording on newer Android versions
- Fixed playlist loading and saving on newer Android versions
- Fixed radio-browser server fallback
- Migrated from abandoned ExoPlayer to Media3
- Migrated from abandoned Picasso library to Glide
- Target SDK bumped from 34 to 36
- All dependencies updated
- Improved navigation on Android TV:
  - Station list can now be navigated with Channel Up/Down keys
  - Fast forward and rewind skips to the next/previous station
  - Use the 0 to key to open the drawer
- Improved UI updates in full player mode

## Development snapshot [0.86.900-morckx] - 2025-01-05

- Fixed radio-browser server fallback
- ExoPlayer library updated to 2.18.7
- All dependencies updated
- Target SDK updated to 34
  - but still tested and working on API level 16 (Jelly Bean)
- Norwegian Bokmål translation added
- Galician translation added
- Esperanto translation added
- Brazilian Portuguese translation updated

### Added
- Android Auto support
  - (you need to allow *Unknown Sources* in the Android Auto development settings as described [here](https://developer.android.com/training/cars/testing#step1))
- Option to call battery optimization settings

## [0.86] - 2023-09-28
### Added
- Auto stop support for auto start-play

### Changed
- Enabled android tv again
- Distribute package as AAB on play store from now on
- Sorting of entries from loaded files is now the same as the file

## [0.85] - 2023-09-27
### Fixed
- Building works again
- File dialog on android 13 uses system dialog and works now

### Added
- Translations: norwegian(nb), basque(eu)

### Changed
- Server fallback should work now even when the server return 502

## [0.84] - 2020-12-28
### Added
- Refreshable favorites and history lists
- Mark removed stations red, and broken stations yellow
- Translation updates
- Adaptive launcher icon
- Testing framework
- Stop button to MPD
- Very basic android TV support
- LastFM Api key changeable by user in settings menu

### Fixed
- Recording in android 10
- Correctly display audio players in list of external play
- Play audio warnings as music and not as alarm
- False negatives in hls stream detection

## [0.83] - 2020-04-15
### Changed
- "Remove from favorites" usability
- Track history with icons disabled (#774)

### Fixed
- Added fallback if dns resolve does not return anything
- Fix state updating of record button (#785)
- Show previously picked time when editing alarm's time (#784)
- Start recording after storage permissions are granted (#783)

## [0.82] - 2020-03-07
### Fixed
- Audio focus on pause
- Sudden stop of playback after it beeing resumed after connection loss

### Changed
- Swap station name and track name in full screen player

## [0.81] - 2020-03-03
### Added
- Export history to m3u

### Fixed
- Make sure all.api.radio-browser.info is not used directly
- Play time in fullscreen player
- Some crashes
- Stop notification relaunch after stop
- External player interactions
- Autostart of notification

### Changed
- Library: material 1.2.0-alpha05
- Library: gson 2.8.6
- Library: cast 18.1.0
- Library: lifecycle 2.2.0
- Library: searchpreference 2.0.0

## [0.80] - 2020-02-10
### Added
- Fullscreen player
- Password support for MPD
- Show warning for use of metered connections
- Flag symbols in countries tab
- History of the played tracks
- Stations search now shows results as you type
- Option to resume on wired or bluetooth device reconnection

### Fixed
- Connection issues with android 4 for most people

### Changed
- Library: OKhttp 3.12.8
- Library: Cast 18.0.0
- Use countrycode field from API instead of country field
- Reworked user interface for MPD which now allows explicit management of several servers
- Improved user interface of recordings

### Removed
- Server selection from settings. There is an automatic fallback now.
- Old main server is not used anymore (www.radio-browser.info/webservice)

