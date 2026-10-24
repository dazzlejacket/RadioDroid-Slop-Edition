package net.programmierecke.radiodroid2.webdav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The WebDAV client against a fake server.
 *
 * <p>The fake server answers with the queued status codes, so every branch of
 * the client - the happy path, the authentication failure, the missing folder
 * and the missing file - can be exercised without a network.</p>
 */
class WebDavClientTest {

    private static final String BASE = "https://example.org/dav/";

    /** A fake WebDAV server that answers with queued status codes. */
    private static final class FakeServer implements Interceptor {
        final Map<String, Deque<Integer>> codes = new HashMap<>();
        final Map<String, String> bodies = new HashMap<>();
        final List<String> requests = new ArrayList<>();
        final List<String> authorizations = new ArrayList<>();

        void queue(String key, int... statusCodes) {
            Deque<Integer> deque = codes.computeIfAbsent(key, k -> new ArrayDeque<>());
            for (int code : statusCodes) {
                deque.addLast(code);
            }
        }

        @Override
        public Response intercept(Chain chain) throws IOException {
            Request request = chain.request();
            String key = request.method() + " " + request.url().encodedPath();
            requests.add(key);
            authorizations.add(request.header("Authorization"));

            int code = 404;
            Deque<Integer> deque = codes.get(key);
            if (deque != null && !deque.isEmpty()) {
                code = deque.removeFirst();
            }
            String body = bodies.getOrDefault(key, "");

            return new Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("test")
                    .body(ResponseBody.create(MediaType.parse("text/plain"), body))
                    .build();
        }
    }

    private static WebDavClient clientFor(FakeServer server) {
        WebDavSettings settings = new WebDavSettings(BASE, "user", "secret");
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(server).build();
        return new WebDavClient(settings, http);
    }

    @Test
    void aReachableServerPassesTheConnectionCheck() throws Exception {
        FakeServer server = new FakeServer();
        server.queue("PROPFIND /dav/", 207);

        clientFor(server).ensureConnection();

        assertEquals(1, server.requests.size());
        assertTrue(server.requests.get(0).startsWith("PROPFIND"));
    }

    @Test
    void theCredentialsAreSent() throws Exception {
        FakeServer server = new FakeServer();
        server.queue("PROPFIND /dav/", 207);

        clientFor(server).ensureConnection();

        assertNotNull(server.authorizations.get(0));
        assertTrue(server.authorizations.get(0).startsWith("Basic "));
    }

    @Test
    void aMissingFolderIsCreated() throws Exception {
        FakeServer server = new FakeServer();
        server.queue("PROPFIND /dav/", 404, 207);
        server.queue("MKCOL /dav/", 201);

        clientFor(server).ensureConnection();

        assertTrue(server.requests.contains("MKCOL /dav/"));
        assertEquals(2, server.requests.stream().filter(r -> r.startsWith("PROPFIND")).count());
    }

    @Test
    void aWrongPasswordIsReported() {
        FakeServer server = new FakeServer();
        server.queue("PROPFIND /dav/", 401);

        WebDavException exception = assertThrows(WebDavException.class,
                () -> clientFor(server).ensureConnection());
        assertEquals(WebDavException.Kind.AUTHENTICATION, exception.getKind());
    }

    @Test
    void aForbiddenServerIsReported() {
        FakeServer server = new FakeServer();
        server.queue("PROPFIND /dav/", 403);

        WebDavException exception = assertThrows(WebDavException.class,
                () -> clientFor(server).ensureConnection());
        assertEquals(WebDavException.Kind.PERMISSION, exception.getKind());
    }

    @Test
    void aServerWithoutWebDavIsReported() {
        FakeServer server = new FakeServer();
        server.queue("PROPFIND /dav/", 405);

        WebDavException exception = assertThrows(WebDavException.class,
                () -> clientFor(server).ensureConnection());
        assertEquals(WebDavException.Kind.PROTOCOL, exception.getKind());
    }

    @Test
    void aFileIsUploaded() throws Exception {
        FakeServer server = new FakeServer();
        server.queue("PUT /dav/favourites.m3u", 201);

        File file = File.createTempFile("upload", ".m3u");
        Files.write(file.toPath(), "#EXTM3U\n".getBytes(StandardCharsets.UTF_8));

        clientFor(server).upload(WebDavBackupType.FAVORITES, file);

        assertTrue(server.requests.contains("PUT /dav/favourites.m3u"));
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    @Test
    void aMissingFolderDuringTheUploadIsCreated() throws Exception {
        FakeServer server = new FakeServer();
        server.queue("PUT /dav/favourites.m3u", 409, 201);
        server.queue("MKCOL /dav/", 201);

        File file = File.createTempFile("upload", ".m3u");
        Files.write(file.toPath(), "#EXTM3U\n".getBytes(StandardCharsets.UTF_8));

        clientFor(server).upload(WebDavBackupType.FAVORITES, file);

        assertTrue(server.requests.contains("MKCOL /dav/"));
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    @Test
    void aFileIsDownloaded() throws Exception {
        FakeServer server = new FakeServer();
        server.queue("GET /dav/favourites.m3u", 200);
        server.bodies.put("GET /dav/favourites.m3u", "#EXTM3U\nhttp://example.org/s\n");

        File directory = Files.createTempDirectory("webdav").toFile();
        File downloaded = clientFor(server).download(WebDavBackupType.FAVORITES, directory);

        assertTrue(downloaded.exists());
        assertEquals("#EXTM3U\nhttp://example.org/s\n",
                new String(Files.readAllBytes(downloaded.toPath()), StandardCharsets.UTF_8));
        //noinspection ResultOfMethodCallIgnored
        downloaded.delete();
    }

    @Test
    void aMissingFileIsReported() {
        FakeServer server = new FakeServer();
        server.queue("GET /dav/favourites.m3u", 404);

        File directory = new File(System.getProperty("java.io.tmpdir"));
        WebDavException exception = assertThrows(WebDavException.class,
                () -> clientFor(server).download(WebDavBackupType.FAVORITES, directory));
        assertEquals(WebDavException.Kind.NOT_FOUND, exception.getKind());
    }

    @Test
    void aFileThatIsAlreadyGoneIsNotAnError() throws Exception {
        FakeServer server = new FakeServer();
        server.queue("DELETE /dav/favourites.m3u", 404);

        clientFor(server).delete(WebDavBackupType.FAVORITES);

        assertTrue(server.requests.contains("DELETE /dav/favourites.m3u"));
    }

    @Test
    void theBackupFileNamesAreTheOnlyAllowedOnes() {
        assertEquals("favourites.m3u", WebDavBackupType.FAVORITES.getFileName());
        assertEquals("settings.json", WebDavBackupType.SETTINGS.getFileName());
        assertEquals(WebDavBackupType.FAVORITES, WebDavBackupType.fromFileName("favourites.m3u"));
        assertEquals(null, WebDavBackupType.fromFileName("../../etc/passwd"));
    }
}
