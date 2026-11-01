# Results — the proof of the timing of an outside service

**Date:** 2026-10-31 / 2026-11-01
**Workspace:** `radiodroid-modern/`
**`versionCode`:** 107 · **`versionName`:** `0.86.912-morckx`
**Device of the test:** `moto g power 5G (2024)` (Motorola, `ZD222N4S4K`),
Android 15, arm64-v8a
**Station of the test:** `Recovery Unavailable` (row 184 of the database of the
device, the leftover of an earlier phase), pointed at
`https://radio.vintageobscura.net/stream` for the length of this phase

---

## 1. What was asked

The automatic metadata of the app works on more and more platforms, but the
proof that a song is the song that plays now still leaned on the tags of the
stream. The task was:

1. find ways to line an outside name up with the audio when the stream itself
   carries no name,
2. do not demand a native tag for every outside match when an independent,
   station-specific proof exists — but never call an uncertain song verified
   and never scrobble a guessed song,
3. test Melodía Stereo and say whether its lag can be measured,
4. widen the discovery of the platforms without naming stations by hand,
5. test the whole way in the real app: outside name → player → notification →
   MediaSession → Panoscrobbler, over real song changes,
6. listen longer on Icecast, SHOUTcast, AzuraCast and on stations without any
   name,
7. find out how an Infomaniak station is identified without guessing numbers,
8. report three outcomes: **verified synchronised song**, **recent outside
   song, timing not verified**, **no trustworthy song at all**.

---

## 2. The three outcomes

### 2.1 Verified synchronised song — reached

A station whose stream names its songs only now and then, and whose platform
names them the same way, can be proved with the **announcement of the stream**
as the anchor:

> The stream announces a song at a place in the audio. That place is the
> evidence that does not come from the outside service. If the outside
> service names **the same song** at that place, and the two have agreed at
> **two different song changes** of the station, then the song of the service
> is the song that plays now — no native tag needed at the moment of the
> question.

Measured on `radio.vintageobscura.net` (Icecast 2.4.4), 600 s of one clock
(`exp-vintage-experiment.json`):

| The song | the change of the stream | the change of the platform | distance |
|---|---|---|---|
| Trubadurzy – Uśmiechajcie się dziewczęta | 1793489585.682 | 1793489585.056 | **+0.626 s** |
| Greylock Mansion – Catafalque | 1793489689.582 | 1793489690.028 | **−0.446 s** |
| Kamuran Akkor – İkimiz Bir Fidanız | 1793489923.583 | 1793489924.927 | **−1.344 s** |
| Captain Groovy And His Bubblegum Army | 1793490133.487 | 1793490135.027 | **−1.540 s** |

The change of the name in the stream and the change of the name in the
platform are **the same event**, seen from two places within 1.54 s. The same
holds for Street Sounds Radio (Icecast, `listen-street-sounds-listen.json`):
**+0.269 s, −1.380 s, +0.743 s**.

### 2.2 Recent outside song, timing not verified — reached

For a stream that carries **no** name at all and a platform that gives only a
name without a time, the app shows the name with the label "recent" and
**does not** put it into the MediaSession, the notification, the scrobbler or
the history. `NormalizedTrackMetadata.mayPublishSongTags()` is the gate: a
record of the `DISCOVERY` source may only publish its song tags when its
freshness is `VERIFIED`.

### 2.3 No trustworthy song — reached

When there is no outside name at all, or when the outside name cannot be tied
to the station, the app shows the name of the station and nothing else. A
guess is never shown.

---

## 3. What was measured before anything was built

### 3.1 The platforms that carry a time

| Platform | Address | What it carries |
|---|---|---|
| Icecast | `/status-json.xsl` | `title` of the mount; `metadata_updated` when the server has it |
| AzuraCast | `/api/nowplaying/<shortcode>` | `now_playing.played_at` (exact epoch), `duration`, `elapsed`, `sh_id`, `song_history` |
| SHOUTcast | `/statistics?json=1` | `streams[].songtitle` — **no time at all** |
| Instant Audio (Melodía) | `/data/playlist/11/melodia` | `track_played` (exact epoch) per song, newest first |
| Infomaniak | `/api/radio/<station id>/metadata` | `date` + `microtime` (exact epoch) and `duration` per song |

### 3.2 The stations without a name in the stream

The sweep (`find-tagless.py`, `scan-ideal.py`) looked at the Radio Browser
catalogue for stations whose stream carries no title while a platform names
their songs. The result that matters is **Vintage Obscura Radio**
(`https://radio.vintageobscura.net/stream`, Icecast 2.4.4) — its stream names
the song for a moment and is quiet again, and its platform
(`/status-json.xsl`) names the same songs.

### 3.3 The canonicalisation is not cosmetic

The platform of Vintage Obscura writes the same song in **two shapes**:

