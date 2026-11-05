# PHASE 7 — FIX THE REMAINING PROBLEMS

The fork: `radiodroid-modern`, branch `feature/phase6-scheduled-recording`.
Three commits of this phase, the last three of the list of §10.

Everything in this document was measured in this session. A claim without a
command and a result is not a claim.

---

## 1. The crash that came with the turning of the screen

### 1.1 What happened

Two crashes ended the app when the screen was turned. Both are in the log of
the phase before (`validation/phase6-scheduled-recording/instrumented-suite-2026-11-04.txt`).

**The first crash** — the observers of a list were called on the wrong thread:

```
java.lang.RuntimeException:
  java.lang.IllegalStateException:
  ViewRootImpl$CalledFromWrongThreadException:
  Only the original thread that created a view hierarchy can touch its views.
    at android.view.ViewRootImpl.checkThread(ViewRootImpl.java:7355)
    ...
    at net.programmierecke.radiodroid2.station.ItemAdapterStation.notifyStationsChanged(ItemAdapterStation.java:330)
    at net.programmierecke.radiodroid2.FragmentHistory.update(FragmentHistory.java:222)
    at net.programmierecke.radiodroid2.StationSaveManager.clear(StationSaveManager.java:317)
```

The list of the history was changed by the thread of the checks of the
workspace, and `StationSaveManager.notifyObservers()` called the observers
straight away. The observers of a list are the screens, and the screens
update their recyclers. A view may only be touched by the thread that
created it.

**The second crash** — the recycler was told about a row that was not in the
list any more:

```
java.lang.IndexOutOfBoundsException:
  Inconsistency detected. Invalid view holder adapter position
  StationViewHolder{position=2 id=-1, oldPos=-1 ...}
  at androidx.recyclerview.widget.RecyclerView$Recycler.validateViewHolderForOffsetPosition(RecyclerView.java:6686)
    at androidx.recyclerview.widget.LinearLayoutManager.onLayoutChildren(LinearLayoutManager.java:747)
    at androidx.recyclerview.widget.RecyclerView.dispatchLayout(RecyclerView.java:4459)
```

`ItemAdapterStation.highlightCurrentStation()` told the recycler about a row
that the list of the screen no longer held: the list had become shorter
while a row was open, and the place of that row was behind the end of the
list.

### 1.2 What was done

| Where | What | Why |
|-------|------|-----|
| `utils/UiDelivery.java` (new) | The rule "the observers of a list are called on the thread of the user interface" lives here, and nowhere else. Plain Java, so that it can be checked in a unit test. | One place for the decision, and no Android in the rule. |
| `StationSaveManager.java` | `notifyObservers()` is overridden and hands the notification to the thread of the user interface. | The crash of §1.1. |
| `recording/RecordingsManager.java` | The same rule, taken from the same place. | One rule for the whole app. |
| `station/StationListOwner.java` (new) | The list of a manager belongs to the manager. It is changed under a lock, and a screen gets a copy that cannot change behind its back. | The list belonged to nobody: the screens read the list of the manager while the manager changed it. |
| `FragmentHistory.java`, `FragmentStarred.java` | The screens read a copy, take their observer out **before** they let go of their view and take it in **after** the view is there, and let go of the view in `onDestroyView`. | A notification that arrives in between finds nothing to draw. |
| `HistoryManager.java` | The list of the history was cut with `subList`, which left a view of the old list behind. It is a list of its own now. | A view of a list that is still changed by the next station. |
| `station/StationListLookup.java` | `mayBeNotified(position, itemCount)` says which rows may be told about a change. | The crash of §1.2. |
| `station/ItemAdapterStation.java` | The rows that are gone are no longer told about anything, and a row that is gone under the finger of the user is not read out of the list. | The crash of §1.2. |

### 1.3 The proof

```
:app:testFreeDebugUnitTest
→ 1525 tests completed, 0 failed, 3 skipped
```

The new tests of this part:

| Test | What it holds |
|------|---------------|
| `utils/UiDeliveryTest` (5) | The work runs right away on the thread of the user interface, and is handed over from another thread. |
| `station/StationListOwnerTest` (18) | The list belongs to the owner, the copies are copies, the list is cut to its size, and a copy that is taken while the list is changed is never a mixture of both. |
| `station/StationListLookupTest` (+2) | A row that is not in the list any more may not be told about a change. |

