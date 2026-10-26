package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Regression tests for the names that the user speaks in the car.
 */
class StationNameMatcherTest {

    private static DataRadioStation station(String name) {
        DataRadioStation station = new DataRadioStation();
        station.Name = name;
        station.StationUuid = "uuid-" + name;
        return station;
    }

    private static List<DataRadioStation> list(String... names) {
        List<DataRadioStation> stations = new ArrayList<>();
        for (String name : names) {
            stations.add(station(name));
        }
        return stations;
    }

    @Test
    @DisplayName("The same name has the distance zero")
    void sameNameHasDistanceZero() {
        assertEquals(0.0, StationNameMatcher.distance("BBC Radio 1", "BBC Radio 1"), 0.0001);
    }

    @Test
    @DisplayName("The case does not matter")
    void caseDoesNotMatter() {
        assertEquals(0.0, StationNameMatcher.distance("bbc radio 1", "BBC Radio 1"), 0.0001);
    }

    @Test
    @DisplayName("An empty name is not a match")
    void emptyNameIsNotAMatch() {
        assertEquals(1.0, StationNameMatcher.distance("", "BBC Radio 1"), 0.0001);
        assertEquals(1.0, StationNameMatcher.distance(null, "BBC Radio 1"), 0.0001);
        assertEquals(1.0, StationNameMatcher.distance("BBC Radio 1", null), 0.0001);
    }

    @Test
    @DisplayName("The station with the closest name is found")
    void stationWithTheClosestNameIsFound() {
        DataRadioStation best = StationNameMatcher.bestMatch(
                list("Radio Paradise", "BBC Radio 1", "BBC Radio 2"), "BBC Radio 1");

        assertNotNull(best);
        assertEquals("BBC Radio 1", best.Name);
    }

    @Test
    @DisplayName("A name that does not match is not a match")
    void nameThatDoesNotMatchIsNotAMatch() {
        DataRadioStation found = StationNameMatcher.bestMatch(
                list("Radio Paradise", "Jazz FM"), "BBC Radio 1",
                StationNameMatcher.DEFAULT_MAX_DISTANCE);

        assertNull(found);
    }

    @Test
    @DisplayName("A name that is nearly the same is a match")
    void nameThatIsNearlyTheSameIsAMatch() {
        DataRadioStation found = StationNameMatcher.bestMatch(
                list("BBC Radio 2", "Radio Paradise"), "BBC Radio 1",
                StationNameMatcher.DEFAULT_MAX_DISTANCE);

        assertNotNull(found);
        assertEquals("BBC Radio 2", found.Name);
    }

    @Test
    @DisplayName("The station with the same name wins over the station with the closer name")
    void exactNameWinsOverTheCloserName() {
        DataRadioStation found = StationNameMatcher.exactMatch(
                list("BBC Radio 2", "BBC Radio 1"), "BBC Radio 1");

        assertNotNull(found);
        assertEquals("BBC Radio 1", found.Name);
    }

    @Test
    @DisplayName("The same name is found whatever the case is")
    void exactNameIgnoresTheCase() {
        DataRadioStation found = StationNameMatcher.exactMatch(
                list("BBC Radio 1"), "  bbc radio 1 ");

        assertNotNull(found);
        assertEquals("BBC Radio 1", found.Name);
    }

    @Test
    @DisplayName("A name that is not there is not an exact match")
    void nameThatIsNotThereIsNotAnExactMatch() {
        assertNull(StationNameMatcher.exactMatch(list("BBC Radio 1"), "BBC Radio 2"));
        assertNull(StationNameMatcher.exactMatch(list("BBC Radio 1"), ""));
        assertNull(StationNameMatcher.exactMatch(null, "BBC Radio 1"));
        assertNull(StationNameMatcher.exactMatch(list("BBC Radio 1"), null));
    }

    @Test
    @DisplayName("Without a limit the closest name is taken")
    void withoutALimitTheClosestNameIsTaken() {
        DataRadioStation found = StationNameMatcher.bestMatch(
                list("Radio Paradise", "Jazz FM"), "BBC Radio 1");

        assertNotNull(found);
    }

    @Test
    @DisplayName("An empty list has no match")
    void emptyListHasNoMatch() {
        assertNull(StationNameMatcher.bestMatch(new ArrayList<>(), "BBC Radio 1"));
        assertNull(StationNameMatcher.bestMatch(null, "BBC Radio 1"));
        assertNull(StationNameMatcher.bestMatch(list("BBC Radio 1"), ""));
    }
}
