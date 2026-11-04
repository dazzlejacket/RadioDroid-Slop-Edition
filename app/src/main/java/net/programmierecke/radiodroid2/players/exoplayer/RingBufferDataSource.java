package net.programmierecke.radiodroid2.players.exoplayer;

import android.net.Uri;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Time-shift ring buffer for live radio (rewind feature).
 *
 * <p>Wraps {@link IcyDataSource}. A single background reader thread continuously pulls the
 * live stream into a fixed-size ring buffer (retaining the most recent {@code capacityBytes},
 * i.e. exactly the raw bytes ExoPlayer would otherwise read, ICY metadata frames included).
 * ExoPlayer's own {@link #read} always serves from the ring at its current read position,
 * which may lag behind the live edge after a backward seek.
 *
 * <p>The key property: the live network read never stops, so rewinding and later catching
 * back up to live is seamless — there is no reconnect and no ICY-metadata re-alignment, which
 * a naive "reopen at position" approach would break because {@link IcyDataSource#open} ignores
 * {@link DataSpec#position} and always reconnects at the live edge.
 *
 * <p>Positions are absolute byte offsets from the start of the single live connection.
 * ExoPlayer only seeks within [oldestRetainedBytePos, liveBytePos], the window we expose.
 *
 * <p>The life of the reader is written down in the log: the ring buffer is
 * released, the connection of the stream is closed and the reader of the stream
 * is finished. The check on the phone of the phase of the playback reliability
 * could only be trusted because these three lines are there: they show that the
 * reader of the station that is left is gone before the next station is opened.
 * The lines carry no name, no address and no secret of the user.
 */
@UnstableApi
public class RingBufferDataSource implements DataSource {

    private static final String TAG = "RingBufferDataSource";

    private final IcyDataSource delegate;
    private final byte[] ring;
    private final int capacityBytes;

    private final Object lock = new Object();

    /** How many bytes the live stream has produced so far (the live edge). Guarded by lock. */
    private long liveBytePos = 0;

    /** Oldest byte position still retained in the ring. Guarded by lock. */
    private long oldestRetainedBytePos = 0;

    /** ExoPlayer's current read position within the exposed window. Guarded by lock. */
    private long readBytePos = 0;

    /**
     * When >= 0, the position the next open() should read from instead of the DataSpec's
     * position. Set by {@link #rewindBy} so a player restart resumes from the rewound point
     * even though the (unseekable) stream makes ExoPlayer re-open at position 0. Guarded by lock.
     */
    private long pendingReadPos = -1;

    // Latched "playback is rewound" flag: set on rewind, cleared on go-live. Not derived
    // from readBytePos because ExoPlayer's read cursor sprints ahead of playback. Guarded by lock.
    private boolean rewound = false;

    // Byte-rate measurement, for mapping a rewind duration to a byte offset. Guarded by lock.
    private long firstByteWallClockMs = 0;

    // --- ICY metadata frame alignment ---
    // The raw bytes we retain include ICY metadata frames every `metaint` audio bytes:
    //   [metaint audio bytes][1 length byte L][L*16 metadata bytes] repeating.
    // After a rewind we restart ExoPlayer's IcyExtractor via seekTo(0); it then expects the
    // replayed bytes to begin exactly at an audio-segment start (right after a metadata
    // frame). If we start mid-segment, its frame boundaries land in audio -> garbage/clicks.
    // So we parse the frame structure as bytes arrive and record each audio-segment-start
    // offset, then snap any rewind target back to the nearest such boundary.
    private int metaint = 0;               // 0 => unknown / no ICY metadata
    private long nextSegmentBoundaryPos = 0; // absolute pos of the next audio-segment start
    private int metaParseState = 0;        // 0=in audio, 1=expect length byte, 2=in metadata
    private int metaBytesRemaining = 0;    // audio or metadata bytes left in current phase
    // Sorted-by-construction list of recent audio-segment-start offsets (absolute positions).
    private final java.util.ArrayDeque<Long> segmentBoundaries = new java.util.ArrayDeque<>();

    private volatile boolean started = false;
    private volatile boolean closed = false;
    private volatile IOException readerError = null;
    private Thread readerThread;

    public RingBufferDataSource(IcyDataSource delegate, int capacityBytes) {
        this.delegate = delegate;
        this.capacityBytes = capacityBytes;
        this.ring = new byte[capacityBytes];
    }

    /**
     * Provide the ICY metadata interval (bytes of audio between metadata frames) so the ring
     * can track frame boundaries for rewind alignment. Called once metadata size is known.
     * 0 disables alignment (no ICY metadata in the stream).
     */
    public void setMetaint(int metaint) {
        synchronized (lock) {
            this.metaint = metaint;
            if (metaint > 0) {
                // The stream begins with an audio segment.
                metaParseState = 0;
                metaBytesRemaining = metaint;
                nextSegmentBoundaryPos = liveBytePos;
                segmentBoundaries.clear();
                segmentBoundaries.addLast(liveBytePos);
            }
        }
    }

    @Override
    public long open(DataSpec dataSpec) throws IOException {
        final long requestedPos = dataSpec.position;

        if (!started) {
            // First open: connect the live stream and start the background reader.
            long result = delegate.open(dataSpec);
            synchronized (lock) {
                liveBytePos = requestedPos;
                oldestRetainedBytePos = requestedPos;
                readBytePos = requestedPos;
            }
            startReaderThread();
            started = true;
            return result;
        }

        // Subsequent open. The stream is unseekable, so on a rewind ExoPlayer restarts and
        // re-opens at position 0; we override that with the pending rewind position when set.
        synchronized (lock) {
            long desired = (pendingReadPos >= 0) ? pendingReadPos : requestedPos;
            pendingReadPos = -1;
            long clamped = Math.max(oldestRetainedBytePos, Math.min(desired, liveBytePos));
            if (clamped != desired) {
                AppLog.w(TAG, "open(): desired " + desired + " clamped to " + clamped
                        + " (window " + oldestRetainedBytePos + ".." + liveBytePos + ")");
            }
            readBytePos = clamped;
        }
        return C.LENGTH_UNSET;
    }

    private void startReaderThread() {
        readerThread = new Thread(() -> {
            byte[] tmp = new byte[16 * 1024];
            try {
                while (!closed) {
                    int n;
                    try {
                        n = delegate.read(tmp, 0, tmp.length);
                    } catch (IOException e) {
                        if (!closed) {
                            recordReaderError(e);
                        }
                        break;
                    } catch (RuntimeException e) {
                        // A runtime exception of the data source would kill this
                        // thread without a word. The reader of the stream would
                        // then wait for bytes that never come.
                        if (!closed) {
                            recordReaderError(new IOException("The reader of the live stream failed.", e));
                        }
                        break;
                    }
                    if (LiveStreamEnd.isFailure(n)) {
                        // A live stream has no end. The end of the data means
                        // that the server, a proxy or the network closed the
                        // connection. That is a failure and not the normal end
                        // of a stream, so it is reported as one. Without it the
                        // player would wait for bytes that never come and the
                        // radio would stay silent for ever.
                        if (!closed) {
                            recordReaderError(LiveStreamEnd.failure());
                        }
                        break;
                    }
                    if (n > 0) {
                        synchronized (lock) {
                            appendToRing(tmp, 0, n);
                            lock.notifyAll();
                        }
                    }
                }
            } finally {
                AppLog.i(TAG, "The reader of the stream is finished.");
                // This thread owns the delegate connection; close it here (off the main
                // thread) so the SSL socket close's network I/O never runs on the caller's
                // thread (avoids NetworkOnMainThreadException from release()).
                try {
                    delegate.close();
                } catch (IOException e) {
                    AppLog.w(TAG, "Error closing delegate in reader thread", e);
                }
                synchronized (lock) {
                    lock.notifyAll();
                }
            }
        }, "RadioRingBufferReader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    /**
     * Remembers why the reader of the stream stopped and wakes up everybody
     * that waits for data.
     *
     * <p>The error is written while the lock is held, so that a reader that
     * waits for data sees it and does not wait for bytes that will never
     * arrive.</p>
     */
    private void recordReaderError(IOException error) {
        synchronized (lock) {
            if (readerError == null) {
                readerError = error;
            }
            lock.notifyAll();
        }
        AppLog.w(TAG, "The reader of the live stream stopped: " + error.getMessage());
    }

    @Override
    public int read(byte[] buffer, int offset, int readLength) throws IOException {
        if (readLength == 0) {
            return 0;
        }
        synchronized (lock) {
            while (true) {
                if (readerError != null) {
                    throw readerError;
                }
                long available = liveBytePos - readBytePos;
                if (available > 0) {
                    int toCopy = (int) Math.min(readLength, available);
                    // Guard against the reader having advanced oldestRetainedBytePos past us.
                    if (readBytePos < oldestRetainedBytePos) {
                        readBytePos = oldestRetainedBytePos;
                        available = liveBytePos - readBytePos;
                        toCopy = (int) Math.min(readLength, available);
                    }
                    int ringStart = (int) (readBytePos % capacityBytes);
                    int firstChunk = Math.min(toCopy, capacityBytes - ringStart);
                    System.arraycopy(ring, ringStart, buffer, offset, firstChunk);
                    if (firstChunk < toCopy) {
                        System.arraycopy(ring, 0, buffer, offset + firstChunk, toCopy - firstChunk);
                    }
                    readBytePos += toCopy;
                    return toCopy;
                }
                if (closed) {
                    return C.RESULT_END_OF_INPUT;
                }
                // Caught up to the live edge: wait for the reader to produce more.
                try {
                    lock.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted while waiting for live data", e);
                }
            }
        }
    }

    /**
     * Rewind the read cursor by {@code ms} of audio and return how many ms we actually moved
     * back (bounded by what is retained). The read position is applied on the player's next
     * open() via {@link #pendingReadPos}. Uses the measured byte-rate to map ms to bytes.
     */
    public long rewindBy(long ms) {
        synchronized (lock) {
            long bytesPerSecond = measuredBytesPerSecond();
            if (bytesPerSecond <= 0) {
                AppLog.w(TAG, "rewindBy: no byte-rate yet, cannot rewind");
                return 0;
            }
            long rewindBytes = bytesPerSecond * ms / 1000;
            long target = Math.max(oldestRetainedBytePos, readBytePos - rewindBytes);

            // Snap the target to an ICY audio-segment boundary so ExoPlayer's IcyExtractor
            // stays aligned after the restart (otherwise metadata frames land in audio ->
            // clicks/garbage). If no boundary info (non-ICY stream), use the raw target.
            if (metaint > 0) {
                long snapped = snapToSegmentBoundary(target);
                if (snapped >= 0) {
                    target = snapped;
                } else {
                    AppLog.w(TAG, "rewindBy: no segment boundary <= target, using oldest retained");
                    target = segmentBoundaries.isEmpty() ? oldestRetainedBytePos
                            : segmentBoundaries.peekFirst();
                }
            }

            long movedBytes = readBytePos - target;
            pendingReadPos = target;
            rewound = true;
            long movedMs = movedBytes * 1000 / bytesPerSecond;
            AppLog.d(TAG, "rewindBy: requested " + ms + "ms, moved " + movedMs + "ms");
            return movedMs;
        }
    }

    /**
     * Jump the read cursor forward to the live edge (undo a rewind). Snaps to the newest
     * audio-segment boundary at/before live so ExoPlayer's IcyExtractor stays aligned.
     * Returns how many ms forward we moved (0 if already at live).
     */
    public long seekToLive() {
        synchronized (lock) {
            if (!rewound) {
                return 0;
            }
            long bytesPerSecond = measuredBytesPerSecond();
            long target = liveBytePos;
            if (metaint > 0) {
                long snapped = snapToSegmentBoundary(target);
                if (snapped >= 0) {
                    target = snapped;
                }
            }
            // NOTE: readBytePos has already raced ahead toward live (ExoPlayer reads ahead to
            // fill its decode buffer), so target - readBytePos is ~0 and cannot be used to
            // decide "did we move". What matters for the *listener* is that ExoPlayer's queued
            // buffered audio (~the rewind amount) gets discarded and playback resumes at the
            // live edge. We unconditionally reposition to live; ExoPlayer's seekTo(0) restart
            // (in ExoPlayerWrapper) flushes the buffer and re-reads from here.
            rewound = false;
            pendingReadPos = target;
            AppLog.d(TAG, "seekToLive: repositioning to live edge " + target);
            // Report the buffered-ahead amount we're discarding, for the caller's log.
            long discardMs = (bytesPerSecond > 0)
                    ? (liveBytePos - target) * 1000 / bytesPerSecond : 1;
            return Math.max(1, discardMs);
        }
    }

    /**
     * Whether playback is currently rewound (behind live). This is a latched flag set by
     * rewindBy() and cleared by seekToLive(), NOT derived from readBytePos: ExoPlayer reads
     * ahead greedily to fill its decode buffer, so the read cursor races back to the live
     * edge within ~1s even though the audio being *played* is still well behind live.
     */
    public boolean isBehindLive() {
        synchronized (lock) {
            return rewound;
        }
    }

    /** Estimated average bytes/second since the stream started. Caller holds lock. */
    private long measuredBytesPerSecond() {
        if (firstByteWallClockMs == 0) {
            return 0;
        }
        long elapsedMs = System.currentTimeMillis() - firstByteWallClockMs;
        if (elapsedMs < 1000) {
            return 0; // not enough data yet for a stable estimate
        }
        // liveBytePos counts total bytes received (initial position is 0 for a live stream).
        return liveBytePos * 1000 / elapsedMs;
    }

    /**
     * Walk newly-arrived raw bytes through the ICY metaint state machine, recording the
     * absolute position of each audio-segment start (a valid rewind restart point).
     * Caller holds lock. {@code startPos} is the absolute position of buffer[offset].
     */
    private void trackFrameBoundaries(byte[] buffer, int offset, int length, long startPos) {
        if (metaint <= 0) {
            return;
        }
        for (int i = 0; i < length; i++) {
            long pos = startPos + i;
            switch (metaParseState) {
                case 0: // audio phase
                    if (--metaBytesRemaining == 0) {
                        metaParseState = 1; // next byte is the metadata length
                    }
                    break;
                case 1: // length byte
                    int lenByte = buffer[offset + i] & 0xFF;
                    if (lenByte == 0) {
                        // Empty metadata frame: next audio segment starts at pos+1.
                        recordSegmentStart(pos + 1);
                        metaParseState = 0;
                        metaBytesRemaining = metaint;
                    } else {
                        metaParseState = 2;
                        metaBytesRemaining = lenByte * 16;
                    }
                    break;
                case 2: // metadata bytes
                    if (--metaBytesRemaining == 0) {
                        // Metadata frame ended; the next byte starts an audio segment.
                        recordSegmentStart(pos + 1);
                        metaParseState = 0;
                        metaBytesRemaining = metaint;
                    }
                    break;
            }
        }
    }

    private void recordSegmentStart(long pos) {
        segmentBoundaries.addLast(pos);
        // Drop boundaries that have fallen out of the retained window.
        while (!segmentBoundaries.isEmpty() && segmentBoundaries.peekFirst() < oldestRetainedBytePos) {
            segmentBoundaries.pollFirst();
        }
    }

    /** Largest recorded segment-start boundary <= desired, or -1 if none. Caller holds lock. */
    private long snapToSegmentBoundary(long desired) {
        long best = -1;
        for (long b : segmentBoundaries) {
            if (b <= desired && b > best) {
                best = b;
            }
        }
        return best;
    }

    /** Append live bytes to the ring, advancing the live edge. Caller holds lock. */
    private void appendToRing(byte[] buffer, int offset, int length) {
        if (firstByteWallClockMs == 0) {
            firstByteWallClockMs = System.currentTimeMillis();
        }
        trackFrameBoundaries(buffer, offset, length, liveBytePos);
        if (length >= capacityBytes) {
            System.arraycopy(buffer, offset + length - capacityBytes, ring, 0, capacityBytes);
            liveBytePos += length;
            oldestRetainedBytePos = liveBytePos - capacityBytes;
            return;
        }
        int ringStart = (int) (liveBytePos % capacityBytes);
        int firstChunk = Math.min(length, capacityBytes - ringStart);
        System.arraycopy(buffer, offset, ring, ringStart, firstChunk);
        if (firstChunk < length) {
            System.arraycopy(buffer, offset + firstChunk, ring, 0, length - firstChunk);
        }
        liveBytePos += length;
        if (liveBytePos - oldestRetainedBytePos > capacityBytes) {
            oldestRetainedBytePos = liveBytePos - capacityBytes;
        }
    }

    /** How many ms behind live the read cursor currently is, given an estimated byte rate. */
    public long behindLiveBytes() {
        synchronized (lock) {
            return liveBytePos - readBytePos;
        }
    }

    /** How many bytes are currently retained and available to rewind into. */
    public long getRetainedBytes() {
        synchronized (lock) {
            return liveBytePos - oldestRetainedBytePos;
        }
    }

    /**
     * Receives the bytes that the ring buffer kept.
     */
    public interface RetainedBytesConsumer {
        /**
         * The bytes were copied out of the ring.
         *
         * @param data   the bytes, in the order they were received.
         * @param length the number of bytes in {@code data}.
         */
        void onRetainedBytes(byte[] data, int length);
    }

    /**
     * Copies the bytes of the last seconds out of the ring.
     *
     * <p>This is used to write the seconds before the start of a recording
     * into the file, so that a recording does not miss the beginning of the
     * song.</p>
     *
     * @param millis  how many seconds back the bytes are taken from.
     * @param consumer the consumer of the bytes.
     * @return the number of bytes that were copied.
     */
    public int copyRecentBytes(long millis, @NonNull RetainedBytesConsumer consumer) {
        int maxBytes;

        synchronized (lock) {
            long bytesPerSecond = measuredBytesPerSecond();
            if (bytesPerSecond <= 0) {
                // The rate of the stream is not known yet, so there is no way
                // to tell how many bytes the time means.
                return 0;
            }
            maxBytes = (int) Math.min((bytesPerSecond * millis) / 1000L,
                    liveBytePos - oldestRetainedBytePos);
        }

        return copyRetainedBytes(maxBytes, consumer);
    }

    /**
     * Copies the audio of the last milliseconds out of the ring.
     *
     * <p>The ring keeps the raw bytes of the stream, and the raw bytes carry
     * the metadata of the stream between the audio. The metadata is not
     * audio, so it is taken out here. What the consumer gets is therefore
     * audio that a player can read, and not the bytes of the stream.</p>
     *
     * <p>The copy begins at the beginning of an audio segment, so that the
     * metadata of the stream can be found while the bytes are read.</p>
     *
     * @param millis   how many milliseconds back the bytes are taken from.
     * @param consumer the consumer of the bytes.
     * @return the number of audio bytes that were copied.
     */
    public int copyRecentAudioBytes(long millis, @NonNull RetainedBytesConsumer consumer) {
        byte[] copy;
        int length;
        final int metaint;

        synchronized (lock) {
            final long bytesPerSecond = measuredBytesPerSecond();
            if (bytesPerSecond <= 0) {
                // The rate of the stream is not known yet, so there is no way
                // to tell how many bytes the time means.
                return 0;
            }

            final long retained = liveBytePos - oldestRetainedBytePos;
            if (retained <= 0) {
                return 0;
            }

            long toCopy = Math.min((bytesPerSecond * millis) / 1000L, retained);
            long start = liveBytePos - toCopy;

            metaint = this.metaint;

            if (metaint > 0) {
                // The copy has to begin at the beginning of an audio segment,
                // so that the metadata of the stream can be found while the
                // bytes are read.
                final long snapped = snapToSegmentBoundary(start);
                if (snapped >= 0) {
                    start = snapped;
                } else {
                    start = segmentBoundaries.isEmpty()
                            ? oldestRetainedBytePos
                            : segmentBoundaries.peekFirst();
                }
            }

            length = (int) Math.min(liveBytePos - start, Integer.MAX_VALUE);
            if (length <= 0) {
                return 0;
            }

            copy = new byte[length];
            RingBufferWindow.copy(ring, start, length, copy, 0);
        }

        if (metaint <= 0) {
            // The stream carries no metadata, so every byte is audio.
            consumer.onRetainedBytes(copy, length);
            return length;
        }

        final ByteArrayOutputStream audio = new ByteArrayOutputStream(Math.max(1024, length));
        try {
            new IcyFrameStripper(metaint).strip(copy, 0, length, audio);
        } catch (IOException e) {
            AppLog.w(TAG, "The metadata of the stream could not be taken out of the "
                    + "bytes before the recording: " + e.getMessage());
            return 0;
        }

        final byte[] audioBytes = audio.toByteArray();
        consumer.onRetainedBytes(audioBytes, audioBytes.length);
        return audioBytes.length;
    }

    /**
     * Copies the bytes that were received recently out of the ring.
     *
     * <p>This is used to write the seconds before the recording was started
     * into the file, so that a recording does not miss the beginning of the
     * song.</p>
     *
     * <p>The consumer is called outside of the lock, because it writes to a
     * file and that can take a while.</p>
     *
     * @param maxBytes the maximum number of bytes to copy. 0 means
     *                 everything that is retained.
     * @param consumer the consumer of the bytes.
     * @return the number of bytes that were copied.
     */
    public int copyRetainedBytes(int maxBytes, @NonNull RetainedBytesConsumer consumer) {
        byte[] copy;
        int length;

        synchronized (lock) {
            long retained = liveBytePos - oldestRetainedBytePos;
            if (retained <= 0) {
                return 0;
            }

            long toCopy = (maxBytes > 0) ? Math.min(retained, maxBytes) : retained;
            long start = liveBytePos - toCopy;

            length = (int) toCopy;
            copy = new byte[length];

            RingBufferWindow.copy(ring, start, length, copy, 0);
        }

        consumer.onRetainedBytes(copy, length);
        return length;
    }

    /**
     * How many ms of audio behind the current read cursor are available to rewind into,
     * estimated via the measured byte-rate. 0 if not enough data yet.
     */
    public long getRewindableMs() {
        synchronized (lock) {
            long bytesPerSecond = measuredBytesPerSecond();
            if (bytesPerSecond <= 0) {
                return 0;
            }
            long rewindableBytes = readBytePos - oldestRetainedBytePos;
            return rewindableBytes * 1000 / bytesPerSecond;
        }
    }

    @Nullable
    @Override
    public Uri getUri() {
        return delegate.getUri();
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return delegate.getResponseHeaders();
    }

    @Override
    public void addTransferListener(TransferListener transferListener) {
        delegate.addTransferListener(transferListener);
    }

    @Override
    public void close() throws IOException {
        // IMPORTANT: media3 calls close() between seeks on the same DataSource instance
        // (ProgressiveMediaPeriod cancels the current load and starts a new one). We must
        // NOT stop the background reader or the live connection here, otherwise a rewind
        // would kill live playback. The next open() simply repositions the read cursor.
        // Full teardown happens in release(), called by the player when playback ends.
    }

    /**
     * Fully tear down: stop the background reader and close the live connection. Called by
     * {@link ExoPlayerWrapper} when it stops/pauses/releases the player, since a plain
     * DataSource has no separate release hook and close() is reused for seeks.
     *
     * <p>The delegate is closed by the reader thread as it exits (never on the caller's
     * thread), because delegate.close() closes the SSL socket and does network I/O — doing
     * that on the main thread (release() is called from the player/main thread) would throw
     * NetworkOnMainThreadException.
     */
    public void release() {
        if (closed) {
            return;
        }
        closed = true;
        AppLog.i(TAG, "The ring buffer of the stream is released.");
        synchronized (lock) {
            lock.notifyAll();
        }
        if (readerThread != null) {
            readerThread.interrupt();
        }
        // The reader thread is blocked in the read of the socket, and an
        // interrupt does not end a read of a socket. The connection is
        // therefore closed here, so that the read ends at once and the thread
        // and the connection do not stay alive until the timeout of the read
        // is over.
        //
        // The close of the socket does work in the network, so it is not done
        // on the thread that called the release: that thread is the thread of
        // the player, which is the main thread.
        closeConnectionAsync();
    }

    /**
     * Closes the connection of the stream without waiting for it.
     *
     * <p>The close is done in a thread of its own, because the close of a
     * socket does work in the network and the release is called from the
     * main thread of the player.</p>
     */
    private void closeConnectionAsync() {
        Thread closer = new Thread(() -> {
            try {
                delegate.closeConnection();
                AppLog.i(TAG, "The connection of the stream is closed.");
            } catch (Exception e) {
                AppLog.w(TAG, "Error closing the connection of the ring buffer", e);
            }
        }, "RadioRingBufferCloser");
        closer.setDaemon(true);
        closer.start();
    }
}
