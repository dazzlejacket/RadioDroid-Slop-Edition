package net.programmierecke.radiodroid2.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The whole chain of the migrations, against a real SQLite.
 *
 * <p>The check of a single migration tells that the statement of one step is
 * right. This test tells that the chain as a whole is right: it builds the
 * schema of the version 1 out of the schema that Room exported, it runs every
 * migration of the app on it, and it compares the result with the schema
 * that Room exported for the version 7.</p>
 *
 * <p>The schemas that Room exported are the authentic ones - they are the
 * schema of the database of a phone that ran the version in question. The
 * test therefore starts with a database that a phone really had.</p>
 *
 * <p>The test also holds the data of the user: the rows of the history, the
 * stations, the folders and the fields of the imported stations have to be
 * there after the chain, because a migration that throws them away is the
 * one thing that the rules of the workspace forbid most.</p>
 */
class MigrationChainTest {

    /** The newest version of the database. */
    private static final int NEWEST_VERSION = 7;

    /** The statements of every step of the chain. */
    private static final Map<Integer, String[]> STEP = new LinkedHashMap<>();

    static {
        STEP.put(1, Migrations.MIGRATION_1_2_STATEMENTS);
        STEP.put(2, Migrations.MIGRATION_2_3_STATEMENTS);
        STEP.put(3, Migrations.ADD_IMPORTED_FIELDS);
        STEP.put(4, Migrations.MIGRATION_4_5_STATEMENTS);
        STEP.put(5, Migrations.MIGRATION_5_6_STATEMENTS);
        STEP.put(6, Migrations.MIGRATION_6_7_STATEMENTS);
    }

