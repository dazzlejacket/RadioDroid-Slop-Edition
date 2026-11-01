# Generalized metadata discovery

2026-10-31. The product changes are in `radiodroid-modern/` only. The frozen
upstream baseline in the outer repository is untouched.

This phase turns the metadata search of the app from a table of a few
stations into a search that runs for every station, and it measures what the
search finds for eighteen real stations.

---

## 1. The Ibero 90.9 case

### 1.1 The three sources and where their data comes from

| Source | Where the data comes from | Authorized? | Structured? |
|---|---|---|---|
| `https://ibero909.fm/playlist/` | the site of the station itself. The page asks `https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist`, which answers `{"success":true,"data":[{"cancion":…,"artista":…,"fecha":…}, …]}` with the time at which every song started | yes — it is the station's own interface, no key, no account, answers without a cookie | yes — JSON, newest first, with exact start times |
| `https://myradioenvivo.mx/ibero-90-9/listas` | a service outside of the station. The page carries the list of the songs in the standard of the web (`itemprop="track"`, `itemprop="startDate"`, `itemprop="byArtist"`, `itemprop="name"`) and marks the song that plays now with the class `live-link` | the service publishes the list for everybody; the station does not name it | yes in the markup of the web, but not an interface |
| `http://noasrv.caster.fm:10182/status-json.xsl` | the platform that carries the stream. The status names three mounts: `/autodj`, `/live` and `/stream` | yes — it is the platform of the stream | yes — JSON |

### 1.2 The identity of the stream

The site of the station names the stream that it plays:

```
https://ibero909.fm/radio-player/  ->  <source src="https://noasrv.caster.fm:10182/live">
```

The directory of the stations ties the same address to the station:

```
IBERO 90.9 (CDMX) - 90.9 FM - XHUIA-FM - Universidad Iberoamericana
  url      = http://noasrv.caster.fm:10182/live
  homepage = https://ibero909.fm/
```

So the chain is: the directory says *this stream belongs to this station*, and
the site of the station says *this is the stream I play*. The app now makes
that chain explicit: a document of the site that names the stream of the
station is the proof `STREAM_ECHO`, a document of the site that only names
the station is the proof `STATION_SELF`.

### 1.3 What the AutoDJ mount is, and why it must not be used

`noasrv.caster.fm:10182` carries three mounts. The measurements of
`ibero-parallel.json` (nine minutes, 73 readings of the station's own feed,
27 of the third party, 107 of the platform) show:

| Mount | Listeners | Title in the platform | In the list of the station? |
|---|---|---|---|
| `/live` | 101 | none | — |
| `/autodj` | 0–1 | `St. Vincent - New York` | never |
| `/stream` | 0 | none | — |

The third party and the AutoDJ mount name the **same** song at the **same**
second (the row of the third party said `2026-10-31T21:15:04-06:00` and the
platform said `31/Oct/2026:23:14:44 -0400` — the same moment), and neither
of them ever names a song that the station publishes: over 27 readings of
the third party, **0** of them matched a song of the station's own list.

**The third party follows the AutoDJ mount, not the live mount.** A third
party that follows another channel of the same station is the reason why the
rule of the task — never take the metadata of the `/autodj` mount for
`/live` — is not a rule about one mount but a rule about the proof.

### 1.4 Is the list of the station the list of the live mount?

This is **not proven** by this phase. What is measured:

* the mount `/live` sends **no name at all**: 8 705 585 bytes were captured
  in nine minutes and the only name in them is the empty name that Icecast
  sends at the start (`StreamTitle=''`), and there is no ID3 tag in the
  stream;
* the list of the station was **frozen** during the whole measurement: the
  newest song stayed `SAYA GRAY - CATS CRADLE!` with the time
  `11/01/2026 02:58:56`, and the age of that song grew from 1067 s to
  1602 s while the measurement ran;
* the two mounts do not carry the same audio: the envelopes of the two
  captures agree with a coefficient of 0.35 over 300 s, where the mount
  compared with itself gives 1.00.

