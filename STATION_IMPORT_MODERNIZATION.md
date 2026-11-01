# Smart station adding and modern importing

*Phase 2 of the modernization — 2026-11-01*

This report says what the app does now when a user wants to add a radio
station or a list of radio stations, what was broken before, and what the app
promises and what it does not promise. The measurements are in
[`validation/station-import-modernization/RESULTS.md`](validation/station-import-modernization/RESULTS.md).

---

## 1. The two problems

### 1.1 Adding one station was hard

Before this phase the app had exactly one way to get a station into it: the
**Import** screen, which speaks the languages of playlists (M3U, PLS, OPML,
JSON, Xtream Codes). That is the right tool for a list of ten thousand
stations. It is the wrong tool for the common case — a user reads the page
of a station, copies the address of the player, and wants that one station in
the app.

The app also could not read a PLS or an OPML file properly: the format was
guessed from the name of the file, and a playlist that arrived under the
wrong name was read as an M3U and came out empty.

### 1.2 Every favourite of the radio browser was marked as "DELETED"

This is the more serious of the two, because it touched the data of the user.

The app asks the radio browser for the stations of the favourites, so that it
knows which of them still play. The question was sent as a POST with a JSON
body:

```
POST /json/stations/byuuid
Content-Type: application/json
{"uuids":["...","..."]}
```

**The radio browser does not read that body.** It answers with an empty list
and the status 200. Measured against the live service on 2026-11-01 with 25
real identifiers:

```
POST with a JSON body      -> []            (HTTP 200)
POST with a form body      -> 25 rows
GET  ?uuids=...            -> 25 rows
```

An empty list is not "these stations are gone", it is "the question was not
read". But the merge in `SavedStationRefresh` could not tell the two apart: a
station that was not in the answer was marked `DeletedOnServer`, and the
station showed the word **DELETED** in its details — in the favourites and in
the history. Every public favourite of every user was wrong.

The same body was used for the search, where it was just as broken: a search
for `BBC` with `limit=3` answered with a thousand unfiltered rows.

## 2. The fix of the "DELETED" bug

The fault was in the transport, not in the merge. The merge keeps its
contract — *no answer means "not known", not "deleted"* — and that contract
is still covered by `SavedStationRefreshTest`.

`Utils.downloadFeed` now writes its parameters as a **form body**
(`okhttp3.FormBody.Builder`), which is what the radio browser reads. The
same change repairs the `hidebroken`, `order` and `reverse` filters of the
search and of the refresh, which were silently ignored before.

Two more things were needed, because a single question asks for too much:

* `Utils.getStationsByUuid` asks in batches of 100 identifiers and is
  **all-or-nothing**: a batch that fails or that comes back empty for a
  non-empty question makes the whole answer `null` — "unknown" — instead of a
  short list that would mark the missing stations as deleted. A partial
  answer is never used.
* The key of the cache of a question holds a hash of the sorted parameters, so
  that a filtered answer is not served for another filter.

`Utils.getStationsByName` is new and asks the search of the radio browser in
the same way.

### 2.1 The name that the app tells the servers of the internet

While the search for a stream was measured against the internet, a station
of SomaFM could not be reached at all. The server closed the connection of
every question of the app. The cause is the name that the app sends in the
`User-Agent`:

```
curl.exe -s -o NUL -w "%{http_code}" -I -A "RadioDroid2/0.86.912" \
    "https://ice1.somafm.com/groovesalad-128-mp3"
-> 000        (the connection was closed)

curl.exe -s -o NUL -w "%{http_code}" -I -A "RadioDroid/0.86.912" \
    "https://ice1.somafm.com/groovesalad-128-mp3"
-> 200        audio/mpeg
```

Some servers of streams keep a list of the clients they do not serve, and
the name of the older RadioDroid is on that list. The list is a list of
names, not of behaviours: the same server answers "RadioDroid", "FooRadio2"
and "okhttp" without a word, and closes the connection for "RadioDroid2",
"MyRadioPlayer" and "NetRadio" — the names of the clients it knows as
stream rippers.

The app sends the name it has in the header now: **"RadioDroid"**, which is
the name in the resources of the app, in its README and in the name of its
package. The name of the *package* stays `net.programmierecke.radiodroid2`,
so that the installations of the users can be updated in place.

