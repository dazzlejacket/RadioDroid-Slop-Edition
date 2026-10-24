package net.programmierecke.radiodroid2.database;

import androidx.annotation.NonNull;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * The state of the database file before Room opens it.
 *
 * <p>A start that was interrupted - by the crash that is fixed here, by a
 * process that was killed, or by a device that ran out of battery - can leave
 * a database file behind that holds nothing but the leftovers of the tables
 * that were being created. Such a file has no data of the user in it, and
 * Room cannot use it, because it neither has an empty schema nor a schema
 * that Room knows.</p>
 *
 * <p>The decision what to do with such a file is made here, without Android,
 * so that it can be checked in a unit test.</p>
 */
public final class DatabaseHealth {

    /**
     * The tables that hold the data of the user.
     *
     * <p>The favourites of the user live in the preferences of the app, not
     * in the database, so a database file without these tables cannot hold
     * anything of the user.</p>
     */
    private static final List<String> USER_TABLES =
            Arrays.asList("track_history", "stations", "station_folders");

    private DatabaseHealth() {
    }

    /**
     * True when the given tables hold no data of the user at all.
     *
     * <p>Only then may the database file be removed and created again. A
     * database that holds one of the tables of the user is never touched.</p>
     *
     * @param tableNames the names of the tables of the database file.
     */
    public static boolean holdsNoUserData(@NonNull Collection<String> tableNames) {
        for (String name : tableNames) {
            if (name == null) {
                continue;
            }
            if (USER_TABLES.contains(name.toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }
}
