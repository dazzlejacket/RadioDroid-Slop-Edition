package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rules for the stations that were imported into the app.
 *
 * <p>An imported station is not known by the radio browser, so the app must
 * not ask the radio browser for its address. Otherwise the station would
 * never play.</p>
 */
class ImportedStationTest {

    @Test
    void theUuidOfAnImportedStationIsBuiltFromItsAddress() {
        String first = DataRadioStation.deriveImportedUuid("http://example.com/stream");
        String second = DataRadioStation.deriveImportedUuid("http://example.com/stream");

        assertEquals(first, second);
        assertFalse(first.isEmpty());
    }

    @Test
    void theUuidDoesNotDependOnTheWritingOfTheAddress() {
        String first = DataRadioStation.deriveImportedUuid("http://example.com/stream");
        String second = DataRadioStation.deriveImportedUuid("HTTP://Example.com/Stream");

        assertEquals(first, second);
    }

    @Test
    void differentAddressesGetDifferentUuids() {
        assertNotEquals(DataRadioStation.deriveImportedUuid("http://example.com/one"),
                DataRadioStation.deriveImportedUuid("http://example.com/two"));
    }

    @Test
    void anAddressWithoutOneGetsNoUuid() {
        assertEquals("", DataRadioStation.deriveImportedUuid(null));
        assertEquals("", DataRadioStation.deriveImportedUuid("   "));
    }

    @Test
    void aStationThatWasImportedIsRecognised() {
        DataRadioStation station = new DataRadioStation();
        station.StreamUrl = "http://example.com/stream";
        station.StationUuid = DataRadioStation.deriveImportedUuid(station.StreamUrl);

        assertTrue(station.isImported());
    }

    @Test
    void aStationOfTheRadioBrowserIsNotImported() {
        DataRadioStation station = new DataRadioStation();
        station.StreamUrl = "http://example.com/stream";
        station.StationUuid = "961c150a-0d16-11ec-8a3d-0a40c9a0e1c0";

        assertFalse(station.isImported());
    }

    @Test
    void theFlagCanBeSet() {
        DataRadioStation station = new DataRadioStation();
        station.StreamUrl = "http://example.com/stream";
        station.StationUuid = "961c150a-0d16-11ec-8a3d-0a40c9a0e1c0";

        station.setImported(true);

        assertTrue(station.isImported());
    }

    @Test
    void theFlagSurvivesTheJson() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "Some Station";
        station.StreamUrl = "http://example.com/stream";
        station.StationUuid = "961c150a-0d16-11ec-8a3d-0a40c9a0e1c0";
        station.setImported(true);

        String json = station.toJson().toString();

        assertTrue(json.contains("imported"));
    }
}
