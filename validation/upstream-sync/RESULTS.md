# Results — the synchronisation with the upstreams

**Date:** 2026-10-27
**Workspace:** `radiodroid-modern/`
**Branch:** `feature/metadata-pipeline-audit`
**Base of the phase:** `891cfa4`
**Checkpoint before the phase:** tag `checkpoint/pre-upstream-sync-2026-10-27`
**Device of the test:** none — **not verified on a device**

The report of the work is in the outer repository:
`validation/upstream-sync/UPSTREAM_SYNC_REPORT.md`.
This file is the evidence of the phase: what was changed, with which command,
and with which result.

---

## 1. What the phase changed

Three defects of the fork were found by reading the code of the third fork
`xueshi86/RadioDroid`, and one architectural seam was opened for a second
provider of the metadata of a SiriusXM channel.

| # | Change | Why |
|---|---|---|
| 1 | The length byte of the metadata of an icy stream is read as a number without a sign | a length byte of `0x80` or more was read as a negative number, the offset in the buffer moved backwards, and the source handed over bytes from before the start of the buffer |
| 2 | The name of a recording file is limited by bytes as well as by characters | 120 characters of a Chinese or Japanese name are 360 bytes, which the file system refuses, so the recording was lost |
| 3 | The identity of the channel of a station is written into the database | the stable number of the channel was only kept in the memory of the running process, so the strongest rule of the resolver was dead in practice |
| 4 | `MetadataSource.isExternalService()` | the question "is this track from a service outside of the stream?" was answered with the name of the one service, so a second service would have had to change that line |

### 1.1 The files

**New**

```
app/src/main/java/net/programmierecke/radiodroid2/players/exoplayer/IcyMetadataBlock.java
app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/xmplaylist/ChannelIdentity.java
app/src/test/java/net/programmierecke/radiodroid2/players/exoplayer/IcyDataSourceLengthByteTest.java
app/src/test/java/net/programmierecke/radiodroid2/players/exoplayer/IcyMetadataBlockTest.java
app/src/test/java/net/programmierecke/radiodroid2/station/live/metadata/MetadataSourceTest.java
app/src/test/java/net/programmierecke/radiodroid2/station/live/metadata/xmplaylist/ChannelIdentityTest.java
```

**Changed**

```
app/src/main/java/net/programmierecke/radiodroid2/players/exoplayer/IcyDataSource.java
app/src/main/java/net/programmierecke/radiodroid2/recording/RecordingFileNaming.java
app/src/main/java/net/programmierecke/radiodroid2/database/station/StationDao.java
app/src/main/java/net/programmierecke/radiodroid2/database/station/StationRepository.java
app/src/main/java/net/programmierecke/radiodroid2/service/PlayerService.java
app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/MetadataSource.java
app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/xmplaylist/XmPlaylistMatcher.java
app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/xmplaylist/XmPlaylistChannelResolver.java
app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/xmplaylist/XmPlaylistNowPlaying.java
app/src/test/java/net/programmierecke/radiodroid2/recording/RecordingFileNamingTest.java
app/src/test/java/net/programmierecke/radiodroid2/station/live/metadata/xmplaylist/XmPlaylistMatcherTest.java
app/src/test/java/net/programmierecke/radiodroid2/station/live/metadata/xmplaylist/XmPlaylistChannelResolverTest.java
app/src/test/java/net/programmierecke/radiodroid2/station/live/metadata/xmplaylist/XmPlaylistNowPlayingTest.java
```

---

## 2. The change of the length byte of the metadata

### 2.1 What was wrong

`IcyDataSource` computed the number of bytes of the metadata block as
`buffer[offset] * 16 + 1`. The array is a `byte[]`, so Java reads the element
as a **signed** byte, in the range −128 … 127.

A length byte of `0x80` (128) therefore became −128, and the number of bytes
to skip became −2047. The next lines then did:

```java
int canSkip = Math.min(metadataBytesToSkip, bytesAvailable);   // negative
offset += canSkip;                                              // the offset moves backwards
bytesAvailable -= canSkip;                                      // the count grows
```

and the audio was handed over with a negative offset and a length that was
too long. `ExoPlayerWrapper.onDataSourceBytesRead` copies the bytes with
`System.arraycopy`, so the read before the start of the buffer ends the
playback with an `ArrayIndexOutOfBoundsException`.

The other two places in the code that read the same byte already did it right:

