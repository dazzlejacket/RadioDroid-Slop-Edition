package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The length of a metadata block of an icy stream.
 */
class IcyMetadataBlockTest {

    @Test
    void anEmptyBlockIsOneByteLong() {
        assertEquals(1, IcyMetadataBlock.lengthWithHeader((byte) 0));
    }

    @Test
    void aBlockOfSixteenBytesIsSeventeenBytesLong() {
        assertEquals(17, IcyMetadataBlock.lengthWithHeader((byte) 1));
    }

    @Test
    void aBlockOfMoreThanHalfTheRangeIsNotNegative() {
        int length = IcyMetadataBlock.lengthWithHeader((byte) 0x80);

        assertTrue(length > 0, "the length must not be negative");
        assertEquals(0x80 * 16 + 1, length);
    }

    @Test
    void theBiggestBlockIsNotNegative() {
        int length = IcyMetadataBlock.lengthWithHeader((byte) 0xFF);

        assertTrue(length > 0, "the length must not be negative");
        assertEquals(0xFF * 16 + 1, length);
    }

    @Test
    void everyLengthIsInsideTheRangeOfTheByte() {
        for (int value = 0; value <= 0xFF; value++) {
            int length = IcyMetadataBlock.lengthWithHeader((byte) value);

            assertTrue(length > 0, "the length of " + value + " must not be negative");
            assertEquals((value * 16) + 1, length);
        }
    }
}
