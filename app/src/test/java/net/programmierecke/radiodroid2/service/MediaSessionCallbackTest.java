package net.programmierecke.radiodroid2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the names that the user speaks in the car.
 */
class MediaSessionCallbackTest {

    @Test
    @DisplayName("The voice search residues are removed from the name")
    void voiceSearchResiduesAreRemoved() {
        assertEquals("BBC Radio 1", MediaSessionCallback.cleanVoiceQuery("BBC Radio 1 with RadioDroid"));
        assertEquals("BBC Radio 1", MediaSessionCallback.cleanVoiceQuery("  BBC Radio 1  "));
        assertEquals("", MediaSessionCallback.cleanVoiceQuery(null));
        assertEquals("", MediaSessionCallback.cleanVoiceQuery("   "));
        assertTrue(MediaSessionCallback.cleanVoiceQuery("Jazz").toLowerCase().contains("jazz"));
    }

    @Test
    @DisplayName("A name of the car that is not a station is refused")
    void nameOfTheCarThatIsNotAStationIsRefused() {
        // The car sends the identifier of the node, not the name of a
        // station. Such an identifier must not start a station.
        assertEquals(null, AutoBrowseIds.stationUuid(AutoBrowseIds.ROOT));
        assertEquals(null, AutoBrowseIds.stationUuid(AutoBrowseIds.more(
                AutoBrowseIds.page(AutoBrowseIds.TOP, 1))));
    }
}
