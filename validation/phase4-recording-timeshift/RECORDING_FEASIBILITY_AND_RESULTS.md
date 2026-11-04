# Recording and time shift — feasibility and results

**Date:** 2026-11-01, the last run on 2026-11-03
**Workspace:** `radiodroid-modern/` (separate Git repository, see
[`PROJECT_STATUS.md`](../../PROJECT_STATUS.md))
**Package:** `net.programmierecke.radiodroid2` — unchanged
**Scope:** the recording of a station, the saving of a part of the stream out
of the buffer of the time shift, the list of the recordings, and the design
of a recording that starts by itself.

---

## 0. The short version

* A recording worked before this phase, but it wrote **the wrong file** for
  every station that does not carry MPEG audio, it was **blocked on Android
  13 and later** by a permission that is not needed, the seconds before the
  start of the recording **corrupted the file**, and a recording of one
  station **ran into the next station**.
* The **live path of the stream lost the bytes of the audio**: the rule of
  the upstream did not lower the number of the metadata bytes that were
  still to be skipped, so every metadata block of an icy stream cost the
  stream the bytes of the audio. The recording was shorter than the stream
  it recorded.
* The rewind buffer is **not a file**. It keeps the raw bytes of the stream,
  and the raw bytes carry the metadata of the stream between the audio. It
  also holds about **twenty seconds**, so it can never hold the five, ten or
  fifteen minutes that the saving of a part of the stream needs.
* The time shift therefore got a **buffer of its own** on the disk, in parts
  of fifteen seconds, which holds the minutes that the user asks for and is
  written on the thread that reads the stream.
* The container of a file is now **read out of the bytes** of the stream. A
  station of AAC is no longer written into a file that is called ".mp3".
* The saving of a part of the stream **worked** after two more defects were
  found on the phone: the head of the clip was empty, and the first bytes of
  the clip were in the file **twice**.
* The files are checked **on their own** on the device: the frames of the
  audio are counted, the broken places are named.
* **Measured on the phone:** the recording of 12 seconds is 1,472 whole frames
  of 417 bytes, and the clip of 4 minutes and 11 seconds is 9,628 whole
  frames. Neither file has a broken place, and neither holds the metadata of
  the stream.
* A station that carries a **transport stream** found three more defects: the
  stream was taken for plain audio, the recording of it **took the app down**,
  and the recording was thrown away by the bytes that came after it had ended.
  The recording of a transport stream now works and is measured (§4.6).
* The **underruns of a transport stream were the fault of the server of the
  workspace and not of the player**: the server cut the packets of PES into
  184 bytes, and a packet that carries the clock of the program holds 176.
  Eight bytes were lost in every packet, and the audio of the stream was
  broken from the first packet to the last. The finding is of Phase 5; the
  Phase 4 session had put the cause on the player, and that was wrong. With
  the server fixed, the same playback has **0 underruns** where it had 461,
  and the player renders 58,639 ms of audio in 64 s where it rendered 8,416 ms
  in 70 s (§4.7).
* The route of an **xtream server** serves the same transport stream, and the
  recording of it is a whole transport stream with 2,125 frames of audio that
  fit together (§4.8).
* The **nine stations of the reliability phase** were played again with this
  build: **no stall in any of them**, the same time to the first audio, the
  same rebuffering, and the bytes **+9.6 %** and **+4.3 %** on the two
  streams that carry metadata blocks, where the correction of the live path
  recovers the bytes of the audio (§4.9).
* The list of the favourites of the user is **not touched** by the checks any
  more: the check reads it before and after, and the stations that the checks
  have added are taken out of it again (§2.15).
* A copy of the file of the preferences can look like a file in **UTF-16**,
  because the shell of Windows writes what it redirects as UTF-16. The file on
  the phone was and is in UTF-8; it was never in UTF-16 (§2.18).
* The screen of the stations **emptied the copy of the directory of the radio
  browser**: it wrote an empty list and then filled the list in memory without
  writing it. The fix of Phase 5 is taken over word for word (§2.19).
* The **buffer of the time shift survives a reconnect**: the player opens the
  stream again by itself, the buffer keeps the audio of before, and the head of
  the saved part is the head of the stream (§4.12).
* The recording that starts by itself is **not built**; its design is in §5.

---

## 1. What was there before

### 1.1 The recording

The app could already record the station that was played. The button of the
player started a recording, the panel of the recordings showed the name of
the file, the number of the bytes and the time that the recording runs, and
the file was written into `Music/Recordings`.

The file was written from the bytes that the data source gave to the
listener. Those bytes are the audio alone: `IcyDataSource` takes the
metadata of an icy stream out before it hands the bytes over. The recording
therefore wrote real audio, and not the bytes of the stream.

That part was sound. Around it there were seven defects.

### 1.2 The file was called ".mp3", whatever the station carried

```java
// ExoPlayerWrapper.java, before this phase
@Override
public String getExtension() {
    return isHls ? "ts" : "mp3";
}
```

Every station that is not an HLS stream was written into a file that is
called ".mp3". A station of AAC, of Ogg or of FLAC produced a file that no
player reads, and the type of the file in MediaStore said "audio/mpeg" as
well:

```java
// RecordingsManager.java, before this phase
private String getMimeTypeForExtension(String extension) {
    switch (extension.toLowerCase()) {
        ...
        default:
            return "audio/mpeg"; // Default to mp3
    }
}
```

The extension was decided **before** the first byte of the stream was read,
so the app had to guess. The bytes themselves were never looked at.

### 1.3 The recording was blocked on Android 13 and later

```java
// RecordingsManager.java, before this phase
public boolean hasRecordingPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // Android 13+ requires READ_MEDIA_AUDIO permission
        return Utils.hasPermission(context, android.Manifest.permission.READ_MEDIA_AUDIO);
    }
    ...
}
```

An app may always write a file of its own into the collection of the system
on Android 10 and later. `READ_MEDIA_AUDIO` is needed to read the media of
**other** apps, and nothing here reads such a file. The permission was
therefore not needed at all, but it was asked for, and the recording was
refused when the user did not grant it.

The phone of the check runs **Android 15**. The recording of this phase was
therefore only possible after the permission was removed.

### 1.4 The seconds before the start of the recording broke the file

The setting `settings_prerecord_seconds` writes the seconds that came before
the recording into the file, so that a song does not miss its beginning.
The bytes came out of the ring buffer of the rewind:

```java
// ExoPlayerWrapper.java, before this phase
ringBuffer.copyRecentBytes(preRecordSeconds * 1000L,
        (data, dataLength) -> recordableListener.onBytesAvailable(data, 0, dataLength));
```

`copyRecentBytes()` copies the **raw** bytes of the stream. The raw bytes of
an icy stream carry the metadata of the stream between the audio:

```
[metaint bytes of audio][1 length byte][L*16 bytes of metadata] repeating
```

The recorder writes the bytes as they are. A file with the metadata of the
stream in it is **not** a file that a player reads. The pre-recording
therefore broke every file of every station that sends the metadata of the
stream, which is most of the stations of an icy stream.

### 1.5 A recording that failed left a broken file behind

The entry of a recording is made with `IS_PENDING = 1`, so that the file is
not shown to the other apps while it is being written. The entry is made
finished at the end of the recording. When the writing failed — the disk was
full, the file could not be opened — nothing set the entry free:

```java
// RecordingsManager.java, before this phase
@Override
public void onBytesAvailable(byte[] buffer, int offset, int length) {
    try {
        runningRecordingInfo.getOutputStream().write(buffer, offset, length);
        ...
    } catch (IOException e) {
        e.printStackTrace();
        runningRecordingInfo.getRecordable().stopRecording();
    }
}
```

The entry stayed `IS_PENDING = 1` for ever. Such an entry is invisible to
every app, and the list of the recordings showed it, because the list asked
MediaStore for the files of the folder **without** asking for the finished
ones only.

There was also no check for the free space of the device. The code said so
itself:

```java
//TODO: check available disk space here
```

### 1.6 A recording of one station ran into the next station

`playRemote()` opens a new stream. It stopped the player of Media3, but it
did not end the recording:

```java
// ExoPlayerWrapper.java, before this phase
if (player != null) {
    player.stop();
}
```

The listener of the recording stayed as it was, so the bytes of the **next**
station went into the file of the **first** one. The file of the recording
held two stations, and the name of the file named only the first.

### 1.7 The list of the recordings could only play

The list offered one thing: playing the file. There was no way to rename a
recording, to give it to another app or to throw it away. The file was even
found by building its path by hand:

```java
// RecordingsAdapter.java, before this phase
String path = RecordingsManager.getRecordDir() + "/" + theData.Name;
```

### 1.8 The playlist of an HLS stream went into the file

Media3 reads the playlist of an HLS stream over the same kind of connection
as the audio. `IcyDataSource` gave the bytes of the playlist to the listener
as well, so the recording of an HLS stream began with the text of the
playlist:

```
#EXTM3U
#EXT-X-VERSION:3
...
```

followed by the bytes of the transport stream. The file was not a transport
stream, and no player could read it.

### 1.9 The recording fell over when the settings had been opened

This one was not found by reading the code. It was found by the check on the
phone: the app died as soon as the recording was started.

```
java.lang.ClassCastException: java.lang.String cannot be cast to java.lang.Integer
    at android.app.SharedPreferencesImpl.getInt(SharedPreferencesImpl.java:329)
    at net.programmierecke.radiodroid2.players.exoplayer.ExoPlayerWrapper.startRecording(ExoPlayerWrapper.java:880)
    at net.programmierecke.radiodroid2.recording.RecordingsManager.record(RecordingsManager.java:272)
    at net.programmierecke.radiodroid2.service.PlayerService.startRecording(PlayerService.java:476)
```

The setting of the seconds before the recording is an ordinary
androidx.preference.EditTextPreference:

```xml
<!-- preferences.xml, before this phase -->
<androidx.preference.EditTextPreference
    android:defaultValue="0"
    android:key="settings_prerecord_seconds" ... />
```

Such a preference writes a **text** into the preferences, and the code read
the setting as a **number**:

```java
// ExoPlayerWrapper.java, before this phase
preRecordSeconds = prefs.getInt("settings_prerecord_seconds", 0);
```

As long as the key is not in the preferences, the fallback is returned and
nothing happens. The key is written as soon as the screen of the settings is
opened for the first time, because the preferences write their default
values into the preferences of the app. **From that moment on, every
recording of the app ended the app.**

The app has its own views/IntEditTextPreference for the settings that hold
a number, and that one writes a number. The setting of the seconds before
the recording did not use it.

The reading of a number out of the preferences now accepts both kinds of
value, so that the recordings work on the devices whose settings have been
opened — and on the devices whose settings have not.

### 1.10 The buffer of the rewind is not a file

`RingBufferDataSource` keeps the bytes of the stream in a `byte[]` of 480 KB,
in a circular way. The bytes are the **raw** ones, with the metadata of the
stream between the audio. Two things follow from that:

* The buffer **cannot** be written into a file as it is. It is not an MP3 and
  it is not an AAC file. It is the bytes of a stream.
* The buffer is **short**. It holds `20 s * 24 KB/s = 480 KB`, and the
  duration it really holds depends on the bitrate of the station: about 12
  seconds at 320 kbit/s, about 60 seconds at 64 kbit/s.

The five, ten and fifteen minutes that the saving of a part of the stream
needs do not fit into it. Fifteen minutes at 128 kbit/s are 14.4 MB, and a
`byte[]` of that size in the heap of every playback is not acceptable.

### 1.11 The live path of the stream lost the bytes of the audio

This one was found by the check on the phone, and it is the reason why the
files of the recordings of the first runs were broken. The upstream took the
metadata of an icy stream out in a state machine that spanned the reads of
the connection:

```java
// IcyDataSource.java, before this phase
void sendToDataSourceListenersWithoutMetadata(byte[] buffer, int offset, int bytesAvailable) {
    int canSkip = Math.min(metadataBytesToSkip, bytesAvailable);
    offset += canSkip;
    bytesAvailable -= canSkip;
    remainingUntilMetadata -= canSkip;
    while (bytesAvailable > 0) {
        if (bytesAvailable > remainingUntilMetadata) {
            if (remainingUntilMetadata > 0) {
                dataSourceListener.onDataSourceBytesRead(buffer, offset, remainingUntilMetadata);
                offset += remainingUntilMetadata;
                bytesAvailable -= remainingUntilMetadata;
            }
            metadataBytesToSkip = IcyMetadataBlock.lengthWithHeader(buffer[offset]);
            remainingUntilMetadata = shoutcastInfo.metadataOffset + metadataBytesToSkip;
        }

        int bytesLeft = Math.min(bytesAvailable, remainingUntilMetadata);
        if (bytesLeft > metadataBytesToSkip) {
            dataSourceListener.onDataSourceBytesRead(buffer, offset + metadataBytesToSkip,
                    bytesLeft - metadataBytesToSkip);
            metadataBytesToSkip = 0;
        } else {
            metadataBytesToSkip -= bytesLeft;
        }
        ...
    }
}
```

The number of the metadata bytes that are still to be skipped is written into
`metadataBytesToSkip` when the block begins. It is **lowered** in the branch
`else`, but it is **not** lowered by `canSkip` at the top of the method. When a
read of the connection ended in the middle of a metadata block, the count of the
bytes that were still to be skipped stayed at the value of the whole block. The
next read therefore skipped that many bytes of the **audio** at its beginning.

**The size of the loss is the size of the metadata block**, so every block of
the metadata of the stream cost the stream the bytes of the audio. The count
depends on where the reads of the connection end, and that is different every
time.

The rule was checked with a program that cuts the same stream into pieces in
300 different ways: **82 of the 300 cuts lost the bytes of the audio.** A cut
that ends inside a metadata block loses them, and the chance of that is the
chance of a read ending there.

**And the phase of the reliability has reproduced the defect with a program of
its own and cuts of its own** (`validation/phase5-reliability/icy-rule-check/`,
the 3rd of November): a stream of 240,000 bytes with a block of 16 bytes of
metadata every 16,000 bytes of audio, cut into pieces of a different size in
every cut, and the two rules written out again in plain Python so that they
can be read without a phone. The rule of the base loses the bytes of the
audio in **216 of the 300 cuts** and the rule of the stripper in **none of
them**. The number is not the one of the program of this phase (82 of 300)
because the cuts are not the same cuts — the verdict is the same, and it is
now written down twice, with two programs. The phase of the reliability has
accepted the finding and does **not** port the stripper into its branch: the
same file in two branches is a conflict at the merge, and the rule for the
format of an icy stream belongs in one place — here.

**And on the phone, the build of the merge keeps the audio that the rule of
the base throws away.** The phase of the reliability measured the build of the
merge (`f22712e3`) against the two branches on **SiriusXM Hits 1**, a station
that carries metadata blocks, and compared the **rate of the bytes** — the
three runs are not of the same length of media, so the rate is the fair
comparison:

| the build | the bytes | the time | the rate | the events | the jumps |
|---|---|---|---|---|---|
| the build of the merge (`f22712e3`) | 10,278,712 | 231.2 s | **44.4 kB/s** | **1** | **0** |
| the build of this phase alone | 9,414,668 | 240.2 s | 39.2 kB/s | 2 | 1 |
| the build of the phase of the reliability alone | 9,029,456 | 240.2 s | 37.6 kB/s | 4 | 3 |

**+13.3 % against the build of this phase and +18.1 % against the build of the
other phase**, and the run of the merge had 0 stalls, 0 errors, 0 reconnects,
0 jumps and **97 %** of the wall clock rendered with one reader through the
whole run. **The audio that the rule of the base throws away at every
metadata block is kept** — the fix of this phase is on the phone, and the
number says it (the session of the other phase:
`validation/phase5-reliability/merged-tree-sessions/merged-siriusxm-hits-1.json`).

**And one word about that session, because it was shared.** It ran from
11:38:47 to 11:43:13, and the second pass of the check of the merge of this
phase was on the phone in the same minutes: it installed the same package at
11:38:15 and its script recorded the same station (SiriusXM Hits 1, 11:40:41
– 11:41:18) because it could not change the station — the app was playing the
station that the other phase had started. **The rate is a property of the
build** — the same build, the same station, the same source — and it is the
number that carries the effect of the stripper. **The counters of the app
come from an app that two scripts drove**, so they are the counters of a
shared session, exactly like the run of 06:01 to 06:09 (claim 27). The
measurement on **Classic Rewind** and on **Xtream Radio 1** is still open, and
it is the window that the other phase took at 14:27 for it. **That window was
made with the prototype of the tree of the morning** (`f22712e3`, the tree
without the repair of the buffer, the package of 17,575,732 bytes with the
sha256 `c6eb8570...`): the file that was on the phone then is not the file of
the tree that the merge would produce (§4.19).

The proof on the device: the recording of the first runs was **shorter than the
stream it recorded**, and the walk of the frames found the break at the first
block of the metadata.

### 1.12 The head of a clip was empty

The saving of a part of the stream reads the first bytes of the clip, to find
out what the stream carries. The bytes were read into a buffer, and then the
method that reads the head returned the array of the head **without putting
the bytes into it**:

```java
final byte[] bytes = buffer.toByteArray();
if (bytes.length >= head.length) {
    return head;          // the bytes are still in the buffer
}
System.arraycopy(bytes, 0, head, 0, bytes.length);
return head;
```

When the clip was long enough to fill the head, the head was returned with
**nothing in it**, and the app said that the format of the stream could not be
read. When the clip was shorter than the head, the bytes were copied, and
the app found the format. The clip of the check was always long enough to
fill the head, so the saving of a clip never worked.

The proof on the device: the log of the app showed the head of the clip as
`00 00 00 00 …`, and the part of the buffer held a frame of the audio at the
byte 160 of the head.

The reading of the head now lives in `recording/TimeshiftHead.java`, which
has no Android dependency, so that the rule can be checked in a unit test.

### 1.13 The first bytes of the clip were in the file twice

The clip is written in two pieces: the head, which is the first bytes of the
buffer, and then the bytes of the buffer itself, beginning at the beginning of
the frame:

```java
final byte[] first = new byte[Math.max(0, head.length - skip)];
System.arraycopy(head, skip, first, 0, first.length);
out.write(first);

return snapshot.copyTo(out, skip);
```

The head is read from the **first** part of the buffer, and the copy of the
snapshot also begins at the first part of the buffer. The bytes of the head
were therefore written **twice** into the file: once as the head, and once as
the beginning of the copy.

The proof on the device: the file of the clip was **4,013,095** bytes, and the
bytes of the parts of the buffer were **4,012,791** bytes. The difference of
**304** bytes was the head, which was written again. The walk of the frames
found the break at the byte **417**: the frame that follows the head in the
file is the frame that follows the head in the buffer, and the two are not at
the same place.

The head is only read to find out the container and the beginning of the
frame. It is not written any more, and the rule lives in
`recording/TimeshiftHead.java` with a unit test that says that every byte of
the buffer is in the file **once**.

### 1.14 A transport stream was taken for plain audio

The container of a recording is read out of the bytes of the stream. The
search for the first frame of the audio runs first, and the container is read
at the place where that frame begins:

```java
// AudioContainerSniffer.java, before the fix of this phase
public static AudioContainer sniffFirstFrame(byte[] data, int offset, int length) {
    final int frame = findAudioStart(data, offset, length);
    if (frame >= 0) {
        final AudioContainer container = sniff(data, frame, data.length - frame);
        ...
```

A transport stream carries the audio of the station **inside** its packets.
The first frame of the audio is therefore found inside the stream, the
container is read at that place, and the recording of a transport stream was
written into a file that is called ".mp3" and that holds a transport stream.
No player reads such a file.

The finding came from the check of the transport stream, which the server of
the workspace now serves: a real transport stream with the table of the
program, the table of the map and the audio in the packets of PES.

### 1.15 A transport stream took the app down

MediaStore keeps the audio in one collection and the video in another, and it
refuses an entry whose type does not fit. The recording of a transport stream
has the type "video/mp2t", and the app wrote every recording into the
collection of the audio:

```java
// RecordingStorage.java, before the fix of this phase
final Uri uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
```

MediaStore answered with an exception of its own:

```
java.lang.IllegalArgumentException: MIME type video/mp2t cannot be inserted
into content://media/external/audio/media; expected MIME type under audio/*
```

The exception was not caught, so it went through the thread that reads the
stream and through the thread of the user interface. **The app died** when the
recording of a transport stream was stopped. The recording of every other
format was never affected, because every other format is audio.

A second rule of MediaStore showed up with it: the collection of the video
only keeps its files in the folders DCIM, Movies and Pictures. A recording of
a transport stream cannot stand in Music, not even when the type would fit.

### 1.16 A recording was thrown away because of the bytes that came after it

The bytes of the stream keep coming after the recording has ended: the stream
does not know that the app has stopped writing. The file of the recording is
closed at that moment, and the bytes that arrive afterwards meet a closed
stream:

```
E/Recordings: The recording could not be written: Stream Closed
	at ...RecordingsManager$RunningRecordableListener.write(RecordingsManager.java:226)
```

The failure threw the whole recording away, and the audio that had already
been written was lost with it. The recording of a format that arrives in
bursts — a transport stream among them — met this every time, because the
bytes arrive while the recording is being stopped.

---

## 2. What was built

### 2.1 The container is read out of the bytes

`recording/AudioContainer.java` and `recording/AudioContainerSniffer.java`
read the container of a stream out of its first bytes: the tag of the id3
kind, the magic number of an Ogg stream, the sync word of a frame of MPEG or
of AAC, the sync byte of a transport stream, the name of the box of an ISO
media file.

The rule that tells MPEG audio and AAC apart is the layer: layer `00` is not
allowed for the audio of MPEG, so it can only be AAC.

The container decides the extension and the type of the file:

| Container | Extension | Type of the file |
|---|---|---|
| MPEG audio, layer 3 | `mp3` | `audio/mpeg` |
| AAC in an ADTS stream | `aac` | `audio/aac` |
| Ogg, with Vorbis or Opus inside | `ogg` | `audio/ogg` |
| FLAC | `flac` | `audio/flac` |
| A transport stream | `ts` | `video/mp2ts` |
| An ISO media file | `m4a` | `audio/mp4` |
| A wave file | `wav` | `audio/wav` |

A stream that belongs to none of them is **not recorded**. The app says so
instead of writing a file that carries a lie in its name.

**And the name of a recorded file is decided here, and the merge does not have
to decide anything about it.** The name without the extension is built in
`recording/RecordingFileNaming.java`, and that file is **the same file in the
two branches** — the blob `8cf7becc` in `feature/metadata-pipeline-audit`, in
`feature/phase5-playback-reliability`, in the trees of the morning and in the
tree of the merge — so it merges without a conflict. The extension is decided
in `recording/RecordingsManager.java`, and the tree that the merge writes
takes that file **whole from this branch** (`git diff
feature/metadata-pipeline-audit <the tree of the merge> -- .../recording/RecordingsManager.java`
is empty). There the extension comes from the container that
`AudioContainerSniffer` reads out of the bytes of the recording and not from
the type of the stream, so a transport stream lands in a `.ts` file and a
station of MPEG audio in a `.mp3` file. The owner of the workspace has nothing
to decide about the name of a recorded file.

### 2.2 One place for the storage

`recording/RecordingStorage.java` holds the decisions that were spread over
three classes before:

* which permission is really needed (none on Android 10 and later),
* whether the device has room for a recording,
* how the entry of MediaStore is made, finished and **thrown away**,
* the folder of the recordings on the older systems.

### 2.3 The recording

`recording/RecordingsManager.java` keeps the first 512 bytes of the stream
back until they say what the stream carries. Only then the file is made,
with the name and the type that belong to the stream. The bytes that were
kept back go into the file first.

When the writing fails, the file is thrown away and the app says so. The
list of the recordings asks MediaStore for the **finished** entries only, so
a failed recording cannot lie in the list.

The list holds the entry of the system, and the file is opened through it.
A recording can be **played**, **renamed**, **given to another app** and
**thrown away**. The actions are reached by a long press on the row.

### 2.4 One rule for the metadata of an icy stream

`players/exoplayer/IcyFrameStripper.java` takes the metadata of an icy
stream out of a stretch of raw bytes. It stands next to `IcyMetadataBlock`,
which holds the rule for the length byte of a metadata block, so that the
rule for the format of an icy stream lives in one place.

The stripper is used by **two** paths, and by nothing else:

* the **live path** of the stream, in `IcyDataSource`. The upstream rule lost
  the bytes of the audio (§1.11) and is gone. The stripper is made again for
  every connection, with the interval of the metadata of that connection, so
  that a station that changes its interval is read rightly.
