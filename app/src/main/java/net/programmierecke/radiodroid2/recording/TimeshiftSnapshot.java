package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A part of the buffer of a live stream that was taken out of it.
 *
 * <p>The snapshot knows which bytes of which files belong to the part, and
 * can write them into a target without the lock of the buffer. That is what
 * keeps a running playback from stuttering while a clip is written: the
 * buffer is not held while the files are read.</p>
 *
 * <p>The class has no Android dependency, so the rules can be checked in a
 * unit test.</p>
 */
public final class TimeshiftSnapshot {

    /**
     * A part of a file that belongs to the snapshot.
     */
    public static final class Slice {
        /** The file the bytes are in. */
        public final File file;
        /** The place of the first byte inside the file. */
        public final long fileOffset;
        /** How many bytes belong to the snapshot. */
        public final long length;

        Slice(@NonNull File file, long fileOffset, long length) {
            this.file = file;
            this.fileOffset = fileOffset;
            this.length = length;
        }
    }

    private final List<Slice> slices;
    private final List<TimeshiftSpool.Segment> pinnedSegments;
    private final long totalBytes;
    private final long startTimeMillis;
    private final long endTimeMillis;
    private final long missingBytes;

    TimeshiftSnapshot(@NonNull List<Slice> slices,
                      @NonNull List<TimeshiftSpool.Segment> pinnedSegments,
                      long totalBytes, long startTimeMillis, long endTimeMillis,
                      long missingBytes) {
        this.slices = Collections.unmodifiableList(new ArrayList<>(slices));
        this.pinnedSegments = new ArrayList<>(pinnedSegments);
        this.totalBytes = totalBytes;
        this.startTimeMillis = startTimeMillis;
        this.endTimeMillis = endTimeMillis;
        this.missingBytes = missingBytes;
    }

    /**
     * An empty snapshot, for a buffer that holds nothing.
     */
    static TimeshiftSnapshot empty(long nowMillis) {
        return new TimeshiftSnapshot(Collections.<Slice>emptyList(),
                Collections.<TimeshiftSpool.Segment>emptyList(),
                0L, nowMillis, nowMillis, 0L);
    }

    /**
     * How many bytes the snapshot holds.
     */
    public long getTotalBytes() {
        return totalBytes;
    }

    /**
     * How many bytes could not be read, because the file behind them was
     * gone when the snapshot was written.
     */
    public long getMissingBytes() {
        return missingBytes;
    }

    /**
     * The time of the first byte of the snapshot.
     */
    public long getStartTimeMillis() {
        return startTimeMillis;
    }

    /**
     * The time of the last byte of the snapshot.
     */
    public long getEndTimeMillis() {
        return endTimeMillis;
    }

    /**
     * How long the snapshot is, in milliseconds.
     */
    public long getDurationMillis() {
        return Math.max(0L, endTimeMillis - startTimeMillis);
    }

    /**
     * Whether the snapshot holds nothing.
     */
    public boolean isEmpty() {
        return totalBytes <= 0L;
    }

    /**
     * The parts of the buffer that belong to the snapshot.
     */
    @NonNull
    public List<Slice> getSlices() {
        return slices;
    }

    /**
     * Writes the bytes of the snapshot into a target.
     *
     * <p>The files are read without the lock of the buffer, so the playback
     * is not held up while the clip is written.</p>
     *
     * @param out where the bytes are written.
     * @return how many bytes were written.
     * @throws IOException when a file could not be read or the target could
     *                     not be written.
     */
    public long copyTo(@NonNull OutputStream out) throws IOException {
        return copyTo(out, 0);
    }

    /**
     * Writes the bytes of the snapshot into a target, leaving out the first
     * bytes.
     *
     * <p>The first bytes of a part that was taken out of a stream in the
     * middle are the rest of a frame. The clip begins at the beginning of a
     * frame, so the bytes before that beginning are left out.</p>
     *
     * @param out       where the bytes are written.
     * @param skipBytes how many bytes at the beginning are left out.
     * @return how many bytes were written.
     * @throws IOException when a file could not be read or the target could
     *                     not be written.
     */
    public long copyTo(@NonNull OutputStream out, int skipBytes) throws IOException {
        long written = 0L;
        long toSkip = Math.max(0L, skipBytes);

        for (Slice slice : slices) {
            if (!slice.file.exists()) {
                // The part of the buffer was thrown away while the snapshot
                // was taken. The clip is shorter than it should be, and the
                // caller is told about it.
                continue;
            }

            long from = slice.fileOffset;
            long length = slice.length;

            if (toSkip > 0) {
                final long take = Math.min(toSkip, length);
                from += take;
                length -= take;
                toSkip -= take;
            }

            if (length <= 0) {
                continue;
            }

            final byte[] buffer = new byte[16 * 1024];
            long remaining = length;

            try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(slice.file, "r")) {
                file.seek(from);

                while (remaining > 0) {
                    final int take = (int) Math.min(buffer.length, remaining);
                    final int read = file.read(buffer, 0, take);
                    if (read <= 0) {
                        break;
                    }
                    out.write(buffer, 0, read);
                    written += read;
                    remaining -= read;
                }
            }
        }

        return written;
    }

    /**
     * The parts of the buffer that are held while the snapshot is written.
     */
    @NonNull
    List<TimeshiftSpool.Segment> getPinnedSegments() {
        return pinnedSegments;
    }
}
