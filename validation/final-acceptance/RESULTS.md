# December 2026 final acceptance

The acceptance candidate is RadioDroid 0.86.913-morckx, version code 109,
rebuilt from local commit `01886c6b` (the earlier `4a7fd513` build supplied
the emulator, SRM and recording runs; the final rebuild repeated the full
build/test/lint pass and the phone QA checks). The Moto retained the original
production installation. Device playback and recording used the separate
`net.programmierecke.radiodroid2.qa` package. The release replacement was
rehearsed on a disposable Android 14 emulator with synthetic data.

## Material 3 review

Compared the earlier Moto captures with the December home and dark player
mockups in the outer workspace. The work kept the
existing navigation and player controls. Station rows now use smaller square
logo tiles, tighter spacing, and a readable title hierarchy. The cover fills
its frame, the title follows directly under it, and the mini-player and
history use rounded square artwork. Track history and recording progress
use flat rows. The view toggle, selected navigation and rewind now use
theme colours. Inhailer Radio supplied the album artwork visible on the final
dark Now Playing screen. CHIRP demonstrated station-logo fallback when the
public feed had a title and artist with no cover.
[Earlier Favorites](../december-2026-real-phone/final-light-list.png) ·
[Earlier Now Playing](../december-2026-real-phone/fresh-full.png) ·
[Updated Favorites](emulator-favorites-light.png) ·
[Updated mini-player](emulator-album-mini-dark.png) ·
[Updated Now Playing](emulator-album-now-playing-dark.png)

After the final rebuild the QA APK was installed over the phone's QA package
and the Material 3 screens were re-checked in both themes:
[light list](phone-final2-favorites-light.png),
[light player](phone-final2-player-light.png),
[dark list](phone-final2-favorites-dark.png),
[dark player](phone-final2-player-dark.png).
No real UI bug was found in these latest captures (no clipped text, overlap,
missing contrast, covered mini-player or misplaced controls), so no UI code was
changed in the final pass. The earlier `phone-final-favorites.png` and
`phone-final-player.png` captures remain as the pre-rebuild comparison.

## Metadata sources

`python -B validation/final-acceptance/fetch-feeds.py` requested each bundled
ScrobbleRadio connector once for the paired parser comparison. The harness
saved the real MIME type and fetch time. `evaluate-feeds.ps1` then exercised
the Android project's compiled registry and parser against those same captures.
It checked every exact stream URL and a neighbouring unregistered URL.

| Check | Result |
| --- | --- |
| Exact stream lookups | 67 matched |
| HTTP responses | 56 successful, seven 404 responses, one 410 response and four timeouts |
| Accepted by the original parser | 35 of 56 captured responses |
| Accepted by the earlier parser pass | 45 of 56 captured responses |
| Accepted by the final rebuilt parser | 50 of 56 captured responses |
| Parsed records with a cover field | 4 before, 11 after. Known Live365 blank artwork is filtered before loading. |

Fixed Live365 timestamps with a space and fractional seconds, RadioKing
offsets without a colon, Sabotage's use of a track end as its start, SoCal
Sound JSON labelled as HTML, WHSN XML, and an Inhailer substring filter
that rejected “The Ladder”. The final parser pass also fixed:

* **CHMA read the previous song.** `scrobbleradio-chma` pointed at
  `body.recently_played.0`; live verified it now reads `body.now_playing`
  (`Winter Wonderland` / `Laufey` instead of the previous track).
* **JSON epoch timestamps in scientific/decimal form.** A JSON number such as
  `1797722367.0` is rendered by org.json as `1.797722367E9`; the numeric
  timestamp parser now accepts that form and preserves fractional seconds.
* **Long current songs and DJ mixes.** A `json-path` source now honours the
  feed's `durationPath` up to four hours and otherwise keeps the current-song
  lease (10 minutes), instead of rejecting every timestamp older than six
  minutes. `metadata_sources.json` enables `duration` for
  `scrobbleradio-indiegoogleplus`; the live `untidyradio` 58-minute mix stays
  accepted while its end time is in the future.
