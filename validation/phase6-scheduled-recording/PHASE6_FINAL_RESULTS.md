# Phase 6 — The final results

Date: 2026-11-04
Fork: `radiodroid-modern`, branch `feature/phase6-scheduled-recording`
Commits of the phase: `9246f3b5`, `a3f3329b`, `0a8137b6`
Commits of the workspace: `1a6ac04`, `80f0f2e`

The detailed report with the commands and the results is in
[`RESULTS.md`](RESULTS.md). This page is the index and the honest table of
what is done and what is not.

---

## 1. The state of the task, part by part

| the part | the state | where it is proved |
|---|---|---|
| **The migration of the version 4 to the version 5** | **done** — the statement of the migration, the schema of the room and the entity are the same, and the database of the phone carries the schema that the room expects | `RESULTS.md` §2 |
| **The real Room migration test** | **done** — a test of the whole chain in a real SQLite, and a test on the phone that opens the upgraded file with the room itself | `RESULTS.md` §6.3, §9 |
| **The 226 rows of the history** | **closed — and not recoverable.** The rows existed only in the database of the phone. The backup holds the rows 1 to 115 and nothing more, and there is no copy in the workspace. The report says so instead of pretending that a repair is possible | `RESULTS.md` §3.1 |
| **The synthetic history in the database of the user** | **done** — the app works in a second file when the checks run, the song of the test server lasts three minutes, and the tools write atomically and fail loudly | `RESULTS.md` §5, §6.1 |
| **The backup that was used as scratch** | **done** — the backup is verified and copied out of the phone into a place outside the app and outside the repository, and no tool writes into it any more | `RESULTS.md` §5.2 |
| **The right branch** | **done** — the commits are on `feature/phase6-scheduled-recording` | `git log` |
| **A scheduled recording that begins without the user** | **done in the code** — three ways of it are closed. The schedule that the tools reported on the phone never existed; it was an artefact of the tools | `RESULTS.md` §3.2, §4 |
| **The recording of a schedule: the recurrence, the padding, the editor, the conflict policy** | **done** — they were already in the tree and are checked by the tests | `RESULTS.md` §4 |
| **The Android reliability** | **done** — the exact alarm, the alarm of the alarm clock as the way out of the background limit of Android 12, the restart of the service, the stale flag, the boot | `RESULTS.md` §4 |
| **The history of the firings** | **done in the database** (the table of the version 6), **not yet on the screen** | `RESULTS.md` §4.4 |
| **The metadata timeline of a recording** | **done** — the service keeps the songs and the moment at which each of them begins, and writes the list next to the recording as a cue sheet. The alignment against a reference and the list on the screen are not done | §3.1 |
| **The library UI showing the track structure of a recording** | **not done** — the list is in a file next to the recording, and the screen of the recordings does not show it | §3.1 |
| **The export of the timeline** | **done** — the list is a cue sheet, the format that every player that knows the songs of a file understands | §3.1 |
| **The discovery of the metadata** | **the framework is in the tree** (`station/live/metadata/discovery/`), the Ibero target is **not** verified in this phase | §3 below |
| **The regression** | **done** — 1449 tests of the machine and the whole suite of the phone | §9 |
| **The build of the release** | **done** — the free and the play flavour are built and installed on the phone | §9 |

---

## 2. What was measured on the phone

The phone of the user (`ZD222N4S4K`, a moto g power 5G 2024, Android 15)
was used in one turn, and the turn was announced before it started.

| the measurement | the result |
|---|---|
| The certificate of the build and the certificate of the installed build | the same: `6b30c5dafd271f57407ab383ec098d3c523e79e9ba4b1b6c80a462bcd3de12cd` |
| The migration of the version 5 to the version 6, on a copy of the database of the user, before the build was put on the phone | the schema of the room is left behind, and the 118 rows of the history, the 2309 stations and the 52 folders are all still there |
| The test of the migration on the phone, with the app in the database of the checks | **8 tests, all green.** The database of the user was **not** touched by the test: it stayed at the version 5 with the same rows |
| The migration of the version 5 to the version 6 on the database of the user | **done.** The version is 6, the integrity is "ok", the identity of the room is `7e15df5b9b010b8e8dd5b0c78c165509` — the one of the new version — and the rows of the user are 2309 / 52 / 118, the same as before |
| The backup in the cache of the app, before and after | 305989 bytes, sha256 `c6c7c1f2f37a58e016f8d3288ae895a2eb1fd6a65a2a682dfc060422bf7ed783` — the same before and after |
| The preferences of the user | untouched: `net.programmierecke.radiodroid2_preferences.xml`, 1146408 bytes, of 02:07, before the turn |
| The recordings of the user | 18 files in `/sdcard/Recordings`, untouched |
| The state that is left behind | the app is stopped, the tunnel is at 8099 → 8099, the marker of the checks is taken away, the database of the checks is taken away, the settings of the user are untouched |

