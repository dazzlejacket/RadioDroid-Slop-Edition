package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The failures and the stop of an import.
 *
 * <p>The user wants to know which stations could not be imported and why, so
 * the summary keeps the name of the station and the reason of the error with
 * it. A stopped import keeps the stations that were written before.</p>
 */
class ImportSummaryFailuresTest {

    @Test
    void aStationWithoutAnErrorHasNoFailure() {
        ImportSummary summary = new ImportSummary.Builder()
                .parsed(3).selected(3).added().added().added()
                .build();

        assertTrue(summary.failures.isEmpty());
        assertEquals(0, summary.failed);
    }

    @Test
    void theFailureKeepsTheNameAndTheReason() {
        ImportSummary summary = new ImportSummary.Builder()
                .parsed(2).selected(2)
                .failed("Radio Rock", "IllegalStateException: the row is gone")
                .build();

        assertEquals(1, summary.failed);
        assertEquals(1, summary.failures.size());
        assertEquals("Radio Rock", summary.failures.get(0).name);
        assertEquals("IllegalStateException: the row is gone", summary.failures.get(0).reason);
    }

    @Test
    void everyStationThatRaisedAnErrorIsCountedAndKept() {
        ImportSummary.Builder builder = new ImportSummary.Builder();
        builder.parsed(3).selected(3);
        builder.failed("One", "reason one");
        builder.failed("Two", "reason two");
        builder.failed("Three", "reason three");

        ImportSummary summary = builder.build();

        assertEquals(3, summary.failed);
        assertEquals(3, summary.failures.size());
        assertEquals("Two", summary.failures.get(1).getName());
    }

    @Test
    void theCounterOfTheFailedStationsWorksWithoutAReason() {
        ImportSummary summary = new ImportSummary.Builder()
                .parsed(1).selected(1).failed()
                .build();

        assertEquals(1, summary.failed);
        assertTrue(summary.failures.isEmpty());
    }

    @Test
    void anImportThatWasNotStoppedIsNotCancelled() {
        ImportSummary summary = new ImportSummary.Builder()
                .parsed(1).selected(1).added()
                .build();

        assertFalse(summary.cancelled);
    }

    @Test
    void aStoppedImportIsMarkedAsCancelled() {
        ImportSummary summary = new ImportSummary.Builder()
                .parsed(10).selected(10).added().added().cancelled()
                .build();

        assertTrue(summary.cancelled);
        assertEquals(2, summary.getImported());
    }

    @Test
    void theStationsThatWereNotReachedAreNotCounted() {
        ImportSummary summary = new ImportSummary.Builder()
                .parsed(10).selected(10).added().added().cancelled()
                .build();

        assertEquals(2, summary.getProcessed());
        assertEquals(10, summary.selected);
    }

    @Test
    void theListOfTheFailuresCannotBeChangedFromOutside() {
        ImportSummary summary = new ImportSummary.Builder()
                .parsed(1).selected(1).failed("One", "reason")
                .build();

        List<ImportSummary.Failure> failures = summary.failures;

        try {
            failures.add(new ImportSummary.Failure("Two", "reason"));
        } catch (UnsupportedOperationException expected) {
            return;
        }
        assertTrue(false, "the list of the failures has to be read only");
    }

    @Test
    void aFailureWithoutANameIsStillAFailure() {
        ImportSummary.Failure failure = new ImportSummary.Failure("", "");

        assertEquals("", failure.getName());
        assertEquals("", failure.getReason());
    }
}