The player was never affected: it speaks with the client of the media
framework and not with the client of the app. Only the questions of the app
- the question for the radio browser and the new question for a stream - were
refused.

## 3. The screen that adds a station

The drawer of the app has a new entry, **Add station**, between *Alarm* and
*Import*. The screen takes an address and an optional name:

| Field | Meaning |
|---|---|
| Address of the stream or of the station | the address of the stream, or the address of the page of the station |
| Name of the station (optional) | the name the user wants to see; the app finds one otherwise |
| ADD THE STATION | starts the search |

The app accepts an address without a scheme (`ice1.somafm.com/groovesalad`
becomes `https://ice1.somafm.com/groovesalad`) and refuses the schemes that
are not stations (`mailto:`, `file:`, `javascript:`, `data:`).

The screen shows the step the app is at: **Checking URL → Finding Station →
Testing Streams → Ready**.

### 3.1 The steps of the search

The search of the stream follows the stages of Freqcast, with a bound on
every stage:

1. **Is the address already a stream?** The address is asked with a HEAD.
   Only when the answer does not tell the kind of the content is a GET made,
   and then only the first 64 bytes are read — the answer of a stream has no
   end, so the reading stops there and the answer is closed. The kind of the
   content is the gate: `audio/*` and the playlists are streams,
   `video/mp2t` is audio, and HTML, a picture, a text and a video are
   certainly not a radio station. The first bytes are looked at as well
   (ICY, Ogg, ID3, MPEG, AAC), so that a stream that lies about its kind is
   still found. A chain of redirects is
   followed by hand and is at most **five** hops long.
2. **Does the radio browser know the station?** The name of the address is
   asked from the radio browser. A station is only used when the **home page
   of the radio browser is the same host** as the address of the user — a
   station of the same name is not the same station.
3. **What does the page of the station say?** The page is read once (at most
   512 KiB) and the addresses of the streams are taken out of it.
4. **What do the scripts and the panels say?** The scripts of the page are
   read, and the known public interfaces of the radio servers are read and
   parsed: **AzuraCast** (`station.mounts[].url`, `listen_url`, `hls_url`),
   **Icecast** (`icestats.source[].listenurl`), **SHOUTcast**
   (`streams[].listenurl`). A panel is *read and parsed*, never played: a
   panel names the streams, it does not serve them.
5. **What do the supported embedded players say?** The frames of the page are
   read. The places that carry a video or an advertisement (YouTube, Vimeo
   and the known ad servers) are never used.
6. **Is every candidate a stream?** Every candidate that was found is asked
   with the probe of the first step. A candidate that does not pass is not
   shown.

**When more than one candidate is left, the user chooses.** The app never
picks one on its own: the branches of one network publish the same page of
their brand, and a guess would easily be a station of another country.

### 3.2 What the app refuses to do

* No headless browser and no JavaScript is run. A page that needs a script
  that the app cannot read gives the answer "no stream found", not a wrong
  station.
* **No host of the network of the user is asked on the app's own.** The
  address the user typed is always asked — a station of the house is a real
  thing that the user wants — but an address that the app found by itself (in
  a page, in a script, in a player, in the directory of the radio browser) is
  only asked when it is a place of the internet, or when it is the **same
  door** — the same host and the same port — that the user opened. A page
  that names a printer of the house therefore does not make the app knock on
  the door of that printer, and a redirect to another door of the house is
  not followed.
* Nothing of the account of the user is written into a log or into a request
  of another server.

### 3.3 What a station that the user adds becomes

The station becomes a **favourite** with an identifier that is made out of
its address (`radiodroid-added:` + the address), with `imported = false`. It
therefore

* never appears under *Imported Playlists* — the tree of the playlists stays
  the tree of the playlists,
* is never marked as deleted, because the radio browser does not know it,
* is found by the search of the app, because the copy of the favourites is
  written into the database as well.

**One station and not two.** The identifier of a station of the user is not
the same as the identifier of a station of a playlist, because the two are
different things: a station of a playlist belongs to a source and to a
category, a station of the user does not. The *station* is nevertheless one:
the app looks for it by its address as well, and a station of a playlist that
plays the same stream is made a favourite instead of being written a second
time. The favourite mark of the user is what the app knows about a station
that the user asked for.

