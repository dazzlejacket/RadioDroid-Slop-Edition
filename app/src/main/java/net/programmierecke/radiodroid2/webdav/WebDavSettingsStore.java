/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.webdav;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

/**
 * Reads and writes the WebDAV settings in the default preferences.
 *
 * <p>The password is stored in the preferences like every other setting of
 * this app. It is never written to the log.</p>
 */
public final class WebDavSettingsStore {

    public static final String PREF_ENABLED = "settings_webdav_enabled";
    public static final String PREF_URL = "settings_webdav_url";
    public static final String PREF_DIRECTORY = "settings_webdav_directory";
    public static final String PREF_USERNAME = "settings_webdav_username";
    public static final String PREF_PASSWORD = "settings_webdav_password";
    public static final String PREF_AUTO_BACKUP = "settings_webdav_auto_backup";

    private WebDavSettingsStore() {
    }

    @NonNull
    private static SharedPreferences preferences(@NonNull Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    public static boolean isEnabled(@NonNull Context context) {
        return preferences(context).getBoolean(PREF_ENABLED, false);
    }

    public static void setEnabled(@NonNull Context context, boolean enabled) {
        preferences(context).edit().putBoolean(PREF_ENABLED, enabled).apply();
    }

    public static boolean isAutoBackupEnabled(@NonNull Context context) {
        return preferences(context).getBoolean(PREF_AUTO_BACKUP, false);
    }

    public static void setAutoBackupEnabled(@NonNull Context context, boolean enabled) {
        preferences(context).edit().putBoolean(PREF_AUTO_BACKUP, enabled).apply();
    }

    @NonNull
    public static String getUrl(@NonNull Context context) {
        return preferences(context).getString(PREF_URL, "");
    }

    @NonNull
    public static String getDirectory(@NonNull Context context) {
        return preferences(context).getString(PREF_DIRECTORY, "");
    }

    @NonNull
    public static String getUsername(@NonNull Context context) {
        return preferences(context).getString(PREF_USERNAME, "");
    }

    @NonNull
    public static String getPassword(@NonNull Context context) {
        return preferences(context).getString(PREF_PASSWORD, "");
    }

    /**
     * Builds the current settings.
     *
     * @return the settings, or {@code null} when they are incomplete or
     *         invalid. The caller shows the user a meaningful message then.
     */
    @Nullable
    public static WebDavSettings load(@NonNull Context context) {
        try {
            return new WebDavSettings(
                    getUrl(context),
                    getDirectory(context),
                    getUsername(context),
                    getPassword(context));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Stores the given settings. */
    public static void save(@NonNull Context context, @NonNull WebDavSettings settings) {
        preferences(context).edit()
                .putString(PREF_URL, settings.getUrl())
                .putString(PREF_DIRECTORY, settings.getDirectory())
                .putString(PREF_USERNAME, settings.getUsername())
                .putString(PREF_PASSWORD, settings.getPassword())
                .apply();
    }
}
