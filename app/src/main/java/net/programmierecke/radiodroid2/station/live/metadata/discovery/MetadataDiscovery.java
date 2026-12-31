package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import net.programmierecke.radiodroid2.http.MetadataHttpClient;

import okhttp3.Call;
import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Bounded background discovery; produces tracks for the existing normalizer, never plays audio. */
public final class MetadataDiscovery implements AutoCloseable {
    public interface Listener {
        /**
         * The outcome of one lookup.
         *
         * @param generation        the selection the outcome belongs to
         * @param track             the track that was found, or {@code null}
         * @param authoritativeEmpty true when the source itself says that no
         *                           song is playing (for example an air break);
         *                           false when the lookup merely failed
         */
        void onResult(long generation, DiscoveryTrack track, boolean authoritativeEmpty);
    }

    /** Supplies the player's current buffered audio ahead of playhead, in milliseconds. */
    public interface BufferDelayProvider {
        long getBufferedAudioMillis();
    }

    private final OkHttpClient client;
    private final DiscoveryRegistry registry;
    private final SourceBindingStore bindings;
    private final Listener listener;
    private final BufferDelayProvider bufferDelayProvider;
    private final KexpPlaySynchronizer kexpSynchronizer = new KexpPlaySynchronizer();
    private final KoopNowPlayingClient koopClient = new KoopNowPlayingClient();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final UndatedTrackLease undatedLease = new UndatedTrackLease();
    private final Map<String, Long> cooldowns = new LinkedHashMap<>();
    /** The place that was proven for a stream in this run of the app. */
    private final Map<String, SourceCandidate> cache = new LinkedHashMap<>();
    private ScheduledFuture<?> pending;
    private Call active;
    private long generation;
    private String selection = "";
    private boolean closed;
    private final long initialDelayMillis;
    private final boolean directNetwork;
    private StationFacts facts = new StationFacts(null, null, "");
    private String mode = "disabled";
    private String manualId = "";
    private boolean selectedAuthoritativeNowPlaying;

    public MetadataDiscovery(OkHttpClient shared, DiscoveryRegistry registry, Listener listener) {
        this(shared, registry, null, listener, () -> 0L, 15_000);
    }

    public MetadataDiscovery(OkHttpClient shared, DiscoveryRegistry registry,
                             @Nullable SourceBindingStore bindings, Listener listener) {
        this(shared, registry, bindings, listener, () -> 0L, 15_000);
    }

    public MetadataDiscovery(OkHttpClient shared, DiscoveryRegistry registry,
                             @Nullable SourceBindingStore bindings, Listener listener,
                             @Nullable BufferDelayProvider bufferDelayProvider) {
        this(shared, registry, bindings, listener, bufferDelayProvider, 15_000);
    }

    MetadataDiscovery(OkHttpClient shared, DiscoveryRegistry registry, Listener listener,
                      long initialDelayMillis) {
        this(shared, registry, null, listener, () -> 0L, initialDelayMillis);
    }

    MetadataDiscovery(OkHttpClient shared, DiscoveryRegistry registry,
                      @Nullable SourceBindingStore bindings, Listener listener,
                      long initialDelayMillis) {
        this(shared, registry, bindings, listener, () -> 0L, initialDelayMillis);
    }

    MetadataDiscovery(OkHttpClient shared, DiscoveryRegistry registry,
                      @Nullable SourceBindingStore bindings, Listener listener,
                      @Nullable BufferDelayProvider bufferDelayProvider,
                      long initialDelayMillis) {
        this.initialDelayMillis = initialDelayMillis;
        // Do not bypass a user's configured proxy. Remote DNS cannot enforce our private-host guard.
        this.directNetwork = shared.proxy() == null || shared.proxy().type() == Proxy.Type.DIRECT;
        this.registry = registry;
        this.bindings = bindings;
        this.listener = listener;
        this.bufferDelayProvider = bufferDelayProvider == null ? () -> 0L : bufferDelayProvider;
        // The client of the lookup has its own guards: no address of a
        // private network, no cookie, no redirect, and a trust that can read
        // a site whose server does not send the whole chain of its
        // certificate.
        client = MetadataHttpClient.build(shared);
    }

    /** Called on playback/config changes. Cancellation and generation change are immediate. */
    public synchronized void select(@Nullable String streamUrl, String mode, String manualId, boolean enabled) {
        selectStation(new StationFacts(streamUrl == null ? null : HttpUrl.parse(streamUrl), null, ""),
                mode, manualId, enabled);
    }

