package net.programmierecke.radiodroid2.database.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import net.programmierecke.radiodroid2.database.Migrations;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The statements of the full text index against a real SQLite.
 *
 * <p>The full text index is a virtual table, and the rules of SQLite for
 * virtual tables are not the rules of a normal table: a virtual table cannot
 * be indexed, and a statement that is valid for one table can be rejected for
 * the next one. The stubs of the android.jar cannot show that, so the
 * statements are run against a real SQLite here.</p>
 *
 * <p>The statements are not written out in the test - they are the ones that
 * the app uses, so that the test fails when the app and the test disagree.
 * The search is the search of the app, built by
 * {@link StationQueryBuilder}.</p>
 */
class StationFtsSqlTest {

    private Connection connection;
    private Statement statement;

    @BeforeEach
    void openADatabase() throws Exception {
        Class.forName("org.sqlite.JDBC");
        connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        statement = connection.createStatement();
    }

    @AfterEach
    void closeTheDatabase() throws Exception {
        if (connection != null) {
            connection.close();
        }
    }

    /**
     * The statement that creates the index must not create an index over the
     * virtual table. SQLite refuses that with "virtual tables may not be
     * indexed", and the app did not start.
     */
    @Test
    void theIndexIsCreatedWithoutAnIndexOverTheVirtualTable() throws Exception {
        statement.execute(StationFts.CREATE);

        assertFalse(StationFts.CREATE.toUpperCase().contains("CREATE INDEX"),
                "the full text index is a virtual table and must not get an index of its own");

        // The table is there and it is a virtual table.
        assertTrue(isVirtualTable("station_fts"));
    }

    /**
     * The reason for the rule above, kept so that nobody adds the index back
     * without reading this test.
     */
    @Test
    void sqliteRefusesAnIndexOverTheVirtualTable() {
        try {
            statement.execute(StationFts.CREATE);
            statement.execute("CREATE INDEX `index_station_fts_rowid` ON `station_fts` (`rowid`)");
            fail("SQLite has to refuse an index over a virtual table");
        } catch (SQLException e) {
            assertTrue(String.valueOf(e.getMessage()).contains("virtual tables may not be indexed"),
                    "the error of SQLite has to name the reason, but it was: " + e.getMessage());
        }
    }

    /** A station is found by the name, the tags, the country and the language. */
    @Test
    void aStationIsFoundByEverySearchedColumn() throws Exception {
        createTables();
        insertStation(1, "BBC Radio 4", "classical,drama", "United Kingdom", "english");
        statement.execute(StationFts.INSERT_ALL);

        assertEquals(Arrays.asList("BBC Radio 4"), search("Radio 4"));
        assertEquals(Arrays.asList("BBC Radio 4"), search("drama"));
        assertEquals(Arrays.asList("BBC Radio 4"), search("Kingdom"));
        assertEquals(Arrays.asList("BBC Radio 4"), search("english"));
    }

    /**
     * A search with more than one word has to find the station as well.
     *
     * <p>FTS4 has no AND operator - two terms that stand next to each other
     * are matched together, while the word "AND" would be searched for like
     * any other word.</p>
     */
    @Test
    void aSearchWithMoreThanOneWordFindsTheStation() throws Exception {
        createTables();
        insertStation(1, "BBC Radio 4", "classical,drama", "United Kingdom", "english");
        statement.execute(StationFts.INSERT_ALL);

        assertEquals(Arrays.asList("BBC Radio 4"), search("BBC Radio"));
        assertEquals(Arrays.asList("BBC Radio 4"), search("Radio english"));
        assertEquals(Arrays.asList(), search("BBC Nothing"));
    }

    /**
     * A search with a trailing star has to find the station by the beginning
     * of the word.
     */
    @Test
    void aSearchWithATrailingStarFindsTheBeginningOfTheWord() throws Exception {
        createTables();
        insertStation(1, "BBC Radio 4", "classical,drama", "United Kingdom", "english");
        statement.execute(StationFts.INSERT_ALL);

        assertEquals(Arrays.asList("BBC Radio 4"), search("Rad*"));
        assertEquals(Arrays.asList(), search("Nothing*"));
    }

