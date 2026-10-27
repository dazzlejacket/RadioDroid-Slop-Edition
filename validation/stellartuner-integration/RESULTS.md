# Results — the StellarTunerLog integration

**Date:** 2026-10-27
**Workspace:** `radiodroid-modern/`
**Branch:** `feature/metadata-pipeline-audit`
**Base of the phase:** `470e33d7`
**Commits of the phase:** `e19b2e5c` · `ed25fb37` · `c9aa1eaa`
**Device of the test:** none — **not verified on a device**

The report of the workspace, with the terms of the service and the reading of
them, is in the outer repository:
`validation/stellartuner-integration/RESULTS.md`.
This file is the evidence of the code: what was changed, with which command,
and with which result.

---

## 1. What the phase changed

StellarTunerLog became a second service that can name the track that plays on
a channel. It is **optional**: the user brings the key, the app asks the
service only when the key is there, and the default order of the services is
still xmplaylist, so the behaviour of the app does not change for anybody who
does nothing.

| # | Change | Why |
|---|---|---|
| 1 | `MetadataProvider` names the services, `MetadataProviderChoice` decides which one wins | the rule of the order was in the player and could not be checked without a device |
| 2 | `ProviderTrack` carries the track of a service in one shape | the player handled two kinds of track in two ways |
| 3 | `MetadataSource.STELLARTUNER` at the end of the list | the enum is written into the parcels of the stations by its place in the list |
| 4 | The package `station/live/metadata/stellartuner/` | the talk to the service, the map of the channels, the rules of the lookup |
| 5 | `PlayerService.showBestTrack()` is the one place that decides | a second watchdog that competes with the first one is a bug, not a feature |
| 6 | Four settings in the group "Other" | the key of the user, the switch of the service, the help, the order of the services |

### 1.1 The files

**New in `app/src/main/`**

```
station/live/metadata/MetadataProvider.java
station/live/metadata/MetadataProviderChoice.java
station/live/metadata/MetadataProviderSettings.java
station/live/metadata/ProviderTrack.java
station/live/metadata/stellartuner/StellarTunerChannel.java
station/live/metadata/stellartuner/StellarTunerChannelMap.java
station/live/metadata/stellartuner/StellarTunerClient.java
station/live/metadata/stellartuner/StellarTunerNowPlaying.java
station/live/metadata/stellartuner/StellarTunerSettings.java
station/live/metadata/stellartuner/StellarTunerTrack.java
```

**New in `app/src/test/`**

```
net/programmierecke/radiodroid2/StellarTunerSettingsResourcesTest.java
station/live/metadata/MetadataProviderChoiceTest.java
station/live/metadata/MetadataProviderTest.java
station/live/metadata/stellartuner/StellarTunerChannelMapTest.java
station/live/metadata/stellartuner/StellarTunerClientParsingTest.java
station/live/metadata/stellartuner/StellarTunerKeyTest.java
station/live/metadata/stellartuner/StellarTunerNowPlayingTest.java
```

**Changed**

```
service/PlayerService.java
FragmentPlayerFull.java
FragmentSettings.java
station/live/metadata/MetadataSource.java
res/values/strings.xml
res/values/arrays.xml
res/xml/preferences.xml
```

---

## 2. The identity of a channel is the one that is already there

The app already keeps the identity of a channel at a station, because the
xmplaylist service uses it. The `guid` of a channel of StellarTunerLog is
the **same UUID** as the `id` of a channel of xmplaylist.

That was measured on the day against the two live catalogues:

| What | How many |
|---|---|
| `xmplaylist` station `id` == StellarTunerLog channel `guid` | **165 / 165** |
| `xmplaylist` `deeplink` == StellarTunerLog `deeplink_id` | **165 / 165** |
| the keys of `/v1/nowplaying` are the keys of `/v1/channels` | **459 / 459** |
| the channels of `StationArtistIdentity` in both catalogues | **23 / 23**, no drift in the number |

So the second service needs **no new field at the station, no new rule in the
import and no migration**. The stable number of the channel is asked for
first; the number of the channel is only a way out, and it is used only when
it belongs to **exactly one** channel, because a number that several channels
carry says nothing.

---

## 3. The rules of the lookup

The rules are in one class, `StellarTunerNowPlaying`, and they are plain
Java, so that they can be checked without a network.

