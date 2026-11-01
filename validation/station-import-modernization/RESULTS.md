# Phase 21 — Smart station adding and modern importing

*Evidence of the phase, 2026-11-01. The report of the phase is
[`STATION_IMPORT_MODERNIZATION.md`](../../STATION_IMPORT_MODERNIZATION.md).*

---

## 1. What the phase claims

1. A station can be added with one action: the address of the stream or the
   address of the page of the station, with an optional name.
2. The page of a station leads to its stream through the stages of Freqcast,
   with a bound on every stage, and the app asks the user when more than one
   stream is found.
3. The format of a playlist is found by the content, and PLS, OPML and JSON
   are read properly.
4. The words of the radio browser fill the gaps of a playlist, and the
   stations that are in the list twice are not written twice.
5. The preview of the import can be looked through by a text and by a
   category, can be picked in parts, shows the progress, can be stopped and
   says why a station could not be imported.
6. A reimport does not throw away the favourite mark, the folder, the order,
   the history or the words that the playlist does not bring.
7. A favourite of the radio browser is not marked as "DELETED" any more.
8. A station of another app can be shared with the app.
9. **The app does not ask a host of the network of the user on its own.** The
   address the user typed is always asked, but an address that the app found
   by itself is only asked when it is a place of the internet or the same door
   (host and port) that the user opened. A chain of redirects is at most five
   hops long and may not leave the network of the user.
10. **The app holds one station and not two.** A station that the user adds by
    hand and a station of a playlist that plays the same stream are one
    station: the one that is already in the app is made a favourite.
11. The address of a station of the radio browser is not written twice into
    the question, and an address that carries the name of an account or a
    token is not given to the radio browser at all.

## 2. The build

```
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' `
    ':app:testFreeDebugUnitTest' ':app:lintFreeDebug' `
    ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain'
```

Result: **BUILD SUCCESSFUL**.

The packages that came out of it. The name of a package carries the commit it
was built from, so it shows the commit of the phase (`55b2fe60`):

| Package | File | Size | SHA-256 |
|---|---|---|---|
| free (debug) | `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.912-morckx-55b2fe60.apk` | 17 510 383 B | `542B7B2B11BFD3E838CB7F82CADC75E4B316FBF638AD62085C221D07994B8C40` |
| play (debug) | `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.912-morckx-55b2fe60.apk` | 18 913 209 B | `5219F38F78DE91333FB7276BDB3AFC21BFB438415761A20309DDABCFD64D3DDA` |

The build above is the one of the **committed** state of the phase. The
package of the `free` flavour was installed on the phone and the walk of the
screens was run again on it: the steps *direct*, *homepage*, *m3u* and
*one* ended with **0 steps failed**.

## 3. The tests

`:app:testFreeDebugUnitTest` — **1233 tests in 145 classes, 0 failures,
0 errors, 3 skipped**.

The tests of this phase (the numbers are the ones of the run):

| Class | Tests | The rule |
|---|---|---|
| `station/add/StreamTypeTest` | 7 | the gate of the kind of the content |
| `station/add/StationUrlNormalizerTest` | 9 | the address without a scheme, the words of the name |
| `station/add/StationUrlResolverTest` | 23 | the order of the stages, the ambiguity, the rules of the directory, the hosts that are not asked |
| `station/add/PanelMountExtractorTest` | 9 | the streams of an AzuraCast, an Icecast and a SHOUTcast panel |
| `station/add/SharedUrlTest` | 9 | the address out of the text that was shared |
| `station/add/PrivateAddressTest` | 8 | the hosts of the network of the user that the app must not ask |
| `station/add/ManualStationWriterTest` | 7 | the station that the user adds by hand |
| `importing/PlaylistFormatDetectorTest` | 20 | the format out of the content |
| `importing/PlaylistParserTest` | 6 | the mark at the beginning of a file, the empty playlist |
| `importing/PlsImportParserTest` | 16 | the reading of the PLS format |
| `importing/OpmlImportParserTest` | 17 | the reading of the OPML format |
| `importing/JsonStationParserTest` | 19 | the reading of the JSON format, the fields that hold nothing |
| `importing/RadioBrowserEnricherTest` | 14 | the filling of the gaps, the duplicates, the budget of the questions |
| `importing/ImportDecisionTest` | 11 | what is a change, what is not |
| `importing/ImportStationFilterTest` | 11 | the filter of the preview by a text |
| `importing/ImportCategoryFilterTest` | 8 | the filter of the preview by a category |
| `importing/ImportSelectionTest` | 1 | the picking of the stations |
| `importing/ImportProgressTest` | 5 | the progress and the stopping of an import |
| `importing/ImportFailureReasonTest` | 6 | the reason of a failure, without the secrets |
| `importing/ImportSummaryFailuresTest` | 9 | the list of the failures |
| `database/station/StationRepositoryWordsTest` | 3 | the word of the database that a playlist may not wipe out |
| `RadioDroidAppTest` | 2 | the name that the app tells the servers of the internet |

