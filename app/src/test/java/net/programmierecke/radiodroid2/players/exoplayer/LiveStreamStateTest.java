package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import androidx.media3.common.Player;

import org.junit.jupiter.api.Test;

/**
 * The rule that recognises the end of a live stream.
 *
 * <p>A live stream has no end. When the player reports that the stream
 * ended, the connection was closed and the stream has to be opened again.
 * Nothing else reports the end of a live stream, so without this rule the
 * radio would stay silent while the player still believes that it is
 * playing.</p>
 */
class LiveStreamStateTest {

    @Test
    void anEndedStreamIsDead() {
        assertTrue(LiveStreamState.isDead(Player.STATE_ENDED));
    }

    @Test
    void aPlayingStreamIsNotDead() {
        assertFalse(LiveStreamState.isDead(Player.STATE_READY));
    }

    @Test
    void aBufferingStreamIsNotDead() {
        assertFalse(LiveStreamState.isDead(Player.STATE_BUFFERING));
    }

    @Test
    void anIdleStreamIsNotDead() {
        assertFalse(LiveStreamState.isDead(Player.STATE_IDLE));
    }
}
