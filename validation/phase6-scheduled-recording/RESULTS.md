# Phase 6 — The scheduled recording: the data safety of the checks and the reliability of the recording

Date: 2026-11-04
Branch of the fork: `feature/phase6-scheduled-recording`
Commits of this phase: `9246f3b5`, `a3f3329b`
Commits of the workspace: `1a6ac04`, `80f0f2e`

This document holds the claims of the phase, the command of every claim and
the result of it. A claim without a command and a result is not a claim.

---

## 1. The six findings of the investigation, checked one by one

The investigation that came with the task named six findings. Each of them
was checked against the code, against the phone and against the workspace.
Three of them were true, one of them was true in the code but not on the
phone, and two of them were artefacts of the tools of the workspace.

| # | The finding | What is true |
|---|---|---|
| 1 | The migration of the version 4 to the version 5 has five columns that do not match | **Already fixed** before this phase, and the fix is checked again here (§2). |
| 2 | 997 artificial rows in the history, 226 rows of the user lost | **True**, and the rows are **not** recoverable (§3). |
| 3 | The backup in the cache of the app was used as scratch space | **True** of the old scripts, and the scripts are changed (§5). |
| 4 | The agent committed to the wrong branch | **Not true** any more: the branch is `feature/phase6-scheduled-recording` and the commits of this phase are on it. |
| 5 | A scheduled recording can begin after the agent stopped the screen | **True in the code** and three of the ways of it are closed (§4). The schedule that the tools reported on the phone **does not exist** (§3.2). |
| 6 | The tested reference commit is only reachable through detached worktrees | **Not true any more**: `reference/tested-558fe66d` is a branch. |

### 1.1 The commands

```
git -C radiodroid-modern branch -vv
git -C radiodroid-modern log --oneline -3
git -C radiodroid-modern worktree list
python scripts/db-state.py
```

---

## 2. The migration of the version 4 to the version 5

**The claim.** The columns `stationUuid`, `stationName`, `streamUrl`,
`title` and `lastRecordingName` of the table `scheduled_recordings` were
declared `NOT NULL` in the statement of the migration, and the entity of
the room does not declare them as such. Room refuses to open a database
whose schema is not the schema it expects, and the app then does not start
at all on the phone of the user.

