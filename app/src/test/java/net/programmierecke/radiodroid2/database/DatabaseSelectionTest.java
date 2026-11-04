package net.programmierecke.radiodroid2.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/**
 * Which database file the app is to work in.
 *
 * <p>The check that the workspace made on the phone on the 3rd of November
 * 2026 wrote about a thousand rows of a synthetic history into the database
 * of the user, and the app then threw the oldest rows of the real history
 * away. A check that cannot write into the database of the user cannot
 * destroy it, and the way to that is the second file.</p>
 */
class DatabaseSelectionTest {

    /**
     * Without the marker of the checks the app works in the database of the
     * user, and the name of the file is the one that every install of the
     * app has.
     */
    @Test
    void theAppWorksInTheDatabaseOfTheUserByDefault() {
        assertEquals("radio_droid_database",
                DatabaseSelection.databaseName(false));
    }

    /**
     * With the marker of the checks the app works in the second file.
     */
    @Test
    void theChecksWorkInTheDatabaseOfTheChecks() {
        assertEquals("radio_droid_database_check",
                DatabaseSelection.databaseName(true));
    }

    /**
     * The two files have different names, so that the checks can never
     * write into the file of the user.
     */
    @Test
    void theTwoFilesAreNotTheSameFile() {
        assertNotEquals(DatabaseSelection.databaseName(false),
                DatabaseSelection.databaseName(true));
    }

    /**
     * The name of the file of the user does not change. The name is in the
     * installs of the users, and a change of it would leave the data of the
     * users behind in a file that nothing opens any more.
     */
    @Test
    void theNameOfTheDatabaseOfTheUserDoesNotChange() {
        assertEquals("radio_droid_database", DatabaseSelection.DATABASE_OF_THE_USER);
    }
}
