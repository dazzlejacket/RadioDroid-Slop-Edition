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
        assertEquals(stamp + 12, JsonPathStationParser.parseTimestamp("2026-12-19 10:00:00.012+00:00", "UTC"));
        assertEquals(stamp, JsonPathStationParser.parseTimestamp("2026-12-19T05:00:00-0500", "UTC"));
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
    void onlyConfiguredConnectorAcceptsJsonWithHtmlMimeType() throws Exception {
        DiscoveryRegistry registry = new DiscoveryRegistry(DiscoveryRegistryTest.asset());
        okhttp3.HttpUrl stream = okhttp3.HttpUrl.get(
                "https://playerservices.streamtheworld.com/api/livestream-redirect/KCSNFMAAC.aac");
        DiscoveryRegistry.Entry entry = registry.find(stream, "");
        assertNotNull(entry);
        String json = new JSONObject()
                .put("artist", "New Constellations")
                .put("title", "Hot Blooded")
                .put("image_src", "https://example.org/cover.jpg")
                .toString();
        long now = 1_797_674_400_000L;
        DiscoveryTrack track = DiscoveryParsers.parse(entry.kind, "text/html; charset=utf-8",
                json, stream, entry.identity, now, entry.config);
        assertNotNull(track);
        assertEquals("Hot Blooded", track.title);
        assertEquals("https://example.org/cover.jpg", track.artworkUrl);
        assertNull(DiscoveryParsers.parse(entry.kind, "text/html", "<html>" + json + "</html>",
                stream, entry.identity, now, entry.config));
        JSONObject generic = new JSONObject(entry.config.toString());
        generic.remove("jsonLabeledHtml");
        assertNull(DiscoveryParsers.parse(entry.kind, "text/html", json, stream, entry.identity, now, generic));
    }

    @Test
    void readsTheRegisteredWhsnXmlWithMatchingStationAndFreshTimestamp() throws Exception {
        okhttp3.HttpUrl stream = okhttp3.HttpUrl.get("https://ice7.securenetsystems.net/WHSN");
        DiscoveryRegistry.Entry entry = new DiscoveryRegistry(DiscoveryRegistryTest.asset()).find(stream, "");
        assertNotNull(entry);
        String xml = "<playlist><stationCallSign>WHSN</stationCallSign><programType>PGM</programType>"
                + "<mediaType>AUD</mediaType><title>Window</title><artist>Foo Fighters</artist>"
                + "<programStartTS>19 Dec 2026 23:19:49</programStartTS></playlist>";
        long now = java.time.Instant.parse("2026-12-19T23:22:07Z").toEpochMilli();
        DiscoveryTrack song = DiscoveryParsers.parse(entry.kind, "text/xml", xml, stream, entry.identity, now);
        assertNotNull(song);
        assertEquals("Window", song.title);
        assertEquals(java.time.Instant.parse("2026-12-19T23:19:49Z").toEpochMilli(), song.stamp);
        assertNull(DiscoveryParsers.parse(entry.kind, "text/xml", xml.replace("WHSN", "WRFL"),
                stream, entry.identity, now));
        assertNull(DiscoveryParsers.parse(entry.kind, "text/xml", xml, stream, entry.identity, now + 360_000));
    }

    @Test
    void zeroLengthDuplicateFieldsAreRejectedButAnEponymousSongIsKept() throws Exception {
        JSONObject config = new JSONObject().put("artistPath", "artist").put("titlePath", "title")
                .put("durationPath", "duration");
        JSONObject record = new JSONObject().put("artist", "Example").put("title", "Example");
        assertNull(JsonPathStationParser.parse(config, record.put("duration", "0.0").toString(), 0));
        assertNotNull(JsonPathStationParser.parse(config, record.put("duration", 190).toString(), 0));
        record.remove("duration");
        assertNotNull(JsonPathStationParser.parse(config, record.toString(), 0));
    }

    @Test
    void parsesScientificAndDecimalEpochTimestampsFromJson() throws Exception {
        JSONObject config = config("{\"artistPath\":\"artist\",\"titlePath\":\"title\","
                + "\"timestampPath\":\"played_at\"}");
        long now = 1_700_000_000_000L;
        String body = "{\"artist\":\"A\",\"title\":\"T\",\"played_at\":1699999999.0}";
        DiscoveryTrack track = JsonPathStationParser.parse(config, body, now);
        assertNotNull(track);
        assertEquals(1_699_999_999_000L, track.stamp);
        assertEquals(1_699_999_999_000L,
                JsonPathStationParser.parseTimestamp("1.699999999E9", "UTC"));
        assertTrue(track.fresh(now));
    }

    @Test
    void longSongsStayFreshPastSixMinutesButNotPastTheirLease() throws Exception {
        JSONObject config = config("{\"artistPath\":\"artist\",\"titlePath\":\"title\","
                + "\"timestampPath\":\"start\",\"durationPath\":\"duration\",\"timezone\":\"UTC\"}");
        long start = 1_700_000_000_000L;
        String song = "{\"artist\":\"A\",\"title\":\"Long Song\","
                + "\"start\":\"2023-11-14T22:13:20Z\",\"duration\":600}";
        assertNotNull(JsonPathStationParser.parse(config, song, start + 8 * 60_000L));
        assertNull(JsonPathStationParser.parse(config, song, start + 10 * 60_000L + 1));
        String longer = song.replace("\"duration\":600", "\"duration\":900");
        assertNotNull(JsonPathStationParser.parse(config, longer, start + 12 * 60_000L));
        assertNull(JsonPathStationParser.parse(config, longer, start + 15 * 60_000L + 1));
        String mix = song.replace("\"duration\":600", "\"duration\":3513");
        assertNotNull(JsonPathStationParser.parse(config, mix, start + 35 * 60_000L));
        assertNull(JsonPathStationParser.parse(config, mix, start + 3_514_000L));
    }

    @Test
    void bundledChmaMappingReadsCurrentNowPlayingNotRecentHistory() throws Exception {
        Path asset = Path.of("src/main/assets/metadata_sources.json");
        if (!Files.isRegularFile(asset)) asset = Path.of("app/src/main/assets/metadata_sources.json");
        DiscoveryRegistry registry = new DiscoveryRegistry(
                new String(Files.readAllBytes(asset), StandardCharsets.UTF_8));
        okhttp3.HttpUrl stream = okhttp3.HttpUrl.get("https://securestreams6.autopo.st:2111/");
        DiscoveryRegistry.Entry entry = registry.find(stream, "");
        assertNotNull(entry);
        assertEquals("scrobbleradio-chma", entry.id);
        long now = java.time.Instant.parse("2026-12-20T00:22:00Z").toEpochMilli();
        String body = "{\"body\":{\"now_playing\":{\"title\":\"Winter Wonderland\","
                + "\"artist\":\"Laufey\",\"startDate\":\"2026-12-20T00:20:40.000Z\"},"
                + "\"recently_played\":[{\"title\":\"Christmas In Hollis\",\"artist\":\"RUN DMC\","
                + "\"startDate\":\"2026-12-20T00:10:00.000Z\"}]}}";
        DiscoveryTrack track = DiscoveryParsers.parse(entry.kind, "application/json", body,
                stream, entry.identity, now, entry.config);
        assertNotNull(track);
        assertEquals("Winter Wonderland", track.title);
        assertEquals("Laufey", track.artist);
    }

    @Test
    void radioParadiseCountdownMakesAnUndatedCurrentSongPublishableWithoutInventingItsStart() throws Exception {
        long now = 1_797_000_000_000L;
        JSONObject config = config("{\"artistPath\":\"artist\",\"titlePath\":\"title\","
                + "\"albumPath\":\"album\",\"artworkPath\":\"cover\",\"remainingPath\":\"time\"}");
        DiscoveryTrack track = JsonPathStationParser.parse(config,
                "{\"time\":138,\"artist\":\"Blonde Redhead\",\"title\":\"Blood Spilled\","
                        + "\"album\":\"Blood Spilled\",\"cover\":\"https://img.radioparadise.com/covers/l/32574.jpg\"}",
                now);

        assertNotNull(track);
        assertEquals(0, track.stamp, "the countdown is not a fabricated song-start timestamp");
        assertEquals(net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness.RECENT,
                track.freshnessAt(now));
        assertTrue(track.mayBeShownAsNowPlaying(now, now - 120_000));
        assertEquals(net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness.RECENT,
                track.freshnessAt(now + 137_000));
        assertEquals(net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness.STALE,
                track.freshnessAt(now + 139_000));
        assertFalse(track.mayBeShownAsNowPlaying(now + 139_000, now));
    }

    @Test
    void bundledIberoEntryReadsItsStationOwnedSpanishPlaylist() throws Exception {
        Path asset = Path.of("src/main/assets/metadata_sources.json");
        if (!Files.isRegularFile(asset)) asset = Path.of("app/src/main/assets/metadata_sources.json");
        DiscoveryRegistry registry = new DiscoveryRegistry(
                new String(Files.readAllBytes(asset), StandardCharsets.UTF_8));
        for (String stream : new String[] {
                "http://noasrv.caster.fm:10182/stream",
                "https://noasrv.caster.fm:10182/live"}) {
            DiscoveryRegistry.Entry entry = registry.find(okhttp3.HttpUrl.get(stream), "");
            assertNotNull(entry, stream);
            assertEquals("ibero909", entry.id);
        }
        DiscoveryRegistry.Entry entry = registry.find(
                okhttp3.HttpUrl.get("http://noasrv.caster.fm:10182/stream"), "");
        long start = java.time.ZonedDateTime.of(2026, 12, 29, 16, 0, 0, 0,
                java.time.ZoneId.of("America/Mexico_City")).toInstant().toEpochMilli();
        String body = "{\"success\":true,\"data\":[{\"cancion\":\"LOS MUEBLES DE ACAPULCO\","
                + "\"artista\":\"PASTE RABIOSO\",\"fecha\":\"12/29/2026 16:00:00\"}]}";
        DiscoveryTrack track = JsonPathStationParser.parse(entry.config, body, start + 60_000);
        assertNotNull(track);
        assertEquals("PASTE RABIOSO", track.artist);
        assertEquals("LOS MUEBLES DE ACAPULCO", track.title);
        assertEquals(start, track.stamp);
        assertTrue(track.fresh(start + 60_000));
        assertNull(JsonPathStationParser.parse(entry.config, body, start + 11 * 60_000L),
                "a frozen Ibero playlist must not be published as now playing");
    }

    @Test
    void bundledRadioParadiseEntriesUseTheCountdownAndMatchFlacVariants() throws Exception {
        Path asset = Path.of("src/main/assets/metadata_sources.json");
        if (!Files.isRegularFile(asset)) asset = Path.of("app/src/main/assets/metadata_sources.json");
        DiscoveryRegistry registry = new DiscoveryRegistry(
                new String(Files.readAllBytes(asset), StandardCharsets.UTF_8));
        for (String stream : new String[] {
                "https://stream.radioparadise.com/flac",
                "https://stream.radioparadise.com/flacm",
                "http://stream.radioparadise.com/flac",
                "https://stream.radioparadise.com/aac-320",
                "https://stream.radioparadise.com/mp3-128"}) {
            DiscoveryRegistry.Entry entry = registry.find(okhttp3.HttpUrl.get(stream), "");
            assertNotNull(entry, stream);
            assertEquals("radioparadise-main-mix", entry.id);
            assertEquals("time", entry.config.optString("remainingPath"));
        }
        DiscoveryRegistry.Entry beyond = registry.find(
                okhttp3.HttpUrl.get("https://stream.radioparadise.com/beyond-flacm"), "");
        assertNotNull(beyond);
        assertEquals("radioparadise-beyond", beyond.id);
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