* the **pre-recording**, in `RingBufferDataSource.copyRecentAudioBytes()`. The
  copy begins at the beginning of an audio segment of the stream, so that the
  metadata can be found while the bytes are read, and the consumer gets the
  audio alone.

The stripper has two ways to give the audio away: to an `OutputStream` and to
an `AudioSink`. The second one is used by the live path, so that the audio can
be given to several receivers without being copied into a new array for each
of them.

### 2.5 The playlist of an HLS stream stays out of the file

`IcyDataSource` knows whether the connection carries a playlist or audio.
The bytes of a playlist are not given to the listener any more, so they go
neither into a recording nor into the buffer of the time shift.

### 2.6 A change of the station ends the recording

`playRemote()` ends a running recording when the stream changes, and the
buffer of the time shift is emptied. Every recording belongs to one
station, and every part of the buffer belongs to one station.

The rule needed a second half, and the check of the build of the merge found
it: the reader of the old stream lives in a thread of its own, and it was
still there when the station changed. It went on giving the bytes of the old
station to the listener, and the listener put them into the buffer that had
just been emptied — so the buffer could carry two stations, and the clip that
was saved out of it began with the old station and went on with the new one.
The source of a stream that does not play any more is **retired** now, and
the player retires it before the buffer is emptied (§4.19).

### 2.7 The buffer of the time shift

`recording/TimeshiftSpool.java` is a rolling buffer of the audio on the
disk.

* It is made of **parts of fifteen seconds**. Every part is a file of its
  own, and a file is never written a second time. A part that is read for a
  clip cannot be changed under the reader's feet.
* The bytes that go into it are the bytes of the **audio**, without the
  metadata of the stream. They are the same bytes that a recording writes
  into its file, so a part of the buffer can be saved without being changed.
* A part that falls out of the window is thrown away. A part that is being
  read for a clip is held until the clip is written.
* The window is a setting of the user: off, 1, 5, 10, 15 or 30 minutes. The
  space on the disk is the size of the window times the rate of the stream.

`recording/TimeshiftSnapshot.java` takes a part of the buffer out of it. The
snapshot knows the files and the places of the bytes, and writes them into
the target **without the lock of the buffer**, so that the playback is not
held up while the clip is written.

### 2.8 The saving of a part of the stream

`recording/TimeshiftManager.java` saves the last seconds of the stream as a
file:

1. The snapshot is taken. The clip is never longer than the buffer really
   holds, and the time of the bytes is taken from the parts, not guessed.
2. The container is read out of the first bytes.
3. The name of the file carries the station, the date, the time and the
   length of the part: `BBC Radio 1 - 2026-11-01 - 10-33 - 5 min.mp3`.
4. The bytes are written. For MPEG audio and for AAC the clip begins at the
   beginning of a frame, so that a player reads it without a noise at the
   start. The frames are found by `recording/MpegFrameAligner.java`, which
   rejects the bytes that only look like a frame.

The clip is written on a thread of its own, so that the player keeps
playing while the file is written.

### 2.9 The screen

* The panel of the **time shift** stands above the list of the recordings.
  It says how much the buffer holds, and it has the button that saves a part
  of the stream. The menu offers only the lengths that the buffer really
  holds.
* The indicator of the running recording in the player shows the **time**
  that the recording runs, next to the number of the bytes.
* The recordings of the list can be played, renamed, given to another app
  and thrown away.

### 2.10 The reading of a number out of the preferences

`utils/PreferenceValues.java` reads a number out of the preferences, whether
the preference wrote a number or a text. The rule is in a plain class, so
that it can be checked in a unit test:

```java
public static int asInt(@Nullable Object value, int fallback)
```

The setting of the seconds before the recording and the setting of the
buffer of the time shift are read with it.

### 2.11 Android Auto

**Nothing was added to Android Auto.** The only actions that the car sees
are the ones of the transport and the rewind:

```java
// PlayerService.java
playbackStateBuilder.addCustomAction(
        new PlaybackStateCompat.CustomAction.Builder(
                CUSTOM_ACTION_REWIND, ...
```

A recording must not start by accident while the car is driving, so no
recording action is exposed to the car, and the recording of the station
that the car plays has to be started in the app.

### 2.12 A recording that was cut short is not lost

A recording that is cut short by the death of the app or by a change of the
station used to stay a **pending** entry of MediaStore for ever: the entry was
made with `IS_PENDING = 1`, and nothing set it free when the writing stopped.
Such an entry is invisible to every other app, and the file of it is never
brought into the collection of the system.

`recording/RecordingJournal.java` keeps a list of the entries that are open,
in the preferences of the app. When the app starts, the list is read and
every entry that is still open is finished, so that the file of a recording
that was cut short is published and can be played.

The entries that MediaStore still holds as pending are looked for as well,
with the argument `MediaStore.QUERY_ARG_MATCH_PENDING`, so that a recording
that was cut short is found even when the journal was lost.

### 2.13 The indicator of the recording

The indicator of the running recording stands in a **fixed row** above the
buttons of the player, and not in the part of the player that is scrolled. It
shows the time that the recording runs and the number of the bytes that were
written. Before this phase it stood in the scrolled part, so that it was not
to be seen when the player was scrolled down or when the keyboard of the
search lay over it.

### 2.14 The transport stream is recognised before the audio

The head of the stream is looked at first. A stream that begins with the sync
byte of a transport stream, and that repeats it after 188 bytes, is a
transport stream, whatever it carries inside. The search for the first frame
of the audio runs only when the head does not tell the container:

```java
// AudioContainerSniffer.java
final AudioContainer head = sniff(data, offset, length);
if (head == AudioContainer.MPEG_TS) {
    return head;
}
```

The rule has a unit test, `theAudioInsideATransportStreamDoesNotMakeItPlainAudio`,
that builds a transport stream with the audio of MPEG inside it and says that
the stream is a transport stream and not plain audio.

### 2.15 The checks do not touch the list of the favourites

The list of the favourites belongs to the user. The app keeps it in the file
of the preferences, and the database holds only a **copy** of it, so that the
search for the favourites and the list of the car find the stations:

```java
// StationRepository.java
public void syncFavouriteFlags(List<String> favouriteUuids) {
    database.stationDao().clearAllFavourites();
    for (String uuid : favouriteUuids) {
        database.stationDao().setFavourite(uuid);
    }
}
```

Every save of the list therefore writes the flag of **all** the stations of
the database: a list that is short takes the flag away from every station
that is not in it. The list of the file and the copy of the database can
drift apart, and the next save of the list makes the copy of the database
follow the file.

The checks of this phase are careful with that:

* The check of the recording reads the list **before** it starts and **after**
  it ends, and says so when the list has changed. The check does not mark a
  station of its own as a favourite, and it does not need one: the station of
  the check is found with the search of the app, and the list of the
  favourites is only read.
* The script that writes the setting of the buffer of the time shift writes
  the whole file, because the app writes it that way as well. It takes a copy
  of the file before the write, counts the keys of the file before and after
  it, and puts the copy back when a key was lost.
* The stations that the checks of this phase have added are taken out of the
  list of the favourites again, with the button of the player, so that the app
  itself writes the list and brings the copy of the database in step with it.

### 2.16 The recording of a transport stream goes into the collection of the video

The rule that says in which collection of MediaStore a recording belongs is
in one place, `recording/RecordingMediaKind.java`, and it is pure, so that a
unit test can hold it to it:

```java
// RecordingMediaKind.java
public static RecordingMediaKind of(String mimeType) {
    if (mimeType == null) {
        return AUDIO;
    }
    final String type = mimeType.trim().toLowerCase(Locale.US);
    if (type.startsWith("video/")) {
        return VIDEO;
    }
    return AUDIO;
}
```

`recording/RecordingStorage.java` uses the rule for the entry of the
recording, for the folder it stands in and for the search of the recordings
that were cut short. `recording/RecordingsManager.java` reads the list of the
recordings from both collections, so that a transport stream is in the list
as well.

The folder follows the collection, because MediaStore does not let the
collection of the video keep its files in Music:

| Kind of the recording | Collection of MediaStore | Folder |
|---|---|---|
| the audio (`audio/*`) | `content://media/external/audio/media` | `Music/Recordings` |
| the video (`video/mp2ts`) | `content://media/external/video/media` | `Movies/Recordings` |

A failure of the storage can no longer take the app down. The exception of
MediaStore is turned into an IOException, and the recording is given up with
a message instead of a crash.

The type of the file is `video/mp2ts`, and that is not a detail. MediaStore
has its own type for a transport stream, and it gives the name of the file
the extension that belongs to the type. With the type `video/mp2t` it added
an extension of its own to a name that already had one:

| The name that the app asked for | The name of the file | The type of the file |
|---|---|---|
| `Station - Date - Time.ts` | `Station - Date - Time.ts.m2ts` | `video/mp2ts` |
| `Station - Date - Time.m2ts` | `Station - Date - Time.m2ts.ts` | `video/mp2ts` |
| `Station - Date - Time.ts` with the type `video/mp2ts` | `Station - Date - Time.ts` | `video/mp2ts` |

The name of the recording is the name that the user sees, so it is written
with the type that MediaStore itself uses.

### 2.17 A recording that has ended takes no more bytes

The state of a recording that runs is in one place, `recording/RecordingState.java`,
and it is pure. The rule it holds:

> The bytes of the stream keep coming after the recording has ended. They do
> not belong to the recording any more, and the file of the recording is
> closed at that moment. They must not throw the recording away.

```java
// RecordingsManager.java
public void onBytesAvailable(byte[] buffer, int offset, int length) {
    if (!state.acceptsBytes()) {
        return;
    }
    ...
```

### 2.18 A copy of the preferences can look like a file in UTF-16

On the 3rd of November a copy of the file of the preferences was found that
began with the byte order mark of UTF-16LE (`FF FE`), while its own head said
`<?xml version='1.0' encoding='utf-8' standalone='yes' ?>`. A file like that is
read by the app as if it were empty, so the list of the favourites, the history
and the directory of the radio browser would be gone.

**The file on the phone was never in UTF-16.** The two copies hold the same
text:

| what | the size | the first bytes | the text |
|---|---|---|---|
| the file on the phone | 1,147,139 B | `3C 3F 78 6D 6C 20 76 65` | UTF-8 |
| the copy of the pull | 2,293,590 B | `FF FE 3C 00 3F 00 78 00` | UTF-16LE |

The hash of the text of the copy, read as UTF-16, is the same as the hash of
the file of the phone **as it was at 01:35**:

```
c6accb3c2ec009ac69e82d0ca66f7c49ff5d8de2237a68fae742c361355d5c0f
```

The write of `01:35:22` is the write of the app itself. The app writes the
file again from time to time — at 03:55:00, when the build of the
reliability phase was started, and at 06:23, when the build of this phase
was stopped — so the hash of the file moves, and the comparison above is
with the file of that time. The file was already in UTF-8 when the copy
was pulled at 01:41; it is still in UTF-8 (**the copy of the evening holds
1,146,533 bytes and the file of the phone is 13 bytes smaller — 1,146,520 —
because that copy came through the shell of adb and its pty adds a byte to
every line; head `3C 3F 78 6D 6C 20 76 65`, and `e6614b32…acd14` is the hash
of the copy, not of the file**), and the keys of the user are still in it: 10
keys, the list of the favourites with 40 stations, the copy of the directory
with 1,000 and the history with 14.

The cause is the shell of Windows. A pull that is written with a redirection is
written as **UTF-16LE with a byte order mark**, because that is what the
redirection of the shell of Windows writes:

```powershell
adb shell "run-as net.programmierecke.radiodroid2 cat <preferences>" > out.xml
```

A pull of the same file in that way has the same size (2,293,590 B) and the
same first bytes as the copy that was looked at (§6.4).

The rule that comes out of it:

> A copy of the file of the preferences is pulled as **bytes**, the bytes are
> looked at before they are used, and a copy that is not in UTF-8 is never
> written back to the phone.

**And this rule was not held everywhere: the readers of the file read it
through the shell of adb.** `adb shell run-as … cat` gives the output of a
pty, and that pty works in **both** directions: on the way out it turns every
LF of the file into a CR LF, and on the way in it takes the CR away again.
The measurement, on the device, on the file of the user
(`scripts/measure-pty.py`):

    adb shell (pty)        1,145,878 bytes, 13 CRLF, 0 bare LF
    adb exec-out           1,145,865 bytes, 0 CRLF, 13 bare LF
    the pty gives 13 bytes more — one for every line of the file

**So a writer that pipes the bytes into the phone puts the bytes of the app
back into the file** — the CR is taken away on the way in: two lines with LF
came back unchanged, two lines with CR LF came back without the CR. **A
writer that reads through the pty and pushes what it read does leave a CR at
the end of every line**, and a second round over that file leaves two: that is
the state the file of the phone was in at 10:42, **26 CR and 13 LF**. The same
file, read the two ways: **1,146,542 bytes against 1,146,555**. (`adb push` is
byte-exact: a file of 14 bytes with three lines came on the device with 14
bytes and no CR.)

**And which writer did that is in the scripts themselves: one of the five
writers of that time, not all of them.** Before the rule was put in one place
(the commit `779d094` of 10:49), `set-timeshift.py` read the file through the
pty and **pushed** what it had read — that is the writer that left the CRs in
the file of the user.
`radio-browser-outage.py` read it through the pty as well, but it **piped** the
bytes into the phone, so it wrote the bytes of the app back and did no harm;
the same is true of the outage check of the other phase of the 1st of November,
which put the dead proxy in and took it out again — **that check wrote the
file, and what it wrote were the bytes the app had written, so the file of the
user was not damaged by it.** The other three read the file with `exec-out` and
pushed it: byte-exact.

The file is read with `adb exec-out` everywhere now, the pull reads it the
same way, and the file of the user was put back into the form that the app
writes: **1,146,516 bytes, sha256 `2166ada2…`, 13 lines that end with LF**,
the ten keys of the user in it (the favourites with 40 stations, the copy of
the directory with 1,000 and the history with 14) and the database at (2309,
34, 2286). The writer of the workspace is byte-exact: the same size and the
same hash before and after a write. §4.18 holds the work.

### 2.19 The screen of the stations emptied the copy of the radio browser

The checks of this phase drive the app, and the app writes the copy of the
directory of the radio browser under the key `default` when the screen of the
stations opens. That screen did:

```java
// FragmentStations.java, before
queue.clear();     // writes the list that is there: an empty one
queue.addAll(radioStations);  // fills the list in memory, writes nothing
```

So the copy that keeps the app usable when the network is not there was
written empty, and the list that followed was never written. The defect was
found in the worktree of **Phase 5** (commit `e3fb2472`, branch
`feature/phase5-playback-reliability`), which is not merged. It is **ported
here word for word**, so that the two branches carry the same fix and merge
without a conflict:

* `radiobrowser/DirectoryList.java` — the rule in a plain class, without
  Android: an answer of the radio browser that holds no station does not
  replace the saved list.
* `StationSaveManager.replaceTheList()` — the new list is put in place and
  written **in one go**, instead of writing an empty list first.
* `FragmentStations` — uses the rule and the new method.
* `radiobrowser/DirectoryListTest` — two checks of the rule.

The change is in the product, not only in the checks of this phase, because
the screen is opened by the app itself and by the checks of both phases. The
proof that the fix works is in the run of §4.7: the copy of the directory held
**the same 1,000 stations before and after** the run, with the same hash.

---

## 3. The matrix of the formats

The column *recording* says whether a station of that format can be written
into a file. The column *part of the stream* says whether the buffer of the
time shift can save a part of it.

| Format of the station | Recognised by | File of a recording | Part of the stream | Measured on the device |
|---|---|---|---|---|
| MPEG audio, layer 3 (the usual Icecast and Shoutcast stream) | the sync word of a frame | `.mp3`, `audio/mpeg` | yes | **yes**, §4.1 and §4.5 |
| AAC in an ADTS stream | the sync word of a frame, layer `00` | `.aac`, `audio/aac` | yes | not measured |
| Ogg with Vorbis or Opus inside | the magic number `OggS` | `.ogg`, `audio/ogg` | yes | not measured |
| FLAC | the magic number `fLaC` | `.flac`, `audio/flac` | yes | not measured |
| A transport stream of an HLS stream | the sync byte `0x47` every 188 bytes | `.ts`, `video/mp2ts` | yes | **yes**, §4.6, §4.7 and §4.8 |
| An ISO media file of an HLS stream in fMP4 | the name of the box | `.m4a`, `audio/mp4` | yes, with a note | not measured |
| A wave file | `RIFF` and `WAVE` | `.wav`, `audio/wav` | yes | not measured |
| A format that is not known | — | **refused**, with a message | **refused**, with a message | — |

Two notes that belong to the table:

* A transport stream is not an audio file. It is written as it is, and it is
  named `.ts`, because that is what it is. A player that reads transport
  streams plays it; a player that does not, does not.
* The parts of a fragmented ISO media file are put together into one file.
  The result is a valid fragmented media file, but the players that expect
  a plain media file may refuse it.

---

## 4. What was measured on the device

The phone of the check is a **moto g power 5G (2024)** with **Android 15**.
The script of the check is `scripts/phase4-check.py`, the stream comes from
`scripts/stream-server.py` through `adb reverse tcp:8099 tcp:8099`.

The station of the check carries the metadata of an icy stream
(`icy-metaint: 16000`), so that the path of the metadata is really walked.

The files are **read on their own** after they are pulled off the device:
the frames of the audio are walked, and a place where the structure breaks
is named.

The results of the run are in `device-report.txt` of this folder, and the
pictures of the screen are in `screens/`.

### 4.1 The recording

| What was measured | What the check says |
|---|---|
| The server serves the metadata | `the server answers with the interval of the metadata: 16000`, the first bytes of the stream are `ff fb 90 00 …` |
| The indicator of the recording | `the indicator says: 00:00, 26.1 KB` — the time and the number of the bytes, in the row above the buttons of the player |
| The file of the recording | `Phase_4_Icy_-_Rad_2026-11-02_22-29.mp3: 613824 bytes, 1472 frames, 38452 ms, the audio breaks at 613824` |
| The frames of the file | **1472 whole frames** of 417 bytes, and the audio **breaks at the last byte of the file**: there is no broken place in the file |
| The metadata of the stream | **none** in the file: the metadata of the stream is taken out |
| The extension of the file | `.mp3`, and the container was read out of the bytes, not guessed |

613,824 bytes are **exactly** 1,472 frames of 417 bytes. The file is a
complete MPEG audio file of 38.5 seconds of audio, and the frames fit
together.

The same check was run with the build of before the fix of the metadata of
the icy stream: the file was **shorter** than the stream it recorded, and the
walk of the frames found the break at the first block of the metadata. The
files of that build are in `before-the-fix/`, the file of the build of now is
in `after-the-fix/`, and the walk of the frames of both is in the `README.md`
of that folder.

### 4.2 A change of the station ends the recording

| What was measured | What the check says |
|---|---|
| The indicator before the change | `the indicator says 26.1 KB before the change` |
| The indicator after the change | `the indicator says 26.1 KB before and None after the change` |
| The files | `the device holds 2 recordings` — the recording of the first station is a file of its own |

The file of the first station carries the first station only.

### 4.3 A recording that the death of the app cuts short

| What was measured | What the check says |
|---|---|
| The file of the recording that was cut short | `the recording that was cut short is kept` |
| The entry of MediaStore | `the file of the recording that was cut short is published` — the file does not lie under the name of a pending file any more |
| The rows of MediaStore | `MediaStore holds 3 entries of the recordings`, and `no entry of the recordings is pending any more` |

The recording that the death of the app cuts short is **kept and published**.
Without the journal of the open entries it was an invisible file that no app
could read and no app could delete.

### 4.4 A recording while the screen is off

| What was measured | What the check says |
|---|---|
| The screen of the phone | `the device says: mWakefulness=Dozing` |
| The file of the recording | `720576 bytes` before the screen was off, `1307712 bytes` after it |
| The proof | the **size of the file** grew by 587,136 bytes while the phone dozed |

The indicator of the recording cannot be read while the phone shows its lock
screen, and the processor of the phone sleeps while it dozes. The size of the
file is therefore the proof that the recording ran on.

### 4.5 The saving of a part of the stream

| What was measured | What the check says |
|---|---|
| The buffer | the page says `02:20 in the buffer`, and the menu offers `Save everything in the buffer (02:31)` — only the length that the buffer really holds |
| The action | `the action to save a part of the stream is there` |
| The file of the part | `Phase_4_Icy - 2026-11-02 - 23-57 - 2_31.mp3: 4014876 bytes, 9628 frames, 251506 ms, the audio breaks at 4014876` |
| The frames of the file | **9,628 whole frames** of 417 bytes, and the audio **breaks at the last byte of the file**: there is no broken place in the file |
| The metadata of the stream | **none** in the file |
| The name of the file | the station, the date, the time and the length of the part: `Phase_4_Icy - 2026-11-02 - 23-57 - 2_31.mp3` |

4,014,876 bytes are **exactly** 9,628 frames of 417 bytes. The clip holds
**4 minutes and 11 seconds** of the stream, and every frame of it is whole.
The file of the clip is in `after-the-fix/`, and the report of the run is in
`clip-report.txt`.

The clip is made of **eleven** parts of the buffer, and the parts follow one
another without a gap and without a byte that is twice in the file. The log
of the app names every part, with the place in the file and the number of the
bytes that belong to the clip:

```
The part of the buffer: part-1.bin at the byte 174992, 198640 bytes belong to the clip
The part of the buffer: part-2.bin at the byte 0, 400320 bytes belong to the clip
...
A part of the stream was saved: Phase_4_Icy - 2026-11-02 - 23-57 - 2:31.mp3, 4014876 bytes
```

The label of the buffer stood still in the run of the seventh: it said
`00:13 in the buffer`, while the menu of the same moment said `02:20`. The
label was **not refreshed** when no recording ran, because the timer of the
page was stopped with the panel of the recording. The timer of the page now
runs as long as the page is open, and the label follows the buffer.

### 4.6 The recording of a transport stream

The server of the workspace serves a real transport stream:
`http://127.0.0.1:8099/stream/ts`. The stream carries the table of the
program, the table of the map, the clock of the program and the audio of
MPEG in the packets of PES. The check of the phone records that station and
reads the file that comes out with a reader of its own,
`scripts/inspect-ts.py`.

| What was measured | What the check says |
|---|---|
| The player | `the player plays the station` |
| The recording | `the recording runs` — the file of the recording was `.pending-1794295652-Phase_4_TS_-_-_2026-11-03_02-27.ts` while it ran |
| The publication | `the recording is published` — the name of the file is final |
| The name of the file | `Phase_4_TS_-_-_2026-11-03_02-27.ts`: the station, the date, the time and the extension of the container |
| The file | **958,800 bytes**, which are **5,100 packets** of 188 bytes |
| The sync byte | **not one packet** of the 5,100 does not begin with `0x47` |
| The tables of the program | **42 tables of the pattern and 42 of the map, every one of them with a right CRC** |
| The clock of the program | in **5,016 packets**, and it **never goes backwards**; it runs over **54,460 ms** |
| The audio inside the stream | **2,090 frames** of MPEG, about **54,595 ms**, and **all 2,090 fit together** |
| The result | `the recording is a whole transport stream` |

The clock of the program and the audio inside the stream agree: 54,460 ms
against 54,595 ms. The file is a transport stream, and the audio in it is
whole.

> **The first run of this check was not a proof.** The numbers it gave were
> **952,032 bytes, 5,064 packets and 2,075 frames**, and the audio inside them
> was **broken**: the reader counted the heads of the frames without checking
> that the frames fit together, and the server of the workspace was losing
> eight bytes in every packet. The cause and the numbers are in **§4.7**.

Three defects were found with this check, and they are fixed: the container
of a transport stream was taken for plain audio (§1.14), the recording of a
transport stream took the app down (§1.15), and the recording was thrown away
because of the bytes that came after it had ended (§1.16).

**What the check did not show:** the indicator of the recording was not seen
(`the indicator of the recording says: None, None`). The player of a
transport stream is busy — with the broken stream of the first run it went
from `Playing` to `PrePlaying` and back every hundred milliseconds, and the
log of the app counted **224 underruns** in 57 seconds with 60 buffering
events. With the stream of the server in order (§4.7) the same run has **0
underruns** and **1** buffering event, and the indicator is still not seen:
the eye was not there. The file of the recording is the truth here, and it is
whole.

### 4.7 A correction: the audio inside the stream was broken, and the server was the cause

The check of §4.6 proved that the **structure** of the recording is a
transport stream: the packets, the tables, the clock. It did **not** prove
that the **audio inside** the stream is whole, because the reader
`scripts/inspect-ts.py` counted the heads of the frames and did not check
that the frames fit together.

