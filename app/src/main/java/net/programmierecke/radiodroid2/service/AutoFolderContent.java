package net.programmierecke.radiodroid2.service;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What a folder of the user shows in the car.
 *
 * <p>A folder of the user can hold stations and folders of its own. The car
 * has to show both: a folder that only holds folders would look empty, and
 * the user could never walk deeper into the tree of the folders. That was the
 * defect that the phase of the reliability found - the folder "Imported
 * Playlists" of the user was a dead end in the car, although it holds every
 * playlist that the user imported.</p>
 *
 * <p>The rows of a folder are therefore built in one place: the folders inside
 * of it come first, because they are the way deeper into the tree, and the
 * stations come after them.</p>
 *
 * <p>The class has no Android dependency, so the rule can be checked in a
 * unit test.</p>
 */
public final class AutoFolderContent {

    /** What a row of a folder is. */
    public enum Kind {
        /** A folder inside of the folder. */
        FOLDER,
        /** A station inside of the folder. */
        STATION
    }

    /**
     * One row of a folder of the car.
     */
    public static final class Row {

        private final Kind kind;
        private final String mediaId;
        private final String name;

        public Row(@NonNull Kind kind, @NonNull String mediaId, @NonNull String name) {
            this.kind = kind;
            this.mediaId = mediaId;
            this.name = name;
        }

        /** What the row is. */
        @NonNull
        public Kind kind() {
            return kind;
        }

        /** The identifier that the car sends back for the row. */
        @NonNull
        public String mediaId() {
            return mediaId;
        }

        /** The name that the car shows for the row. */
        @NonNull
        public String name() {
            return name;
        }
    }

    private AutoFolderContent() {
    }

    /**
     * The rows of a folder: the folders inside of it first, then the stations.
     *
     * @param childFolders the folders inside of the folder.
     * @param stations     the stations inside of the folder.
     * @return the rows, in the order in which the car shows them.
     */
    @NonNull
    public static List<Row> rowsOf(@Nullable List<Row> childFolders,
                                    @Nullable List<Row> stations) {
        List<Row> rows = new ArrayList<>();
        if (childFolders != null) {
            rows.addAll(childFolders);
        }
        if (stations != null) {
            rows.addAll(stations);
        }
        return rows;
    }

    /**
     * The row of a folder inside of a folder.
     *
     * <p>The identifier of the row is the identifier of the folder, so that
     * the car can open the folder and ask for its own content.</p>
     *
     * @param folderId the id of the folder.
     * @param name     the name of the folder.
     */
    @NonNull
    public static Row folderRow(@NonNull String folderId, @NonNull String name) {
        return new Row(Kind.FOLDER, AutoBrowseIds.folder(folderId), name);
    }

    /**
     * The row of a station inside of a folder.
     *
     * @param uuid the uuid of the station.
     * @param name the name of the station.
     */
    @NonNull
    public static Row stationRow(@Nullable String uuid, @NonNull String name) {
        String mediaId = uuid == null || uuid.isEmpty() ? "" : AutoBrowseIds.station(uuid);
        return new Row(Kind.STATION, mediaId, name);
    }
}
