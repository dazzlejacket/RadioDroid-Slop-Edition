package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rule that decides whether the player may retry a failed load in place.
 *
 * <p>Retrying in place is safe for an HLS stream, because it is a list of
 * segments. It is not safe for a progressive stream: Media3 restarts the
 * extractor of a progressive stream when it retries, which throws the
 * buffered audio away and leaves the playback silent.</p>
 */
class InPlaceRetryPolicyTest {

    @Test
    void anHlsStreamMayBeRetriedInPlace() {
        assertTrue(InPlaceRetryPolicy.allowsInPlaceRetry(true, 1));
    }

    @Test
    void aProgressiveStreamIsNeverRetriedInPlace() {
        assertFalse(InPlaceRetryPolicy.allowsInPlaceRetry(false, 1));
        assertFalse(InPlaceRetryPolicy.allowsInPlaceRetry(false, 0));
    }

    @Test
    void anHlsStreamIsNotRetriedInPlaceForEver() {
        assertFalse(InPlaceRetryPolicy.allowsInPlaceRetry(true,
                InPlaceRetryPolicy.MAX_IN_PLACE_LOAD_RETRIES));
    }

    @Test
    void aProgressiveStreamGivesUpAfterTheFirstError() {
        assertEquals(1, InPlaceRetryPolicy.minimumLoadableRetryCount(false));
    }

    @Test
    void anHlsStreamGetsAFewRetriesInPlace() {
        assertEquals(InPlaceRetryPolicy.MAX_IN_PLACE_LOAD_RETRIES,
                InPlaceRetryPolicy.minimumLoadableRetryCount(true));
    }
}
