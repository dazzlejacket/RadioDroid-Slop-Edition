package net.programmierecke.radiodroid2.station;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

import info.debatty.java.stringsimilarity.Cosine;

/**
 * Finds the station whose name is the closest to a name that the user typed
 * or said.
 *
 * <p>The rule lives here and nowhere else, so that the phone and the car
 * name a station the same way.</p>
 */
public final class StationNameMatcher {

    /**
     * The largest distance that is still a match.
     *
     * <p>A distance of 0 means that the two names are the same, a distance
     * of 1 means that they have nothing in common. A name of the user that
     * is farther away than this is not the station that the user meant.</p>
     *
     * <p>The measure counts the pairs of letters that the two names have in
     * common. "BBC Radio 1" and "BBC Radio 2" are 0.11 apart, "BBC Radio 1"
     * and "Radio Paradise" are 0.5 apart. A limit of 0.35 therefore accepts
     * the names that differ by a few letters and refuses the names that
     * only have the word "radio" in common.</p>
     */
    public static final double DEFAULT_MAX_DISTANCE = 0.35;

    private StationNameMatcher() {
    }

    /**
     * The station whose name is the same as the query.
     *
     * <p>The case and the spaces at the ends do not matter. This is the
     * strongest sign that a station is the one that the user meant - it is
     * checked before the fuzzy match, so that "BBC Radio 1" does not play
     * "BBC Radio 2".</p>
     *
     * @return the station, or null when no name is the same.
     */
    @Nullable
    public static DataRadioStation exactMatch(@Nullable List<DataRadioStation> stations,
                                               @Nullable String query) {
        if (stations == null || stations.isEmpty() || query == null) {
            return null;
        }

        String wanted = query.trim();
        if (wanted.isEmpty()) {
            return null;
        }

        for (DataRadioStation station : stations) {
            if (station == null || station.Name == null) {
                continue;
            }
            if (station.Name.trim().equalsIgnoreCase(wanted)) {
                return station;
            }
        }
        return null;
    }

    /**
     * The distance between a name and a query.
     *
     * @return 0 for the same name, 1 for a name that has nothing in common
     *         with the query.
     */
    public static double distance(@Nullable String name, @Nullable String query) {
        if (name == null || query == null) {
            return 1.0;
        }
        String upperName = name.trim().toUpperCase();
        String upperQuery = query.trim().toUpperCase();
        if (upperName.isEmpty() || upperQuery.isEmpty()) {
            return 1.0;
        }
        // The measure has to be built inside of the loop, some measures (for
        // example Sift4) keep a state.
        double distance = new Cosine().distance(upperName, upperQuery);
        if (Double.isNaN(distance)) {
            return 1.0;
        }
        return distance;
    }

    /**
     * The station whose name is the closest to the query.
     *
     * @return the station, or null when the list is empty.
     */
    @Nullable
    public static DataRadioStation bestMatch(@Nullable List<DataRadioStation> stations,
                                             @Nullable String query) {
        return bestMatch(stations, query, Double.MAX_VALUE);
    }

    /**
     * The station whose name is the closest to the query, but only when its
     * name is close enough.
     *
     * @param maxDistance the largest distance that is still a match
     * @return the station, or null when no name is close enough.
     */
    @Nullable
    public static DataRadioStation bestMatch(@Nullable List<DataRadioStation> stations,
                                             @Nullable String query,
                                             double maxDistance) {
        if (stations == null || stations.isEmpty() || query == null || query.trim().isEmpty()) {
            return null;
        }

        DataRadioStation bestStation = null;
        double smallestDistance = Double.MAX_VALUE;

        for (DataRadioStation station : stations) {
            if (station == null) {
                continue;
            }
            double distance = distance(station.Name, query);
            if (distance < smallestDistance) {
                bestStation = station;
                smallestDistance = distance;
            }
        }

        if (bestStation == null || smallestDistance > maxDistance) {
            return null;
        }
        return bestStation;
    }

    /**
     * The name of a station, never null.
     */
    @NonNull
    public static String nameOf(@Nullable DataRadioStation station) {
        if (station == null || station.Name == null) {
            return "";
        }
        return station.Name;
    }
}
