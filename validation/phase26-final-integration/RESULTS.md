# Phase 26 — The final integration of the recording phase and the reliability phase (2026-11-03 / 2026-11-04) ✅

This phase did three things and no new feature:

1. it merged the branch of the recording and the branch of the reliability
   into one tree and checked that the code of the tree is the code that was
   measured on the phone,
2. it built the tree and ran the whole suite of the tests on it,
3. it measured on the phone what the fourth phase could not measure: the
   pre recording of a setting of ten seconds, without a pause in the middle
   of the measurement.

It also checked the recording and the metadata of a stream together, and it
repaired the table of the history of the user, which the app had pruned
because a station of the test writes a row of the history every second.

The report with the numbers and the commands is in the workspace:

    ../../validation/phase26-final-integration/RESULTS.md

## The merge

| | |
|---|---|
| the branch of the integration | `integration/phase4-phase5-2026-11-03` |
| the commit of the merge | `1e7c7a5a8e5c8a66d91ee6d6ae975f83d4eb070a` |
| the parents | `e29f4b93` (the branch of the recording) and `3d942d44` (the branch of the reliability) |
| the tree | `1e0c90c666f4520f9b85beb3fc1343ea546d70e7` |
| the tree of `app/` | `d369c768b8608bd1ea84082e49129597ef774eb9` |

The tree of `app/` of the merge is the tree of `app/` of the reference tree
`558fe66d`, the tree that was measured on the phone in the windows of the
3rd of November:

    git rev-parse '558fe66d:app'        ->  d369c768b8608bd1ea84082e49129597ef774eb9
    git rev-parse '1e7c7a5a:app'        ->  d369c768b8608bd1ea84082e49129597ef774eb9

The only conflict of the merge was the tracker of the product, and it was
resolved as the union of the two phase sections, so that neither phase
loses a line of its own record.

The reference tree `558fe66d` is a prototype on a line of its own: its
parent `c6114f32` has no parent, and it is the ancestor of neither branch.
So the identity between the prototype and the merge is the identity of the
**tree**, not of the history.

## The build

    BUILD SUCCESSFUL in 59 s
    168 suites, 1 401 tests, 0 failures, 0 errors, 3 skipped
    the lint: 920 issues, 0 errors

The packages carry the commit of the merge: the free package
`fba881c65c2b53c4d4af352fed2b7b6b9e2ce3a3c3247bf950562bd8708bbb3a` and the
play package `a7f021182e898d3d457e5c051a858b3fa450fb5c21e7e71c1aa22a5619326c4d`.
The `base.apk` of the package on the phone has the sha256 of the free
package, and the resource `GIT_HASH` of the app says `1e7c7a5a`.

## What is in this folder

| the folder | what it holds |
|---|---|
| `build-logs/` | the log of the clean build, of the tests, of the lint and of the two packages |
| `device-check/` | the broad sweep of the screens of the app and the pictures of them |
| `prerecord-ab/` | the A/B of the pre recording: the settings of 0, 10 and 20 seconds, the files of the recordings, the samples of the size of the files that the phone took, and the log of the app of every run |
| `metadata-sources/`, `metadata-sources-2/` | the three stations that show where the metadata of a song comes from; the second run is the one with the tool that tells the lines of a station apart by their time |
| `recording-metadata/` | the recording of a real station of the internet |
| `recording-metadata-icy/`, `-icy-2/`, `-icy-3/` | the recording of a stream whose metadata changes every second: the first run with the mock that broke the frames, the second with the mock that is right, the third the run that ended with every check green |
| `switch/`, `audio-focus/`, `recovery/` | the change of the station, the focus of the audio and the recovery after an interruption |
| `device-state/` | the copy of the file of the preferences and the fingerprint of the data of the user before and after |

## The tools that this phase added to the workspace

| the tool | what it does |
|---|---|
| `scripts/prerecord-ab.py` | the A/B of the pre recording, with the size of the file of the recording read by the phone itself, so that the measurement does not read the screen and does not pause the playback |
| `scripts/recording-metadata-check.py` | the recording of a stream whose metadata changes while the recording runs |
| `scripts/metadata-sources-check.py` | the source of the metadata of three stations of the user |
| `scripts/stream-server-changing-metadata.py` | a copy of the stream server whose metadata changes every second, on a port of its own, so that the server of the workspace is not touched |
| `scripts/add-station.py` | adds a station through the screen of the app |
| `scripts/play-from-stations.py`, `scripts/play-by-search.py` | play a station of the lists of the app |
| `scripts/prefs-remove-list-entry.py` | takes one station out of the list of the favourites or of the list of the stations that were played last |
| `scripts/remove-test-stations.py` | takes the rows of a station of the test out of the database of the app |
| `scripts/repair-history-from-backup.py` | puts the rows of the backup of the cache back into the table of the history, after the app pruned them |
| `scripts/restore-from-head.py` | puts a file of the evidence back to the state of the last commit, when a tool of the workspace has written over it |
| `scripts/fix-line-endings.py` | puts the lines of the new files in the shape of the tree (CRLF) |

## The answer to the question of the fourth phase

The fourth phase measured about six seconds of extra material with a setting
of ten seconds, and the reading of the screen of the player - the screen of
the player never comes to rest, so the dump of it fails - paused the
playback, and the ring buffer was empty when the button of the recording was
pressed.

The measurement of this phase does not read the screen between the moment
the ring buffer is full and the moment the recording stops. The copy of the
ring buffer is measured in bytes, out of the jump of the size of the file of
the recording, and the bytes of the audio of a file of mpeg layer 3 at 128
kbit/s are known exactly:

| the setting | the copy | the audio of the copy |
|---|---|---|
| 0 s | 0 bytes | 0 ms |
| 10 s | 175 912 bytes | **11 019 ms** |
| 20 s | 320 673 bytes | **20 088 ms** |

**The setting of ten seconds puts between ten and eleven seconds in front of
the recording**, because the copy begins at the beginning of an audio segment
of the stream. The six seconds of the old measurement were the ring buffer
that the reading of the screen had emptied.

## The recording and the metadata together

The recording of a stream whose metadata changes every second holds whole
frames from the first byte to the last, the metadata of the stream is in no
part of the body of the file, the artist and the title stay two things, the
name of the station is in no field of the recording (`album=Recordings`), and
the metadata of the stream ran during the whole of the recording (108 lines
of the media session, 108 different songs).

## The data of the user

The stations, the favourites, the imported stations and the folders of the
user carry the digests of the beginning of the phase. The rows of the history
do not: the app prunes its table of the history at 1 000 rows, and the
station of the test wrote a row every second, so **226 rows of the user were
pushed out by the app**. 115 rows of them were put back out of the backup of
the 31st of October, and 226 rows are lost. The details are in the report of
the phase, §7.

No push and no pull request: the merge stays in this repository.
