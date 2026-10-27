package net.programmierecke.radiodroid2.utils;

/**
 * Decides how much of the system bars the mini player has to keep clear of.
 *
 * <p>The mini player is two different things at the same time:</p>
 *
 * <ul>
 *     <li>the row of the <em>collapsed</em> player, which sits directly above
 *         the bottom navigation bar of the app. Nothing of the system bars
 *         overlaps that row: the bottom navigation bar owns the inset of the
 *         navigation bar, and the row is above it.</li>
 *     <li>the <em>header</em> of the full player, which sits at the top of the
 *         screen when the sheet is open. The status bar covers it there, so
 *         the header has to move its content down by the height of the status
 *         bar.</li>
 * </ul>
 *
 * <p>The padding of the row used to be computed from the absolute position of
 * the view on the screen. That is wrong: the mini player lives inside the
 * bottom sheet, and the sheet is moved by the behaviour of the sheet, so the
 * position of the view at the moment the insets arrive says nothing about the
 * state of the player. The padding of the collapsed row was left with the
 * height of the status bar, which pushed the whole content of the row out of
 * the 56 dp that the sheet shows, so that only a sliver of it was visible
 * above the bottom navigation bar and the rest of the row was a white gap.</p>
 *
 * <p>The decision is therefore taken from the state of the sheet and not from
 * the position of the view. The class is plain Java without any Android
 * dependency, so it can be checked in a unit test.</p>
 */
public final class PlayerSheetInsets {

    private PlayerSheetInsets() {
    }

    /**
     * The padding of the mini player.
     */
    public static final class Padding {
        public final int top;
        public final int bottom;

        Padding(int top, int bottom) {
            this.top = top;
            this.bottom = bottom;
        }
    }

    /**
     * Computes the padding of the mini player.
     *
     * @param sheetExpanded  true when the bottom sheet is open and the mini
     *                       player is the header of the full player
     * @param systemBarTop   the height of the status bar (and of a display
     *                       cutout in the top edge)
     * @param systemBarBottom the height of the navigation bar (and of a
     *                       display cutout in the bottom edge)
     * @return the padding of the mini player
     */
    public static Padding forMiniPlayer(boolean sheetExpanded,
                                         int systemBarTop,
                                         int systemBarBottom) {
        // The header of the full player is under the status bar, so it has to
        // keep clear of it. The collapsed row is not: it is above the bottom
        // navigation bar, which owns the inset of the navigation bar.
        int top = sheetExpanded ? Math.max(systemBarTop, 0) : 0;

        // The bottom inset belongs to the bottom navigation bar while the sheet
        // is closed, and to the full player while it is open. The mini player
        // is never under the navigation bar, so it never pads itself there.
        int bottom = 0;

        return new Padding(top, bottom);
    }
}
