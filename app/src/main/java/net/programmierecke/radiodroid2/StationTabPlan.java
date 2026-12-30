package net.programmierecke.radiodroid2;

/**
 * The positions of the tabs of the stations screen.
 *
 * <p>The local tab is omitted when no country is known. The positions of the
 * tabs behind it therefore move one place to the left, while the fragments
 * themselves keep their fixed logical indices.</p>
 */
public final class StationTabPlan {

    private StationTabPlan() {
    }

    /** The visible position of a logical tab index. */
    public static int visiblePosition(int logicalIndex, boolean hasLocalTab) {
        if (!hasLocalTab && logicalIndex > 0) {
            return logicalIndex - 1;
        }
        return logicalIndex;
    }

    /** The logical tab index of a visible position. */
    public static int logicalIndex(int visiblePosition, boolean hasLocalTab) {
        if (!hasLocalTab) {
            return visiblePosition + 1;
        }
        return visiblePosition;
    }
}
