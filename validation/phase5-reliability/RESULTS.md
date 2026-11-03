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
* The packages of the phase:
  `RadioDroid-free-debug-DEV-0.86.912-morckx-0051cee9.apk` and
  `RadioDroid-play-debug-DEV-0.86.912-morckx-0051cee9.apk`, in
  `validation/phase5-reliability/apk/` of the workspace of the phases. **The
  name of the file holds the commit of the code that is in it** (`0051cee9`),
  and not the tip of the branch: the build before it (`f649c77e`) was the
  build of the phase of the recording plus three log lines, and the commit
  `0051cee9` puts back the line ending that had been eaten between two
  statements of `RingBufferDataSource.java` — it compiles and the behaviour is
  not changed, but the source was not the source that was meant. The build is
  from scratch: 1,299 cases in 155 classes, 0 failures, and the lint with 0
  errors.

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
| `510e4e82` | The record of the phase. |
| `e3fb2472` | Keep the copy of the directory of the radio browser: the screen of the stations wrote an empty list over it and then wrote nothing, so the copy was lost. |
| `be54d7ec` | The correction of the record of the phase. |
| `bcc5d7e3` | The player notices a stream that it cannot play: a stream whose bytes arrive but cannot be decoded made the player go back to buffering 9 times a second, for ever. |
| `2bbac68e` | The detector of the loop is safe against the two threads that use it, and its list of the changes does not grow for the whole time of a stream. |
| `faae22a6` | The record of the phase. |
| `f8c230d5` | The number of the loops is kept over the whole session of the station. |
| `440d9238` | The limits of the rule come from the numbers that the phone measured, and the times that the output ran dry became a second sign of a stream that cannot be played. |
| `2450bf40` | The record of the phase: the rule was checked on the phone and it fired. |
| `21ff8a87` | The record of the phase. |
| `f649c77e` | Write down the life of the reader of a stream, so that the reader of the station that is left can be checked. |
| `a28e4554` | Write down that the reader of the station that is left was measured. |
| `f381ada5` | Write down that the rule was checked a third time with the build of the phone. |
| `6e473a24` | Write down that the threads are not the connections, and the proof of the broken stream. |
| `c2b28a0c` | Take up the sessions of the session of the recording in the record of the phase. |
| `04f50fae` | Give the rule the rate of the second measurement of the broken stream. |
| `620e2dec` | Write down the build from scratch and the eleventh case of the rule. |
| `6963f943` | Write down how long the app needs to notice that a stream is gone. |
| `7bde8495` | Write down the Xtream station with this build and the key of the preferences. |
| `5064657b` | Say what the numbers of the Xtream station cover, and not four unbroken minutes. |
| `c252ec15` | Say what the numbers of the Xtream station cover, and not four unbroken minutes. |
| `53bd25bb` | Measure the Xtream station for four unbroken minutes with the build of the phase. |
| `26d1c833` | Name the packages of the phase and what their name holds. |
| `7c3afde4` | Find out what the count of the underruns of a broken stream depends on. |
| `46bed2dc` | Correct the cause of the storm in the record of the phase. |
| `4fbafb83` | File the broken half of the A/B of the phase of the recording in the record. |
| `b5eb6a6b` | Correct what the file of the preferences proves in the status of the product. |
| `0051cee9` | Put back the line ending that was eaten between two statements. |

## 2. The new rules, in plain Java

The rules of the phase live in classes without any Android dependency, so
that they can be checked in a unit test instead of being discovered on a
broken network or in a car.

