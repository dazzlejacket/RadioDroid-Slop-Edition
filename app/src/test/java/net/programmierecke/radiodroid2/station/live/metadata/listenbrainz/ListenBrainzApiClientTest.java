package net.programmierecke.radiodroid2.station.live.metadata.listenbrainz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;

class ListenBrainzApiClientTest {

    private static final class TestServer implements AutoCloseable {
        final ServerSocket socket;
        final AtomicReference<String> authorization = new AtomicReference<>();
        final AtomicReference<String> body = new AtomicReference<>();
        final Thread thread;
        volatile int status = 200;
        volatile String answer = "{\"status\":\"ok\"}";

        TestServer() throws Exception {
            socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
            thread = new Thread(() -> {
                try (Socket client = socket.accept()) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(
                            client.getInputStream(), StandardCharsets.UTF_8));
                    String line = reader.readLine();
                    int length = 0;
                    String header;
                    while ((header = reader.readLine()) != null && !header.isEmpty()) {
                        if (header.toLowerCase().startsWith("authorization:")) {
                            authorization.set(header.substring(header.indexOf(':') + 1).trim());
                        }
                        if (header.toLowerCase().startsWith("content-length:")) {
                            length = Integer.parseInt(header.substring(header.indexOf(':') + 1).trim());
                        }
                    }
                    char[] chars = new char[length];
                    int read = 0;
                    while (read < length) {
                        int count = reader.read(chars, read, length - read);
                        if (count < 0) break;
                        read += count;
                    }
                    body.set(new String(chars, 0, read));
                    byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
                    String head = "HTTP/1.1 " + status + (status == 200 ? " OK" : " Error")
                            + "\r\nContent-Type: application/json\r\nContent-Length: "
                            + bytes.length + "\r\nConnection: close\r\n\r\n";
                    OutputStream out = client.getOutputStream();
                    out.write(head.getBytes(StandardCharsets.US_ASCII));
                    out.write(bytes);
                    out.flush();
                } catch (Exception ignored) {
                }
            });
            thread.start();
        }

        String base() {
            return "http://127.0.0.1:" + socket.getLocalPort() + "/1/";
        }

        @Override
        public void close() throws Exception {
            socket.close();
            thread.join(2000);
        }
    }

    @Test
    void singlePayloadCarriesTheTrackAndTheStartTimestamp() throws Exception {
        JSONObject body = ListenBrainzApiClient.singlePayload(
                "Grateful Dead", "Morning Dew", "Workingman's Dead", 1_700_000_123L);
        assertEquals("single", body.getString("listen_type"));
        JSONObject listen = body.getJSONArray("payload").getJSONObject(0);
        assertEquals(1_700_000_123L, listen.getLong("listened_at"));
        JSONObject metadata = listen.getJSONObject("track_metadata");
        assertEquals("Grateful Dead", metadata.getString("artist_name"));
        assertEquals("Morning Dew", metadata.getString("track_name"));
        assertEquals("Workingman's Dead", metadata.getString("release_name"));
        assertEquals("RadioDroid",
                metadata.getJSONObject("additional_info").getString("submission_client"));
    }

    @Test
    void playingNowHasNoListenedAt() throws Exception {
        JSONObject body = ListenBrainzApiClient.playingNowPayload("Artist", "Title", "");
        assertEquals("playing_now", body.getString("listen_type"));
        JSONObject listen = body.getJSONArray("payload").getJSONObject(0);
        assertFalse(listen.has("listened_at"));
        assertFalse(listen.getJSONObject("track_metadata").has("release_name"));
    }

    @Test
    void submitSendsTheTokenAndParsesAnAcceptedListen() throws Exception {
        try (TestServer server = new TestServer()) {
            ListenBrainzApiClient client = new ListenBrainzApiClient(
                    new OkHttpClient(), "tok-123", server.base());
            assertTrue(client.submitSingle("Artist", "Title", "Album", 1_700_000_000L));
            assertEquals("Token tok-123", server.authorization.get());
            JSONObject sent = new JSONObject(server.body.get());
            assertEquals("single", sent.getString("listen_type"));
            assertEquals(1_700_000_000L,
                    sent.getJSONArray("payload").getJSONObject(0).getLong("listened_at"));
        }
    }

    @Test
    void anErrorResponseIsNotCountedAsAScrobble() throws Exception {
        try (TestServer server = new TestServer()) {
            server.status = 401;
            server.answer = "{\"code\":401,\"error\":\"invalid token\"}";
            ListenBrainzApiClient client = new ListenBrainzApiClient(
                    new OkHttpClient(), "bad", server.base());
            assertFalse(client.submitSingle("A", "T", "", 1_700_000_000L));
        }
    }

    @Test
    void theScrobblerWaitsForTheListeningTimeAndSendsOnceWithTheStartTime() {
        class Fake extends ListenBrainzApiClient {
            final AtomicInteger listens = new AtomicInteger();
            final AtomicInteger nowPlaying = new AtomicInteger();
            long listenedAt;
            String artist = "";
            String title = "";
            String album = "";

            Fake() {
                super(new OkHttpClient(), "token");
            }

            @Override
            public boolean submitSingle(String a, String t, String al, long at) {
                listens.incrementAndGet();
                artist = a;
                title = t;
                album = al;
                listenedAt = at;
                return true;
            }

            @Override
            public boolean submitPlayingNow(String a, String t, String al) {
                nowPlaying.incrementAndGet();
                return true;
            }
        }

        Fake fake = new Fake();
        ListenBrainzScrobbler scrobbler = new ListenBrainzScrobbler(Runnable::run, 30);
        scrobbler.setClient(fake);
        scrobbler.setToken("token");
        scrobbler.setEnabled(true);
        long start = 1_700_000_000_000L;
        scrobbler.onTrackChanged("Artist", "Song", "Album", "station:42", start, start);
        scrobbler.onPlaybackChanged(true, start);
        scrobbler.tick(start + 10_000);
        assertEquals(1, fake.nowPlaying.get());
        assertEquals(0, fake.listens.get());

        scrobbler.tick(start + 31_000);
        assertEquals(1, fake.listens.get());
        assertEquals(start / 1000L, fake.listenedAt);
        assertEquals("Artist", fake.artist);
        assertEquals("Song", fake.title);
        assertEquals("Album", fake.album);

        // Further ticks and a reconnect of the same broadcast do not duplicate.
        scrobbler.tick(start + 70_000);
        scrobbler.onTrackChanged("Artist", "Song", "Album", "station:42", start + 80_000, start + 80_000);
        scrobbler.tick(start + 100_000);
        assertEquals(1, fake.listens.get());
        assertEquals(1, fake.nowPlaying.get());
    }
}
