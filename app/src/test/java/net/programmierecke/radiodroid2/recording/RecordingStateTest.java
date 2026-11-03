package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The state of a recording that runs.
 */
public class RecordingStateTest {

    @Test
    void aRunningRecordingTakesTheBytesOfTheStream() {
        final RecordingState state = new RecordingState();
        assertTrue(state.acceptsBytes());
        assertFalse(state.hasEnded());
        assertFalse(state.hasFailed());
    }

    @Test
    void aRecordingThatHasEndedTakesNoMoreBytes() {
        // The bytes of the stream keep coming after the recording has ended.
        // They must not be written into the file, which is closed, and they
        // must not throw the recording away.
        final RecordingState state = new RecordingState();
        state.end();
        assertFalse(state.acceptsBytes());
        assertTrue(state.hasEnded());
    }

    @Test
    void aRecordingThatHasFailedTakesNoMoreBytes() {
        final RecordingState state = new RecordingState();
        state.fail();
        assertFalse(state.acceptsBytes());
        assertTrue(state.hasEnded());
        assertTrue(state.hasFailed());
    }

    @Test
    void aRecordingThatHasEndedStaysEnded() {
        final RecordingState state = new RecordingState();
        state.end();
        state.end();
        assertTrue(state.hasEnded());
        assertFalse(state.acceptsBytes());
    }
}
