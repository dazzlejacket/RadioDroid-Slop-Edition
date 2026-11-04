package net.programmierecke.radiodroid2.recording.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * What the app does when the alarm of a scheduled recording fires.
 *
 * <p>The rules are the ones of the phase: one recording at a time, a show
 * that is missed is not recorded, and a show that is only a little late is
 * still recorded.</p>
 */
class ScheduleStartPolicyTest {

    @Test
    void aRecordingBeginsWhenTheAlarmComesAtTheRightMoment() {
        final long requested = 1_000_000L;
        assertEquals(ScheduleStartPolicy.Decision.START,
                ScheduleStartPolicy.decide(requested, requested, false));
    }

    @Test
    void aRecordingBeginsWhenTheAlarmComesALittleLate() {
        final long requested = 1_000_000L;
        assertEquals(ScheduleStartPolicy.Decision.START,
                ScheduleStartPolicy.decide(requested, requested + 60_000L, false));
    }

    @Test
    void aRecordingIsSkippedWhenTheAlarmComesMuchTooLate() {
        final long requested = 1_000_000L;
        assertEquals(ScheduleStartPolicy.Decision.SKIP,
                ScheduleStartPolicy.decide(requested,
                        requested + ScheduleStartPolicy.GRACE_MILLIS + 1_000L, false));
    }

    @Test
    void aRecordingIsPutBackWhenAnotherRecordingRuns() {
        final long requested = 1_000_000L;
        assertEquals(ScheduleStartPolicy.Decision.DEFER,
                ScheduleStartPolicy.decide(requested, requested, true));
    }

    @Test
    void aPutBackRecordingIsTriedAgainAfterTheDelay() {
        final long requested = 1_000_000L;
        final long now = requested + 10_000L;
        final long next = ScheduleStartPolicy.nextTryAt(requested, now);
        assertEquals(now + ScheduleStartPolicy.DEFERRAL_MILLIS, next);
        assertTrue(next > now);
    }
}