---

## 3. The gaps that are left, honestly

### 3.1 The recording has a list of the songs, but the screen does not show it

While a scheduled recording runs, the service keeps the songs that the
station sends and the moment at which each of them begins. When the
recording ends, the list is written into a file of its own next to the
recording, as a **cue sheet** — the format that a player that knows the
songs of a file understands. The file of the recording stays as it is, and
the songs are in a file beside it.

The list itself is in `recording/RecordingTimeline.java`, a class without
Android, so that it is checked in a unit test: the songs that are added and
the ones that are not (the station repeats the name of the song in every
block of the metadata), the moment of the first song, and the two ways in
which a moment is written.

**What is still missing:**

* the screen of the recordings does not show the list, and the screen of the
  schedules does not show it either — the list is in the file;
* the timeline is **not aligned against a reference**. The alignment needs
  the beginning of the recording to be known to the millisecond, and the
  beginning of the stream is not known: the capture opens the connection and
  the first bytes arrive some time later. The pieces of the alignment are in
  the tree (`ExternalTimelineAligner`, `ExternalTimingVerifier`,
  `AudioSongBoundaryDetector`) and they are not wired to the recording;
* the songs of the recording are not written into the tags of the file, so a
  player that does not read a cue sheet shows the length of the recording as
  0 until the media of the phone is scanned again;
* a station that sends no name gives a recording without a cue sheet — there
  is nothing to write, and that is not a fault of the recording.

### 3.2 The Ibero target is not verified in this phase

The framework of the discovery of the metadata is in the tree, with its
providers, its parsers, its security rules and its register. The evidence of
the Ibero stations is in
`validation/generalized-discovery/RESULTS.md` and in the files of that
folder. This phase did not measure it again, and it does not claim a new
measurement.

### 3.3 The screen of the schedules shows no list of the firings

The table of the history of the firings is there and every firing is
written into it. The screen of the schedules shows only what happened the
last time. The list is a screen of its own and it is not built.

### 3.4 The lint of the build crashes, and it crashed before this phase

The lint of the build ends with an error of the tool itself:

```
Consider calling ReplaceStringBuilder#range() to set a larger range on
    at com.android.build.gradle.internal.lint.AndroidLintWorkAction.invokeLintMainRunMethod(AndroidLintWorkAction.kt:103)
```

The **analysis** of the lint finishes before the crash and reports
**0 errors, 924 warnings, 1 hint**. The crash was checked on the tree
without the changes of this phase, in a worktree of its own, and it happens
there in exactly the same way. It is therefore a defect of the toolchain of
this machine and not something that this phase has caused.

The claim of this phase is therefore: **the lint finds no error** — and not
"the lint is green".

### 3.5 The recording is not written with the tags of the song

The file of a recording carries the name of the programme and the time. The
artist and the title of the song are not written into the tags of the file,
and the length is not written into the library of the media. A player other
than RadioDroid can therefore show the length as 0 until the media of the
phone is scanned again.

### 3.6 The recording has no wake lock

A recording that lasts hours runs in a service in the foreground, but
nothing keeps the processor of the phone awake. A phone that is in deep
sleep can therefore make a gap in the recording, and a gap is reported as
"the last recording has a gap". The effect was **not measured** on the
phone in this phase.

---

## 4. The claim of the phase in one paragraph

The data of the user is safe again: the checks of the workspace work in a
database of their own, the tools of the checks write atomically and fail
loudly, the backup of the tables of the user is verified and kept outside
the phone, and the migration of the version 5 to the version 6 has run on
the database of the phone with every row of the user still in it. The
recording of a schedule no longer dies silently in the three ways that it
could, the user sees what came of it, and the recording carries the list of
the songs that play in it. The 226 rows of the history that were lost on
the 3rd of November are not recoverable, and the report says so. The largest
thing that is still missing is the list of the songs on the screen of the
app, and the alignment of that list against the beginning of the stream.
