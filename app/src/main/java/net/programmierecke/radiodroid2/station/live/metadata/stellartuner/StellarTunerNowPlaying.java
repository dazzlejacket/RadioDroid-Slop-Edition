package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.OkHttpClient;

/**
 * Asks the StellarTunerLog service which track plays on a channel.
 *
 * <p>The service answers with one entry for every channel, so one call is
 * enough for all of them. The app asks for the entry of the channel that
 * plays right now.</p>
 *
 * <p>The identity of the channel is the one that the app already keeps at a
 * station, which is the stable number of the channel. That number is the same
 * value that the xmplaylist service uses, so the map between the identity and
 * the key of the service is built once and then kept.</p>
 *
 * <p>The calls of the service are kept apart from the rules of the app:</p>
 *
 * <ul>
 *   <li>The list of the channels is fetched once every {@link #CHANNEL_MAP_TTL_MS}
 *       and is saved in the cache of the app, so that the list is not fetched
 *       again after every start. It is not written into the database of the
 *       stations and it never leaves the device.</li>
 *   <li>The list of the tracks is fetched as often as the service asks for it,
 *       and never more often than {@link #MIN_POLL_INTERVAL_MS}. The service
 *       allows far more calls than that, but the app does not need them.</li>
 *   <li>When a call fails, the app waits longer before it tries again. When
 *       the service refuses the key, the app waits much longer, because a
 *       wrong key does not become right by trying again.</li>
 * </ul>
 */
public class StellarTunerNowPlaying {

    private static final String TAG = "StellarTunerNowPlaying";

    /** How often the list of the channels is fetched again, in milliseconds. */
    public static final long CHANNEL_MAP_TTL_MS = 12L * 60L * 60L * 1000L;

    /** The shortest time between two calls for the tracks, in milliseconds. */
    public static final long MIN_POLL_INTERVAL_MS = 30_000L;

    /** The longest time the app waits after a call that failed, in milliseconds. */
    public static final long MAX_BACKOFF_MS = 5L * 60L * 1000L;

    /** The time the app waits after the service refused the key, in milliseconds. */
    public static final long AUTH_RETRY_MS = 15L * 60L * 1000L;

    /** The time the app waits after the service said there were too many calls. */
    public static final long RATE_LIMIT_RETRY_MS = 5L * 60L * 1000L;

    /**
     * The one that is told about the track and about a key that does not work.
     */
    public interface Listener {

        /**
         * The service named the track of the channel.
         *
         * @param track the track that plays on the channel.
         */
        void onNowPlaying(@NonNull StellarTunerTrack track);

        /**
         * The service refused the key of the user.
         *
         * <p>The app does not try again for a long time, because a wrong key
         * does not become right by trying again.</p>
         */
        default void onAuthenticationFailed() {
            // A listener that does not care about the key does not have to do
            // anything here.
        }
    }

    /**
     * The way the data of the service is fetched.
     *
     * <p>It is a seam, so the rules of the lookup can be tested without a
     * network.</p>
     */
    interface Source {

        /** Asks for the list of the channels. */
        @NonNull
        StellarTunerClient.ChannelListResult fetchChannels(@NonNull String apiKey);

        /** Asks for the track of every channel. */
        @NonNull
        StellarTunerClient.NowPlayingResult fetchNowPlaying(@NonNull String apiKey);
    }

    /** The source that talks to the service. */
    private static final class HttpSource implements Source {

        private final StellarTunerClient client;

        HttpSource(@NonNull OkHttpClient httpClient) {
            this.client = new StellarTunerClient(httpClient);
        }

        @NonNull
        @Override
        public StellarTunerClient.ChannelListResult fetchChannels(@NonNull String apiKey) {
            return client.fetchChannels(apiKey);
        }

        @NonNull
        @Override
        public StellarTunerClient.NowPlayingResult fetchNowPlaying(@NonNull String apiKey) {
            return client.fetchNowPlaying(apiKey);
        }
    }

    private final Source source;
    private final Executor executor;
    private final Listener listener;

    /** The file where the list of the channels is kept. May be null. */
    @Nullable
    private final File channelMapFile;

    /** The round of the lookup, so the answers of older rounds are dropped. */
    private final AtomicLong generation = new AtomicLong();

    /** Whether a question is on its way to the service. */
    private final AtomicBoolean busy = new AtomicBoolean();

    private volatile boolean enabled;
    private volatile String apiKey = "";

    /** The map from the identity of a channel to the key of the service. */
    @Nullable
    private StellarTunerChannelMap channelMap;

    /** The time the list of the channels was fetched, in milliseconds. */
    private long channelMapTime;

    /** The tracks of the last answer of the service. */
    @NonNull
    private final Map<String, StellarTunerTrack> tracks = new HashMap<>();