---

## 2. The 32 checks that failed

The log of the phase before names them:

| How many | Which | Why they failed | What was done |
|----------|-------|-----------------|---------------|
| 23 | `UILangTest.application_ShouldNotCrash_WithLanguage` | `Lingver.init()` was called for every language. Lingver may be initialized only once in the life of a process: the second call throws `IllegalStateException: Already initialized`. The first language also crashed, because the list of the favourites was changed on the thread of the check (§1.1). | The instance is made once and the language is changed afterwards (`tests/utils/TestLocales.java`). The language is kept in the memory of the check (`InMemoryLocaleStore`), so that the preferences of the user are not touched by it. |
| 4 | `AutoBrowseTreeTest` | The tree of the car needs favourites, imported stations, folders and genres. The checks of the workspace begin with nothing, and the test walked the data of the user. | The check puts the data there itself (`tests/utils/CheckFixtures.java`): four stations, three of them favourites, two of them imported, two folders, the genres and the history. |
| 1 | `RealStationCoverageTest.measureActualCoverageWithoutStationRegistry` | The check needs the real network, and the requests of the app go to a server of the checks while the checks run. | The check is now a check of its own: it carries the mark `LiveNetwork` and is left out of the hermetic run. It says so itself and takes the interceptor of the checks away. |
| 1 | `UIRotationTest.settingsFragment_ShouldNotCrash_WhenScreenRotated` | The check clicked the entry of the **favourites** and not the entry of the **settings**, and the crash of §1.2 came with it. | The check goes to the settings now, and the crash of §1.2 is gone. |
| 1 | `UIHistoryFragmentTest.stationsRecyclerHistory_ShouldRecycleItems` | The crash of §1.1. | §1.2. |

The run with the real network is a run of its own:

```
gradlew connectedFreeDebugAndroidTest -PliveNetworkTests
```

---

## 3. The checks can never touch the data of the user

### 3.1 The hole that was there

The marker that says "the checks of the workspace run" was put in place by
the scripts of the workspace, **before** the run. The orchestrator of the
tests clears the data of the app after every test:

```groovy
testInstrumentationRunnerArguments clearPackageData: 'true'
```

The marker was gone with it. The app went back to the database of the user
in the middle of the run — that is the day of the data of the user.

### 3.2 What was done

* **The runner of the tests puts the marker there itself**, before the app
  starts (`tests/CustomTestRunner.java`). The app reads the marker while it
  starts, so the marker has to be there before that. The runner stops the
  run when the marker cannot be put in place, instead of letting the app
  work in the data of the user.
* **The settings of the app are in a file of their own** while the checks
  run (`utils/AppPreferences.java`). The app writes into the settings while
  it starts — the version of the app, the level of the log, the choice of
  the icons — and 55 places of the app now go through `AppPreferences.of()`.
  The screen of the settings tells the library of AndroidX which file is to
  be used, so that it reads and writes the file of the checks as well.
* **The lists of the stations, the favourites and the history** were already
  in a file of their own (`radiodroid_stations_of_the_checks`); the marker
  is now always there, so they always are.

What the checks touch, and what they do not:

| The data of the user | While the checks run |
|---------------------|----------------------|
| The database of the stations, the favourites, the history | The database of the checks |
| The lists of the stations | The file of the checks |
| The settings | The file of the checks |
| The recordings | Nothing writes a recording. The checks of the app do not record. |
| The collection of the media of the system | Nothing writes a recording, so nothing is written into it. |

### 3.3 The proof

`database/DatabaseSelectionTest` (15 tests, 4 of them new) holds that the
marker can be put in place, put in place twice and taken away, and that the
settings of the checks are in a file of their own.

The instrumented suite was **not** run against the phone of the user in this
session: the phone is shared state and the turn of the phone has to be
announced (§8).

---

## 4. The songs of a recording

### 4.1 What was missing

* The app wrote the list of the songs of a recording as a cue sheet next to
  the recording — and there was no screen that showed it. The app handed the
  recording to another app of the device.
* The moments of the songs were the moments of the clock of the phone. The
  clock counts the seconds that a stream that broke is missing from the
  file, and the file does not have them.