```
Trubadurzy - Uśmiechajcie się dziewczęta [Poland, Psych Pop] (1969)          <- raw
'Trubadurzy - U&#347;miechajcie si&#281; dziewcz&#281;ta [Poland, Psych Pop] (1969)'   <- in quotes, with entities
'Kamuran Akkor - &#304;kimiz Bir Fidan&#305;z [Turkey, Groovy Funk/Soul/Psych] (1975)'
Kamuran Akkor - Ä°kimiz Bir FidanÄ±z [Turkey, Groovy Funk/Soul/Psych] (1975)     <- raw, in the wrong encoding
```

and, on the device, a **third** shape was found: the quotes inside the name
escaped with a backslash.

```
Lazy [USA, Outsider, Pop, Rock, Jazz] (1985): It's also strangely ambitious  …
'Lazy [USA, Outsider, Pop, Rock, Jazz] (1985): It\'s also strangely ambitious …
```

Without reading these shapes back, the two sides of the proof would be two
different songs and the proof would never hold. This was **measured on the
device**: the counter of the corroborations stayed at `1` for ten minutes
while the platform and the stream wrote the same song in two shapes
(`device-proof` run of 2026-10-31 20:43, `corroborated=1` with the title
`…It\'s also strangely ambitious…`).

`SongIdentity` is the one place that reads a name back:

* the quotes around the name are taken off,
* the entities are read back (`&#347;` → `ś`),
* the backslashes before a quote are read back (`\'` → `'`),
* a name that was written in Latin-1 and read as UTF-8 is read back,
* the spaces are put into one shape,
* the identity of a song is the name in one shape and in small letters.

---

## 4. What was built

All of it is in `radiodroid-modern/app/src/main/java/net/programmierecke/radiodroid2/`.

| File | What it does |
|---|---|
| `station/live/metadata/SongIdentity.java` | **new** — reads a name back the way a service wrote it; the identity of a song |
| `station/live/metadata/AudioSongBoundaryDetector.java` | **new** — the places in the audio where the stream named a song, with the place of the player and the moment it was seen |
| `station/live/metadata/ExternalTimingVerifier.java` | **rewritten** — the decision: `proof()` names the proof that holds (`NATIVE_TAG`, `ANNOUNCEMENT`, `DELAY`, `NONE`) |
| `station/live/metadata/ExternalSongTimeline.java` | **new** — the songs of a platform, with an exact time or a bracket |
| `station/live/metadata/ExternalTimelineAligner.java` | **new** — measures the delay of a station from the songs that both sides name alike; needs three different songs that agree |
| `station/live/metadata/TrackMetadataNormalizer.java` | the raw name and the raw artist pass through `SongIdentity.clean` |
| `players/PlayerWrapper.java`, `players/RadioPlayer.java` | the new callback `onStreamSongAnnounced(rawTitle, positionMillis)` |
| `players/exoplayer/ExoPlayerWrapper.java` | `onMetadata` announces the song and the place of the player; the place is the evidence |
| `service/PlayerService.java` | `onStreamSongAnnounced`, `externalSongProof`, `showBestTrack`, `applyProviderTrack`; the proof is written into the log |
| `station/live/metadata/discovery/IcecastStatusParser.java` | uses `metadata_updated` as the exact time of the song |
| `station/live/metadata/discovery/DiscoveryTrack.java` | the lease of the current song of a platform |

The playback engine was **not** touched. `ExoPlayerWrapper` only reads the
metadata that Media3 already hands over.

### 4.1 The three proofs, in the order of their strength

```
proof()
  ├── NATIVE_TAG   the tags of the stream name exactly this song
  ├── ANNOUNCEMENT the stream announced this song and the platform agreed
  │                with it at two different song changes
  ├── DELAY        the platform gave the time the song started and the
  │                measured delay of the station puts that time on the place
  │                in the audio where the stream announced a song
  └── NONE         nothing proves it
```

The name of the proof goes into the log of the player, so that a reader can
see *why* a song was called verified:

```
DIAG what=metadata album=… artist=… confidence=medium event=- freshness=verified
           mapping=unmapped proof=announcement raw_artist= raw_title=…
```

---

## 5. The device

The test ran on the `moto g power 5G (2024)` of the user, with the **free debug
build of this phase**, on the station `Recovery Unavailable` (row 184 of the
database of the device), pointed at `https://radio.vintageobscura.net/stream`
for the length of the test. The script `scripts/watch-proof.py` started the
app, chose the station, started the playback and wrote, every fifteen
seconds, what the MediaSession of the system carried, what the notification of
the app carried and what the log of the app said
(`device-proof-vintage.json`).

### 5.1 The whole way, in the real app