    /** The time the tracks were fetched, in milliseconds. */
    private long tracksTime;

    /** The time the service built the last answer, in milliseconds. */
    private long tracksUpdated;

    /** The time the app has to wait before the next call, in milliseconds. */
    private long waitUntil;

    /** How long the app waits after a call that failed, in milliseconds. */
    private long backoffMs = MIN_POLL_INTERVAL_MS;

    /** How often the service wants the app to ask, in milliseconds. */
    private long pollIntervalMs = MIN_POLL_INTERVAL_MS;

    /**
     * The lookup of the track of a channel.
     *
     * @param httpClient the client that talks to the service.
     * @param executor the thread the work is done on.
     * @param listener the one that is told about the track.
     * @param channelMapFile the file where the list of the channels is kept,
     *                       may be null when it shall not be kept.
     */
    public StellarTunerNowPlaying(@NonNull OkHttpClient httpClient, @NonNull Executor executor,
                                  @NonNull Listener listener, @Nullable File channelMapFile) {
        this(new HttpSource(httpClient), executor, listener, channelMapFile);
    }

    /**
     * The lookup of the track of a channel.
     *
     * @param httpClient the client that talks to the service.
     * @param executor the thread the work is done on.
     * @param listener the one that is told about the track.
     */
    public StellarTunerNowPlaying(@NonNull OkHttpClient httpClient, @NonNull Executor executor,
                                  @NonNull Listener listener) {
        this(new HttpSource(httpClient), executor, listener, null);
    }

    /**
     * The lookup of the track of a channel.
     *
     * @param source the way the data of the service is fetched.
     * @param executor the thread the work is done on.
     * @param listener the one that is told about the track.
     * @param channelMapFile the file where the list of the channels is kept,
     *                       may be null when it shall not be kept.
     */
    public StellarTunerNowPlaying(@NonNull Source source, @NonNull Executor executor,
                                  @NonNull Listener listener, @Nullable File channelMapFile) {
        this.source = source;
        this.executor = executor;
        this.listener = listener;
        this.channelMapFile = channelMapFile;
    }

    /**
     * The lookup of the track of a channel, without a file for the list of the
     * channels.
     *
     * @param source the way the data of the service is fetched.
     * @param executor the thread the work is done on.
     * @param listener the one that is told about the track.
     */
    public StellarTunerNowPlaying(@NonNull Source source, @NonNull Executor executor,
                                  @NonNull Listener listener) {
        this(source, executor, listener, null);
    }

    /**
     * Switches the lookup on or off.
     *
     * @param enabled whether the service shall be asked.
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * Whether the lookup is switched on.
     *
     * @return true when the service shall be asked.
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Writes the key of the user.
     *
     * <p>The key is a credential, so it is never written into the log. When the
     * key changes, the list of the channels is forgotten, because it was
     * fetched with the old key.</p>
     *
     * @param apiKey the key of the user, may be null.
     */
    public void setApiKey(@Nullable String apiKey) {
        String wanted = (apiKey == null) ? "" : apiKey.trim();
        if (!wanted.equals(this.apiKey)) {
            this.apiKey = wanted;
            this.channelMap = null;
            this.channelMapTime = 0L;
        }
    }

    /**
     * Asks the service for the track of the channel that plays right now.
     *
     * <p>This is called by a timer of the player service. The call of the
     * service runs on the thread of the executor, so it never blocks the
     * player.</p>
     *
     * @param channelGuid the stable number of the channel, may be null.
     * @param channelNumber the number of the channel, may be null.
     */
    public void poll(@Nullable String channelGuid, @Nullable String channelNumber) {
        if (!enabled || apiKey.isEmpty()) {
            return;
        }
        if ((channelGuid == null || channelGuid.isEmpty())
                && (channelNumber == null || channelNumber.isEmpty())) {
            // Nothing plays, so the service is not asked.
            return;
        }
        if (!busy.compareAndSet(false, true)) {
            // A question is already on its way to the service.
            return;
        }

        final long round = generation.incrementAndGet();
        try {
            executor.execute(() -> {
                try {
                    lookUp(round, channelGuid, channelNumber);
                } finally {
                    busy.set(false);
                }
            });
        } catch (RuntimeException e) {
            busy.set(false);
            AppLog.w(TAG, "the track of the channel could not be asked for: " + e.getMessage());
        }
    }

