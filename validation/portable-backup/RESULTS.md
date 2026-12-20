# Portable backup and device migration — results

Date: 2026-12-20  
Branch: `feature/phase6-scheduled-recording`  
Product tree: `radiodroid-modern/`  
Device window: announced before use; both phones were returned with the app stopped and the check-isolation marker removed.

This document holds the claims of the portable-backup milestone, the command
of every claim and the result of it. A claim without a command and a result is
not a claim.

---

## 1. What was built

The milestone adds a portable backup in
`net.programmierecke.radiodroid2.backup.portable`:

* a versioned zip container with one `backup.json` document;
* favourites, listening history, custom/imported stations, folders, timed song
  history, recording schedules and settings;
* dynamic settings keys, including `station_metadata_config_<stationId>`, so
  existing custom metadata endpoints move with the backup;
* optional encrypted credentials using PBKDF2-HmacSHA256 and AES-GCM;
* plaintext settings that never contain keys recognised as account names,
  passwords, tokens, secrets, session keys or API keys;
* merge restoration with duplicate prevention by stable station, stream,
  track and schedule identities;
* a database restore inside one Room transaction, including the rebuild of the
  station FTS index in the same transaction;
* a local safety backup before a restore, written atomically so a failed copy
  cannot masquerade as the newest backup;
* automatic local backups in app-specific storage with configurable retention;
* export through the storage picker and sharing through the standard Android
  share sheet.

Recorded audio bytes are **not** part of this milestone. That is a deliberate
deferral, not a hidden claim: recordings live in MediaStore/shared storage and
can be gigabytes; a safe optional payload format needs its own size accounting,
restore collision rules and device QA. Timed song metadata **is** included and
tested.

---

## 2. Local verification

Command:

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' `
  ':app:testFreeDebugUnitTest' ':app:lintFreeDebug' ':app:assembleFreeDebug' `
  ':app:assemblePlayDebug' '--console=plain'
```

Result: **BUILD SUCCESSFUL** in 1 min 4 s.

The JUnit XML in `app/build/test-results/testFreeDebugUnitTest/` was counted
with Python:

```
unit files 200
tests 1591
failures 0
errors 0
skipped 3
```

The portable-backup unit tests are 25 of those tests:

| suite | tests | failures | errors |
|---|---:|---:|---:|
| `PortableBackupAtomicFileTest` | 2 | 0 | 0 |
| `PortableBackupCryptoTest` | 3 | 0 | 0 |
| `PortableBackupFormatTest` | 6 | 0 | 0 |
| `PortableBackupMergerTest` | 3 | 0 | 0 |
| `PortableBackupPolicyTest` | 2 | 0 | 0 |
| `PortableBackupStoreTest` | 3 | 0 | 0 |
| `PortableBackupZipTest` | 3 | 0 | 0 |
| `PortableBase64Test` | 3 | 0 | 0 |

The lint run also completed with **BUILD SUCCESSFUL**. Its console still
contains the pre-existing SARIF quickfix writer noise for `TypographyEllipsis`
in translated ellipsis strings; the lint task itself does not fail.

Command:

```powershell
& 'radiodroid-modern\gradlew.bat' -p 'radiodroid-modern' `
  ':app:assembleFreeDebug' ':app:assembleFreeDebugAndroidTest' '--console=plain'
```

Result: **BUILD SUCCESSFUL**. The tested APK was
`app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-0.86.913-morckx-d38d99d3.apk`.

---

## 3. Physical-device migration test

Devices:

* source: Motorola `moto g power 5G - 2024`, serial ending `N4S4K`, Android 15-class device;
* target: BOOX `Page`, serial ending `3554`, Android 11-class device.

The test was `PortableBackupDeviceTest` in `app/src/androidTest`. It runs only
while `files/the_database_of_the_checks` exists, so neither the user database
nor the user preferences were used. The marker was removed afterwards.

### 3.1 Export on the Motorola phone

Command shape, with the real run id:

```sh
adb -s ZD222N4S4K shell am instrument -w \
  -e preserveUserData true \
  -e portableBackupMode export \
  -e portableBackupRun pb1797788985 \
  -e class net.programmierecke.radiodroid2.backup.portable.PortableBackupDeviceTest \
  net.programmierecke.radiodroid2.test/net.programmierecke.radiodroid2.tests.CustomTestRunner
