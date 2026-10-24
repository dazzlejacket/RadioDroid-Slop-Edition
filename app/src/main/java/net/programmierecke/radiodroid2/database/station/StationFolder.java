package net.programmierecke.radiodroid2.database.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * A folder that groups the favourites of the user.
 *
 * <p>A folder can have a parent, which makes the groups nestable. A folder
 * without a parent is a top level group.</p>
 */
@Entity(tableName = "station_folders", indices = {
        @Index(value = {"parentId"}),
        @Index(value = {"sortOrder"})
})
public class StationFolder {

    @PrimaryKey
    @NonNull
    public String id = "";

    @ColumnInfo(name = "name")
    @NonNull
    public String name = "";

    /** The folder this folder lives in, or {@code null} for a top level one. */
    @ColumnInfo(name = "parentId")
    @Nullable
    public String parentId;

    /** The position of the folder among its siblings. */
    @ColumnInfo(name = "sortOrder")
    public int sortOrder;

    @ColumnInfo(name = "createdAt")
    public long createdAt;

    public StationFolder() {
    }

    @androidx.room.Ignore
    public StationFolder(@NonNull String id, @NonNull String name) {
        this.id = id;
        this.name = name;
    }
}
