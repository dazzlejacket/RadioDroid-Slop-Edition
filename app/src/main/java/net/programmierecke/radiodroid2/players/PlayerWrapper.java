package net.programmierecke.radiodroid2.players;

import android.content.Context;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.recording.Recordable;

import okhttp3.OkHttpClient;

public interface PlayerWrapper extends Recordable {
    interface PlayListener {
        void onStateChanged(PlayState state);

        default void onAudioPositionAdvancing(long observedAtMillis) { }

        /**
         * The stream named a song at this place in the audio.
         *
         * <p>The place is the position of the player when the name arrived.
         * It is the evidence of the audio that does not come from an outside
         * service, and it is what shows that an outside service is in step
         * with the audio of this station.</p>
         *
         * @param rawTitle       the song as the stream named it
         * @param positionMillis the place of the name in the audio
         */
        default void onStreamSongAnnounced(String rawTitle, long positionMillis) { }

        default void onStreamQualityVerified(@NonNull net.programmierecke.radiodroid2.station.StreamQuality quality) { }

        void onPlayerWarning(final int messageId);

        void onPlayerError(final int messageId);

        void onDataSourceShoutcastInfo(ShoutcastInfo shoutcastInfo, boolean isHls);

        void onDataSourceStreamLiveInfo(StreamLiveInfo liveInfo);
    }

    void playRemote(@NonNull OkHttpClient httpClient, @NonNull String streamUrl, @NonNull Context context, boolean isAlarm);

    void pause();

    void stop();

    /**
     * Opens the stream again without resolving the station link again.
     *
     * <p>Used when the stream died but the player is still alive. A player
     * that cannot do that reports {@link #isReconnectPossible()} as false.</p>
     */
    void reconnect();

    /** Whether {@link #reconnect()} can do anything. */
    boolean isReconnectPossible();

    boolean isPlaying();

    long getBufferedMs();

    // Rewind feature: jump back by the given number of ms within any retained time-shift
    // buffer. Returns how many ms were actually skipped back (0 if the player cannot rewind,
    // e.g. MediaPlayer or nothing buffered).
    long seekBackward(long ms);

    int getAudioSessionId();

    long getTotalTransferredBytes();

    long getCurrentPlaybackTransferredBytes();

    boolean isLocal();

    void setVolume(float newVolume);

    void setStateListener(PlayListener listener);
}
