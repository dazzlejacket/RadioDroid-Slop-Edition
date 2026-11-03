package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * A rolling buffer of the audio of a live stream, kept on the disk.
 *
 * <p>The buffer holds the last minutes of a stream, so that a part of it can
 * be saved as a file. The bytes that go into it are the bytes of the stream
 * without the metadata of the stream, exactly the bytes that a recording
 * writes into its file. A saved part is therefore a real recording of the
 * station, and not a copy of something that was never played.</p>
 *
 * <p>The buffer is made of parts of fifteen seconds. Every part is a file of
 * its own, and a file is never written a second time. A part that falls out
 * of the window is thrown away. A part that is being read for a clip is held
 * until the clip is written, so that the clip cannot lose bytes in the
 * middle.</p>
 *
 * <p>The buffer of the rewind is a different thing: it is short, it stays in
 * the memory and it serves the button that jumps back. This buffer is long,
 * it stays on the disk and it serves the saving of a part of the stream.</p>
 *
 * <p>The class has no Android dependency, so the rules can be checked in a
 * unit test.</p>
 */
public final class TimeshiftSpool {

    /** How long one part of the buffer holds. */
    public static final long SEGMENT_MILLIS = 15_000L;

    /**
     * The most bytes that one part may hold.
     *
     * <p>A stream that sends more than this in fifteen seconds would fill the
     * disk, so the part is closed earlier. The window then holds a little
     * less time than it should, and the app says so.</p>
     */
    public static final long MAX_SEGMENT_BYTES = 4L * 1024L * 1024L;

    /** The name of the folder that holds the parts. */
    private static final String DIRECTORY_NAME = "timeshift";

    /**
     * The source of the time.
     *
     * <p>The own interface is used, because the functions of java.util are
     * not there on every device that the app runs on.</p>
     */
    public interface TimeSource {
        long currentTimeMillis();
    }

    /**
     * A part of the buffer.
     */
    static final class Segment {
        final long number;
        final File file;
        long absoluteStart;
        long byteCount;
        long startTimeMillis;
        long durationMillis;
        int pins;

        Segment(long number, @NonNull File file, long absoluteStart, long startTimeMillis) {
            this.number = number;
            this.file = file;
            this.absoluteStart = absoluteStart;
            this.startTimeMillis = startTimeMillis;
        }
    }

    private final File directory;
    private final long windowMillis;
    private final TimeSource timeSource;
    private final Object lock = new Object();

    private final ArrayDeque<Segment> segments = new ArrayDeque<>();
    private final List<File> filesToDelete = new ArrayList<>();

    private Segment current;
    private FileOutputStream currentStream;
    private long totalWritten;
    private long segmentCounter;

    /**
     * @param directory    the folder that holds the parts of the buffer.
     * @param windowMillis how long the buffer keeps the stream.
     * @param timeSource   the source of the time.
     */
    public TimeshiftSpool(@NonNull File directory, long windowMillis,
                          @NonNull TimeSource timeSource) {
        this.directory = directory;
        this.windowMillis = Math.max(SEGMENT_MILLIS, windowMillis);
        this.timeSource = timeSource;
    }

    /**
     * The buffer that the app uses.
     *
     * @param cacheDirectory the cache folder of the app.
     * @param windowMillis   how long the buffer keeps the stream.
     * @return the buffer.
     */
    @NonNull
    public static TimeshiftSpool create(@NonNull File cacheDirectory, long windowMillis) {
        return new TimeshiftSpool(new File(cacheDirectory, DIRECTORY_NAME), windowMillis,
                new TimeSource() {
                    @Override
                    public long currentTimeMillis() {
                        return System.currentTimeMillis();
                    }
                });
    }

    /**
     * How long the buffer keeps the stream.
     */
    public long getWindowMillis() {
        return windowMillis;
    }

