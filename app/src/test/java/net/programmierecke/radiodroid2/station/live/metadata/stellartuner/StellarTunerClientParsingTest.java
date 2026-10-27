package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * The reading of the answers of the StellarTunerLog service.
 *
 * <p>The answers in this test are the ones that the service gave on the
 * 27th of October 2026.</p>
 */
class StellarTunerClientParsingTest {

    /** The answer of the list of the channels. */
    private static final String CHANNEL_LIST = "{"
            + "\"updated_utc\":\"2026-10-27T00:29:28Z\","
            + "\"channel_count\":736,"
            + "\"channels\":{"
            + "\"8205\":{"
            + "\"id\":\"8205\","
            + "\"guid\":\"c9256031-1123-f35f-4d49-1ba4d5379258\","
            + "\"name\":\"90s on 9\","
            + "\"short_name\":\"90s\","
            + "\"marketing_name\":\"90s\","
            + "\"deeplink_id\":\"90son9\","
            + "\"channel_number\":\"90\","
            + "\"sirius_number\":\"90\","
            + "\"xm_number\":\"\","
            + "\"primary_genre\":\"pop\","
            + "\"is_available\":true,"
            + "\"is_xtra\":false"
            + "}}}";

    /** The answer of the track of the channels. */
    private static final String NOW_PLAYING = "{"
            + "\"updated_utc\":\"2026-10-27T19:32:36Z\","
            + "\"poll_interval_seconds\":30,"
            + "\"station_count\":459,"
            + "\"stations\":{"
            + "\"gratefuldead\":{"
            + "\"id\":\"gratefuldead\","
            + "\"name\":\"Grateful Dead\","
            + "\"channel_number\":\"340\","
            + "\"artist\":\"9.9.72 Los Angeles, CA\","
            + "\"title\":\"The Other One\","
            + "\"album\":\"Dave's Picks, Vol. 46\","
            + "\"cut_type\":\"Song\","
            + "\"artwork_url\":\"https://example.org/art.jpg\""
            + "}}}";

    @Test
    void theChannelOfTheListIsRead() throws JSONException {
        List<StellarTunerChannel> channels = StellarTunerClient.parseChannels(CHANNEL_LIST);

        assertEquals(1, channels.size());
        StellarTunerChannel channel = channels.get(0);
        assertEquals("8205", channel.id);
        assertEquals("c9256031-1123-f35f-4d49-1ba4d5379258", channel.guid);
        assertEquals("90s on 9", channel.name);
        assertEquals("90", channel.number);
    }

    @Test
    void theStableNumberOfTheChannelIsTheSameValueAsAtTheOtherService() throws JSONException {
        // The app keeps the stable number of the channel at the station, and
        // that value must address the channel at this service too.
        List<StellarTunerChannel> channels = StellarTunerClient.parseChannels(CHANNEL_LIST);

        assertEquals("c9256031-1123-f35f-4d49-1ba4d5379258", channels.get(0).guid);
    }

    @Test
    void anEmptyAnswerOfTheListIsRead() throws JSONException {
        List<StellarTunerChannel> channels = StellarTunerClient.parseChannels("{}");

        assertTrue(channels.isEmpty());
    }

    @Test
    void theTrackOfTheChannelIsRead() throws JSONException {
        Map<String, StellarTunerTrack> tracks =
                StellarTunerClient.parseNowPlaying(new JSONObject(NOW_PLAYING));

        assertEquals(1, tracks.size());
        StellarTunerTrack track = tracks.get("gratefuldead");
        assertNotNull(track);
        assertEquals("Grateful Dead", track.channelName);
        assertEquals("340", track.channelNumber);
        assertEquals("9.9.72 Los Angeles, CA", track.artist);
        assertEquals("The Other One", track.title);
        assertEquals("Dave's Picks, Vol. 46", track.album);
        assertEquals("Song", track.cutType);
    }

    @Test
    void theTimeOfTheAnswerIsReadAsUtc() {
        // 2026-10-27T19:32:36Z
        assertEquals(1793129556000L, StellarTunerClient.parseTimestamp("2026-10-27T19:32:36Z"));
    }

    @Test
    void aTimeThatIsNotWrittenProperlyIsNotRead() {
        assertEquals(0L, StellarTunerClient.parseTimestamp(""));
        assertEquals(0L, StellarTunerClient.parseTimestamp(null));
        assertEquals(0L, StellarTunerClient.parseTimestamp("yesterday"));
    }

    @Test
    void theAnswerSaysHowOftenTheServiceWantsToBeAsked() throws JSONException {
        JSONObject root = new JSONObject(NOW_PLAYING);

        assertEquals(30, root.optInt("poll_interval_seconds", 0));
    }

    @Test
    void anEmptyAnswerOfTheTracksIsRead() throws JSONException {
        Map<String, StellarTunerTrack> tracks =
                StellarTunerClient.parseNowPlaying(new JSONObject("{}"));

        assertTrue(tracks.isEmpty());
    }
}
