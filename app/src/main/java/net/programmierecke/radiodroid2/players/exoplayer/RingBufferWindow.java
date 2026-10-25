package net.programmierecke.radiodroid2.players.exoplayer;

import androidx.annotation.NonNull;

/**
 * The byte window of the ring buffer.
 *
 * <p>The ring buffer keeps the last bytes of a live stream in a fixed array.
 * The byte at the absolute position {@code p} lies at
 * {@code array[p % array.length]}, so a range of the stream can be copied out
 * of the array even when it wraps around the end.</p>
 *
 * <p>The class has no Android dependency, so the rules can be checked in a
 * unit test.</p>
 */
public final class RingBufferWindow {

    private RingBufferWindow() {
    }

    /**
     * Copies a range of the stream out of the ring.
     *
     * @param ring       the array that holds the bytes.
     * @param startPos   the absolute position of the first byte.
     * @param length     the number of bytes to copy.
     * @param target     the array the bytes are copied into.
     * @param targetOff  the offset in the target array.
     * @return the number of bytes that were copied.
     */
    public static int copy(@NonNull byte[] ring, long startPos, int length,
                            @NonNull byte[] target, int targetOff) {
        if (length <= 0 || ring.length == 0) {
            return 0;
        }

        int capacity = ring.length;
        int ringStart = (int) (startPos % capacity);
        int firstChunk = Math.min(length, capacity - ringStart);

        System.arraycopy(ring, ringStart, target, targetOff, firstChunk);
        if (firstChunk < length) {
            System.arraycopy(ring, 0, target, targetOff + firstChunk, length - firstChunk);
        }

        return length;
    }
}
