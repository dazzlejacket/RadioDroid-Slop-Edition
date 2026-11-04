package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The detection of a stream that the player cannot play: the player goes back
 * to buffering again and again, or the audio output runs dry again and again,
 * and the user hears nothing but gaps.
 *
 * <p>The two cases at the end of the test use the numbers that the phone
 * measured, so that the limits cannot drift away from the real streams
 * without the test noticing it.</p>
 */
class PlaybackLoopDetectorTest {

    private static final long WINDOW = 30_000;
    private static final int MIN_BUFFERINGS = 8;
    private static final int MIN_UNDERRUNS = 30;

    private PlaybackLoopDetector newDetector() {
        return new PlaybackLoopDetector(WINDOW, MIN_BUFFERINGS, MIN_UNDERRUNS);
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
     * again and then goes back to buffering, and the output runs dry.
     */
    @Test
    void aStreamThatNeverPlaysIsLooping() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        long now = 0;
        for (int cycle = 0; cycle < 40; cycle++) {
            now += 1_600;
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

        // Six short hiccups inside the window: the network is not good, but
        // the station is played.
        long now = 3_000;
        for (int hiccup = 0; hiccup < 6; hiccup++) {
            now += 1_000;
            detector.onStateChanged(now, false);
            now += 800;
            detector.onStateChanged(now, true);
        }

        assertFalse(detector.isLooping(now), "a hiccup is not a loop");
    }

    /**
     * The output can run dry over and over while the player stays ready: that
     * is a stream that cannot be played as well.
     */
    @Test
    void theUnderrunsAloneAreEnough() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        long now = 0;
        for (int underrun = 0; underrun < 40; underrun++) {
            now += 180;
            detector.onAudioUnderrun(now);
        }

        assertTrue(detector.isLooping(now), "the underruns were not noticed");
        assertTrue(detector.isUnderrunLoop(now), "the underruns were not the reason");
        assertFalse(detector.isBufferingLoop(now), "the buffering was the reason");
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
            now += 1_600;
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
     * A new stream starts with a clean slate: the signs of the old stream
     * must not decide anything.
     */
    @Test
    void aNewStreamStartsWithACleanSlate() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        long now = 0;
        for (int cycle = 0; cycle < 40; cycle++) {
            now += 1_600;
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
     * The signs that fell out of the window are forgotten, so that the list
     * does not grow for the whole time of the stream.
     */
    @Test
    void theSignsThatFellOutOfTheWindowAreForgotten() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        for (long now = 1_000; now <= 120_000; now += 1_000) {
            detector.onStateChanged(now, false);
        }

        assertTrue(detector.getSignCount() <= 31,
                "the list grew: " + detector.getSignCount());
    }

    /**
     * The broken transport stream as the phone measured it on the 3rd of
     * November: 39 returns to the buffering state and 354 times that the
     * output ran dry inside 64 seconds. The rule has to fire.
     */
    @Test
    void theBrokenStreamOfThePhoneIsLooping() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        long now = 0;
        for (int underrun = 0; underrun < 354; underrun++) {
            now += 181;
            detector.onAudioUnderrun(now);
            if (underrun % 9 == 0) {
                detector.onStateChanged(now, false);
                detector.onStateChanged(now + 20, true);
            }
        }

        assertTrue(detector.isLooping(now), "the broken stream was not noticed");
    }

    /**
     * The broken transport stream as the session of the recording measured it on
     * the 3rd of November, 03:32 (the run against the broken server on the
     * port 8103): 17 returns to the buffering state and 199 times that the
     * output ran dry inside 50 seconds. That rate is lower than the one of
     * the 2nd of November, and the rule has to fire here as well - the limits
     * come from the lowest rate that was ever measured, not from the highest.
     */
    @Test
    void theBrokenStreamOfTheSecondMeasurementIsLooping() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        // 199 times that the output ran dry inside 50 seconds: one every 250 ms.
        long now = 0;
        for (int underrun = 0; underrun < 199; underrun++) {
            now += 250;
            detector.onAudioUnderrun(now);
            // 17 returns to the buffering state inside the same time.
            if (underrun % 12 == 0) {
                detector.onStateChanged(now, false);
                detector.onStateChanged(now + 20, true);
            }
        }

        assertTrue(detector.isLooping(now), "the broken stream was not noticed");
    }

    /**
     * The healthy station as the phone measured it on the 2nd of November: 6
     * returns to the buffering state and 5 times that the output ran dry
     * inside 186 seconds. The rule must not fire.
     */
    @Test
    void theHealthyStreamOfThePhoneIsNotLooping() {
        PlaybackLoopDetector detector = newDetector();
        detector.onStreamStarted(0);

        // Six returns to the buffering state inside 186 seconds.
        long now = 0;
        for (int buffering = 0; buffering < 6; buffering++) {
            now += 31_000;
            detector.onStateChanged(now, false);
            detector.onStateChanged(now + 20, true);
        }

        // Five times that the output ran dry inside the same time.
        for (int underrun = 0; underrun < 5; underrun++) {
            now += 7_200;
            detector.onAudioUnderrun(now);
        }

        assertFalse(detector.isLooping(now), "a healthy station was called broken");
    }
}
