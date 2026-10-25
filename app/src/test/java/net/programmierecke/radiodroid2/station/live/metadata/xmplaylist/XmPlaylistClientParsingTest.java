package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * The reading of the answers of the xmplaylist service.
 *
 * <p>The answers in this test are the ones that the service gave on the
 * 25th of October 2026.</p>
 */
class XmPlaylistClientParsingTest {

    /** The answer of the list of the channels. */
    private static final String CHANNEL_LIST = "{"
            + "\"count\":167,"
            + "\"results\":[{"
            + "\"id\":\"194adbca-34d6-cb94-b153-3488ee563308\","
            + "\"name\":\"SiriusXM Hits 1\","
            + "\"number\":\"2\","
            + "\"deeplink\":\"siriusxmhits1\","
            + "\"genres\":[\"pop\",\"hits\"],"
            + "\"shortDescription\":\"The hits of the day\","
            + "\"longDescription\":\"A long text about the channel\","
            + "\"spotifyPlaylist\":\"https://open.spotify.com/playlist/1\","
            + "\"applePlaylist\":\"https://music.apple.com/playlist/1\","
            + "\"imageUrl\":\"https://example.org/hits1.png\","
            + "\"imageHash\":\"abc123\""
            + "}]}";

    /** The answer of the tracks of a channel. */
    private static final String TRACK_LIST = "{"
            + "\"count\":24,"
            + "\"next\":\"https://xmplaylist.com/api/station/siriusxmhits1?page=2\","
            + "\"results\":[{"
            + "\"id\":\"7f3f1c22-0000-4444-8888-999900001111\","
            + "\"timestamp\":\"2026-10-25T03:58:49.896Z\","
            + "\"track\":{"
            + "\"id\":\"FI1G-JEFX\","
            + "\"title\":\"Pump It Up\","
            + "\"artists\":[\"Endor\"]"
            + "},"
            + "\"spotify\":{"
            + "\"albumImageSmall\":\"https://example.org/small.png\","
            + "\"albumImageMedium\":\"https://example.org/medium.png\""
            + "},"
            + "\"links\":[{\"href\":\"https://example.org/1\"}]"
            + "}],"
            + "\"channel\":{"
            + "\"id\":\"194adbca-34d6-cb94-b153-3488ee563308\","
            + "\"name\":\"SiriusXM Hits 1\","
            + "\"number\":\"2\","
            + "\"deeplink\":\"SiriusXMHits1\""
            + "}}";

    @Test
    void theChannelOfTheListIsRead() throws JSONException {
        List<XmPlaylistChannel> channels = XmPlaylistClient.parseChannels(CHANNEL_LIST);

        assertEquals(1, channels.size());
        XmPlaylistChannel channel = channels.get(0);
        assertEquals("194adbca-34d6-cb94-b153-3488ee563308", channel.id);
        assertEquals("SiriusXM Hits 1", channel.name);
        assertEquals("2", channel.number);
        assertEquals("siriusxmhits1", channel.deeplink);
        assertEquals(2, channel.genres.size());
        assertEquals("pop", channel.genres.get(0));
        assertEquals("https://example.org/hits1.png", channel.imageUrl);
        assertEquals("The hits of the day", channel.description);
        assertTrue(channel.hasId());
    }

    @Test
    void theChannelOfTheListIsFoundByItsNumber() throws JSONException {
        List<XmPlaylistChannel> channels = XmPlaylistClient.parseChannels(CHANNEL_LIST);

        XmPlaylistChannelResolver.Result result = XmPlaylistChannelResolver.resolve(
                channels, "", "2", "");

        assertTrue(result.isResolved());
        assertEquals(XmPlaylistChannelResolver.RULE_CHANNEL_NUMBER, result.rule);
        assertEquals("siriusxmhits1", result.channel.deeplink);
    }

    @Test
    void theTrackOfTheListIsRead() throws JSONException {
        List<XmPlaylistTrack> tracks = XmPlaylistClient.parseTracks(TRACK_LIST);

        assertEquals(1, tracks.size());
        XmPlaylistTrack track = tracks.get(0);
        assertEquals("Pump It Up", track.title);
        assertEquals(1, track.artists.size());
        assertEquals("Endor", track.artists.get(0));
        assertEquals("Endor", track.getArtistText());
        assertEquals("https://example.org/medium.png", track.albumImageUrl);
    }

    @Test
    void theTimeOfTheTrackIsReadAsUtc() throws JSONException {
        List<XmPlaylistTrack> tracks = XmPlaylistClient.parseTracks(TRACK_LIST);

        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(2026, Calendar.OCTOBER, 25, 3, 58, 49);
        calendar.set(Calendar.MILLISECOND, 896);

        assertEquals(calendar.getTimeInMillis(), tracks.get(0).timestampMillis);
        assertEquals(1792900729896L, tracks.get(0).timestampMillis);
    }

    @Test
    void aTimeThatIsNotWrittenProperlyIsNotRead() {
        assertEquals(0L, XmPlaylistClient.parseTimestamp(""));
        assertEquals(0L, XmPlaylistClient.parseTimestamp(null));
        assertEquals(0L, XmPlaylistClient.parseTimestamp("yesterday"));
    }

    @Test
    void theSmallPictureIsUsedWhenThereIsNoBiggerOne() throws JSONException {
        String json = "{"
                + "\"results\":[{"
                + "\"timestamp\":\"2026-10-25T03:58:49.896Z\","
                + "\"track\":{\"title\":\"Pump It Up\",\"artists\":[\"Endor\"]},"
                + "\"spotify\":{\"albumImageSmall\":\"https://example.org/small.png\"}"
                + "}]}";

        List<XmPlaylistTrack> tracks = XmPlaylistClient.parseTracks(json);

        assertEquals("https://example.org/small.png", tracks.get(0).albumImageUrl);
    }

    @Test
    void anEntryWithoutATrackIsSkipped() throws JSONException {
        String json = "{\"results\":[{\"timestamp\":\"2026-10-25T03:58:49.896Z\"}]}";

        List<XmPlaylistTrack> tracks = XmPlaylistClient.parseTracks(json);

        assertTrue(tracks.isEmpty());
    }

    @Test
    void aChannelWithoutANumberIsStillRead() throws JSONException {
        JSONObject item = new JSONObject("{\"id\":\"abc\",\"name\":\"A Channel\"}");

        XmPlaylistChannel channel = XmPlaylistClient.toChannel(item);

        assertNotNull(channel);
        assertEquals("abc", channel.id);
        assertEquals("A Channel", channel.name);
        assertEquals("", channel.number);
        assertEquals("", channel.deeplink);
    }
}
