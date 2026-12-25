package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Arrays;
import java.util.List;

class FavoriteRootPlanTest {

    @Test
    void stationsWithoutAFolderAreShownAtTheRoot() {
        assertTrue(FavoriteRootPlan.showsAtRoot(null, Collections.singleton("music")));
        assertTrue(FavoriteRootPlan.showsAtRoot("", Collections.singleton("music")));
    }

    @Test
    void stationsInsideAnExistingFolderAreNotDuplicatedAtTheRoot() {
        assertFalse(FavoriteRootPlan.showsAtRoot("music", Collections.singleton("music")));
    }

    @Test
    void aStationWhoseFolderDisappearedIsNotHidden() {
        assertTrue(FavoriteRootPlan.showsAtRoot("missing", Collections.singleton("music")));
        assertTrue(FavoriteRootPlan.showsAtRoot("missing",
                new HashSet<String>(Arrays.asList("music", "news"))));
    }
    @Test
    void hiddenFolderStationsKeepTheirPlacesWhenRootStationsAreReordered() {
        List<String> all = Arrays.asList("filed-a", "root-b", "filed-c", "root-d", "root-e");
        List<String> visible = Arrays.asList("root-b", "root-d", "root-e");
        List<String> after = Arrays.asList("root-d", "root-e", "root-b");

        List<String> reordered = FavoriteRootPlan.replaceVisibleOrder(all, visible, after);

        org.junit.jupiter.api.Assertions.assertEquals(
                Arrays.asList("filed-a", "root-d", "filed-c", "root-e", "root-b"), reordered);
    }

}
