package net.programmierecke.radiodroid2.players.exoplayer;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Notices a stream that the player cannot play.
 *
 * <p>A stream can deliver bytes that the decoder cannot use. The player then
 * goes back to the buffering state again and again - every hundred
 * milliseconds or so - and the user hears gaps instead of the station. None
 * of the other watches of the playback notices it: there is no error, the
 * bytes do arrive, and the player is ready now and then, so the check for a
 * player that waits for data never fires. The playback would stay in that
 * loop for ever, and the user would not learn why.</p>
 *
 * <p>This detector watches how often the player went back to buffering. A
 * stream that starts normally buffers once, while its buffer is filled, and
 * then it plays. A stream that the player cannot play goes back to buffering
 * over and over, and every time it is ready again only for a moment. When
 * the number of those returns reaches the limit inside the window, the
 * stream cannot be played and it has to be opened again.</p>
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
    public static final long DEFAULT_WINDOW_MILLIS = 10_000L;

    /**
     * How often the player has to go back to buffering inside the window.
     *
     * <p>The stream of a transport stream whose bytes are broken made the
     * player go back to buffering 9 times a second. A stream that is only
     * interrupted by the network buffers a few times in the same time, so the
     * limit is far away from both.</p>
     */
    public static final int DEFAULT_MIN_BUFFERINGS = 20;

    private final long windowMillis;
    private final int minBufferings;

    /**
     * The changes of the state of the player: the time of the change and
     * whether the player was ready (1) or was buffering (0).
     */
    private final Deque<long[]> changes = new ArrayDeque<>();

    private long startedAtMillis = -1;

    public PlaybackLoopDetector() {
        this(DEFAULT_WINDOW_MILLIS, DEFAULT_MIN_BUFFERINGS);
    }

    public PlaybackLoopDetector(long windowMillis, int minBufferings) {
        this.windowMillis = Math.max(1000L, windowMillis);
        this.minBufferings = Math.max(1, minBufferings);
    }

    /** A new stream is starting, so everything before it is forgotten. */
    public synchronized void onStreamStarted(long nowMillis) {
        changes.clear();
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
        // The changes that fell out of the window are of no use any more.
        // Without this the list would grow for the whole time of the stream.
        long windowStart = nowMillis - windowMillis;
        while (!changes.isEmpty() && changes.peekFirst()[0] < windowStart) {
            changes.removeFirst();
        }
        changes.add(new long[]{nowMillis, ready ? 1L : 0L});
    }

    /**
     * Whether the player goes back to buffering over and over without ever
     * playing the stream.
     *
     * @param nowMillis the current time.
     * @return true when the stream cannot be played and has to be opened
     *         again.
     */
    public synchronized boolean isLooping(long nowMillis) {
        if (startedAtMillis < 0 || changes.isEmpty()) {
            return false;
        }

        long windowStart = nowMillis - windowMillis;
        int bufferings = 0;
        for (long[] change : changes) {
            if (change[1] == 0L && change[0] >= windowStart) {
                // The player went back to buffering inside the window.
                bufferings++;
            }
        }

        return bufferings >= minBufferings;
    }

    /**
     * The number of the changes that are still in the window.
     *
     * @return the number of the changes.
     */
    int getChangeCount() {
        return changes.size();
    }
}
