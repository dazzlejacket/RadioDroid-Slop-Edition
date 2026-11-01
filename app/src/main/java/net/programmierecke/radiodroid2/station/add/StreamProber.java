package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.logging.AppLog;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLException;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Asks a server whether an address serves a radio stream.
 *
 * <p>The question is asked with a HEAD first, because a HEAD does not carry
 * the sound of the station with it. Many servers of streams refuse a HEAD or
 * answer it with a failure, so a GET follows. The body of the GET is read
 * only as far as the first few bytes and the answer is closed at once: the
 * stream of a radio station does not end, and the app must not pull it into
 * the memory of the device.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that the
 * rules of the answer can be checked in a unit test. The reading of the
 * documents of the web is left to the caller, so that the search can be
 * checked without a network.</p>
 */
public class StreamProber {

    private static final String TAG = "StreamProber";

    /**
     * How many bytes of the answer of a GET are read.
     *
     * <p>The bytes are only read to see what the stream begins with. The
     * answer of a stream has no end, so the reading stops here and the
     * answer is closed.</p>
     */
    public static final int PROBE_BYTES = 64;

    /** How many places a request may be sent to. */
    public static final int MAX_REDIRECTS = 5;

    /** The answer of the server to the question about an address. */
    public static final class ProbeResult {
        /** Whether the address serves a radio stream. */
        public final boolean playable;
        /** The name of the kind of the answer of the server, may be empty. */
        @NonNull
        public final String contentType;
        /** The address that the server answered, may be empty. */
        @NonNull
        public final String finalUrl;
        /** The number of the answer of the server, or 0 when there was none. */
        public final int statusCode;
        /** Whether the server refused the address with a handshake of TLS. */
        public final boolean tlsBlocked;
        /** The place that the server sends the question to, may be empty. */
        @NonNull
        public final String redirectTo;

        ProbeResult(boolean playable, @Nullable String contentType, @Nullable String finalUrl,
                    int statusCode, boolean tlsBlocked) {
            this(playable, contentType, finalUrl, statusCode, tlsBlocked, null);
        }

        ProbeResult(boolean playable, @Nullable String contentType, @Nullable String finalUrl,
                    int statusCode, boolean tlsBlocked, @Nullable String redirectTo) {
            this.playable = playable;
            this.contentType = contentType == null ? "" : contentType;
            this.finalUrl = finalUrl == null ? "" : finalUrl;
            this.statusCode = statusCode;
            this.tlsBlocked = tlsBlocked;
            this.redirectTo = redirectTo == null ? "" : redirectTo;
        }
    }

    private final OkHttpClient client;

    /**
     * The prober.
     *
     * <p>The client that is given must not follow a redirect on its own: the
     * bound on the chain of the redirects lives in this class, and a chain
     * that is too long has to be given up on here.</p>
     *
     * @param client the client of the app.
     */
    public StreamProber(@NonNull OkHttpClient client) {
        this.client = client.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
    }

    /**
     * Asks a server whether an address serves a radio stream.
     *
     * @param url the address to ask about.
     * @return the answer of the server.
     */
    @NonNull
    public ProbeResult probe(@NonNull String url) {
        ProbeResult head = ask(url, "HEAD");
        if (head.playable) {
            return head;
        }
        if (head.tlsBlocked) {
            return head;
        }
        // A HEAD that did not answer with a stream does not prove that the
        // address does not serve one. Many servers of streams refuse a HEAD,
        // and some of them answer it with a kind of content that they do not
        // use for a GET.
        ProbeResult get = ask(url, "GET");
        if (get.playable) {
            return get;
        }
        return head.statusCode > 0 ? head : get;
    }

