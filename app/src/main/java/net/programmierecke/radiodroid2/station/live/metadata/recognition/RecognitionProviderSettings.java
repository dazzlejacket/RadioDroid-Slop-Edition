package net.programmierecke.radiodroid2.station.live.metadata.recognition;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import okhttp3.OkHttpClient;

/**
 * Per-provider enable flags and user-supplied credentials for modular music
 * recognition. Preserves the existing {@code settings_srm_enabled} preference
 * key so existing user configurations continue working unchanged.
 */
public final class RecognitionProviderSettings {

    public static final String KEY_MASTER_ENABLED = "settings_srm_enabled";
    public static final String KEY_SONGREC_ENABLED = "settings_recognition_songrec_enabled";
    public static final String KEY_AUDD_ENABLED = "settings_recognition_audd_enabled";
    public static final String KEY_AUDD_TOKEN = "settings_recognition_audd_token";
    public static final String KEY_ACRCLOUD_ENABLED = "settings_recognition_acrcloud_enabled";
    public static final String KEY_ACRCLOUD_HOST = "settings_recognition_acrcloud_host";
    public static final String KEY_ACRCLOUD_KEY = "settings_recognition_acrcloud_key";
    public static final String KEY_ACRCLOUD_SECRET = "settings_recognition_acrcloud_secret";
    public static final String KEY_SHAZAMKIT_ENABLED = "settings_recognition_shazamkit_enabled";
    public static final String KEY_SHAZAMKIT_TOKEN = "settings_recognition_shazamkit_token";
    public static final String KEY_FALLBACK_WHEN_UNAVAILABLE = "settings_recognition_fallback_enabled";

    public final boolean masterEnabled;
    public final boolean songRecEnabled;
    public final boolean auddEnabled;
    @NonNull public final String auddToken;
    public final boolean acrCloudEnabled;
    @NonNull public final String acrCloudHost;
    @NonNull public final String acrCloudKey;
    @NonNull public final String acrCloudSecret;
    public final boolean shazamKitEnabled;
    @NonNull public final String shazamKitToken;
    public final boolean fallbackWhenAuthoritativeUnavailable;

    public RecognitionProviderSettings(boolean masterEnabled,
                                       boolean songRecEnabled,
                                       boolean auddEnabled,
                                       @Nullable String auddToken,
                                       boolean acrCloudEnabled,
                                       @Nullable String acrCloudHost,
                                       @Nullable String acrCloudKey,
                                       @Nullable String acrCloudSecret,
                                       boolean shazamKitEnabled,
                                       @Nullable String shazamKitToken,
                                       boolean fallbackWhenAuthoritativeUnavailable) {
        this.masterEnabled = masterEnabled;
        this.songRecEnabled = songRecEnabled;
        this.auddEnabled = auddEnabled;
        this.auddToken = safe(auddToken);
        this.acrCloudEnabled = acrCloudEnabled;
        this.acrCloudHost = safe(acrCloudHost);
        this.acrCloudKey = safe(acrCloudKey);
        this.acrCloudSecret = safe(acrCloudSecret);
        this.shazamKitEnabled = shazamKitEnabled;
        this.shazamKitToken = safe(shazamKitToken);
        this.fallbackWhenAuthoritativeUnavailable = fallbackWhenAuthoritativeUnavailable;
    }

    @NonNull
    public static RecognitionProviderSettings fromPreferences(@NonNull SharedPreferences prefs) {
        boolean master = prefs.getBoolean(KEY_MASTER_ENABLED, false);
        return new RecognitionProviderSettings(
                master,
                prefs.getBoolean(KEY_SONGREC_ENABLED, true),
                prefs.getBoolean(KEY_AUDD_ENABLED, false),
                prefs.getString(KEY_AUDD_TOKEN, ""),
                prefs.getBoolean(KEY_ACRCLOUD_ENABLED, false),
                prefs.getString(KEY_ACRCLOUD_HOST, ""),
                prefs.getString(KEY_ACRCLOUD_KEY, ""),
                prefs.getString(KEY_ACRCLOUD_SECRET, ""),
                prefs.getBoolean(KEY_SHAZAMKIT_ENABLED, false),
                prefs.getString(KEY_SHAZAMKIT_TOKEN, ""),
                prefs.getBoolean(KEY_FALLBACK_WHEN_UNAVAILABLE, true)
        );
    }

    public boolean anyProviderEnabled() {
        return masterEnabled && (songRecEnabled || auddEnabled || acrCloudEnabled || shazamKitEnabled);
    }

    @NonNull
    public List<MusicRecognitionProvider> buildEnabledProviders(@NonNull OkHttpClient client,
                                                                boolean songRecNativeAvailable) {
        List<MusicRecognitionProvider> list = new ArrayList<>();
        if (!masterEnabled) {
            return list;
        }
        if (shazamKitEnabled) {
            ShazamKitRecognitionProvider p = new ShazamKitRecognitionProvider(shazamKitToken);
            if (p.isConfigured()) list.add(p);
        }
        if (auddEnabled) {
            AudDRecognitionProvider p = new AudDRecognitionProvider(client, auddToken);
            if (p.isConfigured()) list.add(p);
        }
        if (acrCloudEnabled) {
            AcrCloudRecognitionProvider p = new AcrCloudRecognitionProvider(
                    client, acrCloudHost, acrCloudKey, acrCloudSecret);
            if (p.isConfigured()) list.add(p);
        }
        if (songRecEnabled) {
            SongRecRecognitionProvider p = new SongRecRecognitionProvider(client, songRecNativeAvailable);
            if (p.isConfigured()) list.add(p);
        }
        return list;
    }

    @NonNull
    private static String safe(@Nullable String s) {
        return s == null ? "" : s.trim();
    }
}
