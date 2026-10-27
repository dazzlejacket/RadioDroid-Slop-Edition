package net.programmierecke.radiodroid2;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The favourites that were removed from the list, so that the removal can be
 * undone.
 *
 * <p>The class holds the stations together with the place they had in the
 * list. When the user undoes the removal, every station goes back to the
 * place it came from. A station that the user has made a favourite again in
 * the meantime is left alone, because it is in the list already.</p>
 *
 * <p>The class only knows the list of the favourites and never touches the
 * database of the app. A station that was imported from a playlist is an
 * ordinary favourite for the list: it goes out of the list when the list is
 * cleared and it comes back when the user undoes the clearing, while its row
 * in the database and its folder stay where they are.</p>
 *
 * <p>The class is free of the Android, so the way the stations are put back
 * can be checked in a unit test.</p>
 */
public final class FavouritesUndo {

    /**
     * A station that goes back into the list, together with its place.
     */
    public static final class Entry {
        private final DataRadioStation station;
        private final int position;

        Entry(DataRadioStation station, int position) {
            this.station = station;
            this.position = position;
        }

        /** The station that goes back into the list. */
        @NonNull
        public DataRadioStation getStation() {
            return station;
        }

        /** The place that the station had in the list. */
        public int getPosition() {
            return position;
        }
    }

    /** The stations that were removed, in the order they had. */
    private final List<DataRadioStation> stations;

    private FavouritesUndo(@NonNull List<DataRadioStation> stations) {
        this.stations = stations;
    }

    /**
     * The undo of the removal of the given stations.
     *
     * @param removed the stations that were removed, in the order they had.
     * @return the undo of the removal.
     */
    @NonNull
    public static FavouritesUndo of(@NonNull List<DataRadioStation> removed) {
        return new FavouritesUndo(new ArrayList<>(removed));
    }

    /** True when there is nothing to put back. */
    public boolean isEmpty() {
        return stations.isEmpty();
    }

    /** The number of the stations that can be put back. */
    public int size() {
        return stations.size();
    }

    /** The stations that were removed, in the order they had. */
    @NonNull
    public List<DataRadioStation> getStations() {
        return Collections.unmodifiableList(stations);
    }

    /**
     * The stations that go back into the list and the places they go to.
     *
     * <p>The places are the ones the stations had before the removal, so
     * that the list of the user looks the same as before. A station that is
     * a favourite again in the meantime is not in the plan, because it is in
     * the list already.</p>
     *
     * @param current the favourites that are in the list now.
     * @return the entries in the order they have to be put back.
     */
    @NonNull
    public List<Entry> planFor(@NonNull List<DataRadioStation> current) {
        Set<String> known = new HashSet<>();
        for (DataRadioStation station : current) {
            if (station != null && station.StationUuid != null && !station.StationUuid.isEmpty()) {
                known.add(station.StationUuid);
            }
        }

        List<Entry> plan = new ArrayList<>();
        for (int position = 0; position < stations.size(); position++) {
            DataRadioStation station = stations.get(position);
            if (station == null) {
                continue;
            }
            if (station.StationUuid == null || station.StationUuid.isEmpty()) {
                // A station without an identifier can not be found in the
                // list, so it always goes back.
                plan.add(new Entry(station, position));
                continue;
            }
            if (!known.add(station.StationUuid)) {
                // The station is a favourite again, it is in the list already.
                continue;
            }
            plan.add(new Entry(station, position));
        }
        return plan;
    }
}