* **WHSN XML remains a dedicated XML parser.** The live `text/xml`
  `player_status_update/WHSN.xml` snapshot is parsed by
  `securenet-playlist` and accepted (`The Strumbellas / Young & Wild`,
  artwork and timestamp present), not forced through the JSON connector path.

The remaining six rejected snapshots are unavailable or genuinely stale:
`ciut` (latest row ended 39 minutes earlier), `loudspeaker.one` (a long show
past its recorded start), `ckut` (no current segment), `radionovanuit`
(`updated=0`, no fields), `wrfl` (2020 DJ placeholder) and `xrayfm` (`null`).
A Live365 ad with zero duration and the same text in both track fields is
rejected. Unavailable feeds and responses without usable current music remain
unavailable. The production parser continues to reject stale records. The
Android playback pass and parser pass are reported separately so that
receiving metadata is distinguishable from publishing an audio-timed track.

The Android QA package played Inhailer, WHSN, SomaFM Groove Salad, FLOOD FM
and The SoCal Sound. Inhailer, Groove Salad and FLOOD FM published discovery
metadata after the exact source agreed with their native stream tags. WHSN
and SoCal published native tags during the short smoke pass. Their newly
fixed feed responses also passed the independent response replay.
[HTTP results](feed-http-final.txt) · [Original before](feed-parser-before.txt) ·
[Earlier pass](feed-parser-after.txt) · [Final parser pass](feed-parser-final.txt) ·
[Emulator playback](emulator-live.log)

## Build and emulator checks

Run from the product repository with the workspace JDK 17 and SDK.

```powershell
.\gradlew.bat --offline :app:testFreeDebugUnitTest :app:testQaDebugUnitTest :app:lintFreeDebug :app:lintQaDebug :app:assembleQaDebug :app:assembleFreeDebug :app:assemblePlayDebug :app:assembleFreeRelease :app:assemblePlayRelease :app:assembleQaDebugAndroidTest --console=plain
```

Final rebuild from `01886c6b`: Free and QA each ran **1,566** unit-test cases
with zero errors or failures and three skips (the three new parser tests are
in `JsonPathStationParserTest`). Free lint reported **0 errors** (932 warnings,
1 hint); QA lint reported **0 errors** (934 warnings, 1 hint). All five app
variants and the QA instrumentation APK built successfully in 1 m 11 s
([final Gradle log](gradle-final.log)). The instrumented tests were not rerun
after the parser-only commit; the earlier 23-test emulator pass below used the
same test fixtures and playback code.
On the emulator, `adb shell am instrument -w -e class <classes> net.programmierecke.radiodroid2.qa.test/net.programmierecke.radiodroid2.tests.CustomTestRunner`
passed 23 tests across AutoBrowseTreeTest, MigrationTest,
MetadataDiscoveryContractTest, UIFavouritesFragmentTest, UIRotationTest and
UISmallPlayerTest. The first rotation run failed before rotation because the
mock rushed the complete file to the player and then closed the live
connection. Pacing the audio fixture fixed the test without a playback change.
The fixture correction is in test-only commit `70d1d34e`.
[Gradle](gradle-verification.log) ·
[Instrumentation](emulator-paced-instrumentation.log)

## Release signing and data preservation

The phone reported the original production package at version code 108.
Pulled its APK read-only and checked both manifests with `aapt dump badging`.
The local Gradle release builds are unsigned. For the emulator rehearsal,
signed the Free release with the existing Android debug key and checked both
APKs with `apksigner verify --min-sdk-version 23 --print-certs`.
The certificates matched. `zipalign -c -P 16 4` also passed.

The signing certificate on the installed APK is an Android debug
certificate. The signed copy was used for local compatibility testing.
The repository release outputs remain unsigned.

