package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

/**
 * The settings of the StellarTunerLog service.
 *
 * <p>The service needs a key, and the key belongs to the user: the user gets
 * it from the service and enters it here. The app has no key of its own, does
 * not sell one, and does not share the key of one user with another. The key
 * is a credential, so it never goes into the log.</p>
 *
 * <p>The service is switched off by default, because the app cannot do
 * anything with it until the user has entered a key.</p>
 */
public final class StellarTunerSettings {

    /** The setting that says whether the service is used. */
    public static final String PREF_ENABLED = "stellartuner_enabled";

    /** The setting that holds the key of the user. */
    public static final String PREF_API_KEY = "stellartuner_api_key";

    /** The name of the service, as it is shown to the user. */
    public static final String SERVICE_NAME = "StellarTunerLog";

    private StellarTunerSettings() {
    }

    /**
     * Whether the service is used.
     *
     * @param context the context of the app.
     * @return true when the user wants the service to be used.
     */
    public static boolean isEnabled(@NonNull Context context) {
        return preferences(context).getBoolean(PREF_ENABLED, false);
    }

    /**
     * Switches the service on or off.
     *
     * @param context the context of the app.
     * @param enabled whether the service shall be used.
     */
    public static void setEnabled(@NonNull Context context, boolean enabled) {
        preferences(context).edit().putBoolean(PREF_ENABLED, enabled).apply();
    }

    /**
     * The key of the user.
     *
     * @param context the context of the app.
     * @return the key, or an empty text when there is none.
     */
    @NonNull
    public static String getApiKey(@NonNull Context context) {
        String key = preferences(context).getString(PREF_API_KEY, "");
        return (key == null) ? "" : key.trim();
    }

    /**
     * Writes the key of the user.
     *
     * @param context the context of the app.
     * @param key the key, may be null to forget it.
     */
    public static void setApiKey(@NonNull Context context, @Nullable String key) {
        preferences(context).edit().putString(PREF_API_KEY, (key == null) ? "" : key.trim()).apply();
    }

    /**
     * Whether the user has entered a key.
     *
     * @param context the context of the app.
     * @return true when there is a key.
     */
    public static boolean hasApiKey(@NonNull Context context) {
        return !getApiKey(context).isEmpty();
    }

    /**
     * Whether the service can be used at all.
     *
     * <p>The service needs a key, so it can only be used when the user has
     * entered one.</p>
     *
     * @param context the context of the app.
     * @return true when the service is switched on and has a key.
     */
    public static boolean isUsable(@NonNull Context context) {
        return isEnabled(context) && hasApiKey(context);
    }

    @NonNull
    private static SharedPreferences preferences(@NonNull Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }
}
