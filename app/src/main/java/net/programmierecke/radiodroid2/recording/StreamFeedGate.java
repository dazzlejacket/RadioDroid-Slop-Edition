package net.programmierecke.radiodroid2.recording;

/**
 * Decides whether the bytes of a stream may still be given on.
 *
 * <p>Every recording belongs to one station, and every part of the buffer of
 * the time shift belongs to one station as well. The source of the stream of
 * the station that played until now is <b>retired</b> when the station
 * changes: a retired source gives no bytes any more, so that the last bytes
 * of the old stream cannot land in the file of the next station and cannot
 * land in the buffer that was emptied for it.</p>
 *
 * <p>The reader of a stream lives in a thread of its own and it can be in the
 * middle of a read when the station changes. The order of the two things
 * therefore matters: the source is retired first, and the buffer is emptied
 * afterwards. A byte that was read before the retirement is not given on any
 * more, and the buffer that is emptied afterwards holds nothing but the bytes
 * of the station that plays now.</p>
 *
 * <p>The class has no Android dependency, so that the rule can be checked in
 * a unit test.</p>
 */
public final class StreamFeedGate {

    private volatile boolean open = true;

    /**
     * Retires the source of a stream that does not play any more.
     *
     * <p>The gate stays closed: a retired source never gives bytes again.</p>
     */
    public void retire() {
        open = false;
    }

    /**
     * Whether the bytes of the stream may still be given on.
     *
     * @return {@code true} while the stream is the one that plays.
     */
    public boolean accepts() {
        return open;
    }
}
