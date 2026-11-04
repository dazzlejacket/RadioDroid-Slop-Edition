package net.programmierecke.radiodroid2.recording.schedule;

/**
 * How long a recording of a schedule still has to run.
 *
 * <p>A recording of a schedule is not a recording that the user starts by
 * hand: it begins at a moment that the user names and it ends at a moment
 * that the user names. The system may kill the service of the recording and
 * start it again, and then the recording has to go on for the time that is
 * left and not for the whole time again.</p>
 *
 * <p>The class holds that arithmetic and nothing else, so that it can be
 * checked in a unit test without an Android device.</p>
 */
public final class RecordingRunTiming {

    private RecordingRunTiming() {
        // A class of decisions, not of things.
    }

    /**
     * When the recording ends.
     *
     * @param startedAtMillis  the moment at which the recording began.
     * @param durationMillis   how long the recording runs.
     * @return the moment at which the recording ends.
     */
    public static long endsAtMillis(long startedAtMillis, long durationMillis) {
        return startedAtMillis + Math.max(0L, durationMillis);
    }

    /**
     * How much of the recording is left.
     *
     * @param startedAtMillis  the moment at which the recording began.
     * @param durationMillis   how long the recording runs.
     * @param nowMillis        the moment of now.
     * @return the milliseconds that are left, or 0 when the recording is
     *         over.
     */
    public static long remainingMillis(long startedAtMillis, long durationMillis, long nowMillis) {
        final long left = endsAtMillis(startedAtMillis, durationMillis) - nowMillis;
        return (left > 0L) ? left : 0L;
    }

    /**
     * Whether the recording is over.
     *
     * @param startedAtMillis  the moment at which the recording began.
     * @param durationMillis   how long the recording runs.
     * @param nowMillis        the moment of now.
     * @return true when the recording has run for the whole time.
     */
    public static boolean hasFinished(long startedAtMillis, long durationMillis, long nowMillis) {
        return nowMillis >= endsAtMillis(startedAtMillis, durationMillis);
    }
}
