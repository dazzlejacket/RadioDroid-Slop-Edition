package net.programmierecke.radiodroid2.station;

/**
 * The spans of the favourites grid.
 *
 * <p>The folders use the wide tiles of a collection, while the stations keep
 * the density of the view style that the user has chosen. The span count is
 * the product of the two column counts, so both kinds of rows fill complete
 * rows without depending on the order of the adapters.</p>
 */
public final class FavoriteGridPlan {

    public final int spanCount;
    public final int folderSpan;
    public final int stationSpan;
    public final int folderColumns;

    private FavoriteGridPlan(int spanCount, int folderSpan, int stationSpan, int folderColumns) {
        this.spanCount = spanCount;
        this.folderSpan = folderSpan;
        this.stationSpan = stationSpan;
        this.folderColumns = folderColumns;
    }

    /**
     * Calculates the grid for the width of the screen.
     *
     * @param widthDp the width of the screen in density independent pixels
     * @param stationColumns the columns the station view style would use on its own
     * @param iconStyle true when the stations are shown as icons
     */
    public static FavoriteGridPlan create(int widthDp, int stationColumns, boolean iconStyle) {
        int stations = Math.max(1, stationColumns);
        int folders = folderColumns(widthDp);
        int spanCount = stations * folders;
        int folderSpan = stations;
        int stationSpan = iconStyle ? folders : spanCount;
        return new FavoriteGridPlan(spanCount, folderSpan, stationSpan, folders);
    }

    /**
     * The invisible cells that finish the row of the folder tiles, so the
     * first station never starts beside the last folder tile.
     */
    public static int fillerCount(int tileCount, int folderColumns) {
        int columns = Math.max(1, folderColumns);
        int remainder = tileCount % columns;
        return remainder == 0 ? 0 : columns - remainder;
    }

    /** The number of folder tiles beside each other for a screen width. */
    static int folderColumns(int widthDp) {
        if (widthDp >= 840) {
            return 4;
        }
        if (widthDp >= 600) {
            return 3;
        }
        return 2;
    }
}
