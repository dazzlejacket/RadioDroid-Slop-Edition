package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;

import net.programmierecke.radiodroid2.service.MediaMetadataFactory;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobbler;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

class SpinitronParserTest {

    private static final String LIVE_KALX_JSONP =
            "_spinitron206170750999458(\"<link href=\\\"https://spinitron.com/static/embed/nowPlaying.min.css\\\" rel=\\\"stylesheet\\\">\\n"
                    + "<div id=\\\"public-spins-0\\\" class=\\\"spins public-spins\\\">"
                    + "<table class=\\\"table\\\"><tbody>\\n"
                    + "<tr id=\\\"sp-469514308\\\" class=\\\"spin-item\\\" "
                    + "data-spin=\\\"{&quot;i&quot;:&quot;USCGH2628447&quot;,&quot;a&quot;:&quot;Chemical Sun&quot;,&quot;s&quot;:&quot;Calm&quot;,&quot;r&quot;:&quot;Calm&quot;}\\\" "
                    + "data-key=\\\"469514308\\\">"
                    + "<td class=\\\"spin-time\\\"><a href=\\\"https://spinitron.com/KALX/pl/23528425/Sunday-Crawl?sp=469514308\\\">1:10\\u202fPM</a></td>"
                    + "<td class=\\\"spin-art\\\"><div class=\\\"spin-art-container\\\">"
                    + "<img src=\\\"https://is1-ssl.mzstatic.com/image/thumb/Music221/v4/e8/68/1b/e8681ba9-b4cb-fb7f-23b6-5f7b9438061d/821473864605_cover.jpg/225x225bb.jpg\\\" alt=\\\"Chemical Sun - Calm\\\">"
                    + "</div></td>"
                    + "<td class=\\\"spin-text\\\"><div class=\\\"spin\\\"><span class=\\\"artist\\\">Chemical Sun</span> <span class=\\\"song\\\">Calm</span></div>"
                    + "<div class=\\\"info\\\"><span class=\\\"release\\\">Calm</span></div></td>"
                    + "</tr></tbody></table></div>\");";