    /** A station that is not in the index is not found. */
    @Test
    void aStationThatIsNotInTheIndexIsNotFound() throws Exception {
        createTables();
        insertStation(1, "BBC Radio 4", "classical", "United Kingdom", "english");

        assertEquals(Arrays.asList(), search("Radio 4"));
    }

    /**
     * The index has to follow a station that changed: the new name is found
     * and the old one is not.
     */
    @Test
    void anUpdatedStationIsFoundByItsNewNameOnly() throws Exception {
        createTables();
        insertStation(1, "BBC Radio 4", "classical", "United Kingdom", "english");
        statement.execute(StationFts.INSERT_ALL);

        statement.execute("UPDATE `stations` SET `name` = 'BBC Radio 3' WHERE `id` = 1");
        statement.execute(StationFts.DELETE_ONE.replace("?", "1"));
        statement.execute(StationFts.INSERT_ONE.replace("?", "1"));

        assertEquals(Arrays.asList("BBC Radio 3"), search("Radio 3"));
        assertEquals(Arrays.asList(), search("Radio 4"));
    }

    /** A station that was deleted is not found any more. */
    @Test
    void aDeletedStationIsNotFoundAnyMore() throws Exception {
        createTables();
        insertStation(1, "BBC Radio 4", "classical", "United Kingdom", "english");
        statement.execute(StationFts.INSERT_ALL);

        statement.execute("DELETE FROM `stations` WHERE `id` = 1");
        statement.execute(StationFts.DELETE_ONE.replace("?", "1"));

        assertEquals(Arrays.asList(), search("Radio 4"));
        assertEquals(0, countRows("station_fts"));
    }

    /** The index can be built again from the station table at any time. */
    @Test
    void theIndexCanBeBuiltAgainFromTheStationTable() throws Exception {
        createTables();
        insertStation(1, "BBC Radio 4", "classical", "United Kingdom", "english");
        insertStation(2, "Deutschlandfunk", "pop", "Germany", "german");
        statement.execute(StationFts.INSERT_ALL);

        statement.execute("UPDATE `stations` SET `name` = 'Radio WDR' WHERE `id` = 2");
        statement.execute(StationFts.DELETE_ALL);
        statement.execute(StationFts.INSERT_ALL);

        assertEquals(Arrays.asList("Radio WDR"), search("WDR"));
        assertEquals(Arrays.asList(), search("Deutschlandfunk"));
        assertEquals(2, countRows("station_fts"));
    }

    /** The rows of the index carry the id of the station, the search joins on it. */
    @Test
    void theRowsOfTheIndexCarryTheIdOfTheStation() throws Exception {
        createTables();
        insertStation(42, "BBC Radio 4", "classical", "United Kingdom", "english");
        statement.execute(StationFts.INSERT_ALL);

        assertEquals(1, countRows("station_fts"));

        ResultSet result = statement.executeQuery(
                "SELECT `rowid` FROM `station_fts` WHERE `rowid` = 42");
        assertTrue(result.next());
        assertEquals(42, result.getInt(1));
    }

    /**
     * An imported station has to be found by the global search as well.
     *
     * <p>The imported stations live in the local database, next to every other
     * station, so the search finds them like every other station. A user who
     * imports a playlist expects to find its stations by their name.</p>
     */
    @Test
    void anImportedStationIsFoundByTheGlobalSearch() throws Exception {
        createTablesWithImportedColumns();
        insertStation(1, "Pearl Jam Radio", "rock", "United States", "english");
        statement.execute("UPDATE `stations` SET `imported` = 1 WHERE `id` = 1");
        statement.execute(StationFts.INSERT_ALL);

        assertEquals(Arrays.asList("Pearl Jam Radio"), search("Pearl Jam"));
    }

