package net.programmierecke.radiodroid2.database.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

/**
 * The queries of the folders that group the favourites.
 */
@Dao
public interface StationFolderDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(@NonNull StationFolder folder);

    @Update
    void update(@NonNull StationFolder folder);

    @Query("DELETE FROM station_folders WHERE id = :id")
    void deleteById(@NonNull String id);

    @Query("SELECT * FROM station_folders ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationFolder> getAll();

    @Query("SELECT * FROM station_folders WHERE id = :id LIMIT 1")
    @Nullable
    StationFolder findById(@NonNull String id);

    @Query("SELECT * FROM station_folders WHERE parentId IS :parentId ORDER BY sortOrder ASC, name ASC")
    @NonNull
    List<StationFolder> getChildren(@Nullable String parentId);

    @Query("SELECT COUNT(*) FROM station_folders")
    int count();

    @Query("UPDATE station_folders SET name = :name WHERE id = :id")
    void rename(@NonNull String id, @NonNull String name);

    @Query("UPDATE station_folders SET parentId = :parentId WHERE id = :id")
    void setParent(@NonNull String id, @Nullable String parentId);

    @Query("UPDATE station_folders SET sortOrder = :sortOrder WHERE id = :id")
    void setSortOrder(@NonNull String id, int sortOrder);

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM station_folders WHERE parentId IS :parentId")
    int highestSortOrder(@Nullable String parentId);
}