* `players/exoplayer/RingBufferDataSource.java:380` — `buffer[offset + i] & 0xFF`
* `players/mediaplayer/StreamProxy.java:131` — `inputStream.read()` (0 … 255)

`IcyDataSource` was the only place that got it wrong.

### 2.2 What was done

The rule was put into a class of its own, so that it can be checked without a
network and without Android:

```java
public static int lengthWithHeader(byte lengthByte) {
    int blocks = lengthByte & 0xFF;
    return blocks * BLOCK_SIZE + 1;
}
```

`IcyDataSource` now calls it. Nothing else was touched: not `ExoPlayerWrapper`,
not the ring buffer, not `ReconnectController`.

### 2.3 The command and the result

```
$ gradlew.bat :app:testFreeDebugUnitTest
```

```
players.exoplayer.IcyMetadataBlockTest          tests=5  fail=0  err=0
players.exoplayer.IcyDataSourceLengthByteTest   tests=2  fail=0  err=0
```

`IcyDataSourceLengthByteTest` builds a stream whose length byte is `0x80` and
checks that the audio before and behind the metadata arrives whole
(`"AUDEND"`). **Before the fix this test fails with an
`ArrayIndexOutOfBoundsException`.**

---

## 3. The name of a recording file

### 3.1 What was wrong

`RecordingFileNaming` cut the name at 120 **characters**
(`MAX_NAME_LENGTH`). The file system counts **bytes** of a path component, and
the limit is 255.

A name of Chinese, Japanese or Korean characters is three bytes per character,
so 120 characters are 360 bytes. `RecordingsManager.createOutputStreamLegacy`
writes the file as `pathRecordings + "/" + fileName`, and the file system
refuses the name with `ENAMETOOLONG` — **the recording is lost**.

The same cut could also cut a character that is written with two characters in
half: a name of 120 characters where the station name has an odd number of
characters before the first such character leaves a half character at the end.

### 3.2 What was done

The name is now shortened by characters **and** by bytes:

* `MAX_NAME_LENGTH = 120` — unchanged, so the names that fit today do not
  change.
* `MAX_NAME_BYTES = 240` — new. The room that is left is for the extension of
  the file, which is added after the name.
* `cutAtCharacter()` — a cut never leaves half of a character behind. It is
  used by the cut by characters and by the cut by bytes.

### 3.3 The command and the result

```
$ gradlew.bat :app:testFreeDebugUnitTest
```

```
recording.RecordingFileNamingTest                tests=13  fail=0  err=0
```

The new tests cover the limit in bytes for a Chinese name, the limit for
characters of four bytes, and the two cases in which a character would be cut
in half.

---

## 4. The identity of the channel of a station

### 4.1 What was wrong

The resolver writes the stable number of the channel onto the station. The
only place that does this in the running app is
`PlayerService.onChannelResolved`, and it writes into the object of the
station in memory only:

```java
station.XmPlaylistChannelId = channelId;
```

Nothing writes it into the database outside the import
(`StationImporter` → `StationRepository.updateImported`). So:

* the identity of the channel is lost when the app is closed,
* every start of the app finds the channel by the name of the station again —
  the rule that the resolver itself calls *"the last way out"*, because the
  playlists write the names in many ways and the service may rename a channel,
* the strongest rule of the resolver, `RULE_STABLE_ID`, was dead in practice.

### 4.2 What was done

The identity is now written into the database — **but only when the answer was
not a guess.**

The name of a station is compared with the names of the channels by a score.
A name that is the same is a score of 100 and is sure; a name that is only
near is a score of 60 or 80 and is a guess. A guess must not be kept, because
it cannot be taken back: it would bind the station to a channel for good.

So the chain is now:

1. `XmPlaylistMatcher.findBestMatch()` — the score of the match is known.
2. `XmPlaylistChannelResolver.Result.isCertain()` — sure for the stable number
   and for the number of the channel, sure for the name only when the names are
   the same.
3. `XmPlaylistNowPlaying.Listener.onChannelResolved(channel, certain)` — the
   listener is told.
4. `ChannelIdentity.decide()` — the pure rule of what is written: the stable
   number that the station carries is kept, the number of the channel is taken
   from the channel itself.
5. `StationDao.updateChannelIdentity()` / `StationRepository.storeChannelIdentity()`
   — a narrow update that writes the two fields of the channel and **nothing
   else**: the favourite flag, the folder and the history stay as they are.
   No migration is needed, the two columns are already there.
