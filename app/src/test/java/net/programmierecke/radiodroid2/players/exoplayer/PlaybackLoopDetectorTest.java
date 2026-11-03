package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The detection of a stream that the player cannot play: the player goes back
 * to buffering again and again and the user hears nothing but gaps.
 */
class PlaybackLoopDetectorTest {

    private static final long WINDOW = 10_000;
    private static final int MIN_BUFFERINGS = 20;

    private PlaybackLoopDetector newDetector() {
        return new PlaybackLoopDetector(WINDOW, MIN_BUFFERINGS);
    }

    /**
     * Plays the stream the way a healthy station does: the player buffers
     * once while the buffer is filled and then it plays.
     */
    @Test
    void aStreamThatPlaysIsNotLooping() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);
        detector.onStateChanged(500, false);
        detector.onStateChanged(2_000, true);

        for (long now = 4_000; now < 120_000; now += 2_000) {
            assertFalse(detector.isLooping(now), "looping at " + now);
        }
    }

    /**
     * The stream of the broken transport stream: the player becomes ready
     * every hundred milliseconds and goes back to buffering every time.
     */
    @Test
    void aStreamThatNeverPlaysIsLooping() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        long now = 0;
        for (int cycle = 0; cycle < 40; cycle++) {
            now += 110;
            detector.onStateChanged(now, false);
            now += 20;
            detector.onStateChanged(now, true);
        }

        assertTrue(detector.isLooping(now), "the loop was not noticed");
    }

    /**
     * A network that hiccups a few times is not a broken stream: the player
     * plays most of the time.
     */
    @Test
    void aStreamThatHiccupsIsNotLooping() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);
        detector.onStateChanged(500, false);
        detector.onStateChanged(3_000, true);

        // Eight short hiccups inside the window: the network is not good,
        // but the station is played.
        long now = 3_000;
        for (int hiccup = 0; hiccup < 8; hiccup++) {
            now += 1_000;
            detector.onStateChanged(now, false);
            now += 800;
            detector.onStateChanged(now, true);
        }

        assertFalse(detector.isLooping(now), "a hiccup is not a loop");
    }

    /**
     * The returns that happened before the window do not count: a stream that
     * was broken and then plays again is not looping any more.
     */
    @Test
    void theReturnsBeforeTheWindowAreForgotten() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        long now = 0;
        for (int cycle = 0; cycle < 40; cycle++) {
            now += 110;
            detector.onStateChanged(now, false);
            now += 20;
            detector.onStateChanged(now, true);
        }

        // The stream plays again and stays ready.
        now += 5_000;
        detector.onStateChanged(now, true);

        assertFalse(detector.isLooping(now + WINDOW + 1), "the old returns were counted");
    }

    /**
     * A new stream starts with a clean slate: the returns of the old stream
     * must not decide anything.
     */
    @Test
    void aNewStreamStartsWithACleanSlate() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        long now = 0;
        for (int cycle = 0; cycle < 40; cycle++) {
            now += 110;
            detector.onStateChanged(now, false);
            now += 20;
            detector.onStateChanged(now, true);
        }
        assertTrue(detector.isLooping(now), "the loop was not noticed");

        detector.onStreamStarted(now);
        detector.onStateChanged(now, false);
        detector.onStateChanged(now + 2_000, true);

        assertFalse(detector.isLooping(now + 2_000), "the old stream was counted");
    }

    /**
     * Without a stream there is nothing to say.
     */
    @Test
    void withoutAStreamNothingIsLooping() {
        PlaybackLoopDetector detector = newDetector();
        assertFalse(detector.isLooping(60_000));
    }

    /**
     * The changes that fell out of the window are forgotten, so that the list
     * does not grow for the whole time of the stream.
     */
    @Test
    void theChangesThatFellOutOfTheWindowAreForgotten() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        for (long now = 1_000; now <= 120_000; now += 1_000) {
            detector.onStateChanged(now, false);
        }

        assertTrue(detector.getChangeCount() <= 11,
                "the list grew: " + detector.getChangeCount());
    }
}