So the list of the station names songs of the station, the AutoDJ mount
names another program of the station, and the live mount carries no name.
Which program the live mount plays could not be settled with the audio of
nine minutes, because the list of the station did not move during that
time. The app therefore treats the list of the station as a **plausible**
source and never as a proven one.

### 1.5 The times of the Ibero feed, and why the reader has to be careful

The feed writes its times in more than one way, and it changes between them
from one day to the next:

```
11/01/2026 02:58:56      <- the first of November, in the time of Greenwich
10/31/2026 22:55:55      <- the last of October, in the time of the server
```

The two readings are a day apart and the zone is not written down. A reader
that has to know the way in advance is wrong every day of the week.

The app therefore reads a time in every way that makes sense — the day
before the month or the month before the day, in every zone of the world —
and keeps the reading that lies closest to the moment of the observation.
For a **list** of songs the zone of the newest song is kept for the whole
list, so that the distances between the songs stay right even when the
source changes the way it writes its dates. `SourceTimeResolver` does this
and is checked by `SourceTimeResolverTest`.

The measurement of the matrix showed what the rule must not do. The list of
Ibero 90.9 is written in the time of Greenwich, and the reading of
`11/01/2026 04:05:05` in a zone one hour behind Greenwich lies 634 seconds
in the future of the moment of the observation, which is **closer** to the
observation than the reading in the time of Greenwich, which lies 2 886
seconds in the past. The song got an age of **minus ten minutes**.

A song cannot have started after the moment in which it was seen, so the
reader now keeps a reading that lies far in the future only when no reading
lies in the past. The age of a song is therefore never negative, and the
list of Ibero 90.9 is read in the time of Greenwich, which is the only
reading that makes the whole list go from the newest song to the oldest one.


### 1.6 The certificate of the site of Ibero is broken, and the site was closed to the app

The first attempt to read the site of Ibero from the app failed with

```
javax.net.ssl.SSLHandshakeException: (certificate_unknown) PKIX path building failed
```

The server sends **two** certificates:

```
CN=ibero909.fm                        issued by CN=RapidSSL TLS RSA CA G1
CN=DigiCert Global Root G2             the root, which signs itself
```

The certificate of the office that signed the certificate of the site — the
intermediate `RapidSSL TLS RSA CA G1` — is **not** sent. A browser knows that
certificate, because the office is known in the store of the browser, and the
browser builds the way anyway. The store of the JVM of this machine has 118
roots, among them `DigiCert Global Root G2`, but not that office, so the way
cannot be built and the site is closed. `http://` answers 301 to `https://`,
so there is no way around it.

The certificate of the site names the place where the missing certificate can
be fetched:

```
caIssuers: http://cacerts.rapidssl.com/RapidSSLTLSRSACAG1.crt
```

That is the way a browser builds the path, and the app now does the same, in
one place and only for the lookup of the name of a song:

* `http/ChainRecovery` reads the place out of the certificate and builds the
  way with the fetched certificate. The way still has to end in a certificate
  of the store of the platform, so nothing is trusted that the platform does
  not know, and the check of the revocation is not made, like a browser does
  not make it for a missing intermediate.
* `http/RecoveringTrustManager` asks the trust of the platform first, and only
  when it fails it asks for the missing certificate.
* `http/AiaCertificateSource` reads the place with the same guards as the
  rest of the lookup: only an address of the internet, only a small document,
  only a short time.
* `http/MetadataHttpClient` is the client of the lookup and the only one that
  uses this trust. **The client of the stream, the client of the scrobbler and
  the client of the service of the channels keep the trust of the platform
  alone.**

The proof is in `ChainRecoveryTest`, which uses the real certificate of the
site of Ibero and the real certificate of the office (both in
`app/src/test/resources/tls/`): the way of the certificate of the site alone
cannot be built, the way with the missing certificate can.

The measurement of the site after the repair:

```
TRACE   requested https://ibero909.fm/
TRACE   requested https://ibero909.fm/playlist/
TRACE   requested https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist
TRACE note=station-site winner=https://ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist
TRACE home document=bytes=126468 type=text/html; charset=UTF-8 songPlaces=3
```

