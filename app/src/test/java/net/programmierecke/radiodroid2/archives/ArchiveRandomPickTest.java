package net.programmierecke.radiodroid2.archives;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The deterministic choices behind random archive discovery. */
class ArchiveRandomPickTest {
    @Test
    void negativeSeedsStayInsideTheirBounds() {
        assertEquals(0, ArchiveRandomPick.positiveModulo(Long.MIN_VALUE, 4));
        assertEquals(3, ArchiveRandomPick.positiveModulo(-1L, 4));
        assertEquals(1, ArchiveRandomPick.positiveModulo(5L, 4));
    }

    @Test
    void everyPickOfARetryWalkIsInsideThePage() {
        for (int step = 0; step < ArchiveRandomPick.attempts(25); step++) {
            int index = ArchiveRandomPick.indexAt(-123456789L, 25, step);
            assertTrue(index >= 0 && index < 25);
        }
    }

    @Test
    void theRetryWalkVisitsDifferentEpisodesBeforeRepeating() {
        int first = ArchiveRandomPick.indexAt(42L, 25, 0);
        int second = ArchiveRandomPick.indexAt(42L, 25, 1);
        int third = ArchiveRandomPick.indexAt(42L, 25, 2);
        assertNotEquals(first, second);
        assertNotEquals(second, third);
        assertEquals(6, ArchiveRandomPick.attempts(25));
        assertEquals(2, ArchiveRandomPick.attempts(2));
    }

}
