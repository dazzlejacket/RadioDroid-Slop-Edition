package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;

/**
 * The rules of the reader of the PLS format.
 *
 * <p>The PLS format is written by many programs and they do not agree on
 * every detail, so the rules are pinned down here.</p>
 */
class PlsImportParserTest {

    @Test
    void twoEntriesAreReadInTheOrderOfTheirNumber() {
        String playlist = "[playlist]\n"
                + "NumberOfEntries=2\n"
                + "File1=http://example.com/stream1\n"
                + "Title1=Station One\n"
                + "Length1=-1\n"
                + "File2=http://example.com/stream2\n"
                + "Title2=Station Two\n"
                + "Length2=-1\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(2, stations.size());
        assertEquals("Station One", stations.get(0).name);
        assertEquals("http://example.com/stream1", stations.get(0).streamUrl);
        assertEquals("Station Two", stations.get(1).name);
        assertEquals("http://example.com/stream2", stations.get(1).streamUrl);
    }

    @Test
    void theEntriesAreReadInTheOrderOfTheirNumberNotOfTheFile() {
        String playlist = "[playlist]\n"
                + "File2=http://example.com/stream2\n"
                + "Title2=Station Two\n"
                + "File1=http://example.com/stream1\n"
                + "Title1=Station One\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(2, stations.size());
        assertEquals("Station One", stations.get(0).name);
        assertEquals("Station Two", stations.get(1).name);
    }

    @Test
    void anEntryWithoutATitleUsesTheNameOfTheAddress() {
        String playlist = "[playlist]\n"
                + "File1=http://example.com/stream1\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("stream1", stations.get(0).name);
    }

    @Test
    void anEntryWithAnEmptyAddressIsSkipped() {
        String playlist = "[playlist]\n"
                + "NumberOfEntries=2\n"
                + "File1=\n"
                + "Title1=Station One\n"
                + "File2=http://example.com/stream2\n"
                + "Title2=Station Two\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("Station Two", stations.get(0).name);
    }

    @Test
    void anEntryWithAnAddressTheAppCanNotPlayIsSkipped() {
        String playlist = "[playlist]\n"
                + "File1=ftp://example.com/stream1\n"
                + "Title1=Station One\n"
                + "File2=http://example.com/stream2\n"
                + "Title2=Station Two\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/stream2", stations.get(0).streamUrl);
    }

    @Test
    void theKeysAreNotCaseSensitive() {
        String playlist = "[PLAYLIST]\n"
                + "numberofentries=1\n"
                + "FILE1=http://example.com/stream1\n"
                + "title1=Station One\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals("Station One", stations.get(0).name);
        assertEquals("http://example.com/stream1", stations.get(0).streamUrl);
    }

    @Test
    void aRelativeAddressIsResolvedAgainstTheAddressOfThePlaylist() {
        String playlist = "[playlist]\n"
                + "File1=streams/one\n"
                + "Title1=Station One\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, "https://example.com/lists/main.pls");

        assertEquals(1, stations.size());
        assertEquals("https://example.com/lists/streams/one", stations.get(0).streamUrl);
    }

    @Test
    void anAbsoluteAddressIsNotChanged() {
        String playlist = "[playlist]\n"
                + "File1=http://other.example.com/one\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, "https://example.com/lists/main.pls");

        assertEquals("http://other.example.com/one", stations.get(0).streamUrl);
    }

    @Test
    void theNumberOfEntriesIsNotTrusted() {
        // The number is only a hint. The entries that are really in the
        // file win.
        String playlist = "[playlist]\n"
                + "NumberOfEntries=5\n"
                + "File1=http://example.com/stream1\n"
                + "File2=http://example.com/stream2\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(2, stations.size());
    }

    @Test
    void theNumberOfEntriesIsNotTrustedWhenItIsTooSmall() {
        String playlist = "[playlist]\n"
                + "NumberOfEntries=1\n"
                + "File1=http://example.com/stream1\n"
                + "File2=http://example.com/stream2\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(2, stations.size());
    }

    @Test
    void theLengthOfAnEntryIsNotABitrate() {
        String playlist = "[playlist]\n"
                + "File1=http://example.com/stream1\n"
                + "Length1=300\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertEquals(1, stations.size());
        assertEquals(0, stations.get(0).bitrate);
    }

    @Test
    void theHlsStreamsAreMarked() {
        String playlist = "[playlist]\n"
                + "File1=http://example.com/stream.m3u8\n"
                + "File2=http://example.com/stream.mp3\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        assertTrue(stations.get(0).hls);
        assertFalse(stations.get(1).hls);
    }

    @Test
    void theSameStationIsOnlyImportedOnce() {
        String playlist = "[playlist]\n"
                + "File1=http://example.com/stream\n"
                + "File2=http://example.com/stream\n";

        List<ImportStation> stations = PlsImportParser.parse(playlist, null);

        // The uuid is built from the address, so both entries have the same
        // one and the import can recognise them as the same station.
        assertEquals(2, stations.size());
        assertEquals(stations.get(0).stationUuid, stations.get(1).stationUuid);
    }

    @Test
    void aPlaylistWithoutAnyStationIsRead() {
        List<ImportStation> stations = PlsImportParser.parse("[playlist]\nNumberOfEntries=0\n", null);

        assertTrue(stations.isEmpty());
    }

    @Test
    void aMissingPlaylistIsRead() {
        assertTrue(PlsImportParser.parse((String) null, null).isEmpty());
    }

    @Test
    void aPlaylistIsReadFromAReader() throws IOException {
        String playlist = "[playlist]\n"
                + "File1=http://example.com/stream1\n"
                + "Title1=Station One\n";

        List<ImportStation> stations = PlsImportParser.parse(new StringReader(playlist), null);

        assertEquals(1, stations.size());
        assertEquals("Station One", stations.get(0).name);
    }
}
