package net.programmierecke.radiodroid2.players.exoplayer;

/**
 * The rule that decides whether the player may retry a failed load in place.
 *
 * <p>Retrying in place means that the player asks for the data again without
 * opening the whole stream again. That is safe for an HLS stream, because it
 * is a list of segments and the decoder can stay alive. It is not safe for a
 * progressive stream: Media3 restarts the extractor of a progressive stream
 * when it retries, which throws the buffered audio away and leaves the
 * playback silent until the stream has been buffered again.</p>
 *
 * <p>A progressive stream is therefore opened again by the reconnect
 * controller, which waits between the attempts instead of hammering the
 * server of the station.</p>
 *
 * <p>The class is pure Java, so the rule can be checked in a unit test.</p>
 */
public final class InPlaceRetryPolicy {

    /**
     * How often the player may ask for the data again in place, without
     * opening the whole stream again.
     */
    public static final int MAX_IN_PLACE_LOAD_RETRIES = 2;

    private InPlaceRetryPolicy() {
    }

    /**
     * Whether the player may retry the failed load in place.
     *
     * @param isHls whether the stream is an HLS stream.
     * @param errorCount how many times the load failed so far.
     * @return true when the player may ask for the data again.
     */
    public static boolean allowsInPlaceRetry(boolean isHls, int errorCount) {
        return isHls && errorCount < MAX_IN_PLACE_LOAD_RETRIES;
    }

    /**
     * The number of load retries that are tried before the load is given up.
     *
     * @param isHls whether the stream is an HLS stream.
     * @return the number of retries.
     */
    public static int minimumLoadableRetryCount(boolean isHls) {
        return isHls ? MAX_IN_PLACE_LOAD_RETRIES : 1;
    }
}