The site of the station is read, and the list that the station itself
publishes is found without a single station written into the code.

**What is not proven:** that the trust of Android knows the office. The store
of Android holds roots and not this office, so the repair is what makes the
site readable on a phone as well — but this was **not** verified on a device,
because no device was available.

---

## 2. The search that the app now makes

`MetadataSourceResolver` looks for the place that names the songs, in this
order:

| # | Tier | What is read | Proof |
|---|---|---|---|
| 1 | `EMBEDDED` | the tags of the stream itself | the stream itself |
| 2 | remembered | the place that was proven for this stream before | the earlier proof |
| 3 | registered | the few sources that the app ships with | the address of the source |
| 4 | `PLATFORM` | the platform of the stream: Icecast, SHOUTcast, AzuraCast | `PLATFORM_MOUNT` — the platform names the exact mount |
| 5 | `STATION_API` / `STATION_PAGE` | the site of the station, from the directory entry | `STREAM_ECHO` or `STATION_SELF` |
| 6 | `THIRD_PARTY` | a service outside of the station | `THIRD_PARTY_NAME` — a hint, never more |
| 7 | `MANUAL` | the address that the user gave | `MANUAL` |

The search is bounded and does not scrape:

* only the site of the station itself is read, at most ten documents;
* a place of another host is only read when it names a file of data
  (`/api/…`, `admin-ajax`, `.json`, `.xml`);
* a link whose relation says that it has nothing to do with the songs
  (`alternate`, `EditURI`, `pingback`, `stylesheet`, …) is never followed;
* the places that name a list of songs come first, so that the noise of a
  website does not use up the budget.

The place that was proven is kept on the device
(`SourceBindingStore`, a file of preferences, not a table of the database,
because a place that names the songs may be gone tomorrow), so that the site
of the station is not walked again for every song.

### The client of the search

The search reads places that the app did not write, and it has its own client
(`http/MetadataHttpClient`):

* no address of a private network is asked (the rule is in
  `http/NetworkGuard`, and `DiscoverySecurity` uses the same rule);
* no cookie of the app is sent, no credential of the app is sent, and no
  proxy of the app is used;
* no address that was not asked for is followed;
* a document is small (256 KiB) and the answer comes quickly;
* the chain of the certificate of the server may be closed where the server
  does not send it whole (section 1.6).

**The client of the stream, the client of the scrobbler and the client of the
service of the channels are not touched.** They keep the trust of the platform
alone.

### The parsing of a list of songs

`GenericSongParser` reads a list of songs without knowing the station. It
knows the names of the fields in several languages (`title`, `song`, `canción`,
`titel`, `titre`, `canção`, …; `artist`, `artista`, `intérprete`, `artiste`, …;
`date`, `time`, `fecha`, `played_at`, `inicio`, …), and it reads a page of
the web in the standard of the web (`itemprop="track"` rows with
`startDate`, `byArtist` and `name`). A row without an artist and without a
moment is not a song, and the status of a platform is never read as a list of
songs.

A station may keep its list of the last songs in a **table** instead. The
reader of tables was added for SomaFM, whose channel page names
`https://somafm.com/groovesalad/songhistory.html`:

```
Played At | Artist | Song | Album
21:16:55 (Now) | Thomas Lemmer & Tauon | Love Me Now (Instrumental) | Hope
21:00:12 | 9 In Common | Poetry Is Dead | ...
```

The head of the table says what the columns hold, and a row is a song only
when the cell of the moment looks like a moment, or when the table has a head
and the row has an artist and a song. The reader was made strict on purpose:
the list of the channels of SomaFM (`https://somafm.com/playlist/`) is a
table of two columns with long texts, and it was read as a list of songs
before — the name of a channel became the name of a song, and the word
"know" in a text made a song look like the one that plays now.

---

## 3. The three classes of the timing

The app already had the three classes and keeps them:

