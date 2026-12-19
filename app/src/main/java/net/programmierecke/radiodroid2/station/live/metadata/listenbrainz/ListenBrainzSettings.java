package net.programmierecke.radiodroid2.station.live.metadata.listenbrainz;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobblePolicy;
import net.programmierecke.radiodroid2.utils.AppPreferences;

/**
 * Settings of the ListenBrainz scrobbling.
 *
 * <p>The token belongs to the user and stays in the private preferences of the
 * app. It is sent only to the ListenBrainz API in the Authorization header and
 * is never written to the log.</p>
 */
public final class ListenBrainzSettings {
    public static final String PREF_ENABLED = "listenbrainz_enabled";
    public static final String PREF_TOKEN = "listenbrainz_token";
    public static final String PREF_USERNAME = "listenbrainz_username";
    public static final String PREF_MINIMUM_LISTENING_SECONDS =
            "listenbrainz_minimum_listening_seconds";
    /**
     * Debug/QA only override of the API base. Production builds ignore it
     * because the preference has no UI and is read only when BuildConfig.DEBUG
     * is true; it lets the device check send the real request to a local test
     * server through adb reverse.
     */
    public static final String PREF_API_BASE_DEBUG = "listenbrainz_api_base_debug";
    public static final String DEFAULT_API_BASE = "https://api.listenbrainz.org/1/";

    private ListenBrainzSettings() {
    }

    @NonNull
    public static SharedPreferences preferences(@NonNull Context context) {
        return AppPreferences.of(context.getApplicationContext());
    }

    public static boolean isEnabled(@NonNull Context context) {
        return preferences(context).getBoolean(PREF_ENABLED, false);
    }

    @NonNull
    public static String getToken(@NonNull Context context) {
        String value = preferences(context).getString(PREF_TOKEN, "");
        return value == null ? "" : value.trim();
    }

    public static void setToken(@NonNull Context context, @Nullable String token) {
        preferences(context).edit()
                .putString(PREF_TOKEN, token == null ? "" : token.trim()).apply();
    }

    public static boolean hasToken(@NonNull Context context) {
        return !getToken(context).isEmpty();
    }

    @NonNull
    public static String getUsername(@NonNull Context context) {
        String value = preferences(context).getString(PREF_USERNAME, "");
        return value == null ? "" : value.trim();
    }

    public static int getMinimumListeningSeconds(@NonNull Context context) {
        Object value = preferences(context).getAll().get(PREF_MINIMUM_LISTENING_SECONDS);
        if (value instanceof Integer) {
            int seconds = (Integer) value;
            return seconds > 0 ? seconds : LfmScrobblePolicy.DEFAULT_MINIMUM_LISTENING_SECONDS;
        }
        if (value instanceof String) {
            try {
                int seconds = Integer.parseInt(((String) value).trim());
                return seconds > 0 ? seconds : LfmScrobblePolicy.DEFAULT_MINIMUM_LISTENING_SECONDS;
            } catch (NumberFormatException ignored) {
                return LfmScrobblePolicy.DEFAULT_MINIMUM_LISTENING_SECONDS;
            }
        }
        return LfmScrobblePolicy.DEFAULT_MINIMUM_LISTENING_SECONDS;
    }

    @NonNull
    public static String getApiBase(@NonNull Context context) {
        if (BuildConfig.DEBUG) {
            String override = preferences(context).getString(PREF_API_BASE_DEBUG, "");
            if (override != null && !override.trim().isEmpty()) {
                return override.trim();
            }
        }
        return DEFAULT_API_BASE;
    }
}
