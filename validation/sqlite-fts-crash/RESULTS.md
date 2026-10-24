# Results — the SQLite full text crash of RadioDroid (modern workspace)

**Date:** 2026-10-24
**Workspace:** `radiodroid-modern/` (separate Git repository, see
[`PROJECT_STATUS.md`](../../PROJECT_STATUS.md))
**Package:** `net.programmierecke.radiodroid2` — unchanged
**`versionCode`:** 101 → **102** (so that the build installs over the old one)
**`versionName`:** `0.86.905-morckx` → `0.86.906-morckx`
**Report of the crash:** Android 17, Pixel 10 Pro
**Database:** Room, version 3, `radio_droid_database`, no destructive fallback

---

## 1. The crash

```
SQLiteException: virtual tables may not be indexed
    at .../database/RadioDroidDatabase.java:71
```

`RadioDroidDatabase.java:71` is the `execSQL` inside the `onCreate` callback
of the database. The callback creates the full text index over the stations,
and the second statement of that creation was rejected by SQLite.

Every start of the app and every upgrade of an existing database went
through that statement, so the app could not start at all.

## 2. The root cause

`database/Migrations.java` held the DDL of the full text index:

```java
public static final String[] CREATE_STATION_FTS = {
        "CREATE VIRTUAL TABLE IF NOT EXISTS `station_fts` USING FTS4(`name`, `tags`, `country`, `language`, `rowid` UNINDEXED)",
        "CREATE INDEX IF NOT EXISTS `index_station_fts_rowid` ON `station_fts` (`rowid`)"   // <-- the crash
};
```

`station_fts` is a **virtual table**. SQLite does not allow an index over a
virtual table — the table brings its own index. The statement is therefore
never valid, and SQLite rejects it with exactly the reported message.

The error was reproduced against two real SQLite engines:

| SQLite | `CREATE INDEX ... ON station_fts (rowid)` |
|--------|------------------------------------------|
| 3.41.2 (xerial `sqlite-jdbc`, the driver of the new unit test) | `[SQLITE_ERROR] SQL error or missing database (virtual tables may not be indexed)` |
| 3.50.4 (the SQLite of Python, used for the probes) | `OperationalError: virtual tables may not be indexed` |

The statement was run in two places, so both paths of the database were
broken:

| Path | Where | When |
|------|-------|------|
| Fresh database | `RadioDroidDatabase.CALLBACK.onCreate` | the first start of a new installation |
| Upgrade from version 1 | `Migrations.MIGRATION_1_2` | the upgrade of an installation that still had the track history of version 1 |

## 3. The fix

The invalid statement is gone. Every statement about the full text index now
lives in one place, `database/station/StationFts.java`:

| Constant | Statement |
|----------|-----------|
| `StationFts.CREATE` | `CREATE VIRTUAL TABLE IF NOT EXISTS \`station_fts\` USING FTS4(...)` |
| `StationFts.DELETE_ALL` | `DELETE FROM \`station_fts\`` |
| `StationFts.DELETE_ONE` | `DELETE FROM \`station_fts\` WHERE rowid = ?` |
| `StationFts.INSERT_ALL` | `INSERT INTO \`station_fts\`(rowid, name, tags, country, language) SELECT id, name, tags, country, language FROM \`stations\`` |
| `StationFts.INSERT_ONE` | the same, with `WHERE id = ?` |

The search itself was **not** changed: the full text index stays an FTS4
virtual table, the stations keep their searchable copy, and the search still
joins `stations.id = station_fts.rowid`.

The column `rowid` of the table is an ordinary, unindexed column that carries
the id of the station. That was verified against a real SQLite, and it is
the reason the join of the search works:

```
rows in station_fts        -> [(42, 'BBC Radio 4')]      # the declared column
internal rowid of the row  -> 1                          # the rowid of SQLite
```

### The shipped APK was checked as well

The dex files of the built APK were searched for the statements, so that it
is not only the source that is right:

| Searched in the dex | Result |
|---------------------|--------|
| `index_station_fts_rowid` | **not found** — the statement of the crash is not in the APK |
| ``ON `station_fts` (`rowid`)`` | **not found** |
| `CREATE VIRTUAL TABLE IF NOT EXISTS \`station_fts\`` | found |
| `USING FTS4(` | found |
| `INSERT INTO \`station_fts\`(rowid` | found |
| `DELETE FROM \`station_fts\`` | found |
| `" AND "` (the old joiner of the match expression) | **not found** |

## 4. The audit: every index of the project

