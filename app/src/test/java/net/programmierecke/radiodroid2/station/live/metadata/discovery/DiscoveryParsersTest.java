package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.json.JSONObject;
import org.json.JSONArray;
import okhttp3.HttpUrl;

class DiscoveryParsersTest {
    private static final long NOW = 1793448000000L;
    private static final HttpUrl STREAM = HttpUrl.get("https://radio.example.org:8443/live");

    private String ice(String path, String title) throws Exception {
        return new JSONObject().put("listenurl", "https://radio.example.org:8443" + path)
                .put("title", title).put("metadata_updated", "31/Oct/2026:12:00:00 +0000").toString();
    }
    private DiscoveryTrack parse(String kind, String body, String identity) throws Exception {
        return DiscoveryParsers.parse(kind, "application/json;charset=utf-8", body, STREAM, identity, NOW);
    }
    private String status(String... rows) throws Exception {
        JSONArray a = new JSONArray();
        for (String row : rows) a.put(new JSONObject(row));
        return new JSONObject().put("icestats", new JSONObject().put("source", a)).toString();
    }

    @Test void iberoEmptyMountNeverBorrowsAutodjTitle() throws Exception {
        assertNull(parse("icecast", status(ice("/live", ""), ice("/autodj", "Wrong Artist - Wrong Song")), ""));
    }
    @Test void exactMountGetsItsOwnSong() throws Exception {
        DiscoveryTrack track = parse("icecast", status(ice("/live", "Artist - Song"), ice("/autodj", "Wrong")), "");
        assertNotNull(track);
        assertEquals("Artist - Song", track.title);
    }
    @Test void duplicateMountIsAmbiguous() throws Exception {
        assertNull(parse("icecast", status(ice("/live", "A"), ice("/live", "B")), ""));
    }
    @Test void caseAndTrailingSlashAreDifferentMounts() throws Exception {
        assertNull(parse("icecast", status(ice("/Live", "A"), ice("/live/", "B")), ""));
    }
    @Test void wrongHostAndPortCannotMatch() throws Exception {
        assertNull(parse("icecast", status(ice("/live", "A")).replace("radio.example.org", "another.example.org"), ""));
        assertTrue(parse("icecast", status(ice("/live", "A")).replace(":8443", ":8444"), "").requiresAudioIdentity);
    }
    @Test void missingTimestampIsNotSongFreshness() throws Exception {
        DiscoveryTrack undated = parse("icecast", status(ice("/live", "A")).replace("31/Oct/2026:12:00:00 +0000", ""), "");
        assertNotNull(undated);
        assertEquals(0, undated.stamp);
    }
    @Test void responseTypeAndShapeAreRequired() throws Exception {
        for (String type : new String[] {"audio/mpeg", "audio/aacp", "text/html", "text/plain", ""}) {
            assertNull(DiscoveryParsers.parse("icecast", type, status(ice("/live", "A")), STREAM, "", NOW));
        }
        assertNull(parse("icecast", "{}", ""));
        assertNull(parse("icecast", "<html>Success</html>", ""));
        assertNull(parse("icecast", "{", ""));
    }
    @Test void kexpOldLogCannotBecomeNowPlaying() throws Exception {
        String body = new JSONObject().put("results", new JSONArray().put(new JSONObject()
                .put("play_type", "trackplay").put("artist", "Artist").put("song", "Song").put("airdate", "2026-10-30T01:09:05-07:00"))).toString();
        assertNull(parse("kexp", body, "kexp"));
    }
    @Test void kexpRequiresRegisteredIdentityAndRecentEntry() throws Exception {
        String body = new JSONObject().put("results", new JSONArray().put(new JSONObject()
                .put("play_type", "trackplay").put("artist", "Artist").put("song", "Song").put("airdate", "2026-10-31T12:00:00Z"))).toString();
        assertNotNull(parse("kexp", body, "kexp"));
        assertNull(parse("kexp", body, "another"));
        assertNull(parse("kexp", body.replace("12:00:00", "13:00:00"), "kexp"));
    }
    @Test void stationRecordsRejectBreaksAndKeepRealAlbumFields() throws Exception {
        String chirp = "{\"docs\":[{\"artistName\":\"Joni Mitchell\",\"trackName\":\"A Case Of You\","
                + "\"albumName\":\"Blue\",\"albumArtUrl\":\"https://lastfm.freetls.fastly.net/i/u/300x300/"
                + "4be0f660c814dc0164c20ed938dc0003.jpg\",\"playedAt\":\"2026-10-31T12:00:00Z\"}]}";
        DiscoveryTrack track = parse("chirp", chirp, "chirp");
        assertNotNull(track);
        assertEquals("Blue", track.album);
        assertTrue(track.requiresAudioIdentity);
        assertTrue(track.artworkUrl.endsWith("4be0f660c814dc0164c20ed938dc0003.jpg"));
        assertNull(parse("chirp", chirp.replace("12:00:00", "11:00:00"), "chirp"));
        assertNull(parse("kexp", "{\"results\":[{\"play_type\":\"airbreak\","
                + "\"artist\":\"Artist\",\"song\":\"Song\",\"airdate\":\"2026-10-31T12:00:00Z\"}]}", "kexp"));
    }