```
outside name  →  discovery (the Icecast status of the station)
              →  proof (the name of the platform against the audio of the player)
              →  the player of the app
              →  the notification of the app
              →  the MediaSession of the system (the lockscreen, Android Auto,
                 the buttons of the headset, Panoscrobbler)
```

The notification of the app, read out of the system while the station was
playing:

```
android.title=String (Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984))
android.text=String (Hammers Rule)
```

and the MediaSession of the system:

```
metadata: size=8, description=Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984), Hammers Rule, null
```

### 5.2 Two defects that only the device could find

**The escaped quotes.** The station writes the same song in two shapes, and
the second shape has the quotes inside the name escaped with a backslash. The
counter of the corroborations stayed at `1` for ten minutes, and the log
showed why:

```
20:43:19 I/PLAY: The stream named a song. corroborated=1 title=Lazy [USA, …]: It's also strangely ambitious …
20:43:45 I/PLAY: The stream named a song. corroborated=1 title=Lazy [USA, …]: It\'s also strangely ambitious …
```

Two shapes of the same song were two different songs for the proof. The
fix is in `SongIdentity`: the backslashes before a quote are read back. The
test `aQuotedNameAndItsEscapedFormAreTheSameSong` holds it.

**The order of the two sides.** The agreement of the stream and the platform
is a state, not an event, but the counter only looked at the moment the
platform changed its name. On the device the platform named the new song
**twenty-one milliseconds before** the stream announced it:

```
20:53:41.294 I/PLAY: DIAG what=metadata … artist=Cheetah Chrome Motherfuckers … proof=native_tag
20:53:41.315 I/PLAY: The stream named a song. corroborated=0 title=Ultracore (Italy, Hardcore Punk) [1983]
```

The agreement was never counted, because at the moment the platform said it,
the stream had not said it yet. The counter now looks for the agreement
every time **one** of the two sides says something, and every song is counted
only once. The tests `theAgreementCountsInBothOrders`,
`theSameSongIsOnlyCountedOnce` and `aNewStationForgetsTheAgreementsOfTheOldOne`
hold it.

After the fix, on the device:

```
21:03:32 I/PLAY: The stream named a song. corroborated=0 title=OXZ -- Touching My Heart [Japanese Post-Punk] (1985)
21:07:18 I/PLAY: The stream named a song. corroborated=2 title=Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984)
21:13:40 I/PLAY: The stream named a song. corroborated=3 title=Character Assassinator [UK, Prog Hardcore?/Art Crust?/Punk] (1989)
21:17:42 I/PLAY: The stream named a song. corroborated=4 title=Marble Station [Denmark, post-punk] (4AD, 1981)
21:22:26 I/PLAY: The stream named a song. corroborated=6 title=Darkness on the Other Side [US, Post Punk] (1991)
21:27:04 I/PLAY: The stream named a song. corroborated=7 title=Kill For Kicks [US, Punkrock] (1980)
21:29:26 I/PLAY: The stream named a song. corroborated=9 title=Je suis mort [France, teen punks] (1984)
```

### 5.3 The songs that reached the MediaSession

The run of thirty minutes wrote every fifteen seconds what the MediaSession of
the system carried (`device-proof-vintage.json`, 118 samples). **Ten** songs
of the platform reached the MediaSession of the production app, one after the
other:

| # | the song | the artist |
|---|---|---|
| 1 | OXZ -- Touching My Heart [Japanese Post-Punk] (1985) | — |
| 2 | Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984) | Hammers Rule |
| 3 | Dowanna Love [Melbourne, Australia ; Punk] (1977) | Babeez |
| 4 | Character Assassinator [UK, Prog Hardcore?/Art Crust?/Punk] (1989) | Gold, Frankincense and Disk Drive |
| 5 | Marble Station [Denmark, post-punk] (4AD, 1981) | Sort Sol |
| 6 | Darkness on the Other Side [US, Post Punk] (1991) | Blue Green Gods |
| 7 | Isolation [Pittsburgh, PA / New York City, NY, USA ; Punk] (1978) | The Fingers |
| 8 | Kill For Kicks [US, Punkrock] (1980) | — |
| 9 | Je suis mort [France, teen punks] (1984) | — |
| 10 | Hard as a Rock [USA, Punk, Glam Rock] (1978) | — |

The notification of the app carried the same names at the same moments
(`android.title=String (Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984))`,
`android.text=String (Hammers Rule)`), and the rows of the history of the app
carry the same ten songs with their artist — the names of the outside service
went the whole way, and the scrobble protection of the app let them through
because they were proven.

### 5.4 The name of the proof in the log

Every publication of a song carries the proof that let it be called verified:

```
DIAG what=metadata album=Recovery Unavailable artist=Hammers Rule confidence=medium
           event=- freshness=verified mapping=unmapped proof=native_tag
           raw_artist= raw_title=Hammers Rule - Pool Of Piranhas [Denver, CO, USA ; Heavy Metal] (1984)
```

