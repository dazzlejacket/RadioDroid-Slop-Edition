package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The counter of a running import.
 *
 * <p>The screen shows how far the import has come, and the user wants to know
 * how many of the picked stations are already written.</p>
 */
class ImportProgressTest {

    @Test
    void theCounterStartsAtZero() {
        ImportProgress progress = new ImportProgress(10, null);

        assertEquals(0, progress.getDone());
        assertEquals(10, progress.getTotal());
        assertFalse(progress.isComplete());
    }

    @Test
    void everyStationCountsOne() {
        ImportProgress progress = new ImportProgress(3, null);

        progress.stationDone();
        progress.stationDone();

        assertEquals(2, progress.getDone());
    }

    @Test
    void theImportIsCompleteWhenEveryStationIsDone() {
        ImportProgress progress = new ImportProgress(2, null);

        progress.stationDone();
        progress.stationDone();

        assertTrue(progress.isComplete());
    }

    @Test
    void theListenerIsToldAboutEveryStation() {
        List<String> told = new ArrayList<>();
        ImportProgress progress = new ImportProgress(3, (done, total) ->
                told.add(done + "/" + total));

        progress.stationDone();
        progress.stationDone();

        assertEquals(2, told.size());
        assertEquals("1/3", told.get(0));
        assertEquals("2/3", told.get(1));
    }

    @Test
    void anImportWithoutStationsIsCompleteAtOnce() {
        ImportProgress progress = new ImportProgress(0, null);

        assertTrue(progress.isComplete());
        assertEquals(0, progress.getTotal());
    }
}