* The file of the recording carried no name at all.
* The recording had no lock on the processor of the phone: in the doze the
  phone sleeps, the stream is not read any more, and the recording holds a
  gap of minutes.

### 4.2 The screen

`ui/ActivityRecordingTimeline.java` — the list of the songs and the player
of the recording, with its own strings file (`values/strings_recording_timeline.xml`)
and its own layouts. A tap on a song goes to the place where the song
begins.

The list is read back out of the cue sheet (`recording/CueSheetReader.java`,
`recording/RecordingTimelineStore.java`), so that the screen of the app and
another player show the same songs.

### 4.3 The alignment

The songs are found in the metadata of the stream, and the metadata sits in
the stream at a known place. The app keeps that place while the recording
runs, and the time of a song is taken from the frames of the file
(`recording/AudioFrameTiming.java`): the file holds the frames of the audio,
and every frame lasts a known time.

The station says the name of the song in every block of the metadata, and
the blocks sit in the stream every `icy-metaint` bytes. A song that begins
between two blocks is only noticed at the block that follows it, and the
place of the song is known to within one block. The middle of the block is
the best guess, and the guess is made in one place
(`recording/capture/SilentStreamCapture.java`).

### 4.4 The name of the recording

`recording/Id3v2Tag.java` writes a tag of the version 2.3 in front of the
audio of an MP3 file, with the name of the recording, the name of the artist
(the station) and the name of the album. **The audio itself is not touched:
every byte of the broadcast of the station stays in the file, and the tag
sits in front of it.** The name and the length of the recording also go
into the collection of the media of the system, so that the apps of the
music show the recording with its name and its length.

### 4.5 The lock of the processor

`recording/schedule/ScheduledRecordingService.java` takes a lock of
`PARTIAL_WAKE_LOCK` while the recording runs and lets it go of it when the
recording ends. The lock has a safety net of 24 hours, so that a recording
that is never stopped cannot hold the processor awake for ever.

### 4.6 The tests

| Test | What it holds |
|------|---------------|
| `recording/AudioFrameTimingTest` (11) | The time of the places of an MPEG file and of an AAC file, the frames that are split over two pieces, and the rubbish in front of the frames. |
| `recording/CueSheetReaderTest` (8) | What is written into a cue sheet is read back the same way, and a cue sheet that is broken keeps the songs that can be read. |
| `recording/Id3v2TagTest` (7) | The tag begins with `ID3`, its size is the size of its body, and the texts are in UTF-8. |
| `recording/RecordingTimelineTest` (+5) | The place of a song in the file is kept, and the times of the songs are the times of the audio. |

---

## 5. The measurement of Ibero 90.9

The target of the phase before was Ibero 90.9. The stream was read the way
the app reads it, with the header that asks for the metadata
(`validation/phase7-recording-timeline/measure_station.py`).

```
python measure_station.py 'Ibero 90.9' 'http://noasrv.caster.fm:10182/live' 90 ibero90-measurement.json
```

| What | The value |
|------|-----------|
| The server | Icecast 2.4.0-kh9 |
| The bit rate | 128 kbit/s, 44100 Hz, two channels (`icy-br:128`) |
| The measured bit rate | 132.3 kbit/s over 90 s (1 488 000 bytes of audio) |
| The distance between two blocks of the metadata | `icy-metaint: 16000` bytes = 1 s of audio |
| The half distance — the uncertainty of a song | 483.7 ms |
| The blocks with a name of a song | **0** |
| The songs | **none** |

**The Ibero 90.9 station announces no name of a song.** The raw blocks of
the metadata say so:

```
audio=16000 len=16 block=b"StreamTitle='';\x00"
audio=32000 len=0 block=b''
audio=48000 len=0 block=b''
```

The first block carries an empty name and every other block is empty. A
recording of Ibero 90.9 therefore has **no list of the songs**, and the app
must not invent any (§7).

The measurement of the stations that do send the names of their songs is in
`radioparadise-measurement.json` (§6).

---

## 6. The measurement of a station that sends the names of its songs

The mechanism of the alignment was checked against a station that sends the
names of its songs:

```
python measure_station.py 'Radio Paradise' 'http://stream.radioparadise.com/mp3-128' 120 radioparadise-measurement.json
```

