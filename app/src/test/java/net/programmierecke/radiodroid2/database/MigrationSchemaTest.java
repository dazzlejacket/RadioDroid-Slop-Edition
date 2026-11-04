package net.programmierecke.radiodroid2.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The table of the schedules of the recording, and the schema of the room.
 *
 * <p>Room checks the table that a migration leaves behind against the
 * schema of the entity, and it refuses to open the database when one single
 * column differs - not even in the "NOT NULL" of a text. The check of room
 * runs on the phone, where the user of the app finds out that the app does
 * not open; this test runs with every build, on a real SQLite, and it
 * holds the statement of the migration and the schema that room wrote into
 * `app/schemas/.../5.json` together.</p>
 *
 * <p>The mistake that this test was written for: the statement of the
 * migration had "NOT NULL" on the text columns, and the schema of the
 * entity had not. The upgrade of the database of the phone failed with
 * "Migration didn't properly handle", and the app did not open at all.</p>
 */
class MigrationSchemaTest {

    /** The name of the table of the schedules. */
    private static final String TABLE = "scheduled_recordings";

    /**
     * The statement of the migration is the statement of the schema.
     */
    @Test
    void theStatementOfTheMigrationIsTheStatementOfTheSchema() throws JSONException {
        final String fromSchema = createSqlOfTheSchema();
        assertEquals(normalise(fromSchema), normalise(Migrations.CREATE_SCHEDULED_RECORDINGS_TABLE),
                "the statement of the migration and the statement of the schema of room differ");
    }

    /**
     * The table that the migration leaves behind is the table that the
     * entity describes.
     *
     * <p>The table is built by the statement of the migration in a real
     * SQLite, and every column is compared with the schema of the entity:
     * the name, the type, the "NOT NULL" and the place of the key.</p>
     */
    @Test
    void theTableOfTheMigrationIsTheTableOfTheEntity() throws Exception {
        final Map<String, String[]> expected = columnsOfTheSchema();
        final Map<String, String[]> found = columnsOfTheCreatedTable();

        assertEquals(expected.keySet(), found.keySet(),
                "the table of the migration does not hold the columns of the entity");
        for (String name : expected.keySet()) {
            final String[] want = expected.get(name);
            final String[] have = found.get(name);
            assertEquals(want[0], have[0], "the type of the column " + name + " differs");
            assertEquals(want[1], have[1], "the NOT NULL of the column " + name + " differs");
            assertEquals(want[2], have[2], "the key of the column " + name + " differs");
        }
    }

    /**
     * The table of the schedules can be filled and read again.
     */
    @Test
    void theTableOfTheSchedulesCanBeUsed() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement statement = connection.createStatement()) {
            statement.execute(Migrations.CREATE_SCHEDULED_RECORDINGS_TABLE);
            statement.execute("INSERT INTO " + TABLE
                    + " (stationUuid, stationName, streamUrl, title, kind, startMinuteOfDay,"
                    + " durationMinutes, daysOfWeek, oneTimeAt, enabled, paddingBeforeSeconds,"
                    + " paddingAfterSeconds, createdAt, lastResult, lastStartedAt,"
                    + " lastRecordingName, inProgress) VALUES"
                    + " ('uuid-1', 'Radio', 'http://example.org/s', '', 1, 480, 60, 127, 0, 1,"
                    + " 0, 0, 0, 0, 0, '', 0)");
            try (ResultSet rows = statement.executeQuery(
                    "SELECT stationName, startMinuteOfDay FROM " + TABLE)) {
                assertTrue(rows.next(), "the row of the schedule was not written");
                assertEquals("Radio", rows.getString(1));
                assertEquals(480, rows.getInt(2));
            }
        }
    }

    /**
     * The statement that room wrote for the table of the schedules.
     */
    private static String createSqlOfTheSchema() throws JSONException {
        final JSONObject entity = entityOfTheSchema();
        final String createSql = entity.optString("createSql", "");
        assertTrue(createSql.length() > 0, "the schema of the room has no statement for " + TABLE);
        return createSql.replace("${TABLE_NAME}", TABLE);
    }

    /**
     * The columns of the table, as the schema of the entity describes them.
     *
     * @return the name of the column and the type, the "NOT NULL" and the
     *         place of the key of every column.
     */
    private static Map<String, String[]> columnsOfTheSchema() throws JSONException {
        final JSONObject entity = entityOfTheSchema();
        final JSONArray fields = entity.getJSONArray("fields");
        final JSONObject primaryKey = entity.getJSONObject("primaryKey");
        final JSONArray keyColumns = primaryKey.getJSONArray("columnNames");

        final Map<String, String[]> columns = new LinkedHashMap<>();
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
            columns.put(name, new String[]{type, String.valueOf(notNull), String.valueOf(position)});
        }
        return columns;
    }

    /**
     * The columns of the table that the statement of the migration builds.
     */
    private static Map<String, String[]> columnsOfTheCreatedTable() throws Exception {
        final Map<String, String[]> columns = new LinkedHashMap<>();
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement statement = connection.createStatement()) {
            statement.execute(Migrations.CREATE_SCHEDULED_RECORDINGS_TABLE);
            try (ResultSet rows = statement.executeQuery("PRAGMA table_info(" + TABLE + ")")) {
                while (rows.next()) {
                    final String name = rows.getString("name");
                    final String type = rows.getString("type");
                    final boolean notNull = rows.getInt("notnull") != 0;
                    final int position = rows.getInt("pk");
                    columns.put(name, new String[]{
                            type, String.valueOf(notNull), String.valueOf(position)});
                }
            }
        }
        return columns;
    }

    /**
     * The table of the schedules in the schema that room exported.
     */
    private static JSONObject entityOfTheSchema() throws JSONException {
        final File file = schemaFile();
        final String text;
        try {
            text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new IllegalStateException("the schema of the room could not be read: "
                    + file.getAbsolutePath(), failure);
        }
        final JSONObject root = new JSONObject(text);
        final JSONObject database = root.getJSONObject("database");
        final JSONArray entities = database.getJSONArray("entities");
        final List<String> names = new ArrayList<>();
        for (int index = 0; index < entities.length(); index++) {
            final JSONObject entity = entities.getJSONObject(index);
            final String name = entity.optString("tableName", "");
            names.add(name);
            if (TABLE.equals(name)) {
                return entity;
            }
        }
        throw new IllegalStateException("the schema of the room holds no table " + TABLE
                + ", but " + names);
    }

    /**
     * The file of the schema of the room, where the build leaves it.
     */
    private static File schemaFile() {
        final String[] candidates = {
                "schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/5.json",
                "app/schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/5.json",
                "../app/schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/5.json"};
        for (String candidate : candidates) {
            final File file = new File(candidate);
            if (file.isFile()) {
                return file;
            }
        }
        throw new IllegalStateException("the schema of the room of the version 5 was not found;"
                + " the place of the file is the working directory " + new File(".").getAbsolutePath());
    }

    /**
     * A statement without the spaces that do not matter.
     */
    private static String normalise(String sql) {
        return sql.replaceAll("\\s+", " ").trim();
    }
}