    /**
     * Asks the service for the track of the channel.
     *
     * @param round the round of the lookup.
     * @param channelGuid the stable number of the channel.
     * @param channelNumber the number of the channel.
     */
    private void lookUp(long round, @NonNull String channelGuid, @Nullable String channelNumber) {
        long now = System.currentTimeMillis();
        if (now < waitUntil) {
            return;
        }

        StellarTunerChannelMap map = channelMap(now);
        if (map == null || map.isEmpty()) {
            return;
        }
        String channelId = map.idForChannel(channelGuid, channelNumber);
        if (channelId == null) {
            // The service does not know the channel of this station.
            return;
        }

        if (now - tracksTime >= pollIntervalMs) {
            StellarTunerClient.NowPlayingResult result = source.fetchNowPlaying(apiKey);
            if (!result.successful) {
                handleFailure(result.unauthorized, result.rateLimited, now);
                return;
            }
            waitUntil = 0L;
            backoffMs = MIN_POLL_INTERVAL_MS;
            long wanted = (long) result.pollIntervalSeconds * 1000L;
            pollIntervalMs = (wanted > MIN_POLL_INTERVAL_MS) ? wanted : MIN_POLL_INTERVAL_MS;
            tracks.clear();
            tracks.putAll(result.tracks);
            tracksTime = now;
            tracksUpdated = (result.updatedMillis > 0) ? result.updatedMillis : now;
        }

        if (round != generation.get()) {
            // The station changed while the answer was on its way.
            return;
        }
        StellarTunerTrack track = tracks.get(channelId);
        if (track == null) {
            return;
        }
        listener.onNowPlaying(track);
    }

    /**
     * The time of the last answer of the service, in milliseconds.
     *
     * @return the time the service built the answer.
     */
    public long getTracksUpdated() {
        return tracksUpdated;
    }

    /**
     * The map from the identity of a channel to the key of the service.
     *
     * @param now the time of the call.
     * @return the map, or null when the service could not be asked.
     */
    @Nullable
    private StellarTunerChannelMap channelMap(long now) {
        if (channelMap != null && now - channelMapTime < CHANNEL_MAP_TTL_MS) {
            return channelMap;
        }

        if (channelMap == null) {
            StellarTunerChannelMap saved = readChannelMapFile();
            if (saved != null && now - channelMapTime < CHANNEL_MAP_TTL_MS) {
                channelMap = saved;
                return channelMap;
            }
        }

        StellarTunerClient.ChannelListResult result = source.fetchChannels(apiKey);
        if (!result.successful) {
            handleFailure(result.unauthorized, result.rateLimited, now);
            return null;
        }
        waitUntil = 0L;
        backoffMs = MIN_POLL_INTERVAL_MS;
        channelMap = StellarTunerChannelMap.of(result.channels);
        channelMapTime = now;
        writeChannelMapFile(channelMap);
        AppLog.i(TAG, "the list of the channels holds " + channelMap.size() + " channels");
        return channelMap;
    }

    /**
     * Waits longer after a call that did not succeed.
     *
     * @param unauthorized whether the service refused the key.
     * @param rateLimited whether the service said there were too many calls.
     * @param now the time of the call.
     */
    private void handleFailure(boolean unauthorized, boolean rateLimited, long now) {
        if (unauthorized) {
            waitUntil = now + AUTH_RETRY_MS;
            AppLog.w(TAG, "the service refused the key, the app will not try again for a while");
            listener.onAuthenticationFailed();
            return;
        }
        if (rateLimited) {
            waitUntil = now + RATE_LIMIT_RETRY_MS;
            AppLog.w(TAG, "too many calls, the app will wait longer");
            return;
        }
        waitUntil = now + backoffMs;
        backoffMs = Math.min(backoffMs * 2L, MAX_BACKOFF_MS);
        AppLog.w(TAG, "the call failed, the app will try again later");
    }

    /**
     * Reads the list of the channels from the cache of the app.
     *
     * @return the map, or null when there is no readable file.
     */
    @Nullable
    private StellarTunerChannelMap readChannelMapFile() {
        if (channelMapFile == null || !channelMapFile.exists()) {
            return null;
        }
        try (FileInputStream input = new FileInputStream(channelMapFile)) {
            byte[] bytes = new byte[(int) channelMapFile.length()];
            int read = input.read(bytes);
            if (read <= 0) {
                return null;
            }
            String text = new String(bytes, 0, read, StandardCharsets.UTF_8);
            StellarTunerChannelMap map = StellarTunerChannelMap.fromText(text);
            if (map.isEmpty()) {
                return null;
            }
            channelMapTime = channelMapFile.lastModified();
            return map;
        } catch (IOException e) {
            AppLog.w(TAG, "the list of the channels could not be read: " + e.getMessage());
            return null;
        }
    }

    /**
     * Writes the list of the channels into the cache of the app.
     *
     * @param map the list of the channels.
     */
    private void writeChannelMapFile(@NonNull StellarTunerChannelMap map) {
        if (channelMapFile == null) {
            return;
        }
        try (FileOutputStream output = new FileOutputStream(channelMapFile)) {
            output.write(map.toText().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            AppLog.w(TAG, "the list of the channels could not be written: " + e.getMessage());
        }
    }
}
