package net.programmierecke.radiodroid2.history;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.paging.DataSource;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.Date;
import java.util.List;

@Dao
public interface TrackHistoryDao {
    @Insert
    long insert(TrackHistoryEntry historyEntry);

    @Update
    void update(TrackHistoryEntry historyEntry);

    // Ordering by id because time is not really reliable for ordering - user can set it to whatever
    // they want.
    @Query("SELECT * from track_history ORDER BY uid DESC")
    LiveData<List<TrackHistoryEntry>> getAllHistory();

    @Query("SELECT * FROM track_history ORDER BY uid DESC")
    DataSource.Factory<Integer, TrackHistoryEntry> getAllHistoryPositional();

    /** Every row in a list, for the portable backup. */
    @Query("SELECT * FROM track_history ORDER BY uid ASC")
    List<TrackHistoryEntry> getAllHistoryList();

    /** The number of rows with the same stable content, for duplicate-free restores. */
    @Query("SELECT COUNT(*) FROM track_history WHERE station_uuid = :stationUuid AND track = :track "
            + "AND start_time = :startTime AND end_time = :endTime")
    int countMatching(String stationUuid, String track, Date startTime, Date endTime);

    @Query("SELECT * FROM track_history ORDER BY uid DESC LIMIT 1")
    TrackHistoryEntry getLastInsertedHistoryItem();

    @Query("UPDATE track_history SET end_time = :time WHERE end_time = 0")
    void setCurrentPlayingTrackEndTime(Date time);

    @Query("UPDATE track_history SET end_time = start_time + :deltaSeconds WHERE end_time = 0")
    void setLastHistoryItemEndTimeRelative(int deltaSeconds);

    @Query("UPDATE track_history SET art_url = :artUrl WHERE uid = :id")
    void setTrackArtUrl(long id, @NonNull String artUrl);

    @Query("SELECT DISTINCT art_url FROM track_history WHERE artist = :artist AND title = :title "
            + "AND art_url IS NOT NULL AND art_url != '' LIMIT 2")
    List<String> findTrackCovers(String artist, String title);

    @Query("DELETE FROM track_history WHERE uid < (SELECT MIN(uid) FROM (SELECT uid FROM track_history ORDER BY uid DESC LIMIT :limit))")
    void truncateHistory(int limit);

    @Query("DELETE FROM track_history")
    void deleteHistory();
}
