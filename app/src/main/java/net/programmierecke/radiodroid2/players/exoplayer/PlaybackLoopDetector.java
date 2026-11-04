package net.programmierecke.radiodroid2.players.exoplayer;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Notices a stream that the player cannot play.
 *
 * <p>A stream can deliver bytes that the decoder cannot use. The player then
 * goes back to the buffering state again and again and the audio output runs
 * dry over and over, and the user hears gaps instead of the station. None of
 * the other watches of the playback notices it: there is no error, the bytes
 * do arrive, and the player is ready now and then, so the check for a player
 * that waits for data never fires. The playback would stay in that loop for
 * ever, and the user would not learn why.</p>
 *
 * <p>This detector watches two signs of such a stream inside a window: how
 * often the player went back to buffering, and how often the audio output ran
 * dry. The two signs are counted separately, because they do not always come
 * together: a stream that the player cannot decode at all makes the audio
 * output run dry and stops reporting it after a while, while a stream that
 * only breaks the timestamps keeps the player busy and the output quiet.</p>
 *
 * <p>The limits come from the measurements of the phone. A station that plays
 * normally went back to buffering 0.03 times a second and the audio output
 * ran dry 0.03 times a second at the worst, so that a window of 30 seconds
 * holds 1 return and 1 underrun. The transport stream whose bytes are broken
 * made the player go back to buffering 0.45 to 8.5 times a second and the
 * audio output run dry 2 to 7 times a second, so that the same window holds
 * 13 returns and 66 underruns at the worst. The limits are in the middle:
 * eight returns or thirty underruns inside 30 seconds.</p>
 *
 * <p>The detector does not decide that the stream has to be opened again:
 * that decision belongs to the reconnect controller, which owns the attempt
 * budget and the backoff. The detector only says that the playback is stuck
 * in a loop.</p>
 *
 * <p>The class is pure Java without any Android dependency, so the behaviour
 * can be checked in a unit test. The changes of the state come from the
 * thread of the player and the question comes from the thread of the watch
 * of the playback, so the methods are synchronized.</p>
 */
public final class PlaybackLoopDetector {

    /** The time the detector looks back. */
    public static final long DEFAULT_WINDOW_MILLIS = 30_000L;

    /**
     * How often the player has to go back to buffering inside the window.
     *
     * <p>A station that plays normally buffers once, while its buffer is
     * filled, and then it plays. A stream that the player cannot play goes
     * back to buffering over and over.</p>
     */
    public static final int DEFAULT_MIN_BUFFERINGS = 8;

    /**
     * How often the audio output has to run dry inside the window.
     *
     * <p>The output runs dry when the decoder cannot give the sound to the
     * speaker any more. A station that plays normally never does that, while
     * a stream with broken bytes does it several times a second.</p>
     */
    public static final int DEFAULT_MIN_UNDERRUNS = 30;

    /** A sign that the player went back to buffering. */
    private static final int SIGN_BUFFERING = 0;

    /** A sign that the audio output ran dry. */
    private static final int SIGN_UNDERRUN = 1;

    private final long windowMillis;
    private final int minBufferings;
    private final int minUnderruns;

    /**
     * The signs that the player cannot play the stream: the time of the sign
     * and its kind.
     */
    private final Deque<long[]> signs = new ArrayDeque<>();

    private long startedAtMillis = -1;

    public PlaybackLoopDetector() {
        this(DEFAULT_WINDOW_MILLIS, DEFAULT_MIN_BUFFERINGS, DEFAULT_MIN_UNDERRUNS);
    }

    public PlaybackLoopDetector(long windowMillis, int minBufferings, int minUnderruns) {
        this.windowMillis = Math.max(1000L, windowMillis);
        this.minBufferings = Math.max(1, minBufferings);
        this.minUnderruns = Math.max(1, minUnderruns);
    }

    /** A new stream is starting, so everything before it is forgotten. */
    public synchronized void onStreamStarted(long nowMillis) {
        signs.clear();
        startedAtMillis = nowMillis;
    }

    /**
     * The state of the player changed.
     *
     * @param nowMillis the time of the change.
     * @param ready whether the player is ready to play.
     */
    public synchronized void onStateChanged(long nowMillis, boolean ready) {
        if (startedAtMillis < 0) {
            startedAtMillis = nowMillis;
        }
        if (!ready) {
            addSign(nowMillis, SIGN_BUFFERING);
        }
    }

    /**
     * The audio output ran dry, so the user heard nothing for a moment.
     *
     * @param nowMillis the time of the underrun.
     */
    public synchronized void onAudioUnderrun(long nowMillis) {
        if (startedAtMillis < 0) {
            startedAtMillis = nowMillis;
        }
        addSign(nowMillis, SIGN_UNDERRUN);
    }

    private void addSign(long nowMillis, int kind) {
        // The signs that fell out of the window are of no use any more.
        // Without this the list would grow for the whole time of the stream.
        long windowStart = nowMillis - windowMillis;
        while (!signs.isEmpty() && signs.peekFirst()[0] < windowStart) {
            signs.removeFirst();
        }
        signs.add(new long[]{nowMillis, kind});
    }

    /**
     * Whether the player goes back to buffering over and over or the audio
     * output runs dry over and over, without ever playing the stream.
     *
     * @param nowMillis the current time.
     * @return true when the stream cannot be played and has to be opened
     *         again.
     */
    public synchronized boolean isLooping(long nowMillis) {
        int[] counts = countsInWindow(nowMillis);
        return counts[0] >= minBufferings || counts[1] >= minUnderruns;
    }

    /**
     * Whether the limit of the returns to the buffering state is reached.
     *
     * @param nowMillis the current time.
     * @return true when the player goes back to buffering over and over.
     */
    public synchronized boolean isBufferingLoop(long nowMillis) {
        return countsInWindow(nowMillis)[0] >= minBufferings;
    }

    /**
     * Whether the limit of the times the audio output ran dry is reached.
     *
     * @param nowMillis the current time.
     * @return true when the audio output runs dry over and over.
     */
    public synchronized boolean isUnderrunLoop(long nowMillis) {
        return countsInWindow(nowMillis)[1] >= minUnderruns;
    }

    /**
     * The number of the signs of both kinds inside the window.
     *
     * @param nowMillis the current time.
     * @return the number of the returns to buffering and the number of the
     *         underruns.
     */
    private int[] countsInWindow(long nowMillis) {
        if (startedAtMillis < 0 || signs.isEmpty()) {
            return new int[]{0, 0};
        }

        long windowStart = nowMillis - windowMillis;
        int bufferings = 0;
        int underruns = 0;
        for (long[] sign : signs) {
            if (sign[0] < windowStart) {
                continue;
            }
            if (sign[1] == SIGN_BUFFERING) {
                bufferings++;
            } else {
                underruns++;
            }
        }
        return new int[]{bufferings, underruns};
    }

    /**
     * The number of the signs that are still in the window.
     *
     * @return the number of the signs.
     */
    int getSignCount() {
        return signs.size();
    }
}
