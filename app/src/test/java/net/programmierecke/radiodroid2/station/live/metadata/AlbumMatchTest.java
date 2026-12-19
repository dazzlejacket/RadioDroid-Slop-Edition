package net.programmierecke.radiodroid2.station.live.metadata;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AlbumMatchTest {
    private static final String BLUE = "a440bd89-09a3-31b3-aed0-6b8a1a0b7b02";
    private static final String OTHER = "e9126d93-5480-4ebb-b456-4158300a7964";

    @Test void coalescesEditionsAndPreservesArtistAndVersionBoundaries() throws Exception {
        JSONObject blue = release(BLUE, "Blue");
        JSONObject results = catalog("Joni Mitchell", "A Case of You", blue, blue);
        TrackMetadataSearcher.Cover cover = AlbumMatch.musicBrainz(results,
                "Joni Mitchell", "A Case Of You", "");
        assertEquals("Blue", cover.album);
        assertEquals("https://coverartarchive.org/release-group/" + BLUE + "/front-500", cover.url);
        assertNull(AlbumMatch.musicBrainz(results, "James Blake", "A Case Of You", ""));
        assertNull(AlbumMatch.musicBrainz(results, "Joni Mitchell", "A Case Of You (Live)", ""));
    }

    @Test void requiresAnAlbumHintWhenReleaseGroupsDisagree() throws Exception {
        JSONObject results = catalog("Joni Mitchell", "A Case of You",
                release(BLUE, "Blue"), release(OTHER, "Another Release"));
        assertSame(TrackMetadataSearcher.Cover.AMBIGUOUS,
                AlbumMatch.musicBrainz(results, "Joni Mitchell", "A Case of You", ""));
        assertEquals("Blue", AlbumMatch.musicBrainz(results, "Joni Mitchell", "A Case of You", "Blue").album);
        assertNull(AlbumMatch.musicBrainz(results, "Joni Mitchell", "A Case of You", "Unknown Release"));
    }

    @Test void cleansEditionLabelsAndRetainsSongVersionsAndRealTitles() {
        assertEquals("A Case of You", AlbumMatch.cleanTitle("A Case of You - 2021 Remaster"));
        assertEquals("A Case of You", AlbumMatch.cleanTitle("A Case of You (Album Version)"));
        assertEquals("A Case of You (Live)", AlbumMatch.cleanTitle("A Case of You (Live)"));
        assertEquals("Remastered", AlbumMatch.cleanTitle("Remastered"));
    }

    @Test void commercialMarkersCannotBecomeEvents() {
        NormalizedTrackMetadata ad = TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationName("KEXP").rawTitle("[Commercial Break]").source(MetadataSource.STREAM));
        assertFalse(ad.shouldRecordEvent(true));
        NormalizedTrackMetadata title = TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationName("KEXP").rawArtist("Artist").rawTitle("Commercial Break Blues")
                .source(MetadataSource.STREAM_ID3));
        assertTrue(title.shouldRecordEvent(true));
    }

    private static JSONObject catalog(String artist, String title, JSONObject... releases) throws Exception {
        JSONObject song = new JSONObject().put("title", title)
                .put("artist-credit", new JSONArray().put(new JSONObject().put("name", artist)))
                .put("releases", new JSONArray(java.util.Arrays.asList(releases)));
        return new JSONObject().put("count", 1).put("recordings", new JSONArray().put(song));
    }

    private static JSONObject release(String id, String title) throws Exception {
        return new JSONObject().put("status", "Official").put("title", title)
                .put("release-group", new JSONObject().put("id", id).put("title", title)
                        .put("primary-type", "Album").put("secondary-types", new JSONArray()));
    }
}
