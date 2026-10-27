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

    @Test
    void thePeriodicAttemptsStartWhenTheNormalAttemptsAreUsedUp() {
        RetryPolicy policy = new RetryPolicy(5, 1000, 30_000);

        assertFalse(policy.isPeriodicAttempt(0));
        assertFalse(policy.isPeriodicAttempt(3));
        assertTrue(policy.isPeriodicAttempt(4));
        assertTrue(policy.isPeriodicAttempt(5));
    }

    @Test
    void theDelayOfThePeriodicAttemptsGrowsAndIsBounded() {
        RetryPolicy policy = new RetryPolicy(5, 1000, 30_000, 60_000, 900_000);

        // The first periodic attempt waits a minute.
        assertEquals(60_000, policy.delayForPeriodicAttempt(4));

        // Every further attempt waits twice as long.
        assertEquals(120_000, policy.delayForPeriodicAttempt(5));
        assertEquals(240_000, policy.delayForPeriodicAttempt(6));

        // The delay never grows beyond the maximum.
        assertEquals(900_000, policy.delayForPeriodicAttempt(20));
        assertEquals(900_000, policy.delayForPeriodicAttempt(1000));
    }

    @Test
    void aHugePeriodicAttemptNumberDoesNotOverflowIntoANegativeDelay() {
        RetryPolicy policy = new RetryPolicy(5, 1000, 30_000, 60_000, 900_000);

        assertTrue(policy.delayForPeriodicAttempt(1000) >= 0);
    }

    @Test
    void thePeriodicDelayIsNeverShorterThanTheMaximumOfTheNormalAttempts() {
        RetryPolicy policy = new RetryPolicy(5, 1000, 30_000, 60_000, 900_000);

        assertTrue(policy.getPeriodicDelayMillis() >= policy.getMaxPeriodicDelayMillis() / 16);
        assertEquals(60_000, policy.getPeriodicDelayMillis());
        assertEquals(900_000, policy.getMaxPeriodicDelayMillis());
    }
}
