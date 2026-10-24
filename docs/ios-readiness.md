# iOS readiness of the RadioDroid data model

This document describes the parts of the RadioDroid data model that a future
iOS client needs, and the boundaries that such a client has to respect. It
is written so that the iOS work can start without reading the Java code.

Everything in this document describes what the Android app does **today** in
the `radiodroid-modern` workspace. It is not a promise about a future app.

## 1. What a client can synchronise

There are exactly three pieces of data that leave the Android device:

| What | Where it goes | Format |
|------|---------------|--------|
| The favourites | The WebDAV server | The extended M3U format, see below |
| The settings | The WebDAV server | JSON, see below |
| The played tracks | The Last.fm account of the user | The Last.fm API |

Everything else - the local station database, the folders, the play history -
stays on the device. A client that wants to share the folders with iOS needs
the folder model below to be extended by a third WebDAV file. That file does
not exist yet.

## 2. The WebDAV protocol

### 2.1 The connection

* The server address is an `http` or `https` URL. A URL with credentials in
  it is rejected, so that the credentials never end up in a log.
* The folder is an optional sub path. It may not contain `..`, a backslash
  or a percent encoded slash.
* The client speaks five WebDAV verbs:

  | Verb | Used for |
  |------|----------|
  | `PROPFIND` with `Depth: 0` | The check of the connection |
  | `MKCOL` | The creation of the folder, segment by segment |
  | `PUT` | The upload of a backup file |
  | `GET` | The download of a backup file |
  | `DELETE` | The removal of a backup file |

* The name of a remote file is not free. Only these names are allowed:

  ```
  favourites.m3u
  settings.json
  radio_droid_database.db
  station_notes.json
  ```

  A client must never write a file with another name into the backup
  folder, and it must never read a file with another name out of it.

* The credentials are sent with HTTP Basic authentication. The password is
  stored in the preferences of the app, and it is never written to a log.

### 2.2 The favourites file

The file is an extended M3U list. A client has to write it in exactly this
form:

```
#EXTM3U
#RADIOBROWSERUUID:<the uuid of the station in the radio browser>
#EXTINF:-1,<the name of the station>
<the stream url>

```

* The `#RADIOBROWSERUUID:` line is optional. A file without it can still be
  read, but the stations of such a file are not refreshed from the radio
  browser.
* The name of the station may contain a comma. Only the first comma of the
  `#EXTINF` line separates the length from the name.
* The lines are separated by `\n`, and every entry is followed by an empty
  line.

### 2.3 The settings file

The settings file is a JSON document with three parts:

```json
{
  "version": 1,
  "exported_at": "2026-10-24T09:00:00+0000",
  "settings": {
    "<the key of the setting>": { "type": "<the type>", "value": <the value> }
  }
}
```

The `type` is one of `boolean`, `int`, `long`, `float`, `string`,
`stringset`. The type marker is needed because JSON cannot tell an `int`
from a `long` from a `float`, and a `Set<String>` from a `String`.

A client that writes this file has to keep the `version` at `1`. A version
that the app does not know is refused, and nothing is imported.

These keys are never written and never read, because they belong to one
device and would be wrong on another one:

```
local_database_last_status
local_database_last_error
local_database_last_update
local_database_station_count
database_status_summary
incremental_lastchange_time
last_selectedMenuItem
auto_check_update_last_time
record_num
station_notes
```

## 3. The station model

The station of the radio browser is the shared vocabulary of the app. The
fields that a client needs:

| Field | Type | Meaning |
|-------|------|---------|
| `stationuuid` | string | The stable id of the station. The favourites are stored under it. |
| `name` | string | The name that the user sees. |
| `url` | string | The stream url. |
| `homepage` | string | The home page of the station. |
| `favicon` | string | The icon of the station. |
| `country` | string | The country of the station. |
| `countrycode` | string | The two letter code of the country. |
| `state` | string | The state or the region. |
| `tags` | string | The genres, comma separated. |
| `language` | string | The language of the broadcasts. |
| `codec` | string | `MP3`, `AAC` and so on. |
| `bitrate` | number | The bitrate in kbit/s. |
| `clickcount` | number | How often the station was started, over all users. |
| `votes` | number | The votes of the community. |
| `lastcheckok` | boolean | True when the stream was reachable at the last check. |
| `hls` | boolean | True for an HLS stream. |
| `latitude` | number | The latitude of the place the station broadcasts from. |
| `longitude` | number | The longitude of the place the station broadcasts from. |
| `has_geo_info` | boolean | True when the coordinates are known. |

The coordinates of `0 / 0` mean "unknown". A client must not show a station
on a map when `has_geo_info` is false or when the coordinates are `0 / 0`.

## 4. The local database

The database is a Room database, `radio_droid_database.db`. Its current
version is 3.

| Version | What it added |
|---------|---------------|
| 1 | The table `track_history` |
| 2 | The table `stations` and the full text index `station_fts` |
| 3 | The table `station_folders` |

The destructive fallback is switched off. An upgrade that has no migration
fails loudly instead of dropping the data of the user. A client that writes
the database itself has to follow the same rule.

### 4.1 The tables

`stations` holds the local copy of the stations. The columns that belong to
the user and not to the radio browser are:

| Column | Meaning |
|--------|---------|
| `favourite` | 1 when the station is one of the favourites of the user. |
| `folderId` | The folder the station is in, or NULL. |
| `sortOrder` | The position of the station inside its folder. |
| `addedAt` | When the station was made a favourite, in milliseconds. |
| `lastPlayedAt` | When the station was played the last time, in milliseconds. |

`station_folders` holds the folders:

| Column | Meaning |
|--------|---------|
| `id` | The uuid of the folder. |
| `name` | The name of the folder. |
| `parentId` | The folder this folder is in, or NULL. |
| `sortOrder` | The position among the siblings. |
| `createdAt` | When the folder was created, in milliseconds. |

The rules of the folders that a client has to keep:

* A folder can have a parent, so the groups nest.
* A folder must never be moved into itself or into one of its own children.
* Deleting a folder never deletes a station. The stations of the folder move
  to the parent of the folder, or to the top level when the folder had no
  parent.

### 4.2 The full text index

`station_fts` is an FTS4 table with the columns `name`, `tags`, `country`,
`language` and `rowid`. The `rowid` is the `id` of the row in `stations`.

A client that writes the database has to keep the index in sync with the
stations. The Android app rebuilds the whole index after an import.

## 5. The Last.fm boundaries

The app scrobbles to Last.fm, and the rules are strict on purpose:

* Only a track that was **really heard** is scrobbled. The time that the
  player was paused does not count.
* The minimum listening time is configurable and is 30 seconds by default.
* A track is scrobbled **once**. A reconnect or a pause does not produce a
  second scrobble.
* A track without an artist or without a title is **never** scrobbled.
  Nothing is ever guessed.
* The credentials are never written to a log.

A client that scrobbles has to follow the same rules, or the two clients
will fight each other over the profile of the user.

The API needs a key and a secret. The signature of a call is the MD5 sum of
the parameters, sorted by their name and joined without the names, with the
secret appended. The client never sends the secret.

## 6. What is not ready for iOS yet

These parts of the plan are not finished in the Android app, so a client
cannot rely on them either:

* The folders are not part of the WebDAV backup yet. Only the flat list of
  the favourites is.
* The track history is not exported at all.
* The scrobbling is implemented as a policy and as an API client, but the
  login flow of the user is not finished.
* The station database of the app is filled by a background worker. A client
  that wants the full station list has to ask the radio browser itself.
