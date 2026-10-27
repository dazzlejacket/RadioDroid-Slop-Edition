package net.programmierecke.radiodroid2.station.live.metadata;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

/**
 * The setting that says which service is asked first for the name of the track.
 *
 * <p>The user puts one service in front. The other one is only a way out, so
 * that a service that is down does not leave the player without the name of
 * the track.</p>
 */
public final class MetadataProviderSettings {

    /** The setting that holds the name of the service that is asked first. */
    public static final String PREF_PRIORITY = "metadata_provider_priority";

    private MetadataProviderSettings() {
    }

    /**
     * The service that is asked first.
     *
     * @param context the context of the app.
     * @return the service, never null.
     */
    @NonNull
    public static MetadataProvider getPriority(@NonNull Context context) {
        String stored = preferences(context).getString(PREF_PRIORITY,
                MetadataProvider.XMPLAYLIST.getKey());
        return MetadataProvider.fromKey(stored);
    }

    /**
     * Writes the service that is asked first.
     *
     * @param context the context of the app.
     * @param provider the service.
     */
    public static void setPriority(@NonNull Context context, @NonNull MetadataProvider provider) {
        preferences(context).edit().putString(PREF_PRIORITY, provider.getKey()).apply();
    }

    @NonNull
    private static SharedPreferences preferences(@NonNull Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }
}
