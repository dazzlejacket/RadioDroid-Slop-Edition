package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.importing.ImportSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The folder tree of the favourites screen.
 *
 * <p>Imported playlists have a screen of their own. Their system branch is
 * therefore not a favourite folder, even when the database keeps both kinds
 * of stations in the same folder table.</p>
 */
public final class FavoriteFolderPlan {

    private FavoriteFolderPlan() {
    }

    /** The folders of the user, without the system branch of imported playlists. */
    @NonNull
    public static List<FolderTreeBuilder.FolderItem> favoritesTree(
            @NonNull List<FolderTreeBuilder.FolderItem> folders) {
        Set<String> importedBranch = FolderTreeBuilder.branchIds(folders, ImportSource.ROOT_FOLDER_ID);
        List<FolderTreeBuilder.FolderItem> result = new ArrayList<>();
        for (FolderTreeBuilder.FolderItem folder : folders) {
            if (!importedBranch.contains(folder.id)) {
                result.add(folder);
            }
        }
        return result;
    }
}
