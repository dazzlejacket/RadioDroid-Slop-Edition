package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rule that tells the reader of a live stream what the end of the data
 * means.
 *
 * <p>The rule was found on a device: a station that closed the connection
 * left the player waiting for bytes that never came. The radio stayed
 * silent for ever and nothing was reported.</p>
 */
class LiveStreamEndTest {

    @Test
    void theEndOfTheDataIsAFailureOfTheStream() {
        assertTrue(LiveStreamEnd.isFailure(-1));
    }

    @Test
    void dataIsNotAFailureOfTheStream() {
        assertFalse(LiveStreamEnd.isFailure(0));
        assertFalse(LiveStreamEnd.isFailure(1024));
    }

    @Test
    void theFailureSaysThatTheConnectionWasClosed() {
        assertNotNull(LiveStreamEnd.failure());
        assertTrue(LiveStreamEnd.failure().getMessage().contains("ended"));
    }
}
