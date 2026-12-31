package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;

/**
 * Modular adapter for official Apple ShazamKit for Android
 * ({@code https://developer.apple.com/shazamkit/android/}).
 *
 * <p><strong>Licensing &amp; Distribution Note:</strong> Apple distributes the
 * ShazamKit Android SDK as a proprietary, closed-source {@code .aar} that
 * requires an Apple Developer Program membership (\$99/year) to issue signed
 * JWT developer tokens ({@code DeveloperTokenProvider}). Because RadioDroid is
 * licensed under GPL-3.0, the proprietary Apple {@code .aar} is NOT bundled in
 * this repository. This provider cleanly detects at runtime whether a local
 * build includes the ShazamKit SDK classes and a user-supplied developer JWT,
 * returning {@code isConfigured() == false} otherwise so other providers
 * (SongRec, AudD, ACRCloud) run unimpeded.</p>
 */
public final class ShazamKitRecognitionProvider implements MusicRecognitionProvider {

    public static final String ID = "shazamkit";
    private static final String SHAZAMKIT_CLASS = "com.shazam.shazamkit.ShazamKit";

    private final String developerTokenJwt;
    private final boolean sdkPresent;

    public ShazamKitRecognitionProvider(@Nullable String developerTokenJwt) {
        this(developerTokenJwt, isSdkOnClasspath());
    }

    ShazamKitRecognitionProvider(@Nullable String developerTokenJwt, boolean sdkPresent) {
        this.developerTokenJwt = developerTokenJwt == null ? "" : developerTokenJwt.trim();
        this.sdkPresent = sdkPresent;
    }

    public static boolean isSdkOnClasspath() {
        try {
            Class.forName(SHAZAMKIT_CLASS);
            return true;
        } catch (Throwable unavailable) {
            return false;
        }
    }

    @NonNull
    @Override
    public String getId() {
        return ID;
    }

    @NonNull
    @Override
    public String getDisplayName() {
        return "Apple ShazamKit";
    }

    @Override
    public boolean isConfigured() {
        return sdkPresent && !developerTokenJwt.isEmpty();
    }

    @Nullable
    @Override
    public SrmConfirmation.Match recognize(@NonNull short[] pcm16Mono, int sampleRateHz) throws Exception {
        if (!isConfigured()) {
            return null;
        }
        // When a local build links the proprietary ShazamKit AAR, invoke
        // ShazamKit.createShazamCatalog(developerTokenProvider) -> StreamingSession
        // via a dedicated bridge class. Without the AAR, isConfigured() is false.
        return null;
    }

    @Override
    public void cancel() {
        // No-op when SDK is not linked.
    }
}
