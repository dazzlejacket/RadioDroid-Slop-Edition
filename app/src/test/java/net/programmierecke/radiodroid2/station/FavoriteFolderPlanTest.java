package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

class FavoriteFolderPlanTest {

    @Test
    void theImportedPlaylistBranchIsNotAFavouriteFolder() {
        List<FolderTreeBuilder.FolderItem> result = FavoriteFolderPlan.favoritesTree(Arrays.asList(
                new FolderTreeBuilder.FolderItem("mine", "Mine", null, 0),
                new FolderTreeBuilder.FolderItem("imported-playlists", "Imported Playlists", null, 1),
                new FolderTreeBuilder.FolderItem("imported-playlists:list", "Playlist", "imported-playlists", 0),
                new FolderTreeBuilder.FolderItem(
                        "imported-playlists:list:category:one", "Category", "imported-playlists:list", 0)));

        assertEquals(1, result.size());
        assertEquals("mine", result.get(0).id);
    }
}
