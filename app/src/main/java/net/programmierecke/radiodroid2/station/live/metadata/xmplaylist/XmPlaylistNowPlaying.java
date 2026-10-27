package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.OkHttpClient;

/**
 * Keeps the name of the track that plays right now up to date, using the
 * xmplaylist service.
 *
 * <p>The streams of the SiriusXM service do not report the track they play,
 * so the app has to ask somebody else. The xmplaylist service knows the
 * tracks of every channel and offers them for free.</p>
 *
 * <p>The class does the work on its own thread, so a slow service never
 * holds up the playback. Every answer of the service belongs to the station
 * that was playing when the question was asked: when the station changes, the
 * number of the round is raised and the answers of the older rounds are
 * thrown away.</p>
 *
 * <p>A service that fails is not asked again and again: the time between
 * two tries grows, until it is five minutes. A channel that the service does
 * not know is remembered, so it is not asked for again.</p>
 */
public class XmPlaylistNowPlaying {

    private static final String TAG = "XmPlaylistNowPlaying";

    /** Called when a new track was found. */
    public interface Listener {
        /**
         * A track was found.
         *
         * @param track   the track that plays right now.
         * @param channel the channel the track belongs to.
         */
        void onNowPlaying(@NonNull XmPlaylistTrack track, @NonNull XmPlaylistChannel channel);

        /**
         * The channel of the station that plays right now was found.
         *
         * <p>The number of the channel does not change when the service
         * renames the channel, so the app can keep it at the station. The
         * next time the station plays, the channel is found by that number
         * and not by its name.</p>
         *
         * <p>The call happens on the thread of the lookup, so the app has to
         * move the work to its own thread.</p>
         *
         * @param channel  the channel of the station that plays right now.
         * @param certain  whether the channel was found without a guess. The
         *                 app may keep the number of the channel at the station
         *                 only when the answer was certain, because a guess
         *                 cannot be taken back.
         */
        default void onChannelResolved(@NonNull XmPlaylistChannel channel, boolean certain) {
            // A listener that does not need the channel does not have to do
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
        XmPlaylistClient.ChannelListResult fetchChannels();

        /** Asks for the tracks of a channel. */
        @NonNull
        XmPlaylistClient.TrackListResult fetchTracks(@NonNull String deeplink);
    }

    /** The source that talks to the service. */
    private static final class HttpSource implements Source {

        private final OkHttpClient httpClient;

        HttpSource(@NonNull OkHttpClient httpClient) {
            this.httpClient = httpClient;
        }

        @NonNull
        @Override
        public XmPlaylistClient.ChannelListResult fetchChannels() {
            return new XmPlaylistClient(XmPlaylistClient.withTimeouts(httpClient)).fetchChannels();
        }

        @NonNull
        @Override
        public XmPlaylistClient.TrackListResult fetchTracks(@NonNull String deeplink) {
            return new XmPlaylistClient(XmPlaylistClient.withTimeouts(httpClient)).fetchTracks(deeplink);
        }
    }

    /** How long the list of the channels is used before it is fetched again. */
    private static final long CHANNEL_CACHE_MILLIS = 6 * 60 * 60 * 1000L;

    /** The time after which a track is not reported again. */
    private static final long TRACK_TOO_OLD_MILLIS = 15 * 60 * 1000L;

    /** The time between two tries, when everything goes well. */
    private static final long BASE_INTERVAL_MILLIS = 30 * 1000L;

    /** The longest time between two tries. */
    private static final long MAX_BACKOFF_MILLIS = 5 * 60 * 1000L;

    private final Source source;
    private final Executor executor;
    private final Listener listener;

    /** The round of the lookup, so the answers of older rounds can be dropped. */
    private final AtomicLong generation = new AtomicLong();

    /** Whether a question is on its way to the service. */
    private final AtomicBoolean busy = new AtomicBoolean();

