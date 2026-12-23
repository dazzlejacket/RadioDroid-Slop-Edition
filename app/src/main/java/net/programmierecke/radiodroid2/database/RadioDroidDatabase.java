package net.programmierecke.radiodroid2.database;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.sqlite.db.SupportSQLiteDatabase;

import net.programmierecke.radiodroid2.database.archive.ArchiveShow;
import net.programmierecke.radiodroid2.database.archive.ArchiveShowDao;
import net.programmierecke.radiodroid2.database.station.StationDao;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationFolderDao;
import net.programmierecke.radiodroid2.database.station.StationFts;
import net.programmierecke.radiodroid2.history.TrackHistoryDao;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecordingDao;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecordingRun;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecordingRunDao;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import static net.programmierecke.radiodroid2.history.TrackHistoryEntry.MAX_UNKNOWN_TRACK_DURATION;

/**
 * The RadioDroid database.
 *
 * <p>Version 1 held the track history, version 2 added the local station
 * database, version 3 added the folders that group the favourites and
 * version 4 added the fields of the imported stations. Version 5 added the
 * table of the scheduled recordings, version 6 the table of the history
 * of the schedules and version 7 the table of the remembered broadcasts
 * of the archives. The migrations between them are written by hand and the
 * destructive fallback is switched off, so an upgrade keeps the history of
 * the user. A schema change without a migration fails loudly instead of
 * losing data.</p>
 */
@Database(entities = {TrackHistoryEntry.class, StationEntity.class, StationFolder.class, ScheduledRecording.class, ScheduledRecordingRun.class, ArchiveShow.class}, version = 7)
@TypeConverters({Converters.class})
public abstract class RadioDroidDatabase extends RoomDatabase {

    private static final String TAG = "RadioDroidDatabase";

    public abstract TrackHistoryDao songHistoryDao();

    public abstract StationDao stationDao();

    public abstract StationFolderDao stationFolderDao();

    public abstract ScheduledRecordingDao scheduledRecordingDao();

    public abstract ScheduledRecordingRunDao scheduledRecordingRunDao();

    public abstract ArchiveShowDao archiveShowDao();

    private static volatile RadioDroidDatabase INSTANCE;

