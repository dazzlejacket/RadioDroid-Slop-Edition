package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import okhttp3.HttpUrl;

class InstantAudioSourceTest {
    private static final long NOW = 1793448000000L;
    private String body(long ageSeconds, String artist) {
        return "{\"success\":true,\"result\":[{\"track_artist\":\"" + artist
            + "\",\"track_title\":\"Alicia Adorada\",\"track_played\":" + (NOW/1000-ageSeconds) + "}]}";
    }
    private DiscoveryTrack parse(String body) {
        return DiscoveryParsers.parse("instant-audio", "application/json", body,
                HttpUrl.get("https://r90.letio.com/io/?gs=7000&type=master.m3u8"), "11/melodia", NOW);
    }
    @Test void measuredMelodiaShapeProducesRecentTrack() {
        DiscoveryTrack track = parse(body(96, "Eliseo Zuleta"));
        assertNotNull(track);
        assertEquals("Eliseo Zuleta", track.artist);
        assertEquals("Alicia Adorada", track.title);
        assertEquals(NOW-96000, track.stamp);
    }
    @Test void variableFeedLagIsReevaluatedNotSubtractedFromAge() {
        assertNotNull(parse(body(96, "Artist")));
        assertNull(parse(body(617, "Artist")));
        assertNull(parse(body(-60, "Artist")));
    }
    @Test void wrongStationFailedShapeAndProgrammeArtistAreSafe() throws Exception {
        assertNull(InstantAudioSource.parse(body(96,"Artist"), "11/other"));
        assertNull(parse(body(96,"Artist").replace("true","false")));
        assertNull(parse(body(96,"Alicia Adorada")));
        assertNull(parse(body(96,"MX47")));
        assertEquals("", parse(body(96,"Martes 8:30")).artist);
    }
    @Test void unorderedHistoryUsesNewestOnlyAndDoesNotSkipAnInvalidNewestToOldSong() {
        String rows = body(96,"Artist").replace("]}", ",{\"track_artist\":\"Old\",\"track_title\":\"Old\",\"track_played\":"+(NOW/1000-500)+"}]}");
        assertEquals("Artist", parse(rows).artist);
        assertNull(parse(body(96,"Artist").replace("\"Alicia Adorada\"","null")));
    }
}