**Safe prod status (no overwrite).** The final rebuild was not installed over
the production package. The phone still reports production
`net.programmierecke.radiodroid2` at `versionCode=108` / `0.86.912-morckx`
and QA `net.programmierecke.radiodroid2.qa` at `versionCode=109` /
`0.86.913-morckx`; the production preference, metadata-binding and database
hashes are unchanged (`947cda42…039`, `79f601b7…f42`, `6b098a40…efb`) in
[phone-handback-final.log](phone-handback-final.log). The installed production
APK and the final debug/QA APKs all carry the same Android debug signing
certificate (`SHA-256 6b30c5da…12cd`). The Free and Play **release** outputs of
the final rebuild are unsigned (`ERROR: Missing META-INF/MANIFEST.MF`); the
Play upload key is not available in this workspace. The v108→v109 in-place
upgrade rehearsal on the disposable emulator therefore remains the only
upgrade proof: same `versionCode 109`, `minSdk 23`, schema 6 and matching
debug certificate. Do not overwrite the production install as part of this
QA pass; a store release still needs the real upload key.

On the disposable emulator, `upgrade-emulator.py` installed the extracted
v108 baseline, seeded synthetic station, folder, track, schedule and run
rows, then let v108 normalize its favorites and history lists. `adb install -r`
accepted the signed v109 release. After launch, the Room schema was still 6,
SQLite returned `integrity_check=ok`, and the seeded database rows, both
station lists, theme and station metadata preference compared equal.
The first comparison caught the baseline fixture still in raw input form.
Running it through the old app before the comparison removed the difference.
[Certificate and package check](emulator-upgrade.log) ·
[Upgrade retest](emulator-upgrade-retest.log)

## Real-phone SRM and recording

The Motorola Moto G Power 5G (2024), Android 15 ARM64, played Radio Paradise
in SRM-only mode inside the isolated QA app. The phone slept for 25 minutes.
At approximately minute 15, Android reported the display OFF, the media
session remained PLAYING, and the pending MP3 was 13,909,961 bytes. The
final file was 24,208,101 bytes, 44.1 kHz stereo MP3, 128 kbps, 25:12.98.
`ffprobe` reported those properties and `ffmpeg -v error -xerror -i ... -map 0:a:0 -f null -`
decoded the full file with exit code 0. The first file check ran before the
MediaStore rename was visible. The second found the finalized recording.
The QA-created file was removed from shared storage after validation.

The app published six distinct confirmed tracks with the display off by
minute 20. The proof pairs were 30-second windows. Radio Paradise’s direct
stream tag independently matched Suki Waterhouse’s “Notting Hill” within
two seconds of the app’s confirmation. The station's public play log
also included Queens of the Stone Age’s “Like a Drug”. Some intervening
tracks did not get two matching SRM windows. This run verifies repeated
changes and background operation, with incomplete track coverage.

USB power stayed on. Battery level remained 100% and charge counter
5,025,700 µAh. Reported battery temperature was 27 °C initially and 26 °C
near the end. Off-charger battery drain was unmeasured.

[Recognition checkpoint](srm-confirmations.txt) ·
[Independent station metadata](radio-paradise-independent.txt) ·
[Recording verification](phone-recording-retest.log)

## Android Auto and account checks

### Android Auto (Desktop Head Unit)

The Moto's Android Auto developer mode already had its head-unit server
available. Its settings overflow was used to **Start head unit server** for the
check and **Stop head unit server** afterwards; developer mode was left as
found (the overflow again shows *Start head unit server* and *Quit developer
mode*). Projection used a temporary `adb forward tcp:0 tcp:5277`, removed at the
end; the reverse tunnel stayed `UsbFfs tcp:8099 tcp:8099`.

