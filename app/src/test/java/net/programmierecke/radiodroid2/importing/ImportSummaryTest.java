package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The numbers of an import.
 *
 * <p>The numbers tell the user what really happened in the database, so they
 * have to add up and they must not change once the import is over.</p>
 */
class ImportSummaryTest {

    @Test
    void everyNumberIsKept() {
        ImportSummary summary = new ImportSummary(177, 175, 170, 3, 1, 1, 0);

        assertEquals(177, summary.parsed);
        assertEquals(175, summary.selected);
        assertEquals(170, summary.added);
        assertEquals(3, summary.updated);
        assertEquals(1, summary.existing);
        assertEquals(1, summary.skipped);
        assertEquals(0, summary.failed);
    }

    @Test
    void thePickedStationsAreAllAccountedFor() {
        ImportSummary.Builder builder = new ImportSummary.Builder();
        builder.parsed(10).selected(8);
        builder.added();
        builder.added();
        builder.added();
        builder.updated();
        builder.updated();
        builder.existing();
        builder.skipped();
        builder.failed();

        ImportSummary summary = builder.build();

        assertEquals(summary.selected,
                summary.added + summary.updated + summary.existing + summary.skipped + summary.failed);
    }

    @Test
    void theSummaryDoesNotChangeWhenTheImportGoesOn() {
        ImportSummary.Builder builder = new ImportSummary.Builder();
        builder.parsed(3).selected(3).added();

        ImportSummary summary = builder.build();

        builder.added();
        builder.selected(5);
        builder.failed();

        assertEquals(1, summary.added);
        assertEquals(3, summary.selected);
        assertEquals(0, summary.failed);
    }

    @Test
    void theNumberOfImportedStationsIsTheNumberOfNewAndChangedOnes() {
        ImportSummary summary = new ImportSummary(10, 8, 5, 2, 1, 0, 0);

        assertEquals(7, summary.getImported());
        assertEquals(0, summary.getNotImported());
        assertTrue(summary.hasChanges());
    }

    @Test
    void theStationsThatWereNotWrittenAreCounted() {
        ImportSummary summary = new ImportSummary(10, 8, 5, 2, 0, 1, 0);

        assertEquals(7, summary.getImported());
        assertEquals(1, summary.getNotImported());
    }

    @Test
    void anImportThatChangedNothingIsNotAChange() {
        ImportSummary summary = new ImportSummary(177, 177, 0, 0, 177, 0, 0);

        assertFalse(summary.hasChanges());
        assertEquals(0, summary.getImported());
    }

    @Test
    void theTextHoldsTheNumbers() {
        ImportSummary summary = new ImportSummary(177, 175, 170, 3, 1, 1, 0);

        String text = summary.format("{parsed} read, {selected} picked, {added} added, {updated} updated, "
                + "{existing} unchanged, {skipped} skipped, {failed} failed");

        assertEquals("177 read, 175 picked, 170 added, 3 updated, 1 unchanged, 1 skipped, 0 failed", text);
    }

    @Test
    void aTextWithoutPlaceholdersStaysAsItIs() {
        ImportSummary summary = new ImportSummary(1, 1, 1, 0, 0, 0, 0);

        assertEquals("The import is done.", summary.format("The import is done."));
    }

    @Test
    void twoSummariesWithTheSameNumbersAreTheSame() {
        ImportSummary one = new ImportSummary(10, 8, 5, 2, 1, 0, 0);
        ImportSummary other = new ImportSummary(10, 8, 5, 2, 1, 0, 0);
        ImportSummary different = new ImportSummary(10, 8, 4, 2, 1, 1, 0);

        assertEquals(one, other);
        assertEquals(one.hashCode(), other.hashCode());
        assertNotEquals(one, different);
    }

    @Test
    void theNameOfTheOperationIsKept() {
        ImportSummary summary = new ImportSummary.Builder()
                .parsed(10)
                .selected(8)
                .operationId("i1234")
                .build();

        assertEquals("i1234", summary.operationId);
    }

    @Test
    void theNameOfTheOperationIsEmptyWhenThereIsNone() {
        ImportSummary summary = new ImportSummary(1, 1, 1, 0, 0, 0, 0);

        assertEquals("", summary.operationId);
    }

    @Test
    void twoImportsHaveDifferentNames() {
        String one = ImportSummary.newOperationId();
        String other = ImportSummary.newOperationId();

        assertNotEquals("", one);
        assertNotEquals(one, other);
    }
}
