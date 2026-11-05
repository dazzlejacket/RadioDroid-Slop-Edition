package net.programmierecke.radiodroid2.database;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.logging.AppLog;

import java.io.File;
import java.io.IOException;

/**
 * Which files the app is to work in.
 *
 * <p>The app keeps two kinds of database apart:</p>
 *
 * <ul>
 *   <li>the database <em>of the user</em>, with the stations, the favourites
 *       and the history of the user. It is the database of the install that
 *       the user uses, and nothing of the workspace may write into it.</li>
 *   <li>the database <em>of the checks</em>, a second file in the same
 *       sandbox. The checks of the workspace - a metadata stress test, a
 *       recording test, a test of the pruning of the history - use it, so
 *       that the rows that they write are rows of a throwaway database and
 *       never rows of the user.</li>
 * </ul>
 *
 * <p>The reason is a real accident. On the 3rd of November 2026 a check of
 * the workspace wrote about a thousand rows of a synthetic history into the
 * database of the user, and the app then threw the oldest rows of the real
 * history away to keep the table at its limit. The rows of the user were
 * lost before the check could clean up after itself. A check that cannot
 * write into the database of the user cannot destroy it.</p>
 *
 * <p>The lists of the stations - the favourites, the stations that were played
 * last and the copy of the directory of the radio browser - are kept apart in
 * the same way. They live in the preferences of the app, and the tests of the
 * screen clear the first two on purpose and replace the third by the stations
 * of the test. While the checks run, they live in a file of their own, so that
 * the data of the user is not touched there either.</p>
 *
 * <p>This class holds the decisions and nothing else, so that they can be
 * checked in a unit test without an Android device. The marker file that says
 * which files are to be used is read here, and the files are opened by
 * {@link RadioDroidDatabase} and by
 * {@link net.programmierecke.radiodroid2.StationSaveManager}.</p>
 */
public final class DatabaseSelection {

    private static final String TAG = "DatabaseSelection";

    /** The name of the database file of the user. */
    public static final String DATABASE_OF_THE_USER = "radio_droid_database";

    /** The name of the database file of the checks. */
    public static final String DATABASE_OF_THE_CHECKS = "radio_droid_database_check";

    /**
     * The name of the marker file in the files of the app.
     *
     * <p>When the file is there, the app works in the database of the
     * checks. The file is empty and it is not a setting of the user: it is
     * put there by the scripts of the workspace and taken away again when
     * the check is over.</p>
     */
    public static final String MARKER_FILE_OF_THE_CHECKS = "the_database_of_the_checks";

    /**
     * The name of the file of the preferences that holds the lists of the
     * stations while the checks of the workspace run.
     *
     * <p>The lists are the favourites of the user, the stations that were
     * played last and the copy of the directory of the radio browser. The
     * tests of the screen clear the first two on purpose and replace the
     * third by the stations of the test, so that in the preferences of the app
     * they would destroy the data of the user.</p>
     */
    public static final String PREFERENCES_OF_THE_CHECKS = "radiodroid_stations_of_the_checks";

    /**
     * The name of the file of the preferences that holds the settings of the
     * app while the checks of the workspace run.
     *
     * <p>The settings are the choices of the user: the language, the theme,
     * the stations of the metadata, the proxy. The app writes into them when
     * it starts - the version of the app, the level of the log, the choice of
     * the icons - so a check that runs on the phone of the user would write
     * into the settings of the user. While the checks run, the settings live
     * in a file of their own.</p>
     */
    public static final String SETTINGS_OF_THE_CHECKS = "radiodroid_settings_of_the_checks";

    private DatabaseSelection() {
        // A class of decisions, not of things.
    }

    /**
     * Whether the checks of the workspace run.
     *
     * <p>The marker file in the files of the app says it. The check only
     * looks at the folder that is given to it, so that it can be checked in a
     * unit test without a phone - and so that the marker is read in one place
     * only.</p>
     *
     * @param filesDir the files of the app.
     * @return whether the checks of the workspace run.
     */
    public static boolean theChecksAreRunning(@NonNull File filesDir) {
        return new File(filesDir, MARKER_FILE_OF_THE_CHECKS).exists();
    }

    /**
     * The name of the file of the preferences that holds the lists of the
     * stations.
     *
     * @param useTheListsOfTheChecks whether the checks of the workspace run.
     * @return the name of the file, or {@code null} when the lists are in the
     * preferences of the app itself.
     */
    @Nullable
    public static String preferencesOfTheLists(boolean useTheListsOfTheChecks) {
        return useTheListsOfTheChecks ? PREFERENCES_OF_THE_CHECKS : null;
    }

    /**
     * Whether the file of the files of the app is scratch that the app may
     * delete when it starts.
     *
     * <p>The files of the app are the scratch space of the app - a playlist
     * that is written there is scratch - and the app empties them at the
     * start. The marker of the checks is not scratch: it says which files the
     * app is to work in, and it has to survive the start of the app. If it
     * were deleted, the app would go back to the database and to the
     * preferences of the user in the middle of a run of the checks.</p>
     *
     * @param name the name of the file.
     * @return whether the file may be deleted when the app starts.
     */
    public static boolean isScratchOfTheApp(@NonNull String name) {
        return !MARKER_FILE_OF_THE_CHECKS.equals(name);
    }

    /**
     * Puts the marker of the checks into the files of the app.
     *
     * <p>The app reads the marker while it starts, so the marker has to be
     * there before the app starts. The runner of the tests puts it there
     * itself, so that the tests of the workspace cannot write into the data
     * of the user - not the stations, not the favourites, not the history and
     * not the settings.</p>
     *
     * <p>The marker used to be put there by the scripts of the workspace, and
     * the orchestrator of the tests clears the data of the app after every
     * test. The marker was gone with it, and the app went back to the
     * database of the user in the middle of the run of the tests.</p>
     *
     * @param filesDir the files of the app.
     * @return whether the marker is there.
     */
    public static boolean markThatTheChecksAreRunning(@NonNull File filesDir) {
        final File marker = new File(filesDir, MARKER_FILE_OF_THE_CHECKS);
        if (marker.exists()) {
            return true;
        }
        try {
            // The marker is empty: it says that the checks run, and nothing
            // else.
            return marker.createNewFile();
        } catch (IOException failure) {
            AppLog.w(TAG, "The marker of the checks could not be put in place: "
                    + failure.getMessage());
            return false;
        }
    }

    /**
     * Takes the marker of the checks away.
     *
     * @param filesDir the files of the app.
     * @return whether the marker is gone.
     */
    public static boolean forgetThatTheChecksAreRunning(@NonNull File filesDir) {
        final File marker = new File(filesDir, MARKER_FILE_OF_THE_CHECKS);
        return !marker.exists() || marker.delete();
    }

    /**
     * The name of the database file that is to be used.
     *
     * @param useTheDatabaseOfTheChecks whether the checks of the workspace
     *                                  run.
     * @return the name of the file of the database.
     */
    @NonNull
    public static String databaseName(boolean useTheDatabaseOfTheChecks) {
        return useTheDatabaseOfTheChecks ? DATABASE_OF_THE_CHECKS : DATABASE_OF_THE_USER;
    }
}