```

Output:

```
net.programmierecke.radiodroid2.backup.portable.PortableBackupDeviceTest:.
Time: 1.41
OK (1 test)
```

The test seeded one unique favourite, listening-history station, custom
station, folder, timed song, recording schedule, plain setting, custom metadata
endpoint setting, and fake Last.fm account/session values. It then exported an
encrypted portable backup and verified the zip on-device.

The backup was pulled byte-for-byte with `adb exec-out run-as ... cat` and
inspected on the host:

```
zip size: 1614 bytes
sha256: 395d2d039c7f27c25fa8b2dabbffdf3a04b70de387cf51e5bd2007aaf196216a
entries: ['backup.json']
backup.json bytes: 8924
contains encryptedCredentials: True
contains plaintext fake session: False
contains plaintext fake account: False
contains custom metadata key: True
```

The same archive was pushed to the BOOX device through the isolated app sandbox
and read back. Both hashes matched exactly:

```
pushed bytes 1614 sha256 395d2d039c7f27c25fa8b2dabbffdf3a04b70de387cf51e5bd2007aaf196216a
verified bytes 1614 sha256 395d2d039c7f27c25fa8b2dabbffdf3a04b70de387cf51e5bd2007aaf196216a
```

### 3.2 Restore on the BOOX device

Command:

```sh
adb -s 6D733554 shell am instrument -w \
  -e preserveUserData true \
  -e portableBackupMode import \
  -e portableBackupRun pb1797788985 \
  -e class net.programmierecke.radiodroid2.backup.portable.PortableBackupDeviceTest \
  net.programmierecke.radiodroid2.test/net.programmierecke.radiodroid2.tests.CustomTestRunner
```

Output:

```
net.programmierecke.radiodroid2.backup.portable.PortableBackupDeviceTest:.
Time: 7.624
OK (1 test)
```

The passing test proves all of the following on the target phone:

1. a wrong passphrase aborts before any row or setting is written;
2. the correct passphrase restores the encrypted fake scrobbling account and
   session key;
3. the plain test setting and the dynamic custom metadata endpoint setting are
   restored;
4. the favourite and listening-history station appear in the live
   `FavouriteManager` and `HistoryManager` lists;
5. the custom station and folder appear in the Room database;
6. the timed song appears exactly once in `track_history`;
7. the recording schedule appears exactly once with `uid=0` semantics and not
   as an in-progress recording;
8. the restore first writes a local automatic safety backup;
9. importing the same archive a second time adds zero favourites, zero history
   stations, zero custom stations, zero folders, zero songs and zero schedules;
10. the unique station, song and schedule still occur exactly once after the
    second import.

This is a real migration between two physical Android devices, not an emulator
or a mock-only check.

---

## 4. Device-only defects found and fixed

The first cross-device run did not pass. It exposed two defects that local
compilation and unit tests could not expose.

### 4.1 WorkManager startup initialization

First BOOX instrumentation output:

```
java.lang.IllegalStateException: WorkManager is not initialized properly.
    at androidx.work.WorkManager.getInstance(...)
    at net.programmierecke.radiodroid2.service.PortableBackupWorker.cancel(...)
    at net.programmierecke.radiodroid2.service.PortableBackupWorker.applySetting(...)
    at net.programmierecke.radiodroid2.RadioDroidApp.onCreate(...)
```

Cause: the new startup path touched WorkManager inside `Application.onCreate` while
relying on the library startup initializer. On the BOOX/AndroidRuntime
combination the initializer had not run before the instrumented application was
created.

Fix: `RadioDroidApp` now implements `androidx.work.Configuration.Provider` and
returns the default WorkManager configuration; the default
`WorkManagerInitializer` metadata is removed from the merged manifest. The
merged manifest was checked after the build: the initializer metadata is absent,
while the rest of `androidx.startup.InitializationProvider` remains present.

### 4.2 Launcher shortcuts on a device whose launcher component is disabled

After the WorkManager fix, the BOOX run exposed:

```
com.bumptech.glide.load.engine.CallbackException: Unexpected exception thrown by non-Glide code
Caused by: java.lang.IllegalStateException: Launcher activity not found for package net.programmierecke.radiodroid2
    at android.content.pm.ShortcutManager.setDynamicShortcuts(...)
    at net.programmierecke.radiodroid2.FavouriteManager$SetDynamicAppLauncherShortcuts.onShortcutReadyListener(...)
