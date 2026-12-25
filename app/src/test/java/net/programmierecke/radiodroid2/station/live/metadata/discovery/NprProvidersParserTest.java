package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

class NprProvidersParserTest {

    private static long zoneMillis(String tz, int year, int month1Based, int day, int hour, int minute, int second) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone(tz), Locale.US);
        cal.set(year, month1Based - 1, day, hour, minute, second);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    @Test
    void nprComposerParsesOnNowAndRejectsStaleFallbackTracklist() throws Exception {
        JSONObject config = new JSONObject()
                .put("timezone", "America/Chicago")
                .put("filters", new JSONArray().put("KALW"));

        long now = zoneMillis("America/Chicago", 2026, 12, 20, 12, 5, 0);
        String freshJson = "{"
                + "\"onNow\":{\"song\":{"
                + "\"artistName\":\"Sunny & The Sunliners\","
                + "\"trackName\":\"Talk to Me\","
                + "\"collectionName\":\"Mr. Brown Eyed Soul\","
                + "\"artworkUrl100\":\"https://is1-ssl.mzstatic.com/image/thumb/art.jpg\","
                + "\"_start_time\":\"12/20/2026 12:03:00\","
                + "\"_duration\":180000"
                + "}}}";

        DiscoveryTrack track = DiscoveryParsers.parse(
                "npr-composer", "application/json; charset=utf-8",
                freshJson, HttpUrl.get("https://kalw-live.streamguys1.com/kalw.aac"),
                "51827f44e1c8e597ac3f8461", now, config);
        assertNotNull(track);
        assertEquals("Sunny & The Sunliners", track.artist);
        assertEquals("Talk to Me", track.title);
        assertEquals("Mr. Brown Eyed Soul", track.album);
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/art.jpg", track.artworkUrl);
        assertEquals(zoneMillis("America/Chicago", 2026, 12, 20, 12, 3, 0), track.stamp);

        // Stale tracklist fallback during talk show (6 months old) must be rejected
        String staleJson = "{"
                + "\"onNow\":{\"playlist\":null},"
                + "\"tracklist\":{\"results\":[{\"song\":{"
                + "\"artistName\":\"Sunny & The Sunliners\","
                + "\"trackName\":\"Talk to Me\","
                + "\"_start_time\":\"06/21/2026 15:55:30\","
                + "\"_duration\":150298"
                + "}}]}}";
        assertNull(NprComposerParser.parse(config, staleJson, now));
    }

    @Test
    void nprCadenceParsesLatestStartedSongAndUsesPostJson() throws Exception {
        String asset = new String(
                Files.readAllBytes(Paths.get("src/main/assets/metadata_sources.json")),
                StandardCharsets.UTF_8);
        DiscoveryRegistry registry = new DiscoveryRegistry(asset);

        long now = System.currentTimeMillis();
        long start1 = now - 8 * 60_000L;
        long end1 = now - 4 * 60_000L;
        long start2 = now - 90_000L;
        long end2 = now + 120_000L;

        java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));

        String cadenceBody = "{\"songs\":["
                + "{\"song\":{\"title\":\"Older Song\",\"artist\":[\"First Artist\"],\"album\":\"Old Album\","
                + "\"duration\":240000,"
                + "\"start\":{\"utc\":\"" + iso.format(new java.util.Date(start1)) + "\"},"
                + "\"end\":{\"utc\":\"" + iso.format(new java.util.Date(end1)) + "\"}}},"
                + "{\"song\":{\"title\":\"Santa Claus Is Coming To Town\",\"artist\":[\"Patricia Barber\",\"Charlie Hunter\"],\"album\":\"Live\","
                + "\"duration\":210000,"
                + "\"start\":{\"utc\":\"" + iso.format(new java.util.Date(start2)) + "\"},"
                + "\"end\":{\"utc\":\"" + iso.format(new java.util.Date(end2)) + "\"}}}"
                + "]}";

        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<DiscoveryTrack> received = new AtomicReference<>();
        AtomicReference<String> methodUsed = new AtomicReference<>();

        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            methodUsed.set(chain.request().method());
            return new Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "application/json")
                    .body(ResponseBody.create(MediaType.get("application/json"), cadenceBody))
                    .build();
        }).build();

        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry, (token, track, authoritativeEmpty) -> {
            received.set(track);
            done.countDown();
        }, 0)) {
            StationFacts kutx = new StationFacts(
                    HttpUrl.get("https://streams.kut.org/4428_56?aw_0_1st.playerid=scrobbleradio"),
                    HttpUrl.get("https://kutx.org"),
                    "KUTX 98.9");
            discovery.selectStation(kutx, "automatic", "", true);
            assertTrue(done.await(3, TimeUnit.SECONDS));
        }

        assertEquals("POST", methodUsed.get());
        assertNotNull(received.get());
        assertEquals("Patricia Barber, Charlie Hunter", received.get().artist);
        assertEquals("Santa Claus Is Coming To Town", received.get().title);
        assertEquals("Live", received.get().album);
    }
}
