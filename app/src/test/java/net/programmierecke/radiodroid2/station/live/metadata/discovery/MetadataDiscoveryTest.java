package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import org.junit.jupiter.api.Test;

/** Uses in-memory HTTP interceptors; no network, app state or credentials. */
class MetadataDiscoveryTest {
    private DiscoveryRegistry registry() throws Exception { return new DiscoveryRegistry("{\"version\":1,\"sources\":[]}"); }
    private Response response(Interceptor.Chain chain, int code, String type, String body) {
        return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("fixture").header("Content-Type", type).body(ResponseBody.create(MediaType.get(type), body)).build();
    }
    @Test void missingIcyTagsTriggerBoundedDiscoveryAndBackoff() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(1);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.incrementAndGet();
            return response(chain, 200, "audio/mpeg", "not metadata");
        }).build();
        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry(), (token, track, authoritativeEmpty) -> {
            assertNull(track);
            assertFalse(authoritativeEmpty);
            done.countDown();
        }, 0)) {
            discovery.select("https://radio.example.org/live", "automatic", "", true);
            assertTrue(done.await(3, TimeUnit.SECONDS));
            assertEquals(3, requests.get());
            assertEquals(120, MetadataDiscovery.pollDelaySeconds(1));
        }
    }
    @Test void switchingCancelsRequestAndRejectsPreviousStationCallback() throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1), second = new CountDownLatch(1);
        AtomicInteger oldResults = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            if (chain.request().url().host().equals("old.example.org")) {
                entered.countDown();
                try { release.await(2, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
                assertTrue(chain.call().isCanceled());
            }
            return response(chain, 404, "application/json", "{}");
        }).build();
        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry(), (token, track, authoritativeEmpty) -> {
            if (token == 1) oldResults.incrementAndGet(); else second.countDown();
        }, 0)) {
            discovery.select("https://old.example.org/live", "automatic", "", true);
            assertTrue(entered.await(2, TimeUnit.SECONDS));
            discovery.select("https://new.example.org/live", "automatic", "", true);
            assertFalse(discovery.isCurrent(1));
            release.countDown();
            assertTrue(second.await(3, TimeUnit.SECONDS));
            assertEquals(0, oldResults.get());
        }
    }
    @Test void disabledManualWithoutIdAndCredentialUrlsIssueNoRequests() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.incrementAndGet(); return response(chain, 200, "application/json", "{}");
        }).build();
        MetadataDiscovery discovery = new MetadataDiscovery(client, registry(), (token, track, authoritativeEmpty) -> fail(), 0);
        discovery.select("https://radio.example.org/live", "disabled", "", true);
        discovery.select("https://user:secret@radio.example.org/live", "automatic", "", true);
        discovery.select("https://radio.example.org/live?token=secret", "automatic", "", true);
        discovery.select("https://radio.example.org/live", "manual", "", true);
        discovery.close();
        assertEquals(0, requests.get());
        assertFalse(discovery.isCurrent(4));
    }
    @Test void redirectIsNotFollowedAndOfflineDoesNotLeakCredentials() throws Exception {
        List<Request> requests = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch done = new CountDownLatch(1);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.add(chain.request());
            if (chain.request().url().encodedPath().equals("/status-json.xsl")) {
                return response(chain, 302, "application/json", "{}").newBuilder()
                        .header("Location", "http://127.0.0.1/secret").build();
            }
            throw new java.io.IOException("offline");
        }).build();
        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry(), (token, track, authoritativeEmpty) -> {
            assertNull(track); done.countDown();
        }, 0)) {
            discovery.select("https://radio.example.org/live", "automatic", "", true);
            assertTrue(done.await(3, TimeUnit.SECONDS));
            assertEquals(3, requests.size());
            for (Request request : requests) {
                assertEquals("radio.example.org", request.url().host());
                assertNull(request.header("Authorization"));
                assertNull(request.header("Cookie"));
            }
        }
    }

    @Test void kexpAirbreakIsAnAuthoritativeEmptyAnswer() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        String registryJson = "{\"version\":1,\"sources\":[{"
                + "\"id\":\"kexp\",\"kind\":\"kexp\",\"identity\":\"kexp\","
                + "\"endpoint\":\"https://radio.example.org/kexp\","
                + "\"streams\":[\"https://kexp.example.org/live\"],"
                + "\"documentation\":\"https://radio.example.org/docs\"}]}";
        DiscoveryRegistry registry = new DiscoveryRegistry(registryJson);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US);
            format.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            long now = System.currentTimeMillis();
            String airbreak = format.format(new java.util.Date(now - 30_000L));
            String songStart = format.format(new java.util.Date(now - 180_000L));
            String body = "{\"results\":["
                    + "{\"id\":2,\"play_type\":\"airbreak\",\"airdate\":\"" + airbreak + "\"},"
                    + "{\"id\":1,\"play_type\":\"trackplay\",\"airdate\":\"" + songStart + "\","
                    + "\"artist\":\"A\",\"song\":\"T\"}]}";
            return response(chain, 200, "application/json", body);
        }).build();

        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry, (token, track, authoritativeEmpty) -> {
            assertNull(track);
            assertTrue(authoritativeEmpty);
            done.countDown();
        }, 0)) {
            discovery.select("https://kexp.example.org/live", "automatic", "", true);
            assertTrue(done.await(3, TimeUnit.SECONDS));
        }
    }

    @Test void successfulEndpointIsCachedAcrossStationChangesButSongIsRefetched() throws Exception {
        List<String> paths = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch first = new CountDownLatch(1), second = new CountDownLatch(1);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            String path = chain.request().url().encodedPath(); paths.add(path);
            if (path.equals("/api/nowplaying")) {
                long now = System.currentTimeMillis() / 1000;
                String body = "{\"is_online\":true,\"station\":{\"mounts\":[{\"url\":\"https://radio.example.org/live\"}]},"
                    + "\"now_playing\":{\"played_at\":" + now + ",\"elapsed\":0,\"song\":{\"artist\":\"A\",\"title\":\"T\"}}}";
                return response(chain, 200, "application/json", body);
            }
            return response(chain, 404, "application/json", "{}");
        }).build();
        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry(), (token, track, authoritativeEmpty) -> {
            assertNotNull(track); if (token == 1) first.countDown(); else second.countDown();
        }, 0)) {
            discovery.select("https://radio.example.org/live", "automatic", "", true);
            assertTrue(first.await(3, TimeUnit.SECONDS));
            discovery.select(null, "disabled", "", false);
            discovery.select("https://radio.example.org/live", "automatic", "", true);
            assertTrue(second.await(3, TimeUnit.SECONDS));
            assertEquals(java.util.Arrays.asList("/status-json.xsl", "/statistics", "/api/nowplaying", "/api/nowplaying"), paths);
        }
    }

    @Test void wfmuMusicIsTheStructuredStationOwnedAnswer() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        String registryJson = "{\"version\":1,\"sources\":[{"
                + "\"id\":\"wfmu\",\"kind\":\"wfmu\",\"identity\":\"freeform\","
                + "\"endpoint\":\"https://radio.example.org/wfmu\","
                + "\"streams\":[\"https://stream0.wfmu.org/freeform-best-available\"],"
                + "\"documentation\":\"https://radio.example.org/docs\"}]}";
        DiscoveryRegistry registry = new DiscoveryRegistry(registryJson);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> response(chain, 200,
                "application/json", "{\"program\":{\"id\":\"GT\",\"title_html\":\"Garbage Time\"},"
                        + "\"episode\":{\"live_indicator_flag\":true},"
                        + "\"segment\":{\"id\":1,\"artist_html\":\"Matt Gold &amp; Dustin Laurenzi\","
                        + "\"title_html\":\"Arpeggio\",\"album_html\":\"Devotional Fade\"}}")).build();
        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry, (token, track, authoritativeEmpty) -> {
            if (track != null) {
                assertEquals("Matt Gold & Dustin Laurenzi", track.artist);
                assertEquals("Arpeggio", track.title);
                assertEquals("Devotional Fade", track.album);
                assertEquals(MetadataSourceTier.PLATFORM, track.tier);
                assertEquals(MetadataIdentityProof.PLATFORM_MOUNT, track.proof);
                assertTrue(track.authoritativeNowPlaying);
                assertFalse(authoritativeEmpty);
                done.countDown();
            }
        }, 0)) {
            discovery.select("https://stream0.wfmu.org/freeform-best-available", "automatic", "", true);
            assertTrue(discovery.selectedStationHasAuthoritativeNowPlaying());
            assertTrue(done.await(3, TimeUnit.SECONDS));
        }
    }

    @Test void wfmuHostSpeechIsAnAuthoritativeEmptyAnswer() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        String registryJson = "{\"version\":1,\"sources\":[{"
                + "\"id\":\"wfmu\",\"kind\":\"wfmu\",\"identity\":\"freeform\","
                + "\"endpoint\":\"https://radio.example.org/wfmu\","
                + "\"streams\":[\"https://stream0.wfmu.org/freeform-best-available\"],"
                + "\"documentation\":\"https://radio.example.org/docs\"}]}";
        DiscoveryRegistry registry = new DiscoveryRegistry(registryJson);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> response(chain, 200,
                "application/json", "{\"program\":{\"id\":\"GT\",\"title_html\":\"Garbage Time\"},"
                        + "\"episode\":{\"live_indicator_flag\":true},"
                        + "\"segment\":{\"id\":2,\"set_break_flag\":true,"
                        + "\"set_break_text\":\"Your host speaks\"}}")).build();
        try (MetadataDiscovery discovery = new MetadataDiscovery(client, registry, (token, track, authoritativeEmpty) -> {
            assertNull(track);
            assertTrue(authoritativeEmpty);
            done.countDown();
        }, 0)) {
            discovery.select("https://stream0.wfmu.org/freeform-best-available", "automatic", "", true);
            assertTrue(discovery.selectedStationHasAuthoritativeNowPlaying());
            assertTrue(done.await(3, TimeUnit.SECONDS));
            discovery.select("https://stream0.wfmu.org/freeform-best-available", "manual", "", true);
            assertFalse(discovery.selectedStationHasAuthoritativeNowPlaying(),
                    "a manual source choice is not overridden by the automatic WFMU source");
        }
    }

}
