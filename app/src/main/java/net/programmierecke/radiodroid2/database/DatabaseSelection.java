package net.programmierecke.radiodroid2.database;

import androidx.annotation.NonNull;

/**
 * Which database file the app is to work in.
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
 * <p>This class holds the decision and nothing else, so that it can be
 * checked in a unit test without an Android device. The file that says which
 * database is to be used is read by {@link RadioDroidDatabase}.</p>
 */
public final class DatabaseSelection {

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

    private DatabaseSelection() {
        // A class of decisions, not of things.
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
