package net.programmierecke.radiodroid2.utils;

import androidx.annotation.NonNull;

/**
 * The distance between two points on the earth.
 *
 * <p>The stations of the radio browser carry the coordinates of the place
 * they broadcast from, and the "stations near me" feature of the app needs
 * the distance between those coordinates and the position of the user.</p>
 */
public final class GeoUtils {

    /** The mean radius of the earth, in kilometres. */
    public static final double EARTH_RADIUS_KM = 6371.0;

    private GeoUtils() {
    }

    /**
     * The distance between two coordinates, in kilometres.
     *
     * @return the distance, or {@link Double#NaN} when one of the
     *         coordinates is not valid.
     */
    public static double distanceKm(double latitude1, double longitude1,
                                    double latitude2, double longitude2) {
        if (!isValidCoordinate(latitude1, longitude1) || !isValidCoordinate(latitude2, longitude2)) {
            return Double.NaN;
        }

        double deltaLatitude = Math.toRadians(latitude2 - latitude1);
        double deltaLongitude = Math.toRadians(longitude2 - longitude1);

        double a = Math.sin(deltaLatitude / 2) * Math.sin(deltaLatitude / 2)
                + Math.cos(Math.toRadians(latitude1)) * Math.cos(Math.toRadians(latitude2))
                * Math.sin(deltaLongitude / 2) * Math.sin(deltaLongitude / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

        return EARTH_RADIUS_KM * c;
    }

    /**
     * True when the coordinates are inside the valid range.
     *
     * <p>A coordinate of exactly 0/0 is treated as invalid: it is the
     * "no position" marker of the radio browser, and it is in the middle of
     * the Atlantic.</p>
     */
    public static boolean isValidCoordinate(double latitude, double longitude) {
        if (Double.isNaN(latitude) || Double.isNaN(longitude)) {
            return false;
        }
        if (Double.isInfinite(latitude) || Double.isInfinite(longitude)) {
            return false;
        }
        if (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) {
            return false;
        }
        if (latitude == 0.0 && longitude == 0.0) {
            return false;
        }
        return true;
    }

    /**
     * The stations that are sorted by their distance to a position.
     *
     * <p>The stations without a position are left out - they cannot be
     * compared.</p>
     */
    @NonNull
    public static java.util.List<net.programmierecke.radiodroid2.station.DataRadioStation> sortByDistance(
            @NonNull java.util.List<net.programmierecke.radiodroid2.station.DataRadioStation> stations,
            double latitude, double longitude) {
        java.util.List<net.programmierecke.radiodroid2.station.DataRadioStation> sorted =
                new java.util.ArrayList<>(stations);
        // Collections.sort is used instead of List.sort, because List.sort
        // needs API 24 and the app supports API 23.
        java.util.Collections.sort(sorted, (first, second) -> {
            double firstDistance = distanceKm(latitude, longitude, first.latitude, first.longitude);
            double secondDistance = distanceKm(latitude, longitude, second.latitude, second.longitude);
            if (Double.isNaN(firstDistance) && Double.isNaN(secondDistance)) {
                return 0;
            }
            if (Double.isNaN(firstDistance)) {
                return 1;
            }
            if (Double.isNaN(secondDistance)) {
                return -1;
            }
            return Double.compare(firstDistance, secondDistance);
        });
        return sorted;
    }
}
