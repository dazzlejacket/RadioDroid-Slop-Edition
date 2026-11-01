package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The rules of the reader of a JSON list of stations.
 *
 * <p>The list is the shape of the radio browser and the shape a backup of
 * the app uses. The rules are pinned down here.</p>
 */
class JsonStationParserTest {

    @Test
    void aFieldThatHoldsNothingIsNotTheWordNull() {
        // A field that holds nothing is the same as a field that is not
        // there. The word "null" must not end up in the name of the station.
        String list = "[{\"name\":null,\"title\":null,\"url\":\"http://example.com/stream1\","
                + "\"country\":null,\"language\":null,\"tags\":null,\"codec\":null}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(1, stations.size());
        ImportStation station = stations.get(0);
        assertNotEquals("null", station.name);
        assertEquals("http://example.com/stream1", station.streamUrl);
        assertEquals("", station.country);
        assertEquals("", station.language);
        assertEquals("", station.tags);
        assertEquals("", station.codec);
    }
    @Test
    void anArrayOfStationsIsRead() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\","
                + "\"homepage\":\"http://example.com\",\"favicon\":\"http://example.com/logo.png\","
                + "\"country\":\"Germany\",\"countrycode\":\"de\",\"language\":\"german\","
                + "\"tags\":\"pop\",\"bitrate\":128,\"codec\":\"MP3\",\"lastcheckok\":1,\"hls\":0}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(1, stations.size());
        ImportStation station = stations.get(0);
        assertEquals("Station One", station.name);
        assertEquals("http://example.com/stream1", station.streamUrl);
        assertEquals("http://example.com/logo.png", station.logoUrl);
        assertEquals("Germany", station.country);
        assertEquals("german", station.language);
        assertEquals("pop", station.tags);
        assertEquals(128, station.bitrate);
        assertEquals("MP3", station.codec);
        assertFalse(station.hls);
    }

    @Test
    void anObjectWithAStationsFieldIsRead() {
        String list = "{\"stations\":[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\"}]}";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(1, stations.size());
        assertEquals("Station One", stations.get(0).name);
    }

    @Test
    void anObjectWithADataFieldIsRead() {
        String list = "{\"data\":[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\"}]}";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(1, stations.size());
        assertEquals("Station One", stations.get(0).name);
    }

    @Test
    void anObjectWithAnItemsFieldIsRead() {
        String list = "{\"items\":[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\"}]}";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(1, stations.size());
        assertEquals("Station One", stations.get(0).name);
    }

    @Test
    void theNameIsReadFromTheTitleWhenThereIsNoName() {
        String list = "[{\"title\":\"Station One\",\"url\":\"http://example.com/stream1\"}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals("Station One", stations.get(0).name);
    }

    @Test
    void theAddressIsReadFromTheStreamUrlWhenThereIsNoUrl() {
        String list = "[{\"name\":\"Station One\",\"stream_url\":\"http://example.com/stream1\"}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/stream1", stations.get(0).streamUrl);
    }

    @Test
    void theGenresOfAListAreJoinedWithAComma() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\","
                + "\"tags\":[\"pop\",\"rock\"]}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals("pop,rock", stations.get(0).tags);
    }

    @Test
    void theGenresOfATextAreKept() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\","
                + "\"tags\":\"pop,rock\"}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals("pop,rock", stations.get(0).tags);
    }

    @Test
    void anEntryWithoutAnAddressIsSkipped() {
        String list = "[{\"name\":\"Station One\"},"
                + "{\"name\":\"Station Two\",\"url\":\"http://example.com/stream2\"}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(1, stations.size());
        assertEquals("Station Two", stations.get(0).name);
    }

    @Test
    void anEntryWithAnAddressTheAppCanNotPlayIsSkipped() {
        String list = "[{\"name\":\"Station One\",\"url\":\"ftp://example.com/stream1\"}]";

        assertTrue(JsonStationParser.parse(list, null).isEmpty());
    }

    @Test
    void aRelativeAddressIsResolvedAgainstTheAddressOfTheList() {
        String list = "[{\"name\":\"Station One\",\"url\":\"streams/one\"}]";

        List<ImportStation> stations = JsonStationParser.parse(list, "https://example.com/lists/stations.json");

        assertEquals(1, stations.size());
        assertEquals("https://example.com/lists/streams/one", stations.get(0).streamUrl);
    }

    @Test
    void theIdentifierOfTheRadioBrowserIsNotTheUuidOfTheStation() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\","
                + "\"stationuuid\":\"abc-123\"}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(1, stations.size());
        ImportStation station = stations.get(0);
        assertEquals("abc-123", station.radioBrowserUuid);
        // The uuid of the station in the app is built from the address of
        // the stream, so the station is not imported twice.
        assertNotEquals("abc-123", station.stationUuid);
        assertEquals(DataRadioStation.deriveImportedUuid("http://example.com/stream1"), station.stationUuid);
    }

    @Test
    void theUuidOfTheStationIsTheSameEveryTime() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\","
                + "\"stationuuid\":\"abc-123\"}]";

        List<ImportStation> first = JsonStationParser.parse(list, null);
        List<ImportStation> second = JsonStationParser.parse(list, null);

        assertEquals(first.get(0).stationUuid, second.get(0).stationUuid);
        assertNotEquals(first.get(0).radioBrowserUuid, first.get(0).stationUuid);
    }

    @Test
    void theIdentifierOfTheRadioBrowserIsAlsoReadFromTheOtherNames() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\","
                + "\"stationUuid\":\"abc-123\"}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals("abc-123", stations.get(0).radioBrowserUuid);
    }

    @Test
    void theBitrateAndTheHlsFlagAreReadAsNumbers() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\","
                + "\"bitrate\":320,\"hls\":1}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals(320, stations.get(0).bitrate);
        assertTrue(stations.get(0).hls);
    }

    @Test
    void theCodeOfTheCountryIsUsedWhenThereIsNoName() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream1\","
                + "\"countrycode\":\"de\"}]";

        List<ImportStation> stations = JsonStationParser.parse(list, null);

        assertEquals("de", stations.get(0).country);
    }

    @Test
    void aTextThatIsNotJsonGivesNoStations() {
        assertTrue(JsonStationParser.parse("this is not json", null).isEmpty());
    }

    @Test
    void aMissingListGivesNoStations() {
        assertTrue(JsonStationParser.parse(null, null).isEmpty());
        assertTrue(JsonStationParser.parse("", null).isEmpty());
    }
}
