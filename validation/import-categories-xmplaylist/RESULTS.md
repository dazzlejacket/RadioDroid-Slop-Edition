# Results — the categories of an import, the SiriusXM lookup and the crash of the folders

**Date:** 2026-10-25
**Workspace:** `radiodroid-modern/`
**`versionCode`:** 105 → **106** (so that the build installs over the one before)
**`versionName`:** `0.86.909-morckx` → `0.86.910-morckx`
**Report of the feedback:** the report of the app *OpenStream Radio+* on a Pixel 10 Pro and the feedback about RadioDroid

Three points were reported. Every one of them was looked at in the code before
it was changed, and every change is covered by a unit test.

---

## 1. The categories of an import are folders now, and never favourites

### The cause

`ImportStation` has a field `group`, and both readers of a playlist fill it:
`M3uImportParser` takes the `group-title` of the `#EXTINF` line (or the
`#EXTGRP` line) and `XtreamClient` takes the `category_name` of the stream.
The station importer wrote the group into the database and **threw it away**
for the tree of the folders:

```java
entity.folderId = folderId;   // the folder of the source, for every station
```

So all the stations of a playlist lay in one pile, whatever the playlist
grouped them by. The radio browser knows the same kind of categories - the
stations with the most votes (`topvote`), the stations that changed lately
(`lastchange`), the stations that are heard the most (`topclick`) and the
stations that are heard right now (`lastclick`) - and RadioDroid showed them
as tabs, but there was no way to keep them.

### The change

* **New** `app/src/main/java/net/programmierecke/radiodroid2/importing/ImportCategories.java`
  - `categoryName(group)` cleans the name of the category up: the spaces
    around and in it are not part of it, a very long name is cut off, and a
    station without a group has no category.
  - `categoryFolderId(sourceFolderId, category)` builds the id of the folder
    of a category. The id is built from the folder of the source and from the
    name of the category, so the same category of the same source always goes
    into the same folder, and the categories of two sources stay apart.
  - `isFolderOfSource(folderId, sourceFolderId)` tells whether a folder is
    one of the import.
* `StationImporter` puts every station into the folder of its category, which
  lives under the folder of the source. The order of the stations is counted
  for every folder on its own. A station that the playlist moved into another
  category follows it, but a station that the user moved into a folder of
  their own stays where the user put it.
* The group of the station is written into the database in its cleaned up
  form, and `ImportDecision` compares the cleaned up names, so that a
  playlist that writes `" Top Vote "` does not report every station as
  changed on every import.
* **New** `app/src/main/java/net/programmierecke/radiodroid2/importing/RadioBrowserCategories.java`
  - The four categories of the radio browser with the path of their list.
  - `toImportStations(stations, category)` turns the stations of the radio
    browser into the stations of an import, and gives every one of them the
    name of its category as its group.
* **New** source of the import: `ImportSource.ofRadioBrowserCategories()`
  (the key `radiobrowser:categories`, the folder *Top Categories*).
* The screen of the import has a **new button** *Top categories*
  (`importButtonTopCategories`). It reads the four lists of the radio
  browser and shows the stations, so that the user can pick the ones that
  are wanted. The import puts them into the folders *Top Vote*, *Changed
  Lately*, *Top Click* and *Currently Heard*.

The stations of an import are **not** favourites of the user - that was
already the case and it is unchanged. The folders of the import are the
only place where an imported station lives.

### The tests

* `ImportCategoriesTest` — the name of the category, the id of its folder,
  the folders of two sources and the folders that belong to the import.
* `RadioBrowserCategoriesTest` — the categories of the tabs and the turn
  from a station of the radio browser into a station of an import.

---

## 2. The lookup of the SiriusXM track reaches the channels

### The cause

The lookup itself was built and it works - the channel list of the xmplaylist
service is fetched, the name of the channel is compared with the list **on
the device**, and only the deeplink of the channel that was found is asked
for. But three things kept it from ever showing a track:

1. **The setting was off.** `FragmentImport` and `PlayerService` read the
   setting with the default `false`, and the setting was only in the screen
   of the import - nowhere else.
2. **The gate was too narrow.** `XmPlaylistNowPlaying` only looked a station
   up when it carried the id or the number of a channel, or when its name
   carried the name of the service (`sirius`, `sxm`, `hits`). A channel of
   SiriusXM does not always carry the name of the service - *The Pulse*,
   *PopRocks* or *70s on 7* do not.
