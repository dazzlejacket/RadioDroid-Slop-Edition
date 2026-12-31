package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.ShowTitleGuard;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import okhttp3.HttpUrl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationMetadataAdaptersTest {

    @Test
    void showTitleIsNeverDisplayedAsSongTitle() {
        NormalizedTrackMetadata wfmuShow = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("WFMU")
                        .rawTitle("Transpacific Sound Paradise with Rob Weisberg on WFMU")
                        .source(MetadataSource.STREAM));
        assertFalse(wfmuShow.hasSong());
        assertEquals("", wfmuShow.getSongTitle());
        assertEquals("Transpacific Sound Paradise", wfmuShow.getShowName());
        assertEquals("Rob Weisberg", wfmuShow.getHostName());
        assertEquals(TrackMetadataNormalizer.RULE_SHOW_NOT_SONG, wfmuShow.getRuleId());

        NormalizedTrackMetadata wfmuSong = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("WFMU Freeform Radio")
                        .rawTitle("\"Mofé\" by Kaleta and Super Yamba Band on Transpacific Sound Paradise on WFMU")
                        .source(MetadataSource.STREAM));
        assertTrue(wfmuSong.hasSong());
        assertEquals("Mofé", wfmuSong.getSongTitle());
        assertEquals("Kaleta and Super Yamba Band", wfmuSong.getSongArtist());
        assertEquals("Transpacific Sound Paradise", wfmuSong.getShowName());
    }

    @Test
    void theCurrentPlaylistParsesLiveRscPayloadAndTransitionsAndReversedIcy() {
        String rscHtml = "<html><script>self.__next_f.push([1,\"20:[\\\"$\\\",\\\"$L2c\\\",null,"
                + "{\\\"data\\\":{\\\"plays\\\":["
                + "{\\\"service_id\\\":1,\\\"play_id\\\":53609503,\\\"played_at\\\":\\\"2026-12-30T19:26:16.000-06:00\\\","
                + "\\\"song\\\":{\\\"song_id\\\":19109,\\\"title\\\":\\\"Rock Me\\\",\\\"duration\\\":\\\"2:45\\\","
                + "\\\"art_url\\\":\\\"https://albumart.publicradio.org/rockme.jpg\\\","
                + "\\\"song_type\\\":\\\"PopularSong\\\",\\\"artist\\\":\\\"Sister Rosetta Tharpe\\\","
                + "\\\"album\\\":\\\"Sister Rosetta Tharpe\\\"}},"
                + "{\\\"service_id\\\":1,\\\"play_id\\\":53609463,\\\"played_at\\\":\\\"2026-12-30T19:23:01.000-06:00\\\","
                + "\\\"song\\\":{\\\"song_id\\\":760641,\\\"title\\\":\\\"Good Dogs\\\",\\\"duration\\\":\\\"3:17\\\","
                + "\\\"art_url\\\":\\\"\\\",\\\"song_type\\\":\\\"PopularSong\\\","
                + "\\\"artist\\\":\\\"Trampled By Turtles\\\",\\\"album\\\":\\\"Good Dogs\\\"}}"
                + "]}}]\"]);</script></html>";

        List<TheCurrentPlaylistParser.PlayRecord> plays = TheCurrentPlaylistParser.parsePlays(rscHtml);
        assertEquals(2, plays.size());
        assertEquals("Rock Me", plays.get(0).title);
        assertEquals("Sister Rosetta Tharpe", plays.get(0).artist);

        long duringSong = plays.get(0).playedAtMs + 60_000L;
        DiscoveryTrack live = TheCurrentPlaylistParser.parseCurrent(rscHtml, duringSong);
        assertNotNull(live);
        assertEquals("Rock Me", live.title);
        assertEquals("Sister Rosetta Tharpe", live.artist);
        assertEquals("Sister Rosetta Tharpe", live.album);
        assertTrue(live.authoritativeNowPlaying);

        // After duration (2:45) + grace (90s) -> DJ chatter / airbreak, returns null.
        long afterSong = plays.get(0).playedAtMs + 300_000L;
        assertNull(TheCurrentPlaylistParser.parseCurrent(rscHtml, afterSong));

        // ICY reversed fallback ("Song-Artist") for The Current.
        NormalizedTrackMetadata icyFallback = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("The Current 89.3 KCMP")
                        .rawTitle("Rock Me-Sister Rosetta Tharpe")
                        .source(MetadataSource.STREAM));
        assertEquals("Rock Me", icyFallback.getSongTitle());
        assertEquals("Sister Rosetta Tharpe", icyFallback.getSongArtist());
    }

    @Test
    void koopDubbletrackParsesLiveSongShowHostAndAirbreak() {
        String tracksJson = "{\"data\":[{\"id\":\"trk_1\",\"type\":\"tracks\",\"attributes\":{"
                + "\"played_at\":\"2026-12-31T01:16:48+00:00\",\"duration\":290,"
                + "\"stopped_at\":\"2026-12-31T01:21:38+00:00\",\"title\":\"Samba Rasta\","
                + "\"artist_name\":\"Andrew Hill\",\"release_name\":\"Eternal Spirit\","
                + "\"cover_image_url\":\"https://i.discogs.com/cover.jpg\"}}]}";
        String airingsJson = "{\"data\":[{\"id\":\"air_1\",\"type\":\"airings\",\"attributes\":{"
                + "\"starts_at\":\"2026-12-31T01:00:00+00:00\",\"ends_at\":\"2026-12-31T02:00:00+00:00\","
                + "\"show_title\":\"New Kids On The Block\",\"host_line\":\"Jeremy\"}}]}";

        long playedAt = DiscoveryParsers.timestamp("2026-12-31T01:16:48+00:00");
        KoopNowPlayingClient.LiveState duringSong =
                KoopNowPlayingClient.parseLiveState(tracksJson, airingsJson, playedAt + 60_000L);
        assertNotNull(duringSong.track);
        assertEquals("Samba Rasta", duringSong.track.title);
        assertEquals("Andrew Hill", duringSong.track.artist);
        assertEquals("Eternal Spirit", duringSong.track.album);
        assertEquals("New Kids On The Block", duringSong.track.showName);
        assertEquals("Jeremy", duringSong.track.hostName);
        assertFalse(duringSong.authoritativeAirbreak);

        // After stopped_at + 90s grace -> DJ chatter / airbreak, keeps show/host, clears song.
        long afterSong = DiscoveryParsers.timestamp("2026-12-31T01:25:00+00:00");
        KoopNowPlayingClient.LiveState airbreak =
                KoopNowPlayingClient.parseLiveState(tracksJson, airingsJson, afterSong);
        assertNull(airbreak.track);
        assertTrue(airbreak.authoritativeAirbreak);
        assertEquals("New Kids On The Block", airbreak.showName);
        assertEquals("Jeremy", airbreak.hostName);
    }

    @Test
    void wwozSpinitronExtractsTrackShowAndHostAndRejectsStaleSpin() throws Exception {
        String html = "<html><body>"
                + "<h3 class=\"show-title\">R &amp; B Oldies with Rare On The Air</h3>"
                + "<table><tr class=\"spin-item\" "
                + "data-spin=\"{&quot;a&quot;:&quot;Lloyd Lambert&quot;,&quot;s&quot;:&quot;Hop &amp; Jump&quot;,&quot;r&quot;:&quot;Specialty&quot;}\">"
                + "<td class=\"spin-time\">7:03\u202fPM</td>"
                + "</tr></table></body></html>";
        JSONObject config = new JSONObject().put("timezone", "America/Chicago");
        // 7:05 PM CST on 2026-12-30 = 2026-12-31T01:05:00Z
        long now = DiscoveryParsers.timestamp("2026-12-31T01:05:00+00:00");
        DiscoveryTrack track = SpinitronParser.parse(config, html, now);
        assertNotNull(track);
        assertEquals("Lloyd Lambert", track.artist);
        assertEquals("Hop & Jump", track.title);
        assertEquals("Specialty", track.album);
        assertEquals("R & B Oldies", track.showName);
        assertEquals("Rare On The Air", track.hostName);

        // 20 minutes later -> stale spin (DJ talk / ad break), returns null.
        assertNull(SpinitronParser.parse(config, html, now + 20 * 60_000L));
    }

    @Test
    void wfmuNowPlayingSeparatesShowHostSpeechAndSecondaryStream() {
        String freeformSpeech = "{\"program\":{\"id\":\"TP\","
                + "\"title_html\":\"Transpacific Sound Paradise with Rob Weisberg\"},"
                + "\"episode\":{\"live_indicator_flag\":true},"
                + "\"segment\":{\"artist_html\":\"\",\"title_html\":\"Transpacific Sound Paradise with Rob Weisberg\","
                + "\"set_break_flag\":false}}";
        WfmuNowPlaying speech = WfmuNowPlaying.parse(freeformSpeech);
        assertNotNull(speech);
        assertEquals(WfmuNowPlaying.Kind.SPEECH_OR_MISSING, speech.kind);
        assertNull(speech.track());
        assertEquals("Transpacific Sound Paradise", speech.showName);
        assertEquals("Rob Weisberg", speech.hostName);

        String gtdStream = "{\"program\":{\"title_html\":\"GTD Radio Stream\"},"
                + "\"segment\":{\"artist_html\":null,"
                + "\"title_html\":\"Silver Leaf Quartette of Norfolk - You Better Let That Liar Alone\"}}";
        WfmuNowPlaying gtd = WfmuNowPlaying.parse(gtdStream);
        assertNotNull(gtd);
        assertEquals(WfmuNowPlaying.Kind.MUSIC, gtd.kind);
        assertNotNull(gtd.track());
        assertEquals("Silver Leaf Quartette of Norfolk", gtd.track().artist);
        assertEquals("You Better Let That Liar Alone", gtd.track().title);
    }

    @Test
    void bundledMetadataRegistryMatchesAllFourStationsUnambiguously() throws Exception {
        String json = new String(
                Files.readAllBytes(Paths.get("src/main/assets/metadata_sources.json")),
                StandardCharsets.UTF_8);
        DiscoveryRegistry registry = new DiscoveryRegistry(json);

        DiscoveryRegistry.Entry tc = registry.find(
                new StationFacts(HttpUrl.get("https://current.stream.publicradio.org/current.mp3"),
                        HttpUrl.get("https://www.thecurrent.org/"), "The Current"), "");
        assertNotNull(tc);
        assertEquals("the-current", tc.id);

        DiscoveryRegistry.Entry koop = registry.find(
                new StationFacts(HttpUrl.get("https://streaming.koop.org/stream.mp3"),
                        HttpUrl.get("https://koop.org/"), "KOOP 91.7 FM"), "");
        assertNotNull(koop);
        assertEquals("koop", koop.id);

        DiscoveryRegistry.Entry wwoz = registry.find(
                new StationFacts(HttpUrl.get("https://wwoz-sc.streamguys1.com/wwoz-hi.mp3"),
                        HttpUrl.get("https://www.wwoz.org/"), "WWOZ 90.7 FM"), "");
        assertNotNull(wwoz);
        assertEquals("wwoz", wwoz.id);

        DiscoveryRegistry.Entry wfmu = registry.find(
                new StationFacts(HttpUrl.get("https://stream0.wfmu.org/freeform-128k.mp3"),
                        HttpUrl.get("https://www.wfmu.org/"), "WFMU"), "");
        assertNotNull(wfmu);
        assertEquals("wfmu", wfmu.id);

        // Verify ShowTitleGuard helper directly
        ShowTitleGuard.ShowInfo info = ShowTitleGuard.splitProgramTitle("R & B Oldies with Rare On The Air");
        assertEquals("R & B Oldies", info.showName);
        assertEquals("Rare On The Air", info.hostName);
    }

    @Test
    void pearlJamTenRadioHandlesPearlJamAndTempleOfTheDogCleanly() {
        NormalizedTrackMetadata pjLive = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Pearl Jam Ten Radio")
                        .rawTitle("Not For You - Los Angeles, CA 5/6/22 - Pearl Jam")
                        .source(MetadataSource.STREAM));
        assertEquals("Pearl Jam", pjLive.getSongArtist());
        assertTrue(pjLive.getSongTitle().startsWith("Not For You"));
        assertNotNull(pjLive.getConcertInfo());

        NormalizedTrackMetadata totdStudio = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Pearl Jam Ten Radio")
                        .rawTitle("Hunger Strike - Temple of the Dog - Temple of the Dog")
                        .source(MetadataSource.STREAM));
        assertEquals("Hunger Strike", totdStudio.getSongTitle());
        assertEquals("Temple of the Dog", totdStudio.getSongArtist());
        assertEquals("Temple of the Dog", totdStudio.getAlbum());

        NormalizedTrackMetadata totdLive = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Pearl Jam Ten Club Radio")
                        .rawTitle("Say Hello 2 Heaven - Seattle, WA 11/13/90 - Temple of the Dog")
                        .source(MetadataSource.STREAM));
        assertEquals("Temple of the Dog", totdLive.getSongArtist());
        assertTrue(totdLive.getSongTitle().startsWith("Say Hello 2 Heaven"));
        assertNotNull(totdLive.getConcertInfo());
    }

    @Test
    void radioNetworksNormalizeAndBlockBannersAndShowsFromScrobbling() {
        // RADIO BOB! station banner must never scrobble
        NormalizedTrackMetadata bobBanner = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("RADIO BOB! AC/DC")
                        .rawTitle("RADIO BOB - AC/DC Collection")
                        .source(MetadataSource.STREAM));
        assertFalse(bobBanner.hasSong());
        assertFalse(bobBanner.shouldRecordEvent(true));

        // NTS 1 show title must never scrobble as a song
        NormalizedTrackMetadata ntsShow = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("NTS Radio 1")
                        .rawTitle("NTS 1 - LEGOWELT (R)")
                        .source(MetadataSource.STREAM));
        assertFalse(ntsShow.hasSong());
        assertEquals("LEGOWELT (R)", ntsShow.getShowName());

        // Miled Music repeated artist collapses cleanly for scrobbling
        NormalizedTrackMetadata miled = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Miled Music 80's")
                        .rawTitle("Barbra Streisand, Barbra Streisand - Woman In Love")
                        .source(MetadataSource.STREAM));
        assertEquals("Barbra Streisand", miled.getSongArtist());
        assertEquals("Woman In Love", miled.getSongTitle());
        assertTrue(miled.shouldRecordEvent(true));

        // YouRadio Music Vault standard "Artist - Song" scrobbles cleanly
        NormalizedTrackMetadata vault = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("YouRadio Music Vault 1985")
                        .rawTitle("Paul Hardcastle - 19")
                        .source(MetadataSource.STREAM));
        assertEquals("Paul Hardcastle", vault.getSongArtist());
        assertEquals("19", vault.getSongTitle());
        assertTrue(vault.shouldRecordEvent(true));
    }
}
