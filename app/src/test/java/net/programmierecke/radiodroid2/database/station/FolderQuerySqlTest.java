package net.programmierecke.radiodroid2.database.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.database.Migrations;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * The statements of the folders against a real SQLite.
 *
 * <p>The screen of the folders reads its data with statements that compare
 * a column with a value that can be nothing. The rules of SQLite for a
 * comparison with nothing are not the rules of a normal comparison: a
 * comparison with {@code =} never finds a row, and only {@code IS} does.
 * The stubs of the android.jar cannot show that, so the statements are run
 * against a real SQLite here.</p>
 *
 * <p>The statements of the schema are the ones of the app
 * ({@link Migrations}), so that the test fails when the app and the test
 * disagree.</p>
 */
class FolderQuerySqlTest {

    private Connection connection;
    private Statement statement;

    @BeforeEach
    void openADatabase() throws Exception {
        Class.forName("org.sqlite.JDBC");
        connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        statement = connection.createStatement();

        // The schema of the app: the stations of the version 2, the folders
        // of the version 3 and the fields of the imported stations.
        statement.execute(Migrations.CREATE_STATIONS_TABLE);
        statement.execute(Migrations.CREATE_FOLDERS_TABLE);
        for (String alter : Migrations.ADD_IMPORTED_FIELDS) {
            statement.execute(alter);
        }

        // The folder of the imported playlists, the folder of the playlist
        // and the folder of a category of the playlist.
        statement.execute("INSERT INTO station_folders (id, name, parentId, sortOrder, createdAt)"
                + " VALUES ('imported-playlists', 'Imported Playlists', NULL, 0, 0)");
        statement.execute("INSERT INTO station_folders (id, name, parentId, sortOrder, createdAt)"
                + " VALUES ('imported-playlists:list', 'audio.m3u', 'imported-playlists', 0, 0)");
        statement.execute("INSERT INTO station_folders (id, name, parentId, sortOrder, createdAt)"
                + " VALUES ('imported-playlists:list:category:one', 'Top Vote',"
                + " 'imported-playlists:list', 0, 0)");

        // A favourite of the user that is in no folder, an imported station
        // of the playlist and an imported station of a category.
        insertStation("favourite-1", "A Favourite", null, 1, 1, 0);
        insertStation("imported-1", "An Imported Station", "imported-playlists:list", 0, 1, 0);
        insertStation("imported-2", "A Station Of A Category",
                "imported-playlists:list:category:one", 0, 1, 0);
    }

    @AfterEach
    void closeTheDatabase() throws Exception {
        if (connection != null) {
            connection.close();
        }
    }

