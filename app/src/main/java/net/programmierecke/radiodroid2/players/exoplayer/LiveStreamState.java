package net.programmierecke.radiodroid2.players.exoplayer;

import androidx.media3.common.Player;

/**
 * The states of a player that plays a live stream.
 *
 * <p>A live stream has no end. When the player reports that the stream
 * ended, the connection was closed by the server, a proxy or the network, and
 * the stream has to be opened again. Nothing else reports the end of a live
 * stream, so without this rule the radio would simply stay silent while the
 * player still believes that it is playing.</p>
 *
 * <p>The class has no Android dependency, so the rule can be checked in a unit
 * test instead of being discovered on a stream that dies.</p>
 */
public final class LiveStreamState {

    private LiveStreamState() {
    }

    /**
     * Whether the state means that the live stream died.
     *
     * @param playbackState the state of the player.
     * @return true when the stream ended and has to be opened again.
     */
    public static boolean isDead(int playbackState) {
        return playbackState == Player.STATE_ENDED;
    }
}
