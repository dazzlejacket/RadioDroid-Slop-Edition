package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the padding of the mini player.
 *
 * <p>The collapsed mini player lives in the 56 dp that the bottom sheet shows
 * above the bottom navigation bar. A padding of the height of the status bar
 * pushed its content out of that space, so only a sliver of the player was
 * visible and the rest of the row was a white gap.</p>
 */
class PlayerSheetInsetsTest {

    @Test
    @DisplayName("The collapsed mini player has no padding at the top")
    void collapsedMiniPlayerHasNoTopPadding() {
        PlayerSheetInsets.Padding padding =
                PlayerSheetInsets.forMiniPlayer(false, 117, 80);

        assertEquals(0, padding.top);
    }

    @Test
    @DisplayName("The collapsed mini player has no padding at the bottom")
    void collapsedMiniPlayerHasNoBottomPadding() {
        PlayerSheetInsets.Padding padding =
                PlayerSheetInsets.forMiniPlayer(false, 117, 80);

        assertEquals(0, padding.bottom);
    }

    @Test
    @DisplayName("The header of the full player keeps clear of the status bar")
    void headerKeepsClearOfTheStatusBar() {
        PlayerSheetInsets.Padding padding =
                PlayerSheetInsets.forMiniPlayer(true, 117, 80);

        assertEquals(117, padding.top);
    }

    @Test
    @DisplayName("The header of the full player does not pad itself at the bottom")
    void headerHasNoBottomPadding() {
        PlayerSheetInsets.Padding padding =
                PlayerSheetInsets.forMiniPlayer(true, 117, 80);

        assertEquals(0, padding.bottom);
    }

    @Test
    @DisplayName("A negative inset is never applied")
    void negativeInsetsAreClamped() {
        PlayerSheetInsets.Padding padding =
                PlayerSheetInsets.forMiniPlayer(true, -10, -10);

        assertEquals(0, padding.top);
        assertEquals(0, padding.bottom);
    }
}
