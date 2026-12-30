package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StationTabPlanTest {

    @Test
    void forYouAndBrowseTabsStayInPlaceRegardlessOfLocalTab() {
        for (int i = 0; i < StationTabPlan.LOCAL_LOGICAL_INDEX; i++) {
            assertEquals(i, StationTabPlan.visiblePosition(i, true));
            assertEquals(i, StationTabPlan.visiblePosition(i, false));
            assertEquals(i, StationTabPlan.logicalIndex(i, true));
            assertEquals(i, StationTabPlan.logicalIndex(i, false));
        }
    }

    @Test
    void searchKeepsTheLastPositionWhenTheLocalTabExists() {
        assertEquals(9, StationTabPlan.visiblePosition(9, true));
        assertEquals(9, StationTabPlan.logicalIndex(9, true));
        assertEquals(8, StationTabPlan.visiblePosition(8, true));
        assertEquals(8, StationTabPlan.logicalIndex(8, true));
    }

    @Test
    void searchMovesOnePositionLeftWhenTheLocalTabIsMissing() {
        assertEquals(8, StationTabPlan.visiblePosition(9, false));
        assertEquals(9, StationTabPlan.logicalIndex(8, false));
    }
}
