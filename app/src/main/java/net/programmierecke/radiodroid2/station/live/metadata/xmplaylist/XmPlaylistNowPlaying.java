package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.List;
import java.util.concurrent.Executor;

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
 * holds up the playback.</p>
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
    }

    /** How long the list of the channels is used before it is fetched again. */
    private static final long CHANNEL_CACHE_MILLIS = 6 * 60 * 60 * 1000L;

    /** The time after which a track is not reported again. */
    private static final long TRACK_TOO_OLD_MILLIS = 15 * 60 * 1000L;

    private final OkHttpClient httpClient;
    private final Executor executor;
    private final Listener listener;

    private boolean enabled;
    private boolean busy;

    /** The channels of the service, with the time they were fetched. */
    private List<XmPlaylistChannel> channels = new java.util.ArrayList<>();
    private long channelsFetchedAt = 0;

    /** The channel of the station that plays right now. */
    @Nullable
    private XmPlaylistChannel currentChannel;

    /** The time of the track that was reported last, so it is not repeated. */
    private long lastReportedTrackTime = 0;

    public XmPlaylistNowPlaying(@NonNull OkHttpClient httpClient, @NonNull Executor executor,
                                @NonNull Listener listener) {
        this.httpClient = httpClient;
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
        if (!enabled) {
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
     * not a channel of the SiriusXM service, the lookup stops.</p>
     */
    public void onStationChanged(@Nullable final DataRadioStation station) {
        if (!enabled) {
            currentChannel = null;
            return;
        }

        if (station == null || station.Name == null) {
            currentChannel = null;
            return;
        }

        final String stationName = station.Name;
        executor.execute(() -> {
            List<XmPlaylistChannel> known = getChannels();
            int index = XmPlaylistMatcher.findChannelIndex(known, stationName);
            if (index == XmPlaylistMatcher.NO_MATCH) {
                currentChannel = null;
                return;
            }
            currentChannel = known.get(index);
            lastReportedTrackTime = 0;
        });
    }

    /**
     * Asks for the track that plays right now.
     *
     * <p>This is called by a timer of the player service.</p>
     */
    public void poll() {
        if (!enabled || busy) {
            return;
        }

        final XmPlaylistChannel channel = currentChannel;
        if (channel == null || channel.deeplink.isEmpty()) {
            return;
        }

        busy = true;
        executor.execute(() -> {
            try {
                XmPlaylistClient client = new XmPlaylistClient(XmPlaylistClient.withTimeouts(httpClient));
                List<XmPlaylistTrack> tracks = client.getTracks(channel.deeplink);

                for (XmPlaylistTrack track : tracks) {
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
                    listener.onNowPlaying(track, channel);
                    break;
                }
            } catch (Exception e) {
                AppLog.w(TAG, "The track could not be read: " + e.getMessage());
            } finally {
                busy = false;
            }
        });
    }

    /**
     * The channels of the service, taken from the cache when they are still
     * fresh enough.
     */
    @NonNull
    private List<XmPlaylistChannel> getChannels() {
        long age = System.currentTimeMillis() - channelsFetchedAt;
        if (!channels.isEmpty() && age < CHANNEL_CACHE_MILLIS) {
            return channels;
        }

        try {
            XmPlaylistClient client = new XmPlaylistClient(XmPlaylistClient.withTimeouts(httpClient));
            List<XmPlaylistChannel> fetched = client.getChannels();
            if (!fetched.isEmpty()) {
                channels = fetched;
                channelsFetchedAt = System.currentTimeMillis();
            }
        } catch (Exception e) {
            AppLog.w(TAG, "The channels could not be read: " + e.getMessage());
        }

        return channels;
    }

    /** The channel of the station that plays right now, if there is one. */
    @Nullable
    public XmPlaylistChannel getCurrentChannel() {
        return currentChannel;
    }
}