    /**
     * The filter of the imported stations has to return the imported stations
     * of every source and nothing else.
     */
    @Test
    void theImportedFilterReturnsOnlyTheImportedStations() throws Exception {
        createTablesWithImportedColumns();
        insertStation(1, "Pearl Jam Radio", "rock", "United States", "english");
        insertStation(2, "BBC Radio 4", "classical", "United Kingdom", "english");
        insertStation(3, "Bruce Springsteen Radio", "rock", "United States", "english");
        statement.execute("UPDATE `stations` SET `imported` = 1 WHERE `id` IN (1, 3)");

        StationFilter filter = new StationFilter();
        filter.setImportedOnly(true);

        List<String> names = queryWithFilter(filter);

        assertEquals(2, names.size());
        assertTrue(names.contains("Pearl Jam Radio"));
        assertTrue(names.contains("Bruce Springsteen Radio"));
        assertFalse(names.contains("BBC Radio 4"));
    }

    /** The tables that the app creates: the stations and the full text index. */
    private void createTables() throws SQLException {
        statement.execute(Migrations.CREATE_STATIONS_TABLE);
        statement.execute(StationFts.CREATE);
    }

    /**
     * The tables of a database that already knows the imported stations. The
     * fields are added by the same statements that the migration uses, so that
     * the test and the app cannot drift apart.
     */
    private void createTablesWithImportedColumns() throws SQLException {
        createTables();
        for (String sql : Migrations.ADD_IMPORTED_FIELDS) {
            statement.execute(sql);
        }
    }

    private void insertStation(int id, String name, String tags, String country, String language)
            throws SQLException {
        PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO `stations` (`id`, `stationUuid`, `name`, `streamUrl`, `homePageUrl`, "
                        + "`iconUrl`, `country`, `countryCode`, `state`, `tags`, `language`, `codec`, "
                        + "`bitrate`, `clickCount`, `votes`, `working`, `hls`, `latitude`, `longitude`, "
                        + "`hasGeoInfo`, `lastPlayedAt`, `addedAt`, `favourite`, `sortOrder`) "
                        + "VALUES (?, ?, ?, '', '', '', ?, '', '', ?, ?, '', 0, 0, 0, 1, 0, 0.0, 0.0, 0, 0, 0, 0, 0)");
        insert.setInt(1, id);
        insert.setString(2, "uuid-" + id);
        insert.setString(3, name);
        insert.setString(4, country);
        insert.setString(5, tags);
        insert.setString(6, language);
        insert.executeUpdate();
    }

    /**
     * The search of the app, with the statements of the app.
     *
     * @return the names of the stations that were found.
     */
    private List<String> search(String term) throws SQLException {
        String match = StationQueryBuilder.buildMatchExpression(term);
        String sql = StationQueryBuilder.buildSearchQuery(StationSort.NAME, 25);

        List<String> names = new ArrayList<>();
        PreparedStatement query = connection.prepareStatement(sql);
        query.setString(1, match);
        ResultSet result = query.executeQuery();
        while (result.next()) {
            names.add(result.getString("name"));
        }
        query.close();
        return names;
    }

    /**
     * The station query of the app, with the statements of the app.
     *
     * @return the names of the stations that were found.
     */
    private List<String> queryWithFilter(StationFilter filter) throws SQLException {
        String sql = StationQueryBuilder.buildQuery(filter, StationSort.NAME, 0);
        List<Object> args = StationQueryBuilder.buildArguments(filter);

        List<String> names = new ArrayList<>();
        PreparedStatement query = connection.prepareStatement(sql);
        for (int i = 0; i < args.size(); i++) {
            query.setObject(i + 1, args.get(i));
        }
        ResultSet result = query.executeQuery();
        while (result.next()) {
            names.add(result.getString("name"));
        }
        query.close();
        return names;
    }

    private int countRows(String table) throws SQLException {
        ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM `" + table + "`");
        result.next();
        return result.getInt(1);
    }

    private boolean isVirtualTable(String name) throws SQLException {
        ResultSet result = statement.executeQuery(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = '"
                        + name + "' AND sql LIKE 'CREATE VIRTUAL TABLE%'");
        result.next();
        return result.getInt(1) == 1;
    }
}
