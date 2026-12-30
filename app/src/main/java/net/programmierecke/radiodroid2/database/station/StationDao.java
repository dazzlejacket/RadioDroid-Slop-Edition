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

    /**
     * Puts a station into the database, unless it is already there.
     *
     * <p>The station is never replaced, so a station that is already in the
     * database keeps its folder, its order, its history and its favourite
     * flag.</p>
     *
     * @return the id of the new row, or -1 when the station was already
     *         there.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertIfAbsent(@NonNull StationEntity station);

    /**
     * Marks a station that is already in the database as an imported one.
     *
     * <p>A station that the database already knew - because the user had it
     * as a favourite, or because a playlist was imported before - was never
     * written with the imported flag, so it would stay invisible in the list
     * of the imported stations. This query sets the flag without touching any
     * other column of the station.</p>
     *
     * @return the number of stations that were changed.
     */
    @Query("UPDATE stations SET imported = 1 WHERE stationUuid = :uuid AND imported = 0")
    int markImported(@NonNull String uuid);

    @Update
    void update(@NonNull StationEntity station);

    @Delete
    void delete(@NonNull StationEntity station);

    @Query("DELETE FROM stations")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM stations")
    int count();

    /** Every station row, for the portable backup. */
    @Query("SELECT * FROM stations")
    @NonNull
    List<StationEntity> getAll();

    @Query("SELECT * FROM stations WHERE stationUuid = :uuid LIMIT 1")
    @Nullable
    StationEntity findByUuid(@NonNull String uuid);

    @Query("SELECT * FROM stations WHERE xtreamStreamId = :streamId")
    List<StationEntity> findByXtreamStreamId(@NonNull String streamId);

    @Query("SELECT * FROM stations WHERE id = :id LIMIT 1")
    @Nullable
    StationEntity findById(long id);

    /**
     * The station with that address, whatever the spaces and the case of the
     * address are.
     *
     * <p>It finds the stations that were imported before their uuid was
     * built from their address.</p>
     */
    @Query("SELECT * FROM stations WHERE LOWER(TRIM(streamUrl)) = :streamUrl LIMIT 1")
    @Nullable
    StationEntity findByNormalizedUrl(@NonNull String streamUrl);

    @Query("SELECT * FROM stations WHERE favourite = 1 ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationEntity> getFavourites();

    @Query("SELECT * FROM stations WHERE favourite = 1 AND folderId = :folderId ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationEntity> getFavouritesInFolder(@Nullable String folderId);

    @Query("SELECT * FROM stations WHERE favourite = 1 AND folderId IS NULL ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationEntity> getFavouritesWithoutFolder();

    /**
     * The stations of a folder.
     *
     * <p>Beside the favourites of the user it holds the stations that were
     * imported from a playlist. Those are not favourites, but they belong to
     * the folder of their playlist and have to be shown there.</p>
     */
    @Query("SELECT * FROM stations WHERE folderId = :folderId AND (favourite = 1 OR imported = 1) "
            + "ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationEntity> getStationsInFolder(@NonNull String folderId);

    String REPARENT_FOLDER_STATIONS = "UPDATE stations SET folderId = :parentId WHERE folderId = :folderId";

    @Query(REPARENT_FOLDER_STATIONS)
    void reparentFolderStations(@NonNull String folderId, @Nullable String parentId);

    /** The number of stations of a folder. */
    @Query("SELECT COUNT(*) FROM stations WHERE folderId = :folderId AND (favourite = 1 OR imported = 1)")
    int countStationsInFolder(@NonNull String folderId);

    /**
     * Changes the data of a station that is already in the database.
     *
     * <p>Only the data that a playlist can bring is written. The favourite
     * flag, the folder, the order, the time the station was added and the
     * history of the station stay as they are, so that an import never moves
     * a station and never throws its history away.</p>
     *
     * @return the number of stations that were changed.
     */
    @Query("UPDATE stations SET name = :name, streamUrl = :streamUrl, homePageUrl = :homePageUrl, "
            + "iconUrl = :iconUrl, country = :country, countryCode = :countryCode, state = :state, "
            + "tags = :tags, language = :language, codec = :codec, bitrate = :bitrate, "
            + "working = :working, hls = :hls, latitude = :latitude, longitude = :longitude, "
            + "hasGeoInfo = :hasGeoInfo, `group` = :group, "
            + "xmPlaylistChannelId = :xmPlaylistChannelId, xtreamStreamId = :xtreamStreamId, " + "xmPlaylistChannelNumber = :xmPlaylistChannelNumber "
            + "WHERE stationUuid = :uuid")
    int updateImportedContent(@NonNull String uuid, @NonNull String name, @NonNull String streamUrl,
                              @NonNull String homePageUrl, @NonNull String iconUrl, @NonNull String country,
                              @NonNull String countryCode, @NonNull String state, @NonNull String tags,
                              @NonNull String language, @NonNull String codec, int bitrate, boolean working,
                              boolean hls, double latitude, double longitude, boolean hasGeoInfo,
                              @NonNull String group, @NonNull String xmPlaylistChannelId,
                              @NonNull String xtreamStreamId, @NonNull String xmPlaylistChannelNumber);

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

    /**
     * Removes the favourite flag of every station.
     *
     * <p>Used to bring the copy of the favourites in the database in step with
     * the list of the preferences.</p>
     */
    @Query("UPDATE stations SET favourite = 0 WHERE favourite = 1")
    int clearAllFavourites();

    /**
     * Sets the favourite flag of a station, without touching the time it was
     * added.
     *
     * <p>Used to bring the copy of the favourites in the database in step with
     * the list of the preferences.</p>
     */
    @Query("UPDATE stations SET favourite = 1 WHERE stationUuid = :uuid")
    int setFavourite(@NonNull String uuid);

    @Query("UPDATE stations SET folderId = :folderId, sortOrder = :sortOrder WHERE stationUuid = :uuid")
    int moveToFolder(@NonNull String uuid, @Nullable String folderId, int sortOrder);

    @Query("UPDATE stations SET lastPlayedAt = :timestamp WHERE stationUuid = :uuid")
    void setLastPlayedAt(@NonNull String uuid, long timestamp);

    /**
     * Writes the identity of the channel of a station into the database.
     *
     * <p>Only the two fields of the channel are written. Nothing else about the
     * station is touched, so the favourite flag, the folder and the history of
     * the station stay as they are.</p>
     *
     * @param uuid the station that plays the channel.
     * @param channelId the stable number of the channel.
     * @param channelNumber the number of the channel.
     * @return the number of the rows that were written.
     */
    @Query("UPDATE stations SET xmPlaylistChannelId = :channelId, xmPlaylistChannelNumber = :channelNumber WHERE stationUuid = :uuid")
    int updateChannelIdentity(@NonNull String uuid, @NonNull String channelId, @NonNull String channelNumber);

    @Query("UPDATE stations SET sortOrder = :sortOrder WHERE stationUuid = :uuid")
    void setSortOrder(@NonNull String uuid, int sortOrder);

    @Query("UPDATE stations SET sortOrder = :sortOrder WHERE stationUuid = :uuid AND folderId IS :folderId")
    int setSortOrderInFolder(@NonNull String uuid, @Nullable String folderId, int sortOrder);

    /** The full text search over the station names, tags, countries and languages. */
    @RawQuery
    @NonNull
    List<StationEntity> search(@NonNull SupportSQLiteQuery query);
}
