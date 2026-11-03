package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The gate of the bytes of a stream.
 *
 * <p>A recording belongs to one station, and so does every part of the buffer
 * of the time shift. The source of the stream of the station that played
 * until now is retired when the station changes, so that the last bytes of
 * the old stream cannot land in the file of the next station and cannot land
 * in the buffer that was emptied for it.</p>
 */
class StreamFeedGateTest {

    @Test
    void theGateIsOpenWhileTheStreamPlays() {
        final StreamFeedGate gate = new StreamFeedGate();

        assertTrue(gate.accepts(), "the bytes of the stream that plays are given on");
    }

    @Test
    void aRetiredGateGivesNoBytesAnyMore() {
        final StreamFeedGate gate = new StreamFeedGate();

        gate.retire();

        assertFalse(gate.accepts(), "the bytes of a retired stream are not given on");
    }

    @Test
    void aRetiredGateStaysClosed() {
        final StreamFeedGate gate = new StreamFeedGate();

        gate.retire();
        gate.retire();

        assertFalse(gate.accepts(), "a retired source never gives bytes again");
    }

    @Test
    void everySourceHasItsOwnGate() {
        final StreamFeedGate oldStream = new StreamFeedGate();
        final StreamFeedGate newStream = new StreamFeedGate();

        oldStream.retire();

        assertFalse(oldStream.accepts(), "the old stream gives no bytes any more");
        assertTrue(newStream.accepts(), "the new stream gives its bytes");
    }
}
