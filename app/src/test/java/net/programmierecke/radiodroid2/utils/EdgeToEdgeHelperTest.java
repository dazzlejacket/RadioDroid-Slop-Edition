package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the window inset handling.
 */
class EdgeToEdgeHelperTest {

    @Test
    @DisplayName("The app bar is padded by the height of the status bar")
    void appBarIsPaddedAtTheTop() {
        EdgeToEdgeHelper.Padding padding =
                EdgeToEdgeHelper.computePadding(72, 48, 0, 0, true);

        assertEquals(72, padding.appBarTop);
    }

    @Test
    @DisplayName("The content is inset horizontally in landscape")
    void contentIsInsetHorizontally() {
        EdgeToEdgeHelper.Padding padding =
                EdgeToEdgeHelper.computePadding(0, 0, 100, 30, true);

        assertEquals(100, padding.contentLeft);
        assertEquals(30, padding.contentRight);
    }

    @Test
    @DisplayName("With the bottom navigation the bottom inset belongs to the bottom navigation")
    void bottomInsetGoesToTheBottomNavigation() {
        EdgeToEdgeHelper.Padding padding =
                EdgeToEdgeHelper.computePadding(0, 48, 0, 0, true);

        assertEquals(48, padding.bottomNavigationBottom);
        assertEquals(0, padding.contentBottom);
    }

    @Test
    @DisplayName("Without the bottom navigation the content ends above the navigation bar")
    void bottomInsetGoesToTheContentWithoutBottomNavigation() {
        EdgeToEdgeHelper.Padding padding =
                EdgeToEdgeHelper.computePadding(0, 48, 0, 0, false);

        assertEquals(0, padding.bottomNavigationBottom);
        assertEquals(48, padding.contentBottom);
    }

    @Test
    @DisplayName("Negative insets are never applied")
    void negativeInsetsAreClamped() {
        EdgeToEdgeHelper.Padding padding =
                EdgeToEdgeHelper.computePadding(-5, -5, -5, -5, false);

        assertEquals(0, padding.appBarTop);
        assertEquals(0, padding.contentLeft);
        assertEquals(0, padding.contentRight);
        assertEquals(0, padding.contentBottom);
        assertEquals(0, padding.bottomNavigationBottom);
    }
}
