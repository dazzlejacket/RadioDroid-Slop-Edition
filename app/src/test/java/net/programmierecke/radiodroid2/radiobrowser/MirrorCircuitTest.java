package net.programmierecke.radiodroid2.radiobrowser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

/**
 * The memory of the mirrors of the radio browser that did not answer.
 *
 * <p>The rules of the memory decide whether the app keeps asking a mirror
 * that is known to be broken, so they are checked here instead of being
 * discovered on a broken network.</p>
 */
class MirrorCircuitTest {

    private static final String MIRROR = "de1.api.radio-browser.info";
    private static final String OTHER = "nl1.api.radio-browser.info";

    @Test
    void aMirrorThatDidNotFailMayBeAsked() {
        MirrorCircuit circuit = new MirrorCircuit(2, 1000L, 8000L);

        assertTrue(circuit.allows(MIRROR, 0L));
        assertEquals(0, circuit.failureCount(MIRROR));
    }

    @Test
    void oneFailureAloneDoesNotCloseTheMirror() {
        MirrorCircuit circuit = new MirrorCircuit(2, 1000L, 8000L);

        circuit.onFailure(MIRROR, 0L);

        assertTrue(circuit.allows(MIRROR, 0L));
        assertEquals(1, circuit.failureCount(MIRROR));
    }

    @Test
    void theMirrorIsLeftAloneAfterTheSecondFailure() {
        MirrorCircuit circuit = new MirrorCircuit(2, 1000L, 8000L);

        circuit.onFailure(MIRROR, 0L);
        circuit.onFailure(MIRROR, 0L);

        assertFalse(circuit.allows(MIRROR, 0L));
        assertFalse(circuit.allows(MIRROR, 999L));
        assertTrue(circuit.allows(MIRROR, 1000L));
    }

    @Test
    void thePauseGrowsWithEveryFailure() {
        MirrorCircuit circuit = new MirrorCircuit(1, 1000L, 8000L);

        circuit.onFailure(MIRROR, 0L);
        assertEquals(1000L, circuit.cooldownFor(1));

        circuit.onFailure(MIRROR, 0L);
        assertEquals(2000L, circuit.cooldownFor(2));

        circuit.onFailure(MIRROR, 0L);
        assertEquals(4000L, circuit.cooldownFor(3));

        circuit.onFailure(MIRROR, 0L);
        assertEquals(8000L, circuit.cooldownFor(4));
    }

    @Test
    void thePauseIsNeverLongerThanTheMaximum() {
        MirrorCircuit circuit = new MirrorCircuit(1, 1000L, 8000L);

        circuit.onFailure(MIRROR, 0L);
        for (int i = 0; i < 20; i++) {
            circuit.onFailure(MIRROR, 0L);
        }

        assertEquals(8000L, circuit.cooldownFor(21));
        assertTrue(circuit.cooldownFor(21) <= 8000L);
    }

    @Test
    void aMirrorThatAnswersIsHealthyAgain() {
        MirrorCircuit circuit = new MirrorCircuit(1, 1000L, 8000L);

        circuit.onFailure(MIRROR, 0L);
        assertFalse(circuit.allows(MIRROR, 0L));

        circuit.onSuccess(MIRROR, 500L);

        assertTrue(circuit.allows(MIRROR, 500L));
        assertEquals(0, circuit.failureCount(MIRROR));
    }

    @Test
    void theMirrorsInTheirPauseComeLast() {
        MirrorCircuit circuit = new MirrorCircuit(1, 1000L, 8000L);
        circuit.onFailure(OTHER, 0L);

        List<String> mirrors = Arrays.asList(OTHER, MIRROR);
        List<String> ordered = circuit.order(mirrors, 0L);

        assertEquals(MIRROR, ordered.get(0));
        assertEquals(OTHER, ordered.get(1));
    }

    @Test
    void theOrderOfTheMirrorsIsKept() {
        MirrorCircuit circuit = new MirrorCircuit(2, 1000L, 8000L);

        List<String> ordered = circuit.order(Arrays.asList(OTHER, MIRROR), 0L);

        assertEquals(OTHER, ordered.get(0));
        assertEquals(MIRROR, ordered.get(1));
    }

    @Test
    void theMirrorsOfAnotherDirectoryAreNotCounted() {
        MirrorCircuit circuit = new MirrorCircuit(1, 1000L, 8000L);

        circuit.onFailure(MIRROR, 0L);

        assertTrue(circuit.allows(OTHER, 0L));
        assertEquals(0, circuit.failureCount(OTHER));
    }
}