The tests of the older phases (the migration of the database, the merge of
the favourites, the discovery of the metadata, the repair of the Xtream
stations, …) were not changed and still hold.

## 4. The lint

`:app:lintFreeDebug` — **0 errors** (914 warnings, the usual ones of the
code that came from upstream).

The one error that the lint found during the phase was in the reading of the
documents of the web: `InputStream.readNBytes` exists only since Android 13,
and the app runs on Android 6 and newer. The reading is now done by a loop
of its own (`AndroidResolverEnvironment.readAtMost`).

## 5. The bug of the "DELETED" mark, measured against the live service

The question to the radio browser was sent with a body that the radio
browser does not read. Measured on 2026-11-01 with 25 real identifiers:

```
# POST with a JSON body - what the app did before this phase
curl.exe -s -X POST -H 'Content-Type: application/json; charset=utf-8' `
    -d '{"uuids":"<uuid>"}' "https://de1.api.radio-browser.info/json/stations/byuuid"
-> []

# POST with a form body - what the app does now
curl.exe -s -X POST -H 'Content-Type: application/x-www-form-urlencoded' `
    --data-urlencode "uuids=<uuid>" "https://de1.api.radio-browser.info/json/stations/byuuid"
-> 25 rows

# GET with the identifiers in the address
curl.exe -s "https://de1.api.radio-browser.info/json/stations/byuuid?uuids=<uuid>"
-> 25 rows
```

The same body was used for the search, where it was just as broken:

```
# a search for BBC with a limit of 3, with a JSON body
-> 1000 unfiltered rows

# the same search with a form body
-> 3 rows
```

The name search of the radio browser needs every word of the name, so the
words of the name of the user are made out of the address without the end of
the domain and without the words that every page has:

| Question | Result |
|---|---|
| `name=zzzqqqxyz bbc` | 0 |
| `name=classic fm` | 3 |
| `name=bbc 1 co uk` | 0 |

That is why `StationUrlNormalizer.nameKeywordsOf` drops `co.uk` and the
words `www`, `stream`, `listen`, `live`, `player`, `icecast`, `shoutcast`,
`azuracast`, and why it keeps the words that name the station, such as
`radio`.

## 5.1 The name that the app tells the servers of the internet

A station of SomaFM could not be reached from the device at all: the server
closed the connection of every question of the app. The cause is the name in
the `User-Agent`, measured from the measurement machine on 2026-11-01:

```
curl.exe -s -o NUL -w "%{http_code}" -I -A "RadioDroid2/0.86.912" \
    "https://ice1.somafm.com/groovesalad-128-mp3"
-> 000        the connection was closed

curl.exe -s -o NUL -w "%{http_code}" -I -A "RadioDroid/0.86.912" \
    "https://ice1.somafm.com/groovesalad-128-mp3"
-> 200        audio/mpeg
```

The same server, with the names of the clients it knows:

| Name | Answer |
|---|---|
| `RadioDroid/0.86.912` | 200 |
| `RadioDroid` | 200 |
| `FooRadio2/1.0` | 200 |
| `okhttp/4.12.0` | 200 |
| `ExoPlayerLib/1.6.1` | 200 |
| `Mozilla/5.0` | 200 |
| no name at all | 200 |
| `RadioDroid2/0.86.912` | 000 (closed) |
| `RadioDroid2` | 000 (closed) |
| `MyRadioPlayer/1.0` | 000 (closed) |
| `NetRadio/1.0` | 000 (closed) |

The list of the server is a list of **names**, not of behaviours. The app
sends the name it has now: `RadioDroid` (the name in the resources of the
app, in its README and in the name of its package). The name of the
**package** stays `net.programmierecke.radiodroid2`, so that the
installations of the users are updated in place.

The player was never affected by the list: it speaks with the client of the
media framework (`ExoPlayerLib/1.6.1`, which the server answers) and not
with the client of the app.

The rule is covered by `RadioDroidAppTest`.

## 5.2 The question of the search by name, measured against the live service