| Class | `TrackFreshness` | What it means | Where it is shown |
|---|---|---|---|
| verified, in step with the audio | `VERIFIED` | the name of the source was matched against the tags of the stream, or the delay of the station was measured | the MediaSession, the notification, Android Auto, the scrobble |
| plausible, the timing is not proved | `RECENT` | a source named a song with the time it started, but the audio did not confirm it | the screen of the player, with the label "recent; audio timing unverified" |
| nothing that may be trusted | `UNKNOWN` / `STALE` | no source, or a source that is too old | the name of the station |

The gate that keeps the promise of no false scrobbles is unchanged:
`NormalizedTrackMetadata.mayPublishSongTags()` allows a track of the
discovery only when it is `VERIFIED`, and `shouldRecordEvent()` — and with it
the scrobbler — needs that same permission. A source that is only plausible
therefore reaches the screen of the player and **not** the MediaSession, not
the notification, not Android Auto and not the scrobbler.

A song that a source says will start in the future is not a song that plays:
`MetadataFreshness` calls a stamp that lies more than thirty seconds ahead
`STALE`, and a stale song is shown as "last published" and never as the song
that plays now.

### A source outside of the station is only a hint

A service outside of the station may follow another channel of the same
station — `myradioenvivo.mx` follows the AutoDJ mount of Ibero, not the live
mount. Such a source may therefore never say that a song plays now. The rule
is in one place, `DiscoveryTrack.mayBeShownAsNowPlaying()`:

| The source | May it say that a song plays now? |
|---|---|
| the site of the station (`STATION_SELF`, `STREAM_ECHO`) | yes |
| the platform of the stream (`PLATFORM_MOUNT`) | yes |
| the source that the user gave (`MANUAL`) | yes |
| a service outside of the station (`THIRD_PARTY_NAME`, `THIRD_PARTY_CORROBORATED`) | **no** |

What happens with the hint:

* it does not become the song of the player;
* it does not reach the notification (the notification shows the same song as
  the media session, and the media session only shows a song that may be
  published);
* it does not reach the media session, Android Auto or the scrobbler;
* it **is** shown in the app, in the line below the name of the station:
  "Possible: … • from a third party; it may be another channel of the
  station" for a source outside of the station, and "Last published: … •
  the source is older than the song that plays now" for a list of a station
  that is behind — so that the name that was found is not thrown away.

The rule is checked by `DiscoveryTrackTest` and by the test of the resolver
("a third party source only ever hints").

### The search keeps a place that is behind

A place whose song is not the song that plays now (the list of Ibero 90.9
is 20–30 minutes behind, the page of SomaFM was two hours old) is **not**
thrown away: the walk of the site goes on to look for a place that is
current, and the place that was found is kept as a fallback, so that the
association with the station is remembered and the site of the station is not
walked again for every song. The note of the answer says which of the two
happened (`station-site` or `station-site-outdated`).

---

## 4. The problem of the stream without a name

A stream that carries no name can only be put in step with a list of songs
when the places where its song changes can be found in the audio. The phase
measured what the app can do about that without touching the path of the
playback:

* **the raw bytes do not help.** The stream of Ibero is a constant bit rate
  MP3 of 112 kbit/s, and every frame has the same size (418 bytes). The
  amount of movement in the bytes was measured over the whole capture and
  found no place where the level drops (0 gaps out of 27 000 frames). A
  quiet passage of a constant bit rate MP3 is written with the same number of
  bytes as a loud one.
* **the decoded audio does help, but it needs a decoder.** The envelopes of
  the decoded capture show the song changes clearly (59 changes in the
  capture of the live mount), and the song changes of the AutoDJ mount lie
  on them. Putting the list of the station on those changes needs a
  measurement over a longer time, because the list of the station did not
  move during the nine minutes of the measurement.

The app does not decode the audio of the player, because that would change
the path of the playback. The alignment of a stream without a name is
therefore **not resolved** and is documented in section 6.

---

## 5. The matrix of the stations

The measurement reads every stream for twelve seconds and writes down every
name that the stream sends, and then it runs the search of the app against the
real internet and writes down the place that names the songs, the proof of
the identity of that place, the age of the song that the place names and
every address that was asked.

