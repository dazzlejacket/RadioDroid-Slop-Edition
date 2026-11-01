package net.programmierecke.radiodroid2.station.add;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.Test;

/**
 * The station that the user adds by hand.
 */
class ManualStationWriterTest {

    @Test void theStationOfTheUserIsAFavouriteAndNoImportedStation() {
        DataRadioStation station = ManualStationWriter.stationOf(
                new StreamCandidate("http://example.org/live.mp3", StreamCandidate.Origin.PAGE,
                        "", "http://example.org", "audio/mpeg"), "My Station");

        assertEquals("My Station", station.Name);
        assertEquals("http://example.org/live.mp3", station.StreamUrl);
        assertFalse(station.isImported());
    }

    @Test void theNameOfTheUserIsUsedWhenTheNameIsGiven() {
        DataRadioStation station = ManualStationWriter.stationOf(
                new StreamCandidate("http://example.org/fip-midfi.mp3", StreamCandidate.Origin.PAGE,
                        "Fip", "http://example.org", "audio/mpeg"), "  ");
        assertEquals("Fip", station.Name);
    }

    @Test void theNameIsTakenOutOfTheAddressWhenThereIsNone() {
        DataRadioStation station = ManualStationWriter.stationOf(
                new StreamCandidate("http://example.org/fip-midfi.mp3", StreamCandidate.Origin.PAGE,
                        "", "", "audio/mpeg"), "");
        assertEquals("fip midfi", station.Name);
    }

    @Test void theIdentityOfTheStationIsItsStream() {
        String one = ManualStationWriter.uuidOf("http://example.org/live.mp3");
        String two = ManualStationWriter.uuidOf("HTTP://Example.org/live.mp3");
        assertEquals(one, two);
        assertNotEquals(one, ManualStationWriter.uuidOf("http://example.org/other.mp3"));
        assertEquals("", ManualStationWriter.uuidOf(null));
        assertEquals("", ManualStationWriter.uuidOf("  "));
    }

    @Test void aStationWithoutAStreamIsNotWritten() {
        assertNull(ManualStationWriter.stationOf(null, "Name"));
        assertNull(ManualStationWriter.stationOf(
                new StreamCandidate("  ", StreamCandidate.Origin.PAGE, "", "", ""), "Name"));
    }

    @Test void theNameIsReadOutOfTheAddress() {
        assertEquals("fip midfi", ManualStationWriter.nameFromUrl("http://example.org/fip-midfi.mp3"));
        assertEquals("radio one", ManualStationWriter.nameFromUrl("http://example.org/radio_one.mp3?x=1"));
        assertEquals("http://example.org/", ManualStationWriter.nameFromUrl("http://example.org/"));
    }

    @Test void theIdentityOfTheStationIsNotTheIdentityOfAnImportedStation() {
        // The station of the user has its own identity, so that it is not an
        // imported station. The app holds one station and not two, because it
        // looks for the station by its stream as well.
        String manual = ManualStationWriter.uuidOf("http://example.org/live.mp3");
        String imported = DataRadioStation.deriveImportedUuid("http://example.org/live.mp3");
        assertNotEquals(manual, imported);
        assertTrue(manual.length() > 0);
    }
}
