package net.programmierecke.radiodroid2.database.archive;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/** The reading and the writing of the remembered broadcasts. */
@Dao
public interface ArchiveShowDao {

    /** Writes a row, or replaces it with the newer one. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(ArchiveShow show);

    /** The row of one broadcast, or {@code null}. */
    @Query("SELECT * FROM archive_shows WHERE savedId = :savedId")
    ArchiveShow bySavedId(String savedId);

    /** The broadcasts that the user marked as favourites, the newest first. */
    @Query("SELECT * FROM archive_shows WHERE favorite = 1 ORDER BY addedAtMs DESC")
    List<ArchiveShow> favorites();

    /** The broadcasts that were played, the last one first. */
    @Query("SELECT * FROM archive_shows WHERE lastPlayedAtMs > 0 ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    List<ArchiveShow> recentlyPlayed(int limit);

    /** The broadcasts that were begun and not heard to the end, the last one first. */
    @Query("SELECT * FROM archive_shows WHERE lastPlayedAtMs > 0 AND lastPositionMs > 0 ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    List<ArchiveShow> continueListening(int limit);

    /** Writes the place of the listener. */
    @Query("UPDATE archive_shows SET lastPositionMs = :positionMs, lastPlayedAtMs = :nowMs WHERE savedId = :savedId")
    void savePosition(String savedId, long positionMs, long nowMs);

    /** Writes whether the user marked the broadcast as a favourite. */
    @Query("UPDATE archive_shows SET favorite = :favorite, addedAtMs = :nowMs WHERE savedId = :savedId")
    void saveFavorite(String savedId, boolean favorite, long nowMs);

    /** Removes the row of one broadcast. */
    @Query("DELETE FROM archive_shows WHERE savedId = :savedId")
    void delete(String savedId);

    /** How many rows the table holds. */
    @Query("SELECT COUNT(*) FROM archive_shows")
    int count();
}
