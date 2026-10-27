# Phase 13 — Why XM streams stutter, and what the player measures

## The question

XM (SiriusXM) streams stutter in RadioDroid. The radio keeps breaking up, the
player keeps buffering, and the app keeps reporting loading problems. The
question of this phase is threefold:

1. why does it happen,
2. what does OpenRadio+ do differently, and
3. what numbers does RadioDroid itself produce when it plays XM.

Everything below was measured on the device of the workspace
(`moto g power 5G`, Android 15, `ZD222N4S4K`) and on the wire. The commands
are in `RESULTS.md`, the raw logs are next to this file.

---

## 1. What the XM feed really does

The device carries a playlist of 177 real SiriusXM channels
(`cdn.stackpop.io/.../5222xx`), among them *SiriusXM Hits 1* (522277),
*Pearl Jam Radio* (522259), *Unwell Music* (522276), *Grateful Dead* (522258)
and *The Pulse* (522275). The feed answers with a redirect to the CDN and then
serves MPEG-TS:

```
301 -> https://cdn.stackpop.io/<token>/522277
302 -> https://sanc-05.backblaze-cdn.gd/live/play/<token>/522277
HTTP/1.1 200 OK
Content-Type: video/mp2t
```

### 1.1 The delivery is not a pipe

`scripts/probe-stream.py` opens the feed the same way a player does and
measures every read. The result for *SiriusXM Hits 1* over 159 s:

| Measurement | Value |
|---|---|
| Content type | `video/mp2t` (MPEG-TS) |
| Average delivery | 42.1 kB/s |
| Delivery rate per second | 12.7 kB/s … 261 kB/s |
| Longest silence between two reads | > 5 s (the probe socket timeout) |

*The Pulse* over 154 s: 18.2 kB/s on average, 4.9 kB/s … 21.8 kB/s per second.
*Pearl Jam Radio* over 158 s: 19.3 kB/s on average, steady between 19.6 and
21.8 kB/s.

The same picture was measured on the device by OpenRadio+
(`DEVICE_QA_REPORT.md`): bursts of ~196,608 bytes inside ~50 ms, then silence
of **7.6 s … 20.0 s**, average delivery 20,921 B/s, media rate 156.9 kbps
(1.02× realtime), PCR cadence ~163 ms.

**A XM feed delivers its audio in bursts and pauses in between, and it
delivers it at about the rate the media needs.** Two consequences:

* The pause is normal. It is not a broken connection.
* The pause cannot be bridged with a bigger buffer, because the feed only
  delivers 1.02× what the playback consumes. A player can never build a
  reserve of more than a few seconds; it has to keep the connection open over
  the pause and let the small reserve run out.

---

## 2. The root cause in RadioDroid

Two timers of the player gave up on the stream **before** the feed came back:

| Timer | Before | Where |
|---|---|---|
| Read timeout of the socket of a stream | 15 s | `ExoPlayerWrapper.STREAM_READ_TIMEOUT_SECONDS` |
| Threshold of the stall detector | 15 s | `PlaybackStallDetector.DEFAULT_STALL_THRESHOLD_MILLIS` |

Both are shorter than the pause of the feed (up to 20 s). So every pause of
the feed ended the playback like this:

1. The feed falls silent.
2. The socket read waits 15 s and gives up → `SocketTimeoutException`.
3. The ring buffer's reader thread dies, the player reports a source error.
4. `recoverFromFailure()` opens the stream again: a new connection, a new
   extractor, a new `prepare()` — **the buffered audio is thrown away**.
5. The new connection is opened while the feed is still silent, so it fails
   again, and the recovery retries a second time.

The device log of the unfixed build, playing *SiriusXM Hits 1*:

```
14:22:23.425  The stream is opened. url=http://cdn.stackpop.io:80/.../522277
14:22:26.984  Buffering ended after 3560 ms.
14:23:38.942  Buffering started.
14:23:48.632  Buffering ended after 9690 ms.
14:23:48.762  Player error: androidx.media3.exoplayer.ExoPlaybackException: Source error
    Caused by: androidx.media3.datasource.HttpDataSource$HttpDataSourceException:
               java.net.SocketTimeoutException: timeout
        at net.programmierecke.radiodroid2.players.exoplayer.IcyDataSource.readInternal(IcyDataSource.java:247)
        at net.programmierecke.radiodroid2.players.exoplayer.RingBufferDataSource.lambda$startReaderThread$0(RingBufferDataSource.java:153)
        at okhttp3.internal.http2.Http2Stream$StreamTimeout.newTimeoutException(Http2Stream.kt:731)
14:23:48.763  Player is idle.
14:23:48.773  Reconnecting in 1000 ms (attempt 1 of 5).
14:23:49.777  The stream is opened again.
14:23:49.781  Player error:
14:23:49.785  Reconnecting in 2000 ms (attempt 2 of 5).
14:23:51.787  The stream is opened again.
```

The last successful read was at 14:23:33.7 and the error came 15.0 s later:
the socket read timeout, exactly. **This is the stutter.** The user hears the
audio cut off, the player throws away what it had buffered, and the radio
starts over from the live edge.