The matrix has **18 stations**. Five streams could not be read at all — the
server reset the connection (`SocketException: Connection reset`) — and of the
**13 streams that were read, 11 carry no usable song tag at all**: only Radio
Paradise and Radio Caprice Retrowave name the song themselves. The report is
in `coverage.txt` and `coverage-requests.txt` in this folder.

| Station | Tags in the stream | Place that names the songs | Tier / proof | Age of the song | MediaSession | Scrobble | What happened |
|---|---|---|---|---|---|---|---|
| Ibero 90.9 (`/live`) | none | `ibero909.fm/wp-admin/admin-ajax.php?action=get_radio_playlist` | station / station-self | 11 s ahead | no | no | the list of the station itself is found and proven, without a line of code for the station. The list had just published, so it is **fresh**, but it is only *plausible* and therefore never reaches the MediaSession |
| Ibero 90.9.1 (`/stream`) | none | `myradioenvivo.mx/ibero-90-9/listas` | third party / third-party-name | 2 s | no | no | the service follows the `/autodj` mount; it is only a **hint** and never claims now-playing |
| Melodía Stereo | none (HLS) | `api.instant.audio/data/playlist/11/melodia` | platform / platform-mount | 2.4 min | no | no | the source that the app ships with; the streams carry no tag and the delay is not measured |
| Melodía Stereo 93.5 | none | none | — | — | no | no | the site of the station publishes no list of songs |
| KEXP | none | none | — | — | no | no | the entry of the registry names other addresses of the stream; the site of the station is a program that the walk did not reach |
| Radio Paradise | **yes** | none needed | — | — | the tag of the stream | the tag of the stream | the stream names the song itself |
| SomaFM Groove Salad | none | `somafm.com/groovesalad/songhistory.html` | station / station-self | 2 h | no | no | the list of the station is found and read (a table), but the page that the cache of the network serves is two hours old, so it is **outdated** |
| Radio Swiss Jazz | none | none | — | — | no | no | the platform of the stream names its own mounts, not the one of the user; the site publishes no list |
| Radio Nova | none | none | — | — | no | no | the platform of Infomaniak refuses the request (401); the site publishes no list |
| Jazz Radio | none | none | — | — | no | no | the platform of Infomaniak refuses the request (404); the history of the site names no song in a readable form |
| FIP | none | none | — | — | no | no | the platform of the stream refuses the request (403) |
| Antenne Bayern | none | none | — | — | no | no | the platform of SHOUTcast names no song; the site publishes no list |
| Flux FM | none | none | — | — | no | no | the platform of SHOUTcast names no song |
| Radio Caprice Retrowave | **yes** | none needed | — | — | the tag of the stream | the tag of the stream | the stream names the song itself |
| Viqui Radio | none | `viquiradio.cat/api/nowplaying/viquiradio` | platform / platform-mount | 1.2 min | no | no | the platform of the stream names the song and the mount |
| NTS Radio 1 | none | none | — | — | no | no | the relay names a program and its episodes, not the song that plays |
| KCRW | none | none | — | — | no | no | the site publishes a play log that the walk did not reach in its budget |
| Triple J | none | none | — | — | no | no | the site is a guide of the program, not a list of songs |

Five of the eighteen stations reached a place that names songs without a line
of code written for them: Ibero 90.9 (the list of the station itself),
Ibero 90.9.1 (a service outside of the station, as a hint only), Melodía
Stereo (the source the app ships with), SomaFM Groove Salad (a list of the
station in a table) and Viqui Radio (the platform of the stream).

### The run before this one, and why it found nothing for Melodía

The run before the final one asked the same address of the list of Melodía
Stereo and got an answer, but the app published nothing. The reason is worth
naming: the newest song of that list was **older than the six minutes** that
the app accepts (`MetadataFreshness.MAX_AGE_MS`), so the list was stale and
the app said nothing. The service puts the list behind a cache
(`Cache-Control: max-age=120, s-maxage=120, stale-while-revalidate=604800,
stale-if-error=604800`), and the list of the publisher itself stands still
for minutes at a time. The script `melodia-feed.py` in this folder measures
it, and the run that follows found the same source with a song that was
2.4 minutes old.