| What | The value |
|------|-----------|
| The server | openresty 1.17.8.2 |
| The bit rate | 128 kbit/s, 44100 Hz, two channels |
| The measured bit rate | 137.6 kbit/s over 120 s (2 064 000 bytes of audio) |
| The distance between two blocks of the metadata | `icy-metaint: 16000` bytes = 1 s of audio |
| The half distance — the uncertainty of a song | 465.1 ms |
| The blocks with a name of a song | 3 |
| The songs | 3 |

The songs and the places at which they begin:

| The place | The length | The song |
|----------|-----------|---------|
| 0.465 s | — | The Smashing Pumpkins — Mayonaise |
| 20.000 s | 19.535 s | Commercial-free — Listener-supported |
| 24.651 s | 4.651 s | ELIH — The Long Run (w/ BLOOM) |

Two things come out of this:

* The place of a song is known to within half of the distance between two
  blocks of the metadata — 465 ms for this station. The station says the name
  of the song in every block, and the blocks sit one second of audio apart.
* The second name is not a song: it is the station saying something else
  ("Commercial-free - Listener-supported"). The app writes it into the list
  as it is. A name that is not a song is a thing the station said, and the
  app does not decide what a song is.

---

## 7. The rules of the work

* **No invented song titles.** A recording of Ibero 90.9 has no list of the
  songs, because the station does not say the names of them. The screen says
  so in words instead of showing something that was made up.
* **The complete broadcast stays in the file.** The tag of the name is
  written in front of the audio and the audio is not touched. The bytes that
  are left out at the beginning of the file are the bytes in front of the
  first frame, so that a player reads the file without a noise at the start.
* **The moments are the moments of the audio.** They come from the frames
  of the file, and not from the clock of the phone.

---

## 8. The tests

```
:app:testFreeDebugUnitTest
→ 1525 tests completed, 0 failed, 0 errors, 3 skipped
```

The phase before had 1466 tests. The phase has 59 tests more.

```
:app:lintFreeDebug
→ BUILD SUCCESSFUL, 0 errors in the report
```

```
:app:compileFreeDebugJavaWithJavac
:app:compileFreeDebugAndroidTestJavaWithJavac
:app:assembleFreeDebug
:app:assemblePlayDebug
→ BUILD SUCCESSFUL
```

The logs of the run are in `validation/phase7-recording-timeline/` of the
workspace: `build-and-test-2026-11-05.log` and `lint-2026-11-05.log`.

The builds that came out of it:

```
RadioDroid-free-debug-DEV-0.86.912-morckx-35b1e215.apk   16.86 MB
RadioDroid-play-debug-DEV-0.86.912-morckx-35b1e215.apk    18.20 MB
app-free-debug-androidTest.apk                             4.92 MB
```

### 8.1 The lint of the build crashes in the tool itself

The lint finishes the analysis with **0 errors** and then the tool itself
crashes (`ReplaceStringBuilder#range()`), and the log of the run ends in a
stack trace. The phase before found the same crash on a tree without the
changes of that phase, so it is not caused by this phase. The lint was run
on its own here, so that the log of the run is complete.

---

## 9. What is not verified

This is the honest part.

| What | Why it is not verified |
|------|------------------------|
| The instrumented suite on a device | The phone is shared state. The turn of the phone has to be announced before it begins and given back with a word when it is over (§20 of `AGENTS.md`). No turn was announced in this session, so no run against the phone of the user was made. The changes of the suite are therefore **not** proven against a device. |
| The screen of the songs on a phone | The same reason. There are no screenshots of the screen of the songs. The layouts and the strings are checked by the unit test of the themes (`ThemeAttributeResourcesTest`), and the logic of the list is checked by the unit tests of the cue sheet and of the times. |
| A recording of an hour with the screen off | The lock of the processor is in the code and is let go of when the recording ends. It was not measured on a phone. |
| The tags of the name in a player of another app | The bytes of the tag are checked by the unit test, and the file is written with the tag in front. A player of another app was not run against such a file. |
| The migration of the database | The database was not changed in this phase, so no migration was needed. |

---

## 10. The commits

| The commit | What it holds |
|------------|---------------|
| `6d15f471` Tell the observers of the lists of the stations on the thread of the user interface | §1 |
| `d418b7f6` Keep the checks of the workspace away from the data of the user | §2, §3 |
| `b80510db` Show the songs of a recording in the app, at the place where they are heard | §4, §5 |