    /**
     * Called on playback/config changes, with everything that is known about
     * the station.
     *
     * @param facts    the stream, the site and the name of the station
     * @param mode     "automatic", "manual" or "disabled"
     * @param manualId the place that the user named, may be empty
     * @param enabled  whether the lookup may run at all
     */
    public synchronized void selectStation(@NonNull StationFacts facts, String mode, String manualId,
                                           boolean enabled) {
        String next = enabled ? mode + "\n" + manualId + "\n" + facts.streamUrl + "\n"
                + facts.homePageUrl + "\n" + facts.name : "";
        if (closed || next.equals(selection)) return;
        selection = next;
        generation++;
        if (pending != null) pending.cancel(true);
        if (active != null) active.cancel();
        active = null;
        kexpSynchronizer.reset();
        this.facts = facts;
        this.mode = mode;
        this.manualId = manualId == null ? "" : manualId;
        HttpUrl stream = facts.streamUrl;
        DiscoveryRegistry.Entry exactEntry = stream != null && registry != null
                ? registry.find(facts, "") : null;
        boolean exactRegisteredQuery = exactEntry != null
                && DiscoverySecurity.allowedUrl(stream.newBuilder().query(null).build());
        boolean mayRun = enabled && directNetwork && !"disabled".equals(mode)
                && (PlatformEndpointResolver.safeStream(stream) || exactRegisteredQuery);
        selectedAuthoritativeNowPlaying = mayRun && !"manual".equals(mode)
                && exactEntry != null && ("wfmu".equals(exactEntry.kind)
                || "the-current".equals(exactEntry.kind)
                || "koop-dubbletrack".equals(exactEntry.kind));
        if (!mayRun) return;
        long token = generation;
        pending = worker.schedule(() -> poll(token, 0), initialDelayMillis, TimeUnit.MILLISECONDS);
    }

    public synchronized boolean isCurrent(long token) {
        return !closed && token == generation;
    }

    /**
     * Whether the selected stream is bound to a station-owned structured
     * now-playing answer whose fields are more reliable than the stream's
     * display sentence. The player uses this to avoid showing that sentence
     * while the authoritative endpoint is being fetched or is temporarily
     * unavailable.
     */
    public synchronized boolean selectedStationHasAuthoritativeNowPlaying() {
        return selectedAuthoritativeNowPlaying;
    }

