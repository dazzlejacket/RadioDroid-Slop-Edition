package net.programmierecke.radiodroid2.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.util.Collections;

/**
 * The migration of the database.
 *
 * <p>This is a device test, because a migration needs a real SQLite. It is
 * compiled with every build; it runs when a device or an emulator is
 * available.</p>
 */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {

    private static final String TEST_DATABASE = "migration_test.db";

    /**
     * The table of the version 1 of the database. It is the only table of
     * that version, and it did not change in the version 2.
     */
    private static final String CREATE_TRACK_HISTORY_V1 =
            "CREATE TABLE IF NOT EXISTS `track_history` ("
                    + "`uid` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`station_uuid` TEXT NOT NULL, "
                    + "`station_icon_url` TEXT NOT NULL, "
                    + "`track` TEXT NOT NULL, "
                    + "`artist` TEXT NOT NULL, "
                    + "`title` TEXT NOT NULL, "
                    + "`art_url` TEXT, "
                    + "`start_time` INTEGER NOT NULL, "
                    + "`end_time` INTEGER NOT NULL)";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            RadioDroidDatabase.class,
            Collections.emptyList());

    /**
     * The upgrade from version 1 to version 2 keeps the track history and
     * adds the station table.
     */
    @Test
    public void migrateFrom1To2KeepsTheHistory() throws IOException {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(TEST_DATABASE);

        // The exported schema of the version 1 is not in the repository, so
        // the old database is built by hand. The table is the one of the
        // version 1, and the version 2 does not touch it.
        SQLiteDatabase legacy = SQLiteDatabase.openOrCreateDatabase(
                context.getDatabasePath(TEST_DATABASE), null);
        legacy.execSQL(CREATE_TRACK_HISTORY_V1);
        legacy.execSQL("INSERT INTO track_history "
                + "(station_uuid, station_icon_url, track, artist, title, art_url, start_time, end_time) "
                + "VALUES ('uuid-1', '', 'Radio', 'Pink Floyd', 'Money', '', 0, 413000)");
        legacy.setVersion(1);
        legacy.close();

        SupportSQLiteDatabase database = helper.runMigrationsAndValidate(TEST_DATABASE, 2, false,
                Migrations.MIGRATION_1_2);

        // FTS is deliberately maintained outside Room's exported schema. Validate
        // managed tables through Room, then explicitly reject unknown extra tables.
        assertOnlyKnownTables(database);
        // The history of the version 1 is still there.
        assertEquals(1, countRows(database, "track_history"));
        // The new table exists and is empty.
        assertEquals(0, countRows(database, "stations"));
        // The full text index exists.
        assertNotNull(database.query("SELECT rowid FROM station_fts LIMIT 1"));

        database.close();
    }

    /**
     * The upgrade from version 1 to version 3 keeps the track history and the
     * full text index works after the upgrade.
     *
     * <p>The full text index is a virtual table. It may not get an index of
     * its own - SQLite refuses that with "virtual tables may not be indexed"
     * and the upgrade of the database fails.</p>
     */
    @Test
    public void migrateFrom1To3KeepsTheHistoryAndTheSearchWorks() throws IOException {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(TEST_DATABASE);

        SQLiteDatabase legacy = SQLiteDatabase.openOrCreateDatabase(
                context.getDatabasePath(TEST_DATABASE), null);
        legacy.execSQL(CREATE_TRACK_HISTORY_V1);
        legacy.execSQL("INSERT INTO track_history "
                + "(station_uuid, station_icon_url, track, artist, title, art_url, start_time, end_time) "
                + "VALUES ('uuid-1', '', 'Radio', 'Pink Floyd', 'Money', '', 0, 413000)");
        legacy.setVersion(1);
        legacy.close();

        SupportSQLiteDatabase database = helper.runMigrationsAndValidate(TEST_DATABASE, 3, false,
                Migrations.MIGRATION_1_2, Migrations.MIGRATION_2_3);

        // FTS is deliberately maintained outside Room's exported schema. Validate
        // managed tables through Room, then explicitly reject unknown extra tables.
        assertOnlyKnownTables(database);
        // The history of the version 1 is still there.
        assertEquals(1, countRows(database, "track_history"));
        // The full text index exists and is a virtual table.
        assertNotNull(database.query("SELECT rowid FROM station_fts LIMIT 1"));

        // A station that is added after the upgrade is found by the search.
        database.execSQL("INSERT INTO stations "
                + "(stationUuid, name, streamUrl, homePageUrl, iconUrl, country, countryCode, state, "
                + "tags, language, codec, bitrate, clickCount, votes, working, hls, latitude, longitude, "
                + "hasGeoInfo, lastPlayedAt, addedAt, favourite, sortOrder) "
                + "VALUES ('uuid-2', 'BBC Radio 4', 'http://example.org/s', '', '', 'United Kingdom', 'gb', '', "
                + "'classical', 'english', 'MP3', 128, 10, 1, 1, 0, 0.0, 0.0, 0, 0, 0, 0, 0)");
        database.execSQL("INSERT INTO station_fts(rowid, name, tags, country, language) "
                + "SELECT id, name, tags, country, language FROM stations");

        assertEquals(1, countMatches(database, "\"Radio\" \"4\""));
        assertEquals(0, countMatches(database, "\"Nothing\""));

        database.close();
    }

    /**
     * The upgrade from version 2 to version 3 adds the folders and keeps the
     * stations.
     */
    @Test
    public void migrateFrom2To3KeepsTheStations() throws IOException {
        SupportSQLiteDatabase database = helper.createDatabase(TEST_DATABASE, 2);
        database.execSQL("INSERT INTO stations "
                + "(stationUuid, name, streamUrl, homePageUrl, iconUrl, country, countryCode, state, "
                + "tags, language, codec, bitrate, clickCount, votes, working, hls, latitude, longitude, "
                + "hasGeoInfo, lastPlayedAt, addedAt, favourite, sortOrder) "
                + "VALUES ('uuid-1', 'Radio', 'http://example.org/s', '', '', 'Germany', 'de', '', "
                + "'pop', 'german', 'MP3', 128, 10, 1, 1, 0, 0.0, 0.0, 0, 0, 0, 1, 0)");
        database.close();

        database = helper.runMigrationsAndValidate(TEST_DATABASE, 3, true,
                Migrations.MIGRATION_2_3);

        assertEquals(1, countRows(database, "stations"));
        assertEquals(0, countRows(database, "station_folders"));

        database.close();
    }

    /**
     * The upgrade from version 3 to version 4 adds the fields of the imported
     * stations and keeps the stations that are already there.
     *
     * <p>The new fields are empty for the stations of the version 3, and the
     * favorite flag, the folder and the history of a station stay as they
     * are.</p>
     */
    @Test
    public void migrateFrom3To4KeepsTheStations() throws IOException {
        SupportSQLiteDatabase database = helper.createDatabase(TEST_DATABASE, 3);
        database.execSQL("INSERT INTO stations "
                + "(stationUuid, name, streamUrl, homePageUrl, iconUrl, country, countryCode, state, "
                + "tags, language, codec, bitrate, clickCount, votes, working, hls, latitude, longitude, "
                + "hasGeoInfo, lastPlayedAt, addedAt, favourite, sortOrder) "
                + "VALUES ('uuid-1', 'Radio', 'http://example.org/s', '', '', 'Germany', 'de', '', "
                + "'pop', 'german', 'MP3', 128, 10, 1, 1, 0, 0.0, 0.0, 0, 0, 0, 1, 0)");
        database.close();

        database = helper.runMigrationsAndValidate(TEST_DATABASE, 4, true,
                Migrations.MIGRATION_3_4);

        assertEquals(1, countRows(database, "stations"));

        // The new fields are empty for the stations that were already there.
        android.database.Cursor cursor = database.query(
                "SELECT `group`, xmPlaylistChannelId, xmPlaylistChannelNumber, xtreamStreamId, imported "
                        + "FROM stations WHERE stationUuid = 'uuid-1'");
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals("", cursor.getString(0));
            assertEquals("", cursor.getString(1));
            assertEquals("", cursor.getString(2));
            assertEquals("", cursor.getString(3));
            assertEquals(0, cursor.getInt(4));
        } finally {
            cursor.close();
        }

        database.close();
    }

    /**
     * The upgrade from version 4 to version 5 adds the schedules of the
     * recording and keeps the stations and the history.
     *
     * <p>The table of the schedules is new and empty, and the statement of
     * the migration has to be the statement of the entity - room refuses to
     * open the database when a single column differs. The check of room
     * itself is the point of this test.</p>
     */
    @Test
    public void migrateFrom4To5AddsTheSchedules() throws IOException {
        SupportSQLiteDatabase database = helper.createDatabase(TEST_DATABASE, 4);
        database.execSQL("INSERT INTO stations "
                + "(stationUuid, name, streamUrl, homePageUrl, iconUrl, country, countryCode, state, "
                + "tags, language, codec, bitrate, clickCount, votes, working, hls, latitude, longitude, "
                + "hasGeoInfo, lastPlayedAt, addedAt, favourite, sortOrder) "
                + "VALUES ('uuid-1', 'Radio', 'http://example.org/s', '', '', 'Germany', 'de', '', "
                + "'pop', 'german', 'MP3', 128, 10, 1, 1, 0, 0.0, 0.0, 0, 0, 0, 1, 0)");
        database.close();

        database = helper.runMigrationsAndValidate(TEST_DATABASE, 5, true,
                Migrations.MIGRATION_4_5);

        // The stations of the user are still there.
        assertEquals(1, countRows(database, "stations"));
        // The new table exists and is empty.
        assertEquals(0, countRows(database, "scheduled_recordings"));

        // A schedule can be written into the new table and read again.
        database.execSQL("INSERT INTO scheduled_recordings "
                + "(stationUuid, stationName, streamUrl, title, kind, startMinuteOfDay, durationMinutes, "
                + "daysOfWeek, oneTimeAt, enabled, paddingBeforeSeconds, paddingAfterSeconds, createdAt, "
                + "lastResult, lastStartedAt, lastRecordingName, inProgress) VALUES "
                + "('uuid-1', 'Radio', 'http://example.org/s', '', 1, 480, 60, 127, 0, 1, 0, 0, 0, 0, 0, '', 0)");
        assertEquals(1, countRows(database, "scheduled_recordings"));

        database.close();
    }

    /**
     * The upgrade from version 5 to version 6 adds the history of the
     * schedules and keeps the schedules that are already there.
     */
    @Test
    public void migrateFrom5To6AddsTheHistoryOfTheSchedules() throws IOException {
        SupportSQLiteDatabase database = helper.createDatabase(TEST_DATABASE, 5);
        database.execSQL("INSERT INTO scheduled_recordings "
                + "(stationUuid, stationName, streamUrl, title, kind, startMinuteOfDay, durationMinutes, "
                + "daysOfWeek, oneTimeAt, enabled, paddingBeforeSeconds, paddingAfterSeconds, createdAt, "
                + "lastResult, lastStartedAt, lastRecordingName, inProgress) VALUES "
                + "('uuid-1', 'Radio', 'http://example.org/s', 'Show', 1, 480, 60, 127, 0, 1, 0, 0, 0, 0, 0, '', 0)");
        database.close();

        database = helper.runMigrationsAndValidate(TEST_DATABASE, 6, true,
                Migrations.MIGRATION_5_6);

        // The schedules of the user are still there.
        assertEquals(1, countRows(database, "scheduled_recordings"));
        // The new table exists and is empty.
        assertEquals(0, countRows(database, "scheduled_recording_runs"));

        // A firing of a schedule can be written into the new table and read
        // again.
        database.execSQL("INSERT INTO scheduled_recording_runs "
                + "(scheduleUid, stationName, title, kind, result, startedAt, endedAt, recordingName) "
                + "VALUES (1, 'Radio', 'Show', 1, 1, 1000, 2000, 'file.mp3')");
        assertEquals(1, countRows(database, "scheduled_recording_runs"));

        database.close();
    }

    /**
     * The whole chain of the migrations, from the version 1 to the newest
     * version, keeps the data of the user.
     *
     * <p>The chain is the way that a phone that has the version 1 reaches
     * the newest version. A step that throws the rows of the user away is
     * the accident that this test is for.</p>
     */
    @Test
    public void theWholeChainKeepsTheHistoryAndTheStations() throws IOException {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(TEST_DATABASE);

        SQLiteDatabase legacy = SQLiteDatabase.openOrCreateDatabase(
                context.getDatabasePath(TEST_DATABASE), null);
        legacy.execSQL(CREATE_TRACK_HISTORY_V1);
        legacy.execSQL("INSERT INTO track_history "
                + "(station_uuid, station_icon_url, track, artist, title, art_url, start_time, end_time) "
                + "VALUES ('uuid-1', '', 'Money', 'Pink Floyd', 'Money', '', 0, 413000), "
                + "('uuid-2', '', 'Radio', 'Radiohead', 'Weird Fishes', '', 414000, 700000)");
        legacy.setVersion(1);
        legacy.close();

        // The full text index is a virtual table that the room does not know
        // about - it is kept outside the schema that the room exports. The
        // migration of the version 1 to the version 2 creates it, and the
        // strict check of the room would call it an unexpected table. The
        // check is therefore not strict here, exactly as it is not strict in
        // the tests of the version 2 and of the version 3.
        SupportSQLiteDatabase database = helper.runMigrationsAndValidate(TEST_DATABASE, 6, false,
                Migrations.MIGRATION_1_2, Migrations.MIGRATION_2_3, Migrations.MIGRATION_3_4,
                Migrations.MIGRATION_4_5, Migrations.MIGRATION_5_6);

        // Both rows of the history of the user are still there.
        assertEquals(2, countRows(database, "track_history"));
        // The full text index is there and is a virtual table.
        assertNotNull(database.query("SELECT rowid FROM station_fts LIMIT 1"));
        // The tables of the new versions are there.
        assertEquals(0, countRows(database, "stations"));
        assertEquals(0, countRows(database, "station_folders"));
        assertEquals(0, countRows(database, "scheduled_recordings"));
        assertEquals(0, countRows(database, "scheduled_recording_runs"));

        database.close();
    }

    /**
     * The database that was upgraded can be opened again, and room opens it
     * without a word.
     *
     * <p>Room checks the identity of the schema of the file when it opens
     * it. A migration that leaves a schema behind that room does not expect
     * is found out at this moment - and on a phone of the user it would mean
     * that the app does not start at all.</p>
     */
    @Test
    public void theUpgradedDatabaseCanBeOpenedAgainByRoom() throws IOException {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase(TEST_DATABASE);

        SupportSQLiteDatabase database = helper.createDatabase(TEST_DATABASE, 4);
        database.execSQL("INSERT INTO track_history "
                + "(station_uuid, station_icon_url, track, artist, title, art_url, start_time, end_time) "
                + "VALUES ('uuid-1', '', 'Money', 'Pink Floyd', 'Money', '', 0, 413000)");
        database.close();

        database = helper.runMigrationsAndValidate(TEST_DATABASE, 6, true,
                Migrations.MIGRATION_4_5, Migrations.MIGRATION_5_6);
        database.close();

        // The file is opened again, and this time with room itself.
        RadioDroidDatabase reopened = RadioDroidDatabase
                .builder(context, TEST_DATABASE)
                .build();
        try {
            assertNotNull(reopened.scheduledRecordingDao().getAll());
            assertNotNull(reopened.scheduledRecordingRunDao().getAll());
            // The row of the history of the user is still there.
            assertEquals(1, countRowsOfRoom(reopened, "track_history"));
        } finally {
            reopened.close();
        }
    }

    private int countRowsOfRoom(RadioDroidDatabase database, String table) {
        android.database.Cursor cursor = database.query(
                new androidx.sqlite.db.SimpleSQLiteQuery("SELECT COUNT(*) FROM " + table));
        try {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        } finally {
            cursor.close();
        }
    }

    private int countRows(SupportSQLiteDatabase database, String table) {
        android.database.Cursor cursor = database.query("SELECT COUNT(*) FROM " + table);
        try {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        } finally {
            cursor.close();
        }
    }

    /** The number of stations that the full text index finds for a match. */
    private int countMatches(SupportSQLiteDatabase database, String match) {
        android.database.Cursor cursor = database.query(
                "SELECT COUNT(*) FROM stations "
                        + "JOIN station_fts ON stations.id = station_fts.rowid "
                        + "WHERE station_fts MATCH ?", new Object[]{match});
        try {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        } finally {
            cursor.close();
        }
    }
    private void assertOnlyKnownTables(SupportSQLiteDatabase database) {
        java.util.Set<String> allowed = new java.util.HashSet<>(java.util.Arrays.asList(
                "android_metadata", "sqlite_sequence", "room_master_table", "track_history",
                "stations", "station_folders", "station_fts", "station_fts_content",
                "station_fts_segments", "station_fts_segdir", "station_fts_docsize", "station_fts_stat",
                "scheduled_recordings", "scheduled_recording_runs"));
        try (android.database.Cursor tables = database.query("SELECT name FROM sqlite_master WHERE type='table'")) {
            while (tables.moveToNext()) {
                assertTrue("Unexpected table: " + tables.getString(0), allowed.contains(tables.getString(0)));
            }
        }
    }

}