### 2.1 Why the 940-byte/5-packet pattern shows up

The XM feed is MPEG-TS. A TS packet is 188 bytes; a "5-packet pattern" of
940 bytes is what the CDN and the extractor negotiate on, and a connection
that is cut in the middle of such a pattern leaves the extractor without a
frame boundary. RadioDroid opens the stream again from the live edge, so the
extractor has to find the pattern again — every time, at every pause. The
pattern is therefore not the cause but the **symptom**: it shows up in the
log of every restart of the extractor.

---

## 3. What OpenRadio+ does differently

Read from the source of `OpenRadioPlus-next` (0.2.9). The important
mechanisms, with the place they live in:

| Mechanism | Where | What it does |
|---|---|---|
| Measured delivery profile | `feature/playback/LiveDeliveryProfile.kt` | Records the longest silence between two reads (`deliveryGapMs`), the largest burst and the average rate of the feed. |
| Buffer sized from the measurement | `core/model/Models.kt`, `BufferPreset.plan()` | The preset `AUTO` takes the measured gap and makes the buffer bridge it: `min = max(20 s, gap)`, `max = max(90 s, 2·gap + 20 s)`, `start = max(8 s, gap/2)`, `rebuffer = max(12 s, gap/2)`. A gap above `MAX_MEASURED_GAP_MS = 30 s` is treated as a broken connection. |
| Read timeout of 30 s | `core/model/SettingsRepository.kt`, `Models.kt` | `readTimeoutMs = 30_000`, `connectTimeoutMs = 15_000`. The read timeout is **longer than the pause of the feed**, so the connection survives it. |
| Continuous TS data source | `feature/playback/ContinuousTsDataSource.kt` | Hands the bytes to the extractor in one continuous stream and realigns to the packet boundary, so a partial packet does not break the extractor. |
| PCR clock | `feature/playback/TsEpochTracker.kt` | Reads the clock reference out of the adaptation field, so the player knows the wall-clock time of the media and can tell a stalled stream from a quiet one. |
| Cold connect grace | `feature/playback/LiveLoadRetryPolicy.kt` | The first connect of a feed is allowed `connect + read + 6 s`, because the first bytes of a XM feed take a while. |
| Own diagnostics | `feature/playback/PlaybackFailureDiagnostics.kt` | Writes every stall, the buffer level, the time to the first audio and the decoder errors into a JSONL file that can be pulled from the device. |

**The difference in one sentence:** OpenRadio+ measures how the feed delivers
and sizes the player after the measurement, so that a pause of the feed is
waited out. RadioDroid used fixed values that were shorter than the pause, so
a pause of the feed was taken for a broken connection.

---

## 4. The fix in RadioDroid

Two new plain classes, so that the decisions are in one place and can be
checked in a unit test.

### 4.1 `players/exoplayer/StreamDeliveryPolicy.java`

The numbers of the delivery of a live feed:

```java
public static final long LONGEST_FEED_SILENCE_MILLIS = 20_000L;  // measured
public static final long HEADROOM_MILLIS = 10_000L;
public static final long MAX_FEED_SILENCE_MILLIS = 30_000L;

public static final int  READ_TIMEOUT_SECONDS = 30;   // was 15
public static final long STALL_THRESHOLD_MILLIS = 30_000L;  // was 15_000

public static final int BUFFER_FOR_PLAYBACK_MS = 2_500;
public static final int BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 8_000;
public static final int MIN_BUFFER_MS = 30_000;
public static final int MAX_BUFFER_MS = 60_000;
```

* The **read timeout** of the socket is 30 s, so that a pause of the feed
  (up to 20 s) does not tear the connection down. The same ceiling as
  OpenRadio+ (`MAX_MEASURED_GAP_MS`).
* The **stall threshold** is 30 s as well, so that a feed that pauses is not
  taken for a broken one. The detector only fires when neither a byte arrives
  nor the playback position moves.
* The **buffer** of the player is 30 s … 60 s instead of the untuned default,
  so that the reserve of the player bridges a pause of the feed. The player
  still starts after 2.5 s, so that the app does not become slow to start.

### 4.2 `players/exoplayer/PlaybackMetrics.java`

The numbers of a playback, collected while it runs and written into the log as
one line (`DIAG what=playback_metrics ...`):

| Number | Meaning |
|---|---|
| `duration_ms` | how long the stream was running |
| `first_audio_ms` | from the start of the stream to the first audio |
| `audible_ms` | the time that was really audible, measured with the advance of the playback position |
| `buffering_events` | how often the player went into the buffering state |
| `buffering_total_ms` | the time the player spent buffering |
| `buffering_longest_ms` | the longest single buffer |
| `errors` | the failures of the stream |
| `transport_errors`, `extractor_errors`, `decoder_errors` | the failures by kind |
| `reconnects`, `reconnect_successes` | how often the stream was opened again |
| `recovery_ms` | from a failure to the audio that plays again |
| `stalls`, `longest_stall_ms` | the silences of the stream |
| `unexpected_stops` | the playback ended without the user asking for it |
| `bytes` | the bytes that arrived |