```

Device state showed why:

```
User 0: ... enabled=3 ...
lastDisabledCaller: com.onyx
```

`enabled=3` is a user-disabled package/component state on this ONYX/BOOX
device. That is not a RadioDroid manifest defect and was not changed. The
product defect was that a failure of the optional launcher-shortcut write could
crash the whole application inside a Glide callback. `FavouriteManager` now
catches `RuntimeException` around the dynamic-shortcut write and logs a warning,
so favourites, playback and backup restore survive on such devices.

---

## 5. Settings UI and Android share sheet on the physical phone

The installed free-debug APK was launched on the Motorola phone in check-isolated
mode. The bottom navigation opened **Settings → Imports & Stations**. The visible
rows included:

```
Portable backup
Export backup
Share backup
Send a backup through the Android share menu, for example with LocalSend.
Restore backup
```

`Share backup` was tapped. The Android system share sheet opened and the screen
dump contained:

```
Sharing 1 file
radiodroid-backup.rdbackup
...
LocalSend
```

The application process remained alive afterwards. This verifies the real share
sheet path and the FileProvider handoff. The actual byte-verified transfer used
`adb` rather than LocalSend; LocalSend itself is a third-party app and was not
made part of RadioDroid.

The user-facing SAF import picker was not driven end-to-end. The restore engine
itself was exercised on-device by instrumentation, and the settings rows are
visible; automating the system document picker across two launchers is not
reliable evidence of product code.

---

## 6. Automatic backups and retention

`PortableBackupDeviceTest` directly called `writeAutomaticBackup` on the physical
source device and verified that the automatic file exists, is non-empty and does
not contain `encryptedCredentials` or the plaintext fake session value. On the
BOOX device, app-specific storage contained backup files such as:

```
portable_backups/radiodroid-20261220-174815-789.rdbackup
portable_backups/radiodroid-20261220-175018-634.rdbackup
portable_backups/radiodroid-20261220-175021-199.rdbackup
```

The retention rules are covered by `PortableBackupStoreTest`. The 24-hour
WorkManager period was not waited out; claiming that would be dishonest. The
startup crash in the scheduling path was fixed and the application now starts in
the same instrumented runtime that originally crashed.

---

## 7. State left behind

At the end of the device window:

* both app processes were force-stopped;
* `files/the_database_of_the_checks` was removed from both phones;
* the user preferences on the Motorola phone still exist
  (`net.programmierecke.radiodroid2_preferences.xml` is present);
* no mock stream server was left running;
* no adb forward was created or changed (`adb forward --list` was empty);
* the BOOX package remained in the ONYX user-disabled state in which the device
  had it; that state was diagnosed but not altered.

---

## 8. Honest limits of this milestone

* Recorded audio bytes are deferred as described in §1.
* The periodic firing of the 24-hour automatic backup was not waited out.
* The system document picker import was not automated; the restore engine and
  cross-device migration were device-verified instead.
* Migration was verified with controlled check data in the isolated check
  database/preferences, because workspace rules forbid writing test rows into
  user data. This is intentional and is the strongest safe verification available
  on the shared phones.

---

## 9. Post-commit regression found with a real user backup — fixed

After the first milestone commit, a real backup exported by the user was supplied
for debugging: 30,850 bytes, sha256
`8a5b748076826518eabc1675678aab7e14060b4a1ad9f5d1919a82854a6bd7bd`.
The archive itself was valid. Host parsing found one `backup.json` entry,
12 favourites, 25 listening-history entries, 177 stations, 3 folders, 291 timed
song rows, 0 recording schedules and 51 plain settings. It contained **no**
`encryptedCredentials` section, because the source settings contained no
credential values to encrypt; the export passphrase was therefore not part of
the failure at all.

The exact file was then imported on the BOOX device in the separate
`net.programmierecke.radiodroid2.qa` package, so the user installation and user
data were not touched. The first run reproduced the failure:

```
PortableBackupException: The safety copy before the restore could not be written,
so nothing was restored.
Caused by: java.io.SyncFailedException: sync failed
```

The cause was the final atomic-write hardening, which had been added after the
first physical migration run. On this BOOX storage implementation,
`FileDescriptor.sync()` fails even though the file write itself can complete.
The restore correctly refused to continue without a safety copy, so no data was
damaged; but a safety copy could never be written there.

The implementation now treats that durability sync as best-effort: a
`SyncFailedException` is logged and the close plus atomic temporary-file rename
still decide whether the backup is usable. A write or close failure still aborts
the restore. After the fix, the exact supplied backup imported successfully in a
fresh QA installation:

```
favourites added: 12
listening-history entries added: 23 (2 duplicate stream entries in the backup were skipped)
stations added: 177
folders added: 3
timed songs added: 288 (3 duplicate timed rows in the backup were skipped)
recording schedules added: 0
settings written: 51
```

The final local verification after the fix was:

```
:app:testFreeDebugUnitTest :app:lintFreeDebug :app:assembleFreeDebug :app:assemblePlayDebug
BUILD SUCCESSFUL in 31s
1,591 unit tests, 0 failures, 0 errors, 3 skipped
```

Both QA packages were uninstalled after the reproduction. No RadioDroid user
installation, user database or user preference file was touched.
