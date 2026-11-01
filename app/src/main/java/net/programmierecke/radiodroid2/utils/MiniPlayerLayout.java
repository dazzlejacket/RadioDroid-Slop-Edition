package net.programmierecke.radiodroid2.utils;

/**
 * Decides whether the row of the mini player is shown, and how much room it
 * takes on the screen.
 *
 * <p>The mini player used to be always visible. The bottom sheet showed a
 * fixed strip of it above the navigation bar, also when there was no station
 * at all. The user then saw an empty bar that could not be used, and the
 * list of the stations ended above a strip that had nothing to show.</p>
 *
 * <p>The row is hidden only when there is no station at all - nothing is
 * playing and the history is empty. A stream that was stopped keeps its
 * station, so that the user can start it again from the row.</p>
 *
 * <p>The height of the row is not a constant. The row grows with the font of
 * the system, and the bottom sheet shows the row only as far as the peek
 * height reaches. The peek height and the room that the content of the
 * screen leaves for the row therefore have to be the same number, and this
 * class is the one place that decides it.</p>
 *
 * <p>The class is plain Java without any Android dependency, so it can be
 * checked in a unit test.</p>
 */
public final class MiniPlayerLayout {

    private MiniPlayerLayout() {
    }

    /**
     * The room that the mini player takes.
     */
    public static final class Layout {
        /** true when the row of the mini player has to be shown. */
        public final boolean visible;
        /** the height of the collapsed row, in pixels. */
        public final int peekHeight;
        /** the room that the content of the screen has to leave, in pixels. */
        public final int reservedHeight;

        Layout(boolean visible, int peekHeight, int reservedHeight) {
            this.visible = visible;
            this.peekHeight = peekHeight;
            this.reservedHeight = reservedHeight;
        }
    }

    /**
     * Computes the room that the mini player takes.
     *
     * @param hasStation        true when there is a station to show - the one
     *                          that plays, or the last one that played
     * @param minimumHeightPx   the smallest height of the row, in pixels
     * @param measuredHeightPx  the height that the row needs, in pixels. It is
     *                          0 when the row could not be measured yet.
     * @return the room that the mini player takes
     */
    public static Layout compute(boolean hasStation, int minimumHeightPx, int measuredHeightPx) {
        if (!hasStation) {
            // Without a station the row has nothing to show. The sheet is
            // pushed out of the screen and the content of the screen uses the
            // room that the row would have taken.
            return new Layout(false, 0, 0);
        }

        // The row is only as high as it has to be. The measured height is
        // bigger than the minimum when the font of the system is big, and the
        // row would be cut off otherwise.
        int height = Math.max(minimumHeightPx, measuredHeightPx);

        return new Layout(true, height, height);
    }
}