Every `CREATE INDEX` and every `@Index` of the project was looked at.

| Place | Statement | Verdict |
|-------|-----------|---------|
| `Migrations.MIGRATION_1_2` | `index_stations_stationUuid`, `index_stations_name`, `index_stations_country`, `index_stations_tags`, `index_stations_favourite`, `index_stations_folderId` | on the table `stations` — a normal table, valid |
| `Migrations.MIGRATION_2_3` | `index_station_folders_parentId`, `index_station_folders_sortOrder` | on the table `station_folders` — a normal table, valid |
| `Migrations.CREATE_STATION_FTS` | `index_station_fts_rowid` | **on the virtual table `station_fts` — invalid, removed** |
| `StationEntity` (`@Entity`) | `@Index` on `stationUuid`, `name`, `country`, `tags`, `favourite`, `folderId` | on the table `stations` — valid |
| `StationFolder` (`@Entity`) | `@Index` on `parentId`, `sortOrder` | on the table `station_folders` — valid |
| `TrackHistoryEntry` (`@Entity`) | no `@Index` | valid |

**There is no `@Index` on a full text entity, because there is no full text
entity: Room does not know `station_fts`.** The exported schemas in
`app/schemas/` do not mention it either.

## 5. The database version and the upgrade path

* The **Room schema does not change**: `station_fts` is not a Room entity, so
  the identity hash of the database is the same as before
  (`76c4421c54d2258b2984250c7146f802`, see `app/schemas/…/3.json`).
* The **version stays 3**. No migration was added, because no column, no
  table and no index of Room changed.
* **`fallbackToDestructiveMigration()` stays off.** No upgrade can drop the
  track history of the user.
* The **favourites stay in the preferences**, the database only holds a
  searchable copy of them.

## 6. A database that a start left behind

The crash happened inside the transaction of the database, so SQLite rolled
the whole thing back. That was verified against a real SQLite: after the
failed statement and a rollback, `sqlite_master` held no table of the
virtual table and none of its shadow tables.

The states that a user can be left in, and what the app does with them now:

| State of the file | What the app does |
|-------------------|-------------------|
| empty, version 0 (the rollback of the crash) | Room creates the tables and the index again — `onCreate` |
| version 1 (the rollback of the upgrade) | the upgrade runs again — `MIGRATION_1_2` |
| version 3, but the full text index is missing | `onOpen` creates the index again and fills it from the station table |
| a file with nothing but leftovers of the virtual table | the file is removed and created again, see below |

Two things were added for these cases:

1. **`RadioDroidDatabase.onOpen` repairs a missing full text index.** If the
   table `station_fts` is not there, it is created and filled from the
   station table. Nothing is deleted, the stations are the table that holds
   the truth.
2. **`RadioDroidDatabase.getDatabase` removes a file that holds no data of
   the user.** A file that has none of the tables `track_history`, `stations`
   and `station_folders` cannot hold a favourite or a history entry, so it is
   removed and created again. A file that holds one of those tables is never
   touched — the decision is in `database/DatabaseHealth.java` and is
   covered by a unit test.

## 7. A second defect of the same search: FTS4 has no `AND` operator

While the full text index was checked against a real SQLite, a second defect
showed up that has nothing to do with the crash: **a search with more than
one word never found anything.**

`StationQueryBuilder.buildMatchExpression()` joined the words of the search
term with the word `AND`:

```
"Radio" AND "4"
```

FTS4 has **no `AND` operator**. Two terms that stand next to each other are
matched together; the word `AND` is searched for like any other word. The
search therefore looked for a station that contains the word "AND" — and
found none. Verified against a real SQLite:

| Expression | Result |
|------------|--------|
| `"Radio" AND "4"` | `[]` — empty, the word "AND" was searched for |
| `"Radio" "4"` | `[('BBC Radio 4',)]` — the form that works |
| `Radio AND Four` (index: "Radio AND Four" and "Radio Four") | only the row that contains the word "AND" |

The same way a prefix only works on a bareword and not on a quoted phrase:

| Expression | Result |
|------------|--------|
| `"Rad"*` | `[]` — the quoted phrase cannot be a prefix |
| `Rad*` | `[('BBC Radio 4',)]` — the form that works |

The class documented both behaviours already — "Every word is quoted … A
trailing star keeps the prefix search that the user expects while typing" —
so the mechanism was repaired and not the intent:

* the words are joined by a **space** (the AND of FTS4) and not by the word
  "AND",
* a word with a trailing star becomes a **bareword** with a star, so that the
  prefix works. A word that cannot be a bareword is quoted and searched for
  exactly.