The fault was in the **server of the workspace**, not in the app. A packet
that carries the clock of the program gives eight bytes to the field of the
adaptation, so it holds **176** bytes of payload and not 184. The server cut
the packets of PES into chunks of **184** bytes, and the eight bytes that did
not fit were thrown away: **eight bytes lost in every packet**, 88 bytes in
every packet of PES, which is a fifth of a frame of the audio. The audio of
the stream was broken from the first packet to the last.

The finding is of the **Phase 5** worktree, which read the stream of the
server without the app in between and put the cause on the server. The Phase
4 session had put the cause on the player, and **that was wrong**.

Two things were changed:

* the server cuts the packets of PES into the room that the packet really has
  (176 bytes), and it writes the length of the packet of PES, so that the
  padding of the last packet is not read as audio;
* the reader `scripts/inspect-ts.py` now **proves** that the frames fit
  together: a frame has to be followed by the head of the next frame at
  exactly the place where it ends.

The reader says the difference on the same file:

| The recording of the run `xt16` (the server before the fix) | The stream of the server after the fix |
|---|---|
| 1,260 frames of audio | 156 frames of audio |
| **0 frames that fit together** | **155 frames that fit together** |
| 1,260 frames that do not fit | **0 frames that do not fit** |
| `the result: the stream is broken` | `the result: the stream is whole` |

The same defect was measured **from the other side** by the worktree of Phase 5,
which read the stream of the broken server over plain HTTP, without the app in
between: the frame headers of the PES arrive **401, 401, 401, 393 bytes apart**
where a frame of the station is 417 bytes, so 88 bytes are lost in every packet
of PES. The packets themselves stay perfect — the sync byte is there, the clock
of the program never goes backwards and the audio arrives at 1x realtime — which
is why a look at the packets alone does not see the defect, and a look at the
frames does.

And the playback of the app changes with it, because the player had nothing
but noise to decode:

| The playback of the stream | Before the fix of the server | After the fix of the server |
|---|---|---|
| The underruns of the audio | **461** in 70 s | **0** |
| The buffering events | **443** | **1** |
| The longest buffering | 5,307 ms | 2,590 ms |
| The time that the app was playing | 56,977 ms of 70,189 ms | 61,476 ms of 64,198 ms |
| **The audio that was really rendered** | **8,416 ms** | **58,639 ms** |
| The first sound | 2,937 ms | 2,832 ms |
| The errors, the stalls, the reconnects | 0 | 0 |

The player was never the cause of the underruns of a transport stream. The
stream of the server was.

**The player had a gap of its own, and it is closed now.** With the broken
stream the player went back to the buffering state again and again — the phase
of the reliability measured it at 0.45 to 9.6 times a second, depending on the
run — and it never came out of it: there was no error, the bytes did arrive, and
the player was ready again every 113 ms, so none of the three watches of the
playback fired. The user heard gaps and got no explanation. The phase of the
reliability closed that gap with a rule that counts the returns and hands the
decision to open the stream again to the reconnect controller, which owns the
attempt budget and the backoff (§2.5 and §2.6 of its report). The number of the
loops is in the metrics of the playback (`playback_loops`).

### 4.8 The route of an xtream server

The stations of the app that come from an xtream server have their address in
the form `http://<host>/xtream/live/<user>/<pass>/<number>.ts`. The server of
the workspace answers that address with the **same** transport stream, and the
station "Xtream Radio 1" of the phone points at it. The check plays that
station — it adds nothing to the data of the user and takes nothing away — and
records it.

| What was measured | What the check says |
|---|---|
| The player | `the player plays the station of the xtream server` |
| The first sound | `first_audio_ms 2832` — the player has to read the tables of the program and the clock of it first |
| The underruns of the audio | **0** |
| The buffering events | **1**, of 2,590 ms |
| The stalls, the errors, the reconnects | 0, 0, 0 |
| The recording | `.pending-1794295075-Xtream_Radio_1_-_-_2026-11-03_02-17.ts` while it ran |
| The publication | `the recording is published` — the name of the file is final |
| The name of the file | `Xtream_Radio_1_-_-_2026-11-03_02-17.ts`: the station, the date, the time and the extension of the container |
| The file | **974,968 bytes**, which are **5,186 packets** of 188 bytes |
| The sync byte | not one packet of the 5,186 does not begin with `0x47` |
| The tables of the program | **43 tables of the pattern and 43 of the map, every one of them with a right CRC** |
| The clock of the program | in **5,100 packets**, and it **never goes backwards**; it runs over **55,372 ms** |
| The audio inside the stream | **2,125 frames** of MPEG, about **55,510 ms**, and **all 2,125 fit together** |
| The result | `the recording is a whole transport stream` |
| The data of the user | the copy of the directory of the radio browser and the list of the favourites are **the same before and after** — the same hash, 1,000 and 40 stations |

The server saw **one** connection for the station and **no** reconnect. The app
asked for the endpoints of the xtream server (`/statistics`,
`/api/nowplaying`) every two minutes; the server of the workspace does not
answer them, and the app goes on playing.

A transport stream has **no metadata of the ice**: the title of the media
session is `null`, and the app looks for the station in the list of the
satellite radio and does not find it (`no channel of the service belongs to
'Xtream Radio 1'`). That is what a transport stream is, and the name of the
file of the recording is built out of the station and the time of the day,
not out of a title.

### 4.9 The nine stations of the reliability phase, played with this build

The reliability phase of the workspace played **nine stations for four minutes
each** and wrote the numbers of every session into
`validation/phase5-reliability/sessions/`. Those sessions were played with a
build whose live path still threw away the bytes of the audio at every
metadata block of an icy stream, so the column of the bytes of that table is
a **lower bound**.

The same nine stations were played again with the build of this phase, whose
live path uses `players/exoplayer/IcyFrameStripper`, so that the bytes of the
audio are kept. The script is the same one
(`scripts/long-session.py`), the folders of the reports are different, and
the folder of the reliability phase was not written to: the script takes the
folder of the reports from the environment variable `RD_SESSIONS_DIR`.

**The build of that run is the code of this phase, and the commit of the
phase came after it.** The nine sessions ran between 02:35 and 03:30, and
the commit that carries the code of the phase (`97f1d263`) was written at
**03:36:18** — the string of the commit in the resources of the package is
the head of the branch at the moment of the build (`app/build.gradle`, the
function `gitHash`), so a package built before that commit carries the hash
of the commit before it. What the sessions prove is therefore the **code**:
the stripper of the metadata of the ice is on the phone, and it shows itself
in the bytes of the two stations that carry metadata blocks (the table below).

```powershell
$env:RD_SESSIONS_DIR='...\validation\phase4-recording\sessions-corrected'
python scripts\run-sessions.py --minutes 4
```

The table has the two runs side by side: the run of the reliability phase on
the left, the run of this build on the right.

| the station | the kind of the stream | the time to the first audio | the stalls | the rebuffering | the errors of the stream | the reconnects | the threads of the ring buffer | the bytes |
|---|---|---|---|---|---|---|---|---|
| Classic Rewind | the channel of a satellite radio | 4.7 s / **3.6 s** | 0 / 0 | 3 / 3 | 0 / 28 | 0 / 1 | 1 / 1 | 4.74 MB / **5.20 MB** |
| SiriusXM Hits 1 | the channel of a satellite radio | 4.6 s / **4.2 s** | 0 / 0 | 4 / **2** | 0 / 0 | 0 / 0 | 1 / 1 | 9.03 MB / **9.41 MB** |
| The Pulse | the channel of a satellite radio | 2.8 s / 3.7 s | 0 / 0 | 4 / 6 | 45 / 17 | 1 / 0 | 1 / 1 | 5.10 MB / 4.43 MB |
| Grateful Dead | a station of a playlist | 0.8 s / **0.7 s** | 0 / 0 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / **2** | 3.13 MB / 8.90 MB |
| Phish Radio | a station of a playlist | 1.3 s / **1.2 s** | 0 / 0 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 5.81 MB / **5.81 MB** |
| Xtream Radio 1 | a station of the playlist of a server | — / **2.9 s** | 0 / 0 | 7 / **1** | 7 / **0** | 6 / **0** | 0 / **1** | 0.00 MB / **4.22 MB** |
| Exclusively Prince | a station of the radio browser | 1.1 s / 1.2 s | 0 / 0 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 4.15 MB / **4.15 MB** |
| KEXP | a station of the radio browser | 2.4 s / **2.3 s** | 0 / 0 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 5.03 MB / **5.03 MB** |
| Melodia | a station of the radio browser without an extension | 2.8 s / 2.8 s | 0 / 0 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 5.94 MB / **5.94 MB** |

What the table says:

* **No stall in any of the nine sessions**, as in the run of the reliability
  phase. The correction of the live path does not change that.
* **The time to the first audio** is the same order of magnitude: 0.7 s to
  4.2 s against 0.8 s to 4.7 s.
* **The rebuffering** is the same: one event in six of the nine sessions.
* **The bytes are the same where the stream is the same, and higher where the
  correction of the live path had something to recover.** Phish Radio,
  Exclusively Prince, KEXP and Melodia are the same to the byte (+0.0 % to
  +0.1 %). Classic Rewind is **+9.6 %** and SiriusXM Hits 1 is **+4.3 %**:
  those two streams carry metadata blocks, and the bytes of the audio behind
  them are no longer thrown away. The **two** stations whose streams were not
  the same in the two runs are not a comparison, and the table says so: The
  Pulse carries discontinuities of the clock in both runs (**45** in the run of
  the reliability phase, **17** in this one), and Grateful Dead is a station of
  a playlist, which plays another recording each time — this run played the
  concert of 1987 ("Space").

The station of the playlist of a server is the one that changed the most:
the run of the reliability phase has **0 bytes, 6 reconnects and 0 readers**
for it, because the server of the workspace did not answer the route of an
xtream server at that time. With the server in order the station plays like
any other station.

### 4.10 The same station against two servers, and the two builds that played it

The station of the playlist of a server was measured against the two servers:
once against a server that serves the transport stream with the eight bytes
lost in every packet, and once against the server in order. There are two
pairs of it: the pair of the morning (03:11 and 03:30) is the table below,
the pair of the evening (06:04 and 06:22) is the one with the servers of this
phase. **The two halves of the pair of the evening did not run the same
build**, and the proof is in the code: the log of the run of the half in
order holds four statements that exist in the build of the reliability phase
and in no other commit of the two branches — `The ring buffer of the stream is
released.`, `The connection of the stream is closed by the app.`, `The
connection of the stream is closed.`, `The reader of the stream is
finished.`:

```
git grep -n 'The reader of the stream is finished' 0051cee9 -- app/src/main/java   -> 1 line
git grep -n 'The reader of the stream is finished' f649c77e -- app/src/main/java   -> 1 line
git grep -n 'The reader of the stream is finished' 97f1d263 -- app/src/main/java   -> no line
git grep -n 'The reader of the stream is finished' 1f6448f5 -- app/src/main/java   -> no line
git grep -n 'The reader of the stream is finished' 0209ef73 -- app/src/main/java   -> no line
```

The process that wrote them is pid 31628, and the exit information of the
file names the installation of 06:01:04 and the stop of 06:11:15 from the
shell. **The half with the stream in order was played with the build of the
reliability phase (f649c77e), the half with the broken stream with the build
of this phase (97f1d263).** The A/B with **one build on both sides** is §4.16
and §4.17: 1 rebuffering event and 96 % of the wall clock rendered against
the server in order, 658 and 663 events against the broken copy.

**The process and the build are two different things, and the exits of the
system tell them apart.** Every entry of that file is the **end** of a
process, and the reason of the entry says what ended it: `reason=16 (PACKAGE
UPDATED)` is an **installation** — the package on the phone was replaced — and
`reason=10 (USER REQUESTED) subreason=21 (FORCE STOP)` is a stop from the
shell. The entry of **06:01:04** (`reason=16`, pid 30553) is therefore an
**installation**, and it is the installation of the build of the reliability
phase: it replaced the package of this phase of 05:57:03. The script of this
phase installed nothing that night, so **the app of the session of this phase
(pid 31628) carried the build of the other phase**. The build of the broken
half is the one of this phase again, and its own file proves it: the app of
that half (pid 1655) carries neither the field `playback_loops` nor the lines
of the trace of the reader, and the installation that put it there is the
entry of **06:18:44**.

**What a capture can and cannot prove.** The proof of the build is the four
lines of the reader and the field `playback_loops`: they exist in the build of
the reliability phase and in no commit of this branch, and they **are** in the
capture of the process 31628. **The absence of a line of this branch proves
nothing.** This branch writes a line of its own when the buffer of the time
shift is created — "The buffer of the time shift keeps N minutes."
(`recording/TimeshiftManager.java`, the function `ensureSpool()`, which
`append()` calls) — and that line is missing in the capture of the process
31628. But it is missing in the captures of the runs of **this** build as
well: the run of 03:26 of §4.9, the broken half of 06:22, both halves of the
clean A/B of §4.16 and §4.17, and the two runs of the storm of §4.13. The
capture of the half in order of the clean A/B holds the **whole life** of the
app process — from its start at 09:56:52 to the stop at 10:01:25, 56 lines —
and the line is not in it either. The line is written when the buffer is
created, and a capture holds what the log of the device still has. In the
whole workspace the line stands **once**: in the log of the device of the
check of the merge, at 11:51:02.

**The build of a run is in the run itself.** The build of the phase of the
reliability writes **four** lines when it ends a stream — "The ring buffer of
the stream is released.", "The connection of the stream is closed by the
app.", "The connection of the stream is closed." and "The reader of the
stream is finished." — and the build of this branch writes none of them
(`git grep` finds them in `f649c77e`, in `0051cee9` and in the tree of the
merge `558fe66d`, and in **no** commit of this branch: `97f1d263` and
`2b7678f8` give nothing). The file of a run therefore says which build made
it, and no inference is needed:

| the file | the window of the log in the file | the lines | the build |
|---|---|---|---|
| `sessions-xtream-again/whole/xtream-radio-1.json` (this phase) | 06:04:39 – 06:09:04 | **4** | the reliability phase |
| `sessions-xtream-again/broken/xtream-radio-1.json` (this phase) | 06:22:54 – 06:23:05 | 0 | this phase |
| `sessions/xtream-radio-1-my-build.json` (the other phase) | 06:04:32 – 06:06:54 | **4** | the reliability phase |
| `sessions/xtream-radio-1-good-interrupted.json` (the other phase) | 06:56:51 – 07:00:51 | **4** | the reliability phase |
| `sessions/xtream-radio-1-clean.json` (the other phase) | 06:14:10 – 06:17:45 | 16 (four streams ended) | the reliability phase |
| `sessions/xtream-radio-1-good.json` (the other phase) | 07:05:36 – 07:09:56 | **4** | the reliability phase |
| `sessions/xtream-radio-1-good-fixed-build.json` (the other phase) | 08:25:40 – 08:30:12 | **4** | the reliability phase |
| `sessions/xtream-radio-1-broken-fixed-build.json` (the other phase) | 08:33:26 – 08:34:20 | **4** | the reliability phase |
| `sessions/clean-ab-in-order.json` (this phase) | 09:56:52 – 10:01:25 | 0 | this phase |
| `sessions/clean-ab-2-in-order.json` (this phase) | 10:06:08 – 10:10:22 | 0 | this phase |
| `sessions-corrected/xtream-radio-1.json` (this phase) | 03:26:19 – 03:30:48 | 0 | this phase |
| `merged-storm-check-2026-11-03/sessions-merged-storm/merged-storm.json` (this phase) | 12:53:40 – 12:54:29 | **4** | the build of the merge |

**The window of a row is the window of the log that the file holds, and not
the window of the run.** The script of a session keeps the **first 400** lines
of the log of the app, and the log of the device rotates, so the window of a
row can be a slice of the run. The file
`sessions/xtream-radio-1-broken-fixed-build.json` is the proof: its 400 lines
run from 08:33:26 to 08:34:20 — fifty-four seconds of a run of **244.6 s** —
and the **run** behind it is the run of **08:31 to 08:35:52** (13 readings,
the pid 19111 in all of them). The other phase names its runs by the window of
the run, and this table names the runs of the other phase by the file that
holds them, so that a reader of both documents finds the same run under the
same name.

The count is a count of whole lines, and the line "The connection of the
stream is closed by the app." holds the text of the line "The connection of
the stream is closed." — the script
`validation/phase4-recording/count-end-lines.py` walks both folders of the
workspace and prints the table. The last row is the cross-check of the merge:
the build of the merge writes the lines of the reliability phase, because it
holds its code.

**What the absence of the lines does not say.** It says that the run was not
made by the build of the reliability phase. That the runs of this phase were
made by the build of this phase is proved the other way round: by the record
of the installations of the phone, and by the stripper of the metadata of the
ice (the bytes of the two stations that carry metadata blocks, §4.9).

**The second mark, and what a file without a mark can say.** The other phase
counted the lines of the reader and found that there are **four** of them, not
three — the same number as the claim 29 of the results of this phase. The
field `playback_loops` and the four lines came at **two different moments**,
and each of them dates a build:

| the mark | it came with | the time |
|---|---|---|
| the field `playback_loops` | `bcc5d7e3` ("the player notices a stream that it cannot play") | **02:29** of the 3rd of November |
| the four lines of the reader | `f649c77e` ("write down the life of a reader of a stream") | **05:23** of the 3rd of November |

(The file `PlaybackMetrics.java` is older — the commit of the 27th of October
that added it — but the field came with the commit of 02:29, and the commit
before it, `be54d7ec` of the 2nd of November, does not have it. The command is
`git grep -c 'playback_loops' <rev> -- app/src/main/java`: one line for
`f649c77e`, for `0051cee9` and for the tree of the merge `558fe66d`, and
nothing for `97f1d263` and for the base `0209ef73`.)

So a file of a run says more than "whose build":

* it carries the field → a build of the branch of the reliability phase
  **after 02:29 of the 3rd of November**,
* it carries the four lines → such a build **after 05:23**,
* it carries **neither** → **not** a build of that branch after 02:29: it was
  the build of this phase, the base, or something older still.

**The rows of the table above that carry nothing are therefore runs of this
phase or of the base, and the record of the installations names them.** The
runs of 03:26, of 06:22, of 09:56 and of 10:06 all come after 02:29 and
carry neither mark, so they were not made by the branch of the reliability
phase. **And one row of §4.10.1 has no file at all**: the half with the
broken stream that was measured at 03:11 (655 events) was never written into
a file of this phase, so no mark can name its build — the number stands as a
number of that window.

**The nine stations of §4.9 are in the same case.** Their files carry neither
mark, so they were not made by a build of the branch of the reliability phase
after 02:29; what they prove is the **code** — the stripper of the metadata of
the ice is on the phone, and it shows itself in the bytes of the two stations
that carry metadata blocks — and not the name of a commit.

| the station "Xtream Radio 1", four minutes | the stream with the eight bytes lost | the stream in order |
|---|---|---|
| The rebuffering | **655** events | **1** event |
| The jumps of the position | **34**, the longest 6,418 ms | **0** |
| The errors of the stream | 0 | 0 |
| The reconnects | 0 | 0 |
| The bytes | 4,213,456 | 4,215,712 |
| The threads of the ring buffer | 1 | 1 |

The player is not the cause of the underruns of a transport stream. The
stream is.

**Where the two halves of that table come from.** The half with the broken
stream was measured at 03:11, when the copy of the broken server of the
reliability phase held the port 8099 of the machine: it took that port at
03:04:30. The half with the stream in order was measured at 03:30, when the
server in order was on the port again. The two halves answer the question
the table asks, but the first one was measured against a server that the
other phase had started, and **the numbers of it were never written into a
file of this phase** — only the second half is in the evidence
(`sessions/xtream-radio-1.json`).

**The same experiment again, with the servers of this phase.** Because of
that, the experiment was made a second time on the 3rd of November, in the
evening, with the two servers of the workspace under the control of this
phase: the server in order on **8099** and the copy that cuts the PES into
184 bytes on **8101**. The phone and the station are the same, and only the
server that the tunnel of the phone points at is different
(`adb reverse tcp:8099 tcp:8099` and `adb reverse tcp:8099 tcp:8101`).

