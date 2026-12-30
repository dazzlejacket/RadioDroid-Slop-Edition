package net.programmierecke.radiodroid2.database.station;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.database.RadioDroidDatabase;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import net.programmierecke.radiodroid2.station.AutoFolders;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The folders that group the favourites of the user.
 *
 * <p>The manager owns the rules of the folders:</p>
 *
 * <ul>
 *   <li>A folder can have a parent, and the groups can nest.</li>
 *   <li>A folder can never be moved into itself or into one of its own
 *       children, because that would create a cycle that the tree walk could
 *       never finish.</li>
 *   <li>Deleting a folder never deletes a station. The stations of the
 *       folder move to the parent of the folder, or to the top level when
 *       the folder had no parent.</li>
 * </ul>
 */
public class FolderManager {

    private final RadioDroidDatabase database;

    public FolderManager(@NonNull Context context) {
        this.database = RadioDroidDatabase.getDatabase(context.getApplicationContext());
    }

    public FolderManager(@NonNull RadioDroidDatabase database) {
        this.database = database;
    }

    /** All the folders, ordered by their position and their name. */
    @NonNull
    public List<StationFolder> getFolders() {
        return database.stationFolderDao().getAll();
    }

    /** The folders that live in the given folder. */
    @NonNull
    public List<StationFolder> getChildren(@Nullable String parentId) {
        return database.stationFolderDao().getChildren(parentId);
    }

    @Nullable
    public StationFolder getFolder(@NonNull String id) {
        return database.stationFolderDao().findById(id);
    }

    /**
     * Creates a new folder.
     *
     * @return the new folder.
     */
    @NonNull
    public StationFolder createFolder(@NonNull String name, @Nullable String parentId) {
        StationFolder folder = new StationFolder(UUID.randomUUID().toString(), name.trim());
        folder.parentId = parentId;
        folder.sortOrder = database.stationFolderDao().highestSortOrder(parentId) + 1;
        folder.createdAt = System.currentTimeMillis();
        database.stationFolderDao().insert(folder);
        return folder;
    }

    /**
     * Returns the folder with that id, and makes it when it is not there yet.
     *
     * <p>A folder that is already there is left alone, so that a name that
     * the user has given to it stays. The id of the folder is given by the
     * caller, so that the same folder is found again the next time.</p>
     *
     * @param id       the id of the folder.
     * @param name     the name of a folder that has to be made.
     * @param parentId the folder that the new folder lives in.
     * @return the folder.
     */
    @NonNull
    public StationFolder ensureFolder(@NonNull String id, @NonNull String name, @Nullable String parentId) {
        StationFolder folder = database.stationFolderDao().findById(id);
        if (folder != null) {
            return folder;
        }
        StationFolder created = new StationFolder(id, name.trim());
        created.parentId = parentId;
        created.sortOrder = database.stationFolderDao().highestSortOrder(parentId) + 1;
        created.createdAt = System.currentTimeMillis();
        database.stationFolderDao().insert(created);
        return created;
    }