    private static long pacificMillis(int year, int month1Based, int day, int hour24, int minute) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("America/Los_Angeles"), Locale.US);
        cal.set(year, month1Based - 1, day, hour24, minute, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    @Test
    void parsesLiveKalxSpinitronResponseWithArtworkAndNarrowNoBreakSpace() throws Exception {
        JSONObject config = new JSONObject()
                .put("timezone", "America/Los_Angeles")
                .put("filters", new JSONArray().put("KALX"));
        long now = pacificMillis(2026, 12, 20, 13, 12);

        DiscoveryTrack track = DiscoveryParsers.parse(
                "spinitron", "application/javascript; charset=UTF-8",
                LIVE_KALX_JSONP, HttpUrl.get("https://stream.kalx.berkeley.edu:8443/kalx-128.mp3"),
                "kalx", now, config);

        assertNotNull(track);
        assertEquals("Chemical Sun", track.artist);
        assertEquals("Calm", track.title);
        assertEquals("Calm", track.album);
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/Music221/v4/e8/68/1b/e8681ba9-b4cb-fb7f-23b6-5f7b9438061d/821473864605_cover.jpg/225x225bb.jpg",
                track.artworkUrl);
        assertEquals(pacificMillis(2026, 12, 20, 13, 10), track.stamp);
        assertTrue(track.fresh(now));
    }

    @Test
    void rejectsStaleSpinitronSpin() throws Exception {
        JSONObject config = new JSONObject().put("timezone", "America/Los_Angeles");
        // 25 minutes after 1:10 PM -> stale (past 10-minute current-song lease)
        long staleNow = pacificMillis(2026, 12, 20, 13, 35);

        DiscoveryTrack track = SpinitronParser.parse(config, LIVE_KALX_JSONP, staleNow);
        assertNull(track);
    }

    @Test
    void resolvesMidnightRolloverInStationTimezone() {
        // Spin logged at 11:58 PM PST, checked at 12:02 AM PST the next day -> 4 minutes ago.
        long now = pacificMillis(2026, 12, 21, 0, 2);
        long parsed = SpinitronParser.parseSpinTime("11:58\u202fPM", "America/Los_Angeles", now);
        assertEquals(pacificMillis(2026, 12, 20, 23, 58), parsed);
    }

    @Test
    void filtersStationPromosAndFallsBackToHtmlSpansWithEntities() throws Exception {
        JSONObject config = new JSONObject()
                .put("timezone", "America/Los_Angeles")
                .put("filters", new JSONArray().put("KALX"));
        long now = pacificMillis(2026, 12, 20, 13, 12);

        String promoHtml = "<tr class=\"spin-item\"><td class=\"spin-time\">1:11 PM</td>"
                + "<td class=\"spin-text\"><span class=\"artist\">KALX 90.7 FM</span>"
                + "<span class=\"song\">Station ID</span></td></tr>";
        assertNull(SpinitronParser.parse(config, promoHtml, now));

        String htmlOnly = "<tr class=\"spin-item\"><td class=\"spin-time\">1:11 PM</td>"
                + "<td class=\"spin-text\"><span class=\"artist\">Simon &amp; Garfunkel</span>"
                + "<span class=\"song\">America&#039;s Song</span>"
                + "<span class=\"release\">Bookends</span></td></tr>";
        DiscoveryTrack parsed = SpinitronParser.parse(config, htmlOnly, now);
        assertNotNull(parsed);
        assertEquals("Simon & Garfunkel", parsed.artist);
        assertEquals("America's Song", parsed.title);
        assertEquals("Bookends", parsed.album);
    }

    @Test
    void metadataDiscoveryAutoMatchesKalxByHomepageAndFetchesSpinitronJsonp() throws Exception {
        String asset = new String(
                Files.readAllBytes(Paths.get("src/main/assets/metadata_sources.json")),
                StandardCharsets.UTF_8);
        DiscoveryRegistry registry = new DiscoveryRegistry(asset);

        // Build a fresh timestamp matching the current minute in America/Los_Angeles
        Calendar nowCal = Calendar.getInstance(TimeZone.getTimeZone("America/Los_Angeles"), Locale.US);
        int hour12 = nowCal.get(Calendar.HOUR);
        if (hour12 == 0) hour12 = 12;
        String currentTimeText = String.format(Locale.US, "%d:%02d\\u202f%s",
                hour12, nowCal.get(Calendar.MINUTE),
                nowCal.get(Calendar.AM_PM) == Calendar.PM ? "PM" : "AM");
        String freshJsonp = LIVE_KALX_JSONP.replace("1:10\\u202fPM", currentTimeText);

        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<DiscoveryTrack> received = new AtomicReference<>();
        AtomicReference<String> requestedUrl = new AtomicReference<>();

        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            requestedUrl.set(chain.request().url().toString());
            return new Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "application/javascript; charset=UTF-8")
                    .body(ResponseBody.create(MediaType.get("application/javascript; charset=UTF-8"), freshJsonp))
                    .build();
        }).build();

        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry, (token, track, authoritativeEmpty) -> {
            received.set(track);
            done.countDown();
        }, 0)) {
            // Unknown alternate stream URL, but KALX homepage -> auto-matches Spinitron KALX entry!
            StationFacts kalxAltStream = new StationFacts(
                    HttpUrl.get("https://stream.kalx.berkeley.edu:8443/kalx-custom-bitrate.mp3"),
                    HttpUrl.get("https://www.kalx.berkeley.edu/"),
                    "KALX 90.7FM Berkeley");
            discovery.selectStation(kalxAltStream, "automatic", "", true);
            assertTrue(done.await(3, TimeUnit.SECONDS));
        }

        assertNotNull(requestedUrl.get());
        assertTrue(requestedUrl.get().startsWith("https://widgets.spinitron.com/widget/now-playing-v2"));
        assertTrue(requestedUrl.get().contains("station=kalx"));
        assertNotNull(received.get());
        assertEquals("Chemical Sun", received.get().artist);
        assertEquals("Calm", received.get().title);
        assertEquals("Calm", received.get().album);
        assertTrue(received.get().artworkUrl.startsWith("https://is1-ssl.mzstatic.com/"));
    }

    @Test
    void repeatedIdenticalSpinitronPollsDoNotDuplicateScrobbles() throws Exception {
        AtomicInteger scrobbleCalls = new AtomicInteger();
        LfmApiClient fakeClient = new LfmApiClient(new OkHttpClient(), "k", "s") {
            @Override
            public boolean updateNowPlaying(String sessionKey, String artist, String track,
                                            String album, long timestampSeconds, int durationSeconds) {
                return true;
            }

            @Override
            public boolean scrobble(String sessionKey, String artist, String track,
                                    String album, long timestampSeconds, int durationSeconds) {
                scrobbleCalls.incrementAndGet();
                return true;
            }
        };

        LfmScrobbler scrobbler = new LfmScrobbler(Runnable::run, 30);
        scrobbler.setClient(fakeClient);
        scrobbler.setSessionKey("session");
        scrobbler.setEnabled(true);

        long t0 = 1_700_000_000_000L;
        scrobbler.onTrackChanged("Chemical Sun", "Calm", "Calm", "kalx-1", t0, t0);
        scrobbler.onPlaybackChanged(true, t0);
        // Simulate 3 repeated 30-second Spinitron polls returning the exact same song
        for (int i = 1; i <= 3; i++) {
            long now = t0 + i * 30_000L;
            scrobbler.onTrackChanged("Chemical Sun", "Calm", "Calm", "kalx-1", t0, now);
            scrobbler.tick(now);
        }

        assertEquals(1, scrobbleCalls.get(), "Repeated polls of the same spin must never duplicate scrobbles");
    }

    @Test
    void freshSpinitronTrackPublishesSeparateTitleArtistAndAlbumForPanoScrobbler() {
        NormalizedTrackMetadata normalized = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationId("kalx-uuid")
                        .stationName("KALX 90.7FM Berkeley")
                        .rawArtist("Chemical Sun")
                        .rawTitle("Calm")
                        .album("Calm")
                        .source(MetadataSource.DISCOVERY)
                        .freshness(TrackFreshness.RECENT)
                        .eventStamp(1_797_801_540_000L));

        assertTrue(normalized.mayPublishSongTags());
        assertEquals("Calm", normalized.getDisplayTitle());
        assertEquals("Chemical Sun", normalized.getDisplaySubtitle());

        androidx.media3.common.MediaMetadata mediaMetadata =
                MediaMetadataFactory.buildMediaMetadata(normalized);
        assertEquals("Calm", mediaMetadata.title.toString());
        assertEquals("Chemical Sun", mediaMetadata.artist.toString());
        assertEquals("Calm", mediaMetadata.albumTitle.toString());
        assertEquals("Calm", mediaMetadata.displayTitle.toString());
        assertEquals("Chemical Sun", mediaMetadata.subtitle.toString());

        // Stale Spinitron metadata must NOT leak into notifications or Pano Scrobbler
        NormalizedTrackMetadata stale = normalized.withFreshness(TrackFreshness.STALE);
        assertFalse(stale.mayPublishSongTags());
        androidx.media3.common.MediaMetadata staleMedia = MediaMetadataFactory.buildMediaMetadata(stale);
        assertNull(staleMedia.title);
        assertNull(staleMedia.artist);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "RADIODROID_NETWORK_TESTS", matches = "true")
    void liveKalxMetadataVerificationThroughMetadataDiscovery() throws Exception {
        String asset = new String(
                Files.readAllBytes(Paths.get("src/main/assets/metadata_sources.json")),
                StandardCharsets.UTF_8);
        DiscoveryRegistry registry = new DiscoveryRegistry(asset);
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<DiscoveryTrack> received = new AtomicReference<>();

        try (MetadataDiscovery discovery = new MetadataDiscovery(new OkHttpClient(), registry, (token, track, authoritativeEmpty) -> {
            received.set(track);
            done.countDown();
        }, 0)) {
            StationFacts kalx = new StationFacts(
                    HttpUrl.get("https://stream.kalx.berkeley.edu:8443/kalx-320.aac"),
                    HttpUrl.get("https://www.kalx.berkeley.edu/"),
                    "KALX 90.7FM Berkeley");
            discovery.selectStation(kalx, "automatic", "", true);
            assertTrue(done.await(15, TimeUnit.SECONDS), "Timed out waiting for live KALX Spinitron metadata");
        }

        DiscoveryTrack track = received.get();
        assertNotNull(track, "Expected live KALX track from Spinitron");
        assertFalse(track.artist.isEmpty(), "Expected non-empty KALX artist");
        assertFalse(track.title.isEmpty(), "Expected non-empty KALX title");
        assertTrue(track.stamp > 0, "Expected parsed KALX spin timestamp");
        assertTrue(track.fresh(System.currentTimeMillis()), "Expected live KALX track to be fresh");
        System.out.println("LIVE_KALX_VERIFIED artist=" + track.artist
                + " | title=" + track.title
                + " | album=" + track.album
                + " | artwork=" + track.artworkUrl
                + " | stamp=" + track.stamp);
    }
}
