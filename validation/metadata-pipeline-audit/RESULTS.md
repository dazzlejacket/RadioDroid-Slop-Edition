# Results — the audit and the repair of the metadata of the radio streams

**Date:** 2026-10-25
**Workspace:** `radiodroid-modern/`
**`versionCode`:** 106 → **107**
**`versionName`:** `0.86.910-morckx` → `0.86.911-morckx`
**Device of the test:** `moto g power 5G (2024)` (Motorola, `ZD222N4S4K`),
Android 15 (SDK 35), 1080 × 2400 px at 400 dpi, arm64-v8a
**Service of the test:** `xmplaylist.com`, read live on 2026-10-25 / 2026-10-26

---

## 1. What the app does with the name of a song

The app can hear the name of a song in four ways. Every one of them ends up
in the same place, and every one of them is normalised in the same one place.

| Source | Where it comes from | What it carries |
|---|---|---|
| ICY (Shoutcast) | `StreamProxy` → `IcyMetadataParser` → `StreamTitle` | one text with everything in it |
| ID3 (HLS) | `ExoPlayerWrapper` → `Id3MetadataParser` | the name of the song and the name of the artist in two fields |
| xmplaylist | `XmPlaylistNowPlaying` → `XmPlaylistClient` | the name of the song, a field called "artists" and the time the song was started |
| Station name | `PlayerService.emptyMetadata()` | the name of the station, when nothing else is known |

The way through the app:

```
source  →  raw title and raw artist
        →  TrackMetadataNormalizer.normalize()
        →  NormalizedTrackMetadata
        →  StreamLiveInfo.fromNormalized()
        →  PlayerService.currentMetadata / liveInfo
             ├─ MediaSessionFactory → MediaSession → the system, the lockscreen, Android Auto
             ├─ the notification
             ├─ the screens (FragmentPlayerFull, FragmentPlayerSmall)
             ├─ LfmScrobbler → Last.fm
             └─ the history of the tracks (Room)
```

`TrackMetadataNormalizer` is the only place that turns raw text into a name of
a song and a name of an artist. The rule that was used is written down with
the result, so that a wrong name can be explained.

---

## 2. What was wrong

Seven defects were found. Five of them are visible to the user, and two of
them are only visible in the log.

### 2.1 The field of the artist of the xmplaylist service is not always an artist

**This is the important one.** The service copies the field of the artist of
the channel into its own field of the artist. The channel of an artist does
not always put a name of an artist into that field. The live answer of the
service on 2026-10-26 for the channel of the Grateful Dead:

```json
{"timestamp":"2026-10-26T00:55:02.228Z","track":{"id":"...","title":"10.25.89 Miami, FL","artists":["@GratefulDead"]}}
{"timestamp":"2026-10-26T00:51:34.826Z","track":{"id":"...","title":"Stagger Lee","artists":["Grateful Dead"]}}
{"timestamp":"2026-10-26T00:21:33.882Z","track":{"id":"...","title":"Eyes Of The World","artists":["3.31.91 Greensboro, NC"]}}
```

and for the channel of E Street Radio:

```json
{"timestamp":"2026-10-26T02:29:09.055Z","track":{"id":"SMJX-ED4Q","title":"Better Man (Save It For Later)","artists":["5.21.10 New York, NY"]}}
{"track":{"title":"Tenth Avenue Freeze-Out REMASTERED","artists":["From \"Born To Run\""]}}
```

So the field of the artist holds **four** different things:

| What it holds | Example | What it must become |
|---|---|---|
| the concert of the artist | `5.21.10 New York, NY` | the concert goes into the title, the artist is the artist of the station |
| the album of the song | `From "Born To Run"` | the album is the album, the artist is the artist of the station |
| a handle of a network | `@GratefulDead` | the artist is the artist of the station |
| the name of the artist | `Pearl Jam` | the name of the artist |

**Before the change** only the first of the four was understood, and only
when the station was known to be the station of an artist. The other three
fell through to the rule `explicit_artist`, so the app published

* `From "Born To Run"` as the name of the artist,
* `@GratefulDead` as the name of the artist,
* and the name of the album of the station in place of the album of the song.

### 2.2 The concert was never looked for in the title

The concert of the artist is written into the **title** by some channels, for
example `10.25.89 Miami, FL` on the channel of the Grateful Dead. The
normalisation only ever looked into the field of the artist and into the
right hand side of a separated text. A title that begins with a concert was
kept as it was, and the concert was lost.

### 2.3 The album was always the name of the station

The album of a track was the name of the station, because the caller of the
normalisation has nothing else to give. The album that the service names was
thrown away.

### 2.4 The app said that a name of the service is the song that plays now

The service writes down what it was told. The audio of a third party stream is
not always in step with it, and a track that is listed the last is **not**
automatically the audio that plays now. The app showed every name of the
service in the same way as a name that came out of the audio of the stream,
and the label in the screen said the same thing for both.