`dhu-final-browse.py` opened the QA package from the Android Auto media rail,
walked the browse tree (Favorites list, Folders, Imported Stations), and opened
CHIRP Radio; `dhu-final-check.py` then kept the session playing for five
minutes and toggled head-unit pause/play. Results:

| Check | Result |
| --- | --- |
| Browse rail / Favorites list | **PASS** — QA stations listed (QA Local Stream, QA Custom Metadata, QA Recording, QA Legacy Deleted Fixture, KEXP, CHIRP, Radio Paradise, KCRW) |
| Folders / Imported Stations | **PASS** — both open and show the expected empty state for the QA fixture (no folders/imports seeded in QA) |
| Select CHIRP Radio | **PASS** — MediaSession `PLAYING`, description `CHIRP Radio`; DHU renders the QA artwork and title |
| 5-minute playback | **PASS** — MediaSession `PLAYING` at minutes 1, 2, 3, 4 and 5; QA process alive throughout |
| Head-unit pause / play | **PASS** — `PAUSED(2)` after media_pause, `PLAYING(3)` after media_play |
| DHU audio log | **PASS** — audio stream opened and buffered (`Audio start` / buffered bytes) |
| Production isolation | **PASS** — prod hashes identical before/after; QA stopped at end; no host forward left; tunnel 8099→8099 |

This is an Android Auto Desktop Head Unit check, not a physical car head unit.
[Browse favorites](dhu-final-browse-favorites.png) ·
[Folders](dhu-final-browse-folders.png) ·
[Imported Stations](dhu-final-browse-imported.png) ·
[Playing](dhu-final-browse-playing.png) ·
[5-minute capture](dhu-final-07-playing-5min.png) ·
[Observations](dhu-final-observations.txt) ·
[Browse log](dhu-final-browse.log) · [DHU log](dhu-final.log) ·
[Browse script](dhu-final-browse.py) · [Playback script](dhu-final-check.py)

### Last.fm / ListenBrainz real accounts

Checked the QA and production preference files and the workspace environment
for real credentials: **none exist**. The production package has no Last.fm or
ListenBrainz credential; the QA package only has the mock-server placeholders
(`last_fm_api_key`, `listenbrainz_token`, debug base URLs) used by the earlier
mock-server run. Therefore real Last.fm / ListenBrainz account submission
remains **UNVERIFIED / BLOCKED (no user credentials)**; the mock-server
end-to-end test and protocol/unit tests remain the available evidence.

## Final rebuilt artifacts

Built from local commit `01886c6b` (version code 109, versionName
`0.86.913-morckx`):

| Variant | File | SHA-256 |
| --- | --- | --- |
| Free debug | `RadioDroid-free-debug-DEV-0.86.913-morckx-01886c6b.apk` (18,256,324 B) | `8BFE1300762C04B3E286C113D5A78304C1B349D77FCD84F77B9E2BEF5C96185A` |
| Play debug | `RadioDroid-play-debug-DEV-0.86.913-morckx-01886c6b.apk` (19,664,312 B) | `B963FA6CF37E23B839E6755056CC79C3AE2E044C14C7F0ACBE7F8086AD121633` |
| QA debug | `RadioDroid-qa-debug-DEV-0.86.913-morckx-01886c6b.apk` (18,256,304 B) | `3787E74B67328B00C4E1BB6DAF18512DAB9DF41531840789F2C9800D826B2A65` |
| Free release | `RadioDroid-free-release-0.86.913-morckx-01886c6b.apk` (14,583,083 B) | `140045E1A9B63EA80256D69E6D72C9480DCF37851B17C8BA8385B6B6FCF6F1EF` (unsigned) |
| Play release | `RadioDroid-play-release-0.86.913-morckx-01886c6b.apk` (15,780,233 B) | `E1EB9E4429631721B80937C97018281D858A2ECB9D15576AECB82065EF5260D3` (unsigned) |

The QA debug APK was installed over the phone's QA package only for the final
UI screenshots; production was never installed over, started, stopped or
modified.
