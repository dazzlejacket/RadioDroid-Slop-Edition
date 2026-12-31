package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmAudioTap;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmProvider;

import java.util.Arrays;

import okhttp3.OkHttpClient;

/**
 * Wraps the existing on-device SongRec / SRM fingerprinting provider inside
 * the modular {@link MusicRecognitionProvider} interface.
 */
public final class SongRecRecognitionProvider implements MusicRecognitionProvider {

    public static final String ID = "songrec";

    private final SrmProvider delegate;
    private final boolean nativeAvailable;

    public SongRecRecognitionProvider(@NonNull OkHttpClient client, boolean nativeAvailable) {
        this.delegate = new SrmProvider(client);
        this.nativeAvailable = nativeAvailable;
    }

    @NonNull
    @Override
    public String getId() {
        return ID;
    }

    @NonNull
    @Override
    public String getDisplayName() {
        return "SongRec (On-Device Fingerprint)";
    }

    @Override
    public boolean isConfigured() {
        return nativeAvailable;
    }

    @Nullable
    @Override
    public SrmConfirmation.Match recognize(@NonNull short[] pcm16Mono, int sampleRateHz) throws Exception {
        if (!nativeAvailable) {
            return null;
        }
        // Pass a copy because SrmProvider zeroes its Window.pcm array in finally.
        short[] copy = Arrays.copyOf(pcm16Mono, pcm16Mono.length);
        SrmAudioTap.Window window = new SrmAudioTap.Window(copy, sampleRateHz, 0L);
        return delegate.recognize(window);
    }

    @Override
    public long getRetryAfterMs() {
        return delegate.retryAfterMs;
    }

    @Override
    public void cancel() {
        delegate.cancel();
    }
}
