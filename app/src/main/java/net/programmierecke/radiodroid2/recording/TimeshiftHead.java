package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/**
 * Reads the first bytes of a clip out of the buffer of the time shift.
 *
 * <p>The clip begins in the middle of the stream, so that its first bytes do
 * not tell the container at their first place. The bytes are therefore read
 * and the container is read out of the first frame that begins inside them.</p>
 *
 * <p>The class has no Android dependency, so that the rules can be checked in
 * a unit test.</p>
 */
public final class TimeshiftHead {

    /** How many bytes are looked at to find out what the stream carries. */
    public static final int LENGTH = 512;

    private TimeshiftHead() {
    }

    /**
     * Reads the first bytes of the clip.
     *
     * <p>The array that is returned always has {@link #LENGTH} bytes. The
     * bytes that the parts of the buffer do not hold are zero.</p>
     *
     * @param snapshot the parts that the clip is made of.
     * @return the bytes.
     * @throws IOException when a part of the buffer could not be read.
     */
    @NonNull
    public static byte[] read(@NonNull TimeshiftSnapshot snapshot) throws IOException {
        final byte[] head = new byte[LENGTH];
        final ByteArrayOutputStream buffer = new ByteArrayOutputStream(LENGTH);

        for (TimeshiftSnapshot.Slice slice : snapshot.getSlices()) {
            if (!slice.file.exists()) {
                continue;
            }

            try (RandomAccessFile file = new RandomAccessFile(slice.file, "r")) {
                file.seek(slice.fileOffset);
                final byte[] chunk = new byte[(int) Math.min(LENGTH, slice.length)];
                final int read = file.read(chunk);
                if (read > 0) {
                    buffer.write(chunk, 0, read);
                }
            }

            if (buffer.size() >= head.length) {
                break;
            }
        }

        final byte[] bytes = buffer.toByteArray();
        System.arraycopy(bytes, 0, head, 0, Math.min(bytes.length, head.length));
        return head;
    }

    /**
     * The container of the bytes of the stream.
     *
     * @param head the bytes.
     * @return the container, or {@link AudioContainer#UNKNOWN}.
     */
    @NonNull
    public static AudioContainer container(@NonNull byte[] head) {
        return AudioContainerSniffer.sniffFirstFrame(head, 0, head.length);
    }

    /**
     * Writes the bytes of the clip into the target.
     *
     * <p>The first bytes of a clip that was taken out of a stream in the
     * middle are the rest of a frame of the stream. The clip begins at the
     * beginning of a frame, so that a player reads it without a noise at the
     * start.</p>
     *
     * <p>The head is only read to find out the container and the beginning of
     * the frame. The bytes of the head are <b>not</b> written: they are the
     * first bytes of the snapshot, and the copy of the snapshot begins at the
     * beginning of the frame. Writing them as well would put them twice into
     * the file, and the frames of the file would not fit together.</p>
     *
     * @param snapshot the parts that the clip is made of.
     * @param head     the first bytes of the clip.
     * @param container the container of the bytes of the stream.
     * @param out      where the bytes are written.
     * @return how many bytes were written.
     * @throws IOException when a part of the buffer could not be read, or the
     *                     target could not be written.
     */
    public static long write(@NonNull TimeshiftSnapshot snapshot, @NonNull byte[] head,
                              @NonNull AudioContainer container, @NonNull OutputStream out)
            throws IOException {
        int skip = 0;

        if (container == AudioContainer.MP3 || container == AudioContainer.AAC) {
            // The clip begins at the same place where the container was read,
            // so that the name of the file and the bytes of the file agree.
            final int frameStart = AudioContainerSniffer.findAudioStart(head, 0, head.length);
            if (frameStart > 0) {
                skip = frameStart;
            }
        }

        if (skip >= head.length) {
            // The head holds no frame at all, so the whole clip is written
            // without a change.
            skip = 0;
        }

        return snapshot.copyTo(out, skip);
    }
}
