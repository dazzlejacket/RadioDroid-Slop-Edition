package net.programmierecke.radiodroid2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Regression tests for the stations that the car is looking at.
 *
 * <p>The registry is what makes a tap on a station of an older list work. The
 * older versions of the app kept only the stations of the list that was built
 * last and threw the rest away, so the tap did nothing.</p>
 */
class AutoStationRegistryTest {

    private AutoStationRegistry registry;

    @BeforeEach
    void setUp() {
        registry = AutoStationRegistry.getInstance();
        registry.clear();
    }

    private static DataRadioStation station(String uuid, String name) {
        DataRadioStation station = new DataRadioStation();
        station.StationUuid = uuid;
        station.Name = name;
        return station;
    }

    @Test
    @DisplayName("A station that was seen can be found again")
    void stationCanBeFoundAgain() {
        DataRadioStation station = station("uuid-1", "Radio Paradise");
        registry.put(station);

        assertSame(station, registry.get("uuid-1"));
        assertTrue(registry.has("uuid-1"));
        assertEquals(1, registry.size());
    }

    @Test
    @DisplayName("The stations of every list stay known")
    void stationsOfEveryListStayKnown() {
        registry.put(station("uuid-1", "Favourite"));
        registry.put(station("uuid-2", "Genre"));

        assertNotNull(registry.get("uuid-1"));
        assertNotNull(registry.get("uuid-2"));
        assertEquals(2, registry.size());
    }

    @Test
    @DisplayName("A station that was never seen is not found")
    void unknownStationIsNotFound() {
        assertNull(registry.get("uuid-1"));
        assertFalse(registry.has("uuid-1"));
        assertNull(registry.get(null));
        assertNull(registry.get(""));
    }

    @Test
    @DisplayName("A station without a uuid is not kept")
    void stationWithoutUuidIsNotKept() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "No uuid";
        registry.put(station);

        assertEquals(0, registry.size());

        registry.putAll(null);
        registry.put((DataRadioStation) null);
        assertEquals(0, registry.size());
    }

    @Test
    @DisplayName("A whole list is kept at once")
    void wholeListIsKeptAtOnce() {
        List<DataRadioStation> stations = new ArrayList<>();
        stations.add(station("uuid-1", "One"));
        stations.add(station("uuid-2", "Two"));

        registry.putAll(stations);

        assertEquals(2, registry.size());
        assertNotNull(registry.get("uuid-2"));
    }

    @Test
    @DisplayName("The registry does not grow without a limit")
    void registryDoesNotGrowWithoutALimit() {
        for (int i = 0; i < AutoStationRegistry.MAX_ENTRIES + 50; i++) {
            registry.put(station("uuid-" + i, "Station " + i));
        }

        assertTrue(registry.size() <= AutoStationRegistry.MAX_ENTRIES,
                "The registry kept " + registry.size() + " stations");
    }

    @Test
    @DisplayName("The station that was used last is kept")
    void stationThatWasUsedLastIsKept() {
        DataRadioStation first = station("uuid-1", "First");
        registry.put(first);

        // Fill the registry up to its limit.
        for (int i = 0; i < AutoStationRegistry.MAX_ENTRIES - 1; i++) {
            registry.put(station("filler-" + i, "Filler " + i));
        }
        assertEquals(AutoStationRegistry.MAX_ENTRIES, registry.size());

        // The first station is used, so it is not the one that is used the
        // least.
        assertNotNull(registry.get("uuid-1"));

        // One more station makes the registry drop the station that was used
        // the least.
        registry.put(station("last", "Last"));

        assertNotNull(registry.get("uuid-1"));
        assertNotNull(registry.get("last"));
        assertNull(registry.get("filler-0"));
        assertEquals(AutoStationRegistry.MAX_ENTRIES, registry.size());
    }
}
