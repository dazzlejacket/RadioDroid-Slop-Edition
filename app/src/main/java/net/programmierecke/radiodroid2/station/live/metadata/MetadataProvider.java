package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * The services that can tell the app which track plays on a channel.
 *
 * <p>The streams of the SiriusXM channels do not report the track that they
 * play, so the app asks a service that knows it. Two services can do that:
 * xmplaylist, which needs nothing from the user, and StellarTunerLog, which
 * needs a key of the user.</p>
 *
 * <p>The class is plain Java, so the rule that reads the choice of the user
 * can be checked in a unit test.</p>
 */
public enum MetadataProvider {

    /** The xmplaylist service. It needs no key. */
    XMPLAYLIST("xmplaylist"),

    /** The StellarTunerLog service. It needs a key that belongs to the user. */
    STELLARTUNER("stellartuner");

    /** The name of the provider as it is kept in the settings. */
    @NonNull
    private final String key;

    MetadataProvider(@NonNull String key) {
        this.key = key;
    }

    /**
     * The name of the provider as it is kept in the settings.
     *
     * @return the name of the provider.
     */
    @NonNull
    public String getKey() {
        return key;
    }

    /**
     * The provider with that name.
     *
     * <p>A name that is not known is not a reason to stop the playback, so
     * the first provider is used.</p>
     *
     * @param key the name from the settings, may be null.
     * @return the provider, never null.
     */
    @NonNull
    public static MetadataProvider fromKey(@Nullable String key) {
        if (key != null) {
            String wanted = key.trim().toLowerCase(Locale.US);
            for (MetadataProvider provider : values()) {
                if (provider.key.equals(wanted)) {
                    return provider;
                }
            }
        }
        return XMPLAYLIST;
    }

    /**
     * The name of the service that a track came from.
     *
     * <p>The name is used in the log of the app, so that it can be seen which
     * service named the track.</p>
     *
     * @param source where the track came from.
     * @return the name of the service.
     */
    @NonNull
    public static String nameOf(@NonNull MetadataSource source) {
        if (source == MetadataSource.DISCOVERY) return "discovery";
        return (source == MetadataSource.STELLARTUNER) ? STELLARTUNER.key : XMPLAYLIST.key;
    }
}
