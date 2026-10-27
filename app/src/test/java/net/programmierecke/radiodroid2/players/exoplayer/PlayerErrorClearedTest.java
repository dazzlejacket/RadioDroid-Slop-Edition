package net.programmierecke.radiodroid2.players.exoplayer;

import org.junit.jupiter.api.Test;
import java.lang.reflect.Field;
import static org.junit.jupiter.api.Assertions.*;

class PlayerErrorClearedTest {
    @Test void clearingAnErrorDoesNotCountOrStartAnotherRecovery() throws Exception {
        ExoPlayerWrapper wrapper = new ExoPlayerWrapper();
        assertDoesNotThrow(() -> wrapper.onPlayerErrorChanged(null));
        Field field = ExoPlayerWrapper.class.getDeclaredField("metrics");
        field.setAccessible(true);
        assertEquals(0, ((PlaybackMetrics) field.get(wrapper)).getErrorCount());
        Field reconnect = ExoPlayerWrapper.class.getDeclaredField("pendingReconnect");
        reconnect.setAccessible(true);
        assertNull(reconnect.get(wrapper));
    }
}
