package net.programmierecke.radiodroid2.updater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

/**
 * The checksum of a downloaded update.
 */
class UpdateChecksumTest {

    @Test
    void theChecksumOfEmptyContentIsTheKnownOne() {
        // The SHA-256 of nothing.
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                UpdateChecksum.of(new byte[0]));
    }

    @Test
    void theChecksumOfTextIsTheKnownOne() {
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
                UpdateChecksum.of("hello".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void aMatchingChecksumIsAccepted() {
        byte[] content = "hello".getBytes(StandardCharsets.UTF_8);

        assertTrue(UpdateChecksum.matches(content,
                "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"));
    }

    @Test
    void aChecksumInAnyCaseIsAccepted() {
        byte[] content = "hello".getBytes(StandardCharsets.UTF_8);

        assertTrue(UpdateChecksum.matches(content,
                "2CF24DBA5FB0A30E26E83B2AC5B9E29E1B161E5C1FA7425E73043362938B9824"));
    }

    @Test
    void aWrongChecksumIsRefused() {
        byte[] content = "hello".getBytes(StandardCharsets.UTF_8);

        assertFalse(UpdateChecksum.matches(content,
                "0000000000000000000000000000000000000000000000000000000000000000"));
    }

    @Test
    void withoutAChecksumEverythingIsAccepted() {
        byte[] content = "hello".getBytes(StandardCharsets.UTF_8);

        assertTrue(UpdateChecksum.matches(content, null));
        assertTrue(UpdateChecksum.matches(content, ""));
        assertTrue(UpdateChecksum.matches(content, "   "));
    }

    @Test
    void theBytesAreWrittenAsText() {
        assertEquals("00ff10", UpdateChecksum.toHex(new byte[]{0, (byte) 0xff, 0x10}));
    }
}
