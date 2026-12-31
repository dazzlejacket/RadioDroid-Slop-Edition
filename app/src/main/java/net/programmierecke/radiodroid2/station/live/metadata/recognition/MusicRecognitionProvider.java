package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;

/**
 * Pluggable contract for an audio music recognition provider (such as
 * SongRec/SRM, AudD, ACRCloud, or Apple ShazamKit).
 *
 * <p>Every provider is independently toggleable and strictly isolated by
 * {@link MusicRecognitionManager} so a failing provider can never interrupt
 * radio playback or recording.</p>
 */
public interface MusicRecognitionProvider {

    /** Stable lowercase identifier, e.g. {@code "songrec"}, {@code "audd"}, {@code "acrcloud"}, {@code "shazamkit"}. */
    @NonNull
    String getId();

    /** Human-readable provider name. */
    @NonNull
    String getDisplayName();

    /** Whether this provider has the credentials/runtime support needed to run. */
    boolean isConfigured();

    /**
     * Attempts to recognize a 16-bit mono PCM audio snippet.
     *
     * @param pcm16Mono audio samples (caller owns and zeroes the buffer afterwards)
     * @param sampleRateHz sample rate in Hz (e.g. 16000)
     * @return a confirmed match candidate, or {@code null} if no match was found
     * @throws Exception on network, auth, rate-limit, or runtime errors
     */
    @Nullable
    SrmConfirmation.Match recognize(@NonNull short[] pcm16Mono, int sampleRateHz) throws Exception;

    /** Suggested retry-after backoff in milliseconds from the last error, or 0. */
    default long getRetryAfterMs() {
        return 0L;
    }

    /** Cancels any in-flight network request immediately. */
    void cancel();
}