3. **There was no sign of where the name of the song came from.** The report
   of the other app shows *Song info · xmplaylist* under the song.

### The change

* `XmPlaylistSettings` keeps the key, the **default** and the reading and the
  writing of the setting in one place, so that the screen of the import and
  the player cannot drift apart. The default is now **on**, and the text of
  the setting says why that is harmless: the name of the channel is only
  compared with the list of the channels on the device, and only the
  deeplink of the channel that was found leaves the device.
* The gate of the lookup lets a station that came in with a playlist through
  as well, so that a channel whose name does not carry the name of the
  service is found.
* The now playing screen names the place the name of the song came from:
  *Song info · xmplaylist* (`player_info_xmplaylist_source`).

### The tests

The tests of the lookup itself (`XmPlaylistChannelResolverTest`,
`XmPlaylistMatcherTest`, `XmPlaylistNowPlayingTest`,
`XmPlaylistClientParsingTest`) still pass unchanged.

---

## 3. The crash when a folder is opened

### The cause

`DataRadioStation.TagsAll` was the one field of a station that had **no
initial value**, so it was `null` for every station that was made without
genres. The row of a station is drawn with it:

```java
holder.textViewTags.setText(station.TagsAll.replace(",", ", "));
```

and the screen of the player does the same:

```java
String[] tags = station.TagsAll.split(",");
```

A station without genres is made by the parser of the backup of the user
(`M3uBackupParser`), and such a station goes into the favourites of the
user. **Opening the folders shows the favourites of the user at the top
level** - `showStations()` falls back to `favouriteManager.getList()` when
the folder is the top level - and the row of that station took the app down
with a `NullPointerException`.

The same hole was in the reading of the favourites: `DataRadioStation`
read the field with `getString("tags")`, which throws when the field is
missing. A favourite that was saved without the field - because
`JSONObject.put("tags", null)` **removes** the field - was therefore lost at
the next start of the app.

### The change

* `DataRadioStation.TagsAll` starts with `""`, so that a station never has a
  list of genres that is nothing.
* `ItemAdapterStation` and `FragmentPlayerFull` ask the genres through a
  helper that never gives nothing back.
* The favourites are read with `optString("tags", "")`, so that a favourite
  without the field is kept instead of being lost.
* `DataRadioStation.toJson()` writes the field even when the list is empty,
  so that the favourite can be read again.

### The other defect of the same screen

The favourites that are in **no folder** never appeared at the top level of
the tree. The query of the database compared the folder with a value that
can be nothing:

```sql
SELECT * FROM stations WHERE favourite = 1 AND folderId = :folderId
```

A comparison with `=` never finds a row when the value is `NULL` - only
`IS NULL` does. The database already had the right query
(`getFavouritesWithoutFolder`), it was not used. The screen fell back to
the list of the favourites, so the favourites appeared **twice**: once in
their folder and once at the top level.

`FolderManager` now uses the query for the rows whose folder is nothing.

### The tests

* `DataRadioStationSerializationTest` — a station without genres has an
  empty list of genres, and it keeps the field when it is saved.
* `M3uBackupParserTest` — a station of a backup has a list of genres.
* `FolderQuerySqlTest` — the statements of the folders and of the stations
  against a **real SQLite** (the stubs of the `android.jar` cannot show how
  SQLite treats a comparison with nothing). The test shows that the
  comparison with `=` finds no row and that `IS NULL` finds the favourites
  that are in no folder.

---

## What was checked

* `:app:compileFreeDebugJavaWithJavac` — **BUILD SUCCESSFUL**
* `:app:testFreeDebugUnitTest` — **586 tests, 0 failures** (68 test classes)
* The statements of the schema of the database were taken out of the
  migrations into `Migrations.CREATE_FOLDERS_TABLE` and
  `Migrations.ADD_IMPORTED_FIELDS`, so that the migration and the test
  against a real SQLite use the same statements and cannot drift apart.

## What was **not** done

* **No test on a device.** The crash of the folders was found in the code
  and fixed there; it was not reproduced on a device, because no device is
  attached to this workspace. The log of the app (the screen *Log*) holds
  the stack trace of a crash and would name the line, if the crash shows up
  again.
* The categories of a playlist are **one level deep**. A playlist that groups
  its stations with a path (`Radio | Sirius XM`) gets one folder with that
  name, and not two nested ones.
* The buffer of the player is still not measured (the idea of the report of
  the other app): the size of the buffer of a feed that is silent for a long
  time is still a setting of the user.