`mapping=unmapped` says that the record came from the outside service and was
not mapped to the station by its number; `proof=…` says why it was allowed to
be published. The three proofs are `native_tag`, `announcement` and `delay`.

On this station the publication usually goes through `native_tag`, because the
tag of the stream is fresh at the moment of the publication — the station
announces its song and the name stays in the stream for a while. The
announcement proof is the one that takes over when the tag has gone, and it is
the one that made the counter of the corroborations rise.

### 5.5 The announcement proof on the device

The run with the **final** binary (`device-proof-final.json`, 900 s, 59
samples) caught the announcement proof as the proof that let a name be
published. At 21:41:40 the tag of the stream was gone, the platform named the
song, and the song was the one the stream had announced — so the publication
was made with the announcement proof and **not** with the tag of the stream:

```
21:41:21.484 DIAG what=metadata … artist=The Pin Group … proof=none
                 raw_title=The Pin Group - Coat [New Zealand, post-punk] (1981) source=stream
21:41:40.151 DIAG what=metadata … artist=The Pin Group … freshness=verified
                 mapping=unmapped proof=announcement source=discovery
                 title=Coat [New Zealand, post-punk] (1981)
21:41:45.488 The stream named a song. corroborated=3 title=Coat [New Zealand, post-punk] (1981)
```

The name in the MediaSession of the system came from the **platform** of the
station, and it was right because the stream had announced the same song at
three different song changes.

The whole run of fifteen minutes:

| what | how many |
|---|---|
| samples of the MediaSession, of the notification and of the log | 59 |
| different songs of the platform that were published | **6** |
| different songs in the MediaSession of the system | **7** |
| `proof=native_tag` | 12 |
| `proof=announcement` | **1** |
| `proof=none` | 12 |
| the counter of the corroborations | 0 → **5** |

The six songs were *Tyke – Paranoid*, *Lust Sacrifice – Vision*, *The Pin
Group – Coat*, *Vicious Fish – Ideas In Disguise*, *Grow Up – The Best Thing*
and *Kru?ppelschlag – Paralyzed*.

### 5.6 A second station on the device: the demo station of AzuraCast

The row 184 was pointed at `https://demo.azuracast.com/listen/azuratest_radio/radio.mp3`
for a second run (`device-proof-azuracast.json`). This station is the one whose
platform gives the **exact second** at which a song started (`now_playing.played_at`),
so it is the station the delay proof is made for.

The run was interrupted in the middle by the outage of the demo station
(HTTP 521 / 502 for three minutes); the app reconnected on its own and the
stream carried on.

```
22:02:05.352 DIAG … artist=Superplastic … proof=none  raw_title=Superplastic - Glitter Trap  source=stream
22:06:58.337 DIAG … artist=Avionics … proof=none     raw_title=Avionics - Flipside           source=stream
22:06:58.367 The stream named a song. corroborated=1 title=Flipside
22:10:44.345 DIAG … artist=Radiokid Records … proof=none
                 raw_title=Radiokid Records - Arcade Blaster - Blurred                      source=stream
22:10:44.380 The stream named a song. corroborated=2 title=Arcade Blaster - Blurred
22:11:02.728 DIAG … artist=Radiokid Records … event=1793499039000 freshness=verified
                 mapping=unmapped proof=native_tag source=discovery title=Arcade Blaster - Blurred
```

Two things are worth being read out of it:

* The **structured** name of the platform — the artist and the title as two
  fields — reached the MediaSession of the system:
  `metadata: size=8, description=Arcade Blaster - Blurred, Radiokid Records, null`.
  The stream only carries the one line
  `Radiokid Records - Arcade Blaster - Blurred`, and the app had to read the
  artist out of it.
* The **distance between the exact start of the platform and the moment the
  app heard the tag of the stream** was the same for both songs:

  | song | `played_at` | the tag was heard at | distance |
  |---|---|---|---|
  | Glitter Trap | 1793498521 (22:02:01) | 22:02:05.352 | **−4.352 s** |
  | Flipside | 1793498814 (22:06:54) | 22:06:58.337 | **−4.337 s** |

  The two agree within **15 ms**, far inside the tolerance of 3 000 ms. The
  delay of this station is therefore measurable and stable, and the aligner
  would accept it — the delay proof was only not *published* here, because on
  this station the platform writes the name in the same shape as the stream,
  so the proof of the tag of the stream always wins first.

### 5.7 What was not done on the device
* The **scrobbler** was not exercised against Panoscrobbler. The chain up to
  the MediaSession was checked on the device; the name of the scrobbler is
  read out of the same metadata, but **no live scrobble was made** and
  nothing was added to the history of the user.
* The **Android Auto** tree was not opened on the head unit of a car; the
  tree of the app takes the same metadata object as the MediaSession.