The review of the phase found that the name was written into the body of the
question **twice**: the app wrote it with `URLEncoder` and the body of the
question wrote it again. A space became a `+` and then a `%2B`, and the radio
browser looked for a name with plus signs in it. Measured on 2026-11-01:

```
# the name written twice - what the app did before the fix
curl.exe -s -X POST -H 'Content-Type: application/x-www-form-urlencoded' `
    --data "name=classic%2Bfm" --data "limit=3" `
    "https://de1.api.radio-browser.info/json/stations/search"
-> 0 rows

# the name written once - what the app does now
curl.exe -s -X POST -H 'Content-Type: application/x-www-form-urlencoded' `
    --data-urlencode "name=classic fm" --data "limit=3" `
    "https://de1.api.radio-browser.info/json/stations/search"
-> 3 rows
```

The name of the station was therefore never found for a name of more than one
word, and the stage of the directory of the resolver and the enrichment of an
import had nothing to work with. The name now goes into the body as it is
written, and the body writes it in the form of the web.

## 5.3 The other defects that the review of the phase found

The review of the phase read the whole change again and looked for the
mistakes that a test would not catch. These were found and fixed:

| The defect | The fix |
|---|---|
| The name of a station was written into the question of the radio browser twice | The name goes into the body as it is written (`Utils.getStationsByName`) |
| A file that begins with the mark of the byte order was read as a file of an unknown format, and its first station was lost | The mark is taken off in the one place that reads a playlist (`PlaylistParser.withoutByteOrderMark`) |
| A field of a JSON list that holds nothing became the word "null" in the name of the station | The fields that hold nothing are left out (`JsonStationParser.firstOf`) |
| A line of an M3U that is not an address became a station of the import | Such a line is left out, like in the other three readers (`M3uImportParser`) |
| A station of the directory was offered to the user without being asked whether it plays | Every address that the app offers is asked first (`StationUrlResolver.fromDirectory`) |
| The address of a station went to the radio browser even when it named a host of the network of the user or carried the name of an account or a token | Such an address is not given to the radio browser (`RadioBrowserLookup.mayBeSent`) |
| A station that the user added by hand and a station of a playlist that plays the same stream were two stations in the app | The station of the app is looked for by its stream as well (`StationRepository.insertManual`) |
| The country of the radio browser never reached a station that was already in the app | The country is a part of the decision (`ImportDecision`) |
| The code of the country and the state of a station were wiped out by every import | They are kept when the playlist brings none (`StationRepository.updateImported`) |
| The budget of the questions to the radio browser counted the stations and not the questions, so it could be twice too big | The budget counts the questions (`RadioBrowserEnricher`) |
| The import of the user had to wait for the questions to the radio browser | The questions have a thread of their own (`FragmentImport.enrichExecutor`) |
| The address of the server of an account went into the log of the app | The log holds the kind of the source, not the address (`FragmentImport.destinationForLog`) |
| The number of the bytes that are read of a stream was written in one place and used in another | The constant is the truth (`StreamProber.PROBE_BYTES`) |
| The chain of the redirects of a stream was not bounded by the app, and a redirect could go to a host of the network of the user | The chain is followed by the app, is at most five hops long and stays in the allowed hosts (`StreamProber`) |

## 6. The checks on the device

The device is a **moto g power 5G (Android 15)**, serial `ZD222N4S4K`. The
app was installed over the app that was already on the device
(`adb install -r`), so that the data of the user stayed untouched. The number
of the stations of the device went from 188 at the beginning of the phase to
2279 at the end of it, and every station of the user was still there.

The server of the checks is `scripts/phase2-server.py`; the device reaches it
through `adb reverse tcp:8099 tcp:8099`. The walk through the screens is
`scripts/phase2-check.py`. The walk has **19 steps**, and the last run of the
whole walk ended with **0 steps failed**.

### 6.1 The screen that adds a station

| Step | What the app did | What the server saw |
|---|---|---|
| A stream that is written down | *"Phase 2 Direct was added."*; the row of the database says `favourite = 1`, `imported = 0` | **only a HEAD** — no GET, so no stream was pulled into the device |
| The page of a station | *"Phase 2 Homepage was added."* | the HEAD of the page, then the HEAD of the stream of the page |
| A page with two streams | *"Which stream do you mean? More than one stream was found. Pick the one you want."* — **it did not choose one** | the HEAD of the page, the HEAD of both streams |
| A station of the internet | *"Phase 2 Internet was added."* for `https://ice1.somafm.com/groovesalad-128-mp3` | — (the log of the app: `HEAD https://ice1.somafm.com/groovesalad-128-mp3 -> 200 (audio/mpeg)`) |
| A shared address | the address of another app landed in the field of the new screen: `https://ice1.somafm.com/dronezone-128-mp3` | — |

