package net.programmierecke.radiodroid2.database;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import net.programmierecke.radiodroid2.database.station.StationFts;

/**
 * The schema migrations of the RadioDroid database.
 *
 * <p>Every migration is written by hand and the destructive fallback is
 * switched off, so an upgrade never drops the track history of the user. A
 * future schema change without a migration fails loudly instead of losing
 * data silently.</p>
 */
public final class Migrations {

    private Migrations() {
    }

    /**
     * The DDL of the station table of the version 2.
     *
     * <p>It is a constant of its own, so that the test of the full text
     * index can build the same table that the migration builds.</p>
     */
    public static final String CREATE_STATIONS_TABLE =
            "CREATE TABLE IF NOT EXISTS `stations` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`stationUuid` TEXT NOT NULL, "
                    + "`name` TEXT NOT NULL, "
                    + "`streamUrl` TEXT NOT NULL, "
                    + "`homePageUrl` TEXT NOT NULL, "
                    + "`iconUrl` TEXT NOT NULL, "
                    + "`country` TEXT NOT NULL, "
                    + "`countryCode` TEXT NOT NULL, "
                    + "`state` TEXT NOT NULL, "
                    + "`tags` TEXT NOT NULL, "
                    + "`language` TEXT NOT NULL, "
                    + "`codec` TEXT NOT NULL, "
                    + "`bitrate` INTEGER NOT NULL, "
                    + "`clickCount` INTEGER NOT NULL, "
                    + "`votes` INTEGER NOT NULL, "
                    + "`working` INTEGER NOT NULL, "
                    + "`hls` INTEGER NOT NULL, "
                    + "`latitude` REAL NOT NULL, "
                    + "`longitude` REAL NOT NULL, "
                    + "`hasGeoInfo` INTEGER NOT NULL, "
                    + "`lastPlayedAt` INTEGER NOT NULL, "
                    + "`addedAt` INTEGER NOT NULL, "
                    + "`favourite` INTEGER NOT NULL, "
                    + "`folderId` TEXT, "
                    + "`sortOrder` INTEGER NOT NULL)";

    /**
     * Adds the local station database to the schema of version 1.
     *
     * <p>The track history of version 1 is not touched at all - only new
     * tables and indices are added.</p>
     */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL(CREATE_STATIONS_TABLE);

            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_stations_stationUuid` ON `stations` (`stationUuid`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_stations_name` ON `stations` (`name`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_stations_country` ON `stations` (`country`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_stations_tags` ON `stations` (`tags`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_stations_favourite` ON `stations` (`favourite`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_stations_folderId` ON `stations` (`folderId`)");

            // The full text index is a virtual table. It must not get a
            // CREATE INDEX of its own - SQLite rejects that with "virtual
            // tables may not be indexed" and the start of the app fails.
            database.execSQL(StationFts.CREATE);
        }
    };

    /** All migrations of the database, in the order in which they run. */
    @NonNull
    public static Migration[] all() {
        return new Migration[]{MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4};
    }

    /**
     * The table that holds the folders that group the stations.
     */
    public static final String CREATE_FOLDERS_TABLE =
            "CREATE TABLE IF NOT EXISTS `station_folders` ("
                    + "`id` TEXT NOT NULL, "
                    + "`name` TEXT NOT NULL, "
                    + "`parentId` TEXT, "
                    + "`sortOrder` INTEGER NOT NULL, "
                    + "`createdAt` INTEGER NOT NULL, "
                    + "PRIMARY KEY(`id`))";

    /**
     * The statements that add the fields of the imported stations.
     *
     * <p>They live here, so that the migration and the test that runs
     * against a real SQLite use the same statements.</p>
     */
    public static final String[] ADD_IMPORTED_FIELDS = {
            "ALTER TABLE `stations` ADD COLUMN `group` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `stations` ADD COLUMN `xmPlaylistChannelId` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `stations` ADD COLUMN `xmPlaylistChannelNumber` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `stations` ADD COLUMN `xtreamStreamId` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `stations` ADD COLUMN `imported` INTEGER NOT NULL DEFAULT 0"
    };

    /**
     * Adds the folders that group the favourites.
     *
     * <p>The stations of the version 2 have no folder, so they stay at the
     * top level - the favourites of the user are all still there and keep
     * their order.</p>
     */
    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL(CREATE_FOLDERS_TABLE);

            database.execSQL("CREATE INDEX IF NOT EXISTS `index_station_folders_parentId` ON `station_folders` (`parentId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_station_folders_sortOrder` ON `station_folders` (`sortOrder`)");
        }
    };

    /**
     * Adds the fields of the imported stations.
     *
     * <p>The stations that were imported from a playlist keep the group of
     * their playlist, the identifier of their channel at the xmplaylist
     * service and the identifier of their stream at their provider. The
     * new fields are empty for every station that was already in the
     * database, and the flag that marks an imported station is off for
     * them.</p>
     */
    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            for (String statement : ADD_IMPORTED_FIELDS) {
                database.execSQL(statement);
            }
        }
    };
}
