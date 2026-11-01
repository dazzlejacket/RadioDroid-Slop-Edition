package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The reading of a playlist of any format.
 *
 * <p>The format is found by looking at the content of the playlist. The mark
 * that some editors put at the beginning of a file is not a part of the
 * playlist and must not be in the way.</p>
 */
class PlaylistParserTest {

    @Test void aMarkAtTheBeginningOfAFileIsNotAPartOfThePlaylist() {
        String mark = "\uFEFF";

        List<ImportStation> m3u = PlaylistParser.parse(
                mark + "#EXTM3U\nhttp://example.org/one.mp3\n", null);
        assertEquals(1, m3u.size());
        assertEquals("http://example.org/one.mp3", m3u.get(0).streamUrl);

        List<ImportStation> pls = PlaylistParser.parse(
                mark + "[playlist]\nFile1=http://example.org/one.mp3\n", null);
        assertEquals(1, pls.size());
        assertEquals("http://example.org/one.mp3", pls.get(0).streamUrl);

        List<ImportStation> opml = PlaylistParser.parse(
                mark + "<opml><body><outline type=\"radio\" "
                        + "xmlurl=\"http://example.org/one.mp3\"/></body></opml>", null);
        assertEquals(1, opml.size());
        assertEquals("http://example.org/one.mp3", opml.get(0).streamUrl);

        List<ImportStation> json = PlaylistParser.parse(
                mark + "[{\"name\":\"One\",\"url\":\"http://example.org/one.mp3\"}]", null);
        assertEquals(1, json.size());
        assertEquals("http://example.org/one.mp3", json.get(0).streamUrl);
    }

    @Test void theFormatIsFoundByTheContent() {
        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detect("#EXTM3U\nhttp://a/b\n", null));
        assertEquals(PlaylistFormat.PLS, PlaylistFormatDetector.detect("[playlist]\nFile1=http://a/b\n", null));
        assertEquals(PlaylistFormat.OPML, PlaylistFormatDetector.detect(
                "<opml><body><outline xmlurl=\"http://a/b\"/></body></opml>", null));
        assertEquals(PlaylistFormat.JSON, PlaylistFormatDetector.detect("[{\"url\":\"http://a/b\"}]", null));

        List<ImportStation> pls = PlaylistParser.parse("[playlist]\nFile1=http://a/b\n", null);
        assertEquals(1, pls.size());
        List<ImportStation> opml = PlaylistParser.parse(
                "<opml><body><outline xmlurl=\"http://a/b\"/></body></opml>", null);
        assertEquals(1, opml.size());
        List<ImportStation> json = PlaylistParser.parse("[{\"url\":\"http://a/b\"}]", null);
        assertEquals(1, json.size());
    }

    @Test void anEmptyPlaylistHasNoStations() {
        assertTrue(PlaylistParser.parse("", null).isEmpty());
        assertTrue(PlaylistParser.parse(null, null).isEmpty());
        assertTrue(PlaylistParser.parse("   ", null).isEmpty());
    }

    @Test void aTextThatIsNoPlaylistHasNoStations() {
        // A text that is not a playlist must not throw and must not make
        // stations out of the words.
        assertTrue(PlaylistParser.parse("this is not a playlist", null).isEmpty());
    }

    @Test void theAddressOfThePlaylistIsTheBaseOfARelativeAddress() {
        List<ImportStation> stations = PlaylistParser.parse(
                "#EXTM3U\none.mp3\n", "http://example.org/lists/list.m3u");
        assertEquals(1, stations.size());
        assertEquals("http://example.org/lists/one.mp3", stations.get(0).streamUrl);
    }

    @Test void aStationWithoutAStreamIsLeftOut() {
        List<ImportStation> stations = PlaylistParser.parse(
                "#EXTM3U\n#EXTINF:-1,Only a name\n", null);
        assertTrue(stations.isEmpty());
        assertFalse(stations.iterator().hasNext());
    }
}
