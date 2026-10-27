package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Checks the numbers that decide how a live stream is read.
 *
 * <p>A SiriusXM feed was measured and it pauses for up to 20 s in the middle
 * of the stream. Every timer that gives up on the stream has to be longer
 * than that pause, otherwise the feed is cut off in the middle of a normal
 * pause and the buffered audio is thrown away.</p>
 */
class StreamDeliveryPolicyTest {

    @Test
    @DisplayName("The read timeout is longer than the longest pause of a feed")
    void readTimeoutCoversTheLongestPause() {
        assertTrue(StreamDeliveryPolicy.READ_TIMEOUT_SECONDS * 1000L
                        > StreamDeliveryPolicy.LONGEST_FEED_SILENCE_MILLIS,
                "the read timeout has to be longer than the longest pause of a feed");
    }

    @Test
    @DisplayName("The stall threshold is longer than the longest pause of a feed")
    void stallThresholdCoversTheLongestPause() {
        assertTrue(StreamDeliveryPolicy.STALL_THRESHOLD_MILLIS
                        > StreamDeliveryPolicy.LONGEST_FEED_SILENCE_MILLIS,
                "the stall threshold has to be longer than the longest pause of a feed");
    }

    @Test
    @DisplayName("The old values of 15 s were shorter than the pause of a feed")
    void theOldValuesWereTooShort() {
        // The pause of a feed reaches 20 s. The timers were 15 s before, so
        // every pause of the feed tore the connection down.
        assertTrue(15_000L < StreamDeliveryPolicy.LONGEST_FEED_SILENCE_MILLIS);
        assertTrue(StreamDeliveryPolicy.READ_TIMEOUT_SECONDS > 15);
        assertTrue(StreamDeliveryPolicy.STALL_THRESHOLD_MILLIS > 15_000L);
    }

    @Test
    @DisplayName("The buffer of the player bridges a pause of a feed")
    void theBufferCoversTheLongestPause() {
        assertTrue(StreamDeliveryPolicy.MIN_BUFFER_MS
                        > StreamDeliveryPolicy.LONGEST_FEED_SILENCE_MILLIS,
                "the buffer has to bridge the longest pause of a feed");
        assertTrue(StreamDeliveryPolicy.MAX_BUFFER_MS
                        > StreamDeliveryPolicy.LONGEST_FEED_SILENCE_MILLIS);
    }

    @Test
    @DisplayName("The player starts without waiting for a full buffer")
    void thePlayerStartsQuickly() {
        assertTrue(StreamDeliveryPolicy.BUFFER_FOR_PLAYBACK_MS
                <= StreamDeliveryPolicy.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS);
        assertTrue(StreamDeliveryPolicy.BUFFER_FOR_PLAYBACK_MS > 0);
    }

    @Test
    @DisplayName("The buffer of the policy is accepted by the player")
    void thePlayerAcceptsTheBuffer() {
        // The builder of the player refuses values that do not fit together,
        // and it refuses them when the stream is opened. The order of the
        // arguments is (min, max, forPlayback, afterRebuffer).
        assertDoesNotThrow(() -> new androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                        StreamDeliveryPolicy.MIN_BUFFER_MS,
                        StreamDeliveryPolicy.MAX_BUFFER_MS,
                        StreamDeliveryPolicy.BUFFER_FOR_PLAYBACK_MS,
                        StreamDeliveryPolicy.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
                .build());
    }
}
