package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.BuildConfig;

import java.util.concurrent.Executor;

/**
 * Sends the tracks that are heard to Last.fm.
 *
 * <p>The class ties the two halves together: the {@link LfmScrobblePolicy}
 * decides <em>when</em> a track may be scrobbled, and the
 * {@link LfmApiClient} does the network call.</p>
 *
 * <p>The policy is touched from one thread only (the thread of the player
 * service), while the network calls run on the executor, so a slow network
 * never blocks the playback.</p>
 */
public class LfmScrobbler {

    private static final String TAG = "LfmScrobbler";

    private final LfmScrobblePolicy policy;
    private final Executor executor;

    @Nullable
    private LfmApiClient client;

    private String sessionKey = "";
    private boolean enabled;

    /** The track that is playing right now. */
    private String currentArtist = "";
    private String currentTitle = "";
    private String currentAlbum = "";
    private String broadcastId = "";

    /** The time the current track started, in seconds since the epoch. */
    private long trackStartedAtSeconds;

    /** Whether the "now playing" was already sent for the current track. */
    private boolean nowPlayingSent;

    public LfmScrobbler(@NonNull Executor executor, int minimumListeningSeconds) {
        this.executor = executor;
        this.policy = new LfmScrobblePolicy(minimumListeningSeconds);
    }

    /**
     * Switches the scrobbling on or off.
     *
     * <p>When it is switched off, the policy is reset, so that a track that
     * was only partly heard is not scrobbled after the feature is switched
     * on again.</p>
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            reset();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Sets the session key of the logged in account. */
    public void setSessionKey(@Nullable String sessionKey) {
        this.sessionKey = sessionKey == null ? "" : sessionKey.trim();
    }

    public boolean hasSession() {
        return !sessionKey.isEmpty();
    }

    /**
     * Sets the API client.
     *
     * <p>Without a client there is no key, so nothing can be sent.</p>
     */
    public void setClient(@Nullable LfmApiClient client) {
        this.client = client;
    }

    /** The policy, for the tests and for the settings screen. */
    @NonNull
    public LfmScrobblePolicy getPolicy() {
        return policy;
    }

    /**
     * The station reported a new track.
     */
    public void onTrackChanged(@Nullable String artist, @Nullable String title, String album,
                               String broadcast, long nowMillis) {
        onTrackChanged(artist, title, album, broadcast, nowMillis, nowMillis);
    }

    /**
     * @param playedAtMillis the moment the track started when the source
     *                       provides it, otherwise the observation time.
     */
    public void onTrackChanged(@Nullable String artist, @Nullable String title, String album,
                               String broadcast, long playedAtMillis, long nowMillis) {
        String newArtist = artist == null ? "" : artist.trim();
        String newTitle = title == null ? "" : title.trim();
        String newBroadcast = broadcast == null ? "" : broadcast;

        policy.onTrackChanged(newArtist, newTitle, newBroadcast, nowMillis);
        currentAlbum = album == null ? "" : album;

        if (!newBroadcast.equals(broadcastId) || !newArtist.equals(currentArtist)
                || !newTitle.equals(currentTitle)) {
            broadcastId = newBroadcast;
            currentArtist = newArtist;
            currentTitle = newTitle;
            long start = playedAtMillis > 0 ? playedAtMillis : nowMillis;
            trackStartedAtSeconds = start / 1000L;
            nowPlayingSent = false;
        }
    }

    /**
     * The playback state changed.
     */
    public void setAlbum(String album) {
        currentAlbum = album;
    }

    public void onPlaybackChanged(boolean playing, long nowMillis) {
        policy.onPlaybackChanged(playing, nowMillis);
    }

    /**
     * The playback was stopped, so the track is over.
     */
    public void reset() {
        policy.reset();
        currentArtist = "";
        currentTitle = "";
        currentAlbum = "";
        broadcastId = "";
        nowPlayingSent = false;
    }

    /**
     * Checks whether the current track may be scrobbled and sends it when it
     * may.
     *
     * <p>This is called from the timer of the player service, not from the
     * metadata callback, because a track may only be scrobbled after it was
     * heard long enough.</p>
     */
    public void tick(long nowMillis) {
        if (!enabled || !hasSession() || client == null) {
            return;
        }

        if (currentArtist.isEmpty() || currentTitle.isEmpty()) {
            return;
        }

        if (!nowPlayingSent) {
            // The track shows up in the "now playing" list of the profile of
            // the user while it plays. That is not a scrobble.
            nowPlayingSent = true;
            sendNowPlaying(nowMillis);
        }

        LfmScrobblePolicy.Decision decision = policy.evaluate(nowMillis);
        if (decision != LfmScrobblePolicy.Decision.READY) {
            return;
        }

        // The track is marked as scrobbled before the call is made, so a slow
        // network cannot produce a second scrobble of the same track.
        policy.markScrobbled();
        sendScrobble(nowMillis);
    }

    private void sendNowPlaying(long nowMillis) {
        final LfmApiClient apiClient = client;
        final String key = sessionKey;
        final String artist = currentArtist;
        final String title = currentTitle;
        final String album = currentAlbum;
        final long started = trackStartedAtSeconds;

        executor.execute(() -> {
            try {
                apiClient.updateNowPlaying(key, artist, title, album, started, 0);
            } catch (Exception e) {
                AppLog.w(TAG, "The now playing update failed: " + e.getMessage());
            }
        });
    }

    private void sendScrobble(long nowMillis) {
        final LfmApiClient apiClient = client;
        final String key = sessionKey;
        final String artist = currentArtist;
        final String title = currentTitle;
        final String album = currentAlbum;
        final long started = trackStartedAtSeconds;

        executor.execute(() -> {
            try {
                boolean accepted = apiClient.scrobble(key, artist, title, album, started, 0);
                AppLog.i(TAG, "Last.fm scrobble accepted=" + accepted);
            } catch (Exception e) {
                AppLog.w(TAG, "The scrobble failed: " + e.getMessage());
            }
        });
    }
}
