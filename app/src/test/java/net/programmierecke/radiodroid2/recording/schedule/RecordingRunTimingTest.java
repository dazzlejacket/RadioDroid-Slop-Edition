package net.programmierecke.radiodroid2.recording.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * How much of a recording of a schedule is left.
 *
 * <p>The system may kill the service of a recording and start it again. The
 * recording then has to go on for the time that is left and not for the
 * whole time a second time.</p>
 */
class RecordingRunTimingTest {

    private static final long START = 1_000_000L;
    private static final long AN_HOUR = 3_600_000L;

    /**
     * A recording that just began has the whole time left.
     */
    @Test
    void aFreshRecordingHasTheWholeTimeLeft() {
        assertEquals(AN_HOUR, RecordingRunTiming.remainingMillis(START, AN_HOUR, START));
        assertEquals(AN_HOUR - 1, RecordingRunTiming.remainingMillis(START, AN_HOUR, START + 1));
        assertFalse(RecordingRunTiming.hasFinished(START, AN_HOUR, START));
    }

    /**
     * A recording that ran for half of its time has the other half left.
     */
    @Test
    void halfOfTheTimeIsLeftAfterHalfOfTheTime() {
        assertEquals(AN_HOUR / 2,
                RecordingRunTiming.remainingMillis(START, AN_HOUR, START + AN_HOUR / 2));
        assertFalse(RecordingRunTiming.hasFinished(START, AN_HOUR, START + AN_HOUR / 2));
    }

    /**
     * A recording that ran for its whole time is over.
     */
    @Test
    void aRecordingThatRanItsTimeIsOver() {
        assertTrue(RecordingRunTiming.hasFinished(START, AN_HOUR, START + AN_HOUR));
        assertEquals(0L, RecordingRunTiming.remainingMillis(START, AN_HOUR, START + AN_HOUR));
    }

    /**
     * A recording that ran longer than its time is over, and the time that
     * is left is not negative - a negative time would be given to the
     * clock of the system and would stop it at once.
     */
    @Test
    void aRecordingThatRanTooLongHasNoTimeLeft() {
        assertTrue(RecordingRunTiming.hasFinished(START, AN_HOUR, START + AN_HOUR + 5000L));
        assertEquals(0L, RecordingRunTiming.remainingMillis(START, AN_HOUR, START + AN_HOUR + 5000L));
    }

    /**
     * The moment at which the recording ends does not depend on the moment
     * of the question.
     */
    @Test
    void theEndOfTheRecordingIsTheSameEveryTime() {
        final long end = RecordingRunTiming.endsAtMillis(START, AN_HOUR);
        assertEquals(START + AN_HOUR, end);
        // The time that is left and the time that is gone add up to the
        // whole time of the recording.
        assertEquals(AN_HOUR, RecordingRunTiming.remainingMillis(START, AN_HOUR, START)
                + (START + AN_HOUR - end));
    }

    /**
     * A duration that is not a number of milliseconds does not make the
     * recording end before it began.
     */
    @Test
    void aDurationOfNothingEndsTheRecordingAtOnce() {
        assertEquals(0L, RecordingRunTiming.remainingMillis(START, 0L, START));
        assertEquals(0L, RecordingRunTiming.remainingMillis(START, -1000L, START));
        assertTrue(RecordingRunTiming.hasFinished(START, -1000L, START));
    }
}