    /**
     * Writes the bytes of the stream into the buffer.
     *
     * <p>The call comes from the thread that reads the stream, so it must be
     * quick. It writes into the file of the current part and nothing else.</p>
     *
     * @param data   the bytes of the stream.
     * @param offset the first byte.
     * @param length how many bytes.
     * @throws IOException when the bytes could not be written.
     */
    public void append(@NonNull byte[] data, int offset, int length) throws IOException {
        if (length <= 0) {
            return;
        }

        synchronized (lock) {
            int index = offset;
            int remaining = length;

            while (remaining > 0) {
                final long now = timeSource.currentTimeMillis();

                if (current == null) {
                    current = openPart(now);
                } else {
                    final boolean timeIsFull = (now - current.startTimeMillis) >= SEGMENT_MILLIS;
                    final boolean sizeIsFull = current.byteCount >= MAX_SEGMENT_BYTES;
                    if (timeIsFull || sizeIsFull) {
                        closeCurrentPart(now);
                        current = openPart(now);
                    }
                }

                final long room = MAX_SEGMENT_BYTES - current.byteCount;
                final int take = (int) Math.min(remaining, room);

                currentStream.write(data, index, take);
                current.byteCount += take;
                totalWritten += take;

                index += take;
                remaining -= take;
            }

            evictOldParts(timeSource.currentTimeMillis());
        }
    }

    /**
     * Throws the buffer away.
     *
     * <p>The buffer belongs to one station. When the station changes, the
     * buffer is emptied, so that a saved part cannot carry two stations.</p>
     */
    public void reset() {
        synchronized (lock) {
            closeCurrentPart(timeSource.currentTimeMillis());

            for (Segment segment : segments) {
                if (segment.pins > 0) {
                    // A clip is reading this part. The file is thrown away
                    // when the clip is done.
                    filesToDelete.add(segment.file);
                } else {
                    deleteQuietly(segment.file);
                }
            }

            segments.clear();
            current = null;
            totalWritten = 0L;
        }
    }

    /**
     * How much of the stream the buffer holds, in milliseconds.
     */
    public long getBufferedMillis() {
        synchronized (lock) {
            if (segments.isEmpty()) {
                return 0L;
            }
            final long now = timeSource.currentTimeMillis();
            final long oldest = segments.peekFirst().startTimeMillis;
            return Math.max(0L, now - oldest);
        }
    }

    /**
     * How many bytes the buffer holds.
     */
    public long getBufferedBytes() {
        synchronized (lock) {
            long bytes = 0L;
            for (Segment segment : segments) {
                bytes += segment.byteCount;
            }
            return bytes;
        }
    }

    /**
     * Whether the buffer holds nothing.
     */
    public boolean isEmpty() {
        synchronized (lock) {
            return totalWritten <= 0L;
        }
    }

    /**
     * Takes the part of the buffer that belongs to a clip out of it.
     *
     * <p>The parts that the clip needs are held, so that they are not thrown
     * away while the clip is written.</p>
     *
     * @param durationMillis how long the clip should be. The clip is never
     *                       longer than what the buffer really holds.
     * @return the part of the buffer.
     */
    @NonNull
    public TimeshiftSnapshot snapshot(long durationMillis) {
        synchronized (lock) {
            final long now = timeSource.currentTimeMillis();

            if (segments.isEmpty() || totalWritten <= 0L) {
                return TimeshiftSnapshot.empty(now);
            }

            final long targetTime = now - Math.max(0L, durationMillis);

            long startAbsolute = segments.peekFirst().absoluteStart;
            long startTime = now;
            boolean found = false;

            for (Segment segment : segments) {
                final long segmentEnd = (segment == current)
                        ? now
                        : segment.startTimeMillis + segment.durationMillis;

                if (targetTime >= segmentEnd) {
                    // The part lies completely before the place that the clip
                    // begins at.
                    continue;
                }

                final long span = Math.max(1L, segmentEnd - segment.startTimeMillis);
                long bytesBack = (long) ((segmentEnd - targetTime) * segment.byteCount / span);
                if (bytesBack > segment.byteCount) {
                    bytesBack = segment.byteCount;
                }
                if (bytesBack < 0L) {
                    bytesBack = 0L;
                }

                startAbsolute = segment.absoluteStart + segment.byteCount - bytesBack;
                startTime = Math.max(targetTime, segment.startTimeMillis);
                found = true;
                break;
            }

            if (!found) {
                // The clip asks for more than the buffer holds. The part
                // begins at the oldest byte that is still there.
                startAbsolute = segments.peekFirst().absoluteStart;
                startTime = segments.peekFirst().startTimeMillis;
            }

            final List<TimeshiftSnapshot.Slice> slices = new ArrayList<>();
            final List<Segment> pinned = new ArrayList<>();
            long bytes = 0L;

            for (Segment segment : segments) {
                final long segmentEnd = segment.absoluteStart + segment.byteCount;
                final long from = Math.max(segment.absoluteStart, startAbsolute);
                final long to = Math.min(segmentEnd, totalWritten);

                if (to <= from) {
                    continue;
                }

                slices.add(new TimeshiftSnapshot.Slice(segment.file, from - segment.absoluteStart,
                        to - from));
                pinned.add(segment);
                bytes += to - from;
            }

            for (Segment segment : pinned) {
                segment.pins++;
            }

            return new TimeshiftSnapshot(slices, pinned, bytes, startTime, now, 0L);
        }
    }