| Rule | Value | Why |
|---|---|---|
| the service is asked | only when the switch is on **and** a key is there **and** the station carries the identity of a channel | an ordinary radio station causes no call and no download of the list of the channels |
| the list of the channels | fetched once, then kept in the cache of the app for **12 h** | the list is 1.6 MB; it must not be fetched again after every start |
| the tracks | fetched at most every **30 s**, and never more often than the `poll_interval_seconds` of the answer | the service asks for 30 s; that is about 2 calls a minute against an allowance of 300–1200 a minute |
| a failure | the wait is doubled, up to **5 min** | a service that is down must not be hammered |
| a refused key (401/403) | the wait is **15 min**, and the user is told **once** | a wrong key does not become right by trying again |
| too many calls (429) | the wait is **5 min** | the service asks for less |
| the identity of the channel | the stable number first, the number of the channel as a way out | see § 2 |

The list of the channels is **not** written into the database of the stations.
Only the small map from the stable number to the key of the channel and the
number of the channel is saved, in the cache of the app, so the data of the
service does not become part of the data of the user and never leaves the
device.

The lookup has its own thread (`lfmExecutor`), its own `busy` flag and its own
round counter (`generation`). A late answer of a station that is no longer
playing is dropped, and two calls never overlap.

---

## 4. The order of the services

The rule is one function, `MetadataProviderChoice.choose(preferred,
preferredTrack, otherTrack)`:

* the service that the user put first wins,
* the other service is the way out when the first one has nothing to say,
* nothing is shown when neither service knows the track.

`PlayerService.showBestTrack()` is the **only** place that calls it, so the
order is not decided twice. The setting `metadata_provider_priority` is new,
so the installations that are already there keep the old behaviour
(xmplaylist first).

The order of the values of `MetadataSource` did **not** change. The new
value `STELLARTUNER` is at the end of the list, because the enum is written
into the saved state of the player by its place in the list
(`StreamLiveInfo.writeToParcel`).

---

## 5. The key of the user

* The key lives in the default shared preferences of the app, under
  `stellartuner_api_key`.
* The key is sent **only** to `https://api.stellartunerlog.com/v1/` in the
  header `X-API-Key`.
* The key is **never** written into the log: the client never logs a header,
  and the log of the app is the one of `LogRedactor`.
* The key is **never** shown in the list of the settings: `FragmentSettings`
  forces the summary of the field.
* **No key of the app is shipped.** A key in the package would be a key that
  is shared with everybody who installs the app, which the terms of the
  service forbid (§ "Credential sharing").

---

## 6. The settings and the strings

All four settings are in the group **Other** (`pref_category_other`), next to
the setting of the xmplaylist service:

| Setting | Key | Default |
|---|---|---|
| the switch of the service | `stellartuner_enabled` | off |
| the key of the user | `stellartuner_api_key` | empty |
| the page where the key is got | `stellartuner_api_key_help` | — |
| the order of the services | `metadata_provider_priority` | xmplaylist |

No setting of the app was renamed, removed or re-keyed. The keys of the
existing settings are untouched.

**No string of the app names the brand of the channels.** The test
`StellarTunerSettingsResourcesTest.NoStringOfTheSecondServiceNamesTheBrandOfTheChannels`
holds that rule for the strings of the app. The translated files were read at
the same time, and they carry the word neither.

---

## 7. The tests

```
$ gradlew.bat :app:testFreeDebugUnitTest
```

```
net.programmierecke.radiodroid2.station.live.metadata.MetadataProviderChoiceTest            tests=6  fail=0  err=0
net.programmierecke.radiodroid2.station.live.metadata.MetadataProviderTest                   tests=5  fail=0  err=0
net.programmierecke.radiodroid2.station.live.metadata.stellartuner.StellarTunerChannelMapTest   tests=10  fail=0  err=0
net.programmierecke.radiodroid2.station.live.metadata.stellartuner.StellarTunerClientParsingTest tests=8  fail=0  err=0
net.programmierecke.radiodroid2.station.live.metadata.stellartuner.StellarTunerKeyTest         tests=3  fail=0  err=0
net.programmierecke.radiodroid2.station.live.metadata.stellartuner.StellarTunerNowPlayingTest   tests=15  fail=0  err=0
net.programmierecke.radiodroid2.StellarTunerSettingsResourcesTest                           tests=4  fail=0  err=0
```

**51 tests were added**, 799 → 850.

### 7.1 What the tests prove

