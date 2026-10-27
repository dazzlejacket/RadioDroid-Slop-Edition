package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.database.station.StationFilter;
import net.programmierecke.radiodroid2.database.station.StationSort;

/**
 * The query that reads the stations that the user imported into the app.
 *
 * <p>An imported station is a station that came from a playlist or from an
 * Xtream account. The import puts those stations into the local database, so
 * that they can be searched and browsed like every other station, and it puts
 * them into the folders below the root folder "Imported Playlists".</p>
 *
 * <p>The screen with the imported stations and the browse tree of the car ask
 * for the same stations with the same filter and the same order, so that both
 * show the same list. The playlists themselves are not read again - only the
 * stations that the import has already put into the database.</p>
 *
 * <p>The class has no Android dependency, so the query can be checked in a
 * unit test.</p>
 */
public final class ImportedStationQuery {

    /**
     * The number of stations that the screen shows at once.
     *
     * <p>The list is flat, so it holds every station of every playlist. The
     * limit keeps the screen quick when a user imported a lot of
     * stations.</p>
     */
    public static final int LIMIT = 500;

    private ImportedStationQuery() {
    }

    /**
     * The filter that asks for the imported stations only.
     *
     * <p>The filter does not narrow the list down any further - the stations
     * of every playlist and of every Xtream account are wanted.</p>
     */
    @NonNull
    public static StationFilter buildFilter() {
        StationFilter filter = new StationFilter();
        filter.setImportedOnly(true);
        return filter;
    }

    /**
     * The order of the imported stations.
     *
     * <p>The favourites of the user come first, because they are the stations
     * that the user wants to hear. The other stations keep the order of the
     * playlist that they came from, and the name is the last tie breaker, so
     * that the list never shuffles itself between two reads.</p>
     */
    @NonNull
    public static StationSort getSort() {
        return StationSort.FAVORITES;
    }
}