The station of the internet is the same station in every run of the walk, so
the walk of the second run says *"Phase 2 Internet is already in the app."* —
the right answer, and the walk accepts it.

### 6.2 The import

The app writes one line about every import into its log; that line is the
evidence of the step.

| Playlist | The line of the app |
|---|---|
| M3U | `what=import added=6 cancelled=false existing=0 failed=0 parsed=6 selected=6 skipped=0 updated=0` |
| PLS | `what=import added=4 ... failed=0 parsed=4` |
| OPML | `what=import added=3 ... failed=0 parsed=3` |
| JSON | `what=import added=3 ... failed=0 parsed=3` |
| The same M3U a second time | `what=import added=0 ... existing=6 updated=0` — the stations were left alone |
| An account of 2000 channels | `what=import parsed=2000 selected=2000 failed=0` — read in **48.6 s**, the whole import took **56.6 s**, **no freeze** |

The account of the walk was imported before, so the line of the last run says
`existing=2000` and `added=0`: the channels are the same in every run, and
the app leaves them alone.

The address that holds no playlist gives a message that names the reason
(*"The playlist could not be read from the address. The server returned HTTP
404."*), and the message stays on the screen of the import until a new
playlist is read.

### 6.3 One station and not two

A station of a playlist was added by hand with the screen of the app. The
app must not write a second row for it, and the station of the playlist must
become a favourite of the user without losing its place in the playlist:

```
the station of the playlist is 'Phase 2 Radio 1-t515260' and plays http://127.0.0.1:8099/stream/normal?station=m3u-1&tag=515260
before the hand: 1 rows with this stream
the screen says: Phase 2 Radio 1-t515260 was added.
after the hand: 1 | 1 | 1
the list of the favourites holds 31 stations, 1 of them with this stream
```

The row of the database is still **one** (`1 | 1 | 1` — one row, a favourite,
imported), the name of the station is the name of the playlist, and the list
of the favourites holds the station **once**. The station of the user and the
station of the playlist are one station.

### 6.4 The tree, the search and the restart

* The stations of the account of 2000 channels are in two categories of 1000
  each: `imported-playlists:<source>:category:<category>`. **No imported
  station is without a folder.**
* The search of the app finds an imported station (`Phase 2 Radio 1`).
* After a restart: 2279 stations, 27 favourites, 2264 imported — everything
  was still there, and **0 stations are marked as deleted**.

### 6.5 The mark "DELETED" on a favourite of the radio browser

A station of the radio browser was marked with the tab *Top Click* of the
screen of the stations (*Radio Armisa*, whose identifier is one of the radio
browser — a random one, not one that the app made up). The list of the
favourites was read before and after the refresh of the favourites:

```
the list of the favourites holds 32 stations, 4 of them from the radio browser
  a station of the radio browser: Radio Armisa (deleted=0)
  a station of the radio browser: RTL (deleted=0)
  a station of the radio browser: Classic Vinyl HD (deleted=0)
  a station of the radio browser: BBC World Service (deleted=0)
...
no station is marked as deleted on the screen
the list of the favourites holds 0 stations marked as deleted
```

Before the fix, the question to the radio browser was answered with an empty
list (the body in JSON is not read by the service), and an empty list is not
"these stations are gone" but "the question was not read" — the merge of
`SavedStationRefresh` marks a favourite as deleted when the answer is a list
that does not hold it, and does not mark it when there is no answer at all.
The question now has the right body, and a question that fails gives no
answer instead of an empty one.

The result of the walk is in
[`../../validation/station-import-modernization/device-check.txt`](../../validation/station-import-modernization/device-check.txt)
and the pictures are in
[`../../validation/station-import-modernization/screenshots/`](../../validation/station-import-modernization/screenshots/).

## 7. What was not verified

* **Android Auto** was not checked on a car. The tree of the car reads the
  same folders from the same database, and the numbers of the folders are
  part of the device check, but no head unit was available.
* **The JavaScript in a page** is still not run. A page that names its
  stream only in a script that has to be run is not read. This is the open
  part of the phase, and it is the part that can do harm.
* **The account of a real Xtream server** was not used. The check used a
  server of the checks that speaks the same protocol, with 2000 channels, so
  that the size of the account could be measured. The password of the
  account of the user never left the device.
* The certificates of the store of Android and the scrobbler were not
  touched by this phase.

No push and no pull request. The frozen baseline of the outer repository was
not touched.