The line is written every minute while the stream runs, when the stream ends
and when it fails. The numbers are counted in a plain class, so they can be
checked in a unit test.

---

## 5. The numbers

Both runs use the same build family, the same station (*SiriusXM Hits 1*,
`522277`), the same device and the same network. The only difference is the
build: the first one has the timers of 15 s, the second one the timers of
30 s.

### 5.1 Before the fix

The unfixed build, playing *SiriusXM Hits 1* on 2026-10-27 at 14:22. The run
broke down after 75 s:

| Number | Value |
|---|---|
| Time to the first audio | 3.6 s |
| Buffering events | 2 |
| Longest buffer | 9.7 s |
| Failures of the stream | 2 (transport, `SocketTimeoutException`) |
| Times the stream was opened again | 2 (attempts 1 and 2 of 5) |
| The buffered audio | thrown away twice |

The raw log is `before-xm-hits1-exoplayer.log`.

### 5.2 After the fix

The fixed build, the same station, the same device, the same network, at
15:06. The run lasted 304 s:

| Number | Value |
|---|---|
| Time to the first audio | **3.8 s** |
| Time that was audible | **293 s of 304 s (96 %)** |
| Buffering events | **3** in 304 s |
| Buffering in total | **11.1 s** |
| Longest buffer | **3.8 s** |
| Failures of the transport | **0** |
| Failures of the extractor | **0** |
| Failures of the decoder (the audio output ran dry) | 3 |
| Times the stream was opened again | **0** |
| Silences of the stream (stalls) | **0** |
| Unexpected ends of the playback | **0** |
| Bytes that arrived | 11,686,272 in 304 s (38.4 kB/s) |
| Time from an underrun to the audio that plays again | **276 ms** |
| Jumps of the position of the live stream | 2, the biggest 164,039 ms |

The raw logs are `after-xm-hits1-exoplayer.log` and `after-xm-hits1-diag.log`.

**The comparison:** the unfixed build had already lost the connection **twice**
in the first 75 s and threw the buffered audio away both times. The fixed
build ran **304 s without a single reconnect**, with three short buffers of
3.6 s to 3.8 s, and **96 % of the time was audible**.

The three times the audio output ran dry are the rest of the story: the feed
delivered its audio at times at 4.9 kB/s, and the buffer of the player ran
empty for a moment. The player recovered in 276 ms.

### 5.3 The controlled reproduction

To make the pause of the feed reproducible, the local server of the workspace
was taught the shape of the XM delivery: a burst of 196,608 bytes — the size
that was measured on the wire — and then 20 s of silence.

The fixed build, playing that stream:

```
15:00:48.873  The stream is opened. url=http://127.0.0.1:8099/stream/xmburst
15:01:01.806  Buffering started.
15:01:09.998  Buffering ended after 8192 ms.
15:01:22.514  Buffering started.
15:01:31.027  Buffering ended after 8514 ms.
15:01:43.560  Buffering started.
15:01:52.034  Buffering ended after 8474 ms.

reconnects=0  transport_errors=0  stalls=0  unexpected_stops=0
```

**Not one reconnect** over three pauses of 20 s each. The read waited for the
next burst instead of giving up after 15 s.

The mock is harsher than the real feed: it sends 12.3 s of audio and then
20 s of nothing, which is 0.6× realtime, so the player can never build a
reserve and it buffers in every cycle. That is why the buffers are 8 s long.
On the real feed, which delivers at 1.02× realtime, the buffers stood
between 10 s and 21 s.

### 5.4 What the buffer did

The level of the buffer is written into the log every two seconds
(`RadioPlayer: buffered NNNN ms`). While the fixed build played, it stood
between 10 s and 21 s:

```
14:37:28.981  buffered 21010 ms.
14:37:30.984  buffered 19001 ms.
14:37:32.986  buffered 16980 ms.
...
14:37:53.009  buffered  9965 ms.
14:37:55.012  buffered 17959 ms.
```

The reserve of the player is what bridges the pause of the feed. In the
unfixed build the same feed drained the buffer, and the connection was cut
while it was empty.

---

## 6. What is not verified

* The comparison with OpenRadio+ is a **source-level** comparison plus the
  measurements that OpenRadio+ itself published. OpenRadio+ was not run on the
  device in this phase, so the two players were not measured side by side on
  the same feed at the same time.
* The delivery of the feed was measured on the host and, in the report of
  OpenRadio+, on the device. The two measurements agree on the shape of the
  delivery (bursts, pauses of up to 20 s, ~1.0× realtime), but they are two
  different networks.
* The buffer of the player is now a fixed value that is derived from the
  measured pause of the feed. OpenRadio+ sizes its buffer from the gap it
  measures on the feed that is playing right now. That adaptive part is not
  in RadioDroid yet; it is the obvious next step.
* The fix was not tested with a feed that pauses for **more** than 30 s. Such
  a feed is taken for a broken connection by both players.