The search screen, the filters, the paging and the rest of the app are
untouched.

## 8. The tests

### 8.1 Unit tests (they run without a device)

The whole suite was executed:

```
:app:testFreeDebugUnitTest   ->  BUILD SUCCESSFUL
312 tests in 39 classes, 0 failures, 0 errors, 0 skipped
```

| Test | What it proves |
|------|----------------|
| `database/station/StationFtsSqlTest` | the statements of the full text index against a **real SQLite** (`sqlite-jdbc`): the index is created, no index is created over the virtual table, SQLite refuses such an index with the reported message, a station is found by the name / the tags / the country / the language, a search with more than one word finds the station, a search with a trailing star finds the beginning of the word, a changed station is found by its new name only, a deleted station is not found any more, the index can be built again from the station table |
| `database/station/StationQueryBuilderTest` | the match expression of the search: the words are quoted, they are joined by a space, a trailing star keeps the prefix, a word that cannot be a bareword is quoted |
| `database/DatabaseHealthTest` | a database file is only removed when it holds none of the tables of the user |

The driver `org.xerial:sqlite-jdbc:3.41.2.2` is a **test** dependency
(`testImplementation`). It is not part of the app, and it is not in the APK.

### 8.2 Device tests (they need a device or an emulator)

| Test | What it proves |
|------|----------------|
| `database/StationFtsDatabaseTest` | the **actual Room database** on the SQLite of Android: a fresh database has the full text index, a station is found by the search, a search with more than one word finds the station, a changed station is found by its new name only, a deleted station is not found any more, a database whose index was lost is repaired when it is opened |
| `database/MigrationTest` | the upgrade from version 1 to version 2 keeps the track history and has the full text index, the upgrade from version 1 to version 3 keeps the track history and the search works afterwards, the upgrade from version 2 to version 3 keeps the stations |

**These tests were NOT executed.** There is no device and no emulator in this
environment (`adb devices` lists nothing). They are compiled with every
build, so a mistake in them does not go unnoticed, but they have to be run
on a device before the fix may be called verified on a device.

## 9. The build

Both debug flavours were built with the pinned toolchain (JDK 17, Gradle
9.7.1, AGP 9.4.0, compileSdk/targetSdk 37).

| Artefact | Path |
|----------|------|
| Free debug APK | `app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.906-morckx-<hash>.apk` |
| Play debug APK | `app/build/outputs/apk/play/debug/RadioDroid-play-debug-DEV-0.86.906-morckx-<hash>.apk` |

### Signing and the upgrade of an existing installation

* The debug APKs are signed with the debug key of this machine
  (`~/.android/debug.keystore`).
* The certificate of both APKs was read out of the built files:

  ```
  V2 Signer: certificate DN: C=US, O=Android, CN=Android Debug
  V2 Signer: certificate SHA-256 digest: 6b30c5dafd271f57407ab383ec098d3c523e79e9ba4b1b6c80a462bcd3de12cd
  ```

  This is the same certificate that `docs/BUILD.md` documents for the
  workspace, so the debug APK installs over every other debug APK that was
  built on this machine.
* The `applicationId` is unchanged (`net.programmierecke.radiodroid2`), so
  the package is the same.
* The `versionCode` is 102 and was 101 before, so the new build has the
  higher number that Android asks for.
* **A locally built debug APK can only be installed over an installation
  that was signed with the same debug key.** The Play Store build of
  RadioDroid is signed with the upload key of the project, and Android
  refuses to replace an app whose certificate differs — that is true no
  matter how high the `versionCode` is. If the RadioDroid on the Pixel 10
  Pro came from the Play Store, the debug APK of this run **cannot** be
  installed over it; the installation has to be removed first, or the build
  has to be signed with the upload key of the project.

### The manifest of the built APKs

```
package: name='net.programmierecke.radiodroid2' versionCode='102' versionName='0.86.906-morckx'
platformBuildVersionName='17' platformBuildVersionCode='37' compileSdkVersion='37' compileSdkVersionCodename='17'
minSdkVersion:'23'
targetSdkVersion:'37'
```

## 10. What is **not** verified

* **No device test was executed.** No instrumented test ran, because there is
  no device and no emulator in this environment. The crash itself is proven
  by the reproduction against a real SQLite, and the fix is proven by the
  unit tests, but the app was **not** installed and started on a Pixel 10
  Pro.
* The **Play-signed release** was not built — the upload key is not
  available here.
* Nothing was pushed and no pull request was opened.