    /**
     * Gives the parts of the buffer back, after a clip was written.
     *
     * @param snapshot the part of the buffer.
     */
    public void release(@Nullable TimeshiftSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }

        synchronized (lock) {
            for (Segment segment : snapshot.getPinnedSegments()) {
                if (segment.pins > 0) {
                    segment.pins--;
                }
            }

            deletePendingFiles();
            evictOldParts(timeSource.currentTimeMillis());
        }
    }

    /**
     * Throws the whole buffer away and closes it.
     */
    public void close() {
        synchronized (lock) {
            closeCurrentPart(timeSource.currentTimeMillis());
            for (Segment segment : segments) {
                deleteQuietly(segment.file);
            }
            segments.clear();
            current = null;
            totalWritten = 0L;
            deletePendingFiles();
        }
    }

    /**
     * Opens a new part of the buffer.
     *
     * <p>Every part gets a file of its own, and a file is never written a
     * second time. A part that is read for a clip therefore cannot be
     * changed under the reader's feet.</p>
     */
    private Segment openPart(long now) throws IOException {
        if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("The folder of the time shift buffer could not be made: " + directory);
        }

        segmentCounter++;
        final File file = new File(directory, "part-" + segmentCounter + ".bin");

        final Segment segment = new Segment(segmentCounter, file, totalWritten, now);
        segments.addLast(segment);

        currentStream = new FileOutputStream(file);
        return segment;
    }

    /**
     * Closes the part that is being written.
     */
    private void closeCurrentPart(long now) {
        if (currentStream != null) {
            try {
                currentStream.flush();
                currentStream.close();
            } catch (IOException e) {
                // The part is thrown away anyway.
            }
            currentStream = null;
        }

        if (current != null) {
            current.durationMillis = Math.max(0L, now - current.startTimeMillis);
        }
    }

    /**
     * Throws away the parts that fell out of the window.
     */
    private void evictOldParts(long now) {
        while (segments.size() > 1) {
            final Segment oldest = segments.peekFirst();
            if (oldest == current) {
                break;
            }

            final long end = oldest.startTimeMillis + oldest.durationMillis;
            if (now - end <= windowMillis) {
                break;
            }

            if (oldest.pins > 0) {
                // A clip is reading this part. It is thrown away when the
                // clip is done.
                break;
            }

            segments.pollFirst();
            deleteQuietly(oldest.file);
        }
    }

    private void deletePendingFiles() {
        for (File file : filesToDelete) {
            deleteQuietly(file);
        }
        filesToDelete.clear();
    }

    private static void deleteQuietly(@NonNull File file) {
        if (file.exists()) {
            // The result is not read: the file is in the cache of the app,
            // and the system takes it away when it wants to.
            file.delete();
        }
    }
}
