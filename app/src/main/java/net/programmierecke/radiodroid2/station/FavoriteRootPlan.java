package net.programmierecke.radiodroid2.station;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The rule that decides whether a favourite is shown at the root of the
 * favourites screen.
 *
 * <p>A station inside a real folder is shown inside that folder only. A
 * station without a folder - or one whose folder no longer exists - stays at
 * the root, so a broken arrangement never hides it.</p>
 */
public final class FavoriteRootPlan {

    private FavoriteRootPlan() {
    }

    /** Whether a station with this folder assignment belongs to the root list. */
    public static boolean showsAtRoot(@Nullable String folderId, Set<String> existingFolderIds) {
        return folderId == null || folderId.isEmpty()
                || existingFolderIds == null || !existingFolderIds.contains(folderId);
    }
    /**
     * Puts a changed order of the visible root stations back into the full
     * favourites list. Stations inside folders keep the places they had; only
     * the visible stations change places among themselves.
     */
    public static List<String> replaceVisibleOrder(List<String> allIds, List<String> visibleBefore,
                                                   List<String> visibleAfter) {
        List<String> result = new ArrayList<>(allIds);
        int nextVisible = 0;
        for (int i = 0; i < result.size(); i++) {
            if (visibleBefore.contains(result.get(i)) && nextVisible < visibleAfter.size()) {
                result.set(i, visibleAfter.get(nextVisible++));
            }
        }
        return result;
    }

}
