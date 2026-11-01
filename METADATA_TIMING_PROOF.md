# The proof of the timing of an outside service

Date: 2026-10-31 / 2026-11-01. Follow-up to
[Phase 1](METADATA_DISCOVERY_IMPLEMENTATION.md) and
[the coverage expansion](METADATA_COVERAGE_EXPANSION.md).

Until now the app only called an outside name **verified** when it agreed with
the tags that the stream itself was showing. That is the safest rule there is,
but it means that a station whose stream says nothing can never have a song
name that the app is sure of. This phase closes that gap **without** weakening
the rule: a second, independent proof was built, and the name of the proof is
written into the log so that a reader can always see why a song was shown.

## The three proofs

`ExternalTimingVerifier.proof()` tries the proofs in the order of their
strength and names the one that holds.

| Proof | What it needs | What it proves |
|---|---|---|
| `NATIVE_TAG` | the tags of the stream name exactly the song of the outside service | the outside name is the song in the audio (the rule of the earlier phases) |
| `ANNOUNCEMENT` | the stream announced the song, the outside service names the same song, and the two have agreed at **two different song changes** of the station | the outside name is the song in the audio, **without** a tag at the moment of the question |
| `DELAY` | the outside service gave the exact time the song started, and the **measured delay of the station** puts that time on the place in the audio where the stream announced a song | the same, for a service that writes the name in another way |
| `NONE` | — | nothing proves it; the record stays `RECENT` |

The announcement proof rests on one measured fact: **the change of the name in
the stream and the change of the name in the outside service are the same
event.** On Vintage Obscura Radio (Icecast 2.4.4) the two were seen from two
places within **1.54 s** over four song changes (+0.626, −0.446, −1.344,
−1.540 s); on Street Sounds Radio within **2.12 s** over three song changes
(+0.269, −1.380, +0.743 s). The name of the stream is the evidence of the
audio; the name of the service says *which* song it is.

The delay proof rests on another: the delay of a station does not change from
one song to the next, so it can be measured — but only when at least **three**
different songs of the service and **three** different song changes of the
audio agree on it, and when they agree closely
(`ExternalTimelineAligner.MIN_MATCHES = 3`). A delay that is only measured
once is a guess and is refused.

## What is published, and what is not

The rule of the earlier phases is unchanged: an outside record may only
publish its song tags when it is `VERIFIED`
(`NormalizedTrackMetadata.mayPublishSongTags()`). A record that is only
`RECENT` is shown with its label and reaches neither the MediaSession, nor
the notification, nor the scrobbler, nor the history. The player logs the
proof with every publication:

```
DIAG what=metadata album=… artist=… freshness=verified mapping=unmapped
           proof=announcement raw_artist= raw_title=…
```

## The reading of a name is not cosmetic

The same song reaches the app in several shapes, and the platform of
Vintage Obscura alternates between them:

```
Trubadurzy - Uśmiechajcie się dziewczęta [Poland, Psych Pop] (1969)
'Trubadurzy - U&#347;miechajcie si&#281; dziewcz&#281;ta [Poland, Psych Pop] (1969)'
'Kamuran Akkor - &#304;kimiz Bir Fidan&#305;z [Turkey, Groovy Funk/Soul/Psych] (1975)'
Kamuran Akkor - Ä°kimiz Bir FidanÄ±z [Turkey, Groovy Funk/Soul/Psych] (1975)
```

and the device found a third shape, with the quotes inside the name escaped by
a backslash:

```
Lazy [USA, Outsider, Pop, Rock, Jazz] (1985): It's also strangely ambitious …
'Lazy [USA, Outsider, Pop, Rock, Jazz] (1985): It\'s also strangely ambitious …
```

`SongIdentity` is the one place that reads a name back: the quotes around the
name are taken off, the entities are read back, the backslashes before a
quote are read back, a name that was written in Latin-1 and read as UTF-8 is
read back, the spaces are put into one shape and the identity of a song is
the name in one shape and in small letters. Without this the proof would
fail for the shape of the text and not for the song.

## What the device showed

The run of thirty minutes wrote every fifteen seconds what the MediaSession of
the system carried, what the notification of the app carried and what the log
of the app said (`validation/timing-proof/device-proof-vintage.json`, 118
samples).

```
notification:  android.title=String (Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984))
               android.text=String (Hammers Rule)
MediaSession:  metadata: size=8, description=Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984), Hammers Rule, null
```