    /** Renames a folder. An empty name is ignored. */
    public boolean renameFolder(@NonNull String id, @NonNull String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty() || database.stationFolderDao().findById(id) == null) {
            return false;
        }
        database.stationFolderDao().rename(id, trimmed);
        return true;
    }

    /**
     * Moves a folder into another one.
     *
     * @return false when the move would create a cycle.
     */
    public boolean moveFolder(@NonNull String id, @Nullable String newParentId) {
        if (id.equals(newParentId)) {
            return false;
        }
        StationFolder folder = database.stationFolderDao().findById(id);
        if (folder == null) {
            return false;
        }
        if (newParentId != null) {
            StationFolder parent = database.stationFolderDao().findById(newParentId);
            if (parent == null || isDescendant(newParentId, id)) {
                // Moving a folder into its own child would make a cycle.
                return false;
            }
        }
        database.stationFolderDao().setParent(id, newParentId);
        database.stationFolderDao().setSortOrder(id,
                database.stationFolderDao().highestSortOrder(newParentId) + 1);
        return true;
    }

    /**
     * Deletes a folder.
     *
     * <p>The stations of the folder and the child folders move to the parent
     * of the deleted folder, so that nothing is lost.</p>
     */
    public boolean deleteFolder(@NonNull String id) {
        return database.runInTransaction(() -> {
            StationFolder folder = database.stationFolderDao().findById(id);
            if (folder == null) {
                return false;
            }

            for (StationFolder child : database.stationFolderDao().getChildren(id)) {
                database.stationFolderDao().setParent(child.id, folder.parentId);
            }
            database.stationDao().reparentFolderStations(id, folder.parentId);
            database.stationFolderDao().deleteById(id);
            return true;
        });
    }

    /**
     * Moves a station into a folder.
     *
     * @param folderId the folder, or {@code null} for the top level.
     */
    public boolean moveStation(@NonNull String stationUuid, @Nullable String folderId, int sortOrder) {
        return database.stationDao().moveToFolder(stationUuid, folderId, sortOrder) > 0;
    }

    /** Writes the order of the stations inside one folder. */
    public void reorderStations(@Nullable String folderId, @NonNull List<String> stationUuids) {
        database.runInTransaction(() -> {
            for (int i = 0; i < stationUuids.size(); i++) {
                database.stationDao().setSortOrderInFolder(stationUuids.get(i), folderId, i);
            }
        });
    }

    /** Moves a list of stations into a folder. */
    public int moveStations(@NonNull List<String> stationUuids, @Nullable String folderId) {
        int moved = 0;
        int sortOrder = favouritesInFolder(folderId).size();
        for (String uuid : stationUuids) {
            if (moveStation(uuid, folderId, sortOrder)) {
                sortOrder++;
                moved++;
            }
        }
        return moved;
    }

    /**
     * The stations of a folder.
     *
     * <p>Beside the favourites of the user it holds the stations that were
     * imported from a playlist. Those are not favourites, but they belong to
     * the folder of their playlist.</p>
     */
    @NonNull
    public List<StationEntity> getStations(@Nullable String folderId) {
        if (folderId == null) {
            // The top level has no stations of its own, the favourites that
            // are in no folder are shown by the screen itself. The query has
            // to ask for the stations whose folder is nothing - a comparison
            // with a null would never find a row.
            return database.stationDao().getFavouritesWithoutFolder();
        }
        return database.stationDao().getStationsInFolder(folderId);
    }

    /** The favourites of one folder, without the imported stations of the folder. */
    @NonNull
    public List<StationEntity> getFavouriteStations(@Nullable String folderId) {
        return favouritesInFolder(folderId);
    }

    /** Every favourite row of the database, including its folder assignment. */
    @NonNull
    public List<StationEntity> getFavouriteEntities() {
        return database.stationDao().getFavourites();
    }

    /**
     * The favourites of the user that are in a folder.
     *
     * <p>The folder without a name - the one that is not there at all - holds
     * the favourites that are in no folder. A comparison with a null would
     * never find a row, so the query for them is a different one.</p>
     */
    @NonNull
    private List<StationEntity> favouritesInFolder(@Nullable String folderId) {
        if (folderId == null) {
            return database.stationDao().getFavouritesWithoutFolder();
        }
        return database.stationDao().getFavouritesInFolder(folderId);
    }

    /**
     * True when {@code candidateId} is a descendant of {@code ancestorId}.
     *
     * <p>The walk stops at a folder that was already visited, so a cycle that
     * somehow got into the database cannot make the walk hang.</p>
     */
    public boolean isDescendant(@NonNull String candidateId, @NonNull String ancestorId) {
        Set<String> visited = new HashSet<>();
        String current = candidateId;
        while (current != null && visited.add(current)) {
            StationFolder folder = database.stationFolderDao().findById(current);
            if (folder == null || folder.parentId == null) {
                return false;
            }
            if (folder.parentId.equals(ancestorId)) {
                return true;
            }
            current = folder.parentId;
        }
        return false;
    }

    /**
     * The path of a folder, from the top level folder down to the folder
     * itself.
     */
    @NonNull
    public List<StationFolder> getPath(@NonNull String folderId) {
        List<StationFolder> path = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        String current = folderId;
        while (current != null && visited.add(current)) {
            StationFolder folder = database.stationFolderDao().findById(current);
            if (folder == null) {
                break;
            }
            path.add(0, folder);
            current = folder.parentId;
        }
        return path;
    }

    public static final class Organization {
        private final Map<String, StationFolder> created = new LinkedHashMap<>();
        private final List<StationEntity> originals = new ArrayList<>();
        private final Map<String, String> destinations = new LinkedHashMap<>();

        public int foldersCreated() {
            return created.size();
        }

        public int stationsMoved() {
            return originals.size();
        }
    }

    /** Applies only the reviewed assignments which are still unfiled favorites. */
    public Organization organizeFavorites(List<AutoFolders.Proposal> proposals) {
        return database.runInTransaction(() -> {
            Organization organization = new Organization();
            Map<String, StationFolder> roots = new LinkedHashMap<>();
            for (StationFolder folder : getChildren(null)) {
                String key = AutoFolders.nameKey(folder.name);
                if (!roots.containsKey(key)) {
                    roots.put(key, folder);
                }
            }
            for (AutoFolders.Proposal proposal : proposals) {
                List<StationEntity> eligible = new ArrayList<>();
                for (String uuid : proposal.uuids) {
                    StationEntity station = database.stationDao().findByUuid(uuid);
                    if (station != null && station.favourite && station.folderId == null) {
                        eligible.add(station);
                    }
                }
                if (eligible.isEmpty()) {
                    continue;
                }
                String key = AutoFolders.nameKey(proposal.name);
                StationFolder folder = roots.get(key);
                if (folder == null) {
                    folder = createFolder(proposal.name, null);
                    organization.created.put(folder.id, folder);
                    roots.put(key, folder);
                }
                int order = getStations(folder.id).size();
                for (StationEntity station : eligible) {
                    moveStation(station.stationUuid, folder.id, order++);
                    organization.originals.add(station);
                    organization.destinations.put(station.stationUuid, folder.id);
                }
            }
            return organization;
        });
    }

    /** Reverts this operation while keeping later moves and edits. */
    public void undoOrganization(Organization organization) {
        database.runInTransaction(() -> {
            for (StationEntity station : organization.originals) {
                StationEntity current = database.stationDao().findByUuid(station.stationUuid);
                String destination = organization.destinations.get(station.stationUuid);
                if (current != null && current.favourite && Objects.equals(current.folderId, destination)) {
                    moveStation(station.stationUuid, null, station.sortOrder);
                }
            }
            for (StationFolder created : organization.created.values()) {
                StationFolder current = getFolder(created.id);
                if (current != null && current.parentId == null && current.name.equals(created.name)
                        && getChildren(current.id).isEmpty()
                        && database.stationDao().countStationsInFolder(current.id) == 0) {
                    database.stationFolderDao().deleteById(current.id);
                }
            }
        });
    }

}
