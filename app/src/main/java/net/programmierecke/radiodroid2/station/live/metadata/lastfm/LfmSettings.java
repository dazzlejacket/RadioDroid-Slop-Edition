package net.programmierecke.radiodroid2.station.live.metadata.lastfm;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
/**
 * The settings of the Last.fm integration.
 *
 * <p>The keys live in one place, so that the settings screen, the scrobbler
 * and the login helper cannot drift apart.</p>
 *
 * <p>The API key and the API secret belong to the application, not to the
 * user. Because RadioDroid is open source and does not ship a key of its
 * own, they are read from the settings, where a user (or a distributor) can
 * put the key of their own Last.fm application. Without a key the scrobbling
 * stays switched off and the user is told why.</p>
 */
public final class LfmSettings {

    /** Whether the scrobbling is switched on. */
    public static final String PREF_ENABLED = "lastfm_enabled";

    /** The name of the Last.fm account. */
    public static final String PREF_USERNAME = "lastfm_username";

    /** The session key of the logged in account. */
    public static final String PREF_SESSION_KEY = "lastfm_session_key";

    /**
     * The API key of the Last.fm application.
     *
     * <p>This is the same key that the album art lookup uses, so the user
     * only has to enter it once.</p>
     */
    public static final String PREF_API_KEY = "last_fm_api_key";

    /** The API secret of the Last.fm application. */
    public static final String PREF_API_SECRET = "lastfm_api_secret";

    /** The minimum time a track has to be heard before it is scrobbled. */
    public static final String PREF_MINIMUM_LISTENING_SECONDS = "lastfm_minimum_listening_seconds";

    /** The default for the minimum listening time, in seconds. */
    public static final int DEFAULT_MINIMUM_LISTENING_SECONDS =
            LfmScrobblePolicy.DEFAULT_MINIMUM_LISTENING_SECONDS;

    /** Debug/QA only endpoint override, ignored outside debug builds. */
    public static final String PREF_API_BASE_DEBUG = "lastfm_api_base_debug";
    public static final String API_BASE = LfmApiClient.API_BASE;

    private LfmSettings() {
    }

    /** The preferences of the app. */
    @NonNull
    public static SharedPreferences preferences(@NonNull Context context) {
        return AppPreferences.of(context.getApplicationContext());
    }

    /** Whether the user wants the tracks to be scrobbled. */
    public static boolean isEnabled(@NonNull Context context) {
        return preferences(context).getBoolean(PREF_ENABLED, false);
    }

    /** The name of the account, or an empty string. */
    @NonNull
    public static String getUsername(@NonNull Context context) {
        String value = preferences(context).getString(PREF_USERNAME, "");
        return value == null ? "" : value.trim();
    }

    /** The session key, or an empty string. */
    @NonNull
    public static String getSessionKey(@NonNull Context context) {
        String value = preferences(context).getString(PREF_SESSION_KEY, "");
        return value == null ? "" : value.trim();
    }

    /** Stores the session key after a successful login. */
    public static void setSessionKey(@NonNull Context context, @Nullable String sessionKey) {
        preferences(context).edit()
                .putString(PREF_SESSION_KEY, sessionKey == null ? "" : sessionKey.trim())
                .apply();
    }

    /** The API key (user override if set, otherwise BuildConfig default), or an empty string. */
    @NonNull
    public static String getApiKey(@NonNull Context context) {
        return resolveCredential(preferences(context).getString(PREF_API_KEY, ""),
                net.programmierecke.radiodroid2.BuildConfig.LASTFM_API_KEY);
    }

    /** The API secret (user override if set, otherwise BuildConfig default), or an empty string. */
    @NonNull
    public static String getApiSecret(@NonNull Context context) {
        return resolveCredential(preferences(context).getString(PREF_API_SECRET, ""),
                net.programmierecke.radiodroid2.BuildConfig.LASTFM_API_SECRET);
    }

    @NonNull
    static String resolveCredential(@Nullable String preferenceValue, @Nullable String buildDefault) {
        String pref = preferenceValue == null ? "" : preferenceValue.trim();
        if (!pref.isEmpty()) {
            return pref;
        }
        return buildDefault == null ? "" : buildDefault.trim();
    }

    /** Whether an API key is configured. */
    public static boolean hasApiKey(@NonNull Context context) {
        return !getApiKey(context).isEmpty() && !getApiSecret(context).isEmpty();
    }

    /** The API endpoint. The override exists only for debug/QA device checks. */
    @NonNull
    public static String getApiBase(@NonNull Context context) {
        if (net.programmierecke.radiodroid2.BuildConfig.DEBUG) {
            String override = preferences(context).getString(PREF_API_BASE_DEBUG, "");
            if (override != null && !override.trim().isEmpty()) {
                return override.trim();
            }
        }
        return API_BASE;
    }

    /** The minimum time a track has to be heard, in seconds. */
    public static int getMinimumListeningSeconds(@NonNull Context context) {
        int value = getMinimumListeningSecondsRaw(context);
        return value > 0 ? value : DEFAULT_MINIMUM_LISTENING_SECONDS;
    }

    /**
     * The minimum listening time as it is stored.
     *
     * <p>A value that is not a number is treated as "not set", so a broken
     * preference cannot stop the scrobbling.</p>
     */
    public static int getMinimumListeningSecondsRaw(@NonNull Context context) {
        Object value = preferences(context).getAll().get(PREF_MINIMUM_LISTENING_SECONDS);
        if (value instanceof Integer) {
            return (Integer) value;
        }
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (NumberFormatException e) {
                return DEFAULT_MINIMUM_LISTENING_SECONDS;
            }
        }
        return DEFAULT_MINIMUM_LISTENING_SECONDS;
    }
}
