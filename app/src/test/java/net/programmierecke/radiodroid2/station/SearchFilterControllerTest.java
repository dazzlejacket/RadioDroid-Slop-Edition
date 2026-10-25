package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.programmierecke.radiodroid2.database.station.StationFilter;
import net.programmierecke.radiodroid2.database.station.StationSort;

/**
 * The rules of the filters of the search screen.
 */
class SearchFilterControllerTest {

    @Test
    void theDefaultStateHasNoFilter() {
        SearchFilterController controller = new SearchFilterController();

        assertTrue(controller.isEmpty());
        assertNull(controller.getGenre());
        assertNull(controller.getCountry());
        assertNull(controller.getLanguage());
        assertNull(controller.getCodec());
        assertEquals(0, controller.getMinBitrate());
        assertEquals(0, controller.getMaxBitrate());
        assertFalse(controller.isFavouritesOnly());
        assertEquals(StationSort.NAME, controller.getSort());
        assertEquals(0, controller.getActiveFilterCount());
    }

    @Test
    void aFilterCanBeSet() {
        SearchFilterController controller = new SearchFilterController();

        controller.setGenre("Rock");
        controller.setCountry("Germany");
        controller.setLanguage("German");
        controller.setCodec("MP3");
        controller.setMinBitrate(64);
        controller.setMaxBitrate(320);
        controller.setFavouritesOnly(true);
        controller.setSort(StationSort.POPULARITY);

        assertFalse(controller.isEmpty());
        assertEquals("Rock", controller.getGenre());
        assertEquals("Germany", controller.getCountry());
        assertEquals("German", controller.getLanguage());
        assertEquals("MP3", controller.getCodec());
        assertEquals(64, controller.getMinBitrate());
        assertEquals(320, controller.getMaxBitrate());
        assertTrue(controller.isFavouritesOnly());
        assertEquals(StationSort.POPULARITY, controller.getSort());
        assertEquals(6, controller.getActiveFilterCount());
    }

    @Test
    void theFiltersCanBeCleared() {
        SearchFilterController controller = new SearchFilterController();

        controller.setGenre("Rock");
        controller.setCountry("Germany");
        controller.setLanguage("German");
        controller.setCodec("MP3");
        controller.setMinBitrate(64);
        controller.setMaxBitrate(320);
        controller.setFavouritesOnly(true);
        controller.setSort(StationSort.BITRATE);

        controller.clearFilters();

        assertTrue(controller.isEmpty());
        assertNull(controller.getGenre());
        assertNull(controller.getCountry());
        assertNull(controller.getLanguage());
        assertNull(controller.getCodec());
        assertEquals(0, controller.getMinBitrate());
        assertEquals(0, controller.getMaxBitrate());
        assertFalse(controller.isFavouritesOnly());
        assertEquals(0, controller.getActiveFilterCount());
        // The order of the results is no filter, so it stays.
        assertEquals(StationSort.BITRATE, controller.getSort());
    }

    @Test
    void aBitrateThatIsNoNumberIsIgnored() {
        SearchFilterController controller = new SearchFilterController();

        controller.setMinBitrateText("128");
        controller.setMinBitrateText("abc");
        controller.setMaxBitrateText("320");
        controller.setMaxBitrateText("3 2 0");

        assertEquals(128, controller.getMinBitrate());
        assertEquals(320, controller.getMaxBitrate());
    }

    @Test
    void aMinimumThatIsBiggerThanTheMaximumIsSwapped() {
        SearchFilterController controller = new SearchFilterController();

        controller.setBitrateRange("320", "128");

        assertEquals(128, controller.getMinBitrate());
        assertEquals(320, controller.getMaxBitrate());
    }

    @Test
    void aMinimumThatIsBiggerThanTheMaximumIsSwappedWhenItIsSetApart() {
        SearchFilterController controller = new SearchFilterController();

        controller.setMaxBitrate(128);
        controller.setMinBitrate(320);

        assertEquals(128, controller.getMinBitrate());
        assertEquals(320, controller.getMaxBitrate());
    }

    @Test
    void aLimitOfZeroIsNoLimitAndIsNotSwapped() {
        SearchFilterController controller = new SearchFilterController();

        controller.setBitrateRange("320", "0");

        assertEquals(320, controller.getMinBitrate());
        assertEquals(0, controller.getMaxBitrate());
    }

    @Test
    void anEmptyStringMeansNoFilter() {
        SearchFilterController controller = new SearchFilterController();

        controller.setGenre("Rock");
        controller.setCountry("Germany");
        controller.setLanguage("German");
        controller.setCodec("MP3");
        controller.setMinBitrateText("128");
        controller.setMaxBitrateText("320");

        controller.setGenre("");
        controller.setCountry("  ");
        controller.setLanguage(null);
        controller.setCodec("");
        controller.setMinBitrateText("");
        controller.setMaxBitrateText("");

        assertTrue(controller.isEmpty());
        assertNull(controller.getGenre());
        assertNull(controller.getCountry());
        assertNull(controller.getLanguage());
        assertNull(controller.getCodec());
        assertEquals(0, controller.getMinBitrate());
        assertEquals(0, controller.getMaxBitrate());
    }

    @Test
    void theStateBecomesTheFilterOfTheRepository() {
        SearchFilterController controller = new SearchFilterController();

        controller.setGenre("Rock");
        controller.setCountry("Germany");
        controller.setLanguage("German");
        controller.setCodec("MP3");
        controller.setBitrateRange("64", "320");
        controller.setFavouritesOnly(true);

        StationFilter filter = controller.buildFilter();

        assertEquals("Rock", filter.getGenre());
        assertEquals("Germany", filter.getCountry());
        assertEquals("German", filter.getLanguage());
        assertEquals("MP3", filter.getCodec());
        assertEquals(64, filter.getMinBitrate());
        assertEquals(320, filter.getMaxBitrate());
        assertTrue(filter.isFavouritesOnly());
        assertFalse(filter.isEmpty());
    }

    @Test
    void anUnknownOrderFallsBackToTheName() {
        SearchFilterController controller = new SearchFilterController();

        controller.setSort(null);

        assertEquals(StationSort.NAME, controller.getSort());
    }
}
