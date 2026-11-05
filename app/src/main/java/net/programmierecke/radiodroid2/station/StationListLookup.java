package net.programmierecke.radiodroid2.station;

import java.util.ArrayList;
import java.util.List;

/**
 * The place of a station in a list of stations.
 *
 * <p>The list of the screen is put in place again while the screen is alive:
 * a filter that changes, a list that is built again after the data of the
 * database came. The code that looks for a station in the list must not read
 * the list twice - once for the length and once for the station - because a
 * list that is read twice can be of one length in the check and of another
 * length in the access. That was a crash of the app: an
 * {@code IndexOutOfBoundsException} in the screen of the favourites, when the
 * list was emptied while a broadcast about a station was delivered.</p>
 *
 * <p>The class holds the decision and nothing else, so that it can be checked
 * in a unit test without a phone.</p>
 */
public final class StationListLookup {

    private StationListLookup() {
        // A class of decisions, not of things.
    }

    /**
     * The place of the station with this identifier in the list.
     *
     * @param stations the list of the stations of the screen, may be null.
     * @param uuid the identifier of the station, may be null.
     * @return the place of the station, or -1 when the list does not hold it.
     */
    public static int indexOfStationUuid(List<DataRadioStation> stations, String uuid) {
        if (stations == null || uuid == null) {
            return -1;
        }
        for (int i = 0; i < stations.size(); i++) {
            final DataRadioStation station = stations.get(i);
            if (station != null && uuid.equals(station.StationUuid)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * The copy of the list of the stations that the screen of the user holds.
     *
     * <p>The list of the manager of the favourites and of the history is
     * changed in place when a station is added or removed. A screen that
     * holds that list itself would see it change behind its back, and the
     * recycler would be told nothing of it - which is a crash of the app:
     * "Inconsistency detected. Invalid view holder adapter position".</p>
     *
     * @param stations the list of the manager, may be null.
     * @return a copy of the list, never null.
     */
    public static List<DataRadioStation> copyForTheScreen(List<DataRadioStation> stations) {
        if (stations == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(stations);
    }

    /**
     * Whether a place of the list may be told about a change.
     *
     * <p>A list that got shorter while a row was open leaves a place behind
     * that is not in the list any more. The recycler is then told about a
     * place that does not exist, and it ends the app with "Inconsistency
     * detected. Invalid view holder adapter position".</p>
     *
     * @param position  the place of the row.
     * @param itemCount the number of rows the list has now.
     * @return whether the row exists and may be told about a change.
     */
    public static boolean mayBeNotified(int position, int itemCount) {
        return position >= 0 && position < itemCount;
    }
}