**Ten** songs of the outside service reached the MediaSession of the
production app, one after the other: *OXZ -- Touching My Heart*, *Pool Of
Piranhas*, *Dowanna Love*, *Character Assassinator*, *Marble Station*,
*Darkness on the Other Side*, *Isolation*, *Kill For Kicks*, *Je suis mort*
and *Hard as a Rock*. The counter of the corroborations rose from 0 to **9**
over the same run, and the rows that the app put into the history carry the
same ten songs with their artist — the names of the outside service went the
whole way, and the protection of the scrobbler let them through because they
were proven.

## Two defects that only the device could find

**The escaped quotes.** The counter of the corroborations stayed at `1` for
ten minutes on the device while the platform and the stream wrote the same
song in two shapes. The name of the escaped shape is now read back
(`SongIdentity.unescapeBackslashes`).

**The order of the two sides.** The agreement of the stream and the service
is a state and not an event, but the counter only looked at the moment the
service changed its name. On the device the service named the new song
**twenty-one milliseconds before** the stream announced it, and the agreement
was never counted. The counter now looks for the agreement every time **one**
of the two sides says something, and every song is counted only once, because
a station writes the same name again and again while the song plays.

## The announcement proof on the device

The confirmation run with the final binary
(`validation/timing-proof/device-proof-final.json`, 900 s, 59 samples) caught
the announcement proof as the proof that let a name be published. At 21:41:40
the tag of the stream was gone, the platform of the station named the song,
and that song was the one the stream had announced — so the name of the
**platform** was published on the strength of the announcement, not on the
strength of a tag:

```
21:41:21.484 DIAG what=metadata … artist=The Pin Group … proof=none source=stream
21:41:40.151 DIAG what=metadata … artist=The Pin Group … freshness=verified
                 mapping=unmapped proof=announcement source=discovery
                 title=Coat [New Zealand, post-punk] (1981)
21:41:45.488 The stream named a song. corroborated=3 title=Coat [New Zealand, post-punk] (1981)
```

Six different songs of the platform were published in that run, seven different
songs were seen in the MediaSession of the system, the counter of the
corroborations rose from 0 to **5**, and the log of the run holds twelve
`proof=native_tag`, one `proof=announcement` and twelve `proof=none`.

## A defect in the database of the device

The unique index of the number of the station had lost the row of the test
station. Two things followed from it:

* SQLite refused every change of the number of the station, so the row could
  not be put back;
* the app writes the station it holds in its memory back into the database and
  into the preferences, so every change that was made in the database alone
  was undone as soon as the app started.

The index was rebuilt from the table (`REINDEX`), the address of the station
and the preferences were changed together while the app was stopped, and
`PRAGMA integrity_check` says `ok` again. The helper is
`scripts/set-station-everywhere.py` of the workspace.

## The stations that were read for a long time

| Station | Platform | What the platform gives | The distance between the change in the stream and the change in the platform |
|---|---|---|---|
| Vintage Obscura (Icecast 2.4.4) | `/status-json.xsl` | the name | +0.626, −0.446, −1.344, −1.540 s |
| Street Sounds Radio (Icecast 2.4.0) | `/status-json.xsl` | the name | +0.269, −1.380, +0.743 s |
| AzuraCast demo (Liquidsoap) | `/api/nowplaying/<shortcode>` | the name **and** `played_at` | −5.613, −8.943, −8.306 s |
| Art of Music (SHOUTcast 2.4.7) | `/statistics?json=1` | `streams[].songtitle`, **no time** | +0.192 s |
| Melodía Stereo | `api.instant.audio/data/playlist/11/melodia` | the name **and** `track_played` | the lag could not be measured |

The AzuraCast platform writes the name **differently** from the stream
(`Silva Hound - Cool Friends: The Remixes - Cool Friends (Rob Gasser Remix)`
against `Silva Hound - Cool Friends (Rob Gasser Remix)`), so the two names
cannot be compared and only the **delay proof** can work there. A SHOUTcast
server gives a name and **no time at all**, so a station of that kind can only
reach the outcome *recent outside song, timing not verified*. The page of the
statistics of the server of *Art of Music* lists **two** streams whose names
differ, and the name on the page flips between the two every three seconds —
the app binds the record to the exact path and to the number of the stream
(`ShoutcastJsonParser.match()`), so the flip cannot reach the user.

## Melodía Stereo

The feed of the station is the best feed that was found: it names every song
and says exactly when it started, on the wall clock (the newest song had
started 96.4 s before the poll that found it). And it still cannot be
proved, because the streams of the station carry **nothing at all** that the
app can observe: no name, no tag, no announcement, no clock in the audio.

