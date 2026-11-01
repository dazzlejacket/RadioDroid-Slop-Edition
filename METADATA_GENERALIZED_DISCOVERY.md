# Generalized metadata discovery

*Phase 20 of the modernization — 2026-11-01*

This report says what the app does now when a station carries no name of the
song in the stream, how the place that names the songs is found, and what the
app promises and what it does not promise. The measurements are in
[`validation/generalized-discovery/RESULTS.md`](validation/generalized-discovery/RESULTS.md).

---

## 1. The problem

Most internet radio stations put the name of the song in the stream itself
(ICY) or in the tags of the file (ID3). Some do not:

* the stream of Ibero 90.9 (`http://noasrv.caster.fm:10182/live`) carries
  **no** name at all — 8 705 585 bytes in nine minutes, and the only name in
  them is the empty one that Icecast sends at the start;
* some stations carry a name that is stale, empty or a slogan;
* some stations publish the list of their songs on their own site and nobody
  links the app to it.

Before this phase the app knew three sources by heart (the registry of the
app) and a few platforms by their shape. Everything else was left blank.

## 2. What the app does now

When the app plays a station, it looks for the place that names the songs, in
this order. The first place that gives a song that is current wins.

| # | The place that is read | What it is | The proof of the identity |
|---|---|---|---|
| 1 | the stream itself | the tags of ICY or ID3 | the stream itself |
| 2 | the place that was proven before | kept on the device, for 30 days | the proof of that time |
| 3 | the places that the app ships with | a few stations with a public interface | the address of the place |
| 4 | the platform of the stream | Icecast, SHOUTcast, AzuraCast, Infomaniak, the shipped interfaces | the platform names **the exact mount** of the stream |
| 5 | the site of the station | found from the homepage that the station already carries | the site names the station, or names the stream |
| 6 | a service outside of the station | a public list of songs | **only the name** — a hint, never more |
| 7 | the place that the user gave | the setting of the app | the user |

**No station is written into the code.** The site of the station is the
homepage that the record of the station already carries, and the walk of the
site is bounded: at most ten documents, only on the site of the station, and
a place of another host is only read when it names a file of data
(`/api/…`, `admin-ajax`, `.json`, `.xml`). A link whose relation says that it
has nothing to do with the songs (`alternate`, `EditURI`, `pingback`,
`stylesheet`, …) is never followed.

The reader of a list of songs knows the names of the fields in several
languages, reads a page of the web in the standard of the web
(`itemprop="track"` with `startDate`, `byArtist` and `name`), and reads a
table of the last songs (the head of the table says what the columns hold).

The place that was proven is kept in a file of the preferences of the app and
not in the database of the stations, because a place that names the songs may
be gone tomorrow and may come back. The user is never overruled: the place
that the user gave is always used first.

## 3. The three classes of the timing

| The app says | What it means | Where it is seen |
|---|---|---|
| **verified** | the name of the source was confirmed against the audio of the player | the MediaSession, the notification, Android Auto, the scrobbler |
| **recent** | a source named a song with the time it started, but the audio did not confirm it | the screen of the player, with the label "recent; audio timing unverified" |
| **unknown / outdated** | no source, or a source that is too old | the name of the station |

**No false scrobble is possible.** The scrobbler needs the same permission
as the MediaSession, and the permission is only given to a song that the
audio of the player confirmed. A song that was only looked up is never
scrobbled and never written into the history.

## 4. A source outside of the station is only a hint

A service outside of the station may follow **another channel** of the same
station. The list of `myradioenvivo.mx` for Ibero 90.9 follows the `/autodj`
mount of the platform, not the `/live` mount that the app plays: the list and
the `metadata_updated` of the platform name the same song at the same second,
and neither of them ever names a song of the station's own list.

Such a source therefore never says that a song plays now. It is shown in the
app as a hint, under the name of the station:

> Possible: Khruangbin - Maria También • from a third party; it may be
> another channel of the station

and it never reaches the notification, the MediaSession, Android Auto or the
scrobbler. The same holds for the mount of the platform: the platform tier
takes a mount only when it names **the exact** mount of the stream, and
never the mount of the AutoDJ.

A list of a station that is **behind** — the list of Ibero 90.9 stands still
for minutes at a time, the page of SomaFM was two hours old — is kept in the
same way, with the text "Last published: … • the source is older than the song
that plays now". The place is also remembered, so that the site of the
station is not walked again for every song.

## 5. The chain of the certificate of a site

The server of Ibero 90.9 sends the certificate of the site and the root, and
not the certificate of the office that signed the certificate of the site. A
browser knows that office and builds the way anyway; a client that does not
know it cannot, and the site was closed to the app.

The client of the search now asks the trust of the platform first, and only
when the trust of the platform cannot build the way, it asks for the missing
certificate at the place that the certificate of the server names (the
extension of the authority information). The way still has to end in a
certificate of the store of the platform, so nothing is trusted that the
platform does not know, and the check of the revocation is not made — as a
browser does not make it for a missing intermediate.

**Only the client of the search** uses this trust. The client of the stream,
the client of the scrobbler and the client of the service of the channels
keep the trust of the platform alone.

## 6. What is measured, and what is not

Eighteen stations were measured against the real internet: eleven streams
that carry no usable tag, two platforms, a list of a station in a table, a
third-party list, and five streams that the server refused to serve. **Five
of the eighteen** reached a place that names songs.

* The list of Ibero 90.9 is found automatically and is proven to belong to
  the station — but the station publishes it **in bursts**, with a hole of
  about an hour in it, so its head is 20–30 minutes behind at one moment and
  11 seconds old at the next. What the app finds is therefore shown as
  *plausible*, never as verified.
* The table of SomaFM is found and read — but the page that the cache of the
  network served was two hours old, and the word "Now" in it was a lie of
  the cache.
* Melodía Stereo and Viqui Radio are found through the platform of the
  stream, and the delay of the station was not measured, so they stay
  "recent / timing unverified". The list of Melodía Stereo stands still for
  minutes at a time, so one run of the matrix found nothing there (the list
  was older than the six minutes that the app accepts) and the next found a
  song of 2.4 minutes.

The time of a source that does not name its zone is read in every way that
makes sense, and the reading that lies closest to the moment of the
observation is the one that is kept — with one exception: a song cannot have
started after the moment in which it was seen, so a reading that lies far in
the future is kept only when no reading lies in the past. Without that rule
the list of Ibero 90.9, which is written in the time of Greenwich, was read
in a zone one hour behind Greenwich and the song got an age of minus ten
minutes.

**Not verified:** nothing was installed on a phone (no device and no emulator
in this workspace), so the behaviour of the MediaSession, of Android Auto and
of the scrobbler is argued from the code and not observed; the store of
certificates of Android was not compared with the store of the JVM of the
measurement machine; the **alignment of a completely tagless stream** with a
list of songs is not solved, because it would need the decoded audio of the
player and the path of the playback was not touched.

## 7. The setting

`Settings → Song metadata sources` has three modes:

* **Automatic** — the ladder of section 2.
* **Manual** — the source ID of the shipped places (`kexp`, `azuratest-radio`,
  `melodia`) or the address of a page or an interface that lists the songs of
  the station. The source must still match exactly; a source cannot be
  assigned to another station.
* **Disabled** — only the tags of the stream and the settings of the other
  services.

The keys of the setting are not changed, so the value of an existing
installation stays what it was.
