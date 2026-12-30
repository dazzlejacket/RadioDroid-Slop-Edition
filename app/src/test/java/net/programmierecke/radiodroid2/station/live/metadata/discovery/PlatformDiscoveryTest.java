package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import okhttp3.HttpUrl;

class PlatformDiscoveryTest {
    @Test void shortcodesAreDerivedButStillRequireExactAdvertisedMount() {
        java.util.List<PlatformEndpointResolver.Endpoint> choices = PlatformEndpointResolver.resolve(
                HttpUrl.get("https://unlisted.example.org/listen/new_station/radio.mp3"));
        assertEquals("https://unlisted.example.org/api/nowplaying/new_station",choices.get(0).url.toString());
        assertEquals("azuracast", choices.get(0).kind);
    }
    @Test void separateAudioPortCanFindTheSameHostsHttpsApi() {
        java.util.List<PlatformEndpointResolver.Endpoint> choices = PlatformEndpointResolver.resolve(
                HttpUrl.get("https://unlisted.example.org:8000/radio.aac"));
        assertEquals("https://unlisted.example.org/api/nowplaying", choices.get(3).url.toString());
        assertEquals(4, choices.size());
    }
    @Test void streamCredentialsAndUnknownQueriesNeverBecomeProbes() {
        for(String stream : new String[]{"https://user:pass@radio.example.org/live",
                "https://radio.example.org/live?token=x", "http://nas.local/live"}) {
            assertTrue(PlatformEndpointResolver.resolve(HttpUrl.get(stream)).isEmpty());
        }
        assertFalse(PlatformEndpointResolver.resolve(HttpUrl.get("https://radio.example.org/live?sid=2")).isEmpty());
    }
    private String status(String path, int id, String song) {
        return "{\"streams\":[{\"id\":"+id+",\"streampath\":\""+path+"\",\"streamstatus\":1,\"songtitle\":\""+song+"\"}]}";
    }
    @Test void shoutcastBindsSidAndHistoryToExactPathAndCurrentTitle() throws Exception {
        HttpUrl stream=HttpUrl.get("https://radio.example.org/stream?sid=2");
        String stats=status("/stream",2,"Artist - Song");
        assertNotNull(ShoutcastJsonParser.match(stats,stream));
        assertNull(ShoutcastJsonParser.match(stats,HttpUrl.get("https://radio.example.org/other?sid=2")));
        assertNull(ShoutcastJsonParser.match(stats,HttpUrl.get("https://radio.example.org/stream?sid=1")));
        DiscoveryTrack track=ShoutcastJsonParser.history(stats,"[{\"playedat\":1793448000,\"title\":\"Artist - Song\"}]",stream);
        assertEquals(1793448000000L,track.stamp);
        assertNull(ShoutcastJsonParser.history(stats,"[{\"playedat\":1793448000,\"title\":\"Neighbour song\"}]",stream));
    }
    @Test void undatedTitlesDoNotAcquireFakeSongTimesOrUnlimitedLeases() {
        DiscoveryTrack track=new DiscoveryTrack("Artist","Song",0);
        UndatedTrackLease lease=new UndatedTrackLease();
        assertTrue(lease.accept("station",track,1000));
        assertTrue(lease.accept("station",track,2000));
        assertFalse(lease.accept("station",track,361001));
        assertEquals(0,track.stamp);
        assertTrue(lease.accept("station",new DiscoveryTrack("Artist","Next",0),400000));

        DiscoveryTrack countdown=new DiscoveryTrack("Artist","Long Song",0,false,
                1_700_000_000_000L);
        assertTrue(lease.accept("station",countdown,1_000_000),
                "a platform-published countdown is not treated as a frozen undated title");
        assertEquals(0,countdown.stamp);

        DiscoveryTrack authoritative = new DiscoveryTrack("Artist", "Long Song", 0)
                .withAuthoritativeNowPlaying();
        assertTrue(lease.accept("station", authoritative, 1_000_000),
                "a station-owned structured current answer may repeat for the length of a long song");
    }
    @Test void azuracastLongSongRequiresFreshElapsedAndBoundedDuration() {
        long now=1793448000000L;
        String stream="https://unlisted.example.org/listen/station/radio.mp3";
        String body="{\"is_online\":true,\"station\":{\"mounts\":[{\"url\":\""+stream+"\"}]},"
                +"\"now_playing\":{\"played_at\":"+(now/1000-500)+",\"elapsed\":500,\"duration\":600,"
                +"\"song\":{\"artist\":\"Artist\",\"title\":\"Long Song\"}}}";
        DiscoveryTrack track=DiscoveryParsers.parse("azuracast","application/json",body,HttpUrl.get(stream),"",now);
        assertNotNull(track);
        assertEquals(now-500000,track.stamp);
        assertTrue(track.fresh(now+30000));
        assertFalse(track.fresh(now+60001));
        assertNull(DiscoveryParsers.parse("azuracast","application/json",body.replace("\"elapsed\":500","\"elapsed\":400"),HttpUrl.get(stream),"",now));
        assertNull(DiscoveryParsers.parse("azuracast","application/json",body.replace("\"duration\":600","\"duration\":60000"),HttpUrl.get(stream),"",now));
    }
    @Test void legacyXmlStillHonoursAnExplicitStreamSid() throws Exception {
        String xml="<SHOUTCASTSERVER><STREAM id='1'><STREAMPATH>/stream</STREAMPATH><STREAMSTATUS>1</STREAMSTATUS><SONGTITLE>A - B</SONGTITLE></STREAM></SHOUTCASTSERVER>";
        assertNotNull(ShoutcastStatusParser.parse(xml,HttpUrl.get("https://radio.example.org/stream?sid=1")));
        assertNull(ShoutcastStatusParser.parse(xml,HttpUrl.get("https://radio.example.org/stream?sid=2")));
        assertNull(ShoutcastJsonParser.match(status("/stream",-1,"A - B"),HttpUrl.get("https://radio.example.org/stream")));
    }
}
