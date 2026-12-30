package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StationTabPlanTest {

    @Test
    void searchKeepsTheLastPositionWhenTheLocalTabExists() {
        assertEquals(8, StationTabPlan.visiblePosition(8, true));
        assertEquals(8, StationTabPlan.logicalIndex(8, true));
    }

    @Test
    void searchMovesOnePositionLeftWhenTheLocalTabIsMissing() {
        assertEquals(7, StationTabPlan.visiblePosition(8, false));
        assertEquals(8, StationTabPlan.logicalIndex(7, false));
    }
}