The clock of the provider in the address of the segments (`elp=YYYYMMDDHHMMSS`)
is a real clock: it advances 1:1 with the wall clock and stands 18 688 s away
from UTC, with a spread of 9.9 s over twenty minutes. Read as the local time
of the provider, the live edge of the HLS version trails the wall clock by
11 min 28 s. The lag between the feed and the audio could **not** be
measured: the offline detector found 1 of the 6 song changes inside the
capture window, which is not good enough to publish a song.

The outcome for Melodía is therefore **recent outside song, timing not
verified**. To make it "verified" the app would have to read the decoded
audio and find the song changes itself; that means a tap in the playback
chain, and the playback chain is not to be touched.

## Infomaniak

The number in `/api/radio/<n>/metadata` is the identifier of the station
**inside the account of its owner**, as the support pages of Infomaniak say
themselves:

> *"the `station_id` value is essential for querying the metadata and cover
> art APIs; this is the **station ID and not the radio pack ID**, which you
> can find: via an API call, or directly from the URL of your dashboard on the
> Infomaniak Manager: `https://manager.infomaniak.com/v3/{account_id}/ng/streaming-radio/pack/{pack_id}/station/{station_id}/dashboard`"*

There is no public directory: `metadata.infomaniak.com/api/`, `/api/stations`,
`/api/radio/`, `/api/radio/channels`, `/api/channels`, `/api/radio/list`,
`www.infomaniak.com/en/radio` and every route of `api.infomaniak.com` answer
404 or `method_not_found`; `ice.infomaniak.com`, `radio.infomaniak.com`,
`stream.infomaniak.com` and six other hosts do not exist (checked over
DNS-over-HTTPS, so it is not the resolver of the machine); the whole Radio
Browser catalogue was scanned and holds no Infomaniak station. The app
therefore **does not** claim Infomaniak coverage and must not guess an
identifier. What Infomaniak offers instead is the owner side: the name is
written into the data of the stream by the station itself, and the app reads
it there.

## The state of the code

| File | What it does |
|---|---|
| `station/live/metadata/SongIdentity.java` | **new** — reads a name back the way a service wrote it; the identity of a song |
| `station/live/metadata/AudioSongBoundaryDetector.java` | **new** — the places in the audio where the stream named a song, with the place of the player and the moment it was seen |
| `station/live/metadata/ExternalTimingVerifier.java` | **rewritten** — the decision; `proof()` names the proof that holds |
| `station/live/metadata/ExternalSongTimeline.java` | **new** — the songs of a platform, with an exact time or a bracket |
| `station/live/metadata/ExternalTimelineAligner.java` | **new** — measures the delay of a station; three songs have to agree |
| `station/live/metadata/TrackMetadataNormalizer.java` | the raw name and the raw artist pass through `SongIdentity.clean` |
| `players/PlayerWrapper.java`, `players/RadioPlayer.java` | the callback `onStreamSongAnnounced(rawTitle, positionMillis)` |
| `players/exoplayer/ExoPlayerWrapper.java` | `onMetadata` announces the song and the place of the player |
| `service/PlayerService.java` | `onStreamSongAnnounced`, `externalSongProof`, `showBestTrack`, `applyProviderTrack`, the proof in the log |
| `station/live/metadata/discovery/IcecastStatusParser.java` | uses `metadata_updated` as the exact time of the song |
| `station/live/metadata/discovery/DiscoveryTrack.java` | the lease of the current song of a platform |

The playback engine was not touched: `ExoPlayerWrapper` only reads the
metadata that Media3 already hands over, and the ring buffer is unchanged.

980 JVM tests in 119 suites pass, lint has no error, and both debug APKs
build.

## What is still open

* The announcement proof was exercised on the device on a station whose own
  tag was also present at the moment of the publication, so the publication
  itself went through `native_tag`. The announcement proof as such is covered
  by the unit tests and by the counter of the corroborations, which rose to
  two over two song changes on the device.
* The delay proof was measured on the host (AzuraCast: the platform is 5.6 to
  8.9 s away from the stream) but was **not** published on the device: the
  spread of 3.33 s is wider than the tolerance of 3 s, so the proof would
  have been refused anyway.
* The tap on the decoded audio, which would make Melodía and the other
  stations without any name provable, was **not** made. The offline evidence
  says that a detector has to be much better before it may publish a song.
* Panoscrobbler was not run against the session, and no live scrobble was
  made; the name of the scrobbler is read out of the same metadata that the
  MediaSession of the device carried.
* Nothing was pushed and no pull request was opened.
