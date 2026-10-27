package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.importing.ImportDecision.Outcome;

import org.junit.jupiter.api.Test;

/**
 * The rule that says which station of a playlist belongs to the import.
 *
 * <p>A station that the database knew already - because the user had it as a
 * favourite, or because a playlist was imported before - was never written
 * with the imported flag. It still belongs to the import, because the user
 * asked for the stations of this playlist. Only a station that was left out
 * does not belong to the import.</p>
 */
class ImportDecisionOutcomeTest {

    @Test
    void aNewStationIsStored() {
        assertTrue(Outcome.NEW.isStored());
    }

    @Test
    void anUpdatedStationIsStored() {
        assertTrue(Outcome.UPDATED.isStored());
    }

    @Test
    void anUnchangedStationIsStored() {
        assertTrue(Outcome.UNCHANGED.isStored());
    }

    @Test
    void aSkippedStationIsNotStored() {
        assertFalse(Outcome.SKIPPED.isStored());
    }
}
