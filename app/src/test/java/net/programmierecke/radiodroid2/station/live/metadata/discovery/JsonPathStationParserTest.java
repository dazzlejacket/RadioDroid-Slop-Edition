package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TimeZone;

class JsonPathStationParserTest {

    private static JSONObject config(String json) throws Exception {
        return new JSONObject(json);
    }

    @Test
    void readsDottedPathAndArrayIndexAndCleansDecorations() throws Exception {
        JSONObject config = config("{\"artistPath\":\"data.0.artist\",\"titlePath\":\"data.0.title\","
                + "\"albumPath\":\"data.0.album\",\"timestampPath\":\"data.0.played_at\","
                + "\"timezone\":\"UTC\",\"filters\":[\"Station ID\"]}");
        long now = 1_700_000_000_000L;
        String body = "{\"data\":[{\"artist\":\"  tUnE-yArDs  \","
                + "\"title\":\"Water Fountain (2014 Remastered) [Radio Edit]\","
                + "\"album\":\"Nikki Nack (Deluxe)\",\"played_at\":1699999940}]}";
        DiscoveryTrack track = JsonPathStationParser.parse(config, body, now);
        assertNotNull(track);
        assertEquals("tUnE-yArDs", track.artist);
        assertEquals("Water Fountain", track.title);
        assertEquals("Nikki Nack (Deluxe)", track.album);
        assertEquals(1_699_999_940_000L, track.stamp);
        assertTrue(track.fresh(now));
    }

    @Test
    void rejectsFilteredCommercialAndStaleRecords() throws Exception {
        long now = 1_700_000_000_000L;
        JSONObject config = config("{\"artistPath\":\"artist\",\"titlePath\":\"title\","
                + "\"filters\":[\"Sponsor\"]}");
        assertNull(JsonPathStationParser.parse(config,
                "{\"artist\":\"ACME\",\"title\":\"Sponsor message\"}", now));
        assertNull(JsonPathStationParser.parse(config,
                "{\"artist\":\"ACME\",\"title\":\"Commercial break\"}", now));
        assertNull(JsonPathStationParser.parse(config,
                "{\"artist\":\"\",\"title\":\"No artist\"}", now));
        assertNull(JsonPathStationParser.parse(config("{\"artistPath\":\"a\",\"titlePath\":\"t\","
                        + "\"timestampPath\":\"time\"}"),
                "{\"a\":\"A\",\"t\":\"T\",\"time\":\"2020-01-01T00:00:00Z\"}", now));
    }

    @Test
    void parsesIsoAndLocalTimestampsAndJsonStringWrappers() throws Exception {
        long stamp = JsonPathStationParser.parseTimestamp("2026-12-19T10:00:00Z", "UTC");
        assertEquals(1_797_674_400_000L, stamp);
        TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            assertEquals(1_797_674_400_000L,
                    JsonPathStationParser.parseTimestamp("2026-12-19 10:00:00", "UTC"));
        } finally {
            TimeZone.setDefault(previous);
        }
        JSONObject config = config("{\"artistPath\":\"artist_name\",\"titlePath\":\"song_name\","
                + "\"timestampPath\":\"last_played\",\"jsonString\":true}");
        long now = 1_700_000_000_000L;
        String wrapper = "static nowPlaying = {\"artist_name\":\"A\",\"song_name\":\"T\","
                + "\"last_played\":1699999999};";
        DiscoveryTrack track = JsonPathStationParser.parse(config, wrapper, now);
        assertNotNull(track);
        assertEquals("A", track.artist);
        assertEquals("T", track.title);
    }

    @Test
    void theBundledRegistryLoadsAndHasScalableExactAssociations() throws Exception {
        Path asset = Path.of("src/main/assets/metadata_sources.json");
        if (!Files.isRegularFile(asset)) asset = Path.of("app/src/main/assets/metadata_sources.json");
        String json = new String(Files.readAllBytes(asset), StandardCharsets.UTF_8);
        DiscoveryRegistry registry = new DiscoveryRegistry(json);
        JSONObject root = new JSONObject(json);
        assertTrue(root.getJSONArray("sources").length() >= 50,
                "the registry must cover many stations, not three hardcoded ones");
        DiscoveryRegistry.Entry bfffm = registry.find(
                okhttp3.HttpUrl.get("https://ais-sa2.cdnstream1.com/2053_128.mp3"), "");
        assertNotNull(bfffm);
        assertEquals("json-path", bfffm.kind);
        assertNotNull(bfffm.config);
        // An exact stream that is not in the registry resolves to null.
        assertNull(registry.find(okhttp3.HttpUrl.get("https://unknown.example/stream"), ""));
    }

    @Test
    void textCleanerKeepsSongIdentityAndRemovesFuel() {
        assertEquals("Song", ScrobbleTextCleaner.cleanTitle("Song (Remastered 2011)"));
        assertEquals("Song", ScrobbleTextCleaner.cleanTitle("Song - Radio Edit"));
        assertEquals("Don't Stop", ScrobbleTextCleaner.cleanTitle("Don\u2019t Stop"));
        assertEquals("Artist", ScrobbleTextCleaner.cleanArtist("Artist - Topic"));
        assertTrue(ScrobbleTextCleaner.isNonMusic("[Ad break]"));
        assertFalse(ScrobbleTextCleaner.isNonMusic("Stand by Me"));
    }
}