## 4. The import

The tree **Imported Playlists → Source → Category → Station** is unchanged.
The identity of a station, the decision about a station
(`ImportDecision`) and the writing of a station (`StationImporter`) are
unchanged as well: this phase did not add a second way of writing a station.

### 4.1 The format is found by the content

The name of the file is now only a tie-breaker. The content decides:

| Format | How it is recognized |
|---|---|
| PLS | `[playlist]` and `File1=` |
| OPML | `<opml` and `<outline` |
| JSON | `[` or `{` at the beginning |
| M3U | everything else, which is the format that never fails |

A byte order mark and white space in front of the content do not matter. The
parsers are `PlsImportParser`, `OpmlImportParser`, `JsonStationParser` and
`M3uImportParser`, and `PlaylistParser` chooses between them.

The OPML parser takes the name of the group from the outline around the
station and the logo from the picture of the outline. The JSON parser takes
the identifier of the radio browser into its own field, never into the
identifier of the station of the app.

### 4.2 The list of the radio browser fills the gaps

A playlist knows a station often only by its name and by its address. The
radio browser knows the country, the language, the genres, the bitrate, the
codec and the logo as well.

After the playlist is read, the app asks the radio browser about the
stations **in the background**, so that the list is on the screen at once and
the app does not freeze. The words of the radio browser only fill the gaps:
**the playlist wins when it knows something**. The number of questions is
bounded (100 questions at most), so that a playlist of thousands of stations
does not turn into thousands of questions to a free service of other people.
The channels of an Xtream account and the categories of the radio browser
are not asked about at all: they come from the radio browser itself.

The same walk finds the stations that are in the list twice — the same
address, or the same station of the radio browser under two addresses. Those
stations are not picked, so that they are not written twice.

### 4.3 The preview

The preview of the import now has:

* a **field for a text** that looks for a station by its name, its category,
  its address, its country and its language,
* a **list of the categories** of the playlist, so that a whole category can
  be taken at once,
* the buttons **pick all** and **pick none**, which work on the category that
  is chosen,
* the count of the picked stations, both of the category and of the whole
  preview,
* a **bar of the progress** with the number of the stations that are done,
* a button that **stops** the import. The stations that are already written
  stay, the rest is left alone,
* the list of the **stations that could not be imported**, each with the
  reason. The reason never holds the name of the user, a password or an
  address with a name in it.

The playlist that was read the last time can be read again with the button
**Read the last playlist again**. The same source is used again, so that the
stations go into the folder they are already in and are not written twice.

### 4.4 The errors say what is wrong

The messages of the errors name the source that failed:

* *The playlist file could not be read: …*
* *The playlist could not be read from the address: …*
* *The playlist could not be read from the address. The server returned HTTP 404.*
* *The Xtream server did not accept the address or the account.*

### 4.5 A reimport does not throw anything away

A station that is imported a second time keeps:

* its **favourite mark** — an imported station is not a favourite, and a
  favourite of the user stays a favourite,
* its **folder** — the folder of the user is only changed when the folder
  came from the playlist itself,
* its **order** and its **history**,
* the words that the playlist does not have. A playlist that knows nothing
  about the logo, the country, the language, the genres or the codec of a
  station no longer wipes out the words that the radio browser gave.

## 5. The sharing from another app

RadioDroid now answers the share of another app. The share of a text is
understood, and the first address of the text is taken out of it; the app
opens the screen of the new station with the address already written down.
The user only has to press the button.

The address of the web is understood as well, for a menu of a page that
offers the app.

The text of the share is read by `SharedUrl`, which has no Android in it, so
that the rule can be checked in a unit test.

## 6. What is checked by the tests

The rules that can be decided without a device live in plain Java, so that
they can be checked in a unit test:

