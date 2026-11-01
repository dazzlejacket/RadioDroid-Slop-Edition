package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The rules of the reader of the OPML format.
 *
 * <p>The format is used by the directories of podcasts. The rules are
 * pinned down here.</p>
 */
class OpmlImportParserTest {

    @Test
    void anOutlineWithAnAddressIsAStation() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline type=\"rss\" text=\"Station One\" title=\"Station One\""
                + " xmlUrl=\"http://example.com/stream1\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        ImportStation station = stations.get(0);
        assertEquals("Station One", station.name);
        assertEquals("http://example.com/stream1", station.streamUrl);
    }

    @Test
    void anOutlineWithTheAddressInTheOtherNameIsAStationToo() {
        // The directory of the radio writes the address as "xmlurl", but a
        // file of another program may write it as "url".
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline type=\"audio\" text=\"Station One\" title=\"Station One\""
                + " url=\"http://example.com/stream1\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/stream1", stations.get(0).streamUrl);
    }

    @Test
    void theAddressOfAnOutlineWithAnAmpersandIsReadWhole() {
        // A "&" in the address has to be written as "&amp;" in a document of
        // XML. The reader has to give the address back as it was written.
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline type=\"audio\" text=\"Station One\" title=\"Station One\""
                + " xmlUrl=\"http://example.com/stream1?a=1&amp;b=2\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/stream1?a=1&b=2", stations.get(0).streamUrl);
    }

    @Test
    void theGroupOfTheStationIsTheOutlineThatHoldsIt() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Jazz\" title=\"Jazz\">\n"
                + "      <outline type=\"rss\" text=\"Station One\" title=\"Station One\""
                + " xmlUrl=\"http://example.com/stream1\" />\n"
                + "    </outline>\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("Jazz", stations.get(0).group);
    }

    @Test
    void theGroupOfTheStationIsTheNearestOutlineThatHasAName() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Music\" title=\"Music\">\n"
                + "      <outline text=\"Jazz\" title=\"Jazz\">\n"
                + "        <outline text=\"Station One\" title=\"Station One\""
                + " xmlUrl=\"http://example.com/stream1\" />\n"
                + "      </outline>\n"
                + "    </outline>\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("Jazz", stations.get(0).group);
    }

    @Test
    void theStationIsNeverItsOwnGroup() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline type=\"rss\" text=\"Station One\" title=\"Station One\""
                + " xmlUrl=\"http://example.com/stream1\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("", stations.get(0).group);
    }

    @Test
    void theTitleIsPreferredOverTheText() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"The text\" title=\"The title\""
                + " xmlUrl=\"http://example.com/stream1\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("The title", stations.get(0).name);
    }

    @Test
    void theTextIsUsedWhenThereIsNoTitle() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"The text\" xmlUrl=\"http://example.com/stream1\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("The text", stations.get(0).name);
    }

    @Test
    void anOutlineWithoutAnAddressIsSkipped() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Just a group\" />\n"
                + "    <outline text=\"Station One\" xmlUrl=\"http://example.com/stream1\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("Station One", stations.get(0).name);
    }

    @Test
    void theAddressIsAlsoFoundWhenItIsWrittenInLowerCase() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Station One\" xmlurl=\"http://example.com/stream1\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/stream1", stations.get(0).streamUrl);
    }

    @Test
    void theImageAttributeBecomesTheLogo() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Station One\" xmlUrl=\"http://example.com/stream1\""
                + " image=\"http://example.com/logo.png\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/logo.png", stations.get(0).logoUrl);
    }

    @Test
    void theItunesImageAttributeBecomesTheLogo() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Station One\" xmlUrl=\"http://example.com/stream1\""
                + " itunes:image=\"http://example.com/logo.png\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(1, stations.size());
        assertEquals("http://example.com/logo.png", stations.get(0).logoUrl);
    }

    @Test
    void aRelativeAddressIsResolvedAgainstTheAddressOfThePlaylist() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Station One\" xmlUrl=\"streams/one\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, "https://example.com/lists/main.opml");

        assertEquals(1, stations.size());
        assertEquals("https://example.com/lists/streams/one", stations.get(0).streamUrl);
    }

    @Test
    void aBrokenDocumentGivesNoStations() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Station One\" xmlUrl=\"http://example.com/stream1\">\n"
                + "  </body>\n"
                + "</opml>\n";

        // A file that is not valid XML is not an OPML file. The import gets
        // no stations instead of an error.
        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertTrue(stations.isEmpty());
    }

    @Test
    void aTextThatIsNotXmlGivesNoStations() {
        assertTrue(OpmlImportParser.parse("this is not xml", null).isEmpty());
    }

    @Test
    void aMissingDocumentGivesNoStations() {
        assertTrue(OpmlImportParser.parse(null, null).isEmpty());
        assertTrue(OpmlImportParser.parse("", null).isEmpty());
    }

    @Test
    void everyStationHasItsOwnUuid() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Station One\" xmlUrl=\"http://example.com/stream1\" />\n"
                + "    <outline text=\"Station Two\" xmlUrl=\"http://example.com/stream2\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        List<ImportStation> stations = OpmlImportParser.parse(document, null);

        assertEquals(2, stations.size());
        assertTrue(stations.get(0).stationUuid.length() > 0);
        assertNotEquals(stations.get(0).stationUuid, stations.get(1).stationUuid);
    }
}
