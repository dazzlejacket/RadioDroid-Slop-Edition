# RadioDroid — Phase 5: the reliability of the playback and the car

The results of the phase that makes the playback of the app reliable during
long sessions, during the change of the station and in the car of the user.

* The date: the 1st of November 2026.
* The device: a Motorola moto g power 5G (2024), Android 15.
* The branch: `feature/phase5-playback-reliability`, on top of the commit
  `0209ef73` of the fork.
* The build: `RadioDroid-free-debug` and `RadioDroid-play-debug`, installed
  over the app that was on the phone with `adb install -r`, so that no data of
  the user was lost.

The full report with every measurement is in the workspace of the phases:
`validation/phase5-reliability/RADIO_RELIABILITY_RESULTS.md`.

---

## 1. The commits of the phase

| the commit | what it does |
|---|---|
| `d36e2dd2` | Keep the radio browser usable when its only mirror is down: a memory of the mirrors that did not answer, a bound of the attempts, the deduplication of the questions that run at the same time, and the answer of the last time during an outage. |
| `2224b9e6` | Close the stream that is left and stop the playback from starting twice: the ring buffer of the old stream is closed, a lookup that was overtaken does not open its station any more, and a loss of the focus for a moment does not throw the stream away. |
| `0a9b4c8b` | Let the car walk deeper into the folders of the user: a folder that holds folders was an empty page in the car. |
| `59a1f6c8` | Show that the stations of the user are reachable through the folders: the instrumented test walks the whole tree. |

## 2. The new rules, in plain Java

The rules of the phase live in classes without any Android dependency, so
that they can be checked in a unit test instead of being discovered on a
broken network or in a car.

| the class | the rule |
|---|---|
| `radiobrowser/MirrorCircuit` | The memory of the mirrors that did not answer: after two failures in a row a mirror is left alone, and the pause grows (30 s … 15 minutes). |
| `radiobrowser/RequestGate` | Two questions with the same key are answered by one question of the network. |
| `radiobrowser/DirectoryAccess` | The single place that decides which mirror is asked, how many mirrors are asked at most, and what the app shows when the directory cannot be reached. |
| `players/PlayRequestGate` | Every lookup of the link of a station gets a number; a lookup that was overtaken does not open its station any more. |
| `players/exoplayer/StreamContentType` | The type of a stream whose address does not tell one. |
| `service/AutoFolderContent` | What a folder of the user shows in the car: the folders inside of it first, then the stations. |

## 3. The tests

| the class | the cases |
|---|---|
| `radiobrowser/MirrorCircuitTest` | 9 |
| `radiobrowser/RequestGateTest` | 6 |
| `radiobrowser/DirectoryAccessTest` | 10 |
| `players/PlayRequestGateTest` | 5 |
| `players/exoplayer/StreamContentTypeTest` | 4 |
| `service/AutoFolderContentTest` | 7 |

The whole suite of the app:

```
classes=153 tests=1285 failures=0 errors=0 skipped=3
```

The instrumented test of the car is
`app/src/androidTest/java/net/programmierecke/radiodroid2/service/AutoBrowseTreeTest.java`
(5 cases). It is run **without** the test orchestrator, because the
orchestrator runs `pm clear` after every test and would have emptied the app
of the user:

```
adb shell am instrument -w -e preserveUserData true \
    -e class net.programmierecke.radiodroid2.service.AutoBrowseTreeTest \
    net.programmierecke.radiodroid2.test/net.programmierecke.radiodroid2.tests.CustomTestRunner
```

```
OK (5 tests)
```

## 4. What was measured on the phone

| the check | the result |
|---|---|
| the radio browser during an outage | one attempt for a question, the answer of the last time, and **zero** attempts after the second failure — the broken mirror is not hammered |
| the change of the station | one reader of the ring buffer before, during and after the change, none after the stop |
| the tree of the car | 5 tests, OK; 41 favourites with their images, 51 nodes of folders and 2286 stations through the folders |
| the data of the user | 2307 stations, 35 favourites, 2286 imported — the same before and after every run |

The numbers of the long sessions are in the workspace of the phases:
`validation/phase5-reliability/sessions/`.

## 5. What was not changed

* The retry budget of the reconnect controller (`ReconnectController`) is
  unchanged: it is owned by one place and it is covered by unit tests.
* The ring buffer of the rewind is unchanged: it is rebuilt when a stream is
  opened again, so the rewind is lost after a reconnect.
* The playback engine (ExoPlayer and the ring buffer) was not rewritten.
* The `applicationId` is unchanged, so the app of the user upgrades in place.
