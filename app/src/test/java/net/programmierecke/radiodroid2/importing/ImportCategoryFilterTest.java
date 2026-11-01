package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The categories of the preview of an import.
 *
 * <p>The user narrows the preview down to one category and picks the whole
 * category at once, so the chooser has to name the categories the way the
 * folders of the import name them.</p>
 */
class ImportCategoryFilterTest {

    private static ImportStation station(String name, String group) {
        ImportStation station = new ImportStation();
        station.name = name;
        station.group = group;
        station.streamUrl = "http://example.com/" + name;
        return station;
    }

    private static List<ImportStation> catalogue() {
        return new ArrayList<>(Arrays.asList(
                station("Rock", "Rock"),
                station("Pop", "Pop"),
                station("Jazz", "Rock"),
                station("Without", "")));
    }

    @Test
    void theEntryForAllCategoriesComesFirst() {
        List<String> entries = ImportCategoryFilter.entries(catalogue(), "All categories");

        assertEquals("All categories", entries.get(0));
        assertEquals(3, entries.size());
    }

    @Test
    void theCategoriesComeInTheOrderOfThePlaylist() {
        List<String> names = ImportCategoryFilter.names(catalogue());

        assertEquals(Arrays.asList("Rock", "Pop"), names);
    }

    @Test
    void aStationWithoutAGroupHasNoCategory() {
        List<String> names = ImportCategoryFilter.names(catalogue());

        assertTrue(!names.contains(""));
        assertEquals(2, names.size());
    }

    @Test
    void aCategoryThatIsWrittenInTwoWaysIsOneCategory() {
        List<ImportStation> stations = new ArrayList<>(Arrays.asList(
                station("One", "Top Vote"),
                station("Two", "  Top   Vote ")));

        List<String> names = ImportCategoryFilter.names(stations);

        assertEquals(Arrays.asList("Top Vote"), names);
    }

    @Test
    void theStationsOfACategoryAreFound() {
        List<ImportStation> stations = ImportCategoryFilter.ofCategory(catalogue(), "Rock");

        assertEquals(2, stations.size());
        assertEquals("Rock", stations.get(0).name);
        assertEquals("Jazz", stations.get(1).name);
    }

    @Test
    void theEntryForAllCategoriesHoldsEveryStation() {
        List<ImportStation> stations = ImportCategoryFilter.ofCategory(catalogue(),
                ImportCategoryFilter.ALL_CATEGORIES);

        assertEquals(4, stations.size());
        assertEquals(4, ImportCategoryFilter.count(catalogue(),
                ImportCategoryFilter.ALL_CATEGORIES));
    }

    @Test
    void aStationWithoutACategoryBelongsToTheEntryForAllOfThem() {
        List<ImportStation> stations = ImportCategoryFilter.ofCategory(catalogue(), "Rock");

        assertTrue(!stations.contains(station("Without", "")));
    }

    @Test
    void aCategoryThatIsNotThereHoldsNoStation() {
        assertEquals(0, ImportCategoryFilter.count(catalogue(), "Techno"));
    }
}
