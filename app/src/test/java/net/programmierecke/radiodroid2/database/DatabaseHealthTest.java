package net.programmierecke.radiodroid2.database;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * The decision what to do with a database file that a start left behind.
 */
class DatabaseHealthTest {

    @Test
    void aFileWithoutAnyTableHoldsNoDataOfTheUser() {
        assertTrue(DatabaseHealth.holdsNoUserData(Collections.emptyList()));
    }

    @Test
    void aFileWithTheTrackHistoryHoldsDataOfTheUser() {
        assertFalse(DatabaseHealth.holdsNoUserData(Arrays.asList("track_history")));
    }

    @Test
    void aFileWithTheStationsHoldsDataOfTheUser() {
        assertFalse(DatabaseHealth.holdsNoUserData(Arrays.asList("stations")));
    }

    @Test
    void aFileWithTheFoldersHoldsDataOfTheUser() {
        assertFalse(DatabaseHealth.holdsNoUserData(Arrays.asList("station_folders")));
    }

    /**
     * The leftovers of a full text index are the tables that SQLite creates
     * for a virtual table. They hold no data of the user, so such a file can
     * be removed and created again.
     */
    @Test
    void aFileWithOnlyTheLeftoversOfTheFullTextIndexHoldsNoDataOfTheUser() {
        assertTrue(DatabaseHealth.holdsNoUserData(Arrays.asList(
                "station_fts_content",
                "station_fts_segments",
                "station_fts_segdir",
                "station_fts_docsize",
                "station_fts_stat")));
    }

    @Test
    void theTableOfRoomIsNotDataOfTheUser() {
        assertTrue(DatabaseHealth.holdsNoUserData(Arrays.asList("room_master_table")));
    }

    @Test
    void aNameIsComparedWithoutItsCase() {
        assertFalse(DatabaseHealth.holdsNoUserData(Arrays.asList("Track_History")));
        assertFalse(DatabaseHealth.holdsNoUserData(Arrays.asList("STATIONS")));
    }
}
