package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The rules that find the format of a playlist.
 *
 * <p>The import has to know the format of the file before it can read it,
 * and the user can not be asked, because the name of a file says nothing
 * about its content. The rules are pinned down here.</p>
 */
class PlaylistFormatDetectorTest {

    @Test
    void aPlaylistWithTheM3uHeaderIsAnM3u() {
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1,Some Station\n"
                + "http://example.com/stream\n";

        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detect(playlist));
    }

    @Test
    void aPlainPlaylistWithoutTheHeaderIsAnM3u() {
        String playlist = "http://example.com/stream\n"
                + "http://example.com/other\n";

        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detect(playlist));
    }

    @Test
    void aTextWithOnlyCommentsIsUnknown() {
        // There is no header and no address in the text, so the format can
        // not be found.
        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detect("#a comment\n#another one\n"));
    }

    @Test
    void aPlsIsAPls() {
        String playlist = "[playlist]\n"
                + "NumberOfEntries=1\n"
                + "File1=http://example.com/stream\n"
                + "Title1=Some Station\n";

        assertEquals(PlaylistFormat.PLS, PlaylistFormatDetector.detect(playlist));
    }

    @Test
    void aPlsIsNotAnM3u() {
        // The entries of a PLS playlist hold an address, so a rule that looks
        // for addresses alone would read the file as an M3U playlist.
        String playlist = "[playlist]\n"
                + "File1=http://example.com/stream\n"
                + "Title1=Some Station\n";

        assertEquals(PlaylistFormat.PLS, PlaylistFormatDetector.detect(playlist));
    }

    @Test
    void aPlsWithAnAddressLineIsStillAPls() {
        // The section of the playlist is looked for before the addresses, so
        // a file with an address in it is still read as a PLS playlist.
        String playlist = "[playlist]\n"
                + "File1=http://example.com/stream\n"
                + "http://example.com/other\n";

        assertEquals(PlaylistFormat.PLS, PlaylistFormatDetector.detect(playlist));
    }

    @Test
    void theSectionOfAPlsIsNotCaseSensitive() {
        String playlist = "[PLAYLIST]\n"
                + "File1=http://example.com/stream\n";

        assertEquals(PlaylistFormat.PLS, PlaylistFormatDetector.detect(playlist));
    }

    @Test
    void anOpmlIsAnOpml() {
        String document = "<?xml version=\"1.0\"?>\n"
                + "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Station One\" xmlUrl=\"http://example.com/stream\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        assertEquals(PlaylistFormat.OPML, PlaylistFormatDetector.detect(document));
    }

    @Test
    void anOpmlWithoutTheDeclarationIsAnOpml() {
        String document = "<opml version=\"1.0\">\n"
                + "  <body>\n"
                + "    <outline text=\"Station One\" xmlUrl=\"http://example.com/stream\" />\n"
                + "  </body>\n"
                + "</opml>\n";

        assertEquals(PlaylistFormat.OPML, PlaylistFormatDetector.detect(document));
    }

    @Test
    void anXmlTextWithoutAnOutlineIsNotAnOpml() {
        // The outline is what makes the text a list of stations.
        String document = "<?xml version=\"1.0\"?>\n"
                + "<other>\n"
                + "  <body />\n"
                + "</other>\n";

        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detect(document));
    }

    @Test
    void aJsonArrayIsJson() {
        String list = "[{\"name\":\"Station One\",\"url\":\"http://example.com/stream\"}]";

        assertEquals(PlaylistFormat.JSON, PlaylistFormatDetector.detect(list));
    }

    @Test
    void aJsonObjectIsJson() {
        String list = "{\"stations\":[{\"name\":\"Station One\",\"url\":\"http://example.com/stream\"}]}";

        assertEquals(PlaylistFormat.JSON, PlaylistFormatDetector.detect(list));
    }

    @Test
    void anEmptyTextIsUnknown() {
        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detect(""));
        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detect("   \n  "));
    }

    @Test
    void aMissingTextIsUnknown() {
        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detect(null));
    }

    @Test
    void aTextWithAByteOrderMarkIsFound() {
        // Some editors write the byte order mark at the start of the file.
        String playlist = "\uFEFF#EXTM3U\n"
                + "http://example.com/stream\n";

        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detect(playlist));
    }

    @Test
    void aTextWithSpacesInFrontIsFound() {
        String playlist = "   \n"
                + "  #EXTM3U\n"
                + "  http://example.com/stream\n";

        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detect(playlist));
    }

    @Test
    void theNameOfTheFileIsOnlyUsedWhenTheContentSaysNothing() {
        String empty = "";

        // The content says nothing, so the name of the file breaks the tie.
        assertEquals(PlaylistFormat.PLS, PlaylistFormatDetector.detect(empty, "stations.pls"));
        // The content names its format, so the name of the file is not used.
        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detect("#EXTM3U\n", "stations.pls"));
    }

    @Test
    void theFormatIsFoundByTheNameOfTheFile() {
        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detectByFileName("stations.m3u"));
        assertEquals(PlaylistFormat.M3U, PlaylistFormatDetector.detectByFileName("stations.M3U8"));
        assertEquals(PlaylistFormat.PLS, PlaylistFormatDetector.detectByFileName("stations.pls"));
        assertEquals(PlaylistFormat.OPML, PlaylistFormatDetector.detectByFileName("stations.opml"));
        assertEquals(PlaylistFormat.JSON, PlaylistFormatDetector.detectByFileName("stations.json"));
    }

    @Test
    void anUnknownNameIsUnknown() {
        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detectByFileName("stations.txt"));
        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detectByFileName("stations"));
        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detectByFileName(""));
        assertEquals(PlaylistFormat.UNKNOWN, PlaylistFormatDetector.detectByFileName(null));
    }

    @Test
    void theKeyOfAFormatIsStable() {
        assertEquals("m3u", PlaylistFormat.M3U.getKey());
        assertEquals("pls", PlaylistFormat.PLS.getKey());
        assertEquals("opml", PlaylistFormat.OPML.getKey());
        assertEquals("json", PlaylistFormat.JSON.getKey());
        assertEquals("unknown", PlaylistFormat.UNKNOWN.getKey());
    }
}
