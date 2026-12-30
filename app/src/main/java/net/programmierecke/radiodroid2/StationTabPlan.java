package net.programmierecke.radiodroid2;

/**
 * The positions of the tabs of the stations screen.
 *
 * <p>The local tab sits at {@link #LOCAL_LOGICAL_INDEX} (further right, after
 * For You and the main browse categories) and is omitted when no country is
 * known. Any tab after it therefore moves one place to the left when it is
 * absent, while the fragments themselves keep their fixed logical indices.</p>
 */
public final class StationTabPlan {

    public static final int LOCAL_LOGICAL_INDEX = 8;

    private StationTabPlan() {
    }

    /** The visible position of a logical tab index. */
    public static int visiblePosition(int logicalIndex, boolean hasLocalTab) {
        if (!hasLocalTab && logicalIndex > LOCAL_LOGICAL_INDEX) {
            return logicalIndex - 1;
        }
        return logicalIndex;
    }

    /** The logical tab index of a visible position. */
    public static int logicalIndex(int visiblePosition, boolean hasLocalTab) {
        if (!hasLocalTab && visiblePosition >= LOCAL_LOGICAL_INDEX) {
            return visiblePosition + 1;
        }
        return visiblePosition;
    }
}