This is the rule working, not a failure of the search: a list that is behind
is shown as "last published", and a list that is behind by more than the
window of freshness is not shown at all.

The columns "MediaSession" and "Scrobble" follow from the rule of the app and
not from a measurement on a device: a track of the discovery reaches the
media session, the notification, Android Auto and the scrobbler **only** when
it is `VERIFIED`, and a track is only `VERIFIED` when the audio of the player
confirms it. None of the 18 stations was verified on a device, because no
device was available.

What the matrix shows:

* the **search itself works** — for Ibero 90.9 the app finds the list of the
  station without a single station written into the code, and it finds it
  only after the chain of the certificate of the site was closed (section
  1.6);
* the **proof of the identity** is explicit in every row: the mount of the
  platform, the site of the station, a service outside of the station or the
  source of the user;
* the **timing** is the weak point, and the app says so: the places that name
  a song name one that is between a second and two hours old (the list of
  the station of Ibero 90.9 had just published, the platform of Viqui Radio
  was 1.2 minutes old, the table of SomaFM two hours old). None of them is
  ever published as the song that plays now in the system, because the audio
  of the player confirmed none of them;
* **eleven** streams that carry no tag at all had their place looked for
  without a line of code written for them (Ibero 90.9, Ibero 90.9.1,
  Melodía Stereo, Melodía Stereo 93.5, SomaFM Groove Salad, Radio Swiss Jazz,
  FIP, Antenne Bayern, Flux FM, NTS Radio 1 and Viqui Radio), and five more
  could not even be read (KEXP, Radio Nova, Jazz Radio, KCRW, Triple J);
* **five of the eighteen** reached a place that names songs: Ibero 90.9 (the
  list of the station itself), Ibero 90.9.1 (a service outside of the
  station), Melodía Stereo (the source the app ships with), SomaFM Groove
  Salad (the list of the station in a table) and Viqui Radio (the platform of
  the stream).

---

## 6. What is open

* **The alignment of a completely tagless stream is not solved.** The list of
  a station is shown as plausible, never as verified, and it never reaches
  the MediaSession and never causes a scrobble. The alignment would need the
  decoded audio of the player, and the path of the playback was not touched.
* **The list of Ibero 90.9 is published in bursts.** The station writes a
  song every few minutes, but it also leaves a hole of about an hour in the
  list, and it stands still for minutes at a time. The measurement of
  `ibero-now.py` found the newest song 20–30 min behind, while the final
  matrix run caught the list right after a publication, with a song of 11
  seconds. The age of the newest song of the list therefore depends on the
  moment in which the list is read, and the app cannot tell a list that is
  behind from a list that is up to date. It shows what it found as
  *plausible* — never as verified — so it never reaches the MediaSession and
  never causes a scrobble.
* **The list of Melodía Stereo is served by a cache, and it stands still.**
  The newest song of the list was older than the six minutes that the app
  accepts during one of the two runs, and the app published nothing, which
  is the rule and not a failure of the search. The same address gave a song
  of 2.4 minutes in the other run.
* **The list of SomaFM is served by a cache.** The page of the history that
  the network of the machine served was two hours old, and the word "Now" in
  it was a lie of the cache. The age of the song is the truth, and the app
  uses the age.
* **A service outside of the station may follow another channel of the same
  station**, as `myradioenvivo.mx` does for Ibero. Such a source is now only
  a hint and never claims to be the song that plays now. A second,
  independent source that names the same song at the same time is still to
  be built to make such a source usable as more than a hint.
* **The platform of a stream has to name the exact mount.** The platform of
  Radio France answers 403, the platform of Infomaniak answers 404 and 401
  for the stations of the matrix, and the number of a station in the
  interface of Infomaniak is the number **inside the account of the owner**.
  No coverage of Infomaniak is claimed.
* **The chain of the certificate of a site is repaired in the client of the
  search.** The store of the JVM of this machine has the root and not the
  office, and the repair was made and measured here. Whether the store of
  Android knows the office was **not** verified, because no device was
  available.
* **The verification on a device or an emulator is still open.** Nothing in
  this phase was installed on a phone.

---

