package net.programmierecke.radiodroid2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The distance between the coordinates of the stations.
 */
class GeoUtilsTest {

    @Test
    void theDistanceBetweenTheSamePointIsZero() {
        assertEquals(0.0, GeoUtils.distanceKm(52.52, 13.405, 52.52, 13.405), 0.001);
    }

    @Test
    void theDistanceBetweenBerlinAndPotsdamIsAboutTwentySevenKilometres() {
        double distance = GeoUtils.distanceKm(52.52, 13.405, 52.3906, 13.0645);

        assertTrue(distance > 25 && distance < 30, "The distance was " + distance);
    }

    @Test
    void theDistanceBetweenBerlinAndSydneyIsAboutTheHalfOfTheWorld() {
        double distance = GeoUtils.distanceKm(52.52, 13.405, -33.8688, 151.2093);

        assertTrue(distance > 15000 && distance < 17000, "The distance was " + distance);
    }

    @Test
    void anInvalidCoordinateHasNoDistance() {
        assertTrue(Double.isNaN(GeoUtils.distanceKm(0, 0, 52.52, 13.405)));
        assertTrue(Double.isNaN(GeoUtils.distanceKm(52.52, 13.405, 999, 13.405)));
    }

    @Test
    void aCoordinateIsOnlyValidInsideTheRange() {
        assertTrue(GeoUtils.isValidCoordinate(52.52, 13.405));
        assertFalse(GeoUtils.isValidCoordinate(91.0, 13.405));
        assertFalse(GeoUtils.isValidCoordinate(52.52, 181.0));
        assertFalse(GeoUtils.isValidCoordinate(Double.NaN, 13.405));
        assertFalse(GeoUtils.isValidCoordinate(Double.POSITIVE_INFINITY, 13.405));
    }

    @Test
    void thePositionZeroIsTreatedAsUnknown() {
        assertFalse(GeoUtils.isValidCoordinate(0.0, 0.0));
    }
}
