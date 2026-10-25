# Root cause analysis — Import, navigation and SiriusXM metadata

Branch: `feature/import-navigation-metadata`
Base: `fix/applog-startup-recursion` (the commit with the fix of the
`AppLog` recursion, which is kept and not touched by this work).

The evidence of the report is the log of the device
(`C:\Users\grego\Downloads\radiodroid-log.txt`, taken on 24 October 2026 with
the build of the previous session) and the screenshots of the same session
(`Screenshot_20261024-234014.png`, `Screenshot_20261024-234214.png`).

---

## 1. The drawer and the Import screen

### What was seen

* `Screenshot_20261024-234014.png` (23:40) — the **Import** screen. The
  toolbar shows the hamburger (☰) at the top left.
* `Screenshot_20261024-234214.png` (23:42) — the **Stations** screen. The
  toolbar shows **no** hamburger, only the title "Stations" and the search,
  the hourglass and the cast icons on the right.

### Root cause

`FragmentSettings.refreshToolbar()` called

```java
activity.getSupportActionBar().setDisplayHomeAsUpEnabled(false);
```

`setDisplayHomeAsUpEnabled(false)` clears `DISPLAY_HOME_AS_UP`, and
`ToolbarWidgetWrapper.setDisplayOptions()` then runs
`mToolbar.setNavigationIcon(null)` — the navigation slot of the toolbar is
emptied. The icon of the drawer is only *stored* by `mDrawerToggle.syncState()`;
it is put back only while `DISPLAY_HOME_AS_UP` is set. `setDisplayHomeAsUpEnabled(true)`
was called exactly once, in `ActivityMain.onCreate()`. No fragment ever
re-asserted it, so after the user opened the settings top level the hamburger
was gone for the rest of the life of the activity — on Stations, Import,
Favorites, History and everywhere else.

Two further problems made it worse:

* `FragmentSettings` also replaced the click listener of the navigation slot
  with a "go back" handler, so where the icon survived it could not open the
  drawer.
* **Import is reachable from the drawer only.** The bottom navigation holds
  Stations, Favorites, History, Alarm and Settings; the drawer additionally
  holds Import, Near me, Folders and Search. Once the hamburger was gone,
  those four destinations were unreachable.

### The fix

* `ActivityMain` keeps one method that puts the drawer button back
  (`setDisplayHomeAsUpEnabled(true)`, `syncState()`, and the click listener
  that opens the drawer). It is called after every navigation and in
  `onResume()`.
* `FragmentSettings` no longer removes the drawer button. Going back is done
  with the back handling of the activity, not by taking the drawer button away.
* The drawer entry that belongs to the current screen is marked again, so that
  Import, Near me, Folders and Search are highlighted when they are open.

No second Import button was added and the button stays in the existing
`AppBarLayout`, so it neither covers the mini player nor the bottom
navigation.

---

## 2. "0 stations were imported"

### What was seen

`Screenshot_20261024-234014.png` — the Import screen lists 177 stations, all
of them are picked ("177 of 177 stations are picked"), and after the import
the message **"0 stations were imported"** appears. The SiriusXM stations are
in the favorites and they play.

### Root cause

`FragmentImport.importSelected()` counted the wrong thing:

```java
int added = 0;
for (DataRadioStation existing : favouriteManager.getList()) {   // only the
    if (existing.StationUuid != null                              // favorites
            && existing.StationUuid.equals(dataStation.StationUuid)) {
        known = true; break;
    }
}
if (!known) { favouriteManager.add(dataStation); added++; }
```

* `added` counts the stations that were **appended to the list of the
  favorites in the preferences**. It is not the number of stations that were
  imported.
* Every selected station was written to the database with `entity.favourite = true`,
  and the return value of `repository.upsertAll(entities)` — the number of
  stations that were really written — was thrown away.
* The duplicate check only looked at the favorites in the preferences, never
  at the database.

So a second import of the same playlist reported "0", although 177 stations
were processed, and the stations were in the favorites all the time. The
message could not tell "0 newly added" from "0 processed".

Three more defects were in the same path:

* `StationDao.insertAll` is `@Insert(onConflict = REPLACE)` on
  `UNIQUE(stationUuid)`, so a repeated import **deleted and recreated** the row
  and silently lost the folder, the order, the time it was added, the time it
  was played last and the number of clicks.
* Every imported station was marked as a favorite without the user asking for
  it.
