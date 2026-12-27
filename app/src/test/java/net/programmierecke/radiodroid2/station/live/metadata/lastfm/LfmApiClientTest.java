package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The signing of the Last.fm calls.
 */
class LfmApiClientTest {

    /** The MD5 of a text, calculated the same way the client does it. */
    private static String md5(String text) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("MD5");
        byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder builder = new StringBuilder();
        for (byte b : bytes) {
            builder.append(Character.forDigit((b >> 4) & 0xF, 16));
            builder.append(Character.forDigit(b & 0xF, 16));
        }
        return builder.toString();
    }

    @Test
    void theParametersAreSortedAndTheSecretIsAppended() throws Exception {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("b", "2");
        parameters.put("a", "1");

        // Sorted: a1, then b2, then the secret.
        assertEquals(md5("a1b2secret"), LfmApiClient.sign(parameters, "secret"));
    }

    @Test
    void theOrderOfTheParametersDoesNotMatter() {
        Map<String, String> first = new HashMap<>();
        first.put("artist", "Test");
        first.put("track", "Song");

        Map<String, String> second = new HashMap<>();
        second.put("track", "Song");
        second.put("artist", "Test");

        assertEquals(LfmApiClient.sign(first, "secret"), LfmApiClient.sign(second, "secret"));
    }

    @Test
    void theSignatureIsThirtyTwoHexCharacters() {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "track.scrobble");

        String signature = LfmApiClient.sign(parameters, "secret");

        assertEquals(32, signature.length());
        assertTrue(signature.matches("[0-9a-f]{32}"));
    }

    @Test
    void aDifferentSecretGivesADifferentSignature() {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "track.scrobble");

        assertNotEquals(LfmApiClient.sign(parameters, "one"), LfmApiClient.sign(parameters, "two"));
    }

    @Test
    void theParametersWithoutANameArePartOfTheSignature() {
        TreeMap<String, String> withName = new TreeMap<>();
        withName.put("artist", "Test");

        TreeMap<String, String> withoutName = new TreeMap<>();
        withoutName.put("album", "Test");

        assertNotEquals(LfmApiClient.sign(withName, "secret"), LfmApiClient.sign(withoutName, "secret"));
    }

    private static String formValue(FormBody form, String name) {
        for (int i = 0; i < form.size(); i++) {
            if (name.equals(form.name(i))) {
                return form.value(i);
            }
        }
        return null;
    }

    @Test
    void formatAndCallbackAreExcludedFromSignature() throws Exception {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("api_key", "mykey");
        parameters.put("method", "auth.getMobileSession");
        parameters.put("username", "alice");
        parameters.put("password", "s3cr3t");
        parameters.put("format", "json");
        parameters.put("callback", "cb");

        assertEquals(
                md5("api_keymykeymethodauth.getMobileSessionpasswords3cr3tusernamealicesecret"),
                LfmApiClient.sign(parameters, "secret"));
    }

    @Test
    void getMobileSessionUsesPostFormBodyAndValidSignature() throws Exception {
        AtomicReference<Request> captured = new AtomicReference<>();
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    captured.set(chain.request());
                    return new Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(
                                    "{\"session\":{\"name\":\"alice\",\"key\":\"sk-123\"}}",
                                    MediaType.parse("application/json")))
                            .build();
                })
                .build();

        LfmApiClient client = new LfmApiClient(fake, "mykey", "secret");
        String sessionKey = client.getMobileSession("alice", "s3cr3t");

        assertEquals("sk-123", sessionKey);
        Request request = captured.get();
        assertEquals("POST", request.method());
        assertNull(request.url().query());
        assertTrue(request.body() instanceof FormBody);
        FormBody form = (FormBody) request.body();
        assertEquals("auth.getMobileSession", formValue(form, "method"));
        assertEquals("json", formValue(form, "format"));
        assertEquals(
                md5("api_keymykeymethodauth.getMobileSessionpasswords3cr3tusernamealicesecret"),
                formValue(form, "api_sig"));
    }

    @Test
    void scrobbleAndNowPlayingUsePostFormBody() throws Exception {
        AtomicReference<Request> captured = new AtomicReference<>();
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    captured.set(chain.request());
                    return new Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(
                                    "{\"nowplaying\":{},\"scrobbles\":{}}",
                                    MediaType.parse("application/json")))
                            .build();
                })
                .build();

        LfmApiClient client = new LfmApiClient(fake, "mykey", "secret");
        assertTrue(client.updateNowPlaying("sk-123", "Artist", "Track", null, 1700000000L, 0));
        assertEquals("POST", captured.get().method());
        assertTrue(captured.get().body() instanceof FormBody);
        FormBody npForm = (FormBody) captured.get().body();
        assertEquals(
                md5("api_keymykeyartistArtistmethodtrack.updateNowPlayingsksk-123timestamp1700000000trackTracksecret"),
                formValue(npForm, "api_sig"));

        assertTrue(client.scrobble("sk-123", "Artist", "Track", "Album", 1700000000L, 180));
        assertEquals("POST", captured.get().method());
        assertTrue(captured.get().body() instanceof FormBody);
        FormBody scrobbleForm = (FormBody) captured.get().body();
        assertEquals(
                md5("albumAlbumapi_keymykeyartistArtistduration180methodtrack.scrobblesksk-123timestamp1700000000trackTracksecret"),
                formValue(scrobbleForm, "api_sig"));
    }
}
