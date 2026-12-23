# Folders for the favourites, built from what the stations say

Date: 2026-12-23. Branch `feature/phase6-scheduled-recording`.

The favourites folders screen gains a **"Create from…"** button next to
"New folder". It files the favourites that are in no folder into folders
built from one fact of the stations: their **genres**, their **country**
or their **language**. User-made folders are untouched: the screen only
ever sees the favourites without a folder, so a station the user filed
by hand is never moved.

## 1. The rules, in one class both builds run

`station/AutoFolders.java` is plain Java without an Android dependency
(rule 13). The same file, word for word, is in the desktop `core`
(`radiodroid-desktop/core/.../station/AutoFolders.java` with an
attribution header) and the same test runs on both sides.

| Rule | Where it is decided |
|---|---|
| One folder per value of the axis; a station with several genres lands in its **first** one, in the order the station lists them | `AutoFolders.plan` |
| A station without the value stays unfiled; an empty folder is never made | `AutoFolders.plan` |
| Same value, different spelling ("Rock" / "rock") = one folder, named by the first spelling | `AutoFolders.plan` (case-insensitive key) |
| Proposals come back sorted by name, so two runs propose the same folders in the same order | `AutoFolders.plan` (`Collections.sort`, not `List.sort` — minSdk 23, caught by lint) |
| The id of an automatic folder is deterministic (axis + shape of the name + hash), so a second run finds it again and two names that slug alike cannot share an id | `AutoFolders.folderIdFor` |
| A root folder with the same name is reused instead of a second folder with that name | `AutoFolders.nameKey`, used by both UI layers |

`FragmentFolders` (Android) and `DesktopBackend` (desktop) only supply
the persistence: `FolderManager.ensureFolder`/`moveStations` on the
phone, `FolderManager.create`/`assign` on the desktop.

## 2. Unit tests

```
radiodroid-modern:  :app:testFreeDebugUnitTest
  suites=213 tests=1653 failures=0 errors=0      (AutoFoldersTest: 9/0)
radiodroid-desktop: gradlew test :composeApp:compileKotlinJvm
  AutoFoldersTest: tests=9 failures=0            (same nine, same file)
```

The nine tests cover: first tag wins, one folder per genre, spelling
variants merge under the first spelling, a station without the value
stays unfiled (and no empty folder is made), location/language are the
single value of the station, proposals sorted by name, no favourites =
no folders, the id is stable for the same name but differs per axis and
for two names that slug alike, and the name key ignores case and
surrounding spaces.

`lintFreeDebug` aborts on errors and passed — including the `NewApi`
check that rejected `List.sort` on minSdk 23 during development (fixed
by moving to `Collections.sort`).

## 3. On the phone (QA package, real station data)

Build: `RadioDroid-qa-debug-DEV-0.86.913-morckx-fb600cb3.apk`
(2026-12-22 23:25), installed on `ZD222N4S4K`. Protocol: only
`net.programmierecke.radiodroid2.qa` was installed; the user's package
was never touched. Three real stations were starred from a "jazz"
search so the favourites carried real tags, then the screen was driven
with `uiautomator`:

1. **Create from… → Genre** — the folder rows grew from 1
   ("Favourites without a folder", the unfiled pseudo folder) to **3**:
   the new folders `eclectic` and `soul`, named after the first tag of
   the stations. Screenshot: `folders-auto-genre.png`.
2. **Inside `eclectic`** — 2 stations, *Radio Paradise – Beyond Mix
   (128k AAC)* and *(FLAC)*, both showing the tag line
   `eclectic, experimental, jazz, electronic, ambient,…`: they were
   filed into the folder of their **first** tag, exactly as the rule
   says. Screenshot: `folders-auto-inside.png`.
3. **Create from… → Genre again (twice)** — the folder rows stayed at
   3 (no second folder with the same name) and the toast says
   **"No favourite without a folder carries that value."** — nothing
   was left to file, and the run said so instead of silently doing
   nothing. Screenshot: `folders-auto-toast-2.png`.

The toast text was captured from a screenshot, not from the
accessibility dump: toasts are shorter than the dump cycle, so the
first attempts read the rows correctly but missed the toast. The
screenshots are the evidence for all three claims above.

## 4. State left behind

* The QA package keeps the two folders and the starred stations — the
  QA database is the sandbox of the checks, not the data of the user
  (AGENTS.md rule 16: the marker file puts the checks in
  `radio_droid_database_check`).
* Screen timeout restored to the 30 s default, `stayon` off, the QA app
  stopped, phone asleep. The user's package `net.programmierecke.radiodroid2`
  was not installed over, started, stopped or edited.

## 5. Not claimed

* The desktop screen with the new button was compiled and the shared
  planner was tested there; a click-through of the desktop Compose
  screen is not automated on this host (same limit as the archives
  phase).
* Language and location axes were verified by unit tests; the device
  run exercised the genre axis because the starred stations carried
  genres. The three axes run through the same code path.