**The state.** The fix is in the tree before this phase, in the commit
`cb13d135` ("Let the migration of the schedules leave the table of the
entity behind"). It was not taken on the word of the agent that described
it — the three parts were compared against each other:

| where | the statement of the table |
|---|---|
| `database/Migrations.java:115` | `CREATE TABLE IF NOT EXISTS \`scheduled_recordings\` (\`uid\` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, \`stationUuid\` TEXT, \`stationName\` TEXT, \`streamUrl\` TEXT, \`title\` TEXT, ... \`lastRecordingName\` TEXT, \`inProgress\` INTEGER NOT NULL)` |
| `app/schemas/.../5.json` | `CREATE TABLE IF NOT EXISTS \`${TABLE_NAME}\` (\`uid\` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, \`stationUuid\` TEXT, ...)` — the five columns carry no `NOT NULL` |
| `recording/schedule/ScheduledRecording.java` | `public String stationUuid = "";` — a plain `String` is nullable for the room |

The three statements are the same. The test `MigrationSchemaTest` holds the
statement of the migration and the statement of the schema of the room
together, so that a change of one of them without the other is seen at
once.

**On the phone.** The database of the phone is at the version 5 and its
table is the one of the entity:

```
python scripts/db-state.py
   user_version: 5
   CREATE TABLE `scheduled_recordings` (`uid` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
     `stationUuid` TEXT, `stationName` TEXT, `streamUrl` TEXT, `title` TEXT, ...)
   the identity of the room: (42, 'd7f0ba70d596fbdd60aa51e876041792')
```

The identity of the room is the fingerprint of the schema that the version 5
writes, so the file on the phone carries the schema that the room expects.

**The result: the finding was true, and it was already fixed. This phase
does not change the statement of the migration 4 to 5; it adds the tests
that would have caught it (§6).**

---

## 3. The history of the user

### 3.1 The 226 rows that were lost

**The claim.** About a thousand rows of a synthetic history were written
into the database of the user, and the app then threw the oldest rows of
the real history away, because the table of the history keeps a thousand
rows.

**The mechanism, in the code.** `history/TrackHistoryRepository.java` keeps
the table at a limit of a thousand rows and removes the oldest rows when a
new row comes in. The server of the test changed the name of the song in
**every** block of metadata, and a block of metadata comes every second
(`ICY_METAINT = 16000` at 16000 bytes per second). A check of seventeen
minutes therefore wrote about a thousand rows, and the rows of the user
were the ones that were thrown away.

**The rows on the phone now:**

```
the rows of the history: 118
the numbers run from 1 to 2916
the numbers that are missing between 1 and 341: 226
the first missing 116, the last missing 341
```

The rows 116 to 341 are the rows that were lost.

**Can they be recovered?** No.

* The backup of the tables of the user in the cache of the app holds the
  rows 1 to 115 and nothing more — it was taken before the rows were lost.
* There is no copy of the database anywhere in the workspace:
  `Get-ChildItem -Recurse -Include *.sqlite,*.db,*.b64` finds nothing.
* There is no other copy on the phone: the databases of the app are
  `radio_droid_database` and `migration_test.db`.

**The result: the 226 rows are not recoverable. They existed only in the
database of the phone, and the pruning of the app threw them away before
any copy was made. The report says so plainly instead of pretending that a
repair is possible.**

### 3.2 The schedule that the tools reported on the phone

**The claim.** A schedule of the recording was left on the phone: the
station "Phish Radio", every day at 02:07, two minutes long, armed, with
the result "incomplete". It fired at 02:07 on the 4th of November, while
nobody was watching.

**What the phone holds.** The database of the phone holds **no schedule at
all**:

```
python scripts/db-state.py
   scheduled_recordings       0
```

**Where the row came from.** The tool that reads the database of the phone
(`scripts/db-state.py`) pulled the write ahead log of an earlier run out of
its folder of the copy and never wrote over it, because the log of the
phone was empty. SQLite applies the frames of the log that lies next to a
database to that database, so the log of the run of the 3rd of November was
applied to the file of the 4th of November, and the schedule that had been
deleted came back:

```
the log in the folder of the copy: 416152 bytes, 2026-11-04 02:10:01
the log of the phone:              0 bytes
```

The alarm of the system shows that the schedule really did fire at 02:07 on
the 4th of November and that it was armed again at 02:10 — so the schedule
existed then, and was removed later.

**The fix.** The tool empties its folder before every run and writes the log
of the phone even when that log is empty. The table of the history is also
named as it is called in the database (`track_history`), so that the number
of the rows of the history of the user is shown.

**The result: the schedule does not exist on the phone. The row that the
tools reported was an artefact of the tools. The three ways in which a
recording can begin without the user is closed in the code (§4) all the
same, because they are ways of the code and not of the tools.**

---

## 4. The reliability of the recording of a schedule

Three defects of the code could make a recording of a schedule fail
silently. All three are closed, and all three are in the layer that the
tests do not reach, so the decision of each of them was put into a class of
its own without Android.

### 4.1 The flag that never came back

`inProgress` was written when the recording began and cleared when it
ended. Nothing cleared it when the service of the recording was killed, so
every schedule of the user was put back every five minutes and never
recorded again, and the screen said "put back" for ever.

* `recording/schedule/ScheduledRecordingDao.java` — the new statement
  `clearTheFlagsOfTheRecordingsThatDoNotRun()`
* `recording/schedule/ScheduledRecordingRepository.java` — the way to call it
* `RadioDroidApp.java` — the call when the app starts
* `BootReceiver.java` — the call when the phone was started and when the
  time of the phone changed

A recording that runs keeps the process of the app alive, so at those
moments no recording of a schedule can run, and the flag is stale.

### 4.2 The recording that died with the service

The service returned `START_STICKY` and promised in its own documentation
that the recording would go on when the system starts it again. A sticky
restart brings no intent back, so the service gave up at
`ScheduledRecordingService.java:168` and the recording died.

* `recording/schedule/ScheduledRecordingService.java` — the service asks now
  for `START_REDELIVER_INTENT` and takes the recording up where it stopped
* `recording/schedule/RecordingRunTiming.java` — the arithmetic of the time
  that is left, without Android, in a unit test

### 4.3 The recording that the system refused

Android 12 and later do not let the app start a service in the background.
The only alarms that are allowed to do it are the exact ones and the ones
of the alarm clock of the system. The app fell back to
`setAndAllowWhileIdle`, which is not one of them, and the exception was
swallowed by the `catch (Exception)` of the receiver.

* `recording/schedule/RecordingScheduleManager.java` — the app uses
  `setAlarmClock` now, the same way that the alarm clock of the app does
  (`alarm/RadioAlarmManager.java:231`)
* `recording/schedule/ScheduledRecordingService.java` — the start of the
  service is guarded, and a recording that the system refuses is written
  into the schedule as a failure instead of being lost without a word

`SCHEDULE_EXACT_ALARM` was **not** added: the audit of the forks
(`validation/radiodroid-audit/FORK_COMPARISON.md:172`) chose `USE_EXACT_ALARM`
on purpose, because the app is a radio alarm clock and `SCHEDULE_EXACT_ALARM`
is a right that the user has to grant.

### 4.4 What the user sees

* `ScheduleResult.CANCELLED` — a recording that the user stops with the
  button of the notification was reported as made.
* `lastRecordingName` — the name of the file of the recording is kept in the
  schedule, so that the file of a show can be found again. The field was
  in the schema since the version 5 and was never written.
* The name that the user gave to the programme is in the name of the file
  (`recording/RecordingFileNaming.java`, `recording/RecordingsManager.java`).
* The screen says that a recording runs at the moment
  (`FragmentScheduledRecordings.java`).

---

## 5. The tools of the checks

The tools of the workspace write into the app of the phone, so a mistake of
a tool is a loss of the data of the user. They are changed in three ways.

### 5.1 No file of the app is written in place any more

`scripts/device_io.py` is the one place where the files of the app are read
and written. Every write goes into a temporary name that carries the
number of the process and a random number, is read back and compared with
the original, and is then renamed into place.

### 5.2 The backup is never a scratch space any more

`scripts/verify-backup.py` copies the backup out of the phone, proves that
the copy is the same file with the size and with the hash, and writes it
into a place outside the app and outside the repository, because the cache
of the app is disposable.

The state of the backup on the 4th of November, before and after every run
of this phase:

```
the file cache/db.b64 of the phone
    the size:    305989 bytes
    the sha256:  c6c7c1f2f37a58e016f8d3288ae895a2eb1fd6a65a2a682dfc060422bf7ed783
```

The copy is in `C:\Users\grego\RadioDroid-backups\db.b64` and
`C:\Users\grego\RadioDroid-backups\db.b64.sqlite`. The second file holds
the rows 1 to 115 of the history and 188 stations, and its integrity is
"ok".

### 5.3 The tools fail loudly

Two of the tools did not work at all: `push-db.py` and
`remove-test-stations.py` stopped with an `AttributeError`, because they
read the result of a call as if it were an object and as if it were a
string. Both work now, and both have a dry run that shows what they would
do and writes nothing.

The rows of the history were taken out by the tool of the repair of the
history only by the identifier of their station. A station without an
identifier cannot be told apart from the rows of the user, and a statement
that matches on an empty identifier would take every row without an
identifier away. The tool refuses such a station now and writes nothing.

### 5.4 The song of the test server lasts three minutes

The server of the test changed the name of the song in every block of
metadata, and a block of metadata comes every second. The name changes now
every `SONG_SECONDS` seconds, three minutes by default, and the length can
be given with `--song-seconds` or with the environment variable
`STREAM_SONG_SECONDS`. The server says at its start how often the song
changes and how many rows a check of seventeen minutes writes.

### 5.5 The commands

```
python -m py_compile scripts/*.py                -> exit 0 for every file
python scripts/push-db.py --help                  -> exit 0
python scripts/remove-test-stations.py --dry-run "There Is No Such Station"   -> exit 1
python scripts/repair-history-from-backup.py --dry-run --station "There Is No Such Station" -> exit 1
python scripts/verify-backup.py --expect-sha256 c6c7c1f2f37a58e016f8d3288ae895a2eb1fd6a65a2a682dfc060422bf7ed783
python scripts/db-state.py
```

---

## 6. The database of the checks

### 6.1 The app works in a second file when the checks run

`database/DatabaseSelection.java` holds the decision, without Android, so
that it can be checked in a unit test. The app works in
`radio_droid_database_check` when the marker
`files/the_database_of_the_checks` is there, and in
`radio_droid_database` otherwise. The name of the file of the user does not
change, so an upgrade of the app never leaves the data of the user behind.

A check of the workspace can therefore never write into the data of the
user, and the damage that the pruning of the history did on the 3rd of
November cannot happen any more.

### 6.2 The history of the schedules

The schedule keeps only what happened the last time. The version 6 of the
database has the table `scheduled_recording_runs`, and every firing is
written into it. The migration 5 to 6 adds the table and touches nothing
else.

### 6.3 The tests of the migration

| the test | what it holds | where |
|---|---|---|
| `MigrationChainTest` | The chain of the whole migration: the schema of the version 1 is built out of the schema that the room exported, every migration of the app is run on it in a real SQLite, and the result is compared with the schema that the room exported for the version 6 — with the rows of the user in it. The file is closed and opened again. | `app/src/test/` |
| `MigrationTest` (on the phone) | The same chain, and the upgraded file is opened with the room itself. | `app/src/androidTest/` |
| `MigrationSchemaTest` | The statement of the migration and the statement of the schema of the room, held together. | `app/src/test/` |

The commands and the results are in §9.

---

## 7. The migration on the database of the user, before the build is put on the phone

`scripts/dry-run-migration.py` takes the database of the phone out of the
phone — read only, the phone is never written to — applies the statements of
the migration of the app to the copy, and compares the copy with the schema
that the room exported for the version 6.

```
python scripts/dry-run-migration.py
the version of the schema of the phone: 5
the rows of the user before the migration: {'track_history': 118, 'stations': 2309,
    'station_folders': 52, 'scheduled_recordings': 0}
== the migration 5 -> 6 ==
   CREATE TABLE IF NOT EXISTS `scheduled_recording_runs` (...)
the rows of the user after the migration:  {'track_history': 118, 'stations': 2309,
    'station_folders': 52, 'scheduled_recordings': 0, 'scheduled_recording_runs': 0}
THE MIGRATION LEAVES BEHIND THE SCHEMA THAT ROOM EXPECTS,
AND THE ROWS OF THE USER ARE ALL STILL THERE.
The build can be put on the phone.
```

This is the gate of the task: the build may go on the phone only after the
migration and the tests of the data have passed. They had passed when this
command was run.

---

## 8. The songs of a recording

The capture of a scheduled recording reads the metadata of the station and
the service used to throw it away. The user had a recording of two hours and
no way of finding the song that played at a place of it.

The service keeps the songs now, with the moment at which each of them
begins, and writes the list into a file of its own next to the recording
when the recording ends.

| where | what |
|---|---|
| `recording/RecordingTimeline.java` | the list of the songs and the writing of it, without Android, so that it is checked in a unit test |
| `recording/RecordingStorage.java` | `writeASideCarFile()` — the file goes through the media of the system like every other file of the app |
| `recording/schedule/ScheduledRecordingService.java` | the collection of the songs while the recording runs, and the writing of the list when it ends |
| `recording/RecordingsManager.java` | the list of the recordings shows the files of sound only — the list of the songs is not a recording |

The station says the name of the song again and again, in every block of
the metadata. Only the change of the name is a new song, and the timeline
keeps one row per song. The first song begins at the beginning of the
recording, even when the station says its name a little later.

The file is a **cue sheet**, the format that a player that knows the songs
of a file understands:

```
REM GENRE RadioDroid
FILE "Show (2026-11-04_02-07-00).mp3" WAVE
  TRACK 01 AUDIO
    TITLE "Money"
    PERFORMER "Pink Floyd"
    INDEX 01 00:00:00
```

**What is not done:** the screen of the app does not show the list, the
timeline is not aligned against the beginning of the stream, and the songs
are not written into the tags of the file.

---

## 9. The state of the user on the phone

```
the rows of the user:  stations 2309, station_folders 52, track_history 118
the recordings of the user in /sdcard/Recordings: 18 files
the preferences: untouched
the backup in the cache of the app: 305989 bytes,
    sha256 c6c7c1f2f37a58e016f8d3288ae895a2eb1fd6a65a2a682dfc060422bf7ed783
```

---

## 10. The tests of the screen on the phone were broken before this phase

The tests of the screen of the phone (`UIFavouritesFragmentTest`,
`UIHistoryFragmentTest`, `UILangTest`, `UIRotationTest`) clicked the entry
of the navigation with `onView(withId(R.id.nav_item_starred))`. The
modernisation of the interface gave the app a **bar at the bottom** that
carries the same entries as the drawer of the navigation, so the name of an
entry is in the screen twice and the click is not a click any more:

```
androidx.test.espresso.AmbiguousViewMatcherException:
'view.getId() is <2131362382/net.programmierecke.radiodroid2:id/nav_item_starred>'
matches 2 views in the hierarchy:
- [1] BottomNavigationItemView{id=2131362382, res-name=nav_item_starred, ...}
- [2] NavigationMenuItemView{id=2131362382, res-name=nav_item_starred, ...}
```

The defect is **not** from this phase: the bar at the bottom came with the
modernisation of the interface, and the commits of this phase do not touch
the navigation at all:

```
git diff --name-only 151d2f95 HEAD | grep -E 'layout|navigation|nav_'
  (nothing)
```

The clicks now name the **first** view that carries the name, with the
matcher that the same tests already use for the list of the stations
(`FirstViewMatcher.firstView()`). The four files are changed, and the
imports that the change needs are added.

**Two more things that the tests of the screen need, and that are not
defects of the app:**

1. **The screen of the phone has to be on.** The phone was dozing when the
   suite ran the first time, and every test of the screen failed with
   `NoActivityResumedException: No activities in stage RESUMED`. The phone
   was woken and the lock taken off, and the tests run.
2. **The tests of the screen need the stations of the user.** They write 20
   stations of the test into the favourites and into the history of the app
   — and `TestUtils.populateFavourites()` begins with
   `favouriteManager.clear()` and `populateHistory()` with
   `historyManager.clear()`. **A run of these tests against the database of
   the user wipes the favourites and the history of the user.** That is the
   same class of accident as the one of the 3rd of November, and it is in
   the tests of the app.

The second point is why the suite was run in two steps: first in the
database of the checks, where nothing of the user can be touched, and then
against the database of the user with a **verified copy of it taken before
the run** (§11).

---

## 11. The commands and the results

_(filled in at the end of the phase)_