* The group of the station was dropped in `toDataStation()`.

### The fix

* A new `importing/ImportSummary.java` holds the counts that are reported
  separately: `parsed`, `selected`, `added`, `updated`, `existing`,
  `skipped`, `failed`. They are counted from what the database did, not from
  a comparison of lists.
* The message shows the numbers that matter, so that "0 newly added, 177
  already there" can be told apart from "0 processed".
* The import writes into the database with an **update**, so the folder, the
  order and the play history of a station that is already there survive.
* Imported stations are **not** marked as favorites. The favorites of the user
  are never changed by an import.
* The imported stations are grouped in an **Imported Playlists** area, with
  one folder per source. The folder is found by a stable id of the source, so
  a second import of the same playlist uses the same folder.
* One station that fails does not stop the import; it is counted as failed.

---

## 3. The track of the SiriusXM channels

### What was seen

The switch "Show the track of the SiriusXM channels" is on in the Import
screen. The log of the device contains many requests to
`de1.api.radio-browser.info` but **not one** request to the xmplaylist
service. No track is shown for the SiriusXM channels.

### What was checked

The service was asked directly (read only, on 25 October 2026):

* `GET https://xmplaylist.com/api/station` answers with 167 channels. Every
  channel has a **stable identifier** (`id`, a UUID), the **number of the
  channel** (`number`, for example "22" for Pearl Jam Radio), a `deeplink`
  (`pearljamradio`), the `name` and the description.
* `GET https://xmplaylist.com/api/station/{deeplink}` answers with the tracks
  of the channel. Each track has a `timestamp`, a `track.title` and
  `track.artists[]`. The answer carries the channel again, with its `id`.

So the service works and the endpoints in the code are the right ones.

### Root cause

* `XmPlaylistClient.toChannel()` read only `name`, `number`, `deeplink`,
  `genres`, `imageUrl` and the description — **the stable `id` was thrown
  away**. The app could therefore only find a channel by the name that it
  shows, which breaks as soon as the playlist and the service spell the name
  differently.
* `XmPlaylistClient.get()` logged only the failures. The log of the user
  could not show whether the lookup ran at all, so "never ran" and "answered
  200" looked the same.
* `XmPlaylistNowPlaying` wrote the channel that it found from a background
  thread without a sign that it belongs to the station that is playing. A
  slow answer of the station before could therefore overwrite the track of the
  station that the user switched to.
* The poll interval was a fixed 30 seconds, with no backoff and no memory for
  a channel that the service does not know. A service that was down was asked
  every 30 seconds.

### The fix

* The channel keeps its stable `id`. A new
  `XmPlaylistChannelResolver` finds the channel of a station in this order:
  the **stable id**, then the **number of the channel**, and only as a last
  resort the name. The rule that matched is written to the log.
* The identifier of the channel that was found is written onto the station,
  so the next time the channel is found by that identifier and not by the
  name. It is kept in the station of the running session and reaches the
  database the next time the station is saved; there is no separate write for
  it yet.
* Every request is written to the log with the address and the result (the
  number of channels, or the error), so the log of the app shows whether the
  lookup ran.
* A generation counter throws away the answers that belong to a station that
  the user has left.
* A channel that the service does not know (404) is remembered, so it is not
  asked for again. A service error leads to a backoff that grows from 30
  seconds up to 5 minutes, and a good answer resets it.
* The playlist of the import keeps the identifier of the channel in the
  attribute `tvg-id`. The number of the stream of an Xtream account is a
  number of that account and is kept in a field of its own — it is not the
  identifier of a channel of SiriusXM.

---

## 4. The title and the artist of the song

### What was seen

* The title of the Android metadata was `Channel - Song Artist` and the field
  of the artist held the name of the channel.
* The title of the notification was `Song - Artist` and the text under it was
  the artist again.

### Root cause

The text of the station was split in different places, and each place made
its own guess:

* `StreamLiveInfo` split the text of the stream as soon as it arrived, with
  the list of separators and **without** the name of the station.
* `PlayerService.foundLiveStreamInfo()` split it a second time with
  `withoutStationName()`, and threw the first result away.
* The scrobbler and the history got the artist of the **first** split and the
  title of the **raw** text (`liveInfo.getArtist()` and
  `liveInfo.getTitle()`), so the scrobble of
  "Robin Trower - Love By Any Other Name" was the artist "Robin Trower" and
  the title "Robin Trower - Love By Any Other Name".
