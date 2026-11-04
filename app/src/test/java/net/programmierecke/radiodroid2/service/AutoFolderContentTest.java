package net.programmierecke.radiodroid2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The content of a folder of the user in the car.
 *
 * <p>The folder of the user can hold folders and stations. The car has to
 * show both, or the user can never walk deeper into the tree of the
 * folders.</p>
 */
class AutoFolderContentTest {

    private static List<AutoFolderContent.Row> folders(String... ids) {
        List<AutoFolderContent.Row> rows = new ArrayList<>();
        for (String id : ids) {
            rows.add(AutoFolderContent.folderRow(id, "folder " + id));
        }
        return rows;
    }

    private static List<AutoFolderContent.Row> stations(String... uuids) {
        List<AutoFolderContent.Row> rows = new ArrayList<>();
        for (String uuid : uuids) {
            rows.add(AutoFolderContent.stationRow(uuid, "station " + uuid));
        }
        return rows;
    }

    @Test
    void theFoldersComeBeforeTheStations() {
        List<AutoFolderContent.Row> rows = AutoFolderContent.rowsOf(
                folders("a", "b"),
                stations("uuid-1", "uuid-2"));

        assertEquals(4, rows.size());
        assertEquals(AutoFolderContent.Kind.FOLDER, rows.get(0).kind());
        assertEquals(AutoFolderContent.Kind.FOLDER, rows.get(1).kind());
        assertEquals(AutoFolderContent.Kind.STATION, rows.get(2).kind());
        assertEquals(AutoFolderContent.Kind.STATION, rows.get(3).kind());
    }

    @Test
    void aFolderThatOnlyHoldsFoldersIsNotEmpty() {
        // This was the defect: the folder "Imported Playlists" holds only
        // folders, and the car showed it as an empty page.
        List<AutoFolderContent.Row> rows = AutoFolderContent.rowsOf(
                folders("imported-playlists:1234"),
                Collections.<AutoFolderContent.Row>emptyList());

        assertEquals(1, rows.size());
        assertEquals(AutoFolderContent.Kind.FOLDER, rows.get(0).kind());
    }

    @Test
    void aFolderThatHoldsNothingIsEmpty() {
        assertTrue(AutoFolderContent.rowsOf(
                Collections.<AutoFolderContent.Row>emptyList(),
                Collections.<AutoFolderContent.Row>emptyList()).isEmpty());

        assertTrue(AutoFolderContent.rowsOf(null, null).isEmpty());
    }

    @Test
    void aFolderRowCanBeOpenedAgain() {
        AutoFolderContent.Row row = AutoFolderContent.folderRow("imported-playlists:1234", "A Playlist");

        assertEquals(AutoFolderContent.Kind.FOLDER, row.kind());
        assertEquals("A Playlist", row.name());
        assertTrue(row.mediaId().startsWith(AutoBrowseIds.FOLDER + "|"));

        // The identifier has to survive the way back, or the car cannot open
        // the folder a second time.
        assertEquals("imported-playlists:1234", AutoBrowseIds.folderId(row.mediaId()));
    }

    @Test
    void aStationRowCanBePlayed() {
        AutoFolderContent.Row row = AutoFolderContent.stationRow("abc-123", "Classic Rewind");

        assertEquals(AutoFolderContent.Kind.STATION, row.kind());
        assertEquals("Classic Rewind", row.name());
        assertTrue(AutoBrowseIds.isStation(row.mediaId()));
        assertEquals("abc-123", AutoBrowseIds.stationUuid(row.mediaId()));
    }

    @Test
    void aStationWithoutAUuidHasNoIdentifier() {
        AutoFolderContent.Row row = AutoFolderContent.stationRow(null, "No Uuid");

        assertEquals(AutoFolderContent.Kind.STATION, row.kind());
        assertEquals("", row.mediaId());
        assertNull(AutoBrowseIds.stationUuid(row.mediaId()));
    }

    @Test
    void theRowsKeepTheOrderOfTheFolders() {
        List<AutoFolderContent.Row> rows = AutoFolderContent.rowsOf(
                Arrays.asList(AutoFolderContent.folderRow("one", "One"),
                        AutoFolderContent.folderRow("two", "Two")),
                Collections.<AutoFolderContent.Row>emptyList());

        assertEquals("one", AutoBrowseIds.folderId(rows.get(0).mediaId()));
        assertEquals("two", AutoBrowseIds.folderId(rows.get(1).mediaId()));
    }
}