**The two halves of that run did not run the same build**, and the files say
so. The half with the stream in order was measured with the build of the
reliability phase (f649c77e), the half with the broken stream with the build
of this phase (97f1d263). Two marks in the files decide it. The metrics of
the half with the stream in order carry the field `playback_loops`, and that
field exists only in the branch of the reliability phase
(`PlaybackMetrics.java`); the metrics of the broken half do not carry it. And
the log of the half with the stream in order carries the lines of the trace
of the reader ("The reader of the stream is finished", "The connection of
the stream is closed by the app."), and those lines exist only in that branch
as well. The builds are named here because the numbers of the two halves are
not a comparison of two servers with one build.

| the station "Xtream Radio 1", the 3rd of November | the stream in order (8099) | the stream with the eight bytes lost (8101) |
|---|---|---|
| The build on the phone | f649c77e (the reliability phase) | **97f1d263 (this phase)** |
| The rebuffering | **1** event (2,602 ms) | **676** events (19,608 ms) |
| The underruns of the audio | **0** | **1,264** |
| The jumps of the position | **0** | **36**, the longest 8,281 ms |
| The errors of the stream | 0 | 0 |
| The reconnects | 0 | 0 |
| The stalls | 0 | 0 |
| The bytes | 1,929,256 | 4,213,456 |
| The threads of the ring buffer | 1 | 1 |
| The time to the first audio | 2,875 ms | 2,799 ms |

**The times of this section are the clock of the device, and that is the clock
of this machine.** The exits of the system, the lines of the log and the
scripts of the sessions all carry the same clock, and it was measured at five
places of the day: the test of the time shift began at **07:29:58** on the
machine and the app wrote its first line at **07:34:11** on the device; the
check of the rule of the loop began at **09:08:02** on the machine and the
app of the process 21175 wrote at **09:10:32** on the device; the package of
the second clean A/B went on the phone at **10:05:41** on the machine and the
device recorded `lastUpdateTime=2026-11-03 10:05:40`; the storm in the build
of the merge put its package on the phone at **12:50:41** on the machine and
the device recorded the same second; and the force-stop at the end of that
window stands at **12:55:14.635** in the exits and at **12:55:15** in the
script. The table above can therefore be read against the times of the
scripts of both phases, and the readings of the other phase — "the process
21175, started at 09:08", "the package was updated at 09:42:19" — are the
same clock and not a different one.

**The comparison with one build on each side.** The table above has two
builds in it, so the numbers of its two halves are not compared here. The
pairs with one build each are these:

| the build | the stream in order | the stream with the eight bytes lost |
|---|---|---|
| **97f1d263** (this phase) | **1** event, **0** underruns — the clean A/B of §4.16 and §4.17 (the runs of 09:56 and 10:06, with the package of the phase: 2,572 ms and 2,601 ms). The run of 03:26 of §4.9 is the **code** of this phase, but not yet its commit (it was written at 03:36): the stripper of the metadata of the ice is on the phone there (the bytes of the two stations that carry metadata blocks are the proof) | **676** events, **1,264** underruns, **36** jumps — the run of 06:22 |
| **f649c77e** (the reliability phase) | **1** event, **0** underruns — the run of 06:04 and the run of 07:05 | **21** events, **162** underruns — the run of 06:13:45, and it is a **mixed** run: the first 78 s came from the broken copy, the last 161 s from the server in order (§4.10.1) |

So the broken stream makes the storm on **both** builds, and what the builds
differ in is the count of the storm: the rule of the loop of the reliability
phase bounds it, and the recording code of this phase does not touch it
(§4.13 measures that).

**And the A/B with both halves in one session, with the build of this phase:
§4.16 and §4.17.** The pairs above come from two sessions for each build.
The clean A/B of §4.16 and §4.17 is one session per half with the build of
this phase on the phone for **both** halves: the half with the stream in
order — 1 rebuffering event, 0 underruns, 0 jumps of the position, 96 % of
the wall clock rendered; the half with the broken stream — 658 and 663
rebuffering events, 1,214 and 1,223 underruns. It was measured twice, in
both orders of the halves, and the order changes nothing.

The bytes of the broken half are **4,213,456** — the same to the byte as the
bytes of the first measurement of the broken half, the one that was made
against the copy of the other phase: the same stream, the same player, the
same result. The rate of the bytes is the same in the two halves (**17,531**
and **17,550** bytes a second), so the broken stream does not lose a byte on
the wire: it **corrupts** them.

Two things are not the same in the two halves, and both are in the files of
the runs. The numbers of the first half cover the **last 110 s** of the four
minutes, because **each of the two scripts cut the other**: every script of
the workspace stops the app with `am force-stop` before it opens a station, and
the two scripts ran at the same time on the same phone.

The exits of the system say who did what, and the pids in the two files of the
runs say it too:

| the time | what the system says | whose run it was |
|---|---|---|
| 06:02:20.347 | the app (pid 30962) is stopped from the shell — `reason=10 (USER REQUESTED) subreason=21 (FORCE STOP)` "from pid 31274 and uid 2000" | the **start of the script of the reliability phase**; the app comes up again as pid 31300 and the station plays from 06:02:56 |
| 06:04:30.464 | the app (pid 31300) is stopped from the shell — "from pid 31611 and uid 2000" | the **start of the script of this phase**; the app comes up again as pid 31628 and resumes the station by itself at 06:05:04 |
| 06:06:54 | the script of the reliability phase stops the playback (its four minutes are over) | the playback of the session of this phase ends here, after **110 s** |
| 06:11:15.305 | the app (pid 31628) is stopped from the shell — "from pid 32287 and uid 2000" | the start of the second half of the A/B of this phase, the broken stream |

The files of the two runs say the same thing with their readings: the file of
this phase (`sessions-xtream-again/whole/xtream-radio-1.json`) carries the pid
**31628** in all 13 of its readings, so the run of this phase only ever saw
the app that came up after the force-stop of 06:04:30 — **the force-stop of
06:04:30 was the start of the script of this phase**. The file of the other
phase (`validation/phase5-reliability/sessions/xtream-radio-1-my-build.json`)
carries the pid **31300** in its first reading (20.4 s after the start of that
run) and **31628** in its last one, so that run was already running before
06:04:30 and went on after it.

Both files carry the same numbers (duration 110,050 ms, first audio 2,875 ms,
1 buffering event of 2,602 ms, 1,929,256 bytes), because both scripts read the
log of the **same** playback: the one of 06:05:04 to 06:06:54.

So the first part of the session of the other phase — 06:02:56 to 06:04:30,
**97 s** — was clean as well: 0 underruns, 1 buffering event of 2,598 ms, 0
errors, 0 stalls, 1 reader. The numbers of the broken half cover the whole
four minutes, because the player was in its loop the whole time. The exits of
the app of both runs are in the evidence
(`sessions-xtream-again/exit-info.txt`).

The first reading of this section named the script of the other phase as the
one that stopped the app at 06:04:30 and the script of this phase as the one
that stopped the playback at 06:06:54. The pids of the two files show that it
is the other way round, and the report of the other phase carries the same
correction.

And the numbers of the broken half are not the numbers of the first
measurement to
the point: the rate of a broken stream is not a constant (676 events here,
655 there, and between 0.45 and 9.6 returns to the buffering state a second
in the runs of the workspace), so the limits of a rule that watches such a
stream have to come from the lowest rate that was ever measured, not from
one run.

The two files of the runs are
`sessions-xtream-again/whole/xtream-radio-1.json` and
`sessions-xtream-again/broken/xtream-radio-1.json`.

### 4.10.1 Which server answered which run — the log of the servers

The table above cannot be read without knowing which server stood behind the
tunnel of the phone in each run. The log of a server is the witness: the app
always asks for `http://127.0.0.1:8099/…`, and the server that answers it
writes a line for every answer. The tool that reads the log is
`scripts/place-stream-traffic.py` of the workspace, the evidence is
`server-log-2026-11-03/server-log-placement.txt`.

| the run | the file | the build | the server that answered it |
|---|---|---|---|
| 06:02:55 – 06:06:54, the good half | `sessions-xtream-again/whole/xtream-radio-1.json` | f649c77e | **the server in order** (8099), in two pieces: 96 s and 109 s |
| 06:13:45 – 06:17:50 | `validation/phase5-reliability/sessions/xtream-radio-1-clean.json` | f649c77e | **both**: the broken copy for the first 78 s, **the server in order for the last 161 s** |
| about 06:19 – 06:23:05, the broken half | `sessions-xtream-again/broken/xtream-radio-1.json` | 97f1d263 | **the broken copy** (8101) — nothing of the phone is in the log of the server in order |
| 07:05:56 – 07:09:57 | `validation/phase5-reliability/sessions/xtream-radio-1-good.json` | f649c77e | the server in order |
| 07:09:45 – 07:13:45, the broken half of the reliability phase (no file of its own) | — | f649c77e | **both**: the broken copy for the first 143 s, **the server in order from 07:12:08 to 07:13:45** |
| 07:30:43 – 07:34:43 and 07:36:36 – 07:40:36, the storm | `storm-2026-11-03/sessions-timeshift-on/…` and `…/timeshift-off/…` | 97f1d263 | **the broken copy** (8101), two connections of 240 s each |

**The run of 06:13:45 of the reliability phase is a mixed run, and the row of
the table above now says so.** Three witnesses say it:

1. The log of the server in order holds a connection of the phone on the path
   of the station from **06:15:04 to 06:17:46** — 161 seconds. The app opened
   that stream at 06:15:03.733 ("The stream is opened again. url=…") and closed
   it at 06:17:45.690 ("The connection of the stream is closed by the app."),
   and the server saw the connection open 0.3 s after the first and close 0.3 s
   after the second.
2. The log of the server in order holds **nothing** between 06:06:54 and
   06:15:04. The app was playing from 06:13:45, so the first 78 seconds of that
   run did not come from that server. The broken copy is the only other server
   of the workspace, and it serves the broken transport stream.
3. The counters of the app say it too: at 06:14:49 they are 99 underruns and
   12 events with 1,126,872 bytes, at 06:15:49 they are 162 and 21 with
   2,184,560 bytes, and at 06:17:45 they are still 162 and 21 with 4,219,096
   bytes. The counters stopped at 06:15:04 and the bytes went on growing by a
   megabyte a minute: the last 161 seconds were clean. Before that the log of
   the app is full of "The audio output ran dry" and of two reconnects — the
   symptom of the broken stream.

So the **21** events, the **162** underruns and the **78 %** of the wall clock
rendered of that run are the numbers of a mixture: 78 seconds of the broken
stream and 161 seconds of the stream in order. They are not a measurement of
the broken stream with the build of the reliability phase.

**What the finding does not touch.** The two halves of the A/B of this phase
are pure runs: the good half is in the log of the server in order in two
pieces, and the broken half is nowhere in it. The test of the storm is a pair
of connections of 240 seconds each in the log of the broken copy. And the
cause of the storm — the recording code of this phase or the base — is
measured with one build on one stream, so it does not depend on the run of the
other phase.

**The tunnel is shared state, and the switch was not announced.** In the
window from 06:11 to 06:19 the tunnel of the phone was switched more than
once; the switch at 06:15 is the one that turned a run of the broken stream
into a mixed run. The log of the phone cannot say who switched it — the
script of this phase does not touch the tunnel (`scripts/long-session.py`
holds no `adb reverse`) — so it was done by hand, by one of the two phases,
without a word. The rule stands: whoever switches the tunnel says so, and it
is left at 8099 → 8099 at the end of every turn.

**And the collision of 06:13:08 was the fault of the other phase.** The
reliability phase has written it down itself (§8, item 12 of its report and the
commit `09af9e6` of the workspace): its installation at 06:13:08 landed in
the middle of the second half of this phase, and its `adb logcat -c` took
the lines of that run with it. The run of 06:12:40 of this phase is
therefore lost, and **this phase has no "whole" half of that A/B of its
own**: the file `sessions-xtream-again/whole/xtream-radio-1.json` carries
the 46 lines of the log of the process **31628** — the app of the session of
this phase, running the build of the other phase (f649c77e) — between
06:04:39 and 06:09:04, and the numbers of that run — 110,050 ms, 1,929,256
bytes, the first audio after 2,875 ms, the numbers of
`validation/phase5-reliability/sessions/xtream-radio-1-my-build.json` — and
its readings show the reader of the stream at 101.3 s and **0 from 121.6 s
on**, so the 110 s of the metrics are the second part of a run that was cut
and not the tail of a run in which the app was still looking for the link of
the station. The reading of this phase was the same before the other phase
wrote it down — it comes from the exits of the system and the pids of the
two files (§4.10) — and it is now confirmed by the other phase (§4.10.2).

**The rule of the turns of the phone is written down in the workspace**
(`AGENTS.md`, rule 20): the phone is shared state, a turn is announced
before it starts and given back with a word when it is over, the tunnel is
left at 8099 → 8099 at the end of every turn, an installation in a foreign
turn cuts that run, and a change of the tunnel does **not** break a
connection that is already open — a session that starts in the middle of a
foreign turn inherits that stream and has to be started again after the turn
is over. That is why the run of 06:13:45 of the other phase went against
the broken copy even though the tunnel was switched in the middle of a
foreign half. The clean A/B of §4.16 is the first run of this phase that
stands under that rule from end to end.

### 4.10.2 The other phase has read the same files, and the two trackers say the same thing now

The phase of the reliability read the same three files of that evening and
wrote its own reading down (§4.7 of its report; the commits `1a2c8d8`,
`50af8a9` and `2d75e33` of the workspace, `a32c755d` and `adb2986f` of its
branch). It came to the same reading from the other side: the process that
played the stretch (31628) is not the process that ran from 05:57, and the two
are separated by the installation of 06:01:04 — the installation of the build
of the reliability phase, which the script of that phase made at 06:00:51.
Its report carries the sentence this section has come to, with the names of
the two phases exchanged. In the words of this report:

> The stretch of 06:05:04 to 06:06:54 was played with the **build of the
> reliability phase** (f649c77e) — the process was the one of the session of
> this phase, the build was the one of the other phase — and it was cut in
> two at 06:04:30 by the force-stop of the script of the session of **this**
> phase, while the playback of **this** phase was stopped at 06:06:54 by the
> end of the window of the script of the **other** phase.

**The two files describe one playback, read twice.** The script of the other
phase wrote its file at 06:06:59 and the script of this phase wrote its own
at 06:09:09, and both read the lines of the log of the app between 06:04:39
and 06:06:54: 110,050 ms, 1,929,256 bytes, the first audio after 2,875 ms,
**1** buffering event of 2,602 ms, 0 underruns, 0 errors, 0 stalls and **1**
reader. The pids say the same: 31300 and then 31628 in the file of the other
phase — its own app and then the app that this phase started — and 31628 in
all 13 readings of this phase.

**And the numbers of that stretch come out a second time.** The four minutes
of 08:24 of the 3rd of November, with the package `0051cee9` that the
reliability phase delivers, against the same server in order: **1** buffering
event of 2,584 ms, 0 underruns, 0 errors, 0 stalls, 0 jumps of the position,
0 reconnects, **1** reader and 4,217,968 bytes — 17,558 bytes a second
against the 17,530 of the stretch. So the sentence "the numbers of the
stretch belong to the build of the reliability phase" is true **twice**
(§4.7 of the report of the other phase, its table of the two runs).

**What this does not change.** The two halves of the A/B of this phase are
pure runs, the clean A/B of §4.16 and §4.17 has one build on both sides, and
the number of the storm of the broken stream was measured with one build on
one stream in every case. The attribution of the stretch of 06:05 touches
none of them.

### 4.11 What was lost in the middle of the run, and the two threads of the ring buffer

Two things went wrong in the first run of the nine sessions, and both are
worth writing down.

**The package of the app was replaced on the phone at 02:50:54**, in the
middle of the session of Grateful Dead. The system says so:

```
ApplicationExitInfo: pid=31663 reason=16 (PACKAGE UPDATED)
  description=stop net.programmierecke.radiodroid2 due to installPackageLI
```

The session of Grateful Dead has no numbers because the app was killed under
it, and the stations that would have followed would have been measured with
another build. The six stations were therefore measured again with this
build; the loop checks the time of the last write of the package after every
station, so that an install in the middle cannot pass unnoticed.

**The session of Grateful Dead shows two threads of the ring buffer** where the
run of the reliability phase shows one. It is not a second stream: the log of the app
has **one** "The stream is opened" for the whole session, and the server of
the station of the playlist of a server saw **one** connection for the
session of the station of the playlist of a server (the second one in the
log of the server was a question of the check itself). The counter of the
check counts the threads whose name begins with "RadioRingBuffer", and the
kernel cuts the name of a thread after fifteen characters — so the reader of
a stream and the thread that closes its connection carry the same name and
are both counted. The rule of the number of the readers measures the
**threads**, not the connections; with this build the two are not the same.

Which of the two threads the second one is — the reader of the old stream
that stays behind, or the closer that shuts the connection — was measured on
the 3rd of November, in the evening, with the build of this phase on the phone
(`scripts/reader-check.py`, which reads the name and the age of every thread
of the process):

| the threads of the ring buffer | while the station plays | 8 s after the change | 45 s after the change | after the stop of the playback |
|---|---|---|---|---|
| a station whose link is looked up first | **1** | **2** | **2** | **1** — the thread that is left |
| two stations of the mock server | **1** | **2** | **2** | **1** — the thread that is left |

**The reader of the stream that is left behind stays alive.** The thread of the
station that plays is gone when the playback is stopped; the thread of the
station that is left is not. The two runs are the same, so the lookup of the
link of a station is not the cause: a change of the station is. The server of
the mock server saw it as well: the requests of the old stream go on 87 s
after the change of the station and 87 s after the stop of the playback, so the
old connection is not closed either.

That is a defect of the build of this phase, and it is **not** in the branch of
the reliability phase, which closes the stream that is left (`2224b9e6`): with
the build of that phase the reader of the old station is gone 7 ms after the
change of the station, and the proxy of that phase sees the old connection
closed on the wire.

So the number of the readers of the sessions of this phase — the column of the
table of §4.9 — is the number of the threads of the ring buffer that are
alive, and it grows with every station that is left behind. The two runs are
in the evidence (`reader-check/reader-check-with-this-build.txt`).

**And the code answers which of the two threads the second one is.** The
kernel cuts the name of a thread after fifteen characters, so the reader of a
stream and the thread that closes its connection carry the same name in the
list — but **the base and the build of this phase have only one of the two
names**:

```
git grep -n RadioRingBuffer 0209ef73 -- app/src/main/java   -> 1 line: "RadioRingBufferReader"
git grep -n RadioRingBuffer 0051cee9 -- app/src/main/java   -> 2 lines: "RadioRingBufferReader" and "RadioRingBufferCloser"
```

So the "2" of the sessions of this phase is **two readers** — the one that
plays and the one of the lookup that is left behind, which stays alive until
the read of its socket ends: the base closes the connection of a stream that
is left in the reader thread, when the read of the socket ends (`delegate.close()`
happens in the reader thread's finally block). The build of the reliability
phase closes the connection in the app itself (`2224b9e6`), in a thread of its
own, so the read of the socket ends at once and the reader ends with it —
that is what its check of 05:17:41 measured (one thread while a station
plays, one thread with another number after the change of the station, none
after the stop, the whole thing in 7 ms). That is what a merge brings to this
branch.

### 4.12 The head of the time shift after a reconnect

The report of the phase of the reliability says (§2.3 and §8, item 6 there): *"The
ring buffer of the rewind is rebuilt when a stream is opened again, so the
rewind is lost after a reconnect."* That is right, and the correction of the
head of a clip of this phase does not touch it: **the ring buffer of the
rewind belongs to the open connection, the buffer of the time shift belongs to
the station.** The question that the other phase left open was whether the
head of the time shift comes out right after a reconnect. It does.

The check stops the server of the checks, so that the connection on the phone
is closed and the player has to open the stream again, and then it saves the
whole buffer as a file:

| what | the measurement |
|---|---|
| the buffer before the reconnect | **01:20** (80 seconds) |
| the server is stopped | the ring buffer of the app says *"The reader of the live stream stopped: The live stream ended"* |
| the player notices and tries again | *"Reconnecting in 1000 ms (attempt 1 of 5)"* |
| the player opens the stream again | *"The stream is opened again"*, and the state of the player is 'Playing' two seconds later |
| the numbers of the playback | `reconnects=1`, `reconnect_successes=1`, `recovery_ms=3185` |
| the buffer after the reconnect | **03:10** (190 seconds) — the buffer was **not** thrown away |
| the head of the saved part | **`ff fb 90 00`** — the head of the stream, not a hole |
| the saved part | 3,800,538 bytes, **9,114 whole frames**, 238,079 ms, no broken place, no metadata of the stream |
| the parts of the buffer that the clip is made of | `part-1.bin` at the byte 175,957, then `part-2.bin` … `part-11.bin` |

Two things follow from this:

* **The buffer of the time shift keeps the audio of before the reconnect.** The
  saved part holds **238 seconds** of audio, while only **20 seconds** played
  after the reconnect: the seconds of before are in the file.
* **The head of the clip is the head of the stream.** The clip begins with the
  frame header of the stream, and every one of its 9,114 frames fits.

One number is worth the attention of the phase of the reliability: **the time
that the player needs to notice that the stream was gone.** In the run of §4.12
it was **56 seconds** (the reader of the ring buffer saw the end of the stream
at once, the player reported the error 56 seconds later); in a second run it
was **2 seconds**. The difference comes from the tunnel of adb, which can hold
the socket on the phone open after the server on the host is gone, so that the
phone waits for the timeout of the read instead of seeing the end of the
stream. The number is therefore **not** a measurement of the timeout of the
app, and it is written down here as an open question for that phase.

A second run of the check was of no use, and it says why: at 04:39:39 the
other phase started its own station ("Xtream Radio 1") on the phone while the
check was playing its station, and the buffer of the time shift belongs to the
station — it was thrown away, and the check had nothing left to save. The
phone is shared, and that is the price of it.

The commands are in §6.6, the evidence in `reconnect/`.

### 4.13 The storm on a broken stream, and what it is **not** caused by

The reliability phase measured the same broken stream with the build of this
phase and with the build of that phase, and the difference looked like thirty
times: **677** rebuffering events and 43 % of the wall clock rendered against
**21** events and 78 %. **That was not a comparison of two builds on one
stream**, and §4.10.1 says why: the run of 06:13:45 is a mixed run — 78
seconds of the broken stream and 161 seconds of the stream in order — so its
21 events and its 78 % cover a mixture. Two thirds of the 187,093 ms it
rendered came from those 161 seconds of the stream in order: the 78 seconds of
the broken stream gave about 27,700 ms, which is the rate of the build of this
phase.

On the broken stream alone the difference is smaller. The run of the
reliability phase of 08:31 to 08:35:52 — the same four minutes of the same
broken copy with the build of that phase, read out of the log of the phone
while it ran — gives **102** rebuffering events, **1,042** underruns, **31**
jumps of the position, 5 reconnects and 120,310 ms of 240,227 ms rendered
(**50 %**). So against the **677** events and the **43 %** of the build of this
phase the difference is about **six times** in the count of the events and
seven points of the wall clock. The number thirty comes from the mixed run.

The cause that the phase named is a line of this branch: the bytes of the
stream are written into the spool of the time shift on the thread that reads
the stream (`onDataSourceBytesRead` → `feedTimeshift` →
`TimeshiftManager.append`), and that happens "also when nothing is being
recorded". **The test below settles it: the feed of the spool is not the
cause.**

The test that settles it needs no new build. The setting
`settings_timeshift_minutes` decides whether the spool exists at all: with `0`
the spool is closed and the feed does nothing. The same build (97f1d263), the
same phone, the same broken copy of the server on 8101, the same script and the
same four minutes were run twice — once with the setting of the user (5
minutes) and once with the setting at 0. The commands are in §6.7, the evidence
in `storm-2026-11-03/`.

| the number of the session | the time shift on (5 minutes) | the time shift off (0 minutes) |
|---|---|---|
| The rebuffering events | **663** | **669** |
| The time spent buffering | 24,286 ms | 21,143 ms |
| The audio that was rendered | 101,179 ms of 240,254 ms (42 %) | 104,650 ms of 240,244 ms (44 %) |
| The jumps of the position | 35 (the longest 7,711 ms) | 41 (the longest 9,185 ms) |
| The stalls, the errors, the reconnects | 0, 0, 0 | 0, 0, 0 |
| The bytes of the stream | 4,217,968 | 4,215,712 |
| The readers of the ring buffer | 1 | 1 |

**The storm is the same with the time shift switched off.** The feed of the
spool is therefore **not** the cause of it. The code says the same: with the
setting at 0, `TimeshiftManager.ensureSpool()` closes the spool and gives
`null` back, and `append()` returns at once — not one byte of the stream is
written to the disk.

With the time shift off, the live path of this branch is the live path of the
base for this stream: the stripper of the metadata of the ice does nothing
here (the route `/xtream/…/1.ts` of the server sends no header of the ice, so
the machine of the stripper stands at 0), nothing was being recorded, and the
only other change of this branch in the live path is the stop of the recording
when the station changes. The difference to the build of the reliability phase
lies in the area of the playback: that branch has the rule of the loop
(`PlaybackLoopDetector`), the closing of the stream that is left (`2224b9e6`),
the gate of the request (`PlayRequestGate`), the type of the content
(`StreamContentType`) and the repair of the focus of the audio — and none of
them is in this branch (the commit `f52a2efa` writes that the dex of the APK
of this phase holds no `PlaybackLoopDetector`).

The storm of a broken stream is therefore a defect of the **base**, and the
branch of the reliability phase is the one that repairs it. What this branch
has to say about it: the repair is not in this branch, and the merge of the two
branches is what brings it here. A merged build wants its own build, its own
pass of the tests and its own numbers on the phone — it has never been built,
and the merge is the decision of the owner of the workspace.

**What the merge costs, read without doing it.** `git merge-tree --write-tree`
writes the tree of the merge into the object store and prints the files it
touches; it moves no branch and changes no working tree. It touches **six**
files, and the only conflict is the tracker of the product: the five files of
the code — `RadioDroidApp.java`, `StationSaveManager.java`,
`ExoPlayerWrapper.java`, `IcyDataSource.java` and `RingBufferDataSource.java`
— merge without a word of conflict, so the stripper of the metadata of the ice
and the rule of the loop do not collide in the text. The merged tree would hold
both of them and the whole package of the recording. The evidence is in
`merge-2026-11-03/merge-tree.txt`.

**How far that repair goes.** The log of the run of 05:39:06 to 05:42:08 of
the reliability phase (`validation/phase5-reliability/sessions/loop-rule-final-build.log`,
read out here) has the rule of the loop at work against the broken stream: the
stream was opened again at 05:39:57, at 05:40:24, at 05:40:52 and at 05:41:00,
and at 05:41:24 the app wrote "The stream failed and the attempts are used up.
Trying again later." The numbers of that phase are the rule fired 14 times,
every time because the output ran dry, and the run ended with 316 underruns,
0 errors and 0 stalls (§2.6 and §6.12 of its report). **And that 316 is the
counter of the app**: the last metric of the run is the one at 05:41:38, while
the capture of the log goes on to 05:42:07 and holds **538** lines of "The
audio output ran dry." — 222 of them after the metric was written. Both
numbers are right for what they measure, and the phase of the reliability has
written the difference into its own report (§2.5 and §8), so that the two
reports cannot be read against each other. The ladder of the delays
(1,000, 2,000, 4,000 and 8,000 ms) belongs to the controller of the attempts,
and the two branches agree on that architecture: the rule counts and asks, the
controller decides and owns the budget (`ReconnectController` in this branch,
the policy of the attempts in the other). That is the one place where the
merge must not end up with two watchdogs.

**An independent check of that rule, with the build of the other phase on the
phone.** The reliability phase asked for a second pair of eyes on the rule
(§2.6 and §6.12 of its report), so the same station was played for the same
four minutes against the same broken copy on 8101 with the build that was on
the phone — 0051cee9: the package pulled out of the phone is the same to the
byte as the published package of that phase (sha256 `dd1c21fe…`) — with the
script of this phase and without touching the setting of the user: **111**
rebuffering events, **1,045** underruns, 5 reconnects and every one of them a
success, 121,163 ms of 240,224 ms of the wall clock rendered (**50 %**), 0
stalls and 0 errors. The app wrote "The audio output runs dry again and
again. The stream cannot be played." again and again, and "The stream failed
and the attempts are used up. Trying again later." at 09:10:44.998. The
numbers stand next to the 102 events, 1,042 underruns and 50 % of the run of
08:31 to 08:35:52 of that phase, and against the 663 events, 1,237 underruns, 0
reconnects and 42 % of the build of this phase: **the rule of the loop is what
bounds the storm**, and the recording code of this phase is not part of it.
The evidence is in `loop-rule-check-2026-11-03/`.

One small thing is left for the feed of the spool: it costs **3,143 ms** of
buffering in four minutes on the broken stream (24,286 against 21,143), and
nothing that can be measured on a stream in order (0 underruns, 1 event, 99 %
of the wall clock rendered). The write happens on the thread that reads the
stream, and the thread of the spool would be the better place for it. That is
a note for the merge and not a change of this phase: the storm is not its
fault, and what bounds the storm is the rule of the loop of the branch of the
playback — the storm itself is a property of the base that both branches share
(§4.13.1).

### 4.13.1 Which counter carries the difference between the two builds, and which does not

Three counters come out of every run of a broken stream, and they do not say
the same thing about the two families of builds:

| the counter | the base 0209ef73 | this phase 97f1d263 | the reliability phase 0051cee9 | the merge 558fe66d |
|---|---|---|---|---|
| the rebuffering events | 654 | 658, 663, 663, 669, 676 | 88, 102, 111 | 99 |
| the underruns of the audio | 1,216 | 1,214, 1,223, 1,237, 1,264, 1,292 | 955, 1,042, 1,045 | 1,145 |
| the wall clock rendered | 43 % | 41 %, 42 %, 42 %, 43 %, 44 % | 48 %, 50 %, 50 % | 50 % |

**The difference between the two families is the count of the events and the
share of the wall clock — and it is not the underruns.** The underruns of the
audio lie in one band for every build, 955 to 1,292, and the two families are
about a fifth apart in that number (1,264 against 1,042, 1,237 against 955)
while they are six to eight times apart in the count of the events. **The rule
of the loop does not make the broken stream whole**: the decoder runs dry about
as often with the one build as with the other. What the rule changes is **how
often the player has to wait** and **how much of the wall clock the audio
fills**.

The merge softens the storm in that measure and no further: **99** events and
**50 %** against the 654 and the 43 % of the base, with **1,145** underruns —
inside the band of the base (1,216). The one who decides about the merge
should read the number of the events and the share of the wall clock, and not
the number of the underruns.

**And the time in the buffering is not the counter either.** The build of the
reliability phase spends **more** time in the buffering state than the base:
**45,949 ms** against **26,212 ms** (the run of 08:31 to 08:35:52 against the
run of 09:32, read out of the files of the runs) — and yet it renders **more** of
the wall clock, 50 % against 43 %. The reason is the shape of the gaps: the build
of the reliability phase has **102** gaps of about **450 ms**, the base
**654** gaps of about **40 ms** — the gaps are eleven times longer and six
times fewer. The stream that is opened again plays, and the wait before it is
long. **The counter of the storm is the event, not the time** — and not the
underruns either.

**And what is on the path of a stream that cannot be played is now named.**
Two changes of the branch of the reliability are on that path and the base has
neither: the close of the socket of the abandoned connection (`2224b9e6`,
"Close the stream that is left and stop the playback from starting twice") and
the rule of the loop (`bcc5d7e3`, "The player notices a stream that it cannot
play"). Neither is in the base (`0209ef73`) and **neither is in this branch**:
`git grep closeConnectionAsync` finds nothing in `0209ef73` and nothing in
`feature/metadata-pipeline-audit`, and `PlaybackLoopDetector` is in no other
branch. The base is in the family of the storm (654 events, 43 %), and the
build of the reliability phase is the one that is different.

The files of the numbers: `base-build-check-2026-11-03/sessions/base-build.json`
(the base), `storm-2026-11-03/`, `clean-ab-2026-11-03/` and
`clean-ab-2-2026-11-03/` (this phase), `phase5-reliability/sessions/` (the
other phase) and `merged-storm-check-2026-11-03/` (the merge).

**And the attribution is now a measurement, and not a reading of a window of
the history.** Until this point the cause of the storm was read out of the
history of the other phase: the run of the night before (the 2nd of November,
02:11) was made in a tip that has the close of the socket and not the rule of
the loop, and it shows the symptom at its worst (1,463 returns to the buffering
state in the first minute) — **but the file of that run is not in the
workspace**, so the reading rests on a number that nobody else can read. The
other phase closed the gap with a test of three builds: the tip of its branch
with **one line changed in each**, the rest of the branch held still, four
minutes each against the same broken copy on 8101, the same station and the
same script.

| | the rule of the loop **off** | the close of the socket **off** | the **rule alone** | the tip as it is | the base |
|---|---|---|---|---|---|
| the rebuffering events | **676** | **102** | **97** | 88, 102, 111 | 654 |
| the time spent buffering | 18,526 ms | 48,183 ms | 44,261 ms | 45,949–48,504 ms | 26,212 ms |
| the underruns | 1,261 | 1,009 | 1,071 | 1,042–1,045 | 1,216 |
| the jumps of the position | 36 | 33 | 34 | 31–40 | 36 |
| the reconnects | **0** | **5**, all of them a success | **5**, all of them a success | 5, all of them a success | 0 |
| the rule of the loop | **0 times** | **26 times** | **30 times** | 25–32 times | 0 times |
| the wall clock rendered | 103,501 ms of 239,951 ms (**43.1 %**) | 119,200 ms of 239,985 ms (**49.6 %**) | 122,502 ms of 240,039 ms (**51.0 %**) | 48 %–50.4 % | **43 %** |
| the bytes of the stream | 4,211,200 | 4,223,044 | **18,257,244** | 4,217,968–4,221,728 | 4,217,968 |
| the readers of the ring buffer | 1 | 1 | **6** | 1 | 1 |

**What it says.** With the rule of the loop switched off, the tip of the branch
of the reliability **is the base**: 676 events, 43.1 % of the wall clock
rendered, 0 reconnects and 0 times the rule — the numbers of the base (654
events, 43 %) and of the branch of this phase (658, 663 twice, 669, 676 and
677 events in six runs, 41 % to 44 %), and not the numbers of the tip (88 to
111 events, 48 % to 50.4 %). The close of the socket, the gate of the request of the playback, the
type of the content and the repair of the line ending are all in that build,
and **they do not bound the storm**.

With the close of the socket switched off, the tip of the branch **is the
tip**: 102 events, 49.6 % rendered, 5 reconnects that all succeeded and 26
times the rule — the same numbers as the run of 08:31 to 08:35:52 of that
phase with the deliverable on the phone (102 events, 31 jumps, 5 reconnects, 26
times the rule, 50 % rendered).

And the third build has the rule of the loop **alone** — the release of the
ring buffer before a new stream is switched off as well — and it gives 97
events, 51.0 % rendered, 5 reconnects that all succeeded and 30 times the rule:
the storm is bounded, a little better than the tip itself.

**So the rule of the loop is what bounds the storm, and the two clean-ups are
not.** The factor stays where it was read: between **six** and **eight** times,
on the runs of the same length (676/111 = 6.1, 676/102 = 6.6, 676/88 = 7.7).

**And what the two clean-ups are worth shows in the third run.** With them off
the phone holds **six** live readers at the end instead of one, and it pulls
**18,257,244** bytes off the wire in the same four minutes instead of 4,221,728
— the connections that are left stay open and keep reading. That is the defect
of its own that the leftovers are, and it is why the tip of the branch keeps
the two clean-ups **and** the rule.

The witnesses are in the evidence of the other phase
(`validation/phase5-reliability/clean-separation-2026-11-03/`): the package of
each build was pulled out of the phone and hashed before the run, so that every
number carries the proof of the build it belongs to — the rule off is
`f23db28c…` (17,533,001 bytes), the close of the socket off is `5a7dc17e…`
(17,532,964 bytes) and the rule alone is `0c653c1f…` (17,533,039 bytes); the
log of the broken copy holds the traffic of the phone (`stream-server-rule-off.log`
holds **one** connection of 240 s and 184 answers — the rule never fired and the
stream was never opened again; `stream-server-close-off.log` holds **six**
connections and 187 answers in 200 lines; `stream-server-rule-alone.log` holds
**six** connections and **812** answers in 825 lines — the traffic of the
connections that are left open keeps reading); and the counters of the app are
in the three files of the sessions (`playback_loops` 0 against 26 and 30).

### 4.14 The third point: the base on the phone

The storm of the broken stream follows the build — 663 rebuffering events
with the build of this phase, 111 with the build of the reliability phase.
The base of the two branches (0209ef73) had never been on the phone, so the
third point of the comparison was missing. Without it, the reading "the storm
is the behaviour of the base" is an argument from the source code and not a
measurement. It is now a measurement.

The base was built in a worktree of its own, outside the workspace
(`git worktree add --detach` — no branch moved, nothing committed), and the
package carries the commit of the base in its resources:
`RadioDroid-free-debug-DEV-0.86.912-morckx-0209ef73.apk`, 17,521,581 bytes,
sha256 `F091302CD031D6BF…` — "0209ef73" is in the package, "97f1d263" is
not. The same station, the same broken copy on 8101, the same four minutes,
the same script, the tunnel at 8099 → 8101, and no setting of the user
touched.

| the number of the session | the base 0209ef73 | this phase 97f1d263 (spool on) | this phase 97f1d263 (spool off) | the reliability phase 0051cee9 |
|---|---|---|---|---|
| The rebuffering events | **654** | **663** | **669** | **111** |
| The time spent buffering | 26,212 ms | 24,286 ms | 21,143 ms | 46,780 ms |
| The audio that was rendered | 103,572 ms of 240,318 ms (43 %) | 101,179 ms of 240,254 ms (42 %) | 104,650 ms of 240,244 ms (43 %) | 121,163 ms of 240,224 ms (50 %) |
| The underruns | 1,216 | 1,237 | 1,292 | 1,045 |
| The jumps of the position | 36 (the longest 8,656 ms) | 35 (the longest 7,711 ms) | 41 (the longest 9,185 ms) | 40 (the longest 9,950 ms) |
| The reconnects | 0 | 0 | 0 | 5 (every one of them a success) |
| The rule of the loop | — | — | — | 27 times |
| The bytes of the stream | 4,217,968 | 4,217,968 | 4,215,712 | 4,221,728 |
| The readers of the ring buffer | 1 | 1 | 1 | 1 |

**The base and this phase are the same.** 654 against 663 and 669 events,
43 % against 42 % and 43 % of the wall clock rendered, 0 reconnects in all
three runs, the same number of bytes, one reader of the ring buffer in all
of them. **The recording code of this phase adds nothing to the storm** — the
feed of the spool, the stripper of the metadata of the ice and the stop of
the recording at the change of the station are not in its path.

**The build of the reliability phase is the one that is different**, and the
way it differs is worth naming: it spends *more* time in the buffering
(46,780 ms against 26,212 ms), but the gaps are longer and far rarer — a
sixth of the number of the events — and it renders eight points more of the
wall clock, because the stream that is opened again plays.

So the storm is the behaviour of the base, and the rule of the loop of the
reliability phase is what bounds it. The cause that the reliability phase
named — the feed of the spool of the time shift — was refuted by the A/B of
the spool (§4.13), and the phase of the reliability has retracted it (outer
`6bf59d2`, inner `46bed2dc`); its own reading of the spool parts on the
phone is in `validation/phase5-reliability/spool-parts-after-the-two-runs.txt`
— the parts carry the times 07:30:57 to 07:34:42, and nothing was written in
the run with the spool switched off.

**And the symptom of the broken stream varies from run to run.** The same
build against the same broken server gave **21** events in the first 78
seconds at 06:13 and **102** events in four minutes at 08:31 to 08:35:52 — the
build of the reliability phase. (The run of 06:13:45 is a **mixed** run: the broken
copy for 78 s and the stream in order for 161 s, so its 78 % of the wall clock
rendered and its 4,219,096 bytes are the numbers of the mixture and not of a
run against one server — §4.10.1.) The build of this phase gave **658**,
**663** twice, **669**, **676** and **677** events in six runs, and the base
**654**. The six runs are: the broken half of the clean A/B of §4.16 (658
events, 1,214 underruns, 38 jumps, 42 % rendered, against 1 event, 0
underruns, 0 jumps and 96 % for the half in order), the broken half of the
second clean A/B (§4.17, 663), the two halves of the storm of §4.13 (663 with
the spool open and 669 with it closed), the run of 06:22 of §4.10 (676) and
the run of 07:18, which the other phase made with the build of this phase and
its own script (677). The
numbers of the two builds never touch each other, so the factor between them
is between **six and eight** and not a fixed number (654/111 = 5.9,
677/88 = 7.7), read on the runs of the same length and on nothing that is read
on a part of a run: the storm is the same in its kind in every run, the count
of it is not. **The "thirty" that stood here before came from the mixed run of
06:13:45** — 21 events of 78 s against 677 events of 240 s, which are not the
same length of media; the index of the workspace and the report of the other
phase carry the corrected wording, and the correction is theirs.

The evidence is in `base-build-check-2026-11-03/`.

### 4.15 The tree that the merge would produce, on the phone

The question the owner of the workspace has to decide with is not "does the
merge work" — that is a question of the text of the code, and §4.14 says
what the code holds. It is: **does the rule of the loop of the reliability
phase repair the storm on top of the recording code of this phase**, or does
the recording code get in the way of the repair? Until now nobody had put
both on the phone.

The tree that `git merge-tree --write-tree` wrote into the object store
(9091e949907f42279a9ba0d4965b77e6a56b3d93) was unpacked with `git archive`
into a folder outside the workspace and built there. **No branch was moved,
nothing was committed, and no merge was done** — the merge itself is the
decision of the owner of the workspace and stays open. The package holds
both features, and the proof is in the dex of the package itself:
`PlaybackLoopDetector` and `playback_loops` (the reliability phase),
`IcyFrameStripper`, `TimeshiftSpool` and `TimeshiftManager` (the recording
phase), `closeConnectionAsync` (the reliability phase) and
`copyRecentAudioBytes` (the recording phase).

The same station, the same broken copy on 8101, the same four minutes, the
same script.

| the number of the session | the base 0209ef73 | this phase 97f1d263 | the reliability phase 0051cee9 | **the merged tree 9091e949** |
|---|---|---|---|---|
| The rebuffering events | 654 | 663 / 669 | 111 | **105** |
| The audio that was rendered | 103,572 ms (43 %) | 101,179 / 104,650 ms (42 % / 43 %) | 121,163 ms (50 %) | **121,405 ms of 240,194 ms (50 %)** |
| The time spent buffering | 26,212 ms | 24,286 / 21,143 ms | 46,780 ms | 44,005 ms |
| The underruns | 1,216 | 1,237 / 1,292 | 1,045 | 1,057 |
| The jumps of the position | 36 | 35 / 41 | 40 | 36 (the longest 8,414 ms) |
| The reconnects | 0 | 0 / 0 | 5 (all of them a success) | **5 (all of them a success)** |
| The rule of the loop | — | — | 27 times | **25 times** |
| The bytes of the stream | 4,217,968 | 4,217,968 / 4,215,712 | 4,221,728 | 4,220,036 |
| The readers of the ring buffer | 1 | 1 / 1 | 1 | 1 |

**The merged tree behaves like the build of the reliability phase**, and not
like the base: 105 rebuffering events against the 654 of the base, 50 % of
the wall clock rendered against 43 %, five reconnects that all succeeded and
25 times the rule of the loop. **The recording code of this phase does not
get in the way of the repair.**

**And the recording side works in the merged build too**: the spool of the
time shift was fed during the whole run — the parts on the phone carry the
times 09:38:25 to 09:42:10, 16 parts of about 264 kB, the rate of the stream
itself.

What the measurement says about the merge: the merge brings no new defect, and
the **rule** of the reliability phase comes with it. What the measurement
does **not** say: that the merge takes the storm away. It softens it — 105
events against the 654 of the base — and the storm itself is a property of the
**base** that both branches share.

**The difference between the two families of builds is a set of changes, not
one rule.** Between the base and the branch of the reliability phase **seven**
files of the player differ: `ExoPlayerWrapper.java`, `IcyDataSource.java`,
`RingBufferDataSource.java`, `RadioDataSourceFactory.java` and the three new
ones `PlaybackLoopDetector.java`, `PlaybackMetrics.java` and
`StreamContentType.java` — the rule of the loop with the budget of the
reconnects, the closing of the stream that is left, the gate of the request and
the type of the content. What was compared part by part on the 3rd of November
and found the same is the media source and the extractor (the flags and
`MODE_SINGLE_PMT`), the read of the connection (the stripper of the metadata
of the ice of this phase is a pass-through when the stream carries no
metadata), the read of the ring buffer line for line and the 16 kB of the
thread that reads the stream. **Only the rule of the loop shows itself in the
session**: 5 reconnects that all succeeded and 25 to 27 times the rule,
against 0 reconnects and 0 times the rule in every run of the base and of the
build of this phase.

**And the phase of the reliability has closed the question of which of the two
changes of that path is the one that bounds the storm.** Between the close of
the socket (`2224b9e6`, the 1st of November, 21:01) and the rule of the loop
(`bcc5d7e3`, the 3rd of November, 02:29) there is a window in which the branch
had the close and not the rule: the tip of it was `510e4e82` (the 1st of
November, 22:00), and `git grep` finds `closeConnectionAsync` in it and no
`PlaybackLoopDetector`. The run of the night before (the 2nd of November, 02:11
– 02:15) was made in that window and shows the symptom at its worst there:
**1,463** returns to the buffering state in the first minute and 9.2 to 9.6 a
second afterwards. **The close of the socket did not bound the storm — what the
phase of the reliability adds to that path is the recovery, and the rule of the
loop is what asks for it.** The file of that run is not in the workspace; its
numbers stand in the table of the report of the phase of the reliability (the
commit `698020e` of the workspace).

A change that takes the storm away belongs to the base
code, not to one of the branches, and it is not the work of this phase: the
rules of the fork say that the playback engine is not rewritten here.

The merge itself is still the decision of the owner of the workspace. A
merged build wants its own pass of the unit tests of both branches and a
build of the committed tree: **that has been done, and it is in §4.19.** The
build of the merge ran the unit tests of both branches (1397 tests, 0
failures), the features of this phase on the phone, and it found a defect of
the buffer of the time shift (§2.6).

The evidence is in `merged-tree-check-2026-11-03/`.

### 4.16 The A/B of this phase, clean: both halves with the same build

The A/B of §4.10 was not a clean comparison: the tunnel of the phone was
switched in the middle of the run by the script of the other phase, so the
two halves of it were not two runs of the same build against the two servers.
The number of the broken half was right — the stream was the broken one —
but the pair belonged to two runs with a switch in between.

The clean form of it: the same build (97f1d263), the same phone, the same
station, the same script, the same four minutes per half — first against the
broken copy of the server (the tunnel 8099 → 8101), then against the server
in order (8099 → 8099). Nothing else touched the phone in the window, and no
setting of the user was touched. Between the two halves the server in order
was measured on the route that the station plays: 941 packets, 0 without the
sync byte, 0 with a broken counter, the frames 417 bytes apart (308 times),
0 runs of padding.

| the number of the session | the broken transport stream (8101) | the transport stream in order (8099) |
|---|---|---|
| The duration of the run | 240,225 ms | 240,316 ms |
| The time to the first audio | 2,815 ms | 2,832 ms |
| The rebuffering events | **658** | **1** |
| The time spent buffering | 24,589 ms | 2,572 ms |
| The underruns | **1,214** | **0** |
| The audio that was rendered | 100,962 ms (42 %) | 231,609 ms (96 %) |
| The jumps of the position | 38 (the longest 8,855 ms) | 0 |
| The stalls, the errors, the reconnects | 0, 0, 0 | 0, 0, 0 |
| The bytes of the stream | 4,215,712 | 4,217,968 |
| The readers of the ring buffer | 1 | 1 |

**The same build plays a stream in order without a hole**: one buffering event
of 2,572 ms in four minutes, no underrun, no jump of the position, no error
and 96 % of the wall clock rendered. The same build against the broken copy:
658 rebuffering events, 1,214 underruns, 38 jumps and 42 % rendered. The
rate of the bytes is the same in the two halves (17,541 and 17,546 bytes a
second) — **the broken stream loses no byte, it corrupts them**.

The witnesses are the logs of the two servers: `broken-copy-log.txt` holds
the traffic of the phone in the log of the broken copy (09:52:01 – 09:56:30,
one connection of the station), `good-server-log.txt` holds the same route in
the log of the server in order (09:56:38 – 10:01:26). The log of the broken
copy holds the traffic of this run and of nothing before it: that copy
removes its log at every start, which is why the other phase set
`STREAM_SERVER_LOG` to keep a run.

The number of the broken half belongs next to the 663, the 669, the 676 and
the 677 of the other runs of this phase, next to the 654 of the base (§4.14)
and next to the 111 of the build of the reliability phase (§4.14).

The evidence is in `clean-ab-2026-11-03/`.

### 4.17 The A/B again, in the order of the other phase

The first clean A/B of §4.16 ran the broken half first and the half in order
second. The other phase asked for the order the other way round — the half in
order first, then the broken half — so that the table of its report reads in
that order. Both halves of §4.16 are pure runs with a witness in the log of
the server that answered them, so the order is not a condition of the
numbers; this run is the pair in that order, and it is a second, independent
measurement of the same thing.

| the number of the session | the transport stream in order (8099) | the broken transport stream (8101) |
|---|---|---|
| The duration of the run | 240,218 ms | 240,207 ms |
| The time to the first audio | 2,864 ms | 2,876 ms |
| The rebuffering events | **1** | **663** |
| The time spent buffering | 2,601 ms | 24,104 ms |
| The underruns | **0** | **1,223** |
| The audio that was rendered | 231,427 ms (96 %) | 98,931 ms (41 %) |
| The jumps of the position | 0 | 39 (the longest 8,184 ms) |
| The stalls, the errors, the reconnects | 0, 0, 0 | 0, 0, 0 |
| The bytes of the stream | 4,215,712 | 4,215,712 |
| The readers of the ring buffer | 1 | 1 |

**The order of the halves changes nothing.** The broken half of this run (663
events, 1,223 underruns, 41 %) and the broken half of §4.16 (658 events,
1,214 underruns, 42 %) are the same measurement, and so are the halves in
order (1 event, 0 underruns, 0 jumps, 96 %).

The witnesses are the logs of the two servers again: `good-server-log.txt`
(10:06:10 – 10:10:24) and `broken-copy-log.txt` (10:10:34 – 10:15:09).

The evidence is in `clean-ab-2-2026-11-03/`.

### 4.18 One writer for the file of the preferences

The reliability phase left this work to this phase, because the scripts of the
workspace belong to it: the folder of the scripts held several writers of the
file of the preferences of the app, and the rules of that file were in each
of them.

The list of the writers that the work found is **five**, and one of the
scripts that were named is not one of them:

| the script | what it writes |
|---|---|
| `set-timeshift.py` | the setting of the time shift |
| `set-favourite-url.py` | the address of a station |
| `set-station-everywhere.py` | the address of a station |
| `radio-browser-outage.py` | the dead proxy |
| `restore-favourites.py` | the list of the favourites |
| ~~`set-station-url.py`~~ | **the database and nothing else** |

**The folder holds nine writers today, and all nine go through
`scripts/prefs_file.py`.** Four came to the folder after the list above was
made, and every one of them was written against the one place from the start:

| the script | what it writes | since |
|---|---|---|
| `check-directory-kept.py` | the dead proxy of the outage check | the 2nd of November, 23:40 — it was already in the folder when the list was made, and that list left it out |
| `prefs-file-restore.py` | the file itself, back into the form the app writes it in | the 3rd of November, 10:49, with the one writer |
| `prefs-restore-keys.py` | the keys that the check of the seam had lost | the 3rd of November, 19:19 (§4.25) |
| `prefs-remove-key.py` | one key out of the file | the 3rd of November, 19:48 |

So **five** is the number of the writers that the work of §2.18 found, and
**nine** is the number of the writers of the folder now: the five,
`check-directory-kept.py`, and the three that came with the one writer, with
the repair of the file of the user and with the tool that takes a key out of
it. The other phase of the workspace named the same two writers in its report
of the 3rd of November and asked for the correction; this is it.

All nine now go through `scripts/prefs_file.py`, which is the one place that
holds the rules: the atomic write (the file is written beside the file of the
app and moved over it), the copy that is put back when a key is lost, the
check of the keys before and after the write, and **the reading of the file
after the app was stopped** — two of the five of that time did not do that,
so a write of theirs could carry an older state of the file over what the app
had written in the meantime. The two copies of the rule for the proxy are
gone as well: there is one now.

The work found the defect of §2.18 — the pty of the shell of adb — and the
file was repaired. The proof on the device, with the write of the setting of
the user (5 minutes, so the content of the file does not change):

```
before   1146516 bytes, sha256 2166ada2..., UTF-8, 10 keys,
         40 favourites, 1000 stations of the directory, 14 of the history
the write  "the file holds 10 keys before the write"
           "the setting is now: 5"
           "the file holds 10 keys after the write"
after    1146516 bytes, sha256 2166ada2..., UTF-8, 10 keys,
         40 favourites, 1000 stations of the directory, 14 of the history
```

**The file is the same to the byte before and after the write**, and the data
of the user is the same as it was: (2309, 34, 2286) in the database. The
self-tests: `prefs_file.py --test` (13 rules) and `set-timeshift.py --test`
(7 rules).

**And the check caused a collision, and it is my fault.** The check stops the
app, because the app must not write the preferences while they are changed.
The stop at 10:43:53 (the clock of the phone) hit the app of the reliability
phase — its build (0051cee9) was on the phone and the app was running (pid
30940); the app was started again right afterwards (pid 31066). The cause is
mine: the copy of the broken server had come up at 10:40:09 and the tunnel
of the phone pointed at it, and that was a turn of the other phase. I took
the phone without looking at the ports and the tunnel first. The
announcement of my turn was in the queue of the session of the other phase
and was not read in time, but the rule is more than the announcement: the
state of the phone has to be looked at before it is taken. The log of the
broken copy holds no request of the phone, so the stream had not begun when
the app was stopped, and the tunnel was left as the other phase had it.

The evidence is in `prefs-one-writer-2026-11-03/`.

---

### 4.19 The build of the merge: the features of the phase on the phone

The tree that the merge of the two branches produces had been measured only on
the broken stream (§4.15). It had never run the unit tests of the two
branches, and it had never run the features of this phase. It has now, and
the numbers are its own.

**The tree.** `git merge-tree --write-tree feature/metadata-pipeline-audit
feature/phase5-playback-reliability` writes the tree `8a978193` for the tips
of the morning and `bcddb02a` for the tips after the repair below. Both have
**exactly one conflict**: `PROJECT_STATUS.md`, where both branches added their
own section. The five files of the code merge without a conflict:
`RadioDroidApp.java`, `StationSaveManager.java`, `ExoPlayerWrapper.java`,
`IcyDataSource.java` and `RingBufferDataSource.java` — and so does the repair
of the buffer of the time shift, which was placed where the other branch does
not add its own. The conflict was resolved mechanically in a worktree that has
no branch (the section of this phase, then the section of the reliability
phase) — **no branch was moved, no merge was done, nothing was pushed**. The
merge is the decision of the owner of the workspace.

**And the reason the code merges so cleanly is worth the owner knowing it.**
Against the base of the two branches (`0209ef73`), **nine** files under `app/`
were changed by *both* sides: `RadioDroidApp.java`, `StationSaveManager.java`,
`ExoPlayerWrapper.java`, `IcyDataSource.java`, `RadioDataSourceFactory.java`,
`RingBufferDataSource.java`, `radiobrowser/DirectoryList.java`,
`station/FragmentStations.java` and the test of the radio browser. **Three of
the nine carry the same blob in the two branches** — `radiobrowser/DirectoryList.java`,
`station/FragmentStations.java` and `radiobrowser/DirectoryListTest.java` —
because the radio browser of this phase came with its commit `97f1d263`. The
branch of the recording is therefore **not independent** of the branch of the
reliability: it carries a copy of the radio browser, and that copy is why the
merge of the code touches nothing but the tracker of the product. The six
files that differ are the ones of the player, and they merge without a word of
conflict.

**And the tree `9091e949` of the file `merge-2026-11-03/merge-tree.txt` is the
reading of the morning**, from before the repair of the buffer (the commit
`0ac08143` of this phase); it must not be taken for the merge of today.

**The tests of both branches on the tree.**

```
the tips of the morning (8a978193):
    1397 tests, 167 suites, 0 failures, 0 errors, 3 skipped
the tips after the repair (bcddb02a):
    1401 tests, 168 suites, 0 failures, 0 errors, 3 skipped
the test files of the tree of the morning: 170 = 163 of this phase + 7 of the other phase
the test files of the tree of now: 171 = 164 of this phase + 7 of the other phase
lint: 0 errors, 919 warnings, 1 hint
```

**And the suite was run on the tree that the merge writes, by the other phase,
at 16:45 to 16:49 of the 3rd of November.** The tree of the tips of that
moment was `113b5e3d`, and `git diff 113b5e3d 558fe66d -- app/` is **empty** —
the code of the tree that the merge writes is the code of the build that was
measured on the phone. **BUILD SUCCESSFUL in 1m 22s**, 41 tasks: **168
suites, 1,401 tests, 0 failures, 0 errors, 3 skipped**, and the lint with **0
errors** (920 issues: 919 warnings and one hint). The two exceptions in the
log of the lint are not failures of the build: the quickfix of the issue
TypographyEllipsis cannot be computed for two strings of the Portuguese
translation. The evidence is in
`validation/phase5-reliability/merged-tree-tests-2026-11-03/`.

**The hash of that tree is a name of a moment** — the tree of the merge of the
tips of now is another one, because the tracker of the product is a part of the
tree. The code of `app/` does not move with it.

**And the suite was run twice, by the two phases.** The phase of the
reliability built the tree of the morning outside the workspace (`ca1be67e`) and
ran the whole suite of that tree: **167 classes, 1397 tests, 0 failures, 0
errors, 3 skipped** — the number of the run of this phase on its own tree of
the morning (`8a978193`). The code of the two trees of the morning is the same
(`git diff 8a978193 ca1be67e -- app/` is empty), so the two runs are two runs
of one thing, made in two trees that carry the same program. The tree with the
repair of the buffer of the time shift (`bcddb02a`) has **1401 tests in 168
suites**, and the tree with the repair of the buffer of the time shift
(`bcddb02a`) carries the same code as the build that was measured on the phone
(`558fe66d`).

**The tree that the merge writes is not a fixed number, and the code of it is.**
`git merge-tree --write-tree feature/phase5-playback-reliability
feature/metadata-pipeline-audit` writes the tree of the two tips, and its hash
moves with every commit of either branch, because the tracker of the product
is a part of the tree — during the afternoon it was `4bda5589`, then
`56745b48`, then `18702f0c`. **The code of `app/` does not move with it**: at
every one of those steps `git diff <the tree> 558fe66d -- app/` is **empty**,
and `558fe66d` is the build of the merge that was measured on the phone (the
storm of 12:51 with 99 events, the two stations of 12:32 to 12:41). The
conflict is the one file of the tracker of the product, and nothing in `app/`.

**The package on the phone.** The package was pulled out of the phone and
hashed, so that the runs belong to the build and not to a name: 17,575,732
bytes, sha256 `c6eb8570...` — the same to the byte as the package of the
prototype of the morning (`f22712e3`), which was on the phone at 11:15:54.
**The tree with the repair is a different file**: 17,576,021 bytes, sha256
`d3ed7574...`, the package of `558fe66d`; it went on the phone at 12:50:41
for the storm and at 15:43:28 for the window of §4.22.

**And the window that the other phase took at 14:27 was made with the
prototype of the morning**, the file of `f22712e3` — the tree without the
repair. The numbers of that window stand, and the reason is in the code: the
repair is on the path of a **change of station** and of nothing else
(`ExoPlayerWrapper.java`: `retireDataSource()` stands in the branch
`if (!streamUrl.equals(this.streamUrl))`), and the window played one station
for four minutes. What does not stand is the name: the file that was on the
phone at 14:27 is not the file of the tree that the merge would produce, and
the two trees differ in `app/` by five files and 170 lines.

**The features on the phone.**

| the check | the result |
|---|---|
| the saving of a part of the stream | **every check passed** — the buffer held 02:20, the clip was 4,011,957 bytes with 9,621 whole frames and 251,324 ms of audio, and the log of the app carries `playback_loops`, the number of the other phase: both phases are in the build |
| the features of the phase | 19 of 23 checks passed in the first pass, 13 of 23 in the second — every one of the failures was a **reading of the screen** |
| the head of the time shift after a reconnect | the buffer held the stream, the player noticed that the stream was gone and opened it again by itself, **the buffer kept the audio of before the reconnect** (30 seconds before, 100 seconds after), and the part of the stream was saved and pulled off the device |
| the storm of the broken stream | the session ran the second time, with the list of the history instead of the search: **99** rebuffering events, 50 % of the wall clock rendered, 5 reconnects — §4.20 |

**The readings of the screen are slow on this phone.** Twenty readings in a
row, with the full player open, took **15.63 seconds each**, and two of them
complained `ERROR: could not get idle state.`; the same twenty readings in
the state of the app that was just opened took **4.89 seconds each** and none
complained. The windows of the checks are twenty seconds long, so one slow
reading fills a window. The picture that the check took right after a failed
reading shows the app with the row of the recording in front of it, with the
time and the size in it: **the failures were the tool, not the app.**

**And the first pass was disturbed by the other phase, which says so itself.**
The package of the other phase went on the phone at **11:15:56**, two seconds
after the package of this phase, and the app was stopped at **11:22:3x**, four
minutes before the check ended: the app that was measured was not the app
that was started. The two failures of the indicator of the recording — the
time was empty and the size was empty — come from that: the app had nothing
left to show, because it was killed in the middle of the recording of "Phase
4 Icy". **The check was made again at 11:37** (`run-merged-build-check-2.ps1`),
and the storm got a number of its own at 12:50 (§4.20). The two passes are
both in the evidence, and the failure of the first one is not a failure of the
app.

**And the check of the merge found a defect.** The clip that the second pass
saved was **a mixture of two stations**: its first 32 bytes are a frame of
mpeg audio of the station that played before, and from the byte 32 on it
carries the transport stream of the station that plays now (the packets are
188 bytes apart). The file was called ".mp3" because of its head, and it
carries a transport stream. The inspector found one frame of 26 ms in
1,698,988 bytes.

The cause is in the code, and it is in **both** branches: `playRemote()`
empties the buffer of the time shift when the station changes, but the reader
of the old stream lives in a thread of its own and it was still there. It went
on giving the bytes of the old station to the listener
(`onDataSourceBytesRead`), and the listener put them into the buffer that had
just been emptied. §2.6 promised the opposite: *every recording belongs to one
station, and every part of the buffer belongs to one station.*

**The fix** is the commit `0ac08143` of this branch: the source of a stream
that does not play any more is **retired** — a retired source gives no bytes
any more — and the player retires the source of the old station *before* the
buffer is emptied, so that the order is right. The decision is in a plain
class (`recording/StreamFeedGate.java`), so that it can be checked in a unit
test: 1348 tests, 161 suites, 0 failures, 0 errors, 3 skipped, lint 0 errors.

**The A/B of the repair on the phone.** The check plays the station with the
transport stream, then the station with the mpeg audio — *without restarting
the app*, because a restart throws the buffer away — and then saves the whole
buffer as a clip. The same check, the same phone, the same stations:

| the build | the clip | the frames of the audio |
|---|---|---|
| without the repair (97f1d263) | 4,017,619 bytes | **19 frames, 496 ms — the audio breaks after 7,923 bytes** |
| with the repair (0ac08143) | 2,436,531 bytes | **5,843 frames, 152,633 ms — the audio breaks at 2,436,531 of 2,436,531 bytes** |

The clip of the build without the repair begins with a frame of mpeg audio
and goes on with the bytes of the other station, so the frames do not fit
together. The clip of the build with the repair holds **one** station: whole
frames from the first byte to the last one, and it is shorter, because the
buffer was emptied when the station changed and holds the audio of the
station that plays now only.

The evidence is in `merged-build-check-2026-11-03/`.

**The two stations of the merged tree, and which tree is which.** The
measurements above were made on the tree of the morning (`f22712e3`, the tree
without the repair). The phase of the reliability measured **two** stations on
the tree **with** the repair (`558fe66d`, the tree the owner would ship), which
it put on the phone at 12:31:53; the files of the runs are in the evidence of
that phase (`validation/phase5-reliability/merged-tree-sessions/`):

| the station | the file | the numbers |
|---|---|---|
| Xtream Radio 1 (the station of the mock server) | `merged-xtream-radio-1-2.json` | 240,014 ms, **1** rebuffering event of 2,562 ms, **0** underruns, **0** jumps, 0 errors, 0 stalls, 0 reconnects, 229,208 ms of 240,014 ms rendered (**96 %**), 4,213,456 bytes, 1 reader, the first audio after 2,832 ms |
| Classic Rewind (a channel of a satellite radio, out of the internet) | `merged-classic-rewind-2.json` | 239,961 ms, **3** rebuffering events, 1 underrun, 1 jump, **26** errors, 1 reconnect that succeeded, 224,357 ms of 239,961 ms rendered (**94 %**), 4,596,788 bytes, the first audio after 1,823 ms |

The run of Xtream Radio 1 has the witness of the server in order beside it:
**one** connection of the phone, 12:32:47 → 12:36:47, 240 s, 184 answers — the
app did not open the stream a second time (the map of §4.21). The run of
Classic Rewind has no entry in the log of the server, and it must not have
one: that station comes out of the internet and not out of the mock server of
the workspace.

The 26 errors of the second run are **the internet and not the player**: the
log of the app holds `ExoPlaybackException: Source error` at 12:38:10.900 and
at 12:41:27.846, the player waited a second, opened the stream again, and the
bytes went on from 785,464 to 4,596,788. The build of this phase gave the same
picture on that station (28 errors, 1 reconnect).

**The difference between the two trees is the repair and nothing else.** The
command is short and so is the answer:

    git diff --stat ca1be67e 558fe66d -- app/
    5 files changed, 170 insertions(+)

The five files are `ExoPlayerWrapper.java`, `IcyDataSource.java`,
`RadioDataSourceFactory.java`, `StreamFeedGate.java` and the test of that
gate. The repair retires the source of the old station before the buffer is
emptied: it changes what happens when the station changes, and not the
playback of a single station. The two trees may therefore be compared station
by station, and the numbers of the storm of §4.20 belong to the tree with the
repair.

### 4.20 The storm of the broken stream in the build of the merge

The storm was the one number of the build of the merge that was missing
(§5.6): the session of the workspace could not open the search of the app,
twice, so the station was never played against the broken copy. **Those two
failures were readings of the screen and not the build** (§4.23): the dump of
the screen fails on a phone that dozes, and the tool read the screen of an
earlier moment as if it were the screen of now. **The phone carried the merge
of 11:00 then** (`f22712e3`, 17,575,732 bytes, sha256 `c6eb8570…`, the package
that was pulled off the device at 11:15:54) — the tree without the repair of
the buffer; the package with the repair came at 12:50:41, and the number was
measured after it. The session ran a third time with the **list of the
history** instead of the search — the search is the slow part of the tool on
this phone (§4.19), the history is not — and the station played against the
broken copy for four minutes on the build of the merge with the repair of the
buffer (558fe66d, the free package of 17,576,021 bytes, sha256 `d3ed7574...`,
the same file as the package of the build).

| the number of the session | the base 0209ef73 | this phase 97f1d263 | the reliability phase 0051cee9 | the tree of the morning 9091e949 | **the build of the merge 558fe66d** |
|---|---|---|---|---|---|
| The rebuffering events | 654 | 663 / 669 | 111 (102 and 88 in other runs) | 105 | **99** (41,262 ms) |
| The audio that was rendered | 103,572 ms (43 %) | 101,179 / 104,650 ms (42 / 43 %) | 121,163 ms (50 %) | 121,405 ms (50 %) | **120,512 ms of 240,061 ms (50 %)** |
| The underruns | 1,216 | 1,237 / 1,292 | 1,045 | 1,057 | **1,145** |
| The jumps of the position | 36 | 35 / 41 | 40 | 36 | **36** (the longest 8,749 ms) |
| The errors and the stalls | 0 and 0 | 0 and 0 | 0 and 0 | 0 and 0 | **0 and 0** |
| The reconnects | 0 | 0 / 0 | 5 (all of them a success) | 5 (all of them a success) | **5 (all of them a success)** |
| The rule of the loop | — | — | 27 times | 25 times | **32 times** |
| The bytes of the stream | 4,217,968 | 4,217,968 / 4,215,712 | 4,221,728 | 4,220,036 | 4,217,968 |
| The readers of the ring buffer | 1 | 1 / 1 | 1 | 1 | **1**, and 0 after the stop |

**The merge softens the storm, it does not take it away.** The 99 events stand
next to the 654 of the base, the 663 and 669 of the build of this phase and
the 111, 102 and 88 of the build of the reliability phase — and next to the
105 of the tree of the morning: the same kind of number as the tree of the
merge, and the difference of six events is the variation of the symptom, not
a change of the build (§4.15). The rule of the loop of the reliability phase
runs in the merged build (**32** times, every one of the five reconnects a
success), and the reader of the ring buffer is one in every reading and none
after the stop.

**The witness beside the number.** The log of the broken copy holds the
traffic of the window: six connections between 12:51:11 and 12:55:11 — the
opening of the stream and the five reconnects of the rule of the loop — 193
answers, all of them on the route of the station. The log of the server in
order holds **nothing** between 12:36:47 and the end of the window: the phone
was on the broken copy for the whole four minutes. The log holds **199**
lines in all: six are the opening of a stream and 193 are the answers, the
rest being the questions of the metadata with the answers of the server with a
404. The phase of the reliability has read the same log and has written the
same witness down from its side (the commit `400f999` of the workspace): the
whole window went against the broken copy, so the 99 events belong to one
pure run of four minutes, like the 88, 102 and 111 of the build of that
phase.

**And the same measurement again, with the tree of the merge of the tips of
this moment.** The other phase asked for it, and the reason is the one that
has been written down again and again: the build that was measured here was
the prototype of 12:27, and **the tree of the merge moves with the tips**. The
tree of the tips of 17:00 was `74630eb2` (a name of a moment: the tracker of
the product is a part of the tree), and

    git diff 74630eb2 558fe66d -- app/

is **empty** — the code of the tree that the merge writes is the code of the
prototype, so the package on the phone was the build of the merge and **no new
build was needed**. The window of 17:07 to 17:12 made the measurement again:
the same broken copy on 8101, the same station, the same script, the same four
minutes, the package `558fe66d` on the phone (installed at 17:07:27).

| the number of the session | the run of 12:51 | **the run of 17:07** |
|---|---|---|
| The rebuffering events | **99** (41,262 ms) | **102** (48,497 ms) |
| The audio that was rendered | 120,512 ms of 240,061 ms (50 %) | **119,658 ms of 240,066 ms (49.8 %)** |
| The jumps of the position | 36 (the longest 8,749 ms) | **35** (the longest 8,714 ms) |
| The errors and the stalls | 0 and 0 | **0 and 0** |
| The reconnects | 5 (all of them a success) | **5** (all of them a success) |
| The rule of the loop | 32 times | **24 times** |
| The bytes of the stream | 4,217,968 | **4,214,584** |
| The readers of the ring buffer | 1, and 0 after the stop | **1**, and 0 after the stop |

**So the merged build sits in the first group of the table of the other
phase**: 88, 102 and 111 events and 48 % to 50.4 % of the wall clock rendered
for the branch as it is, 654 events and 43 % for the base. The second sample of
the merge gives **102 events and 49.8 %** — the same group, one sample
further. The witness has the same shape: the log of the broken copy holds
**199 lines, six connections and 187 answers** — the opening of the stream and
the five reconnects of the rule of the loop. The rule of the loop fired **24**
times, one below the band of 25 to 32 of the table of that phase; the count
belongs to the run. The evidence is in
`validation/phase4-recording/merged-storm-check-2-2026-11-03/`.

**The state of the user.** The database held **(2309, 34, 2286)** before the
window and after it, and the file of the preferences held its ten keys, 40
stations in the list of the favourites, 1,000 stations of the directory and
14 of the history. **No setting of the user was touched** — the spool of the
time shift ran with the setting of the user (5 minutes).

**The hand-back.** The app is stopped, the tunnel is at 8099 → 8099, the copy
of the broken server is stopped and the package of the phase of the
reliability (0051cee9) is back on the phone: 17,532,948 bytes, sha256
`dd1c21fe...` — the package was pulled out of the phone and hashed, so that
the state of the hand-back is a fact and not a name.

The evidence is in `merged-storm-check-2026-11-03/`.

### 4.21 The comparison of the two branches on the broken stream, one build on each side

Each phase measured the broken stream with **one build on both sides** — the
same build against the server in order and the same build against the copy on
8101 — so the numbers of the two branches can be read against each other.
This is the half of the question "what does the merge bring" that the table
of §4.15 does not hold, because there the two builds were measured in
different sessions.

| the same build on both sides | this phase 97f1d263 (the clean A/B of 09:51 and 10:05) | the reliability phase 0051cee9 (the A/B of 08:24 and 08:31 to 08:35:52) |
|---|---|---|
| **Against the server in order** | **1** event (2,572 ms and 2,601 ms), **0** underruns, **0** jumps, 0 errors, 0 stalls, 0 reconnects, 231,609 and 231,427 ms of 240,316 and 240,218 ms rendered (**96 %**), 4,217,968 and 4,215,712 bytes, 1 reader | **1** event (2,584 ms), **0** underruns, **0** jumps, 0 errors, 0 stalls, 0 reconnects, 231,806 ms of 240,258 ms rendered (**96 %**), 4,217,968 bytes, 1 reader (`sessions/xtream-radio-1-good-fixed-build.json`) |
| **Against the broken copy on 8101** | **658** and **663** events (24,589 and 24,104 ms), **1,214** and **1,223** underruns, **38** and **39** jumps, 0 errors, 0 stalls, **0** reconnects, 100,962 and 98,931 ms of 240,225 and 240,207 ms rendered (**42 %** and **41 %**), 4,215,712 bytes, 1 reader | **102** events (45,949 ms), **1,042** underruns, **31** jumps, 0 errors, 0 stalls, **5** reconnects and every one of them a success, **26** times the rule of the loop, 120,310 ms of 240,227 ms rendered (**50 %**), 4,219,096 bytes (`sessions/xtream-radio-1-broken-fixed-build.json`); and **111** events (46,780 ms), **1,045** underruns, **40** jumps, 5 reconnects, **27** times the rule, 121,163 ms of 240,224 ms rendered (**50 %**) in the run that **this** phase made against the same broken copy at 09:08 with the same build on the phone (claim 18, `loop-rule-check-2026-11-03/`); and **88** events (48,504 ms), **38** jumps, 5 reconnects and every one of them a success, 4,214,584 bytes and **48 %** rendered (115,748 ms of 239,985 ms) in the run of the other phase of the afternoon with the package that the phase delivers (the report of that phase, the commit `3e90b26` of the workspace) |

**Which of these runs has the witness of the server beside it.** A server
deletes its own log at every start, so the copies that are kept are the only
windows of the day that still have a witness. The tool that maps them is
`scripts/map-server-logs.py` of the workspace:

    python scripts\map-server-logs.py --from 08:10:00 --to 08:45:00
    ...
    NO copy of the log of a server holds the window 08:10:00 -> 08:45:00

The clean A/B of this phase (09:51 and 10:05) has the witness of the server on
**both** halves: the copy of the log of the server in order (09:56:38 ->
10:01:26 and 10:00:00 -> 10:10:23) and the copy of the log of the broken copy
(09:52:01 -> 09:56:30 and 10:10:39 -> 10:15:08). The run of 09:08 of this
phase has it as well (09:08:14 -> 09:12:44), and so has the run of 10:46 of
the other phase (10:46:33 -> 10:50:33 — six connections: the opening of the
stream and the five reconnects of the rule of the loop, which the counters of
the app count as `reconnects: 5`).

The A/B of 08:24 and 08:31 to 08:35:52 of the other phase has **no** copy of
the log of the server in order: nothing of the window from 08:10 to 08:45
survives, in the workspace or in the session logs of the runtime of the two
phases. That A/B therefore rests on the counters of the app, and the counters
are a witness of their own: the good half holds 1 event, 0 underruns and 0
jumps while its bytes grow to 4,217,968, and the broken half holds 102 events
and 31 jumps. A counter that grows to the end belongs to a pure run, while a
mixture freezes the counters and lets the bytes go on growing (§4.10.1).

**The two names of that run are one run.** The other phase names a run by the
file that holds it, and this phase named the same run by its end ("the run of
08:35:52") and by its start ("the run of 08:31"). Both names belong to the
file `sessions/xtream-radio-1-broken-fixed-build.json`: **102** events, **1,042**
underruns, **31** jumps, **5** reconnects that all succeeded, **50 %** rendered,
244.6 s measured, the pid 19111 in all thirteen readings. Both sides can name
it the same way: the run is **08:31 to 08:35:52**.

The map is in `server-log-2026-11-03/server-log-placement.txt` of this phase.

**What the merge brings, in one line.** Against the stream in order the two
branches are the same (one event, no underrun, 96 % of the wall clock
rendered). Against the broken stream they are not: the build of this phase
gives **658 and 663** events and **0** reconnects — the storm of the base, with
the extractor running dry again and again on the one stream that the player
opened — while the build of the reliability phase gives **102** events with
**5** reconnects that all succeeded and the rule of the loop **26** times
(**88** events and 24 times the rule in its other run of the same build of
10:48, `sessions/xtream-radio-1-broken-delivered-build.json`).
**The merge brings the rule of the loop and nothing else**, and it brings it
on top of the recording code without an obstacle: the build of the merge
gives **99** events, **5** reconnects, 32 times the rule and **50 %** of the
wall clock rendered (§4.20), and the recording side of it works as well
(the clip of the time shift, the head after a reconnect, §4.19).

**And the counter that carries this difference is the count of the events and
the share of the wall clock, not the underruns of the audio.** The table above
shows it: 1,214 and 1,223 underruns on one side, 1,042 and 1,045 on the other
— about a fifth apart — while the events are six to eight times apart and the
wall clock 41 % against 50 %. The rule of the loop does **not** make the
broken stream whole; the decoder runs dry about as often with the one build as
with the other. What it changes is how often the player has to wait and how
much of the wall clock the audio fills (§4.13.1).

**The storm is not a pile of leftover streams.** The file of the storm of
this phase
(`validation/phase4-recording/storm-2026-11-03/connections-and-threads.txt`)
holds, while the build of this phase plays the broken stream, **one** thread
of the ring buffer and **three** established connections, flat from 07:21:56
to 07:23:01, with `reconnects: 0` and the reader counted at **1** in every
one of the twelve readings. The player opens the stream **once**, and the
extractor of the corrupted transport stream runs dry again and again on that
one stream. Nothing piles up — the leftover reader of the base is a real
defect, but it is a **different** case: the change of the station (§4.11,
claim 15).

**The 111 events and the 40 jumps against the 102 events and the 31 jumps:**
two samples of one distribution. The 111-event run is **mine** — the
independent check of the rule of the loop of 09:08 (claim 18): the same build
of the reliability phase on the phone (the package was pulled out of the phone
and hashed), the same station, the same broken copy on 8101, the same four
minutes, the script of this phase. The 102-event run is the one of the other
phase of 08:31 to 08:35:52. The difference in the setup is therefore the
**script** and the hour of the day — and the counters are the app's own, so the
script cannot explain 40 jumps against 31. The symptom varies from run to run,
as it does
in the other family (21, 88, 102, 88 and 111) and in the other one (654 for
the base, 658, 663 twice, 669, 676 and 677 for the build of this phase): **the
two runs
are two samples of one distribution**, and the number of a single run is not
the number of a build.

**And the reader of the station that is left behind is gone with the package
that the phase delivers.** The other phase has measured the change of the
station with the package `0051cee9`: one thread of the ring buffer while the
station plays and **one** with **another** number after the change — the
reader of the old stream and its connection are gone — and none 45 seconds
after the change and after the stop (the report of that phase, the commit
`3e90b26` of the workspace). **Claim 15 of this phase stands with the package
that is shipped**: the leftover reader of the base is a real defect of the
base, and the repair of the other phase (`2224b9e6`) closes it.

The evidence is in `clean-ab-2026-11-03/`, `clean-ab-2-2026-11-03/`,
`storm-2026-11-03/` and `loop-rule-check-2026-11-03/`.

---

### 4.22 The recording path of the build of the merge, on the phone

**What was missing.** The recording path of the build of the merge had never
been measured. §4.19 measured the features of the phase on `f22712e3` — the
tree of the morning, which does not hold the repair of the buffer of the time
shift — and the A/B of that repair was made between two builds of **this**
branch alone (`97f1d263` without the repair, `0ac08143` with it). **The branch
of the reliability was in neither half.** So the build the owner would ship
had never played the transport stream and the mpeg audio one after the other,
its clip of the time shift had never been read, and its recording of a
transport stream had never been pulled off the phone and measured.

**Which build.** The package `558fe66d` — 17,576,021 bytes, sha256
`d3ed7574d9f2b783c2c6be1169e569881da3562fc844f8f91e0ee8a9b07b68b5` — was
installed at **15:43:28** and pulled straight back out of the phone with the
same size and the same hash. Its code is the code of the tree that the merge
writes with the tips of this moment: `git merge-tree --write-tree` writes
`d472456d` (the hash of the tree moves with the tips, the code of `app/` does
not) and `git diff d472456d 558fe66d -- app/` is **empty**, main and test
alike.

**The clip of the time shift after a change of the station.** The station with
the transport stream (`Xtream Radio 1`) plays, then the station with the mpeg
audio (`Phase 4 Icy`) — **without a restart of the app**, because a restart
throws the buffer of the time shift away. The buffer said `01:20`, the menu
offered `Save everything in the buffer (01:31)`, and the file that came was

    Phase_4_Icy - 2026-11-03 - 15-46 - 1_31.mp3    2,407,341 bytes
    5,773 frames, 150,804 ms, the audio breaks at 2,407,341 of 2,407,341 bytes

**The clip carries one station only.** The first bytes are `ff fb 90 00` — a
frame of MPEG-1 layer III — there are 5,773 sync bytes in the file, and there
is no transport stream sync anywhere in it. The repair of the mixed station
holds in the build of the merge: the bytes of the transport stream do not get
into the clip of the station that plays now.

**The recording of a transport stream.** The check of the workspace reported a
failure here, and **the failure is the check**. It waits thirty seconds for
the publication of the recording (`phase4-ts-check.py:146`,
`wait_until_published(timeout=30.0)`), the publication of this build came
just past that window, and the check then read **the old file of 11:20** — a
channel of the satellite radio, whose audio is AAC, so the test of the frames
of the mpeg audio does not apply to it. The file that the app published was
pulled off the device and measured with the tool of the workspace
(`scripts/inspect-ts.py`):

    Phase_4_TS_-_-_2026-11-03_15-47.ts    1,579,952 bytes
    the packets: 8,404      the packets that do not start with 0x47: 0
    the packets per pid: 0: 68, 257: 8,268, 4096: 68
    the tables with a right crc: 68 of the pattern table, 68 of the map table
    the packets of the audio with a broken counter: 0
    the clock of the program runs over 89,775 ms, the clock that went backwards: 0
    the frames of mpeg audio in the stream: 3,445
    the first frame is at the byte 0 of the audio
    the frames that fit together: 3,445      the frames that do not fit: 0
    the result: the stream is whole

**The storm with the time shift off.** The missing half of the pair of §4.13,
on the build of the merge: the same broken copy on 8101, the same station,
the same four minutes, the setting of the time shift at 0 (the app stopped,
the file of the preferences written atomically by `scripts/prefs_file.py`).

| the number of the session | the time shift **on** (12:51) | the time shift **off** (15:49) |
|---|---|---|
| The rebuffering events | **99** (41,262 ms of buffering) | **80** (47,655 ms of buffering) |
| The audio that was rendered | 120,512 ms of 240,061 ms (50 %) | 121,376 ms of 240,081 ms (**50.5 %**) |
| The underruns | 1,145 | — |
| The jumps of the position | 36 (the longest 8,749 ms) | 37 (the longest 9,850 ms) |
| The stalls, the errors, the reconnects | 0, 0, 5 (all of them a success) | 0, 0, 5 (all of them a success) |
| The rule of the loop | 32 times | — |
| The bytes of the stream | 4,217,968 | 4,216,840 |
| The readers of the ring buffer | 1 | 1 |

**So the spool of the time shift is not the cause of the storm here either**:
with the spool closed the build of the merge gives 80 events and 50.5 % of the
wall clock rendered, with the spool open 99 events and 49 % — one family, the
family of the tip of the reliability phase (88 to 111 events, 48 % to 50.4 %).
The number of a single run is not the number of a build (§4.21), so the 80
events are one sample below the band and not a new family. And the bytes of
the four minutes are 4,216,840 — the band of the tip (4,217,968 to
4,221,728) and not the 18,257,244 of the build whose ring buffer is released
before a new stream (§4.13.1).

**And the build of the merge against a station of the satellite radio.** The
other phase played "SiriusXM Hits 1" for four minutes with the package
`558fe66d` on the phone (installed at 16:41:24; the file of the session:
`validation/phase5-reliability/sessions/siriusxm-hits-1-merged-tree.json`,
16:58:54): **1** rebuffering event of 4,348 ms, **0** underruns, **0** jumps of
the position, **0** reconnects, **0** times the rule, 229,380 ms of 240,016 ms
of the wall clock rendered (**95.6 %**), **1** reader of the ring buffer, 0
errors and 0 stalls. The station comes out of the internet and not out of the
mock server of the workspace, and the tunnel was at 8099 → 8099.

**The state of the user after the window.** The data of the user is the same
before and after: **2,309** stations, **2,286** imported, **34** favourites,
**331** rows of the history, and the file of the preferences holds its **ten
keys** (favourites 40, default 1000, history 14) with
`settings_timeshift_minutes` back at **5**. The settings of the phone are back
at the values of the user (the rotation on, the screen after 30 s, the
plug-in setting off), the app is stopped, the tunnel is at 8099 → 8099, the
copy of the broken server on 8101 is stopped, and the package of the phase of
the reliability (`0051cee9`, 17,532,948 bytes, sha256
`dd1c21fe744ce17c184f37500d6a617918f70f89458e53c23a20a15a95ead05f`) is back
on the phone — pulled off the phone and hashed, so that the hand-back is a
fact and not a name. The rows of the history are **332** and not 331: the app
wrote the station that the window played.

**And at 16:16 the build of the merge went on the phone instead of that one.**
The phase of the reliability asked for it, and the reason is right: the `app/`
tree of `558fe66d` is byte for byte the tree that the merge writes
(`git diff d472456d 558fe66d -- app/` is empty), so it carries the code of the
two phases together and it is the build the decision of the owner is about,
while `0051cee9` is the tip of the branch of the reliability alone. The
package was pulled out of the phone again and hashed: **17,576,021 bytes,
sha256 `d3ed7574d9f2b783c2c6be1169e569881da3562fc844f8f91e0ee8a9b07b68b5`** —
the same file as the package of the window, to the byte. **It was on the phone
from 16:16:01 until 16:31:04**, when the other phase took it for the check of
the reader of the station that is left behind and put its delivered package on
it (`0051cee9`, 17,532,948 bytes, sha256 `dd1c21fe…`, pulled off the device and
hashed). **The build of the merge is on the phone since 20:00:35** (the record
of the installation: `dumpsys package net.programmierecke.radiodroid2` says
`lastUpdateTime=2026-11-03 20:00:35`), and the package that was pulled off
the device at 20:38 carries the commit **558fe66d** in its resources — read out
with the tool of the phase, `read-the-commit.py`. The app is **stopped** (no
pid), the tunnel is at **8099 → 8099**, only **8099** listens (pid **74492**
since 20:35:02, the paced code of the server) and 8100, 8101 and 8102 are free.

**A note on the tool of the screen.** The four failures of the other phase
(`dump()` in `scripts/ui.py` ignores the result of `uiautomator dump` and does
not remove `/sdcard/ui.xml` before it, so a failed dump leaves the screen of
an earlier moment on the phone and the tool reads it as if it were now) are
**the tool and not the build**. The fix of the other phase was applied in this
window in `validation/phase4-recording/merged-window-2026-11-03/uifix.py`,
which is imported before the check, so that the check binds the fixed reading
of the screen; the scripts of the workspace were not touched while the window
of the other phase ran with them. **The fix is now in the tool itself**, with
the cause of the failure measured on the phone (§4.23).

The evidence is in `validation/phase4-recording/merged-window-2026-11-03/`
(the log of the window, the report of the clip, the file of the recording of
the transport stream, the file of the session of the storm, the two packages
that were pulled off the phone and the copy of the file of the preferences).

### 4.23 The reading of the screen: the tool, not the build

The other phase named the defect of the tool of the workspace and the shape of
the four failures: the result of `uiautomator dump` is not looked at, and the
file of the last dump is not removed before the dump. A failed dump therefore
leaves the file of an earlier dump on the phone, the `cat` reads it, and the
tool reads **the screen of an earlier moment** as if it were the screen of now
— without an error. The button of the recording was "not found", the indicator
was empty, `open_drawer()` found no "RadioDroid" and `open_search()` had no
field, and the check of the reconnect measured an app that never played.

**The cause was measured on the phone, and it is not a stuck service.** The
phone was mine, and the measurement is in
`validation/phase4-recording/ui-dump-service-2026-11-03/`:

| the question | the measurement | the answer |
|---|---|---|
| Is a service of the dump held by a process? | `ps -A` before, during and after the failure | **no** — no process holds it |
| Does `adb shell pkill -f uiautomator` clear it? | the kill, then the dump after 1 s, 3 s, 8 s and 20 s | **nothing to kill** (exit 1) and the dump still fails |
| Does waiting help? | the same four dumps | **no** |
| What does the dump answer? | the two streams read apart | **`ERROR: null root node returned by UiTestAutomationBridge.` on stderr**, and the stdout of the failed dump is **empty** |
| Is the dark display the cause? | the phone left alone for three minutes with the display off (`mScreenState=OFF`) | **no** — the dump works for minutes in that state |
| What is the state that fails? | `dumpsys power` and `dumpsys display` with every dump | **the phone that dozes** (`mWakefulness=Dozing`) — and there the dump has **two** shapes |

The two shapes of the failure are the two halves of the four failures:

1. **the dump fails** — "null root node", the file is not written, and the
   reading of the tool is empty (or, before the removal of the file, the
   screen of an earlier moment);
2. **the dump succeeds and shows the lock screen** — the tree of the dozing
   phone is `com.android.systemui:id/legacy_window_root`: **17 nodes and not
   one text**. The tool reads that as a screen without the wanted text, and it
   says so without an error.

The cure is the same for both: **the screen has to be awake**. The tool of the
workspace already had `wake_screen()`; the reading of the screen did not use
it.

**The fix is in one place, and the other five copies use it.** `scripts/ui.py`
got `dump_root()`, which is the single decision:

* the screen is woken up before the dump when it dozes,
* the file of the dump is removed before the dump,
* the result of the dump is looked at **on stdout and on stderr** — the
  message of the failure stands on stderr and the stdout of a failed dump is
  empty, so a check of stdout alone never sees the failure,
* a dump that fails is tried again with the screen awake, and a read that
  fails is reported as a failure instead of being an empty screen.

The five other copies of the reading (`ibero-check.py`, `integration-check.py`
— twice, `phase13-ui-check.py` — three times, `phase3-check.py` — twice and
`player-check.py`) call `dump_root()` now, and the driver of PowerShell
(`scripts/ui.ps1`) reads the two streams and wakes the screen as well. The
removal of the file of the dump was already there since 16:01 (the commit
`5cf76b2` of the workspace); what was missing was the look at the result of
the dump and the wake.

**And a second defect of the tool, found by the test of the fix.** The console
of Windows is cp1252, and a text of the screen can hold a character that it
cannot encode — the narrow no-break space of the file manager, U+202F. The
tool stopped in the middle of the report with a `UnicodeEncodeError`. The
console is now UTF-8, and it is set in `scripts/ui.py` at the import, so that
every tool that reads the screen has it.

**The test of the fix.** In the failing state (the phone dozing, the display
off), the reading of the tool gave nothing: the dump answered "null root
node" and wrote no file, or it wrote the lock screen with its seventeen nodes
and not one text. **The tool of the workspace reads the screen of now in the
same state: 37 lines of the screen**, with the texts and their bounds, and
the exit code 0. The commands and their results are in
`validation/phase4-recording/ui-dump-service-2026-11-03/`.

**What this says about the four failures.** They were the tool, and the
builds of the two windows were the merge of 11:00 (`f22712e3`, without the
repair of the buffer) and the build with the repair (`558fe66d`). The numbers
of the storm (§4.20) are the numbers of `558fe66d`, and they stand.

### 4.24 The clip of the build with the retirement, and the two halves of the repair

The other phase asked for the numbers of the A/B of the retirement: the clip
that the build with the retirement saves, and how many whole frames the
inspector finds in it — one station or two. They are here, and they are in
the evidence of the window of 12:13 (`validation/phase4-recording/
merged-build-check-2026-11-03/`).

**The clip of the build with the retirement** (the check of the saving of a
part of the stream, `558fe66d`, 11:27):

| the number | the value |
|---|---|
| the file | `Phase_4_Icy - 2026-11-03 - 11-27 - 2_32.mp3` |
| the size | **4,011,957 bytes** |
| the whole frames | **9,621** |
| the audio | **251,324 ms** |
| where the audio breaks | at 4,011,957 of 4,011,957 bytes — nowhere |
| the check of the container | "the part of the stream is a file of mpeg audio" — **ok** |
| the check of the frames | "the part of the stream holds whole frames of audio" — **ok** |
| the check of the metadata | "the part of the stream holds no metadata of the stream" — **ok** |

**One station only.** The whole buffer of the time shift (01:20) was saved,
and the file carries nothing but the mpeg audio of the station that plays.

**The A/B of the retirement itself** (the same check, the same phone, the same
two stations, the app not restarted between them — a station with a transport
stream, then a station with mpeg audio):

| the number | without the retirement (`f22712e3`) | **with the retirement (`558fe66d`)** |
|---|---|---|
| the size of the clip | 4,017,619 bytes | **2,436,531 bytes** |
| the whole frames | **19** | **5,843** |
| the audio | **496 ms** | **152,633 ms** |
| where the audio breaks | at **7,923** of 4,017,619 bytes | at 2,436,531 of 2,436,531 bytes — nowhere |
| the checks | two of three **FAIL** | all three **ok** |

**The clip without the retirement is the bigger one, and that is not a
quality.** It holds the head of the old station and then the transport stream
of the new one; the inspector finds one frame of 26 ms in 1,698,988 bytes of
it. The clip with the retirement holds one station and 152,633 ms of whole
frames.

**And the order in the tree of the merge.** The other phase wrote that each
branch has one half of the repair and the merge has both. It is right, and it
can be checked in the tree itself. The tree that
`git -C radiodroid-modern merge-tree --write-tree feature/phase5-playback-reliability
feature/metadata-pipeline-audit` writes for the tips of now (`d0677118`), in
`players/exoplayer/ExoPlayerWrapper.java`:

| the line | the call | of the branch |
|---|---|---|
| 199 | `playRemote(...)` | — |
| 209 | `stopRecording()` | the phase of the recording |
| 217 | `retireDataSource()` | the phase of the recording |
| 222 | `timeshift.reset()` | the phase of the recording |
| 316 | `releaseRingBuffer()` | the phase of the reliability |
| 318 | `radioDataSourceFactory = new RadioDataSourceFactory(...)` | — |

**The source of the old stream is retired (217) before the buffer is emptied
(222), and the release of the ring buffer of the old stream (316) stands
immediately before the new factory is built (318).** In the branch of the
recording alone the same file has `stopRecording()` at 203, `retireDataSource()`
at 211 and `timeshift.reset()` at 216, and then **the new factory at 299 with
no release of the ring buffer before it** — the release is only in the paths of
the stop (522 and 546). That is the half that the other phase has, and the
merge has it.

**The two consequences are two different things, and it is worth keeping them
apart.**

* **The clip of two stations needs the spool of the time shift.** It is the
  feature of this phase, and the branch of the reliability has no buffer of the
  time shift at all
  (`git ls-tree feature/phase5-playback-reliability -- app/src/main/java | grep -i timeshift`
  gives nothing), so **that defect cannot happen in the build of the other
  phase**. The cause is in the code of both branches — the reader of the old
  stream lives in a thread of its own — but it needs a place to put the bytes
  of the old station, and the other branch has no such place.
* **The recording across a change of the station is in both branches.** The
  base does not end a running recording when the station changes either, and
  the bytes of the old stream go on to the listener of the recording. The
  window in which that can happen is short in the build of the other phase
  (7 ms, §2.7 of the report of that phase) and long in the branch of the
  recording alone (87 s), and with the two repairs of the merge it is
  **zero**: `stopRecording()` is the first action of `playRemote()` and the
  source of the old stream is retired before the buffer is emptied, so
  nothing of the old station can reach the recording at all.

### 4.25 The file of the preferences of the user was damaged in the window of the seam — and it is back byte for byte

**WHAT HAPPENED.** The window of the seam wrote the setting
`settings_prerecord_seconds` into the file of the preferences of the user in
a form that the app cannot read. The number was the **text of the element**
and not the **value of an attribute**:

```
    <int name="settings_prerecord_seconds">5</int>       <- what the window wrote
    <int name="settings_prerecord_seconds" value="5" />  <- the form of Android
```

The app of the user reads that file with the parser of Android, the parser
stops at that element, the app writes `Cannot read … preferences.xml` into
the log, and the app writes the file again **with the keys it has in its
memory**. A file that the app cannot read is a file that the app has nothing
in its memory of, so the write that follows holds only the keys that the app
wrote after the failed read.

The keys of the user that were in the file before the window:

| the key | what it holds |
|---|---|
| `favourites` | the list of the favourites of the user — 40 stations |
| `history` | the list of the history of the user — 14 entries |
| `record_num` | the number of the recording that comes next — 43 |
| `settings_timeshift_minutes` | the window of the time shift — 5 |
| `widget_current_station_name`, `widget_current_station_uuid`, `widget_has_station`, `widget_is_playing` | the state of the player for the widget of the home screen |

The file of the user went from **1,145,865 bytes, sha256 `6c278f8f…`, ten
keys** to **1,091,602 bytes, seven keys** (the copy of the directory of the
radio browser, the history and the four keys of the widget were still in it)
and then to **1,090,369 bytes, two keys** (`default` and
`last_selectedMenuItem`). The `.bak` of the folder of the preferences holds
**198 bytes**: the broken file of the window, and not the file of the user.

**THE REPAIR.** The file was put back **byte for byte**: the copy that the
repair took out of the phone has the sha256
`6c278f8fec9ac9b1f8c1c5c230f8461afae20814cc60e33dba22ed525a639c9b` and the
1,145,865 bytes of the file of the user before the window. The app reads it
without a warning, and the screen of the favourites shows the stations of the
user again (`Grateful Dead`, `SiriusXM Hits 1`, `Celia Cruz AZÚCAR!`,
`Phish Radio`, `Poplandia`, `Radio: Grateful Dead`, `Unwell Music`).

Three rules came out of the repair, and they are in the tools of the
workspace now:

1. **a number of a setting that is a text is written as a text.** The app
   writes `settings_timeshift_minutes` as `<string
   name="settings_timeshift_minutes">5</string>`, and the setting of the
   seam is written the same way. The reader of the app accepts both
   (`PreferenceValues.getInt`), and the writer of the app writes the one it
   knows.
2. **the file is parsed before it is written.** The script of the measurement
   builds the new file, parses it with the parser of xml, and **refuses to
   write a file that does not parse**; it counts the keys of the file before
   and after the write, and the writer of the workspace puts the copy back
   when a key is lost (`scripts/prefs_file.py`).
3. **the number of the next recording is not computed from the names of the
   files.** A script of the repair took the digits out of the names of the
   recordings of the device and found `42026110315461313` — the name of a
   recording carries the date and the time of the day, not the number of the
   recording. The number of the user is **43**, and it is his.

### 4.26 The stream of the local server was never paced — and the seam of the recording

**THE DEFECT OF THE TOOL.** The server of the workspace promises in its own
head that it sends the audio of the stream in the time of the audio: *"The
stream carries 128 kbit/s, and it sends them in the time of the audio, like a
station does. A stream that sends faster would fill the buffer of the app and
would make the length of a saved part of the stream meaningless."*

It did not do that. The counter that the pacing uses was the number of the
bytes of the **last call** and not the number of the bytes of the **whole
stream**, and the stream is written in pieces — so every piece was sent as
fast as the socket took it, and the server never waited at all:

```python
    def _pace(self, written):
        target = self._stream_started + written / float(BITRATE_BYTES_PER_SECOND)
```

Measured against the server of the workspace (`validation/phase4-recording/seam-check-2026-11-03/measure-stream-rate.py`,
12 seconds of the stream of the station `Phase 4 Icy`):

| the stream | the bytes in a second | the bitrate |
|---|---|---|
| the server of the workspace | 24,502 | 196 kbit/s |
| what the stream announces (`icy-br`) | 16,000 | 128 kbit/s |
| what the server was built for (`BITRATE_BYTES_PER_SECOND`) | 16,000 | 128 kbit/s |

**The stream carried 195 kbit/s while it announced 128 kbit/s — it was 1.53
times too fast.** Every length that was compared with the clock of the phone
is wrong by that factor: the file of the recording of §4.24 holds "251,324
ms" after the headers of its frames, and those 251 seconds are 164 seconds of
the wall clock. The fix is in the server (the counter of the whole stream),
and the numbers of this section were measured against the fixed copy.

**The server of the workspace on 8099 was restarted with the fix on the 3rd of
November at 20:35:02.** The old process — pid 45660 of 11:58:23 — ran the code
of before the fix. The new one sends **15,677 bytes in a second = 125,415
bit/s** against the **128 kbit/s** that the stream announces: **0.98** of it,
where the old process sent 24,363 bytes in a second. The measurement is the
same one as above:

    python validation\phase4-recording\seam-check-2026-11-03\measure-stream-rate.py 12 8099

The evidence is in
`validation/phase4-recording/seam-check-2026-11-03/server-restart-2026-11-03.txt`.
The restart touched nothing else: the tunnel is at **8099 → 8099**, the app was
not running, and the file of the preferences of the user holds its ten keys.

**THE SEAM.** The setting `settings_prerecord_seconds` says how many seconds
of the stream are written into the file **before** the recording starts. The
player keeps the last twenty seconds of the stream in the ring buffer of the
rewind (`REWIND_BACK_BUFFER_MS = 20_000`, the ring buffer holds 491,520
bytes), and the recording takes the seconds out of it
(`RingBufferDataSource.copyRecentAudioBytes`, called by
`ExoPlayerWrapper.startRecording`).

Two windows were measured on the phone with the setting in use, and **the
file of the recording did not break at the seam** — the chain of the frames
is whole from the first byte to the last, and the decoder of the FFmpeg
found no line of error in either file
(`validation/phase4-recording/seam-check-2026-11-03/independent-check-with-ffprobe.txt`):

| the window | the setting | the file | the frames | the audio |
|---|---|---|---|---|
| 18:06 | 5 s | 2,748,864 bytes | 6,592 | 172,199 ms |
| 19:16 | 10 s | 5,659,107 bytes | 13,571 | 354,507 ms |

**How many seconds the setting adds is still an estimate, and not the
difference of two measured files** — the A/B with the setting at **0** was
not run. The estimate of the window of 19:16 comes out of the clock of the
phone and the growth of the file:

| what | the number |
|---|---|
| the file of the recording was opened (the log of `MediaProvider`) | 19:16:47.629 |
| the playback was paused, which ends the recording | 19:20:10 |
| the recording ran | 203.4 s |
| the file grew in the middle of the recording | 213,504 bytes in 8 s = 26,688 B/s |
| the bytes of the recording that the clock explains | 203.4 s × 26,688 B/s = 5,428,000 B |
| **the bytes that the clock does not explain** | **231,000 B** |

Those 231,000 bytes are the copy of the ring buffer: the ring buffer measures
the rate of the stream itself (`measuredBytesPerSecond()`) and copies
`rate × 10 s` of it, which is 231,000 B to 264,000 B at the rates that this
stream delivered. **The seam is in the file, and it is the setting of ten
seconds within the error of the estimate.**

**What was still open at this point.** The clean A/B — the same run with the
setting at **0**, where the file must hold nothing but the live part — was
made afterwards, and it is §4.27. The number above is therefore an
**estimate with an error of a few percent**, not the difference of two
measured files.

### 4.27 The A/B of the seam: the setting adds what the ring buffer holds

The A/B is two runs of the same kind, one with the setting at **10** and one
with the setting at **0**, each a recording of about thirty seconds against
the station `Phase 4 Icy`, with the stream of the **paced** server of the
workspace (§4.26) — with a paced stream the length of the file in
milliseconds *is* the time of the wall clock, so the file can be compared
with the clock of the phone.

| the setting | the recording ran | the file holds | the frames | the bytes | the extra |
|---|---|---|---|---|---|
| **10 s** | 30 s (19:42:52 → 19:43:22) | **35,108 ms** | 1,344 | 560,448 | **+5,108 ms** |
| **0 s** | 31 s (19:46:00 → 19:46:31) | **30,093 ms** | 1,152 | 480,384 | **−907 ms** |

Both files begin with a frame of audio, both are whole frames from the first
byte to the last, and the decoder of the FFmpeg finds no error in them. The
difference of the two runs is **6,015 ms**, and the clock of the phone has a
resolution of one second, so the number is **6,0 s ± 1,0 s**.

**The setting says ten seconds, and the file holds five. The log of the app
says why.** The pause that the tool of the workspace needs to read the screen
of the full player — the screen of the player is written every second, and
the dump of it fails with "could not get idle state" — **releases the ring
buffer**:

```
19:42:37.532 I/ExoPlayerWrapper: Pause: the player is stopped and released.
                                The stream has to be opened again when the
                                playback continues.
19:42:37.573 I/RingBufferDataSource: The ring buffer of the stream is released.
19:42:47.882 I/ExoPlayerWrapper: The stream is opened. ... rewindBuffer=true
19:42:52                       the button of the recording is tapped
```

The stream is opened again from the beginning at 19:42:47, and the tap is at
19:42:52: **the ring buffer held the five seconds that were played since the
pause**, and not the twenty seconds it holds when the playback is not
interrupted. The copy is bounded by what the buffer holds
(`RingBufferDataSource.copyRecentAudioBytes`: `toCopy = min(rate × the
setting, the bytes that are retained)`), so the file holds those five
seconds — 5,108 ms — and not the ten seconds of the setting.

**So the seam is the setting, as long as the ring buffer still holds that
many seconds — and a pause of the playback empties it.** The window of 19:16
is the other half of the proof: there the reading of the animating screen
worked, the playback was not interrupted, the buffer held its twenty
seconds, and the copy was the full setting (about 231,000 bytes, §4.26).

The finding for the user: the setting works, and it is written into the file
before the recording starts, and the file of the recording is whole. What the
setting cannot promise is the number of seconds, because the number is
bounded by the buffer of the rewind and the buffer is emptied by a pause of
the playback.

---

## 5. What is not there yet

### 5.1 The recording that starts by itself — the design

**Not implemented.** The manual recording is measured and works; a
recording that starts by itself is not, and it is not pretended to be.

The app already holds the parts that such a recording needs:

* `AlarmManager.setAlarmClock()` and `setExact()` are used by the alarm of
  the app (`alarm/RadioAlarmManager.java`).
* The manifest holds `USE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`,
  `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`.
* `BootReceiver` puts the alarms of the app back after a restart.
* `PlayerService` is a foreground service of the type `mediaPlayback`, and
  it holds the `MediaSession`.

The design that follows from that:

**The table of the recordings.** A new table `scheduled_recordings` with
the station, the time of the day, the days of the week, the length, the
state and the name of the file of the last run. The table is in the
database of the app, so the jobs survive a restart of the app.

**The firing.** The alarm of a job goes to a `BroadcastReceiver`, which
starts the `PlayerService` with the station of the job. The service plays
the station and starts the recording through the same `RecordingsManager`
that the button of the player uses. One code path, one set of rules.

**The weekly repetition.** `AlarmManager.setRepeating()` is inexact on
Android 5 and later, and a weekly job would drift. The job therefore
schedules the **next** occurrence for itself when it fires. The next
occurrence is put back after every restart of the device, by the
`BootReceiver`.

**The overlapping jobs.** Two jobs that fire at the same time would want the
same player. The rule is one recording at a time: the job that fires first
takes the player, and the job that finds the player busy is put back by
some minutes and says so in the log. Two jobs of the same station are the
same job.

**The limits of the system.** A job that is to start exactly on the minute
needs the exact alarm, and the user has to grant it. The app already asks
for it for the alarm of the radio. Without the permission, the job runs
late, and the app says so.

**The battery.** The exact alarm wakes the device, the service runs in the
foreground while it records, and the recording stops when the length of the
job is over. The service is the same one that plays the radio, so there is
no second service to keep alive.

**The silence of the user.** A recording that starts by itself is only made
for a job that the user has set up in the app. The app never records a
station that the user did not ask for, and the job can be seen and can be
thrown away at any time.

**What is still open.** Whether the service of the app may hold a recording
that was started by a job while the user plays something else in the
meantime. The rule of one recording at a time answers it, but the app has
to say what happens to the playback of the user.

### 5.2 The choice of a place inside the buffer

The saving of a part of the stream offers the lengths that the buffer holds.
A choice of any place inside the buffer would need a slider over the
buffer, and the buffer would have to show what is in it. The buffer holds
the audio of the station, and the parts are not indexed by the track, so the
slider could only show the time. It is not built.

### 5.3 The buffer of the time shift is not a recorder of the day

The buffer holds what the setting says: up to thirty minutes. A recording
that keeps the stream of a whole day is a different thing, with a different
amount of space on the disk and a different care for the space of the
device. It is not built.

### 5.4 The second player

The app has a second player, the one of the media of the system
(`players/mediaplayer/`). It writes its recording through a proxy of its
own. The time shift is fed from the player of Media3 only. The recording of
the second player was not touched by this phase, and the format of its file
is not read out of the bytes.

### 5.5 The seconds before the recording: the seam was measured, and the piece that can be missing was not there

The setting `settings_prerecord_seconds` says how many seconds of the
stream are written **before** the recording starts. Those seconds come out
of the buffer of the rewind, and the live stream takes over when the
recording starts.

**The seam is measured now (§4.26 and §4.27).** In the three windows with the
setting in use — **5 seconds** at 18:06, **10 seconds** at 19:16 and **10
seconds** at 19:42 — the file of the recording holds **whole frames from the
first byte to the last** (6,592, 13,571 and 1,344 frames), it begins with a
frame of audio, and the decoder of the FFmpeg found no line of error in any
of the files. The copy of the ring buffer begins at the beginning of a
segment of the audio (`RingBufferDataSource.snapToSegmentBoundary`), so the
frames fit together at the seam.

**How many seconds the setting adds is measured too (§4.27).** The A/B of the
two runs — the setting at 10 and the setting at 0, each a recording of about
thirty seconds against the paced stream of the workspace — gives a difference
of **6,0 s ± 1,0 s**, and the log of the app says why it is not the ten
seconds of the setting: the pause that the tool needs to read the screen of
the player **releases the ring buffer**, and the buffer held only the five
seconds that were played since the pause. In a run without a pause before
the recording (the window of 19:16) the copy was the full setting.

The piece that the earlier reading of this section named — the buffer of the
rewind is filled by the thread that reads the stream, and the live stream is
given the bytes **before** the buffer is filled, so the two can be one read
of the connection apart (up to 16 kB, about one second at 128 kbit/s) — was
**not missing in any of the measurements**. **Three samples are not a proof**,
and the fix would need the thread that reads the stream and the thread that
starts the recording to agree on one place in the stream — and that belongs
to the player, which this phase does not rewrite.

The setting is **0** by default, so the seam is only there when the user asks
for it.

### 5.6 The storm of the broken stream — the merge softens it, it does not take it away

The storm of the broken stream has a number of its own in the build of the
merge now (§4.20): **99** rebuffering events, 50 % of the wall clock
rendered, five reconnects that all succeeded. The session of the workspace
could not open the search of the app, twice, and the number was missing for a
while; **the two failures were readings of the screen and not the build**
(§4.23), and the build on the phone then was the merge of 11:00
(`f22712e3`), not the build with the repair. The session ran a third time
with the list of the history and the number is there.

**What is not claimed: that the merge takes the storm away.** It softens it —
99 events and 50 % of the wall clock rendered against the 654 events and the
43 % of the base — and the storm itself is a property of the **base** that
both branches share. The recording code of this phase is not the cause of it
(§4.13 and §4.14 measure that), and a change that takes it away belongs to
the base code and not to one of the branches.

The numbers of the builds of the two branches are the numbers of those
builds (§4.14, §4.15), and the number of the tree of the morning (105
events) is the number of that tree. The build of the merge has a number of
its own now, and it is the same kind of number as the tree of the morning.

---

## 6. The commands and their results

The commands are run in `radiodroid-modern/`:

```powershell
$env:JAVA_HOME = 'C:\Users\grego\.pipecast-tools\jdk\jdk-17.0.20.1+1'
$env:ANDROID_HOME = 'C:\Users\grego\.pipecast-tools\android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
& 'gradlew.bat' 'clean' ':app:testFreeDebugUnitTest' ':app:lintFreeDebug' `
    ':app:assembleFreeDebug' ':app:assemblePlayDebug' '--console=plain'
```

| What | Result |
|---|---|
| The unit tests | **1344 tests in 160 suites, 0 failures, 0 errors, 3 skipped** (before this phase: 1244 in 147) |
| The lint | **0 errors**, 919 warnings and one hint. The task ends without an exception. The run of the first attempt died while the tool of lint wrote the quick fixes of the file `values-pt-rBR/strings.xml`; the exception was proved to be there before this phase as well (the lint was run on the clean tree, with the changes of the phase put aside), and it did not come back in the runs that followed. |
| The debug APK of the flavour `free` | built from the commit of the phase (`RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk`, **17,564,498 bytes**) |
| The debug APK of the flavour `play` | built from the commit of the phase (`RadioDroid-play-debug-DEV-0.86.912-morckx-97f1d263.apk`, **18,967,241 bytes**) |
| **The build of the branch of 13:45 (`98e7742d`)** | **1348 tests in 161 suites, 0 failures, 0 errors, 3 skipped**, lint with **0 errors** (919 warnings and one hint), `BUILD SUCCESSFUL in 54s` **from scratch** (`clean` before the other tasks). The two packages carry the hash of the tip in their resources: `RadioDroid-free-debug-DEV-0.86.912-morckx-98e7742d.apk` (**17,564,904 bytes**, sha256 `887b967f…`) and `RadioDroid-play-debug-DEV-0.86.912-morckx-98e7742d.apk` (**18,967,648 bytes**, sha256 `6072d029…`). Two commits of the code came after the commit of the phase: the repair of the mixed station (`0ac08143`) and the move of two members that keeps the merge free of a conflict (`32ecda40`, no change of the behaviour). Evidence: `validation/phase4-recording/branch-tip-build-2026-11-03/`. |
| **The build of the commit `121de8ad`** | **1348 tests in 161 suites, 0 failures, 0 errors, 3 skipped**, lint with **0 errors** (919 warnings and one hint), `BUILD SUCCESSFUL in 41s` for the build with the lint, and **28s** for the tests with `--rerun-tasks` (every task executed again, so the numbers are of this commit and not of an earlier run). The two packages carry the hash of the commit in their resources — `read-the-commit.py` reads `121de8ad` out of the `resources.arsc`, and not only out of the name of the file: `RadioDroid-free-debug-DEV-0.86.912-morckx-121de8ad.apk` (**17,564,894 bytes**, sha256 `36a9f48e…`) and `RadioDroid-play-debug-DEV-0.86.912-morckx-121de8ad.apk` (**18,967,649 bytes**, sha256 `4f2c7388…`). **The code of `app/` is the code of the tip of the branch**: `git diff 98e7742d 121de8ad -- app/` is empty, and the commits that came after `121de8ad` touch the reports of the phase and the evidence and no line of the program. The name of a package belongs to the commit it was built from, and not to the moment. Evidence: `validation/phase4-recording/branch-tip-build-2026-11-03/build-of-the-tip-121de8ad.txt`. |
| The check on the device | see `device-report.txt` and `clip-report.txt` |

The numbers above come from a build **from scratch** (`gradlew.bat clean` before
the other tasks) of the commit of the phase. The build that ran before the
commit of the phase gave a bigger APK (19,747,085 and 21,479,950 bytes): that
build was an **incremental** one, and the dexing of an incremental build holds
more than a clean build does. **No file of the program was changed between the
two builds** — the two builds stand on the same sources, and the only files
that were touched in between are the reports of this document and the reports
of the sessions.

The name of the APK holds the commit `97f1d263` ("Record the station, and
save a part of the stream"), because the build writes the commit of the head
of the branch into the name. That commit is the **last commit of the phase
that changes the program**: the four commits that stand on it (`73b60450`,
`9dd74942`, `07e57ef3`, `634409fb`) change only this document, the status of
the project and the evidence of the measurements —
`git diff --name-only 97f1d263..634409fb` lists **no file of `app/`**. The APK
of the table above is therefore the program of the head of the branch.

The archive was read to make sure that the two phases did not mix: the dex of
the APK holds `IcyFrameStripper`, `TimeshiftManager`, `TimeshiftSpool`,
`TimeshiftSnapshot`, `AudioContainerSniffer`, `RecordingStorage`,
`MpegFrameAligner`, `RecordingHead`, `RecordingState` and `RecordingMediaKind`,
and it holds **no** `PlaybackLoopDetector` — that class belongs to the branch
of the reliability phase (`feature/phase5-playback-reliability`), which is a
separate branch and is not merged into this one.

The 98 tests that this phase adds are in:

* `app/src/test/java/net/programmierecke/radiodroid2/recording/AudioContainerSnifferTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/AudioContainerTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/ClipHeadTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/MpegFrameAlignerTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/RecordingHeadTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/RecordingJournalTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/RecordingMediaKindTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/RecordingStateTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/TimeshiftHeadTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/recording/TimeshiftSpoolTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/utils/PreferenceValuesTest.java`
* `app/src/test/java/net/programmierecke/radiodroid2/players/exoplayer/IcyFrameStripperTest.java`

Two of the files of the tests that were already there were extended:
`IcyDataSourceTest.java` and `IcyDataSourceLengthByteTest.java`. The rule of
the metadata of an icy stream now lives in `IcyFrameStripper`, and the tests
of the old rule were moved over to it.

### 6.1 The check on the device

```powershell
python 'C:\Users\grego\Documents\Codex Projects\RadioDroid\scripts\phase4-check.py' `
    'C:\Users\grego\Documents\Codex Projects\RadioDroid\validation\phase4-recording\run7'

python 'C:\Users\grego\Documents\Codex Projects\RadioDroid\scripts\phase4-clip-check.py' `
    'C:\Users\grego\Documents\Codex Projects\RadioDroid\validation\phase4-recording\run9'
```

The full check walks through every step of the phase: the station, the
recording, the change of the station, a recording that the death of the app
cuts short, and a recording while the screen is off. **22 of its 23 checks
passed**; the one that failed was the saving of a part of the stream, and
§1.12 and §1.13 say why.

The check of the clip walks only through the saving of a part of the stream,
because that was the step that was still open. **Every one of its checks
passed**:

```
[ok] the station plays
[ok] the page shows how much the buffer holds
[ok] the action to save a part of the stream is there
[ok] the menu offers the whole buffer
[ok] the part of the stream was saved
[ok] the part of the stream could be pulled off the device
[ok] the part of the stream is a file of mpeg audio
[ok] the part of the stream holds whole frames of audio
[ok] the part of the stream holds more than thirty seconds
[ok] the part of the stream holds no metadata of the stream
```

The phone is shared with another phase of the work, and that phase installs
its own build on it. The check of the clip therefore looks at the build on
the phone before it measures anything, and waits until the phone is quiet.

### 6.2 The check of the transport stream

```powershell
# The server of the workspace serves the transport stream.
python 'C:\Users\grego\Documents\Codex Projects\RadioDroid\scripts\stream-server.py'

# The check of the phone records the station of the transport stream and
# reads the file that comes out.
python 'C:\Users\grego\Documents\Codex Projects\RadioDroid\scripts\phase4-ts-check.py' `
    'C:\Users\grego\Documents\Codex Projects\RadioDroid\validation\phase4-recording\ts14'

# The reader of a transport stream, on its own.
python 'C:\Users\grego\Documents\Codex Projects\RadioDroid\scripts\inspect-ts.py' `
    '<the file of the recording>'
```

The server of the workspace answers the path of a station of an Xtream server
as well, `/xtream/live/<user>/<secret>/<number>.ts`, with the same transport
stream, so that the numbers of such a station say something about a station
of a real Xtream server. It runs on the port **8100**, because the port 8099
was held by a server of another phase of the work when the route was made.

Every one of its checks passed:

```
[ok] the player plays the station
[ok] the recording runs
[ok] the recording is published
[ok] the recording was saved
[ok] the recording could be pulled off the device
[ok] the name of the recording carries the extension of the transport stream
[ok] the recording is a whole transport stream
```

### 6.3 The list of the favourites of the user

```powershell
python 'C:\Users\grego\Documents\Codex Projects\RadioDroid\scripts\remove-test-favourites.py' `
    "Phase 4 Icy" "Phase 4 Icy Run2" "Phase 4 TS"
```

The stations that the checks of this phase have added are taken out of the
list of the favourites with the button of the player, so that the app itself
writes the list and brings the copy of the database in step with it. The list
went from 43 stations to 40, and the flags of the three stations in the
database are 0.

The script that writes the setting of the buffer of the time shift takes a
copy of the file of the preferences before the write, counts the keys before
and after it, and puts the copy back when a key was lost:

```powershell
python 'C:\Users\grego\Documents\Codex Projects\RadioDroid\scripts\set-timeshift.py' 5
```

The result of the run: the file holds 10 keys before the write and 10 keys
after it, and the list of the favourites has the same hash before and after
it (1,146,718 bytes, 39,602 characters of the list).

### 6.4 The copy of the file of the preferences

```powershell
python 'C:\Users\grego\Documents\Codex Projects\RadioDroid\scripts\pull-prefs.py'
```

The result of the run: the file holds 1,147,139 bytes, begins with
`3C 3F 78 6D 6C 20 76 65`, is in UTF-8, has the hash
`c6accb3c…d5c0f`, and holds 10 keys — the list of the favourites with 40
stations, the copy of the directory of the radio browser with 1,000, the
history with 14, and the setting of the buffer of the time shift. The hash
is the hash of the file of that moment: the app writes the file again from
time to time, and the file of the 3rd of November, in the evening, is still
UTF-8 with the same ten keys (the copy of the evening holds 1,146,533 bytes
and the file of the phone 1,146,520 — the 13 bytes are the pty of the shell of
adb, §2.18 — and `e6614b32…acd14` is the hash of the copy).

The copy of the same file that is made by the redirection of the shell of
Windows:

```powershell
adb shell "run-as net.programmierecke.radiodroid2 cat /data/data/net.programmierecke.radiodroid2/shared_prefs/net.programmierecke.radiodroid2_preferences.xml" > $env:TEMP\rd-redirection-test.xml
```

The result of the run: 2,293,590 bytes, the first bytes
`FF FE 3C 00 3F 00 78 00` — the copy in UTF-16 of the file above, made by the
shell of the machine and not by the phone (§2.18).

### 6.5 The station of an xtream server

The server of the workspace serves the route of an xtream server with the
same transport stream:

```powershell
$env:STREAM_SERVER_PORT='8099'; Start-Process python scripts\stream-server.py
adb reverse tcp:8099 tcp:8099
```

The check of the phone plays the station "Xtream Radio 1", which is already
in the app, and records it. It adds no station and takes no station away:

```powershell
python scripts\phase4-xtream-check.py validation\phase4-recording\xt18
```

The result of the run: the player plays the station with **0 underruns** and
**1 buffering event**, and the recording is a **whole transport stream** of
**974,968 bytes** whose **2,125 frames of audio all fit together**.

The reader of a transport stream on its own:

```powershell
python scripts\inspect-ts.py validation\phase4-recording\xt18\Xtream_Radio_1_-_-_2026-11-03_02-2x.ts
```

The result of the run: the packets, the tables with a right CRC, the clock
that never goes backwards, and **the frames that fit together** — the check
that was missing before and that found the fault of the server (§4.7).

### 6.6 The head of the time shift after a reconnect

The check of §4.12. It needs the server of the checks on the port 8099 and the
tunnel of the phone to it:

```powershell
$env:STREAM_SERVER_PORT='8099'; Start-Process python scripts\stream-server.py
adb reverse tcp:8099 tcp:8099
python scripts\phase4-reconnect-check.py validation\phase4-recording\rc7
```

The check stops the server itself in the middle of the run, so that the
connection on the phone breaks, and it starts it again. The result of the run
is in `validation/phase4-recording-timeshift/reconnect/`.

### 6.7 The storm on a broken stream, with the time shift on and off

The check of §4.13. It needs the broken copy of the server on the port 8101 and
the tunnel of the phone to it:

```powershell
python validation\phase5-reliability\stream-server-broken-ts.py
adb install -r -d radiodroid-modern\app\build\outputs\apk\free\debug\RadioDroid-free-debug-DEV-0.86.912-morckx-97f1d263.apk
adb reverse tcp:8099 tcp:8101
python scripts\set-timeshift.py 0        # the app must not run
$env:RD_SESSIONS_DIR='…\validation\phase4-recording\storm-2026-11-03\sessions-timeshift-off'
python scripts\long-session.py --station "Xtream Radio 1" --minutes 4 --list search --match exact --tag timeshift-off
python scripts\set-timeshift.py 5        # the setting of the user goes back
adb reverse tcp:8099 tcp:8099
```

The scripts of the run are in `storm-2026-11-03/run-timeshift-test.ps1` and
`storm-2026-11-03/run-timeshift-off.ps1`, the reports of the two sessions in
`storm-2026-11-03/sessions-timeshift-on/` and
`storm-2026-11-03/sessions-timeshift-off/`, and the log of the connections of
the phone in `storm-2026-11-03/connections-and-threads.txt`.