    /**
     * Asks a server in one way.
     *
     * <p>A redirect is followed by hand, so that the chain of the redirects
     * has a bound and so that the app sees where the server sends it. A
     * redirect to a host of the network of the user is not followed: only the
     * host that the question started at may be asked, and only when it is a
     * host of a private network.</p>
     *
     * @param url    the address to ask about.
     * @param method the way to ask in.
     * @return the answer of the server.
     */
    @NonNull
    private ProbeResult ask(@NonNull String url, @NonNull String method) {
        String current = url;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            ProbeResult result = askOnce(current, method);
            if (result.redirectTo.isEmpty()) {
                return result;
            }
            if (hop == MAX_REDIRECTS) {
                AppLog.w(TAG, "the address answered with too many redirects");
                return new ProbeResult(false, result.contentType, result.finalUrl,
                        result.statusCode, false, null);
            }
            current = result.redirectTo;
        }
        return new ProbeResult(false, null, url, 0, false);
    }

    /**
     * Asks a server once, without following a redirect.
     *
     * @param url    the address to ask about.
     * @param method the way to ask in.
     * @return the answer of the server.
     */
    @NonNull
    private ProbeResult askOnce(@NonNull String url, @NonNull String method) {
        Request.Builder builder = new Request.Builder().url(url);
        if ("HEAD".equals(method)) {
            builder.head();
        } else {
            builder.get();
        }
        Request request = builder.build();
        Response response = null;
        try {
            response = client.newCall(request).execute();
            int status = response.code();
            String type = response.header("Content-Type");
            String finalUrl = response.request().url().toString();
            boolean playable = isPlayable(status, type);
            if (!playable && "GET".equals(method)) {
                // The kind of the answer may be missing even though the
                // server sends a stream. The first bytes tell more.
                playable = looksLikeStream(response.body());
            }
            AppLog.d(TAG, method + " " + url + " -> " + status + " (" + type + ")");
            return new ProbeResult(playable, type, finalUrl, status, false,
                    redirectTo(response, url));
        } catch (SSLException e) {
            AppLog.w(TAG, "the server refused the handshake of TLS");
            return new ProbeResult(false, null, url, 0, true);
        } catch (IOException e) {
            AppLog.w(TAG, "the address could not be reached: " + e.getMessage());
            return new ProbeResult(false, null, url, 0, false);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    /**
     * The place that the server sends the question to.
     *
     * <p>An empty text means that the server does not send the question
     * somewhere else, or that the place it names is not one that the app may
     * ask.</p>
     *
     * @param response the answer of the server.
     * @param url      the address that was asked.
     * @return the address to ask next, or an empty text.
     */
    @NonNull
    private static String redirectTo(@NonNull Response response, @NonNull String url) {
        int status = response.code();
        if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
            return "";
        }
        String location = response.header("Location");
        if (location == null || location.trim().isEmpty()) {
            return "";
        }
        HttpUrl target;
        try {
            target = response.request().url().resolve(location.trim());
        } catch (IllegalArgumentException e) {
            return "";
        }
        if (target == null) {
            return "";
        }
        String address = target.toString();
        if (!PrivateAddress.isAllowed(address, PrivateAddress.authorityOf(url))) {
            AppLog.d(TAG, "the server sends the question to an address that is not asked");
            return "";
        }
        return address;
    }

    /**
     * Whether the answer of the server says that it serves a radio stream.
     *
     * @param status the number of the answer.
     * @param type   the name of the kind of the answer, may be null.
     * @return true when the answer may be played.
     */
    static boolean isPlayable(int status, @Nullable String type) {
        if (status < 200 || status >= 300) {
            return false;
        }
        if (StreamType.isCertainlyOther(type)) {
            return false;
        }
        return StreamType.isPlayable(type);
    }

    /**
     * Whether the first bytes of an answer are the beginning of a stream.
     *
     * <p>A server of streams often names nothing at all. The sound of a
     * station begins with a few bytes that are known: the frame of an
     * icecast, the page of an icecast, the name of a stream of a shoutcast.
     * </p>
     *
     * @param body the body of the answer, may be null.
     * @return true when the bytes look like the beginning of a stream.
     */
    static boolean looksLikeStream(@Nullable ResponseBody body) {
        if (body == null) {
            return false;
        }
        byte[] head = new byte[PROBE_BYTES];
        int read = 0;
        try (InputStream stream = body.byteStream()) {
            int n = stream.read(head, 0, head.length);
            read = n;
        } catch (IOException e) {
            return false;
        }
        if (read <= 0) {
            return false;
        }
        return looksLikeStream(head, read);
    }

    /**
     * Whether the bytes are the beginning of a radio stream.
     *
     * @param head the bytes to look at.
     * @param length the number of the bytes.
     * @return true when the bytes look like the beginning of a stream.
     */
    static boolean looksLikeStream(byte[] head, int length) {
        if (head == null || length < 4) {
            return false;
        }
        // The frame of an icecast: the word "ICY" and the version.
        if (head[0] == 'I' && head[1] == 'C' && head[2] == 'Y') {
            return true;
        }
        // The name of a stream of a shoutcast: the word "ICY" too, or the
        // length of the answer of a shoutcast.
        if (head[0] == 'O' && head[1] == 'g' && head[2] == 'g' && head[3] == 'S') {
            return true;
        }
        // The name of a stream of an icecast in a page.
        if (head[0] == 's' && head[1] == 'o' && head[2] == 'u' && head[3] == 'r'
                && length >= 11 && new String(head, 0, 11, java.nio.charset.StandardCharsets.US_ASCII)
                .equals("source url=")) {
            return true;
        }
        // The ID3 of a file that carries a song.
        if (head[0] == 'I' && head[1] == 'D' && head[2] == '3') {
            return true;
        }
        // The frame of an MPEG: the first byte holds the version and the
        // layer, the second one the kind of the frame.
        if ((head[0] & 0xE0) == 0xE0) {
            return true;
        }
        // The frame of an AAC in an ADTS.
        if ((head[0] & 0xF6) == 0xF0) {
            return true;
        }
        return false;
    }

    /**
     * A client that answers in a short time.
     *
     * <p>The search for a stream asks many addresses in a row. A server that
     * does not answer must not hold the search for minutes. The client does
     * not follow a redirect on its own, because the bound on the chain of
     * the redirects lives in the prober.</p>
     *
     * @param client the client of the app.
     * @return the client with the short times.
     */
    @NonNull
    public static OkHttpClient withProbeTimeouts(@NonNull OkHttpClient client) {
        return client.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
    }
}
