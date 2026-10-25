package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The rules of the byte window of the ring buffer.
 *
 * <p>The window is used to write the seconds before the start of a recording
 * into the file, so the bytes have to come out in the order they were
 * received - also when the range wraps around the end of the ring.</p>
 */
class RingBufferWindowTest {

    @Test
    void bytesAreCopiedInOrder() {
        byte[] ring = {1, 2, 3, 4};

        byte[] target = new byte[3];
        int copied = RingBufferWindow.copy(ring, 0, 3, target, 0);

        assertEquals(3, copied);
        assertArrayEquals(new byte[]{1, 2, 3}, target);
    }

    @Test
    void aRangeThatWrapsAroundTheEndIsCopiedInOrder() {
        // The ring holds the bytes 1, 2, 3, 4. The stream already wrote the
        // bytes 9 and 10 over the first two places, so the ring holds
        // 9, 10, 3, 4.
        byte[] ring = {9, 10, 3, 4};

        byte[] target = new byte[4];
        int copied = RingBufferWindow.copy(ring, 2, 4, target, 0);

        assertEquals(4, copied);
        assertArrayEquals(new byte[]{3, 4, 9, 10}, target);
    }

    @Test
    void theStartPositionIsTakenIntoAccount() {
        byte[] ring = {1, 2, 3, 4};

        byte[] target = new byte[2];
        RingBufferWindow.copy(ring, 1, 2, target, 0);

        assertArrayEquals(new byte[]{2, 3}, target);
    }

    @Test
    void theStartPositionIsTakenIntoAccountWhenItWrapsAround() {
        byte[] ring = {1, 2, 3, 4};

        byte[] target = new byte[2];
        RingBufferWindow.copy(ring, 5, 2, target, 0);

        assertArrayEquals(new byte[]{2, 3}, target);
    }

    @Test
    void theOffsetInTheTargetIsUsed() {
        byte[] ring = {1, 2, 3, 4};

        byte[] target = new byte[4];
        RingBufferWindow.copy(ring, 0, 2, target, 2);

        assertArrayEquals(new byte[]{0, 0, 1, 2}, target);
    }

    @Test
    void nothingIsCopiedWhenNothingIsAsked() {
        byte[] ring = {1, 2, 3, 4};

        byte[] target = new byte[4];
        int copied = RingBufferWindow.copy(ring, 0, 0, target, 0);

        assertEquals(0, copied);
    }
}
