package net.programmierecke.radiodroid2.importing;

import java.net.ServerSocket;
import java.net.Socket;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the production HTTP client, JSON reader and stream builder over a real socket. */
class XtreamClientTest {
    private ServerSocket server;
    private Thread serverThread;
    private String base;
    private String payload;
    private int status = 200;
    private String query;
    private boolean categoriesUnavailable;

    @BeforeEach void start() throws Exception {
        server = new ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"));
        serverThread = new Thread(() -> {
            while (!server.isClosed()) {
                try (Socket socket = server.accept()) {
                    BufferedReader input = new BufferedReader(new InputStreamReader(
                            socket.getInputStream(), StandardCharsets.UTF_8));
                    String request = input.readLine();
                    query = request.split(" ")[1].split("\\?", 2)[1];
                    String header;
                    while ((header = input.readLine()) != null && !header.isEmpty()) { }
                    boolean missingCategories = categoriesUnavailable && query.contains("action=get_live_categories");
                    byte[] body = (missingCategories ? "unavailable" : payload).getBytes(StandardCharsets.UTF_8);
                    int responseStatus = missingCategories ? 404 : status;
                    String headers = "HTTP/1.1 " + responseStatus + " Test\r\nContent-Type: application/json\r\n"
                            + "Content-Length: " + body.length + "\r\nConnection: close\r\n\r\n";
                    socket.getOutputStream().write(headers.getBytes(StandardCharsets.UTF_8));
                    socket.getOutputStream().write(body);
                } catch (java.io.IOException closed) {
                    if (!server.isClosed()) throw new AssertionError(closed);
                }
            }
        }, "XtreamTestServer");
        serverThread.start();
        base = "http://127.0.0.1:" + server.getLocalPort();
    }

    @AfterEach void stop() throws Exception { server.close(); serverThread.join(2000); }

    private XtreamClient client() {
        return new XtreamClient(new OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS).build(),
                new XtreamCredentials(base, "test/user", "test&password"));
    }

    @Test void authenticatesAndEncodesTheActualRequest() throws Exception {
        payload = "{\"user_info\":{\"auth\":1,\"status\":\"Active\"}}";
        assertTrue(client().authenticate());
        assertTrue(query.contains("username=test%2Fuser"));
        assertTrue(query.contains("password=test%26password"));
    }

    @Test void explicitRejectionIsNotANetworkFailure() throws Exception {
        payload = "{\"user_info\":{\"auth\":0}}";
        assertFalse(client().authenticate());
    }

    @Test void expiredAccountsAreNotReportedAsActive() throws Exception {
        payload = "{\"user_info\":{\"auth\":1,\"status\":\"Expired\"}}";
        assertFalse(client().authenticate());
    }

    @Test void httpFailureIsNotReportedAsIncorrectCredentials() {
        status = 503;
        payload = "Service unavailable";
        XtreamException error = assertThrows(XtreamException.class, () -> client().authenticate());
        assertEquals(XtreamException.Kind.HTTP, error.kind);
        assertEquals(503, error.httpStatus);
        assertFalse(error.getMessage().contains("password"));
    }

    @Test void malformedAccountAndCatalogueResponsesAreErrors() {
        payload = "<html>not an API</html>";
        assertEquals(XtreamException.Kind.RESPONSE,
                assertThrows(XtreamException.class, () -> client().authenticate()).kind);
        payload = "{\"error\":\"not a channel list\"}";
        assertThrows(XtreamException.class, () -> client().getLiveStreams(null));
    }

    @Test void providerChannelsBecomeUsableDistinctStableImports() throws Exception {
        payload = "[{\"stream_id\":32,\"name\":\"Radio: Grateful Dead\",\"category_id\":7},"
                + "{\"stream_id\":33,\"name\":\"Radio: Grateful Dead\",\"category_id\":7}]";
        List<ImportStation> stations = client().getLiveStreams("7");
        assertEquals(2, stations.size());
        assertTrue(stations.get(0).isUsable());
        assertNotEquals(stations.get(0).stationUuid, stations.get(1).stationUuid);
        assertEquals("32", stations.get(0).xtreamStreamId);
        assertEquals("", stations.get(0).xmPlaylistChannelId);
        assertTrue(query.contains("action=get_live_streams"));
        assertTrue(query.contains("category_id=7"));
        assertEquals(stations.get(0).stationUuid, client().getLiveStreams("7").get(0).stationUuid);
    }

    @Test void transportFailureHasASafeSeparateCategory() throws Exception {
        server.close();
        XtreamException error = assertThrows(XtreamException.class, () -> client().authenticate());
        assertEquals(XtreamException.Kind.NETWORK, error.kind);
        assertEquals("Xtream NETWORK", error.getMessage());
    }
    @Test void advertisedHlsIsUsedWhenTheActualProviderRowOmitsItsExtension() throws Exception {
        XtreamClient client = client();
        payload = "{\"user_info\":{\"auth\":1,\"status\":\"Active\",\"allowed_output_formats\":[\"m3u8\",\"ts\",\"rtmp\"]}}";
        assertTrue(client.authenticate());
        payload = "[{\"stream_id\":32,\"name\":\"Radio: Grateful Dead\",\"direct_source\":\"\",\"category_id\":7}]";
        ImportStation station = client.getLiveStreams(null).get(0);
        assertTrue(station.streamUrl.endsWith("/32.m3u8"));
        assertTrue(station.hls);
    }

    @Test void aDisplayOrdinalIsNotAProviderStreamIdentity() throws Exception {
        payload = "[{\"num\":1,\"name\":\"Missing stream identity\"}]";
        assertTrue(client().getLiveStreams(null).isEmpty());
    }

    @Test void unsupportedCategoryLabelsDoNotHideAValidLiveCatalogue() throws Exception {
        categoriesUnavailable = true;
        payload = "[{\"stream_id\":32,\"name\":\"Grateful Dead\",\"category_id\":7}]";
        List<ImportStation> stations = client().getLiveCatalog();
        assertEquals(1, stations.size());
        assertEquals("7", stations.get(0).group);
    }

}
