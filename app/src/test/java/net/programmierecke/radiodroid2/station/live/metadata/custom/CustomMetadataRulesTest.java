package net.programmierecke.radiodroid2.station.live.metadata.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

import org.junit.jupiter.api.Test;

class CustomMetadataRulesTest {

    private static StationMetadataConfig text(String artist, String title) {
        return new StationMetadataConfig(StationMetadataConfig.Mode.CUSTOM,
                StationMetadataConfig.Format.TEXT, "", artist, title);
    }

    @Test
    void textRegexNamedGroupsMapArtistAndTitle() throws Exception {
        CustomMetadataParser.Track track = CustomMetadataParser.parse(
                "LIVE: Grateful Dead - Morning Dew [now]",
                text("(?<artist>[A-Za-z ]+) - (?<title>[^\\[]+)", "(?<artist>[A-Za-z ]+) - (?<title>[^\\[]+)"));
        assertEquals("Grateful Dead", track.artist);
        assertEquals("Morning Dew", track.title);
    }

    @Test
    void jsonAndXmlCarryAlbumArtworkAndTimestamp() throws Exception {
        StationMetadataConfig json = new StationMetadataConfig(StationMetadataConfig.Mode.CUSTOM,
                StationMetadataConfig.Format.JSON, "", "$.song.artist", "$.song.title",
                "$.song.album", "$.song.cover", "$.song.started", 30, 120);
        CustomMetadataParser.Track track = CustomMetadataParser.parse(
                "{\"song\":{\"artist\":\"A\",\"title\":\"T (Remastered)\",\"album\":\"Al\","
                        + "\"cover\":\"https://img.example/c.jpg\",\"started\":\"2026-12-19T10:00:00Z\"}}",
                json, "application/json; charset=utf-8");
        assertEquals("A", track.artist);
        assertEquals("T", track.title);
        assertEquals("Al", track.album);
        assertEquals("https://img.example/c.jpg", track.artwork);
        assertEquals(1_797_674_400_000L, track.timestamp);

        StationMetadataConfig xml = new StationMetadataConfig(StationMetadataConfig.Mode.CUSTOM,
                StationMetadataConfig.Format.XML, "", "artist", "track.title");
        CustomMetadataParser.Track xmlTrack = CustomMetadataParser.parse(
                "<now xmlns:x=\"urn:x\"><artist>A</artist><track><title>X</title></track></now>",
                xml, "application/xml");
        assertEquals("A", xmlTrack.artist);
        assertEquals("X", xmlTrack.title);
    }

    @Test
    void badPayloadsAndContentTypesNeverInventASong() {
        StationMetadataConfig json = new StationMetadataConfig(StationMetadataConfig.Mode.CUSTOM,
                StationMetadataConfig.Format.JSON, "", "artist", "title");
        assertThrows(Exception.class, () -> CustomMetadataParser.parse("{bad", json, "application/json"));
        assertThrows(Exception.class, () -> CustomMetadataParser.parse(
                "{\"artist\":\"A\",\"title\":\"T\"}", json, "image/png"));
        assertThrows(Exception.class, () -> CustomMetadataParser.parse("{\"artist\":\"A\"}", json,
                "application/json"));
        assertThrows(Exception.class, () -> CustomMetadataParser.parse(
                "{\"artist\":\"A\",\"title\":\"T\"}" + " ".repeat(300 * 1024), json,
                "application/json"));
    }

    @Test
    void freshnessAndPublishGateRejectStaleCustomRecords() {
        long now = 1_700_000_000_000L;
        assertEquals(TrackFreshness.RECENT,
                CustomMetadataFreshness.classify(now - 10_000, 90, now));
        assertEquals(TrackFreshness.STALE,
                CustomMetadataFreshness.classify(now - 91_000, 90, now));
        assertEquals(TrackFreshness.STALE,
                CustomMetadataFreshness.classify(now + 60_000, 90, now));
        assertEquals(10_000L,
                CustomMetadataFreshness.publishLeaseMillis(now - 80_000, 90, now));

        NormalizedTrackMetadata recent = new NormalizedTrackMetadata.Builder()
                .stationName("Station").rawTitle("Song").rawArtist("Artist")
                .source(MetadataSource.CUSTOM_URL).freshness(TrackFreshness.RECENT).build();
        NormalizedTrackMetadata stale = new NormalizedTrackMetadata.Builder()
                .stationName("Station").rawTitle("Song").rawArtist("Artist")
                .source(MetadataSource.CUSTOM_URL).freshness(TrackFreshness.STALE).build();
        NormalizedTrackMetadata unknown = new NormalizedTrackMetadata.Builder()
                .stationName("Station").rawTitle("Song").rawArtist("Artist")
                .source(MetadataSource.CUSTOM_URL).freshness(TrackFreshness.UNKNOWN).build();
        assertTrue(recent.mayPublishSongTags());
        assertFalse(stale.mayPublishSongTags());
        assertFalse(unknown.mayPublishSongTags());
    }

    @Test
    void refreshIntervalIsClampedAndDefaultsAreBounded() {
        StationMetadataConfig fast = new StationMetadataConfig(StationMetadataConfig.Mode.CUSTOM,
                StationMetadataConfig.Format.JSON, "", "a", "t", "", "", "", 1, 1);
        assertEquals(15, fast.refreshSeconds);
        assertEquals(15, fast.maxAgeSeconds);
        StationMetadataConfig normal = new StationMetadataConfig(StationMetadataConfig.Mode.CUSTOM,
                StationMetadataConfig.Format.JSON, "", "a", "t");
        assertEquals(60, normal.refreshSeconds);
        assertEquals(90, normal.maxAgeSeconds);
    }
}