    private void insertStation(String uuid, String name, String folderId, int favourite,
                               int imported, int sortOrder) throws Exception {
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO stations (stationUuid, name, streamUrl, homePageUrl, iconUrl, country,"
                        + " countryCode, state, tags, language, codec, bitrate, clickCount, votes,"
                        + " working, hls, latitude, longitude, hasGeoInfo, lastPlayedAt, addedAt,"
                        + " favourite, folderId, sortOrder, `group`, xmPlaylistChannelId,"
                        + " xmPlaylistChannelNumber, xtreamStreamId, imported)"
                        + " VALUES (?, ?, 'http://example.com/" + uuid + "', '', '', '', '', '', '', '',"
                        + " '', 0, 0, 0, 1, 0, 0.0, 0.0, 0, 0, 0, ?, ?, ?, '', '', '', '', ?)")) {
            insert.setString(1, uuid);
            insert.setString(2, name);
            insert.setInt(3, favourite);
            if (folderId == null) {
                insert.setNull(4, java.sql.Types.VARCHAR);
            } else {
                insert.setString(4, folderId);
            }
            insert.setInt(5, sortOrder);
            insert.setInt(6, imported);
            insert.executeUpdate();
        }
    }

    /** The folders of the top level are found by the statement of the dao. */
    @Test
    void theFoldersOfTheTopLevelAreFound() throws Exception {
        List<String> names = new ArrayList<>();

        // StationFolderDao.getChildren
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT * FROM station_folders WHERE parentId IS ? ORDER BY sortOrder ASC, name ASC")) {
            query.setNull(1, java.sql.Types.VARCHAR);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    names.add(rows.getString("name"));
                }
            }
        }

        assertEquals(1, names.size());
        assertEquals("Imported Playlists", names.get(0));
    }

    /** The folder of the playlist holds the imported station. */
    @Test
    void theStationsOfAFolderAreFound() throws Exception {
        List<String> names = new ArrayList<>();

        // StationDao.getStationsInFolder
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT * FROM stations WHERE folderId = ? AND (favourite = 1 OR imported = 1)"
                        + " ORDER BY sortOrder ASC, name ASC")) {
            query.setString(1, "imported-playlists:list");
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    names.add(rows.getString("name"));
                }
            }
        }

        assertEquals(1, names.size());
        assertEquals("An Imported Station", names.get(0));
    }

    /** The folder of a category holds its own stations only. */
    @Test
    void theStationsOfACategoryAreFound() throws Exception {
        List<String> names = new ArrayList<>();

        try (PreparedStatement query = connection.prepareStatement(
                "SELECT * FROM stations WHERE folderId = ? AND (favourite = 1 OR imported = 1)"
                        + " ORDER BY sortOrder ASC, name ASC")) {
            query.setString(1, "imported-playlists:list:category:one");
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    names.add(rows.getString("name"));
                }
            }
        }

        assertEquals(1, names.size());
        assertEquals("A Station Of A Category", names.get(0));
    }

    /**
     * The favourites that are in no folder are found by the statement with
     * {@code IS NULL}.
     *
     * <p>A comparison with {@code =} never finds a row when the value is
     * nothing, so the statement of the dao for the top level of the tree
     * has to ask for the rows whose folder is nothing.</p>
     */
    @Test
    void theFavouritesWithoutAFolderAreFound() throws Exception {
        List<String> names = new ArrayList<>();

        // StationDao.getFavouritesWithoutFolder
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT * FROM stations WHERE favourite = 1 AND folderId IS NULL"
                        + " ORDER BY sortOrder ASC, name ASC");
             ResultSet rows = query.executeQuery()) {
            while (rows.next()) {
                names.add(rows.getString("name"));
            }
        }

        assertEquals(1, names.size());
        assertEquals("A Favourite", names.get(0));
    }

    @Test
    void deletingAPlaylistFolderReparentsImportedStationsWithoutChangingTheirFlags() throws Exception {
        String sql = StationDao.REPARENT_FOLDER_STATIONS
                .replace(":parentId", "?").replace(":folderId", "?");
        try (PreparedStatement move = connection.prepareStatement(sql)) {
            move.setString(1, "imported-playlists");
            move.setString(2, "imported-playlists:list");
            assertEquals(1, move.executeUpdate());
        }
        try (ResultSet rows = statement.executeQuery(
                "SELECT imported, favourite, folderId FROM stations WHERE stationUuid = 'imported-1'")) {
            assertTrue(rows.next());
            assertEquals(1, rows.getInt("imported"));
            assertEquals(0, rows.getInt("favourite"));
            assertEquals("imported-playlists", rows.getString("folderId"));
        }
    }

    /** The reorder statement stays inside the folder whose rows are ordered. */
    @Test
    void reorderingAFolderDoesNotTouchStationsOutsideIt() throws Exception {
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE stations SET sortOrder = ? WHERE stationUuid = ? AND folderId IS ?")) {
            update.setInt(1, 7);
            update.setString(2, "imported-1");
            update.setString(3, "imported-playlists:list");
            assertEquals(1, update.executeUpdate());

            update.setInt(1, 8);
            update.setString(2, "imported-1");
            update.setNull(3, java.sql.Types.VARCHAR);
            assertEquals(0, update.executeUpdate());

            update.setInt(1, 9);
            update.setString(2, "favourite-1");
            update.setNull(3, java.sql.Types.VARCHAR);
            assertEquals(1, update.executeUpdate());
        }

        try (ResultSet rows = statement.executeQuery(
                "SELECT stationUuid, sortOrder FROM stations ORDER BY stationUuid")) {
            assertTrue(rows.next());
            assertEquals("favourite-1", rows.getString("stationUuid"));
            assertEquals(9, rows.getInt("sortOrder"));
            assertTrue(rows.next());
            assertEquals("imported-1", rows.getString("stationUuid"));
            assertEquals(7, rows.getInt("sortOrder"));
        }
    }

    /** The comparison of a column with nothing finds no row at all. */
    @Test
    void aComparisonWithNothingFindsNoRow() throws Exception {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT * FROM stations WHERE favourite = 1 AND folderId = ?"
                        + " ORDER BY sortOrder ASC, name ASC")) {
            query.setNull(1, java.sql.Types.VARCHAR);
            try (ResultSet rows = query.executeQuery()) {
                assertTrue(!rows.next(), "a comparison with = must not find a row when the value is null");
            }
        }
    }

    /** The order of the folders of a parent is asked from the database. */
    @Test
    void theOrderOfTheFoldersIsTheHighestOne() throws Exception {
        int highest = -1;

        // StationFolderDao.highestSortOrder
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT COALESCE(MAX(sortOrder), -1) FROM station_folders WHERE parentId IS ?")) {
            query.setNull(1, java.sql.Types.VARCHAR);
            try (ResultSet rows = query.executeQuery()) {
                rows.next();
                highest = rows.getInt(1);
            }
        }

        assertEquals(0, highest);
    }
}
