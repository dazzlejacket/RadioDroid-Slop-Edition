package net.programmierecke.radiodroid2.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Plain value object representing a radio station for on-device taste profiling
 * and recommendation scoring. Contains no Android framework dependencies.
 */
public final class DiscoveryStation {

    @NonNull
    public final String id;
    @NonNull
    public final String name;
    @NonNull
    public final String tags;
    @NonNull
    public final String language;
    @NonNull
    public final String countryCode;
    @NonNull
    public final String codec;
    public final int bitrate;
    public final int votes;
    public final int clickCount;
    public final int clickTrend;
    public final boolean working;
    @NonNull
    public final String homepage;

    public DiscoveryStation(
            @Nullable String id,
            @Nullable String name,
            @Nullable String tags,
            @Nullable String language,
            @Nullable String countryCode,
            @Nullable String codec,
            int bitrate,
            int votes,
            int clickCount,
            int clickTrend,
            boolean working,
            @Nullable String homepage) {
        this.id = safe(id);
        this.name = safe(name);
        this.tags = safe(tags);
        this.language = safe(language);
        this.countryCode = safe(countryCode).toUpperCase(Locale.ROOT);
        this.codec = safe(codec);
        this.bitrate = Math.max(0, bitrate);
        this.votes = Math.max(0, votes);
        this.clickCount = Math.max(0, clickCount);
        this.clickTrend = clickTrend;
        this.working = working;
        this.homepage = safe(homepage);
    }

    @NonNull
    private static String safe(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