## 7. The commands

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

# the tests of the unit
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' ':app:testFreeDebugUnitTest' '--console=plain' '--offline'

# the lint
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' ':app:lintFreeDebug' '--console=plain' '--offline'

# the two packages of the debug
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain' '--offline'

# the matrix of the stations against the real internet
$env:RADIODROID_NETWORK_TESTS = 'true'
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' ':app:testFreeDebugUnitTest' `
    '--tests' '*StationCoverageNetworkTest*' '--console=plain' '--offline'

# the measurement of Ibero
cd radiodroid-modern\validation\generalized-discovery
python ibero-parallel.py 540
python analyze-parallel.py
python mount-program.py
python ibero-now.py 3
python tls-chain.py ibero909.fm
python somafm-pages.py

# the freshness of the list of Melodia Stereo
python melodia-feed.py 16 20
```

The verification of the phase (section 8) ran the same commands in the copy
of the tree that holds this phase on top of the committed state:

```powershell
& 'radiodroid-modern\build\verify\gradlew.bat' -p 'radiodroid-modern\build\verify' `
    ':app:testFreeDebugUnitTest' '--console=plain' '--offline'
& 'radiodroid-modern\build\verify\gradlew.bat' -p 'radiodroid-modern\build\verify' `
    ':app:lintFreeDebug' ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain' '--offline'
$env:RADIODROID_NETWORK_TESTS = 'true'
& 'radiodroid-modern\build\verify\gradlew.bat' -p 'radiodroid-modern\build\verify' `
    ':app:testFreeDebugUnitTest' '--tests' '*StationCoverageNetworkTest*' '--console=plain' '--offline'
```

The measurements of Ibero are in `ibero-parallel.json`,
`ibero-analysis.json` and `mount-program.json`. The scripts that made them
are in this folder, so that every number can be made again. The captures of
the sound (three files of 8–14 MB) were made again for every measurement and
are not kept in the repository; the script `ibero-parallel.py` makes them.

---

## 8. The verification of the phase

| What | Result |
|---|---|
| the tests of the unit | **1023 tests, 0 failures, 3 skipped** (the three skipped are the tests that need the internet) |
| the lint of the `free` flavour | **0 errors**, 879 warnings, 1 hint |
| the debug package of the `free` flavour | `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-eae20b68.apk` (19 755 769 bytes, sha256 `9EE774D6C7983B5BC975DEE1BA99718E8B78663EBC0EB46A686F9F0AA4EE79C4`) |
| the debug package of the `play` flavour | `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.912-morckx-eae20b68.apk` (21 520 218 bytes, sha256 `C6917A9D677091632427B46B46D058C8F7B3C73D6380D41A7A00680F23B3907C`) |
| the matrix of the stations | 18 stations, 13 streams read, 11 of them without a usable tag, 5 with a place that names songs |
| the device | **not verified** — there is no device and no emulator in this workspace |

The verification ran in a **copy of the tree that holds this phase on top of
the committed state** (`radiodroid-modern/build/verify`, a folder that git
ignores), because another session was working in the same repository at the
same time and its work in progress did not compile. The copy is the
committed state of the fork plus the files of this phase and nothing else,
so the numbers above are the numbers of this phase and not of the work of
the other session.

The tests that were added or changed in this phase:

| Test | What it holds |
|---|---|
| `ChainRecoveryTest` | the way of a certificate that a server does not send whole, with the real certificate of the site of Ibero and the real certificate of the office |
| `DiscoveryTrackTest` | a source outside of the station only ever hints; a track that is too old or that was found too long ago is not shown as the song that plays now |
| `GenericSongParserTest` | the list of a station in a table, the list of the channels of a station (which is not a list of songs), a time of the day with a note behind it |
| `SourceTimeResolverTest` | a time that is only a time of the day, a note behind the time, **a reading that lies in the future loses against a reading in the past**, a time of which every reading lies in the future is still read |
| `MetadataSourceResolverTest` | the walk of the site of a station, the list that is behind is kept as a fallback, a source outside of the station only ever hints, the mount of the AutoDJ is never used for the live mount |