    /** Keeps the list of the channels and the times of the tries together. */
    private final Object cacheLock = new Object();

    /** The channels of the service, with the time they were fetched. */
    private List<XmPlaylistChannel> channels = Collections.emptyList();
    private long channelsFetchedAt;

    /** Whether the last try for the list of the channels failed. */
    private volatile boolean channelsFailed;

    /** How many tries for the list of the channels failed in a row. */
    private volatile int channelListFailures;

    /** The time of the next try for the list of the channels. */
    private volatile long nextChannelListAttemptAt;

    /** The channels that the service does not know. */
    private final Set<String> unknownChannels = new HashSet<>();

    /** How many tries for the track failed in a row. */
    private volatile int failures;

    /** The time of the next try for the track. */
    private volatile long nextAttemptAt;

    private volatile boolean enabled;

    /** The channel of the station that plays right now. */
    @Nullable
    private volatile XmPlaylistChannel currentChannel;

    /** The time of the track that was reported last, so it is not repeated. */
    private volatile long lastReportedTrackTime;

    public XmPlaylistNowPlaying(@NonNull OkHttpClient httpClient, @NonNull Executor executor,
                                @NonNull Listener listener) {
        this(new HttpSource(httpClient), executor, listener);
    }

    /**
     * A lookup that does not use the network.
     *
     * @param source   where the data of the service comes from.
     * @param executor the thread the work is done on.
     * @param listener who is told about the track and the channel.
     */
    XmPlaylistNowPlaying(@NonNull Source source, @NonNull Executor executor,
                         @NonNull Listener listener) {
        this.source = source;
        this.executor = executor;
        this.listener = listener;
    }

    /**
     * Switches the lookup on or off.
     *
     * <p>When it is switched off, nothing is fetched any more.</p>
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        synchronized (cacheLock) {
            failures = 0;
            nextAttemptAt = 0;
            channelListFailures = 0;
            nextChannelListAttemptAt = 0;
        }
        if (!enabled) {
            // The answers of the running round are not wanted any more.
            generation.incrementAndGet();
            currentChannel = null;
            lastReportedTrackTime = 0;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * The station that plays right now changed.
     *
     * <p>The channel of the new station is looked up. When the station is
     * not a channel of the SiriusXM service, the lookup stops and nothing is
     * sent to the service.</p>
     */
    public void onStationChanged(@Nullable final DataRadioStation station) {
        // A new station means a new round, so the answers of the older
        // rounds are dropped when they arrive.
        final long round = generation.incrementAndGet();

        currentChannel = null;
        lastReportedTrackTime = 0;

        if (!enabled) {
            return;
        }

        if (station == null || station.Name == null) {
            return;
        }

        final String stationName = station.Name;
        final String channelId = XmPlaylistStationFields.channelIdOf(station);
        final String channelNumber = XmPlaylistStationFields.channelNumberOf(station);

        if (channelId.isEmpty() && channelNumber.isEmpty()
                && !XmPlaylistMatcher.looksLikeXmChannel(stationName)
                && !station.isImported()) {
            // The station does not look like a channel of the SiriusXM
            // service, so the name is not sent to the service. A station that
            // came in with a playlist is looked up anyway, because the name
            // of a SiriusXM channel does not always carry the name of the
            // service - "The Pulse" is one of them. The name is only
            // compared with the list of the channels, which is fetched
            // anyway, and it never leaves the device.
            AppLog.i(TAG, "no lookup for '" + stationName
                    + "': it does not look like a channel of the SiriusXM service");
            return;
        }

        try {
            executor.execute(() -> resolveChannel(round, channelId, channelNumber, stationName));
        } catch (RuntimeException e) {
            AppLog.w(TAG, "the channel of '" + stationName + "' could not be looked up: " + e.getMessage());
        }
    }

