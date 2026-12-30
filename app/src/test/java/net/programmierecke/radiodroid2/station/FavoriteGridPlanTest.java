package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FavoriteGridPlanTest {

    @Test
    void phoneListStyleUsesTwoFolderTilesAndFullWidthStationRows() {
        FavoriteGridPlan plan = FavoriteGridPlan.create(360, 1, false);

        assertEquals(2, plan.spanCount);
        assertEquals(1, plan.folderSpan);
        assertEquals(2, plan.stationSpan);
        assertEquals(2, plan.folderColumns);
    }

    @Test
    void phoneIconStyleKeepsTheStationDensityBesideTwoFolderTiles() {
        FavoriteGridPlan plan = FavoriteGridPlan.create(360, 3, true);

        assertEquals(6, plan.spanCount);
        assertEquals(3, plan.folderSpan);
        assertEquals(2, plan.stationSpan);
        assertEquals(2, plan.folderColumns);
    }

    @Test
    void fillerCompletesTheLastFolderRow() {
        assertEquals(1, FavoriteGridPlan.fillerCount(1, 2));
        assertEquals(0, FavoriteGridPlan.fillerCount(2, 2));
        assertEquals(1, FavoriteGridPlan.fillerCount(5, 3));
    }

    @Test
    void tabletUsesMoreFolderColumnsWithoutChangingTheStationDensity() {
        FavoriteGridPlan plan = FavoriteGridPlan.create(840, 5, true);

        assertEquals(20, plan.spanCount);
        assertEquals(5, plan.folderSpan);
        assertEquals(4, plan.stationSpan);
        assertEquals(4, plan.folderColumns);
    }
}