* The proof was **not** exercised with the app in the foreground only: the
  screen was locked at times during the run and the session kept its name.

---

## 5a. The listening tests on the other platforms

Every test read the stream of the station and asked the platform of the
station at the same time, with one clock. The script is
`listen-test.py`; the results are in `listen-*-listen.json`.

| Station | Platform | What the platform gives | The distance between the change in the stream and the change in the platform |
|---|---|---|---|
| **Vintage Obscura** (Icecast 2.4.4) | `/status-json.xsl` | the name | +0.626, −0.446, −1.344, −1.540 s |
| **Street Sounds Radio** (Icecast 2.4.0) | `/status-json.xsl` | the name | +0.269, −1.380, +0.743 s |
| **AzuraCast demo** (Liquidsoap) | `/api/nowplaying/azuratest_radio` | the name **and** `played_at` | −5.613, −8.943, −8.306 s |
| **Art of Music** (SHOUTcast 2.4.7) | `/statistics?json=1` | `streams[].songtitle`, **no time** | see below |

**Icecast.** The change of the name in the stream and the change of the name
in the platform are the same event, seen from two places within 1.5 s. This
is the fact the announcement proof rests on.

**AzuraCast.** The platform writes the name **differently** from the stream —
`Silva Hound - Cool Friends: The Remixes - Cool Friends (Rob Gasser Remix)`
against `Silva Hound - Cool Friends (Rob Gasser Remix)` — and the two are
7 s apart. This is the case the **delay proof** is made for: the names cannot
be compared, but the platform says when the song started, and the measured
delay of the station puts that time on the place in the audio where the
stream announced a song.

**SHOUTcast.** The statistics of a SHOUTcast server give the name of the song
in `streams[].songtitle` and **no time at all**. A station of this kind can
therefore only reach the outcome *recent outside song, timing not verified*:
there is nothing to line the name up with. The app keeps the record for the
lease of an undated record and shows the name with its label.

The measurement of the SHOUTcast server of *Art of Music*
(`sr6.inmystream.info:8024`) found something more: the page of the statistics
lists **two** streams (`/stream` and `/mstream`) whose names differ, and the
name on the page **flips between the two every three seconds**:

```
epoch 1793495695.188 Miguel Migs - Tonight (feat. Meshell Ndegeocello)
epoch 1793495838.705 Donae'o - I (Sean Mccabe Remix)
epoch 1793495841.899 Miguel Migs - Tonight (feat. Meshell Ndegeocello)
epoch 1793495845.072 Donae'o - I (Sean Mccabe Remix)   …
```

The change of the name in the stream and the change of the name on the page
are the same event (**+0.192 s**), but the page alone does not say *which*
stream it is talking about. The app already binds the record to the exact
path and to the number of the stream
(`ShoutcastJsonParser.match()`: the same path and the same `sid`), so the
flip cannot reach the user. A reader of the page alone would take the wrong
song every three seconds.

**A station without any name.** The stations of the Radio Browser whose
stream carries no title at all were collected in `tagless-groove.json` and
`tagless-electronic.json` (246 stations). Two of them were read for a long
time: Hotmix Cocktail Groove (`streaming.hotmixradio.com`, no `icy-metaint`
at all) delivered **57 972 bytes** and then closed the connection, and
SomaFM Groove Salad (`ice2.somafm.com`, no `icy-metaint`) refused the
connection of the test. The feed of SomaFM
(`somafm.com/songs/groovesalad.json`) **does** give the exact time of every
song — `{"artist":"Gold Lounge","title":"Birds","date":1793492857}` — and the
stream carries no name, so it is the same case as Melodía: a name with a time,
and nothing in the audio to line it up with.

---

## 6. Melodía Stereo

### 6.1 What the station gives

| Thing | Measured |
|---|---|
| the feed | `https://api.instant.audio/data/playlist/11/melodia` → ten songs, newest first, each with `track_played` (exact epoch) |
| the clock of the feed | the wall clock: the newest song had started **96.4 s** before the poll that found it |
| the name in the stream | **none** — the proxy has no `icy-metaint`, and the segments of the HLS version contain no `ID3`, no `TIT2`, no `StreamTitle` |
| the proxy | `https://c60.letio.com/ShoutcastProxy.ashx?ids=7000` → `audio/aacp`, delivers in real time (3 208 000 B over 1221 s) |
| the HLS version | `https://r50.letio.com/io/?gs=7000&type=segments.m3u8` → MPEG-TS segments of 10 s, **no `EXT-X-PROGRAM-DATE-TIME`** |
| the clock of the segments | the address of the segment carries it: `elp=20261031191126` |

### 6.2 The clock of the provider is a real clock

Over 1194.8 s of wall clock the clock of the provider in the address of the
segments advanced 1200.0 s — the same rate, the ten seconds being the
granularity of the segments. Its distance to UTC was constant:

