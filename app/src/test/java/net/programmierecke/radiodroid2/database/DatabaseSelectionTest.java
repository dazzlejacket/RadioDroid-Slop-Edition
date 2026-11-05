package net.programmierecke.radiodroid2.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;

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

    /**
     * Without the marker file the checks of the workspace do not run, and the
     * app works in the files of the user.
     */
    @Test
    void theChecksDoNotRunWithoutTheMarker(@TempDir File files) {
        assertFalse(DatabaseSelection.theChecksAreRunning(files));
    }

    /**
     * With the marker file the checks of the workspace run.
     */
    @Test
    void theChecksRunWithTheMarker(@TempDir File files) throws IOException {
        assertTrue(new File(files, DatabaseSelection.MARKER_FILE_OF_THE_CHECKS).createNewFile());
        assertTrue(DatabaseSelection.theChecksAreRunning(files));
    }

    /**
     * The lists of the stations are in the preferences of the app itself when
     * the checks of the workspace do not run.
     */
    @Test
    void theListsAreInThePreferencesOfTheAppWithoutTheChecks() {
        assertNull(DatabaseSelection.preferencesOfTheLists(false));
    }

    /**
     * The lists of the stations are in a file of their own while the checks of
     * the workspace run, so that the tests of the screen cannot empty the
     * favourites of the user.
     */
    @Test
    void theListsAreInAFileOfTheirOwnWhileTheChecksRun() {
        assertEquals("radiodroid_stations_of_the_checks",
                DatabaseSelection.preferencesOfTheLists(true));
    }

    /**
     * The file of the lists of the checks is not the file of the preferences
     * of the app.
     */
    @Test
    void theFileOfTheListsOfTheChecksIsItsOwn() {
        assertNotNull(DatabaseSelection.preferencesOfTheLists(true));
        assertNotEquals("net.programmierecke.radiodroid2_preferences",
                DatabaseSelection.preferencesOfTheLists(true));
    }

    /**
     * The marker of the checks must not be deleted when the app starts: it
     * says which files the app is to work in, and the app would go back to
     * the files of the user without it.
     */
    @Test
    void theMarkerOfTheChecksIsNotScratch() {
        assertFalse(DatabaseSelection.isScratchOfTheApp(
                DatabaseSelection.MARKER_FILE_OF_THE_CHECKS));
    }

    /**
     * The other files of the files of the app are scratch and may be deleted.
     */
    @Test
    void theOtherFilesAreScratch() {
        assertTrue(DatabaseSelection.isScratchOfTheApp("test_playlist.m3u"));
        assertTrue(DatabaseSelection.isScratchOfTheApp("profileInstalled"));
    }

    /**
     * The runner of the tests puts the marker of the checks in place itself.
     *
     * <p>The marker used to be put there by the scripts of the workspace, and
     * the orchestrator of the tests clears the data of the app after every
     * test. The marker was gone with it, and the app went back to the
     * database of the user in the middle of the run of the tests.</p>
     */
    @Test
    void theMarkerCanBePutInPlace(@TempDir File files) {
        assertFalse(DatabaseSelection.theChecksAreRunning(files));

        assertTrue(DatabaseSelection.markThatTheChecksAreRunning(files));

        assertTrue(DatabaseSelection.theChecksAreRunning(files));
    }

    /**
     * The marker that is already there is not made again, and the checks
     * still run.
     */
    @Test
    void theMarkerCanBePutInPlaceTwice(@TempDir File files) {
        assertTrue(DatabaseSelection.markThatTheChecksAreRunning(files));
        assertTrue(DatabaseSelection.markThatTheChecksAreRunning(files));
        assertTrue(DatabaseSelection.theChecksAreRunning(files));
    }

    /**
     * The marker can be taken away again, so that the app goes back to the
     * files of the user.
     */
    @Test
    void theMarkerCanBeTakenAway(@TempDir File files) {
        assertTrue(DatabaseSelection.markThatTheChecksAreRunning(files));

        assertTrue(DatabaseSelection.forgetThatTheChecksAreRunning(files));

        assertFalse(DatabaseSelection.theChecksAreRunning(files));
    }

    /**
     * The settings of the checks are in a file of their own, so that a check
     * cannot change the settings of the user.
     */
    @Test
    void theSettingsOfTheChecksAreInAFileOfTheirOwn() {
        assertEquals("radiodroid_settings_of_the_checks",
                DatabaseSelection.SETTINGS_OF_THE_CHECKS);
        assertNotEquals("net.programmierecke.radiodroid2_preferences",
                DatabaseSelection.SETTINGS_OF_THE_CHECKS);
    }
}
