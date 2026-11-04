package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The place of a station in the list of the screen.
 *
 * <p>The list of the screen is put in place again while the screen is alive,
 * and the code that looks for a station must not read the list twice. A list
 * that is read twice can be of one length in the check and of another length
 * in the access, and that was a crash of the app.</p>
 */
class StationListLookupTest {

    private static DataRadioStation station(String uuid) {
        DataRadioStation station = new DataRadioStation();
        station.StationUuid = uuid;
        station.Name = "Station " + uuid;
        return station;
    }

    private static List<DataRadioStation> list(String... uuids) {
        List<DataRadioStation> stations = new ArrayList<>();
        for (String uuid : uuids) {
            stations.add(station(uuid));
        }
        return stations;
    }

    @Test
    void thePlaceOfAStationIsFound() {
        assertEquals(1, StationListLookup.indexOfStationUuid(
                list("one", "two", "three"), "two"));
    }

    @Test
    void theFirstStationIsAtTheFront() {
        assertEquals(0, StationListLookup.indexOfStationUuid(
                list("one", "two"), "one"));
    }

    @Test
    void aStationThatIsNotInTheListHasNoPlace() {
        assertEquals(-1, StationListLookup.indexOfStationUuid(
                list("one", "two"), "three"));
    }

    @Test
    void anEmptyListHasNoPlace() {
        assertEquals(-1, StationListLookup.indexOfStationUuid(
                new ArrayList<>(), "one"));
    }

    /**
     * The list of the screen can be empty when the check of the length was
     * made. The lookup must answer -1 and not throw.
     */
    @Test
    void anEmptyListDoesNotThrow() {
        assertEquals(-1, StationListLookup.indexOfStationUuid(
                new ArrayList<DataRadioStation>(), "one"));
    }

    /**
     * A list without a station is answered without an exception, so that the
     * screen of the user is never taken down by a broadcast.
     */
    @Test
    void aListWithANullDoesNotThrow() {
        List<DataRadioStation> stations = new ArrayList<>();
        stations.add(null);
        stations.add(station("two"));
        assertEquals(1, StationListLookup.indexOfStationUuid(stations, "two"));
    }

    @Test
    void aListThatIsNotThereHasNoPlace() {
        assertEquals(-1, StationListLookup.indexOfStationUuid(null, "one"));
    }

    @Test
    void anIdentifierThatIsNotThereHasNoPlace() {
        assertEquals(-1, StationListLookup.indexOfStationUuid(
                Arrays.asList(station("one")), null));
    }

    /**
     * The screen of the user holds a copy of the list of the manager. The
     * list of the manager is changed in place when a station is added, and a
     * screen that holds the list itself would see it change behind its back
     * - which is a crash of the recycler.
     */
    @Test
    void theScreenHoldsACopyOfTheList() {
        List<DataRadioStation> manager = list("one", "two");
        List<DataRadioStation> screen = StationListLookup.copyForTheScreen(manager);

        manager.add(station("three"));

        assertEquals(2, screen.size());
        assertEquals(3, manager.size());
    }

    /**
     * The copy of an empty list is empty and is not null, so that the screen
     * never has to ask whether the list is there.
     */
    @Test
    void theCopyOfAnEmptyListIsEmpty() {
        assertEquals(0, StationListLookup.copyForTheScreen(
                new ArrayList<DataRadioStation>()).size());
        assertEquals(0, StationListLookup.copyForTheScreen(null).size());
    }
}