| Test class | What it holds |
|---|---|
| `MetadataProviderTest` | the name of a service is read with spaces and with any case; a name that is not known falls back to the service without a key; the name of the service is used in the log |
| `MetadataProviderChoiceTest` | the service that the user put first wins; the other one is the way out; a track without a name is not shown; nothing is shown when no service knows the track |
| `StellarTunerChannelMapTest` | the channel is found by its stable number; the number of the channel is the way out; **a number that several channels carry is not used**; the map survives being saved and read again; a broken text gives an empty map |
| `StellarTunerClientParsingTest` | the channel of the list is read; the track of the channel is read; the time of the answer is read as UTC; the answer says how often the service wants to be asked; an empty answer is read |
| `StellarTunerKeyTest` | **the key never stands in the log**; a key that stands alone is taken out of the log; the address of the service stands in the log |
| `StellarTunerNowPlayingTest` | the service is not asked without a key, when it is switched off, or when nothing plays; the key of the user is sent to the service; a refused key is told to the listener and is not asked again directly; too many calls are not repeated at once; a call that failed is not repeated at once; the list of the channels is fetched only once; a new key makes the list be fetched again; the tracks are not fetched again before the time of the service; the track is found by the stable number that the station already has, and by its number when the stable number is not known |
| `StellarTunerSettingsResourcesTest` | the settings stand in the group Other; the list of the services names the two services; **no string names the brand of the channels**; every setting has a name of its own |

---

## 8. The build

### 8.1 After the changes

```
$ gradlew.bat :app:testFreeDebugUnitTest :app:lintFreeDebug \
               :app:assembleFreeDebug :app:assemblePlayDebug
BUILD SUCCESSFUL in 26s
```

```
suites=98  tests=850  failures=0  errors=0  skipped=0
lint: 0 errors, 899 warnings (the same warnings as before the phase)
```

The log is in `after-changes-build.log`.

### 8.2 The build of the committed state

The phase was committed, and the build was run **from clean** on the committed
state, so that the state that is committed is the state that was checked:

```
$ gradlew.bat -p <repo> clean :app:testFreeDebugUnitTest :app:lintFreeDebug \
               :app:assembleFreeDebug :app:assemblePlayDebug
BUILD SUCCESSFUL in 57s
97 actionable tasks: 97 executed
```

```
suites=98  tests=850  failures=0  errors=0  skipped=0
lint: errors=0 warnings=899 hints=1
APK: RadioDroid-free-debug-DEV-0.86.912-morckx-c9aa1eaa.apk   16.5 MB   (17351089 bytes)
APK: RadioDroid-play-debug-DEV-0.86.912-morckx-c9aa1eaa.apk   17.9 MB   (18753233 bytes)
```

The name of the APK carries the commit of the build, so it shows `c9aa1eaa`.
The log is in `final-build.log`.

The two packages are **the same size as before the phase** (16.5 MB and
17.9 MB in the baseline of Phase 14), so the integration costs nothing that
the user can measure.

**The clean build is not a detail.** An incremental build right after the
phase produced packages of 18.8 MB and 20.4 MB from the same source — the
incremental dexing of the legacy multidex of this project keeps the classes of
the previous build. The build from clean is the one that is recorded, and the
packages it produced were checked: `StellarTunerNowPlaying`,
`MetadataProviderChoice` and the name of the header `X-API-Key` stand in the
dex files of the package.

### 8.3 The two flavours

The `free` and the `play` flavour differ only in the Cast and the Google
helpers and in `ALLOWS_SELF_UPDATE`. Every new class of this phase stands in
`app/src/main/`, so **both** flavours carry the integration, and there is no
work that is done twice.

---

## 9. Two defects that the tests found

Both were found while the tests of the phase were written, and both are fixed:

1. **The provider refused to look up when the stable number of the channel was
   empty.** The check of `poll()` asked for both numbers and refused the
   call when the stable number was missing, so the way out through the number
   of the channel could never be taken. Fixed: the call is refused only when
   **both** are missing.
2. **`org.json` on Android has no `JSONObject.keySet()`.** The reader of the
   answer of the service used it and could not run on a device. Fixed: the
   `keys()` iterator is used.

---

## 10. What is not done

* **Not verified on a device.** The integration was checked by the unit tests
  and by the build only. A channel that plays with the service of the user
  should be seen on a phone before the phase is called done.
* **The service was never called with a key.** No account was created, by
  design: the key belongs to the user. The reader of the answers is covered
  by the tests, the talk to the service is not.
* **The kind of the piece (`cut_type`: song, spot, talk) is read but not
  used.** The rule that a spot shall not go into the history of the songs is
  a work of its own and is out of the scope of this phase.
* **The "personal use" of the terms is not defined by the service.** RadioDroid
  is free and non-commercial, and it is not paid and does not resell anything,
  but a service that is widely distributed is not clearly a "personal" use.
  § 4 and § 9 of the terms give an address for the question of a licence.
  Nothing was asked there. The reading of the terms is in the report of the
  workspace.
* **No monthly limit is published.** The limits that are published are per
  minute (300 / 600 / 1200), and the app stays far below them. A limit per
  day or per month could exist without being written down.