    private final Executor queryExecutor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "RadioDroidDatabase Executor"));

    public static RadioDroidDatabase getDatabase(final Context context) {
        if (INSTANCE == null) {
            synchronized (RadioDroidDatabase.class) {
                if (INSTANCE == null) {
                    Context applicationContext = context.getApplicationContext();
                    final String name = theNameOfTheDatabase(applicationContext);
                    removeEmptyLeftoverDatabase(applicationContext, name);
                    INSTANCE = builder(applicationContext, name).build();
                }
            }
        }
        return INSTANCE;
    }

    /**
     * Builds the database of the app.
     *
     * <p>The callback and the migrations are added here, so that every
     * database of the app - the one of the running app and the ones of the
     * tests - is built the same way.</p>
     */
    @NonNull
    public static RoomDatabase.Builder<RadioDroidDatabase> builder(@NonNull Context context, @NonNull String name) {
        return Room.databaseBuilder(context.getApplicationContext(), RadioDroidDatabase.class, name)
                .addCallback(CALLBACK)
                .addMigrations(Migrations.all());
    }

    public Executor getQueryExecutor() {
        return queryExecutor;
    }

    /**
     * The name of the database file that the app is to work in.
     *
     * <p>Normally it is the database of the user. When the marker file of
     * the checks is there, the app works in the second file instead, and the
     * checks of the workspace can never write into the data of the user.
     * The decision itself is in {@link DatabaseSelection}, so that it can be
     * checked in a unit test.</p>
     */
    @NonNull
    private static String theNameOfTheDatabase(@NonNull Context context) {
        final boolean useTheDatabaseOfTheChecks =
                DatabaseSelection.theChecksAreRunning(context.getFilesDir());
        if (useTheDatabaseOfTheChecks) {
            AppLog.i(TAG, "The app works in the database of the checks, the database of the user is left alone.");
        }
        return DatabaseSelection.databaseName(useTheDatabaseOfTheChecks);
    }

    /**
     * Removes a database file that a start left behind.
     *
     * <p>A start that was interrupted while the database was created can leave
     * a file behind that holds nothing but the leftovers of the tables that
     * were being created. Room can neither use such a file nor create the
     * tables in it, so the app would not start at all. The file is removed
     * and created again - but only when it holds no data of the user, so
     * that nothing is lost. A database that holds the track history or the
     * stations is never touched.</p>
     */
    private static void removeEmptyLeftoverDatabase(@NonNull Context context, @NonNull String name) {
        File file = context.getDatabasePath(name);
        if (!file.exists()) {
            return;
        }
        List<String> tables;
        SQLiteDatabase database = null;
        try {
            // Read and write, so that a rollback journal of an interrupted
            // start is applied before the tables are counted.
            database = SQLiteDatabase.openDatabase(file.getAbsolutePath(), null, SQLiteDatabase.OPEN_READWRITE);
            tables = readTableNames(database);
        } catch (Exception e) {
            AppLog.w(TAG, "Could not inspect the database file, it is left alone: " + e);
            return;
        } finally {
            if (database != null) {
                database.close();
            }
        }
        if (!DatabaseHealth.holdsNoUserData(tables)) {
            return;
        }
        AppLog.w(TAG, "Removing the database file of an interrupted start, it holds no data of the user.");
        context.deleteDatabase(name);
    }

    /** The names of the tables of a database file. */
    @NonNull
    private static List<String> readTableNames(@NonNull SQLiteDatabase database) {
        List<String> names = new ArrayList<>();
        Cursor cursor = database.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null);
        try {
            while (cursor.moveToNext()) {
                names.add(cursor.getString(0));
            }
        } finally {
            cursor.close();
        }
        return names;
    }

    /**
     * Makes sure that the full text index over the stations exists.
     *
     * <p>The index is not a Room entity, so Room neither creates it nor
     * checks it. A database that was left half way through its creation by
     * an interrupted start can be missing it, and then the search of the
     * stations finds nothing. The index is created again and filled from the
     * station table, which is the table that holds the stations.</p>
     */
    private static void ensureSearchIndex(@NonNull SupportSQLiteDatabase db) {
        try {
            if (tableExists(db, StationFts.TABLE)) {
                return;
            }
            AppLog.w(TAG, "The full text index of the stations was missing, it is created again.");
            db.execSQL(StationFts.CREATE);
            if (tableExists(db, "stations")) {
                db.execSQL(StationFts.INSERT_ALL);
            }
        } catch (Exception e) {
            AppLog.w(TAG, "Could not create the full text index of the stations: " + e);
        }
    }

    /** True when the database holds a table of that name. */
    private static boolean tableExists(@NonNull SupportSQLiteDatabase db, @NonNull String name) {
        try (Cursor cursor = db.query(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                new Object[]{name})) {
            return cursor.moveToFirst();
        }
    }

    private static final RoomDatabase.Callback CALLBACK = new RoomDatabase.Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            super.onCreate(db);
            // The full text index is not a Room entity, so a fresh database
            // has to create it by hand. It is a virtual table - it must not
            // get a CREATE INDEX of its own, SQLite refuses that.
            db.execSQL(StationFts.CREATE);
        }

        @Override
        public void onOpen(@NonNull SupportSQLiteDatabase db) {
            super.onOpen(db);

            ensureSearchIndex(db);

            // The database of the running app is the only one that has to
            // repair the track history. A database that a test builds has no
            // singleton behind it.
            RadioDroidDatabase instance = INSTANCE;
            if (instance == null) {
                return;
            }
            instance.queryExecutor.execute(() -> {
                // App may have been terminated without notice so we should set last track history entry's
                // end time to something reasonable.
                instance.songHistoryDao().setLastHistoryItemEndTimeRelative(MAX_UNKNOWN_TRACK_DURATION);
            });
        }
    };

}
