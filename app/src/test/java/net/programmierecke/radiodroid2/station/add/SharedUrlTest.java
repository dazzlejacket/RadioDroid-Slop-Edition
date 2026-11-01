package net.programmierecke.radiodroid2.station.add;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Checks the taking of the address out of the text that another app shared.
 */
public class SharedUrlTest {

    @Test
    public void theTextThatIsTheAddressIsTakenAsItIs() {
        assertEquals("https://example.org/stream",
                SharedUrl.fromText("https://example.org/stream"));
    }

    @Test
    public void theAddressIsTakenOutOfASentence() {
        assertEquals("https://example.org/stream",
                SharedUrl.fromText("Listen to Example Radio https://example.org/stream now"));
    }

    @Test
    public void theAddressIsTakenOutOfASentenceWithAPointAtTheEnd() {
        assertEquals("https://example.org/stream",
                SharedUrl.fromText("Listen to Example Radio https://example.org/stream."));
    }

    @Test
    public void theAddressIsTakenOutOfAQuotedText() {
        assertEquals("https://example.org/stream",
                SharedUrl.fromText("\"https://example.org/stream\""));
    }

    @Test
    public void theFirstAddressOfTheTextIsTaken() {
        assertEquals("https://example.org/one",
                SharedUrl.fromText("https://example.org/one and https://example.org/two"));
    }

    @Test
    public void theTextWithoutAnAddressGivesNothing() {
        assertNull(SharedUrl.fromText("just a note"));
        assertNull(SharedUrl.fromText(""));
        assertNull(SharedUrl.fromText(null));
    }

    @Test
    public void aTextThatIsNotAnAddressIsNotAnAddressOfTheWeb() {
        assertFalse(SharedUrl.isWebAddress("mailto:someone@example.org"));
        assertFalse(SharedUrl.isWebAddress("file:///sdcard/list.m3u"));
        assertFalse(SharedUrl.isWebAddress("ftp://example.org/stream"));
        assertFalse(SharedUrl.isWebAddress(null));
        assertFalse(SharedUrl.isWebAddress(""));
    }

    @Test
    public void theAddressesOfTheWebAreRecognized() {
        assertTrue(SharedUrl.isWebAddress("https://example.org/stream"));
        assertTrue(SharedUrl.isWebAddress("http://example.org/stream"));
        assertTrue(SharedUrl.isWebAddress("  https://example.org/stream  "));
    }

    @Test
    public void theSchemeIsNotWrittenInSmallLettersOnly() {
        assertEquals("HTTPS://example.org/stream",
                SharedUrl.fromText("HTTPS://example.org/stream"));
    }
}