    private String azura(String identity, long elapsed) throws Exception {
        return new JSONObject().put("is_online", true).put("station", new JSONObject()
                .put("shortcode", identity).put("mounts", new JSONArray().put(new JSONObject().put("url", STREAM.toString()))))
                .put("now_playing", new JSONObject().put("played_at", NOW / 1000 - 60).put("elapsed", elapsed)
                .put("song", new JSONObject().put("artist", "Artist").put("title", "Song"))).toString();
    }
    @Test void azuracastMatchesIdentityAndElapsed() throws Exception {
        assertNotNull(parse("azuracast", azura("test", 60), "test"));
        assertNull(parse("azuracast", azura("other", 60), "test"));
        assertNull(parse("azuracast", azura("test", 600), "test"));
        assertNull(parse("azuracast", azura("test", 60).replace("true", "false"), "test"));
    }
    @Test void azuracastGenericProbeRequiresExactMountNotListenDefault() throws Exception {
        assertNotNull(parse("azuracast", azura("test", 60), ""));
        assertNull(parse("azuracast", azura("test", 60).replace("/live", "/other"), ""));
        assertNull(parse("azuracast", "[" + azura("a", 60) + "," + azura("b", 60) + "]", ""));
    }
    @Test void infomaniakUsesNewestTimestampEvenWhenLast() throws Exception {
        String body = new JSONObject().put("data", new JSONArray().put(new JSONObject()
                .put("date", NOW / 1000 - 1000).put("title", "Old"))
                .put(new JSONObject().put("date", NOW / 1000 - 60).put("title", "Artist - Song"))).toString();
        assertEquals("Artist - Song", parse("infomaniak", body, "1").title);
        assertNull(parse("infomaniak", body, ""));
    }
    @Test void shoutcastExactMountParsedButUndatedSongNotPromoted() throws Exception {
        String xml = "<SHOUTCASTSERVER><STREAM id='1'><STREAMPATH>/live</STREAMPATH><STREAMSTATUS>1</STREAMSTATUS>"
                + "<SONGTITLE>Artist - Song</SONGTITLE></STREAM></SHOUTCASTSERVER>";
        assertEquals("Artist - Song", ShoutcastStatusParser.parse(xml, STREAM).title);
        assertEquals(0, DiscoveryParsers.parse("shoutcast", "text/xml", xml, STREAM, "", NOW).stamp);
        assertNull(ShoutcastStatusParser.parse(xml.replace("/live", "/other"), STREAM));
        assertNull(ShoutcastStatusParser.parse("<!DOCTYPE x [<!ENTITY a SYSTEM 'file:///etc/passwd'>]>" + xml, STREAM));
    }
    @Test void melodiaVariableDelayIsNotInventedAudioCalibration() throws Exception {
        assertTrue(new DiscoveryTrack("Artist", "Song", NOW - 96_000).fresh(NOW));
        assertFalse(new DiscoveryTrack("Artist", "Song", NOW - 617_000).fresh(NOW));
        assertTrue(DiscoveryParsers.supports("instant-audio"));
    }
    @Test void futureMalformedAndOversizedPayloadsRejected() throws Exception {
        assertNull(parse("icecast", status(ice("/live", "A")).replace("12:00:00", "13:00:00"), ""));
        assertNull(parse("icecast", new String(new char[262145]), ""));
        assertEquals(0, DiscoveryParsers.timestamp("2026-02-30T12:00:00Z"));
    }
}
