package net.programmierecke.radiodroid2.players.exoplayer;

/**
 * The retry policy of the playback.
 *
 * <p>A stream that dies must not be retried for ever, and it must not be
 * retried in a tight loop either. The policy therefore grows the delay
 * between the attempts and stops after a bounded number of attempts.</p>
 *
 * <p>The class is pure, so the delays can be checked in a unit test instead
 * of being discovered on a flaky network.</p>
 */
public final class RetryPolicy {

    /** The default number of attempts before the playback gives up. */
    public static final int DEFAULT_MAX_ATTEMPTS = 5;

    /** The default delay after the first failed attempt, in milliseconds. */
    public static final long DEFAULT_BASE_DELAY_MILLIS = 1000L;

    /** The longest delay between two attempts, in milliseconds. */
    public static final long DEFAULT_MAX_DELAY_MILLIS = 30_000L;

    private final int maxAttempts;
    private final long baseDelayMillis;
    private final long maxDelayMillis;

    public RetryPolicy() {
        this(DEFAULT_MAX_ATTEMPTS, DEFAULT_BASE_DELAY_MILLIS, DEFAULT_MAX_DELAY_MILLIS);
    }

    public RetryPolicy(int maxAttempts, long baseDelayMillis, long maxDelayMillis) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.baseDelayMillis = Math.max(0, baseDelayMillis);
        this.maxDelayMillis = Math.max(1, maxDelayMillis);
    }

    /** The number of attempts before the playback gives up. */
    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * True while another attempt is allowed.
     *
     * @param attempt the number of the attempt that just failed, starting
     *                at 0.
     */
    public boolean shouldRetry(int attempt) {
        return attempt + 1 < maxAttempts;
    }

    /**
     * The delay before the next attempt.
     *
     * <p>The delay doubles with every attempt and never grows beyond the
     * maximum, so a broken stream cannot keep the radio busy.</p>
     *
     * @param attempt the number of the attempt that just failed, starting
     *                at 0.
     */
    public long delayForAttempt(int attempt) {
        if (attempt < 0) {
            attempt = 0;
        }
        if (baseDelayMillis == 0) {
            return 0;
        }
        // Shift instead of Math.pow, so that a large attempt number cannot
        // overflow into a negative delay.
        int shift = Math.min(attempt, 30);
        long delay = baseDelayMillis << shift;
        if (delay < 0 || delay > maxDelayMillis) {
            return maxDelayMillis;
        }
        return delay;
    }
}