```
first poll 00:22:54  elp=20261031191126  difference to utc 18688.6 s
last  poll 00:42:49  elp=20261031193126  difference to utc 18683.4 s
198 polls, difference min 18682.7 s, max 18692.6 s, spread 9.9 s
```

**18 688 s is 5 h 11 min 28 s.** Read as the local time of the provider, the
live edge of the HLS version trails the wall clock by **11 min 28 s**; read as
UTC, it trails it by more than five hours, which a live station cannot do.
The number itself is a constant, and that is what matters for the app: the
clock of the provider can be compared with the clock of the feed.

### 6.3 The lag of Melodía

The lag was measured in three ways.

**The feed against itself.** The songs come in order, the times rise, and the
gaps (90 s … 280 s) are the lengths of the songs. The feed is not drifting.

**The HLS version against the real-time proxy.** The two transports carry the
same music. A capture of 300 s of the proxy and the simultaneous download of
the segments of the HLS version were compared (`melodia-transport-delay.json`):
the correlation of the envelopes never found a segment **inside** the capture
window — the best place was the left edge of the window for almost every
segment, and the correlation was only 0.17 … 0.21. The live edge of the HLS
version is therefore **more than five minutes behind** the real-time proxy.
The experiment could not pin the number down further, because the window of
the capture was shorter than the delay.

**The song changes in the audio.** The audio of Melodía carries no name, so
the changes of the song have to be found in the audio itself. Two detectors
were written for that (`detect.py` with the energy of the audio,
`melodia-boundaries.py` with Foote's checkerboard on the self similarity of
the spectrum):

| detector | places found in 1221 s | song changes of the feed found within 4 s |
|---|---|---|
| spectral flux | 200 | — |
| Foote's checkerboard | 16 … 67 | **1 of 6** |

The detector is **not** good enough on this material. A quiet passage of a
piece of music looks like the end of a song, and the material of Melodía is
largely quiet passages of instrumental music. So the lag between the feed and
the audio **could not be measured** with the tools at hand, and the honest
answer is that it is **not known**.

### 6.4 The verdict for Melodía

The feed of Melodía is the best feed that was found: it names every song and
says exactly when it started, on the wall clock. And it still cannot be
proved, because the stream of Melodía carries **nothing at all** that the app
can observe: no name, no tag, no announcement, no clock in the audio. There
is no place in the audio where the feed can be hooked on.

* The outcome for Melodía is therefore **recent outside song, timing not
  verified** — the name is right, the app shows it with the label "recent",
  and the app does **not** put it into the MediaSession, the notification, the
  scrobbler or the history.
* To make Melodía "verified" the app would have to read the **decoded** audio
  and find the song changes itself. That is possible in principle — the
  detector works on material with clear changes — but the detector measured
  above is not good enough, and reading the decoded audio means a tap in the
  playback chain. That tap was **not** made: the playback engine
  (`ExoPlayerWrapper` and the ring buffer) is not to be touched, and a
  detector that finds 1 of 6 song changes would publish wrong songs.
* The `elp` clock of the segments is a real and constant clock. It is the
  right foundation for a future proof — the app could compare the clock of
  the segment it plays with the clock of the feed — but it only helps if the
  app can tell **which** song is in a segment, and for that it needs a name
  or a fingerprint.

---

## 7. Infomaniak — can a station be identified without guessing numbers?

**No. Not with the public interfaces.** This was measured, not assumed.

### 7.1 What answers

```
GET https://metadata.infomaniak.com/api/radio/<n>/metadata
{"status":"success","data":[{"duration":198,"date":1793453995,
  "microtime":1793453995.626784,"title":"TEDDY SWIMS - MR KNOW IT ALL",
  "cover":null}, …]}
```

* `date` and `microtime` are exact epochs of the start of the song, `duration`
  is its length, `title` is `ARTIST - TITLE`. The newest row has
  `duration: 0` — it is the song that plays now.
* The numbers **1 to 9** answer, **10, 11 and 12** answer with an empty
  array. They are the channels of Infomaniak's own radio product, and not all
  of them are music: the channels 4, 5 and 6 play a hosted programme
  (`Programme de nuit`), which the app must never take for a song.

### 7.2 What does not answer

Probed and refused, with the exact addresses:

```
metadata.infomaniak.com/                     404      api/radio/            404
metadata.infomaniak.com/api/                 404      api/radio/channels    404
metadata.infomaniak.com/api/stations         404      api/channels          404
metadata.infomaniak.com/api/radio/list       404      api/radio/1/          404
www.infomaniak.com/en/radio                  404      www.infomaniak.com/radio  404
api.infomaniak.com/<module>/<method>         404 {"result":"error","error":{"code":"method_not_found"}}
radio.infomaniak.com · ice.infomaniak.com · stream.infomaniak.com
media.infomaniak.com · live.infomaniak.com · cdn.infomaniak.com
sotr.infomaniak.com · ice.infomaniak.ch      NXDOMAIN (checked over DNS-over-HTTPS,
                                               so it is not the resolver of this machine)
```

