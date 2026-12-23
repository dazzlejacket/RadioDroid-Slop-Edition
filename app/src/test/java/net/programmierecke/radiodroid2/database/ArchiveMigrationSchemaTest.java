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
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The table of the remembered broadcasts of the archives, and the schema of
 * the room.
 *
 * <p>The statement of the migration has to be the statement of the schema
 * that Room exported into `app/schemas/.../7.json`, word for word, because
 * Room refuses to open the database when one column differs. The two are
 * held together here, on a real SQLite, with every build.</p>
 */
class ArchiveMigrationSchemaTest {

    /** The name of the table of the remembered broadcasts. */
    private static final String TABLE = "archive_shows";

    /** The statement of the migration is the statement of the schema. */
    @Test
    void theStatementOfTheMigrationIsTheStatementOfTheSchema() throws Exception {
        final String fromSchema = createSqlOfTheSchema();
        assertEquals(normalise(fromSchema), normalise(Migrations.CREATE_ARCHIVE_SHOWS_TABLE),
                "the statement of the migration and the statement of the schema of room differ");
    }

    /**
     * The table that the migration leaves behind is the table that the
     * entity describes.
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

    /** The table holds the place of the listener and the favourites. */
    @Test
    void theTableOfTheBroadcastsCanBeUsed() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement statement = connection.createStatement()) {
            statement.execute(Migrations.CREATE_ARCHIVE_SHOWS_TABLE);
            statement.execute("INSERT INTO " + TABLE
                    + " (savedId, source, station, showTitle, dj, description, audioUrl,"
                    + " artworkUrl, durationSeconds, broadcastDateMs, offsetSeconds, webUrl,"
                    + " streamOnly, favorite, addedAtMs, lastPositionMs, lastPlayedAtMs) VALUES"
                    + " ('wfmu:171652@299063', 'wfmu', 'WFMU', '100% Whatever', 'Mary Wing',"
                    + " NULL, 'https://www.wfmu.org/listen.m3u?archive=299063&show=171652', NULL,"
                    + " 0, 0, 0, NULL, 0, 1, 1000, 120000, 2000)");
            try (ResultSet rows = statement.executeQuery(
                    "SELECT showTitle, favorite, lastPositionMs FROM " + TABLE
                            + " WHERE savedId = 'wfmu:171652@299063'")) {
                assertTrue(rows.next(), "the row of the broadcast was not written");
                assertEquals("100% Whatever", rows.getString(1));
                assertEquals(1, rows.getInt(2));
                assertEquals(120000L, rows.getLong(3));
            }
        }
    }

    /** The statement that room wrote for the table. */
    private static String createSqlOfTheSchema() throws Exception {
        final JSONObject entity = entityOfTheSchema();
        final String createSql = entity.optString("createSql", "");
        assertTrue(createSql.length() > 0, "the schema of the room has no statement for " + TABLE);
        return createSql.replace("${TABLE_NAME}", TABLE);
    }

    /** The columns of the table, as the schema of the entity describes them. */
    private static Map<String, String[]> columnsOfTheSchema() throws Exception {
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

    /** The columns of the table that the statement of the migration builds. */
    private static Map<String, String[]> columnsOfTheCreatedTable() throws Exception {
        final Map<String, String[]> columns = new LinkedHashMap<>();
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement statement = connection.createStatement()) {
            statement.execute(Migrations.CREATE_ARCHIVE_SHOWS_TABLE);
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

    /** The entity of the table out of the exported schema. */
    private static JSONObject entityOfTheSchema() throws Exception {
        final File file = schemaFile();
        final JSONObject root = new JSONObject(
                new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        final JSONArray entities = root.getJSONObject("database").getJSONArray("entities");
        for (int i = 0; i < entities.length(); i++) {
            final JSONObject entity = entities.getJSONObject(i);
            if (TABLE.equals(entity.optString("tableName"))) {
                return entity;
            }
        }
        throw new JSONException("the schema of the version 7 has no entity for " + TABLE);
    }

    /** The schema of the version 7, wherever the build runs the tests from. */
    private static File schemaFile() {
        final String[] candidates = {
                "schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/7.json",
                "app/schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/7.json",
                "../app/schemas/net.programmierecke.radiodroid2.database.RadioDroidDatabase/7.json"};
        for (String candidate : candidates) {
            final File file = new File(candidate);
            if (file.isFile()) {
                return file;
            }
        }
        throw new IllegalStateException("the schema of the room of the version 7 was not found;"
                + " the place of the file is the working directory " + new File(".").getAbsolutePath());
    }

    /** Takes the whitespace out of a statement, so that the two compare. */
    private static String normalise(String statement) {
        return statement.replaceAll("\\s+", " ").trim();
    }
}
