package net.programmierecke.radiodroid2.recording.schedule;

/**
 * What the app does when the alarm of a scheduled recording fires.
 *
 * <p>Three things can happen, and the rules for them live here, in one
 * place, so that they can be checked in a unit test:</p>
 *
 * <ul>
 *   <li>the recording starts,</li>
 *   <li>the recording starts late, because the alarm came late,</li>
 *   <li>the recording does not start, because another recording runs or
 *       because the alarm came much too late.</li>
 * </ul>
 *
 * <p>The rule of one recording at a time is a rule of this phase: two
 * shows that want the same recorder at the same time cannot both be
 * recorded, and the one that loses is put back by a few minutes instead of
 * throwing away the other one. Nothing is ever silently cancelled.</p>
 */
public final class ScheduleStartPolicy {

    /** What the app does with a schedule when its alarm fires. */
    public enum Decision {
        /** The recording starts now. */
        START,
        /** The recording could not start and is put back by a few minutes. */
        DEFER,
        /** The recording is skipped: the moment has passed. */
        SKIP
    }

    /** How long a recording that cannot start is put back: five minutes. */
    public static final long DEFERRAL_MILLIS = 5L * 60L * 1000L;

    /**
     * How late an alarm may be before the recording is given up: ten
     * minutes. A show that is wanted for two hours and that starts ten
     * minutes late is still worth recording; a show that starts an hour
     * late is not the show the user asked for.
     */
    public static final long GRACE_MILLIS = 10L * 60L * 1000L;

    private ScheduleStartPolicy() {
    }

    /**
     * The decision for a schedule whose alarm fired.
     *
     * @param requestedAt   the moment the schedule was supposed to start at.
     * @param now           the moment the alarm fired.
     * @param recordingRuns whether a recording is running at the moment.
     * @return the decision.
     */
    public static Decision decide(long requestedAt, long now, boolean recordingRuns) {
        if (recordingRuns) {
            // The other recording keeps the recorder. The schedule is put
            // back, and it is not thrown away.
            return Decision.DEFER;
        }
        if (now - requestedAt > GRACE_MILLIS) {
            // The moment has passed. The show is not recorded, and the user
            // is told that it was missed.
            return Decision.SKIP;
        }
        return Decision.START;
    }

    /**
     * The moment at which a deferred schedule is tried again.
     *
     * @param requestedAt the moment the schedule was supposed to start at.
     * @param now         the moment the alarm fired.
     * @return the moment of the next attempt.
     */
    public static long nextTryAt(long requestedAt, long now) {
        final long base = Math.max(requestedAt, now);
        return base + DEFERRAL_MILLIS;
    }
}
