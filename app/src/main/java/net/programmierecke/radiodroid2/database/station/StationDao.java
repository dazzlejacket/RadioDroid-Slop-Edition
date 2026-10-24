package net.programmierecke.radiodroid2.database.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.room.Update;
import androidx.sqlite.db.SupportSQLiteQuery;

import java.util.List;

/**
 * The queries of the local station database.
 *
 * <p>The full text search is not a normal {@code @Query}: SQLite's MATCH
 * operator is special, so it is run as a {@link RawQuery}.</p>
 */
@Dao
public interface StationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(@NonNull StationEntity station);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    List<Long> insertAll(@NonNull List<StationEntity> stations);

    @Update
    void update(@NonNull StationEntity station);

    @Delete
    void delete(@NonNull StationEntity station);

    @Query("DELETE FROM stations")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM stations")
    int count();

    @Query("SELECT * FROM stations WHERE stationUuid = :uuid LIMIT 1")
    @Nullable
    StationEntity findByUuid(@NonNull String uuid);

    @Query("SELECT * FROM stations WHERE id = :id LIMIT 1")
    @Nullable
    StationEntity findById(long id);

    @Query("SELECT * FROM stations WHERE favourite = 1 ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationEntity> getFavourites();

    @Query("SELECT * FROM stations WHERE favourite = 1 AND folderId = :folderId ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationEntity> getFavouritesInFolder(@Nullable String folderId);

    @Query("SELECT * FROM stations WHERE favourite = 1 AND folderId IS NULL ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationEntity> getFavouritesWithoutFolder();

    @Query("SELECT * FROM stations WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC, name ASC LIMIT :limit")
    @NonNull
    List<StationEntity> getRecentlyPlayed(int limit);

    @Query("SELECT * FROM stations ORDER BY clickCount DESC, name ASC LIMIT :limit")
    @NonNull
    List<StationEntity> getMostPopular(int limit);

    @Query("SELECT * FROM stations ORDER BY bitrate DESC, name ASC LIMIT :limit")
    @NonNull
    List<StationEntity> getHighestBitrate(int limit);

    @Query("SELECT DISTINCT tags FROM stations WHERE tags != '' ORDER BY tags ASC")
    @NonNull
    List<String> getDistinctTags();

    @Query("SELECT DISTINCT country FROM stations WHERE country != '' ORDER BY country ASC")
    @NonNull
    List<String> getDistinctCountries();

    @Query("SELECT DISTINCT language FROM stations WHERE language != '' ORDER BY language ASC")
    @NonNull
    List<String> getDistinctLanguages();

    @Query("SELECT DISTINCT codec FROM stations WHERE codec != '' ORDER BY codec ASC")
    @NonNull
    List<String> getDistinctCodecs();

    @Query("UPDATE stations SET favourite = 1, addedAt = :addedAt WHERE stationUuid = :uuid")
    int markFavourite(@NonNull String uuid, long addedAt);

    @Query("UPDATE stations SET favourite = 0 WHERE stationUuid = :uuid")
    int clearFavourite(@NonNull String uuid);

    @Query("UPDATE stations SET folderId = :folderId, sortOrder = :sortOrder WHERE stationUuid = :uuid")
    int moveToFolder(@NonNull String uuid, @Nullable String folderId, int sortOrder);

    @Query("UPDATE stations SET lastPlayedAt = :timestamp WHERE stationUuid = :uuid")
    void setLastPlayedAt(@NonNull String uuid, long timestamp);

    @Query("UPDATE stations SET sortOrder = :sortOrder WHERE stationUuid = :uuid")
    void setSortOrder(@NonNull String uuid, int sortOrder);

    /** The full text search over the station names, tags, countries and languages. */
    @RawQuery
    @NonNull
    List<StationEntity> search(@NonNull SupportSQLiteQuery query);
}
