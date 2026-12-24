package net.programmierecke.radiodroid2.station.live.metadata;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.List;

import okhttp3.OkHttpClient;

import static org.junit.jupiter.api.Assertions.*;

class AlbumArtMultiSourceTest {
    private static final String STUDIO_ID = "a440bd89-09a3-31b3-aed0-6b8a1a0b7b02";
    private static final String COMP_ID = "e9126d93-5480-4ebb-b456-4158300a7964";

    @Test
    void musicBrainzCandidatesRanksStudioAlbumBeforeCompilationEvenWhenCountExceedsPage() throws Exception {
        JSONObject comp = new JSONObject().put("status", "Official").put("title", "Greatest Hits").put("date", "1996")
                .put("release-group", new JSONObject().put("id", COMP_ID).put("title", "Greatest Hits")
                        .put("primary-type", "Album").put("secondary-types", new JSONArray().put("Compilation")));
        JSONObject studio = new JSONObject().put("status", "Official").put("title", "Blue").put("date", "1971-06-22")
                .put("release-group", new JSONObject().put("id", STUDIO_ID).put("title", "Blue")
                        .put("primary-type", "Album").put("secondary-types", new JSONArray()));
        JSONObject rec = new JSONObject().put("title", "A Case of You")
                .put("artist-credit", new JSONArray().put(new JSONObject().put("name", "Joni Mitchell")))
                .put("releases", new JSONArray().put(comp).put(studio));
        JSONObject doc = new JSONObject().put("count", 120).put("recordings", new JSONArray().put(rec));

        List<TrackMetadataSearcher.Cover> ranked = AlbumMatch.musicBrainzCandidates(
                doc, "Joni Mitchell", "A Case of You", "");
        assertEquals(2, ranked.size());
        assertEquals("Blue", ranked.get(0).album);
        assertEquals("MusicBrainz", ranked.get(0).source);
        assertEquals("https://coverartarchive.org/release-group/" + STUDIO_ID + "/front-500", ranked.get(0).url);
    }

    @Test
    void itunesParserRequiresExactMatchAndUpgradesResolution() throws Exception {
        JSONObject wrong = new JSONObject()
                .put("artistName", "Other Artist")
                .put("trackName", "Dreams")
                .put("collectionName", "Wrong Album")
                .put("artworkUrl100", "https://is1-ssl.mzstatic.com/image/thumb/x/100x100bb.jpg");
        JSONObject right = new JSONObject()
                .put("artistName", "Fleetwood Mac")
                .put("trackName", "Dreams - 2004 Remaster")
                .put("collectionName", "Rumours")
                .put("artworkUrl100", "https://is1-ssl.mzstatic.com/image/thumb/y/100x100bb.jpg");
        JSONObject doc = new JSONObject().put("results", new JSONArray().put(wrong).put(right));

        TrackMetadataSearcher.Cover cover = AlbumMatch.itunes(doc, "Fleetwood Mac", "Dreams", "");
        assertNotNull(cover);
        assertEquals("Rumours", cover.album);
        assertEquals("iTunes", cover.source);
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/y/600x600bb.jpg", cover.url);
        assertNull(AlbumMatch.itunes(doc, "Fleetwood Mac", "Unknown Song", ""));
    }

    @Test
    void regressionJeriSouthernTwoferAndSyntaxSoundtrackAndSiZentnerEnsemble() throws Exception {
        // Jeri Southern: twofer "You Better Go Now / When Your Heart's on Fire" is secondary
        assertTrue(AlbumMatch.isSecondaryAlbumTitle("You Better Go Now / When Your Heart\u2019s on Fire"));
        assertFalse(AlbumMatch.isSecondaryAlbumTitle("When Your Heart's On Fire"));

        // Syntax - Bliss: prefer studio album "Meccano Mind" over "The Invisible (Original Soundtrack)"
        JSONObject ost = new JSONObject()
                .put("artistName", "Syntax")
                .put("trackName", "Bliss")
                .put("collectionName", "The Invisible (Original Soundtrack)")
                .put("collectionArtistName", "Various Artists")
                .put("artworkUrl100", "https://is1-ssl.mzstatic.com/image/thumb/ost/100x100bb.jpg");
        JSONObject studio = new JSONObject()
                .put("artistName", "Syntax")
                .put("trackName", "Bliss")
                .put("collectionName", "Meccano Mind")
                .put("collectionArtistName", "Syntax")
                .put("artworkUrl100", "https://is1-ssl.mzstatic.com/image/thumb/mm/100x100bb.jpg");
        JSONObject syntaxDoc = new JSONObject().put("results", new JSONArray().put(ost).put(studio));
        TrackMetadataSearcher.Cover syntaxCover = AlbumMatch.itunes(syntaxDoc, "Syntax", "Bliss", "");
        assertNotNull(syntaxCover);
        assertEquals("Meccano Mind", syntaxCover.album);

        // Si Zentner & His Dance Band - Mr. Sandman: matches base artist "Si Zentner"
        JSONObject zentner = new JSONObject()
                .put("artistName", "Si Zentner")
                .put("trackName", "Mr. Sandman")
                .put("collectionName", "High Noon Cha Cha Cha")
                .put("artworkUrl100", "https://is1-ssl.mzstatic.com/image/thumb/sz/100x100bb.jpg");
        JSONObject zentnerDoc = new JSONObject().put("results", new JSONArray().put(zentner));
        TrackMetadataSearcher.Cover zentnerCover = AlbumMatch.itunes(
                zentnerDoc, "Si Zentner & His Dance Band", "Mr. Sandman", "");
        assertNotNull(zentnerCover);
        assertEquals("High Noon Cha Cha Cha", zentnerCover.album);
        assertFalse(AlbumMatch.sameArtistForTrack("Joni Mitchell", "James Blake"));
    }

    @Test
    void saveDataModePreservesCachedOnlyAndClearCacheEmptiesIndex(@TempDir File tempDir) {
        TrackMetadataSearcher searcher = new TrackMetadataSearcher(new OkHttpClient(), tempDir);
        assertNull(searcher.findCachedOnly("Fleetwood Mac", "Dreams", ""));
        assertEquals(0L, searcher.getIndexCacheSizeBytes());
        searcher.clearCache();
        assertEquals(0L, searcher.getIndexCacheSizeBytes());
    }
}