* The notification put "Track - Artist" into the title and the same text
  again into the ticker, and the name of the station into the text under it.

### The fix

A new class `station/live/metadata/NormalizedTrackMetadata` holds the values,
and a new class `station/live/metadata/TrackMetadataNormalizer` makes them.
The normalizer is plain Java without any part of Android, so that it can be
tested on its own.

The rules are tried in this order, and the rule that was used is kept
together with the original text:

| rule | meaning |
|---|---|
| `explicit_artist` | the source sent the artist in its own field |
| `concert_info` | the artist field holds the concert of the artist of the station |
| `by_artist` | "Song by Artist" |
| `track_by_artist` | "Artist - Song by Artist" |
| `artist_track_separator` | "Artist - Song" |
| `track_artist_separator` | "Song - Artist", when the artist is known from another source |
| `unsplit` | nothing could be found, the original text is kept |
| `station_prefix` / `station_suffix` | the name of the station was removed |

The rules never guess. The word that separates the song from the artist must
be the small letter "by", because a big "By" belongs to the title
("Love By Any Other Name"). A text like "Stand by Me" is not split, because
"Me" is not the name of an artist. A hyphen only separates when it is one of
the separators that the user has chosen, so that "AC-DC" and "100,000 People"
stay whole. When the text is ambiguous, the original text is kept and no
artist is made up.

The values are made **once**, in `PlayerService.foundLiveStreamInfo()`, and
are then given to the notification, to the media session, to the screens, to
the scrobbler and to the history. The media session gets

* `METADATA_KEY_TITLE` = the name of the song
* `METADATA_KEY_ARTIST` = the artist of the song
* `METADATA_KEY_ALBUM` = the name of the station
* `METADATA_KEY_DISPLAY_TITLE` / `METADATA_KEY_DISPLAY_SUBTITLE` = the same
  title and artist

When the station changes, the song of the station before is removed at once,
so that no song of another channel can be shown.

---

## 5. The concert of the artist of the station

### Root cause

The stations of SiriusXM that belong to an artist announce the concert in the
field of the artist, for example `10.22.03 Seattle, WA`. There was nothing in
the app that knew this, so the field of the artist was shown as it is.

### The fix

`station/live/metadata/ConcertInfo.java` reads a date, a venue and a place
out of such a text. The date must really exist, and the text must begin with
it, so that artists with a number in their name ("Blink 182", "10,000
Maniacs") are not touched.

`station/live/metadata/StationArtistIdentity.java` holds the stations that
belong to an artist. The identity of every one of them was read from the
service on 25 October 2026, so that the mapping does not rest on the name
alone:

| station | channel id | number | artist |
|---|---|---|---|
| E Street Radio | `727fa612-6e53-458e-720d-b662dc974e5d` | 20 | Bruce Springsteen |
| Pearl Jam Radio | `cdc9bee8-9317-37fa-ec8e-464096670c60` | 22 | Pearl Jam |
| Grateful Dead | `067801cb-bb3f-1707-dd21-d77e06bb27c0` | 23 | Grateful Dead |
| Phish Radio | `0b5b5f60-dfcf-eba9-1dc6-ec3c909f4541` | 29 | Phish |
| U2 X-Radio | `a4b7a4f7-af96-3ae6-53df-f78ff9ac9aab` | 32 | U2 |

The transformation only happens when the artist of the station is known and
the field of the artist really holds a concert. The concert is put into the
title of the song in brackets, and the artist of the station takes the place
of the concert in the field of the artist:

```
Pearl Jam Radio | Around The Bend / 10.22.03 Seattle, WA
  -> Around The Bend (10.22.03 Seattle, WA) / Pearl Jam
```

A guest artist and the artist of the station itself are left alone, another
station is left alone, and the concert is not put into the title a second
time when the metadata is refreshed.

---

## 6. What could not be verified

* The behavior of the app on the device of the user was **not** tested. There
  is no device and no emulator in this environment, so the fixes are checked
  with the unit tests and by reading the code, not by running the app. The
  APK that was built is the deliverable for the test on the device.
* The answers of the xmplaylist service were read once on 25 October 2026 and
  are kept as a fixture in the tests. The tests do not need the service.
* The endpoints of the radio browser and the other services were not checked
  again; they were not part of the report.
