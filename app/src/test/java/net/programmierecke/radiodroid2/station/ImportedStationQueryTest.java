package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.database.station.StationFilter;
import net.programmierecke.radiodroid2.database.station.StationQueryBuilder;
import net.programmierecke.radiodroid2.database.station.StationSort;

import org.junit.jupiter.api.Test;

/**
 * The rules of the list with the imported stations.
 *
 * <p>The screen of the phone and the browse tree of the car show the same
 * list, so both of them use the query of this test.</p>
 */
class ImportedStationQueryTest {

    @Test
    void theQueryAsksForTheImportedStations() {
        StationFilter filter = ImportedStationQuery.buildFilter();

        assertTrue(filter.isImportedOnly());
        assertFalse(filter.isEmpty());
    }

    @Test
    void theQueryDoesNotNarrowTheListDownAnyFurther() {
        StationFilter filter = ImportedStationQuery.buildFilter();

        assertNull(filter.getGenre());
        assertNull(filter.getCountry());
        assertNull(filter.getLanguage());
        assertNull(filter.getCodec());
        assertNull(filter.getFolderId());
        assertEquals(0, filter.getMinBitrate());
        assertEquals(0, filter.getMaxBitrate());
        assertFalse(filter.isFavouritesOnly());
    }

    @Test
    void theDatabaseOnlyKeepsTheImportedStations() {
        String where = StationQueryBuilder.buildWhereClause(ImportedStationQuery.buildFilter());

        assertEquals("imported = 1", where);
    }

    @Test
    void theFavouritesOfTheUserComeFirst() {
        assertEquals(StationSort.FAVORITES, ImportedStationQuery.getSort());
    }

    @Test
    void theListHasALimit() {
        assertTrue(ImportedStationQuery.LIMIT > 0);
    }
}
