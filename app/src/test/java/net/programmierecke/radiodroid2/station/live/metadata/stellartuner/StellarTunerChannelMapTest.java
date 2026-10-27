package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The map from the identity of a channel to the key that the service uses.
 */
class StellarTunerChannelMapTest {

    private static StellarTunerChannel channel(String id, String guid, String number) {
        return new StellarTunerChannel(id, guid, "A Channel", number);
    }

    @Test
    void theChannelIsFoundByItsStableNumber() {
        StellarTunerChannelMap map = StellarTunerChannelMap.of(Arrays.asList(
                channel("8205", "c9256031-1123-f35f-4d49-1ba4d5379258", "90"),
                channel("gratefuldead", "aaaa1111-2222-3333-4444-555566667777", "340")));

        assertEquals("8205", map.idForGuid("c9256031-1123-f35f-4d49-1ba4d5379258"));
        assertEquals("gratefuldead", map.idForGuid("aaaa1111-2222-3333-4444-555566667777"));
    }

    @Test
    void theChannelIsFoundByItsNumberWhenTheStableNumberIsNotKnown() {
        StellarTunerChannelMap map = StellarTunerChannelMap.of(Arrays.asList(
                channel("8205", "c9256031-1123-f35f-4d49-1ba4d5379258", "90")));

        assertEquals("8205", map.idForNumber("90"));
        assertEquals("8205", map.idForChannel("", "90"));
    }

    @Test
    void theStableNumberWinsOverTheNumber() {
        StellarTunerChannelMap map = StellarTunerChannelMap.of(Arrays.asList(
                channel("first", "guid-1", "90"),
                channel("second", "guid-2", "91")));

        assertEquals("second", map.idForChannel("guid-2", "90"));
    }

    @Test
    void aNumberThatSeveralChannelsCarryIsNotUsed() {
        // The number belongs to two channels, so it says nothing.
        StellarTunerChannelMap map = StellarTunerChannelMap.of(Arrays.asList(
                channel("first", "guid-1", "90"),
                channel("second", "guid-2", "90")));

        assertNull(map.idForNumber("90"));
        assertEquals("first", map.idForGuid("guid-1"));
    }

    @Test
    void aChannelThatIsNotKnownIsNotFound() {
        StellarTunerChannelMap map = StellarTunerChannelMap.of(Arrays.asList(
                channel("8205", "guid-1", "90")));

        assertNull(map.idForGuid("guid-2"));
        assertNull(map.idForGuid(null));
        assertNull(map.idForGuid(""));
        assertNull(map.idForNumber(null));
        assertNull(map.idForChannel(null, null));
    }

    @Test
    void anEmptyListGivesAnEmptyMap() {
        StellarTunerChannelMap map = StellarTunerChannelMap.of(new ArrayList<>());

        assertTrue(map.isEmpty());
        assertEquals(0, map.size());
    }

    @Test
    void theMapSurvivesBeingSavedAndReadAgain() {
        StellarTunerChannelMap map = StellarTunerChannelMap.of(Arrays.asList(
                channel("8205", "c9256031-1123-f35f-4d49-1ba4d5379258", "90"),
                channel("gratefuldead", "aaaa1111-2222-3333-4444-555566667777", "340")));

        StellarTunerChannelMap read = StellarTunerChannelMap.fromText(map.toText());

        assertEquals(2, read.size());
        assertEquals("8205", read.idForGuid("c9256031-1123-f35f-4d49-1ba4d5379258"));
        assertEquals("gratefuldead", read.idForGuid("aaaa1111-2222-3333-4444-555566667777"));
        assertEquals("gratefuldead", read.idForNumber("340"));
    }

    @Test
    void aTextThatIsBrokenGivesAnEmptyMap() {
        StellarTunerChannelMap read = StellarTunerChannelMap.fromText("nothing\nuseful");

        assertTrue(read.isEmpty());
    }

    @Test
    void aTextThatIsNotThereGivesAnEmptyMap() {
        assertTrue(StellarTunerChannelMap.fromText(null).isEmpty());
        assertTrue(StellarTunerChannelMap.fromText("").isEmpty());
    }

    @Test
    void theNumberOfTheChannelIsKeptInTheSavedText() {
        StellarTunerChannelMap map = StellarTunerChannelMap.of(Arrays.asList(
                channel("8205", "guid-1", "90")));

        String text = map.toText();

        assertTrue(text.contains("guid-1"));
        assertTrue(text.contains("8205"));
        assertTrue(text.contains("90"));
        assertNotNull(StellarTunerChannelMap.fromText(text).idForNumber("90"));
    }
}
