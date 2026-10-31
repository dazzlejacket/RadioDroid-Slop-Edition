package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Bounded background discovery; produces tracks for the existing normalizer, never plays audio. */
public final class MetadataDiscovery implements AutoCloseable {
    public interface Listener {
        void onResult(long generation, DiscoveryTrack track);
    }

    private static final class Source {
        final HttpUrl url;
        final String kind, identity;
        final long cachedAt;

        Source(HttpUrl url, String kind, String identity) {
            this.url = url;
            this.kind = kind;
            this.identity = identity;
            cachedAt = System.currentTimeMillis();
        }
    }

    private final OkHttpClient client;
    private final DiscoveryRegistry registry;
    private final Listener listener;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final UndatedTrackLease undatedLease = new UndatedTrackLease();
    private final Map<String, Source> cache = new LinkedHashMap<>();
    private final Map<String, Long> cooldowns = new LinkedHashMap<>();
    private ScheduledFuture<?> pending;
    private Call active;
    private long generation;
    private String selection = "";
    private boolean closed;
    private final long initialDelayMillis;
    private final boolean directNetwork;

    public MetadataDiscovery(OkHttpClient shared, DiscoveryRegistry registry, Listener listener) {
        this(shared, registry, listener, 15_000);
    }

    MetadataDiscovery(OkHttpClient shared, DiscoveryRegistry registry, Listener listener,
                      long initialDelayMillis) {
        this.initialDelayMillis = initialDelayMillis;
        // Do not bypass a user's configured proxy. Remote DNS cannot enforce our private-host guard.
        this.directNetwork = shared.proxy() == null || shared.proxy().type() == Proxy.Type.DIRECT;
        this.registry = registry;
        this.listener = listener;
        // A separate pool forces the guarded DNS lookup even if playback already connected to a LAN IP.
        // Redirects and proxies cannot bypass address validation. No playback credentials/cookies are copied.
        OkHttpClient.Builder builder = shared.newBuilder()
                .connectionPool(new okhttp3.ConnectionPool())
                .proxy(Proxy.NO_PROXY)
                .cookieJar(okhttp3.CookieJar.NO_COOKIES)
                .authenticator(okhttp3.Authenticator.NONE)
                .proxyAuthenticator(okhttp3.Authenticator.NONE)
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(3, TimeUnit.SECONDS)
                .dns(host -> {
                    List<InetAddress> addresses = Dns.SYSTEM.lookup(host);
                    for (InetAddress address : addresses) {
                        if (!DiscoverySecurity.publicAddress(address)) {
                            throw new UnknownHostException("Non-public metadata destination");
                        }
                    }
                    return addresses;
                });
        client = builder.build();
    }

    /** Called on playback/config changes. Cancellation and generation change are immediate. */
    public synchronized void select(String streamUrl, String mode, String manualId, boolean enabled) {
        String next = enabled ? mode + "\n" + manualId + "\n" + streamUrl : "";
        if (closed || next.equals(selection)) return;
        selection = next;
        generation++;
        if (pending != null) pending.cancel(true);
        if (active != null) active.cancel();
        active = null;
        HttpUrl stream = streamUrl == null ? null : HttpUrl.parse(streamUrl);
        boolean exactRegisteredQuery = stream != null && registry.find(stream, "") != null
                && DiscoverySecurity.allowedUrl(stream.newBuilder().query(null).build());
        if (!enabled || !directNetwork || "disabled".equals(mode)
                || (!PlatformEndpointResolver.safeStream(stream) && !exactRegisteredQuery)) return;
        long token = generation;
        pending = worker.schedule(() -> poll(token, stream, mode, manualId, 0),
                initialDelayMillis, TimeUnit.MILLISECONDS);
    }

    public synchronized boolean isCurrent(long token) {
        return !closed && token == generation;
    }