| the class | the rule |
|---|---|
| `radiobrowser/MirrorCircuit` | The memory of the mirrors that did not answer: after two failures in a row a mirror is left alone, and the pause grows (30 s … 15 minutes). |
| `radiobrowser/RequestGate` | Two questions with the same key are answered by one question of the network. |
| `radiobrowser/DirectoryAccess` | The single place that decides which mirror is asked, how many mirrors are asked at most, and what the app shows when the directory cannot be reached. |
| `radiobrowser/DirectoryList` | The copy of the directory of the radio browser is written in one go, so that it does not go through an empty list. |
| `players/PlayRequestGate` | Every lookup of the link of a station gets a number; a lookup that was overtaken does not open its station any more. |
| `players/exoplayer/StreamContentType` | The type of a stream whose address does not tell one. |
| `players/exoplayer/PlaybackLoopDetector` | Notices a stream that the player cannot play: the player goes back to buffering again and again, or the output runs dry again and again, because the bytes arrive but cannot be decoded. It only says that the stream has to be opened again; the attempt budget stays with the reconnect controller. |
| `service/AutoFolderContent` | What a folder of the user shows in the car: the folders inside of it first, then the stations. |

## 3. The tests

| the class | the cases |
|---|---|
| `radiobrowser/MirrorCircuitTest` | 9 |
| `radiobrowser/RequestGateTest` | 6 |
| `radiobrowser/DirectoryAccessTest` | 10 |
| `radiobrowser/DirectoryListTest` | 2 |
| `players/PlayRequestGateTest` | 5 |
| `players/exoplayer/StreamContentTypeTest` | 4 |
| `players/exoplayer/PlaybackLoopDetectorTest` | 11 |
| `service/AutoFolderContentTest` | 7 |

The whole suite of the app:

```
classes=155 tests=1299 failures=0 errors=0 skipped=3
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
| the tree that the merge would produce, on the phone | in the window of the session of the recording (the 3rd of November, from 11:38) the package of the merged build that was on the phone was used — the prototype of the session of the recording (`f22712e3`), which holds the **same code** as the tree `ca1be67e` of this phase (`git diff ca1be67e f22712e3 -- app/` is empty) — and **this phase installed nothing**. On SiriusXM Hits 1, a station that carries metadata blocks, the tree gives **10,278,712 bytes in 231.2 s (44.4 kB/s), 1 rebuffering event, 0 stalls, 0 errors, 0 reconnects, 0 jumps and 97 % of the wall clock rendered**, against 9,029,456 bytes in 240.2 s (37.6 kB/s) with the branch of this phase and 9,414,668 bytes in 240.2 s (39.2 kB/s) with the branch of the phase of the recording: the audio that the rule of the base throws away at every metadata block is kept. The two other stations were measured afterwards, in the window of 12:32 to 12:41 of the 3rd of November, with the prototype of the merge of the session of the recording (`558fe66d`, the tree of the merge with the repair of the buffer, sha256 `d3ed7574...`, byte for byte the package that was installed): **"Xtream Radio 1" gives 1 rebuffering event, 0 underruns, 0 reconnects, 0 jumps, 0 errors, 4,213,456 bytes and 96 % rendered with 1 reader** - and the log of the server holds one connection of 240 s for it - and **"Classic Rewind" gives 3 events, 26 errors, 1 reconnect that succeeded, 4,596,788 bytes and 94 % rendered**: the errors are the I/O of the internet host of that station, the app reconnected after 1,000 ms and carried on, as the build of the phase of the recording did on the same station. Evidence: `validation/phase5-reliability/merged-tree-check-2026-11-03/` |
| the rule of the base for the metadata of an icy stream | the claim of the phase of the recording (§1.11 of its report) is right: the rule of the base skips the bytes of a metadata block with `canSkip` without lowering the count of the bytes that are still to be skipped, so a read of the connection that ends inside a metadata block costs the stream the bytes of the **audio**. `validation/phase5-reliability/icy-rule-check/icy-rule-check.py` writes both rules out again in plain Python and cuts the same stream into pieces in 300 ways: **216 of the cuts lose bytes with the rule of the base, none with the rule of the stripper**. The rule of the base is in this branch as well — the merge brings the fix |
| the package that the phase delivers, on the phone | in the window of the session of the recording (the 3rd of November, 10:35 to 10:55) the package of the deliverable (`0051cee9`) was installed over the package that was on the phone (`adb install -r -d`, nothing uninstalled, nothing cleared), and the `base.apk` that was pulled off the phone is byte for byte the package of the deliverable (sha256 `dd1c21fe…`, installed at 10:37:03). With it: the reader of the station that is left behind behaves as the report says — **one** thread of the ring buffer while a station plays, **one** with **another number** after the change of the station, **none** after the stop — and the broken transport stream gives **88** rebuffering events (48,504 ms), **38** jumps of the position (the longest 8,310 ms), **5** reconnects that all succeeded, 0 errors, 0 stalls and **48 %** of the wall clock rendered (115,748 ms of 239,985 ms), with **4,214,584** bytes and **one** live reader at every one of the thirteen readings. The data of the user was the same before and after: 2,309 stations, 34 favourites, 2,286 imported, 323 rows of the history and the ten keys of the file of the preferences; the only difference in that file is the menu item that the app remembers as the last one. The check found a defect of the tool of the workspace as well: the drawer of the app has two layouts and the tool looked for the entries of the drawer by the id of one of them only — `scripts/ui.py` knows both now. Evidence: `validation/phase5-reliability/delivered-build-check-2026-11-03/` |
| the reader of the station that is left behind | measured again with the trace of the app and with a proxy that writes down every connection of the phone: **one** thread of the ring buffer while a station plays, **one** thread with **another number** after the change of the station (the reader of the old station is gone), **none** after the stop. The app releases the ring buffer, closes the connection and ends the reader in **7 ms**, before the next station is opened. The threads are not the connections: the session of the recording measured what is behind the counter of 2 in its own build on the 3rd of November at 06:52 — after a change of the station there are two threads of the ring buffer, the reader of the old station is still there 8 s and 45 s after the change and after the playback is stopped, and the old connection is not closed either (the server saw the requests of the old stream go on for 87 s after the change and after the stop); the same with two stations of the mock server, so the lookup of a link is not the cause, a change of the station is — there was never a second stream. The base has no thread of its own to close the connection (`git grep RadioRingBuffer 0209ef73 -- app/src/main/java` finds `RadioRingBufferReader` and nothing else), so in that build the 2 is **two readers** and not a reader with a closer |
| the nine stations, played a second time with the build of the session of the recording | the correction of the live path changes **only the byte counts**, and only where the stream carries metadata blocks: **+9.6 %** (Classic Rewind) and **+4.3 %** (SiriusXM Hits 1), **+0.0 % to +0.1 %** for Phish Radio, Exclusively Prince, KEXP and Melodia. The stalls (0), the rebuffering, the reconnects, the readers and the metadata do not change, so the column of the bytes is a lower bound exactly where it is written down |
| the broken transport stream, the same station and the same phone | the session of the recording played "Xtream Radio 1" twice on the same phone, for the same four minutes: **655** rebuffering events and **34** jumps of the position against the broken server, **1** event and **0** jumps against the repaired one, with the **same bytes** on the wire (4,213,456 and 4,215,712). The broken stream lost no byte, it **corrupted** them. The two halves were not played with the same build: the half that is in order is the stretch of 06:05:04 of the build of **this** phase (the three lines of the log of the reader are in it, and they are in no other branch), and the broken halves are the build of the session of the recording. The experiment was made a second time on the 3rd of November: **676** events and **1,264** underruns against the broken server, **1** event and **0** underruns against the server in order, the bytes of the broken half again **4,213,456**. And the broken half of the clean A/B of that phase gives **658** events, **1,214** underruns, **38** jumps of the position and **42 %** of the wall clock rendered, and the half in order **1** event, **0** underruns and **0** jumps with the same build (the evidence of that A/B is in `validation/phase4-recording/clean-ab-2026-11-03/`). And the second clean A/B of that phase, made with the half in order first, gives **663** events, **1,223** underruns, **39** jumps of the position and **41 %** of the wall clock rendered against the broken copy, and **1** event, 0 underruns, 0 jumps and **96 %** rendered against the stream in order, with the same build on both sides (the evidence of that A/B is in `validation/phase4-recording/clean-ab-2-2026-11-03/`). And a third time, with the build of the session of the recording on the phone and the script of this phase: **677** rebuffering events and **43 %** of the wall clock rendered, against **21** events in the **78 s** that the run of 06:13 had against the broken copy with the build of this phase — that run is a **mixed** run (the tunnel was switched to the server in order at 06:15:03), so its 78 % is the number of the mixture and not a measurement. **The count follows the build and not the script** (the rule of the loop of this phase spaces the opens out and the commit `2224b9e6` closes the connection of the stream that is left at once; the branch of the recording has neither - `PlaybackLoopDetector` is in this branch only), **and not the leftovers**: the phase of the recording measured the storm from the machine side and the reader thread stayed at **1** and the established connections at **3** for the whole run, with **0** reconnects - the storm is the extractor of the corrupted transport stream running dry again and again on the same stream (663 events, 42 % of the wall clock rendered), and the rule of the loop gives the build of this phase 102 events and 50 %. The cause is **not** the buffer of the time shift: with the spool of the time shift switched off (the setting 0 closes the spool, so that nothing is written) the storm of the build of the session of the recording is the same — **669** events against **663**. The storm is the behaviour of the **base**, and the phase of the recording has measured it: the base of the two branches (`0209ef73`) on the same phone and the same broken copy gives **654** events, 26,212 ms of buffering, **0** reconnects and **43 %** of the wall clock rendered — the same as the build of the recording phase, so the recording code adds nothing to the storm. The tree that the merge would produce (`9091e949`) gives **105** events, 5 reconnects, 25 times the rule of the loop and **50 %** rendered: the repair of the storm arrives with the merge, and the recording code does not get in the way of it. The build of the merge with the repair of the buffer (`558fe66d`) gives **99** events and **50 %** — the same kind of number, measured by the session of the recording in the window of 12:51 to 12:55 (`validation/phase4-recording/merged-storm-check-2026-11-03/`). The session of the recording measured the build of this phase a fourth time in the window of **09:08:09 — 09:12:48**: **111** rebuffering events, **1,045** underruns, **40** jumps of the position, **5** reconnects that all succeeded, **27** firings of the rule of the loop, 0 errors, 0 stalls and **50.4 %** of the wall clock rendered — and the traffic of the broken copy of that window is in their folder of the evidence (`validation/phase4-recording/loop-rule-check-2026-11-03/`), with **six** connections in it. The build is proved by the behaviour: the rule of the loop fired 27 times, and that message is in no other branch. What the difference between the two families of builds is, is not one line — the rule of the loop, the closing of the stream that is left, the gate of the request, the type of the content and the repair of the focus of the audio — **and the clean test below says which of the two changes of the branch is the one that counts on the path of the storm** |
| the clean test: the two changes of the branch, one line apart | two builds of the tip of the branch (`8bd4349e`), each with **one line changed** and each four minutes against the broken copy of the server on 8101, with the package of each pulled out of the phone and hashed before the run: the **rule of the loop off** gives **676** rebuffering events, 18,526 ms of buffering, **1,261** underruns, **36** jumps of the position, **0** reconnects, **0** times the rule of the loop and **43.1 %** of the wall clock rendered — the numbers of the base (654 events, 43 %), so the close of the socket, the gate of the request, the type of the content and the repair of the focus **do not** bound the storm; the **close of the socket off** gives **102** events, 48,183 ms of buffering, **1,009** underruns, **33** jumps, **5** reconnects that all succeeded, **26** times the rule of the loop and **49.6 %** rendered — the numbers of the tip itself (102 events, 31 jumps, 5 reconnects, 26 times the rule, 50 % rendered). The witnesses: the package on the phone hashed before each run (sha256 `f23db28c…` and `5a7dc17e…`), the log of the broken copy with **one** connection of 240 s for the first half and **six** for the second, and the lines of the log of the phone with the firings of the rule and not one line of `The connection of the stream is closed.` The third build has the rule **alone** — the release of the ring buffer before a new stream and the close of the socket both off — and gives **97** events, **1,071** underruns, **34** jumps, **5** reconnects, **30** times the rule of the loop and **51.0 %** rendered: the storm is bounded, a little better than the tip itself. So the rule of the loop alone bounds the storm, and the two clean-ups are worth their keep for the readers that stay behind and not for the storm: with them off the phone holds **6** live readers at the end instead of one and pulls **18,257,244** bytes off the wire in the same four minutes instead of 4,221,728. The counter that carries the gap is the event and the share of the wall clock and not the underruns: the three cells count 1,261, 1,009 and 1,071 underruns — a fifth apart, inside the band of 955 to 1,292 that the session of the recording read out of the runs of both phases (its claim 40) — while their events are 676, 102 and 97. Evidence: `validation/phase5-reliability/clean-separation-2026-11-03/` |
| the Xtream station with the build of this phase | the build `f649c77e` played "Xtream Radio 1" against the server in order for four unbroken minutes on the 3rd of November (07:05:30 to 07:09:40): **0** underruns, **1** rebuffering event of 2,567 ms, **0** jumps of the position, **0** errors, **0** reconnects, **0** stalls, **1** live reader and **4,215,712** bytes — the same bytes to the byte as the run of the phase of the recording against the repaired server. An earlier attempt of that run was cut short after 73 s by a stop that came from outside the app (the media session of the app received a stop); the source of the stop cannot be named - the log of the phone has rotated out of the buffer and the only witness left is the process - and the other session was **not** measuring at that moment, its reader check ended at 06:53:58; the app gave the reader up and closed the connection in 35 ms, and the run is kept as it was. Against the broken server the same build gives 162 underruns, 21 rebuffering events and 7 jumps in the **78 s** that the run of 06:13 had against it — that run is a **mixed** run, the tunnel was switched to the server in order at 06:15:03 — and the rule of the phase opens the stream again three times and recovers every time. The count of the symptom follows the **build** and not the script: with the build of the session of the recording the same broken stream gives 677 rebuffering events and renders 43 % of the wall clock, against **0.27 events a second** with the build of this phase (21 events in the 78 s of the broken part of the mixed run of 06:13, and 102 events in the four minutes of 08:31 — a sample of 78 seconds is not the rate of the build: the same build counts 0.43 events a second in a pure run of four minutes) — which opens the stream again three times, because the rule of the phase fires. The buffer of the time shift is **not** the cause: the spool writes 264 kB in every fifteen seconds, the rate of the stream itself, and with the spool switched off the storm of the other build is the same (669 events against 663). What it costs is **3,143 ms** of buffering in four minutes on the broken stream, and nothing that can be measured on a stream in order — a note for the merge, not a cause. The broken half was measured a second time against the copy of the broken server of the phase of the recording: **676** events, **1,264** underruns, **36** jumps and **4,213,456** bytes — the same bytes to the byte as the first measurement, so the broken stream loses no byte on the wire and corrupts them. The build that the phase delivers (`0051cee9`) played the same station the same way on the 3rd of November at 08:24: **0** underruns, **1** rebuffering event of 2,584 ms, **0** jumps of the position, **0** errors, **0** reconnects, **0** stalls, **1** live reader, **4,217,968** bytes and 231,806 ms of 240,258 ms rendered (**96 %**). Against the broken copy on 8101 the same build gave **102** events, **31** jumps, **5** reconnects and **50 %** rendered: the symptom of the broken stream **varies from run to run** (**21** events at 06:13, **102** at 08:31, with the bytes the same to the byte), while the build of the recording gave 663–677 events in four runs — the gap between the two builds is between **6** and **8** times (654/111 = 5.9, 677/88 = 7.7) and the numbers never touch each other. See §4.7 and §8.11 of the report |
| the merge of the day | `git merge-tree --write-tree feature/phase5-playback-reliability feature/metadata-pipeline-audit` moves no branch and changes no working tree: it writes the tree **`30aef73c`** and prints **one** conflict, the `PROJECT_STATUS.md` of the fork, and the five files of the code that it names beside it merge without a word of conflict. **`git diff 30aef73c 558fe66d -- app/` and `git diff ea50543b 558fe66d -- app/` are empty**: the merge that waits for the decision of the owner is byte for byte the code of the package that was measured on the phone in the window of 12:32 to 12:41. The hash of the tree moves with the tips of the branches — `30aef73c` at 13:31, `ea50543b` after the commit of 13:32 of the session of the recording — and the code of `app/` does not move with it. The tree **`9091e949`** is the reading of the morning, from before the repair of the buffer (the commit `0ac08143` of the session of the recording). Ten files were changed by both sides against the base `0209ef73`, and three of them carry the same blob in both branches — the radio browser of this phase, which the branch of the recording carries in its commit `97f1d263`. §4.9 of the report |
| the key `proxySettings` of the file of the preferences | **nothing of the user was lost**: the only copy of the file that ever held the key holds the dead proxy of the outage check of the phase (`{"host":"127.0.0.1","port":1,…}`), and the full copies of the preferences of the user (43 keys, 31.10.) never held it. A missing key means "no proxy" for the app: `ProxySettings.fromPreferences()` gives `null` for the empty string, and the app then talks to the network directly. The file on the phone holds **ten** keys. **The outage check of this phase wrote the file** (the dead proxy in and out again, on the 1st of November), so the sentence that nothing was written by the scripts of this phase was wrong — but what it wrote were the bytes the app had written: the bytes went into the phone through the stdin of the shell of adb, and its pty takes the CR away again on that way. The **pulls** through the shell were 13 bytes too big for a file of 13 lines, and that is why the sizes of the pulls that the report quotes are 13 bytes too big. The app writes the file itself whenever it saves a setting or the directory of the radio browser (on the 3rd of November at 03:55 and at 06:23), and every one of those writes moves the bytes of the file, so a sentence that said that the file "did not change afterwards" would be wrong. The read is with `exec-out` now and the writer is byte-exact; the measurement of the two ways is in `validation/phase5-reliability/prefs-pty-2026-11-03/`. What the hash of the evening proves is that the text of the file is the text of the copy of 01:35. See §7.7 of the report |
| the tree of the car | 5 tests, OK; 41 favourites with their images, 51 nodes of folders and 2286 stations through the folders |
| the data of the user | 2307 stations, 35 favourites, 2286 imported — the same before and after every run |
| the list of the favourites | the file of the preferences held **exactly one key** on the 1st of November (the copy of the directory of the radio browser): the favourites, the history and every setting of the user were gone from it. The list was put back (41 stations of the walk of the 1st of November plus one of the Phase 4 session); on the 3rd of November the list holds 40 stations and the database 34 |
| a station that carries a transport stream | the stream of the mock server of the checks loses **8 bytes in every packet** (the field of the clock of the program takes 8 bytes out of the packet, but the PES is cut into chunks of 184 instead of 176 bytes): the frames of the station arrive 401 bytes apart instead of 417 and cannot be decoded. **The cause is the server, not the player** — see §4.5 of the report |
| a stream that the player cannot play | with the broken transport stream the player went back to buffering 39 times in 64 s and the output ran dry 354 times, and the rule **fired**: the stream was opened again 4 times, the delays grew 1,000 → 2,000 → 4,000 → 8,000 ms, and then the app told the user that it would try again later. The run was made twice with the same result, and a third time with the build that is on the phone now (`f649c77e`): the rule fired **14 times, every time because the output ran dry** (the buffering of that run was below the limit of the rule on its own), the stream was opened again 4 times with the same growing delays, and the attempts were used up (`playback_loops=7`, `audio_underruns=316`, 0 errors, 0 stalls). The position of the stream advanced 7.7 s in 126 s in the first run — the radio was silent. See §2.6 of the report |

The numbers of the long sessions are in the workspace of the phases:
`validation/phase5-reliability/sessions/`.

## 5. What was not changed

* The retry budget of the reconnect controller (`ReconnectController`) is
  unchanged: it is owned by one place and it is covered by unit tests.
* The ring buffer of the rewind is unchanged: it is rebuilt when a stream is
  opened again, so the rewind is lost after a reconnect.
* The playback engine (ExoPlayer and the ring buffer) was not rewritten.
* The `applicationId` is unchanged, so the app of the user upgrades in place.
