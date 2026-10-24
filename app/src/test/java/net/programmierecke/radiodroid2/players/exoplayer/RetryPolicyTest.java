package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The delays between the attempts of the playback.
 */
class RetryPolicyTest {

    @Test
    void theDelayGrowsWithEveryAttempt() {
        RetryPolicy policy = new RetryPolicy(5, 1000, 30_000);

        assertEquals(1000, policy.delayForAttempt(0));
        assertEquals(2000, policy.delayForAttempt(1));
        assertEquals(4000, policy.delayForAttempt(2));
        assertEquals(8000, policy.delayForAttempt(3));
    }

    @Test
    void theDelayNeverGrowsBeyondTheMaximum() {
        RetryPolicy policy = new RetryPolicy(10, 1000, 5000);

        assertEquals(5000, policy.delayForAttempt(5));
        assertEquals(5000, policy.delayForAttempt(30));
    }

    @Test
    void aHugeAttemptNumberDoesNotOverflowIntoANegativeDelay() {
        RetryPolicy policy = new RetryPolicy(100, 1000, 30_000);

        assertTrue(policy.delayForAttempt(62) >= 0);
        assertTrue(policy.delayForAttempt(1000) <= 30_000);
    }

    @Test
    void theNumberOfAttemptsIsBounded() {
        RetryPolicy policy = new RetryPolicy(3, 1000, 30_000);

        assertTrue(policy.shouldRetry(0));
        assertTrue(policy.shouldRetry(1));
        assertFalse(policy.shouldRetry(2));
        assertFalse(policy.shouldRetry(3));
    }

    @Test
    void aPolicyWithOneAttemptNeverRetries() {
        RetryPolicy policy = new RetryPolicy(1, 1000, 30_000);

        assertFalse(policy.shouldRetry(0));
    }

    @Test
    void aNegativeAttemptNumberIsTreatedAsTheFirstOne() {
        RetryPolicy policy = new RetryPolicy(5, 1000, 30_000);

        assertEquals(1000, policy.delayForAttempt(-1));
    }
}