    private void poll(long token, HttpUrl stream, String mode, String manualId, int failures) {
        if (!isCurrent(token)) return;
        String cooldownKey = mode + "\n" + manualId + "\n" + stream;
        Long retryAt = cooldowns.get(cooldownKey);
        if (retryAt != null && retryAt > System.currentTimeMillis()) {
            synchronized (this) {
                if (isCurrent(token)) pending = worker.schedule(
                        () -> poll(token, stream, mode, manualId, failures),
                        retryAt - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
            }
            return;
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        DiscoveryTrack track = null;
        Source successful = null;
        try {
            DiscoveryRegistry.Entry entry = registry.find(stream, "manual".equals(mode) ? manualId : "");
            Source remembered = cache.get(stream.toString());
            if (remembered != null && System.currentTimeMillis() - remembered.cachedAt > 12 * 3600_000L) {
                cache.remove(stream.toString());
                remembered = null;
            }
            if ("manual".equals(mode) && manualId.isEmpty()) return;
            Source registered = entry == null ? null : new Source(entry.endpoint, entry.kind, entry.identity);
            java.util.List<Source> candidates = new java.util.ArrayList<>();
            if ("manual".equals(mode)) {
                candidates.add(registered);
            } else {
                candidates.add(remembered);
                candidates.add(registered);
                for (PlatformEndpointResolver.Endpoint endpoint : PlatformEndpointResolver.resolve(stream)) {
                    candidates.add(new Source(endpoint.url, endpoint.kind, ""));
                }
            }
            int[] requests = {0};
            java.util.Set<String> visited = new java.util.HashSet<>();
            for (Source source : candidates) {
                if (source == null || !visited.add(source.url.toString())) continue;
                if (requests[0] >= 4 || System.nanoTime() >= deadline || !isCurrent(token)) break;
                track = fetch(token, source, stream, deadline, requests);
                if (track != null && !undatedLease.accept(stream + "\n" + source.url,
                        track, TimeUnit.NANOSECONDS.toMillis(System.nanoTime()))) track = null;
                if (track != null) {
                    successful = source;
                    break;
                }
            }
        } catch (RuntimeException invalidSource) {
            // A source can fail independently of playback.
        }
        if (!isCurrent(token)) return;
        if (successful != null) {
            if (cache.size() >= 64) cache.remove(cache.keySet().iterator().next());
            cache.put(stream.toString(), successful);
        }
        listener.onResult(token, track);
        int nextFailures = track == null ? Math.min(failures + 1, 5) : 0;
        long delay = track != null && successful.kind.equals("instant-audio")
                ? 60 : pollDelaySeconds(nextFailures);
        if (track == null) {
            if (cooldowns.size() >= 64) cooldowns.remove(cooldowns.keySet().iterator().next());
            cooldowns.put(cooldownKey, System.currentTimeMillis() + delay * 1000);
        } else {
            cooldowns.remove(cooldownKey);
        }
        synchronized (this) {
            if (isCurrent(token)) {
                pending = worker.schedule(() -> poll(token, stream, mode, manualId, nextFailures),
                        delay, TimeUnit.SECONDS);
            }
        }
    }

    static long pollDelaySeconds(int failures) {
        return failures <= 0 ? 30 : Math.min(900, 60L << Math.min(5, failures));
    }

    private static final class Document {
        final String type, text;
        Document(String type, String text) { this.type = type; this.text = text; }
    }

    private DiscoveryTrack fetch(long token, Source source, HttpUrl stream, long deadline, int[] requests) {
        Document document = fetchDocument(token, source.url, deadline, requests);
        if (document == null) return null;
        long now = System.currentTimeMillis();
        String kind = source.kind.equals("shoutcast-json") && (document.type.startsWith("text/xml")
                || document.type.startsWith("application/xml")) ? "shoutcast" : source.kind;
        DiscoveryTrack track = DiscoveryParsers.parse(kind, document.type, document.text,
                stream, source.identity, now);
        if (track != null && kind.equals("shoutcast-json")) {
            try {
                org.json.JSONObject bound = ShoutcastJsonParser.match(document.text, stream);
                HttpUrl historyUrl = source.url.newBuilder().encodedPath("/played")
                        .query("sid=" + bound.getInt("id") + "&type=json").build();
                Document history = fetchDocument(token, historyUrl, deadline, requests);
                if (history != null && history.type.toLowerCase(java.util.Locale.ROOT).startsWith("application/json")) {
                    track = ShoutcastJsonParser.history(document.text, history.text, stream);
                    if (track == null || !track.fresh(now)) return null;
                }
            } catch (Exception malformedHistory) {
                return null;
            }
        }
        return track == null ? null : track.withBindingKey(source.kind + "\n" + source.url);
    }

    private Document fetchDocument(long token, HttpUrl url, long deadline, int[] requests) {
        if (requests[0] >= 4 || System.nanoTime() >= deadline || !isCurrent(token)) return null;
        requests[0]++;
        Call call = client.newCall(new Request.Builder().url(url)
                .header("Accept", "application/json,application/xml,text/xml")
                .header("Cache-Control", "no-cache").build());
        call.timeout().timeout(Math.max(1, Math.min(3000,
                TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()))), TimeUnit.MILLISECONDS);
        synchronized (this) {
            if (!isCurrent(token)) return null;
            active = call;
        }
        try (Response response = call.execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null || body.contentLength() > 262144) return null;
            String type = response.header("Content-Type", "");
            if (!type.startsWith("application/json") && !type.startsWith("application/xml")
                    && !type.startsWith("text/xml")) return null;
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = body.byteStream().read(buffer)) != -1) {
                if (data.size() + count > 262144 || !isCurrent(token)) return null;
                data.write(buffer, 0, count);
            }
            return new Document(type, new String(data.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException unavailable) {
            return null;
        } finally {
            synchronized (this) {
                if (active == call) active = null;
            }
        }
    }

    @Override public synchronized void close() {
        closed = true;
        generation++;
        if (active != null) active.cancel();
        if (pending != null) pending.cancel(true);
        worker.shutdownNow();
    }
}