    /**
     * Asks for the track that plays right now.
     *
     * <p>This is called by a timer of the player service.</p>
     */
    public void poll() {
        if (!enabled) {
            return;
        }

        XmPlaylistChannel channel = currentChannel;
        if (channel == null) {
            return;
        }

        final String deeplink = channel.deeplink;
        if (deeplink.isEmpty()) {
            AppLog.w(TAG, "the channel '" + channel.name + "' has no short name, so no track can be asked for");
            return;
        }

        if (isUnknownToService(deeplink)) {
            // The service does not know this channel, so it is not asked
            // for it again.
            return;
        }

        if (System.currentTimeMillis() < nextAttemptAt) {
            // A try failed before, so the service is given some rest.
            return;
        }

        if (!busy.compareAndSet(false, true)) {
            // A question is already on its way to the service.
            return;
        }

        final long round = generation.get();
        try {
            executor.execute(() -> fetchTracks(round, channel));
        } catch (RuntimeException e) {
            busy.set(false);
            AppLog.w(TAG, "the track of '" + deeplink + "' could not be asked for: " + e.getMessage());
        }
    }

    /**
     * The channel of the station that plays right now, if there is one.
     */
    @Nullable
    public XmPlaylistChannel getCurrentChannel() {
        return currentChannel;
    }

    /**
     * Looks for the channel of the station that plays right now.
     */
    private void resolveChannel(long round, @NonNull String channelId, @NonNull String channelNumber,
                                @NonNull String stationName) {
        try {
            List<XmPlaylistChannel> known = getChannels();
            if (known.isEmpty()) {
                AppLog.w(TAG, "the list of the channels is not available, so '" + stationName
                        + "' cannot be looked up");
                return;
            }

            XmPlaylistChannelResolver.Result result =
                    XmPlaylistChannelResolver.resolve(known, channelId, channelNumber, stationName);

            if (generation.get() != round) {
                // Another station plays right now, so this answer is not used.
                AppLog.i(TAG, "the answer for '" + stationName + "' is not used, another station plays");
                return;
            }

            if (!result.isResolved()) {
                AppLog.w(TAG, "no channel of the service belongs to '" + stationName + "'");
                return;
            }

            XmPlaylistChannel channel = result.channel;
            if (channel == null) {
                return;
            }
            currentChannel = channel;

            AppLog.i(TAG, "'" + stationName + "' is the channel '" + channel.name + "' (id=" + channel.id
                    + ", deeplink=" + channel.deeplink + "), found by " + result.rule);

            if (channel.id.isEmpty()) {
                AppLog.w(TAG, "the channel '" + channel.name + "' has no stable number");
                return;
            }

            listener.onChannelResolved(channel, result.isCertain());
        } catch (Exception e) {
            AppLog.w(TAG, "the channel of '" + stationName + "' could not be found: " + e.getMessage());
        }
    }

    /**
     * Asks the service for the tracks of the channel and tells the listener
     * about the track that plays right now.
     */
    private void fetchTracks(long round, @NonNull XmPlaylistChannel channel) {
        final String deeplink = channel.deeplink;
        try {
            XmPlaylistClient.TrackListResult result = source.fetchTracks(deeplink);

            if (result.notFound) {
                // The service does not know this channel, so it is not asked
                // for it again.
                rememberUnknown(deeplink);
                AppLog.w(TAG, "the service does not know the channel '" + deeplink + "'");
                return;
            }

            if (!result.successful) {
                registerFailure(deeplink);
                return;
            }

            // The service answered well, so the waiting time starts again.
            synchronized (cacheLock) {
                failures = 0;
                nextAttemptAt = 0;
            }

            if (generation.get() != round || !isCurrentChannel(deeplink)) {
                // Another station plays right now, so this answer is not used.
                AppLog.i(TAG, "the answer for '" + deeplink + "' is not used, another station plays");
                return;
            }

            XmPlaylistChannel current = currentChannel;
            for (XmPlaylistTrack track : result.tracks) {
                if (!track.isUsable()) {
                    continue;
                }
                if (track.timestampMillis > 0 && track.timestampMillis <= lastReportedTrackTime) {
                    // The track was already reported.
                    continue;
                }
                if (track.timestampMillis > 0
                        && System.currentTimeMillis() - track.timestampMillis > TRACK_TOO_OLD_MILLIS) {
                    // The track is too old, so it is not the track that
                    // plays right now.
                    continue;
                }

                lastReportedTrackTime = Math.max(lastReportedTrackTime, track.timestampMillis);
                listener.onNowPlaying(track, (current == null) ? channel : current);
                break;
            }
        } catch (Exception e) {
            AppLog.w(TAG, "the track could not be read: " + e.getMessage());
            registerFailure(deeplink);
        } finally {
            busy.set(false);
        }
    }

