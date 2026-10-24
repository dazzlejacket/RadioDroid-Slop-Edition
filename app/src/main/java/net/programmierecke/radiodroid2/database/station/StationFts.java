package net.programmierecke.radiodroid2.database.station;

/**
 * The full text index over the stations.
 *
 * <p>The index is a SQLite FTS4 virtual table. Room does not know about it,
 * so it is created and filled by hand. Every statement about the index lives
 * here, so that there is exactly one place that decides how the index is
 * built and how it is kept in sync.</p>
 *
 * <p><b>A virtual table cannot be indexed.</b> SQLite rejects
 * {@code CREATE INDEX ... ON station_fts} with
 * "virtual tables may not be indexed". The index of the table is built by
 * FTS4 itself, so no index over it is needed and none may be created.</p>
 *
 * <p>The column {@code rowid} is an ordinary, unindexed column of the
 * table. It carries the id of the station in {@code stations}, which is why
 * the search joins {@code stations.id = station_fts.rowid}.</p>
 */
public final class StationFts {

    /** The name of the full text index over the stations. */
    public static final String TABLE = "station_fts";

    /**
     * The statement that creates the full text index.
     *
     * <p>There is deliberately no {@code CREATE INDEX} over this table: it is
     * a virtual table and SQLite does not allow one.</p>
     */
    public static final String CREATE =
            "CREATE VIRTUAL TABLE IF NOT EXISTS `station_fts` "
                    + "USING FTS4(`name`, `tags`, `country`, `language`, `rowid` UNINDEXED)";

    /** Removes every row of the index. */
    public static final String DELETE_ALL = "DELETE FROM `station_fts`";

    /** Removes the row of one station from the index. */
    public static final String DELETE_ONE = "DELETE FROM `station_fts` WHERE rowid = ?";

    /** Fills the index with every station of the station table. */
    public static final String INSERT_ALL =
            "INSERT INTO `station_fts`(rowid, name, tags, country, language) "
                    + "SELECT id, name, tags, country, language FROM `stations`";

    /** Fills the row of one station into the index. */
    public static final String INSERT_ONE =
            "INSERT INTO `station_fts`(rowid, name, tags, country, language) "
                    + "SELECT id, name, tags, country, language FROM `stations` WHERE id = ?";

    private StationFts() {
    }
}