6. `PlayerService.storeChannelIdentity()` — the write runs on the thread of
   the database, so that the player does not wait for it.

The station in the memory of the player is updated at the same time, so the
screens show the right thing right away.

### 4.3 The command and the result

```
$ gradlew.bat :app:testFreeDebugUnitTest
```

```
station.live.metadata.xmplaylist.ChannelIdentityTest         tests=8  fail=0  err=0
station.live.metadata.xmplaylist.XmPlaylistChannelResolverTest tests=16 fail=0  err=0
station.live.metadata.xmplaylist.XmPlaylistMatcherTest         tests=18 fail=0  err=0
station.live.metadata.xmplaylist.XmPlaylistNowPlayingTest      tests=8  fail=0  err=0
```

---

## 5. The seam for a second service

`MetadataSource` now says whether the track came from a service outside of the
stream, without naming the service:

```java
public boolean isExternalService() { return externalService; }
```

`PlayerService.hasFreshExternalMetadata()` asks that question instead of
asking for the name of the one service.

**The order of the values did not change.** The enum is written into the saved
state of the player by its place in the list
(`StreamLiveInfo.writeToParcel`), so a value that is already saved must keep
its meaning. A new value belongs at the end of the list.

The test `MetadataSourceTest.thePlaceOfTheValueDoesNotChange` holds the order
of the values.

---

## 6. The build

### 6.1 Before the phase

```
$ gradlew.bat :app:testFreeDebugUnitTest :app:lintFreeDebug \
               :app:assembleFreeDebug :app:assemblePlayDebug
BUILD SUCCESSFUL
```

```
suites=87  tests=768  failures=0  errors=0  skipped=0
lint: 0 errors
APK: RadioDroid-free-debug-DEV-0.86.912-morckx-891cfa47.apk   16.5 MB
APK: RadioDroid-play-debug-DEV-0.86.912-morckx-891cfa47.apk   17.9 MB
```

The log is in `baseline-build.log`.

### 6.2 After the phase

```
$ gradlew.bat :app:testFreeDebugUnitTest :app:lintFreeDebug \
               :app:assembleFreeDebug :app:assemblePlayDebug
BUILD SUCCESSFUL in 24s
97 actionable tasks: 34 executed, 63 up-to-date
```

```
suites=91  tests=799  failures=0  errors=0  skipped=0
lint: 0 errors, 899 warnings (the same warnings as before the phase)
```

31 tests were added, all of them pass. The log is in `after-changes-build.log`.

### 6.3 The build of the committed state

The phase was committed, and the build was run again, so that the state that
is committed is the state that was checked:

```
$ gradlew.bat :app:testFreeDebugUnitTest :app:lintFreeDebug \
               :app:assembleFreeDebug :app:assemblePlayDebug
BUILD SUCCESSFUL in 14s
```

```
suites=91  tests=799  failures=0  errors=0  skipped=0
APK: RadioDroid-free-debug-DEV-0.86.912-morckx-4230e8db.apk   16.5 MB
APK: RadioDroid-play-debug-DEV-0.86.912-morckx-4230e8db.apk   17.9 MB
```

The name of the APK carries the commit of the build, so it shows `4230e8db`.
The log is in `final-build.log`.

---

## 7. The evidence of the comparison with the upstreams

| What | Where |
|---|---|
| the report of the whole synchronisation | `validation/upstream-sync/UPSTREAM_SYNC_REPORT.md` (outer repository) |
| the audit of the features of `xueshi86` | `validation/upstream-sync/FEATURE_AUDIT.md` (this repository) |
| the log of the build before the phase | `validation/upstream-sync/baseline-build.log` |
| the log of the build after the phase | `validation/upstream-sync/after-changes-build.log` |

The catalogues of the two services that were read live on 2026-10-27 are not
in the repository: `channels.json` of StellarTunerLog is 1.6 MB and changes
every day. The numbers that were measured from them are in the report.

---

## 8. What is not done

* **Not verified on a device.** The changes were checked by the unit tests and
  by the build only. A station that sends a metadata block of more than 2048
  bytes and a station whose name is in Chinese should be played on a device
  before the phase is called done.
* **The writing of the identity into the database was not seen on a device
  either.** The rule is covered by unit tests; the write itself is not.
* **The paid API of StellarTunerLog was never called with a key**, because we
  have no key and did not create an account. Nothing of the service was wired
  into the app.