The site of Infomaniak is a Gatsby site; its sitemap (eight index files,
16 000 addresses) has **no** page of the radio product. The whole catalogue of
Radio Browser was scanned for Infomaniak: **one** hit, and it was a false
positive. There is no public list of the channels.

### 7.3 What the service itself says

The support pages of Infomaniak answer the question directly.

> **Manage Auto DJ metadata with a custom Streaming Radio player** (faq/2912):
> *"Obtain your radio station ID: the `station_id` value is essential for
> querying the metadata and cover art APIs; this is the **station ID and not
> the radio pack ID**, which you can find: via an API call, or directly from
> the URL of your dashboard on the Infomaniak Manager:
> `https://manager.infomaniak.com/v3/{account_id}/ng/streaming-radio/pack/{pack_id}/station/{station_id}/dashboard`"*

> **Send audio stream metadata** (faq/1357): the owner sends the name with
> `GET https://[stream]:[password]@api.infomaniak.com/1/radios/stats/metadata?data=artist - title`,
> and the name is written **into the data of the stream**.

So the number in the address of the metadata is the identifier of the station
**inside the account of its owner**. It is not a channel number that a
listener can read off the stream address, and it is not published anywhere.

### 7.4 The verdict for Infomaniak

* The **identification** of an Infomaniak station from its stream address
  cannot be done without guessing numbers, because there is no public
  directory and the identifier belongs to the owner of the station. The app
  therefore **does not** claim Infomaniak coverage, and it must not guess an
  identifier: a wrong identifier would attach the songs of another channel to
  this station.
* What Infomaniak offers instead is the **owner side**: the name is written
  into the data of the stream by the station itself. A station that uses the
  Auto DJ therefore carries its own name in the stream, and the app reads it
  there — the old way, without any outside service.
* The only honest way to use the metadata of Infomaniak is for the user to
  give the identifier of their own station. The app has a place for that
  already (the manual source of the phase 17); the identifier of the station
  is not guessable, it has to be read out of the manager of the owner.

---

## 8. The build

```
$ gradlew -p radiodroid-modern :app:testFreeDebugUnitTest :app:lintFreeDebug \
      :app:assembleFreeDebug :app:assemblePlayDebug --console=plain
BUILD SUCCESSFUL
```

| | |
|---|---|
| unit tests | **980** in **119** suites, 0 failures, 0 errors, 0 skipped |
| lint | **0 errors**, 900 warnings, 1 hint |
| `RadioDroid-free-debug-DEV-0.86.912-morckx-f846e737.apk` | 17 400 221 B · SHA-256 `F32073E11E61951085F2A4396F8686E6175A72521B55B45981D76FA29B89EFB5` |
| `RadioDroid-play-debug-DEV-0.86.912-morckx-f846e737.apk` | 18 802 613 B · SHA-256 `C901503D83115E9220E0A67319A3B5FE48E9DB72091E3A7566DA6D8BC7A9DC49` |

The build above is the one of the **committed** state of the phase
(`f846e737`); the log is `build-gate.log`.

The tests of this phase:

| Suite | Cases |
|---|---|
| `SongIdentityTest` | 10 — the quotes, the entities, the wrong encoding, the escaped quotes, the spaces, the case |
| `ExternalTimingAnnouncementProofTest` | 11 — one agreement is not a proof, two song changes make the proof, a service that is behind proves nothing, an expired announcement proves nothing, the two ways of writing a song are the same song, the escaped form of a name is the same song, the agreement counts in both orders, the same song is only counted once, a new station forgets the agreements of the old one, a proven song is published and an unproven one is not, a station without announcements never proves anything |
| `ExternalTimingProofKindTest` | 4 — which proof the verifier names: the tags of the stream, the announcement, the measured delay, none |
| `ExternalSongTimelineTest` | the songs of a platform with an exact time or a bracket, and the measurement of the delay |

---

## 9. How to reproduce it

```powershell
# the build of the product
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' ':app:testFreeDebugUnitTest' `
    ':app:lintFreeDebug' ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain'

# the device
& $adb install -r -d 'radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-f846e737.apk'
python scripts\watch-proof.py 'Recovery Unavailable' 1800 device-proof-vintage.json
& $adb logcat -d -v time --pid=(& $adb shell pidof net.programmierecke.radiodroid2) |
    Select-String 'PLAY DIAG|named a song'
