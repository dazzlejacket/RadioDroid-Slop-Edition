package net.programmierecke.radiodroid2.players.exoplayer;

/**
 * The decisions about how a live stream is read.
 *
 * <p>A live feed does not deliver its audio evenly. A SiriusXM feed was
 * measured on the wire and it delivered the audio in bursts of a few hundred
 * kilobytes and stayed silent in between:</p>
 *
 * <ul>
 *     <li>the bursts arrived inside ~50 ms,</li>
 *     <li>the silence between the bursts was 7.6 s .. 20.0 s,</li>
 *     <li>the feed delivered 20,921 B/s on average, which is 1.02x the rate
 *         of the media.</li>
 * </ul>
 *
 * <p>Two things follow from that.</p>
 *
 * <p>First, the silence cannot be bridged with a bigger buffer. The feed
 * delivers its audio at the rate the media needs, so a player can never build
 * up a reserve of more than a few seconds. The player has to keep the
 * connection open over the silence and let the small reserve run out.</p>
 *
 * <p>Second, both timers that give up on a stream have to be longer than the
 * longest silence of the feed. The read timeout of the socket tears the
 * connection down and throws the buffered audio away, and the stall threshold
 * recognises a stream that no longer delivers anything. Both were 15 s,
 * which is shorter than the silence of the feed. Every silence of the feed
 * therefore ended the playback with a reconnect, a new extractor and a
 * restart of the stream from the live edge: that was the stutter.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the numbers
 * can be checked in a unit test.</p>
 */
public final class StreamDeliveryPolicy {

    /**
     * The longest silence of a live feed that the player bridges without
     * losing the connection. This is the measured value of a SiriusXM feed.
     */
    public static final long LONGEST_FEED_SILENCE_MILLIS = 20_000L;

    /**
     * The headroom over the longest measured silence. The feed is measured at
     * one moment on one channel, so the timers need some room.
     */
    public static final long HEADROOM_MILLIS = 10_000L;

    /**
     * The time the player bridges the silence of a feed without losing the
     * connection.
     */
    public static final long MAX_FEED_SILENCE_MILLIS =
            LONGEST_FEED_SILENCE_MILLIS + HEADROOM_MILLIS;

    /**
     * The read timeout of the socket of a stream, in seconds.
     *
     * <p>After it passed, the read fails, the connection is torn down and the
     * stream is opened again. It has to be longer than the silence of the
     * feed, otherwise the feed is cut off in the middle of a normal pause.</p>
     */
    public static final int READ_TIMEOUT_SECONDS = (int) (MAX_FEED_SILENCE_MILLIS / 1000L);

    /**
     * The time without any progress before a stream counts as stalled.
     *
     * <p>A stall means that neither a byte arrived nor the playback position
     * moved. During the silence of a feed the player plays its reserve, so
     * the position moves and the stream is not stalled. Only when the reserve
     * is used up does the position stop, and then the silence has to be
     * waited out instead of taken for a broken stream.</p>
     */
    public static final long STALL_THRESHOLD_MILLIS = MAX_FEED_SILENCE_MILLIS;

    /**
     * The time the player waits for the first audio before it starts.
     */
    public static final int BUFFER_FOR_PLAYBACK_MS = 2_500;

    /**
     * The time the player waits after a stall before it continues.
     */
    public static final int BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 8_000;

    /**
     * The smallest amount of audio the loader keeps.
     */
    public static final int MIN_BUFFER_MS = 30_000;

    /**
     * The largest amount of audio the loader keeps.
     */
    public static final int MAX_BUFFER_MS = 60_000;

    private StreamDeliveryPolicy() {
    }
}
