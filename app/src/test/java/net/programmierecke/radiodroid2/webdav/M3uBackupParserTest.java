package net.programmierecke.radiodroid2.webdav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The parser of the extended M3U format that the app writes for its
 * favourites.
 */
class M3uBackupParserTest {

    private static final String EXAMPLE =
            "#EXTM3U\n"
                    + "#RADIOBROWSERUUID:11111111-1111-1111-1111-111111111111\n"
                    + "#EXTINF:-1,Radio Example\n"
                    + "http://example.org/stream\n"
                    + "\n"
                    + "#RADIOBROWSERUUID:22222222-2222-2222-2222-222222222222\n"
                    + "#EXTINF:-1,Another Station\n"
                    + "http://example.org/other\n";

    @Test
    void theStationsAreParsed() throws IOException {
        List<DataRadioStation> stations = M3uBackupParser.parse(EXAMPLE.getBytes(StandardCharsets.UTF_8));

        assertEquals(2, stations.size());
        assertEquals("Radio Example", stations.get(0).Name);
        assertEquals("http://example.org/stream", stations.get(0).StreamUrl);
        assertEquals("11111111-1111-1111-1111-111111111111", stations.get(0).StationUuid);
    }

    @Test
    void theOrderOfTheFileIsKept() throws IOException {
        List<DataRadioStation> stations = M3uBackupParser.parse(EXAMPLE.getBytes(StandardCharsets.UTF_8));

        assertEquals("Another Station", stations.get(1).Name);
        assertEquals("22222222-2222-2222-2222-222222222222", stations.get(1).StationUuid);
    }

    @Test
    void aStationWithoutAUuidIsStillParsed() throws IOException {
        List<DataRadioStation> stations = M3uBackupParser.parse(
                "#EXTM3U\n#EXTINF:-1,No Uuid\nhttp://example.org/stream\n"
                        .getBytes(StandardCharsets.UTF_8));

        assertEquals(1, stations.size());
        assertEquals("", stations.get(0).StationUuid);
        assertEquals("http://example.org/stream", stations.get(0).StreamUrl);
    }

    @Test
    void anEmptyDocumentYieldsNoStations() throws IOException {
        assertTrue(M3uBackupParser.parse("#EXTM3U\n".getBytes(StandardCharsets.UTF_8)).isEmpty());
        assertTrue(M3uBackupParser.parse(new byte[0]).isEmpty());
    }

    @Test
    void theNameFallsBackToTheUrl() throws IOException {
        List<DataRadioStation> stations = M3uBackupParser.parse(
                "http://example.org/stream\n".getBytes(StandardCharsets.UTF_8));

        assertEquals(1, stations.size());
        assertEquals("http://example.org/stream", stations.get(0).Name);
    }

    /**
     * A station of a backup has no genres.
     *
     * <p>The list of the genres is never nothing, because the row of a
     * station is drawn with it. A station without genres used to take the
     * screen of the folders down with it.</p>
     */
    @Test
    void aStationOfABackupHasAListOfGenres() throws IOException {
        List<DataRadioStation> stations = M3uBackupParser.parse(EXAMPLE.getBytes(StandardCharsets.UTF_8));

        assertNotNull(stations.get(0).TagsAll);
        assertEquals("", stations.get(0).TagsAll);
    }
}