### 2.5 The same track was told again and again, and the app treated it as a new song

The tags of a stream repeat themselves every few seconds and the app asks the
service every 30 seconds. Every one of those arrivals is the same song. There
was no identity of a track, so the scrobbler and the history could not tell a
new song from the same song again. A song that a channel really plays a
second time could not be told apart from the same song again, either.

### 2.6 The source of the tags of a stream was not known

`MetadataSource.STREAM_ID3` was written down in the enumeration, but nothing
ever used it. The tags of an HLS stream carry the artist in a field of its
own, and the app could not tell that stream apart from a title of an ICY
stream, even though the two need a different treatment.

### 2.7 The log did not say why a name looks the way it looks

The log had a line with the name of the song and the name of the artist, but
not the text that the source sent, not the rule that was used and not the
state of the mapping of the station to the service. A wrong name could not be
explained from the log.

---

## 3. What was changed

### 3.1 The field of the artist is read into its shapes — `ExplicitArtist`

A new class in `station/live/metadata` reads the field of the artist and says
what it holds: `ARTIST`, `CONCERT`, `ALBUM`, `HANDLE` or `EMPTY`. The class
has no Android dependency, so every rule can be checked in a unit test.

* The album is only read when the name of the album is in quotes
  (`From "Born To Run"`). Without the quotes a band whose name begins with
  "from" — "From First to Last" — would lose its name.
* The concert is only read when the text begins with a date that really
  exists, so "Blink 182" stays the name of an artist.

### 3.2 Two new rules in the normalisation

| Rule | What it does |
|---|---|
| `explicit_album` | The field names the album. The artist is the artist of the station, the album is the album that was named. |
| `explicit_handle` | The field is a handle of a network. The artist is the artist of the station. |
| `concert_title` | The title of the track is the concert of the artist. The concert is found, the artist is the artist of the station. |
| `station_artist` | The station belongs to an artist and the text did not name one. The artist of the station is the artist of the song. |
| `concert_date_prefix` | The title begins with the concert of the artist, for example `1992-12-16 Not Fade Away`. The concert is found and the name of the song is what stands behind it. |

The concert is only looked for in the title when the station is known to be
the station of an artist. A station of a genre is left alone, because the app
must not guess what a text means.

### 3.3 The album is taken from the text

`NormalizedTrackMetadata` has a new field `resolvedAlbum`. When the
normalisation finds an album, that album wins over the album that the caller
brought in, because the caller only knows the name of the station.

### 3.4 The freshness of a name — `TrackFreshness`

A new enumeration says how sure the app is:

| Value | Meaning |
|---|---|
| `VERIFIED` | The audio of the stream reported the name itself. It is the song that plays now. |
| `RECENT` | An outside service named the song recently. It is very likely the song that plays, but the app did not hear it in the audio. |
| `STALE` | The information is old. The name is the last known song and not the song that plays now. |
| `UNKNOWN` | Nothing is known. |

A track of the service is `RECENT` while it was started less than 6 minutes
ago and `STALE` after that. The screen shows three different labels for the
three cases:

```
Song info · xmplaylist            (the name, nothing more)
Song info · xmplaylist (recent)   (the name is fresh)
Last known song · xmplaylist       (the name is old)
```

### 3.5 The identity of a track — `TrackEventTracker`

A new class tells the app whether the metadata that just arrived is a new
song:

* another title or another artist is always a new song,
* the same title and the same artist are the same song, when the source does
  not say when the song was started (the tags of a stream),
* the same title and the same artist are a **new** song, when the source says
  that the song was started at another time (the service writes the time into
  every entry, so a song that the channel plays a second time is told apart
  from the first time).

The scrobbler, the history and the log now only hear about a new song.

### 3.6 The log says why — `logMetadataDecision`

A new line is written into the log when a new song arrives:

```
I/PLAY: DIAG what=metadata source=xmplaylist rule=concert_info confidence=high
        freshness=recent mapping=id:cdc9bee8-9317-37fa-ec8e-464096670c60,number:22
        raw_title=Better Man (Save It For Later) raw_artist=5.21.10 New York, NY
        title=Better Man (Save It For Later) (5.21.10 New York, NY) artist=Pearl Jam
        album=Pearl Jam Radio event=1792978949055
```

It carries the text that the source sent, the values that the normalisation
found, the rule that was used, how fresh the name is and the state of the
mapping of the station to the service. The name of the station is not part of
it, because the name of the station does not leave the device in the log.

### 3.7 The source of the tags of a stream is known

`MetadataSource.STREAM_ID3` is now used for the tags of an HLS stream, which
carry the artist in a field of its own.

---

## 4. The service of xmplaylist, read live

The endpoints of the app were **not** taken on faith. They were read on
2026-10-26 and answered as follows.