    /**
     * Every step of the chain leaves behind the schema that Room exported
     * for that version.
     */
    @Test
    void everyStepOfTheChainLeavesTheSchemaOfRoomBehind() throws Exception {
        for (int version = 1; version < NEWEST_VERSION; version++) {
            try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
                buildTheSchemaOfTheRoom(connection, version);
                applyTheStep(connection, version);
                compareWithTheSchemaOfTheRoom(connection, version + 1);
            }
        }
    }

    /**
     * The whole chain runs on one database, from the version 1 to the
     * newest version, and the data of the user is still there.
     */
    @Test
    void theWholeChainKeepsTheDataOfTheUser() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement statement = connection.createStatement()) {

            buildTheSchemaOfTheRoom(connection, 1);

            // The history of the user, as it was in the version 1.
            statement.execute("INSERT INTO track_history (station_uuid, station_icon_url,"
                    + " track, artist, title, art_url, start_time, end_time) VALUES"
                    + " ('uuid-1', 'http://example.org/i.png', 'Chattanooga Choo Choo',"
                    + " 'Barry Manilow', 'Chattanooga Choo Choo', '', 1000, 2000),"
                    + " ('uuid-2', 'http://example.org/i.png', 'Just in Time',"
                    + " 'Dick Hyman', 'Just in Time', '', 3000, 4000)");

            for (int version = 1; version < NEWEST_VERSION; version++) {
                applyTheStep(connection, version);
            }

            compareWithTheSchemaOfTheRoom(connection, NEWEST_VERSION);

            // The rows of the history of the user are all still there.
            try (ResultSet rows = statement.executeQuery(
                    "SELECT track, artist FROM track_history ORDER BY start_time")) {
                assertTrue(rows.next(), "the first row of the history is gone");
                assertEquals("Chattanooga Choo Choo", rows.getString(1));
                assertEquals("Barry Manilow", rows.getString(2));
                assertTrue(rows.next(), "the second row of the history is gone");
                assertEquals("Just in Time", rows.getString(1));
                assertTrue(!rows.next(), "the history holds more rows than it should");
            }

            // The tables of the schedules and of the history of the
            // schedules are there and can be used.
            statement.execute("INSERT INTO scheduled_recordings (stationUuid, stationName,"
                    + " streamUrl, title, kind, startMinuteOfDay, durationMinutes, daysOfWeek,"
                    + " oneTimeAt, enabled, paddingBeforeSeconds, paddingAfterSeconds, createdAt,"
                    + " lastResult, lastStartedAt, lastRecordingName, inProgress) VALUES"
                    + " ('uuid-1', 'Radio', 'http://example.org/s', 'Show', 1, 480, 60, 127, 0,"
                    + " 1, 30, 60, 0, 0, 0, '', 0)");
            statement.execute("INSERT INTO scheduled_recording_runs (scheduleUid, stationName,"
                    + " title, kind, result, startedAt, endedAt, recordingName) VALUES"
                    + " (1, 'Radio', 'Show', 1, 1, 1000, 2000, 'file.mp3')");
            try (ResultSet rows = statement.executeQuery(
                    "SELECT COUNT(*) FROM scheduled_recording_runs")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
        }
    }

    /**
     * A station of the user and a folder of the user survive the chain, and
     * the fields of the imported stations are there afterwards.
     */
    @Test
    void theStationsAndTheFoldersOfTheUserSurviveTheChain() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement statement = connection.createStatement()) {

            buildTheSchemaOfTheRoom(connection, 1);
            applyTheStep(connection, 1);

            // A station of the version 2, with a folder that the version 3
            // adds.
            statement.execute("INSERT INTO stations (stationUuid, name, streamUrl, homePageUrl,"
                    + " iconUrl, country, countryCode, state, tags, language, codec, bitrate,"
                    + " clickCount, votes, working, hls, latitude, longitude, hasGeoInfo,"
                    + " lastPlayedAt, addedAt, favourite, sortOrder) VALUES"
                    + " ('uuid-1', 'Radio', 'http://example.org/s', '', '', '', '', '', '',"
                    + " '', '', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0)");
            statement.execute("UPDATE stations SET folderId = 'folder-1'");

            for (int version = 2; version < NEWEST_VERSION; version++) {
                applyTheStep(connection, version);
            }

            try (ResultSet rows = statement.executeQuery(
                    "SELECT name, folderId, `group`, imported FROM stations")) {
                assertTrue(rows.next(), "the station of the user is gone");
                assertEquals("Radio", rows.getString(1));
                assertEquals("folder-1", rows.getString(2));
                assertEquals("", rows.getString(3), "the group of the imported station is not empty");
                assertEquals(0, rows.getInt(4), "the station is marked as imported");
            }
        }
    }

    /**
     * The database of the version 1 can be opened, upgraded, closed and
     * opened again - the second opening is the one that the app does on
     * every start, and it is the one that finds out that the schema of the
     * file is not the schema that room expects.
     */
    @Test
    void theDatabaseCanBeOpenedAgainAfterTheChain() throws Exception {
        final File file = File.createTempFile("radiodroid-migration-", ".sqlite");
        file.deleteOnExit();
        final String url = "jdbc:sqlite:" + file.getAbsolutePath();

        try (Connection connection = DriverManager.getConnection(url);
             Statement statement = connection.createStatement()) {
            buildTheSchemaOfTheRoom(connection, 1);
            statement.execute("INSERT INTO track_history (station_uuid, station_icon_url,"
                    + " track, artist, title, art_url, start_time, end_time) VALUES"
                    + " ('uuid-1', '', 'Chattanooga Choo Choo', 'Barry Manilow',"
                    + " 'Chattanooga Choo Choo', '', 1000, 2000)");
            for (int version = 1; version < NEWEST_VERSION; version++) {
                applyTheStep(connection, version);
            }
        }

        // The file is opened again, as the app does when it starts.
        try (Connection again = DriverManager.getConnection(url);
             Statement statement = again.createStatement()) {
            compareWithTheSchemaOfTheRoom(again, NEWEST_VERSION);

            try (ResultSet rows = statement.executeQuery("PRAGMA integrity_check")) {
                assertTrue(rows.next());
                assertEquals("ok", rows.getString(1));
            }
            try (ResultSet rows = statement.executeQuery(
                    "SELECT COUNT(*) FROM track_history")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1), "the row of the history is gone after the second opening");
            }
            try (ResultSet rows = statement.executeQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='table'"
                            + " AND name='scheduled_recording_runs'")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1),
                        "the table of the history of the schedules is gone after the second opening");
            }
        }
    }

    /**
     * Builds the schema of the room of a version in a database.
     *
     * @param connection the database.
     * @param version    the version of the schema.
     */
    private static void buildTheSchemaOfTheRoom(Connection connection, int version) throws Exception {
        final JSONObject database = databaseOfTheSchema(version);
        final JSONArray entities = database.getJSONArray("entities");
        try (Statement statement = connection.createStatement()) {
            for (int index = 0; index < entities.length(); index++) {
                final JSONObject entity = entities.getJSONObject(index);
                final String table = entity.getString("tableName");
                statement.execute(entity.getString("createSql").replace("${TABLE_NAME}", table));
            }
            final JSONArray setup = database.optJSONArray("setupQueries");
            if (setup != null) {
                for (int index = 0; index < setup.length(); index++) {
                    final String query = setup.getString(index);
                    // The identity of the room is written by room itself.
                    if (query.contains("room_master_table") && query.contains("INSERT")) {
                        continue;
                    }
                    statement.execute(query);
                }
            }
        }
    }

    /**
     * Runs one step of the chain.
     *
     * @param connection the database.
     * @param version    the version the step starts at.
     */
    private static void applyTheStep(Connection connection, int version) throws SQLException {
        final String[] statements = STEP.get(version);
        assertNotNull(statements, "there is no step of the migration out of the version " + version);
        try (Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
    }

    /**
     * Compares the schema of a database with the schema that Room exported.
     *
     * @param connection the database.
     * @param version    the version the schema is compared with.
     */
    private static void compareWithTheSchemaOfTheRoom(Connection connection, int version)
            throws Exception {
        final JSONObject database = databaseOfTheSchema(version);
        final JSONArray entities = database.getJSONArray("entities");
        for (int index = 0; index < entities.length(); index++) {
            final JSONObject entity = entities.getJSONObject(index);
            final String table = entity.getString("tableName");
            assertEquals(expectedColumns(entity), columnsOfTheTable(connection, table),
                    "the table " + table + " of the version " + version + " differs from the schema"
                            + " that room exported");
        }
    }

    /**
     * The columns of a table, as the schema of the entity describes them.
     *
     * <p>The three parts of a column are the type, the "NOT NULL" and the
     * place of the key. They are held in a list and not in an array, because
     * two arrays with the same content are not the same thing to Java, and a
     * comparison of two maps of arrays would never be true.</p>
     */
    private static Map<String, List<String>> expectedColumns(JSONObject entity) throws JSONException {
        final JSONArray fields = entity.getJSONArray("fields");
        final JSONArray keyColumns = entity.getJSONObject("primaryKey").getJSONArray("columnNames");

        final Map<String, List<String>> columns = new LinkedHashMap<>();
        for (int index = 0; index < fields.length(); index++) {
            final JSONObject field = fields.getJSONObject(index);
            final String name = field.getString("columnName");
            final String type = field.getString("affinity");
            final boolean notNull = field.optBoolean("notNull", false);
            int position = 0;
            for (int key = 0; key < keyColumns.length(); key++) {
                if (keyColumns.getString(key).equals(name)) {
                    position = key + 1;
                }
            }
            columns.put(name, Arrays.asList(type, String.valueOf(notNull), String.valueOf(position)));
        }
        return columns;
    }

    /**
     * The columns of a table of a real database.
     */
    private static Map<String, List<String>> columnsOfTheTable(Connection connection, String table)
            throws SQLException {
        final Map<String, List<String>> columns = new LinkedHashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("PRAGMA table_info(`" + table + "`)")) {
            while (rows.next()) {
                final String name = rows.getString("name");
                final String type = rows.getString("type");
                final boolean notNull = rows.getInt("notnull") != 0;
                final int position = rows.getInt("pk");
                columns.put(name, Arrays.asList(
                        type, String.valueOf(notNull), String.valueOf(position)));
            }
        }
        return columns;
    }

    /**
     * The database part of the schema that Room exported for a version.
     */
    private static JSONObject databaseOfTheSchema(int version) throws JSONException {
        final File file = schemaFile(version);
        final String text;
        try {
            text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new IllegalStateException("the schema of the room could not be read: "
                    + file.getAbsolutePath(), failure);
        }
        return new JSONObject(text).getJSONObject("database");
    }

    /**
     * The file of the schema of the room of a version, where the build
     * leaves it.
     */
    private static File schemaFile(int version) {
        final String name = version + ".json";
        final String[] candidates = {
                "schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/" + name,
                "app/schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/" + name,
                "../app/schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/" + name};
        for (String candidate : candidates) {
            final File file = new File(candidate);
            if (file.isFile()) {
                return file;
            }
        }
        throw new IllegalStateException("the schema of the room of the version " + version
                + " was not found; the place of the file is the working directory "
                + new File(".").getAbsolutePath());
    }
}