| Class | The rule |
|---|---|
| `StreamType` | the gate of the kind of the content |
| `StationUrlNormalizer` | the address without a scheme, the words of the name, the name out of the file name |
| `PageStreamExtractor` | the addresses of the streams out of a page, the places that carry a video are never used |
| `PanelMountExtractor` | the streams of an AzuraCast, an Icecast and a SHOUTcast panel |
| `StationUrlResolver` | the order of the stages, the ambiguity, the rules of the directory |
| `PrivateAddress` | the hosts of the network of the user that the app must not ask |
| `ManualStationWriter` | the station that the user adds by hand |
| `PlaylistFormatDetector` | the format out of the content |
| `PlaylistParser` | the one place that knows the formats |
| `PlsImportParser`, `OpmlImportParser`, `JsonStationParser` | the reading of the formats |
| `RadioBrowserEnricher` | the filling of the gaps, the duplicates, the budget of the questions |
| `ImportDecision` | what is a change of a station and what is not |
| `ImportStationFilter`, `ImportCategoryFilter` | the filter of the preview |
| `SharedUrl` | the address out of the text that was shared |

## 7. The result on the device

The device is a **moto g power 5G (Android 15)**. The app was installed over
the app that was already on the device (`adb install -r`), so the data of the
user stayed untouched. The server of the checks and the walk through the
screens are `scripts/phase2-server.py` and `scripts/phase2-check.py` of the
workspace; the walk writes a report and a picture for every step.

| What was checked | What happened |
|---|---|
| A stream that is written down | added in one step; the row of the database says `favourite = 1`, `imported = 0`; the server saw **only a HEAD**, so no stream was pulled into the device |
| The page of a station | the stream of the page was found and added |
| A page with two streams | the app asked: *"Which stream do you mean? More than one stream was found. Pick the one you want."* — it did not choose one |
| A station of the internet | `https://ice1.somafm.com/groovesalad-128-mp3` was found with **one HEAD** (`200 (audio/mpeg)`) and added |
| A shared address | the address of another app landed in the field of the new screen |
| M3U | 6 stations read and written (`added=6 failed=0`), the format was found by the content |
| PLS | 4 stations read and written (`added=4 failed=0`) |
| OPML | 3 stations read and written |
| JSON | 3 stations read and written (`added=3 failed=0`) |
| The same playlist a second time | `added=0 existing=6` — the stations were left alone |
| A station of the playlist that the user adds by hand | **one station and not two**: the row of the database is still one (`1 \| 1 \| 1` — one row, a favourite, imported), the name of the station is the name of the playlist, and the list of the favourites holds the station **once** |
| An address that holds no playlist | a clear message that names the reason (HTTP 404) |
| An Xtream account with 2000 channels | read in 48.6 s, the whole import took 56.6 s, `parsed=2000 selected=2000 failed=0`, **no freeze of the app** |
| The filter of the preview | the list of the preview was narrowed to the one station of the text |
| The search of the app | an imported station was found by the search of the app |
| The tree of the imported stations | the stations are in `imported-playlists:<source>:category:<category>`, the account of 2000 channels in two categories of 1000 each; **no imported station without a folder** |
| After a restart | 2279 stations, 27 favourites, 2264 imported — everything was still there |
| Nothing was lost | 2279 stations, **0 stations marked as deleted** |
| A favourite of the radio browser | the tab *Top Click* was used to mark a station of the radio browser; after the refresh of the favourites **no station was marked as deleted** and the list of the favourites holds **0** stations with the mark |

The full report with the log lines of the app is in
[`../validation/station-import-modernization/device-check.txt`](../validation/station-import-modernization/device-check.txt),
the pictures are in
[`../validation/station-import-modernization/screenshots/`](../validation/station-import-modernization/screenshots/).

## 8. What is not in this phase

* **No JavaScript in a headless browser.** A page that only names its stream
  in a script that has to be run is not read yet. This is the big one that is
  still open; it is also the one that can do harm, because a browser can
  carry out what a page says.
* **No host of the network of the user on the app's own.** The address the
  user typed is always asked — a station of the house is a real thing — but an
  address that the app found by itself is only asked when it is a place of the
  internet or the same door that the user opened.
* **No change of the engine of the player.** The stream of the station that
  the user adds goes into the player as every other stream.
* **No renaming of a station by the user.** The app has no such screen today.
  What is kept is what the app knows: the favourite mark, the folder, the
  order, the history and the words that the playlist does not bring.
