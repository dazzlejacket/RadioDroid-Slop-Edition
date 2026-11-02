package net.programmierecke.radiodroid2.players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The lookup of the link of a station that is the current one.
 *
 * <p>A lookup that was overtaken must not open its station any more, otherwise
 * the player switches to a station that the user did not pick last.</p>
 */
class PlayRequestGateTest {

    @Test
    void theFirstLookupIsTheCurrentOne() {
        PlayRequestGate gate = new PlayRequestGate();

        long token = gate.next();

        assertTrue(gate.isCurrent(token));
    }

    @Test
    void aLookupThatWasOvertakenIsNotTheCurrentOneAnyMore() {
        PlayRequestGate gate = new PlayRequestGate();

        long first = gate.next();
        long second = gate.next();

        assertFalse(gate.isCurrent(first));
        assertTrue(gate.isCurrent(second));
    }

    @Test
    void everyLookupHasItsOwnNumber() {
        PlayRequestGate gate = new PlayRequestGate();

        long first = gate.next();
        long second = gate.next();

        assertTrue(first != second);
    }

    @Test
    void theNumberOfTheCurrentLookupGrows() {
        PlayRequestGate gate = new PlayRequestGate();

        gate.next();
        long before = gate.current();
        gate.next();

        assertTrue(gate.current() > before);
    }

    @Test
    void aLookupIsTheCurrentOneUntilAnotherOneStarts() {
        PlayRequestGate gate = new PlayRequestGate();

        long token = gate.next();
        assertTrue(gate.isCurrent(token));

        // Nothing else happened, so the lookup may still open its station.
        assertTrue(gate.isCurrent(token));
        assertEquals(token, gate.current());
    }
}
