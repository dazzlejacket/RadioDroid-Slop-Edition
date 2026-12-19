package net.programmierecke.radiodroid2.station.live.metadata.listenbrainz;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobblePolicy;

import java.util.concurrent.Executor;

/**
 * Sends heard tracks to ListenBrainz.
 *
 * <p>Uses the same listening-time policy as Last.fm: a track is sent only
 * after it was heard for the configured minimum time, only while the player
 * really plays, and only once per broadcast. The timestamp is the moment the
 * track started, not the moment the network call is made.</p>
 */
public final class ListenBrainzScrobbler {
    private static final String TAG = "ListenBrainzScrobbler";

    private final LfmScrobblePolicy policy;
    private final Executor executor;

    @Nullable
    private ListenBrainzApiClient client;
    private String token = "";
    private boolean enabled;

    private String currentArtist = "";
    private String currentTitle = "";
    private String currentAlbum = "";
    private String broadcastId = "";
    private long trackStartedAtSeconds;
    private boolean nowPlayingSent;

    public ListenBrainzScrobbler(@NonNull Executor executor, int minimumListeningSeconds) {
        this.executor = executor;
        this.policy = new LfmScrobblePolicy(minimumListeningSeconds);
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) reset();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setToken(@Nullable String token) {
        this.token = token == null ? "" : token.trim();
    }

    public boolean hasToken() {
        return !token.isEmpty();
    }

    public void setClient(@Nullable ListenBrainzApiClient client) {
        this.client = client;
    }

    @NonNull
    public LfmScrobblePolicy getPolicy() {
        return policy;
    }

    public void onTrackChanged(@Nullable String artist, @Nullable String title, @Nullable String album,
                               @NonNull String broadcast, long nowMillis) {
        onTrackChanged(artist, title, album, broadcast, nowMillis, nowMillis);
    }

    /**
     * @param playedAtMillis the moment the track started, or the observation
     *                       time when no start time is known.
     */
    public void onTrackChanged(@Nullable String artist, @Nullable String title, @Nullable String album,
                               @NonNull String broadcast, long playedAtMillis, long nowMillis) {
        String newArtist = artist == null ? "" : artist.trim();
        String newTitle = title == null ? "" : title.trim();
        String newAlbum = album == null ? "" : album.trim();
        String newBroadcast = broadcast == null ? "" : broadcast;

        boolean sameTrack = newBroadcast.equals(broadcastId)
                && newArtist.equals(currentArtist) && newTitle.equals(currentTitle);
        policy.onTrackChanged(newArtist, newTitle, newBroadcast, nowMillis);
        currentAlbum = newAlbum;
        if (!sameTrack) {
            broadcastId = newBroadcast;
            currentArtist = newArtist;
            currentTitle = newTitle;
            long start = playedAtMillis > 0 ? playedAtMillis : nowMillis;
            trackStartedAtSeconds = start / 1000L;
            nowPlayingSent = false;
        }
    }

    public void setAlbum(String album) {
        currentAlbum = album == null ? "" : album;
    }

    public void onPlaybackChanged(boolean playing, long nowMillis) {
        policy.onPlaybackChanged(playing, nowMillis);
    }

    public void reset() {
        policy.reset();
        currentArtist = "";
        currentTitle = "";
        currentAlbum = "";
        broadcastId = "";
        nowPlayingSent = false;
    }

    public void tick(long nowMillis) {
        if (!enabled || !hasToken() || client == null) {
            return;
        }
        if (currentArtist.isEmpty() || currentTitle.isEmpty()) {
            return;
        }
        if (!nowPlayingSent) {
            nowPlayingSent = true;
            sendPlayingNow();
        }
        if (policy.evaluate(nowMillis) != LfmScrobblePolicy.Decision.READY) {
            return;
        }
        // Marked before the call so a slow network cannot produce a duplicate.
        policy.markScrobbled();
        sendListen();
    }

    private void sendPlayingNow() {
        final ListenBrainzApiClient api = client;
        final String artist = currentArtist;
        final String title = currentTitle;
        final String album = currentAlbum;
        executor.execute(() -> {
            try {
                api.submitPlayingNow(artist, title, album);
            } catch (Exception failure) {
                AppLog.w(TAG, "The now playing update failed");
            }
        });
    }

    private void sendListen() {
        final ListenBrainzApiClient api = client;
        final String artist = currentArtist;
        final String title = currentTitle;
        final String album = currentAlbum;
        final long started = trackStartedAtSeconds;
        executor.execute(() -> {
            try {
                boolean accepted = api.submitSingle(artist, title, album, started);
                AppLog.i(TAG, "ListenBrainz submission accepted=" + accepted);
            } catch (Exception failure) {
                AppLog.w(TAG, "The scrobble failed");
            }
        });
    }
}