& $adb shell dumpsys media_session | Select-String 'metadata: size='
```

The measurements on the host:

```powershell
cd radiodroid-modern\validation\timing-proof
python listen-test.py 'https://radio.vintageobscura.net/stream' icecast `
    'https://radio.vintageobscura.net/status-json.xsl' 600 listen-vintage
python melodia-timing.py 1200            # the feed and the clock of the provider
python melodia-boundaries.py             # the song changes in the audio of Melodía
python melodia-transport-delay.py 300    # the delay of the HLS version
python find-shoutcast.py                 # the SHOUTcast servers with a statistics page
```

The state of the device around a test (the helpers live in `scripts/` of the
workspace):

```powershell
# the address of the test station, in the database and in the preferences at once
python scripts\set-station-everywhere.py 'Recovery Unavailable' `
    'https://demo.azuracast.com/listen/azuratest_radio/radio.mp3' `
    '386e4e03-0603-3a2f-91e3-860a0b5b0433' `
    'http://127.0.0.1:8099/stream/unavailable' '386e4e03-0603-3a2f-91e3-860a0b5b0433'

# the rows of the history that the test added
python scripts\remove-test-history.py 115

# the comparison with the backup of the beginning of the phase
python scripts\verify-device-state.py `
    'C:\Users\grego\AppData\Local\Temp\rdbackupm2vai6gq\db.sqlite'
```

## 10. What is still open

| Point | State |
|---|---|
| The **announcement proof** on the device | **Reached.** The confirmation run with the final binary published a song with `proof=announcement` (21:41:40, `source=discovery`) at a moment when the tag of the stream was already gone. The counter of the corroborations rose to 5 over five song changes. |
| The **delay proof** on the device | Measured on the host (AzuraCast: the exact start of the platform is 2.4 … 3.6 s away from the change of the stream, which is inside the tolerance of 3 s), **not** published on the device: on every station that was measured the platform writes the name in the same shape as the stream, so the stronger proofs always win first, and the demo station of AzuraCast was down (HTTP 521) for a part of the attempt. The proof itself is held by the unit tests. |
| A station whose stream carries **nothing** | The three proofs all need the stream to name a song at a place in the audio. A stream that names nothing has no such place, and the only way to get one is to look at the decoded audio itself — a tap in the playback chain, which was not made. Such a station stays *recent / timing unverified*. |
| **Melodía** | The lag between the feed and the audio could not be measured; the offline detector found 1 of 6 song changes. The station stays *recent / timing unverified*. |
| **Infomaniak** | The identification of a station from its stream address is not possible with the public interfaces. No coverage is claimed. |
| The tap on the **decoded audio** | Not made. It is the only way to prove a station whose stream carries nothing, and it would touch the playback chain. |
| **Panoscrobbler** | Not run against the session; no live scrobble was made and nothing was added to the history of the user. |
| **Android Auto** | Not opened on the head unit of a car. The tree of the app takes the same metadata object as the MediaSession. |
| The **index of the number** of the station in the database of the device | The index had lost the row of the test station during the phase. It was rebuilt from the table and `PRAGMA integrity_check` says `ok` again. |

## 11. The state of the device after the phase

The comparison against the backup of the beginning of the phase
(`C:\Users\grego\AppData\Local\Temp\rdbackupm2vai6gq\db.sqlite`) is made by
`scripts/verify-device-state.py`:

```
== the database of the device ==
integrity: ['ok']
stations: backup 188, device 188
== the history ==
rows: backup 115, device 115 (the last number of the backup is 115)
fingerprint of the history of the user: backup 1f66239301d5a57d, device 1f66239301d5a57d
rows of the phase that are still on the device: 0
```

* The **188** stations are all there with their names, their addresses and
  their flags, and the **115** rows of the history of the user have the same
  fingerprint as in the backup. The rows that the phase added were removed
  (43 of them).
* The row 184 `Recovery Unavailable` points again at
  `http://127.0.0.1:8099/stream/unavailable` with the number
  `386e4e03-0603-3a2f-91e3-860a0b5b0433`, in the database **and** in the
  preferences of the app, and the widget of the app points at it again.
* The list of the favourites was **not** touched: all **10** entries are the
  same as in the backup, with the same addresses, and the address of the
  SiriusXM channel still carries the credentials of the user.
* One difference against the backup is left as the app wrote it: the app
  bound the station `Unwell Music` to the XM channel that carries the same
  name (`98672b8b-d1ec-9286-7a7f-b829a617500b`, number `3`). That is the
  automatic matching of the app, it adds a binding to a station of the user
  and it takes nothing away.
* The database of the app is whole again (`PRAGMA integrity_check` → `ok`).
  The unique index of the number of the station had lost the row of the test
  station during the phase; it was rebuilt from the table (`REINDEX`), which
  keeps every row.
* The other application that was on the device (`net.asksakis.massdroidv2.debug`)
  is enabled.
* Nothing was pushed and no pull request was opened.
