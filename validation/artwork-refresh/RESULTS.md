# RadioDroid artwork and Material 3 refresh

Product changes are in the local commit range `1c1b37d9^..8e64c6d7`.

## Design and playback

Now Playing puts square artwork above the song, artist and album with the station in the header.
The primary transport button uses the Material 3 color roles, while the other
controls retain their existing actions. The main toolbar uses the theme
surface, the bottom navigation keeps stable item widths, and station rows
use smaller state icons and less vertical space.

The playback service publishes decoded covers to Now Playing, the mini-player,
the media notification and MediaSession, including Android Auto clients that
display the active session artwork. History stores the successful cover on the
corresponding entry. A recording timeline can reuse a single matching cover
from history for each song. An ambiguous match, missing image, or failed decode
falls back to the station logo and then to a neutral icon. Images are cached with
Glide. Catalog requests have bounded memory caching, short failure backoffs,
and a MusicBrainz request interval. Callbacks from a previous track or station
cannot attach artwork to the new session.

## Metadata sources

The exact KEXP AAC mounts, CHIRP live stream, and KCRW Simulcast map to
station APIs. KEXP airbreaks and stale or future timestamps are rejected.
The existing audio timing gate controls publication of discovered metadata.
The custom JSON and XML editor accepts optional album, HTTPS artwork, and
song timestamp paths. The existing custom URL formats and SRM's two-match
confirmation continue to use their existing entry points.

MusicBrainz requires matching artist credit and recording title. An album
hint can disambiguate competing releases. Unresolved matches use the
station logo or neutral icon. Last.fm track lookup checks returned artist,
song and album before using a cover. The native Last.fm scrobbler preserves
its listening threshold, can send a known album, and uses a proven source
timestamp to distinguish repeat broadcasts. The Android media session still
publishes artist and title separately for external scrobblers.

[Optional import playlist](curated-radio.m3u). RadioDroid's existing M3U
preview and import flow lets the user choose the stations to add. The
release ships the metadata associations only and writes no preset into
saved station settings or Favorites.

The reference projects are MIT-licensed. The RadioDroid implementation is
original Java using public endpoint schemas and station addresses independently
checked against live responses. The optional playlist contains three independently verified stream URLs and one
station favicon reference. No donor JavaScript or artwork was bundled. Album covers are fetched at runtime from their original hosts.
[ScrobbleRadio](https://github.com/jbwharris/scrobblerad.io) ·
[Web Scrobbler metadata-filter](https://github.com/web-scrobbler/metadata-filter) ·
[KEXP official stream URLs](https://www.kexp.org/mobile/kexp-livestreams/) ·
[MusicBrainz search](https://musicbrainz.org/doc/MusicBrainz_API/Search) ·
[Cover Art Archive API](https://musicbrainz.org/doc/Cover_Art_Archive/API)

## Build and unit tests

```powershell
.\gradlew.bat :app:testFreeDebugUnitTest :app:assembleFreeDebug :app:assemblePlayDebug :app:lintFreeDebug --continue --offline --console=plain
git diff --check
```

Java 17, Gradle 9.7.1 and the workspace Android SDK. The suite ran 1,541
tests with zero failures, zero errors, and three skips. Lint reported zero
errors, 939 warnings, and one hint. Free and Play debug APKs assembled.
[Gradle output](gradle.txt)

Final artifacts from `8e64c6d7`

| APK | SHA-256 |
| --- | --- |
| [Free debug APK](../../app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-8e64c6d7.apk) | `45BB7488AF7A014AFB45F7BFFE51A3E056A48C7356C43D4F51FE2A53D645C11A` |
| [Play debug APK](../../app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.912-morckx-8e64c6d7.apk) | `4ACE90B9F2FD52F13B47BFFE914A5378EFF20FA6C3578823EE0A48B50F3DF101` |

## Live data and emulator

The disposable Android 14 x86_64 emulator ran with the workspace's test
database marker. [Emulator commands](emulator-smoke.py)

- KEXP's real `/v2/plays/` payload showed dated `trackplay` and `airbreak`
  rows. The source identified Funkommunity's *Start Again* on *Chequered
  Thoughts*. Its Cover Art Archive image returned HTTP 200 with
  `Content-Type: image/jpeg` after redirects.
- CHIRP supplied Sam Cooke's *Bring It On Home To Me* with its official album
  cover for *Portrait of a Legend 1951–1964*. The emulator displayed the
  decoded image and published the song and artist through MediaSession. This
  sample used the explicit CHIRP custom-source fields on the real CHIRP
  stream. The later *Festival* play had no cover in the CHIRP payload and
  exercised the fallback. [CHIRP play record](https://chirpng-prod-cms.chirpradio.org/api/tracks-played/60a56d5b-220f-48b8-b4d6-d28c7ccad601)
- The emulator also displayed Aphex Twin’s *Alberto Balsalm* from CHIRP's
  live API with its cover in Now Playing, history, the mini-player, and
  Android’s media controls. The image came from the Apple Music CDN URL in
  CHIRP's response. A repeated MusicBrainz query returned HTTP 503 during
  live checking. The resolver’s exact, ambiguous, and missing album cases
  passed as JVM tests.
- The live KCRW Simulcast response contained a timestamp from the prior day.
  The maximum-age rule rejects that record. Its album image endpoint returned
  HTTP 200 with `Content-Type: image/jpeg`.

The emulator finalized a 1,868,850-byte CHIRP AAC recording and reopened
it in the timeline player, which reported 1 minute 56 seconds. That
recording had no embedded song boundaries. Artwork on a populated
recording timeline was not verified on device.

[Now Playing and track history](now-playing-live.png) ·
[Sam Cooke playback](sam-cooke-live.png) ·
[Mini-player](mini-player.png) ·
[Android media controls](media-session.png) ·
[Track history details](track-history-detail.png) ·
[Saved recording](saved-recordings.png) ·
[Recording playback](saved-timeline.png)

[Station history in light mode](history-light.png) ·
[Station history in dark mode](history-dark.png). These two captures show
the final APK. The earlier playback and recording captures predate the
finishing toolbar contrast adjustments.

Physical-device behavior, live Last.fm account
submission, ARM64 SRM runtime, and an Android Auto head unit were not verified.
The connected phone did not receive an APK, recordings, or settings changes.
