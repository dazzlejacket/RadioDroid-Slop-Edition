package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the room that the mini player takes.
 *
 * <p>The mini player used to be always visible. The bottom sheet showed a
 * fixed strip of it above the navigation bar, also when there was no station
 * at all, so the user saw an empty bar that could not be used and the list of
 * the stations ended above a strip that had nothing to show.</p>
 *
 * <p>The other half of the problem was the height. The bottom sheet shows the
 * row only as far as its peek height reaches, so a row that is higher than
 * the peek height - which happens as soon as the font of the system is big -
 * was cut off at the bottom.</p>
 */
class MiniPlayerLayoutTest {

    private static final int MINIMUM_HEIGHT_PX = 140;

    @Test
    @DisplayName("Without a station the mini player is not shown")
    void withoutStationTheMiniPlayerIsHidden() {
        MiniPlayerLayout.Layout layout =
                MiniPlayerLayout.compute(false, MINIMUM_HEIGHT_PX, MINIMUM_HEIGHT_PX);

        assertFalse(layout.visible);
    }

    @Test
    @DisplayName("Without a station the row takes no room")
    void withoutStationTheRowTakesNoRoom() {
        MiniPlayerLayout.Layout layout =
                MiniPlayerLayout.compute(false, MINIMUM_HEIGHT_PX, MINIMUM_HEIGHT_PX);

        assertEquals(0, layout.peekHeight);
        assertEquals(0, layout.reservedHeight);
    }

    @Test
    @DisplayName("With a station the mini player is shown")
    void withStationTheMiniPlayerIsShown() {
        MiniPlayerLayout.Layout layout =
                MiniPlayerLayout.compute(true, MINIMUM_HEIGHT_PX, MINIMUM_HEIGHT_PX);

        assertTrue(layout.visible);
    }

    @Test
    @DisplayName("The sheet and the content leave the same room for the row")
    void sheetAndContentLeaveTheSameRoom() {
        MiniPlayerLayout.Layout layout =
                MiniPlayerLayout.compute(true, MINIMUM_HEIGHT_PX, MINIMUM_HEIGHT_PX);

        assertEquals(layout.peekHeight, layout.reservedHeight);
    }

    @Test
    @DisplayName("The row is at least as high as the smallest height")
    void rowIsAtLeastAsHighAsTheMinimum() {
        MiniPlayerLayout.Layout layout =
                MiniPlayerLayout.compute(true, MINIMUM_HEIGHT_PX, 100);

        assertEquals(MINIMUM_HEIGHT_PX, layout.peekHeight);
    }

    @Test
    @DisplayName("A row that grows with the font is not cut off")
    void rowThatGrowsIsNotCutOff() {
        // A big font makes the two lines of the row need more room than the
        // smallest height of the row.
        MiniPlayerLayout.Layout layout =
                MiniPlayerLayout.compute(true, MINIMUM_HEIGHT_PX, 220);

        assertEquals(220, layout.peekHeight);
        assertEquals(220, layout.reservedHeight);
    }

    @Test
    @DisplayName("A row that was not measured yet keeps the smallest height")
    void unmeasuredRowKeepsTheMinimum() {
        MiniPlayerLayout.Layout layout =
                MiniPlayerLayout.compute(true, MINIMUM_HEIGHT_PX, 0);

        assertEquals(MINIMUM_HEIGHT_PX, layout.peekHeight);
        assertEquals(MINIMUM_HEIGHT_PX, layout.reservedHeight);
    }
}