    private void poll(long token, int failures) {
        if (!isCurrent(token)) return;
        String cooldownKey = mode + "\n" + manualId + "\n" + facts.streamUrl;
        Long retryAt = cooldowns.get(cooldownKey);
        if (retryAt != null && retryAt > System.currentTimeMillis()) {
            synchronized (this) {
                if (isCurrent(token)) pending = worker.schedule(() -> poll(token, failures),
                        retryAt - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
            }
            return;
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        DiscoveryTrack track = null;
        SourceCandidate winner = null;
        Long customDelayMillis = null;
        boolean validEmptyResult = false;
        try {
            DiscoveryRegistry.Entry exactEntry = !"manual".equals(mode) && registry != null
                    ? registry.find(facts, "") : null;
            if (exactEntry != null && "kexp".equals(exactEntry.kind) && "kexp".equals(exactEntry.identity)) {
                final long[] requests = {0};
                MetadataSourceResolver.SourceDocument doc = fetch(token, exactEntry.endpoint, deadline, requests, null);
                if (doc != null) {
                    String mime = doc.contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                    if (mime.equals("application/json") || mime.endsWith("+json")) {
                        List<KexpPlayTimeline.Play> plays = KexpPlayTimeline.parsePlays(doc.body);
                        long nowMillis = System.currentTimeMillis();
                        long bufferedMillis = Math.max(0L, bufferDelayProvider.getBufferedAudioMillis());
                        KexpPlayTimeline.Selection selection = kexpSynchronizer.ingest(plays, nowMillis, bufferedMillis);
                        winner = new SourceCandidate(exactEntry.endpoint, exactEntry.kind,
                                MetadataSourceTier.PLATFORM, MetadataIdentityProof.PLATFORM_MOUNT,
                                "KEXP station-owned play timeline synchronized with buffered audio");
                        if (selection.track != null) {
                            track = selection.track
                                    .withSource(winner.tier, winner.proof, selection.track.stamp)
                                    .withBindingKey(winner.getKey());
                        } else if (selection.status == KexpPlayTimeline.Status.AIRBREAK
                                || selection.status == KexpPlayTimeline.Status.WAITING_FOR_AUDIO) {
                            validEmptyResult = true;
                        }
                        customDelayMillis = kexpSynchronizer.nextCheckDelayMillis(selection, nowMillis);
                    }
                }
            } else if (exactEntry != null && "wfmu".equals(exactEntry.kind)) {
                final long[] requests = {0};
                MetadataSourceResolver.SourceDocument doc = fetch(token, exactEntry.endpoint, deadline, requests, null);
                if (doc != null) {
                    String mime = doc.contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                    if (mime.equals("application/json") || mime.endsWith("+json")) {
                        WfmuNowPlaying nowPlaying = WfmuNowPlaying.parse(doc.body);
                        if (nowPlaying != null) {
                            winner = new SourceCandidate(exactEntry.endpoint, exactEntry.kind,
                                    MetadataSourceTier.PLATFORM, MetadataIdentityProof.PLATFORM_MOUNT,
                                    "WFMU station-owned structured live playlist");
                            DiscoveryTrack music = nowPlaying.track();
                            if (music != null) {
                                track = music.withSource(winner.tier, winner.proof, music.stamp)
                                        .withBindingKey(winner.getKey())
                                        .withAuthoritativeNowPlaying();
                                if (!undatedLease.accept(facts.streamUrl + "\n" + track.bindingKey,
                                        track, TimeUnit.NANOSECONDS.toMillis(System.nanoTime()))) {
                                    track = null;
                                }
                            } else {
                                validEmptyResult = true;
                            }
                        }
                    }
                }
            } else if (exactEntry != null && "the-current".equals(exactEntry.kind)) {
                final long[] requests = {0};
                MetadataSourceResolver.SourceDocument doc = fetch(token, exactEntry.endpoint, deadline, requests, null);
                if (doc != null) {
                    winner = new SourceCandidate(exactEntry.endpoint, exactEntry.kind,
                            MetadataSourceTier.PLATFORM, MetadataIdentityProof.PLATFORM_MOUNT,
                            "The Current official structured playlist");
                    DiscoveryTrack music = TheCurrentPlaylistParser.parseCurrent(doc.body, System.currentTimeMillis());
                    if (music != null) {
                        track = music.withSource(winner.tier, winner.proof, music.stamp)
                                .withBindingKey(winner.getKey())
                                .withAuthoritativeNowPlaying();
                    } else if (doc.body.contains("plays")) {
                        validEmptyResult = true;
                    }
                }
            } else if (exactEntry != null && "koop-dubbletrack".equals(exactEntry.kind)) {
                KoopNowPlayingClient.LiveState live = koopClient.fetchLive(client, System.currentTimeMillis());
                if (live != null) {
                    winner = new SourceCandidate(exactEntry.endpoint, exactEntry.kind,
                            MetadataSourceTier.PLATFORM, MetadataIdentityProof.PLATFORM_MOUNT,
                            "KOOP official Dubbletrack live playlist");
                    if (live.track != null) {
                        track = live.track.withSource(winner.tier, winner.proof, live.track.stamp)
                                .withBindingKey(winner.getKey())
                                .withAuthoritativeNowPlaying();
                    } else if (live.authoritativeAirbreak) {
                        validEmptyResult = true;
                    }
                }
            } else {
                SourceCandidate remembered = rememberedBinding();
                final long[] requests = {0};
                MetadataSourceResolver.Fetcher fetcher = new MetadataSourceResolver.PostFetcher() {
                    @Override
                    public MetadataSourceResolver.SourceDocument fetch(@NonNull HttpUrl url) {
                        return MetadataDiscovery.this.fetch(token, url, deadline, requests, null);
                    }

                    @Override
                    public MetadataSourceResolver.SourceDocument postJson(@NonNull HttpUrl url,
                                                                          @NonNull String jsonBody) {
                        return MetadataDiscovery.this.fetch(token, url, deadline, requests, jsonBody);
                    }
                };
                MetadataSourceResolver.Resolution resolution = MetadataSourceResolver.resolve(
                        facts, registry, "manual".equals(mode) ? manualId : "", remembered, fetcher,
                        System.currentTimeMillis());
                track = resolution.track;
                winner = resolution.winner;
                if (track != null && !undatedLease.accept(facts.streamUrl + "\n" + track.bindingKey,
                        track, TimeUnit.NANOSECONDS.toMillis(System.nanoTime()))) {
                    track = null;
                }
                if (track != null && winner != null) {
                    remember(winner, track);
                }
            }
        } catch (Exception invalidSource) {
            // A source can fail independently of playback.
        }
        if (!isCurrent(token)) return;
        listener.onResult(token, track, track == null && validEmptyResult);
        boolean success = track != null || validEmptyResult;
        int nextFailures = success ? 0 : Math.min(failures + 1, 5);
        long delayMillis;
        if (customDelayMillis != null && success) {
            delayMillis = customDelayMillis;
        } else {
            long delaySec = track != null && winner != null && winner.kind.equals("instant-audio")
                    ? 60 : pollDelaySeconds(nextFailures);
            delayMillis = delaySec * 1000L;
        }
        if (!success) {
            if (cooldowns.size() >= 64) cooldowns.remove(cooldowns.keySet().iterator().next());
            cooldowns.put(cooldownKey, System.currentTimeMillis() + delayMillis);
        } else {
            cooldowns.remove(cooldownKey);
        }
        synchronized (this) {
            if (isCurrent(token)) {
                pending = worker.schedule(() -> poll(token, nextFailures), delayMillis, TimeUnit.MILLISECONDS);
            }
        }
    }

    static long pollDelaySeconds(int failures) {
        return failures <= 0 ? 30 : Math.min(900, 60L << Math.min(5, failures));
    }

    /**
     * The place that was proven for this stream before.
     */
    @Nullable
    private SourceCandidate rememberedBinding() {
        if (facts.streamUrl == null) {
            return null;
        }
        String key = facts.streamUrl.toString();
        SourceCandidate inMemory = cache.get(key);
        if (inMemory != null) {
            return inMemory;
        }
        if (bindings == null) {
            return null;
        }
        SourceBinding binding = bindings.find(facts.streamUrl, System.currentTimeMillis());
        return binding == null ? null : binding.toCandidate();
    }

    /**
     * Keeps the place that was proven, so that the search does not have to
     * walk the site of the station again.
     */
    private void remember(SourceCandidate winner, DiscoveryTrack track) {
        if (facts.streamUrl == null) {
            return;
        }
        String key = facts.streamUrl.toString();
        if (cache.size() >= 64) cache.remove(cache.keySet().iterator().next());
        cache.put(key, winner);
        if (bindings == null) {
            return;
        }
        bindings.save(new SourceBinding(facts.streamUrl.toString(), winner.url.toString(),
                winner.kind, winner.tier, winner.proof, System.currentTimeMillis()));
    }

    @Nullable
    private MetadataSourceResolver.SourceDocument fetch(long token, HttpUrl url, long deadline,
                                                        long[] requests, @Nullable String jsonPostBody) {
        if (requests[0] >= MetadataSourceResolver.MAX_DOCUMENTS + 4 || System.nanoTime() >= deadline
                || !isCurrent(token)) return null;
        if (!DiscoverySecurity.allowedUrl(url.newBuilder().query(null).build())
                && !DiscoverySecurity.allowedUrl(url)) {
            return null;
        }
        requests[0]++;
        Request.Builder requestBuilder = new Request.Builder().url(url)
                .header("Accept", "application/json,application/javascript,text/javascript,application/xml,text/xml,text/html")
                .header("Cache-Control", "no-cache");
        if (jsonPostBody != null) {
            requestBuilder.post(RequestBody.create(
                    MediaType.get("application/json; charset=utf-8"), jsonPostBody));
        }
        Call call = client.newCall(requestBuilder.build());
        call.timeout().timeout(Math.max(1, Math.min(12000,
                TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()))), TimeUnit.MILLISECONDS);
        synchronized (this) {
            if (!isCurrent(token)) return null;
            active = call;
        }
        try (Response response = call.execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null || body.contentLength() > 524288) return null;
            String type = response.header("Content-Type", "");
            String mime = type.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
            if (!mime.startsWith("application/json") && !mime.startsWith("application/xml")
                    && !mime.startsWith("text/xml") && !mime.startsWith("text/html")
                    && !mime.startsWith("application/javascript") && !mime.startsWith("text/javascript")
                    && !mime.endsWith("+json")) return null;
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = body.byteStream().read(buffer)) != -1) {
                if (data.size() + count > 524288 || !isCurrent(token)) return null;
                data.write(buffer, 0, count);
            }
            return new MetadataSourceResolver.SourceDocument(url, type,
                    new String(data.toByteArray(), StandardCharsets.UTF_8));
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
        kexpSynchronizer.reset();
        if (active != null) active.cancel();
        if (pending != null) pending.cancel(true);
        worker.shutdownNow();
    }
}