| Request | Answer |
|---|---|
| `GET https://xmplaylist.com/api/station` | **200**, `{"count":165,"next":null,"previous":null,"results":[…]}` |
| `GET https://xmplaylist.com/api/station/pearljamradio` | **200**, `{"count":24,"next":"http://xmplaylist.com/api/station/pearljamradio?last=1792976208940","results":[…]}` |
| `GET https://xmplaylist.com/api/station/nonexistentchannelxyz` | **404** |

The time stamp of an entry is `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'` in UTC, which is
the format that `XmPlaylistClient` reads. The names of the channels and their
identifiers were read from the list of the service and compared with the five
channels in `StationArtistIdentity.Registry`:

| Channel of the app | Identifier of the app | Identifier of the service | Number |
|---|---|---|---|
| E Street Radio | `727fa612-6e53-458e-720d-b662dc974e5d` | the same | 20 |
| Pearl Jam Radio | `cdc9bee8-9317-37fa-ec8e-464096670c60` | the same | 22 |
| Grateful Dead | `067801cb-bb3f-1707-dd21-d77e06bb27c0` | the same | 23 |
| Phish Radio | `0b5b5f60-dfcf-eba9-1dc6-ec3c909f4541` | the same | 29 |
| U2 X-Radio | `a4b7a4f7-af96-3ae6-53df-f78ff9ac9aab` | the same | 32 |

**All five identifiers are right.** No key is needed for the endpoints that
the app uses: the page `https://xmplaylist.com/pricing` writes that "Live
station playlists and recent plays" are part of the free tier. The endpoints
that need a key are a different thing (the "API access" of the artist
airplay), and the app does not use them.

---

## 5. The proof on the device

The app was built (`0.86.911-morckx`), installed on the `moto g power 5G
(2024)` and used.

### 5.1 A normal station: the tags of the stream

```
I/PLAY: DIAG what=metadata album=Classic Vinyl HD artist=Dick Hyman confidence=high
        event=- freshness=verified mapping=unmapped
        raw_title=Just in Time by Dick Hyman - Classic Vinyl on walmradio.com
        rule=station_suffix+by_artist source=stream title=Just in Time
I/PLAY: MEDIASESSION title=Just in Time artist=Dick Hyman album=Classic Vinyl HD
```

The name of the song and the name of the artist are apart, the media session
carries both, and the album is there. The tags of the stream repeated
themselves every few seconds for more than a minute: **there were 2 lines in
the log for 2 songs, not one line for every arrival.**

### 5.2 A channel of the SiriusXM service

Two channels were put into the app with a playlist that names the channel of
the service, and the app found them:

```
I/XmPlaylistClient: GET https://xmplaylist.com/<redacted> -> 200, 165 channels
I/XmPlaylistNowPlaying: 'Grateful Dead' is the channel 'Grateful Dead'
        (id=067801cb-bb3f-1707-dd21-d77e06bb27c0, deeplink=gratefuldead), found by stable_id
I/XmPlaylistClient: GET https://xmplaylist.com/<redacted> -> 200, 24 tracks
```

The address of the service is redacted in the log, as it should be.

### 5.3 A name that is not fresh enough

The newest entry of the channel of the Grateful Dead was **6 hours and 14
minutes** old when the app looked at it. The app did **not** show it as the
song that plays now: the guard against old names did its work and the app
went on with the name that the stream itself reported.

### 5.4 The name that the stream of a channel of an artist reports

The stream of the channel of the Grateful Dead reports

```
Grateful Dead - 1992-12-16 Not Fade Away
```

**Before the change** the app showed `1992-12-16 Not Fade Away` with an **empty
name of the artist** (`MEDIASESSION title=1992-12-16 Not Fade Away
artist=null`). **After the change** the concert is taken out of the text and
the artist of the station is the artist of the song:

```
title=Not Fade Away   artist=Grateful Dead   concert=1992-12-16
```

---

## 6. The tests

| Test class | What it holds |
|---|---|
| `ExplicitArtistTest` | the shapes of the field of the artist |
| `TrackEventTrackerTest` | when a name is a new song and when it is the same song again |
| `SiriusXmTrackShapeTest` | the shapes of the real answers of the service, and the shapes of the real streams of the channels |
| `ConcertInfoTest` | the dates and the places of the concerts |
| `TrackMetadataNormalizerTest` | the rules of the normalisation |

The whole suite of the app is green. See `validation/metadata-pipeline-audit/TEST-RESULTS.md`.

---

## 7. What was left alone on purpose

* **A station of a genre is not changed.** When the station is not known to
  be the station of an artist, a text in the field of the artist is left as it
  is. The app must not guess what a text means. The rule `explicit_artist`
  stays the last rule of the normalisation.
* **The name of the station is never sent to the service.** The app only asks
  the service for a station that it knows to be a channel of the service. The
  log says so when a station is not looked up:
  `no lookup for 'Classic Vinyl HD': it does not look like a channel of the SiriusXM service`.
* **The pagination of the service is not used.** The app only needs the track
  that plays now. The `next` address of the service is read but not followed.
* **No key of the service is used.** The endpoints that the app needs are
  part of the free tier.
