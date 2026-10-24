package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the Last.fm metadata searcher.
 */
class LfmMetadataSearcherTest {

    @Test
    @DisplayName("A clear text artwork url is upgraded to https")
    void clearTextArtworkIsUpgraded() {
        assertEquals("https://lastfm.freetls.fastly.net/i/u/300x300.png",
                LfmMetadataSearcher.toHttps("http://lastfm.freetls.fastly.net/i/u/300x300.png"));
    }

    @Test
    @DisplayName("An artwork url that already uses https is kept")
    void secureArtworkIsKept() {
        assertEquals("https://lastfm.freetls.fastly.net/i/u/300x300.png",
                LfmMetadataSearcher.toHttps("https://lastfm.freetls.fastly.net/i/u/300x300.png"));
    }

    @Test
    @DisplayName("A url without a scheme is not touched")
    void otherUrlsAreNotTouched() {
        assertEquals("//example.org/art.png", LfmMetadataSearcher.toHttps("//example.org/art.png"));
        assertEquals("ftp://example.org/art.png", LfmMetadataSearcher.toHttps("ftp://example.org/art.png"));
        assertNull(LfmMetadataSearcher.toHttps(null));
    }
}
