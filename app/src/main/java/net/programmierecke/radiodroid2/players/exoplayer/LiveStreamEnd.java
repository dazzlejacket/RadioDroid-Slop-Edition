package net.programmierecke.radiodroid2.players.exoplayer;

import androidx.media3.common.C;

import java.io.IOException;

/**
 * The rule that tells the reader of a live stream what the end of the data
 * means.
 *
 * <p>A live stream has no end. When the data ends, the connection was closed
 * by the server, by a proxy or by the network, and the stream has to be
 * opened again. If the reader of the stream treated the end of the data as
 * the normal end of a file, it would wait for bytes that never come, and the
 * radio would stay silent for ever without a word about it.</p>
 *
 * <p>The class has no Android dependency, so the rule can be checked in a
 * unit test instead of being discovered on a stream that dies.</p>
 */
public final class LiveStreamEnd {

    private LiveStreamEnd() {
    }

    /**
     * Whether the reader of the stream has to report a failure.
     *
     * @param bytesRead the number of bytes that the reader got from the
     *                  connection. A negative number means that the data
     *                  ended.
     * @return true when the end of the data is a failure of the stream.
     */
    public static boolean isFailure(int bytesRead) {
        return bytesRead == C.RESULT_END_OF_INPUT || bytesRead < 0;
    }

    /**
     * The failure that is reported when the data of a live stream ended.
     *
     * @return the failure for the reader of the stream.
     */
    public static IOException failure() {
        return new IOException(
                "The live stream ended. The connection to the station was closed.");
    }
}