    /**
     * The channels of the service, taken from the cache when they are still
     * fresh enough.
     *
     * <p>When the service failed, the list is not asked for again before
     * the waiting time is over, so a broken service is not hammered.</p>
     */
    @NonNull
    private List<XmPlaylistChannel> getChannels() {
        long now = System.currentTimeMillis();
        synchronized (cacheLock) {
            if (!channels.isEmpty() && now - channelsFetchedAt < CHANNEL_CACHE_MILLIS) {
                return channels;
            }
            if (channelsFailed && now < nextChannelListAttemptAt) {
                return channels;
            }
        }

        XmPlaylistClient.ChannelListResult result = null;
        try {
            result = source.fetchChannels();
        } catch (Exception e) {
            AppLog.w(TAG, "the channels could not be read: " + e.getMessage());
        }

        synchronized (cacheLock) {
            if (result != null && result.successful) {
                channels = new ArrayList<>(result.channels);
                channelsFetchedAt = System.currentTimeMillis();
                channelsFailed = false;
                channelListFailures = 0;
                nextChannelListAttemptAt = 0;
            } else {
                channelsFailed = true;
                channelListFailures++;
                long delay = backoffDelay(channelListFailures);
                nextChannelListAttemptAt = System.currentTimeMillis() + delay;
                AppLog.w(TAG, "the list of the channels is not available, the next try is in "
                        + (delay / 1000) + " s");
            }
            return channels;
        }
    }

    /**
     * Remembers that a try failed, so the service is given some rest.
     */
    private void registerFailure(@NonNull String deeplink) {
        long delay;
        synchronized (cacheLock) {
            failures++;
            delay = backoffDelay(failures);
            nextAttemptAt = System.currentTimeMillis() + delay;
        }
        AppLog.w(TAG, "the service did not answer for '" + deeplink + "', the next try is in "
                + (delay / 1000) + " s");
    }

    /**
     * How long the service is given some rest after a failure.
     *
     * <p>The time grows with every failure, until it is five minutes.</p>
     *
     * @param failureCount how many tries failed in a row.
     * @return the time in milliseconds.
     */
    static long backoffDelay(int failureCount) {
        if (failureCount <= 0) {
            return BASE_INTERVAL_MILLIS;
        }
        int steps = Math.min(failureCount - 1, 16);
        long delay = BASE_INTERVAL_MILLIS << steps;
        return Math.min(delay, MAX_BACKOFF_MILLIS);
    }

    /**
     * Whether the channel is still the channel of the station that plays.
     */
    private boolean isCurrentChannel(@NonNull String deeplink) {
        XmPlaylistChannel channel = currentChannel;
        return channel != null && channel.deeplink.equals(deeplink);
    }

    /**
     * Whether the service does not know the channel.
     */
    private boolean isUnknownToService(@NonNull String deeplink) {
        synchronized (cacheLock) {
            return unknownChannels.contains(deeplink);
        }
    }

    /**
     * Remembers that the service does not know the channel.
     */
    private void rememberUnknown(@NonNull String deeplink) {
        synchronized (cacheLock) {
            unknownChannels.add(deeplink);
        }
    }
}
