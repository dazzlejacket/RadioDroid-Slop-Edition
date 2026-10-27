package net.programmierecke.radiodroid2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The undo of the removal of the favourites.
 *
 * <p>The tests check the rules of the way the stations go back into the list:
 * every station goes back to the place it had, and a station that the user
 * has made a favourite again in the meantime stays where it is.</p>
 *
 * <p>The class only moves the favourites around in the list of the user. It
 * never touches the database of the app, so a station that was imported from
 * a playlist goes back into the list of the favourites, while its row in the
 * database and its folder stay untouched.</p>
 */
class FavouritesUndoTest {

    @Test
    void theRemovalOfAnEmptyListHasNothingToPutBack() {
        FavouritesUndo undo = FavouritesUndo.of(Collections.emptyList());

        assertTrue(undo.isEmpty());
        assertEquals(0, undo.size());
        assertTrue(undo.planFor(Collections.emptyList()).isEmpty());
    }

    @Test
    void everyStationGoesBackToItsPlace() {
        DataRadioStation first = station("first");
        DataRadioStation second = station("second");
        DataRadioStation third = station("third");

        FavouritesUndo undo = FavouritesUndo.of(Arrays.asList(first, second, third));
        List<FavouritesUndo.Entry> plan = undo.planFor(Collections.emptyList());

        assertEquals(3, plan.size());
        assertEquals(0, plan.get(0).getPosition());
        assertEquals(1, plan.get(1).getPosition());
        assertEquals(2, plan.get(2).getPosition());
    }

    @Test
    void theStationsKeepTheirOrder() {
        DataRadioStation first = station("first");
        DataRadioStation second = station("second");
        DataRadioStation third = station("third");

        FavouritesUndo undo = FavouritesUndo.of(Arrays.asList(first, second, third));
        List<FavouritesUndo.Entry> plan = undo.planFor(Collections.emptyList());

        assertSame(first, plan.get(0).getStation());
        assertSame(second, plan.get(1).getStation());
        assertSame(third, plan.get(2).getStation());
    }

    @Test
    void aStationThatIsAFavouriteAgainIsNotPutBackTwice() {
        DataRadioStation first = station("first");
        DataRadioStation second = station("second");
        DataRadioStation third = station("third");

        FavouritesUndo undo = FavouritesUndo.of(Arrays.asList(first, second, third));

        // The user has made the second station a favourite again after the
        // removal, so it is in the list already.
        List<DataRadioStation> current = new ArrayList<>();
        current.add(second);

        List<FavouritesUndo.Entry> plan = undo.planFor(current);

        assertEquals(2, plan.size());
        assertSame(first, plan.get(0).getStation());
        assertSame(third, plan.get(1).getStation());
        assertEquals(0, plan.get(0).getPosition());
        assertEquals(2, plan.get(1).getPosition());
    }

    @Test
    void aStationThatIsStillAFavouriteIsNotPutBack() {
        DataRadioStation first = station("first");

        FavouritesUndo undo = FavouritesUndo.of(Arrays.asList(first));

        List<DataRadioStation> current = new ArrayList<>();
        current.add(first);

        assertTrue(undo.planFor(current).isEmpty());
    }

    @Test
    void aStationWithoutAnIdentifierGoesBackAsWell() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "Station without an identifier";

        FavouritesUndo undo = FavouritesUndo.of(Collections.singletonList(station));
        List<FavouritesUndo.Entry> plan = undo.planFor(Collections.emptyList());

        assertEquals(1, plan.size());
        assertSame(station, plan.get(0).getStation());
    }

    @Test
    void anImportedStationGoesBackIntoTheList() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "Imported station";
        station.StreamUrl = "http://example.com/stream";
        station.StationUuid = DataRadioStation.deriveImportedUuid(station.StreamUrl);

        FavouritesUndo undo = FavouritesUndo.of(Collections.singletonList(station));
        List<FavouritesUndo.Entry> plan = undo.planFor(Collections.emptyList());

        // The imported station is an ordinary favourite for the list, so it
        // goes back like every other one.
        assertEquals(1, plan.size());
        assertSame(station, plan.get(0).getStation());
        assertEquals(0, plan.get(0).getPosition());
    }

    @Test
    void theRemovedStationsAreHeld() {
        DataRadioStation first = station("first");
        DataRadioStation second = station("second");

        FavouritesUndo undo = FavouritesUndo.of(Arrays.asList(first, second));

        assertFalse(undo.isEmpty());
        assertEquals(2, undo.size());
        assertEquals(Arrays.asList(first, second), undo.getStations());
    }

    @Test
    void theListOfTheRemovedStationsCanNotBeChanged() {
        FavouritesUndo undo = FavouritesUndo.of(Collections.singletonList(station("first")));

        assertThrows(UnsupportedOperationException.class, () -> undo.getStations().add(station("second")));
    }

    @Test
    void theRemovalDoesNotChangeTheListItWasMadeFrom() {
        List<DataRadioStation> removed = new ArrayList<>();
        removed.add(station("first"));

        FavouritesUndo undo = FavouritesUndo.of(removed);
        removed.clear();

        assertEquals(1, undo.size());
    }

    private DataRadioStation station(String name) {
        DataRadioStation station = new DataRadioStation();
        station.Name = name;
        station.StationUuid = "uuid-" + name;
        return station;
    }
}
