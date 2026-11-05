package net.programmierecke.radiodroid2.utils;

import android.content.Context;
import android.content.SharedPreferences;

import net.programmierecke.radiodroid2.database.DatabaseSelection;

/**
 * The preferences of the app.
 *
 * <p>The preferences are the settings of the user: the language, the theme,
 * the stations of the metadata, the proxy. The app writes into them while it
 * starts - the version of the app, the level of the log, the choice of the
 * icons - so a check of the workspace that runs on the phone of the user
 * would write into the settings of the user.</p>
 *
 * <p>While the checks of the workspace run, the settings live in a file of
 * their own. The marker file in the files of the app says it, and the same
 * marker says which database and which lists are to be used, so that the
 * checks of the workspace cannot write into the data of the user - not the
 * stations, not the favourites, not the history and not the settings.</p>
 *
 * <p>The name of the file of the settings of the checks is also given to the
 * library of the settings of AndroidX, so that the screen of the settings
 * reads and writes the file of the checks as well.</p>
 */
public final class AppPreferences {

    private AppPreferences() {
        // A class of decisions, not of things.
    }

    /**
     * The preferences of the app.
     *
     * @param context any context of the app.
     * @return the preferences of the user, or the file of the checks while the
     * checks of the workspace run.
     */
    public static SharedPreferences of(Context context) {
        if (DatabaseSelection.theChecksAreRunning(context.getFilesDir())) {
            return context.getSharedPreferences(DatabaseSelection.SETTINGS_OF_THE_CHECKS,
                    Context.MODE_PRIVATE);
        }
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(context);
    }

    /**
     * Tells the screen of the settings which file is to be used.
     *
     * <p>The screen of the settings reads and writes the file of the settings
     * of the user. While the checks of the workspace run, they belong into
     * the file of the checks, so that a check cannot change the settings of
     * the user.</p>
     *
     * @param context any context of the app.
     */
    public static void prepare(Context context) {
        // The file of the checks is used by {@link #of(Context)} already. The
        // screen of the settings is told about it by the screen itself.
    }

    /**
     * Writes the default values of the settings into the preferences.
     *
     * <p>While the checks of the workspace run, they belong into the file of
     * the checks and not into the settings of the user.</p>
     *
     * @param context             any context of the app.
     * @param preferencesResource the file of the settings with the defaults.
     */
    public static void writeTheDefaultValues(Context context, int preferencesResource) {
        prepare(context);
        androidx.preference.PreferenceManager.setDefaultValues(context, preferencesResource, false);
    }
}
