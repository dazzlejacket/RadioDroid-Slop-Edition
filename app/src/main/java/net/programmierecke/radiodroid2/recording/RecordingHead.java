package net.programmierecke.radiodroid2.recording;

import androidx.annotation.NonNull;

/**
 * The first bytes of a recording, held back until the container of the
 * stream is known.
 *
 * <p>The name of the file of a recording and the type of the file follow from
 * the bytes of the stream, so the first bytes have to be read before the
 * file is made. The bytes that are held back have to be written into the
 * file afterwards, and **exactly once**: a byte that is written twice makes
 * a file that a player reads with a noise, and a byte that is left out
 * makes a file that is broken.</p>
 *
 * <p>The class is plain, so that the rule can be checked in a unit test.</p>
 */
public final class RecordingHead {

    /**
     * How many bytes are held back.
     *
     * <p>Enough for the magic number of every container that the app
     * knows.</p>
     */
    public static final int LENGTH = 512;

    private final byte[] bytes = new byte[LENGTH];

    private int length;

    /**
     * Takes the bytes into the head.
     *
     * @param data   the bytes of the stream.
     * @param offset the first byte.
     * @param count  how many bytes there are.
     * @return how many bytes were taken. The rest of the bytes are not taken
     *         and have to be written by the caller.
     */
    public int take(@NonNull byte[] data, int offset, int count) {
        final int take = Math.min(Math.max(0, count), LENGTH - length);
        if (take <= 0) {
            return 0;
        }
        System.arraycopy(data, offset, bytes, length, take);
        length += take;
        return take;
    }

    /**
     * Whether the head holds enough bytes to tell the container.
     */
    public boolean isFull() {
        return length >= LENGTH;
    }

    /**
     * How many bytes the head holds.
     */
    public int length() {
        return length;
    }

    /**
     * The bytes of the head.
     */
    @NonNull
    public byte[] bytes() {
        return bytes;
    }

    /**
     * The place of the first frame of the audio in the head.
     *
     * <p>A recording that begins in the middle of a frame has to begin at
     * the beginning of a frame, so that a player reads it without a noise at
     * the start. The place is -1 when the head holds no frame at all.</p>
     *
     * <p>A tag of the id3 kind stands in front of the audio of a stream. The
     * search begins behind the tag, so that something that only looks like a
     * frame inside the tag is not taken for the beginning of the audio.</p>
     *
     * @return the place of the first frame, or -1.
     */
    public int firstFrameStart() {
        // The tag of the id3 kind and the place of the first frame are the
        // rules of the sniffer, so that the file and its name always agree.
        final int start = AudioContainerSniffer.findAudioStart(bytes, 0, length);
        return start;
    }
}
