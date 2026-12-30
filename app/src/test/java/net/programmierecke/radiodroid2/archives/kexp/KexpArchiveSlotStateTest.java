package net.programmierecke.radiodroid2.archives.kexp;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The state of the newest KEXP schedule row. */
class KexpArchiveSlotStateTest {
    @Test
    void onlyTheNewestStartedSlotIsStillRecording() {
        long now = 1_000_000L;
        assertTrue(KexpArchiveSlotState.newestSlotIsInProgress(now - 1L, now, true));
        assertFalse(KexpArchiveSlotState.newestSlotIsInProgress(now - 1L, now, false));
        assertFalse(KexpArchiveSlotState.newestSlotIsInProgress(now + 1L, now, true));
        assertFalse(KexpArchiveSlotState.newestSlotIsInProgress(0L, now, true));
    }
}
