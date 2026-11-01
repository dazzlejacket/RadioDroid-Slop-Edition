package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The filter of the preview of an import.
 *
 * <p>The user looks for a station by its name, by its category, by its
 * address, by its country and by its language. The text and the category
 * belong together: a station is only shown when it matches both of them.</p>
 */
class ImportStationFilterTest {

    private static ImportStation station(String name, String group, String country,
                                         String language, String url) {
        ImportStation station = new ImportStation();
        station.name = name;
        station.group = group;
        station.country = country;
        station.language = language;
        station.streamUrl = url;
        return station;
    }

    private static List<ImportStation> catalogue() {
        return new ArrayList<>(Arrays.asList(
                station("Radio Rock", "Rock", "Germany", "German", "http://rock.example.com/stream"),
                station("Radio Pop", "Pop", "France", "French", "http://pop.example.com/stream"),
                station("Radio Jazz", "Jazz", "Germany", "English", "http://jazz.example.com/stream")));
    }

    @Test
    void anEmptyTextMatchesEveryStation() {
        assertEquals(3, ImportStationFilter.filter(catalogue(), "", null).size());
        assertEquals(3, ImportStationFilter.filter(catalogue(), "   ", null).size());
        assertEquals(3, ImportStationFilter.filter(catalogue(), null, null).size());
    }

    @Test
    void theTextIsFoundInTheName() {
        List<ImportStation> found = ImportStationFilter.filter(catalogue(), "rock", null);

        assertEquals(1, found.size());
        assertEquals("Radio Rock", found.get(0).name);
    }

    @Test
    void theTextIsFoundInTheGroup() {
        List<ImportStation> found = ImportStationFilter.filter(catalogue(), "jazz", null);

        assertEquals(1, found.size());
        assertEquals("Radio Jazz", found.get(0).name);
    }

    @Test
    void theTextIsFoundInTheAddress() {
        List<ImportStation> found = ImportStationFilter.filter(catalogue(), "pop.example", null);

        assertEquals(1, found.size());
        assertEquals("Radio Pop", found.get(0).name);
    }

    @Test
    void theTextIsFoundInTheCountry() {
        List<ImportStation> found = ImportStationFilter.filter(catalogue(), "france", null);

        assertEquals(1, found.size());
        assertEquals("Radio Pop", found.get(0).name);
    }

    @Test
    void theTextIsFoundInTheLanguage() {
        List<ImportStation> found = ImportStationFilter.filter(catalogue(), "english", null);

        assertEquals(1, found.size());
        assertEquals("Radio Jazz", found.get(0).name);
    }

    @Test
    void theTextDoesNotCareAboutTheCase() {
        List<ImportStation> upper = ImportStationFilter.filter(catalogue(), "GERMANY", null);
        List<ImportStation> lower = ImportStationFilter.filter(catalogue(), "germany", null);

        // Two stations of the catalogue are in Germany.
        assertEquals(2, upper.size());
        assertEquals(lower.size(), upper.size());
        assertEquals("Radio Rock", upper.get(0).name);
        assertEquals("Radio Jazz", upper.get(1).name);
    }

    @Test
    void theTextAndTheCategoryBelongTogether() {
        List<ImportStation> found = ImportStationFilter.filter(catalogue(), "radio", "Rock");

        assertEquals(1, found.size());
        assertEquals("Radio Rock", found.get(0).name);
    }

    @Test
    void aStationOfAnotherCategoryIsNotShown() {
        List<ImportStation> found = ImportStationFilter.filter(catalogue(), "germany", "Pop");

        assertTrue(found.isEmpty());
    }

    @Test
    void theEntryForAllCategoriesShowsEveryStation() {
        List<ImportStation> found = ImportStationFilter.filter(catalogue(), "",
                ImportCategoryFilter.ALL_CATEGORIES);

        assertEquals(3, found.size());
    }

    @Test
    void theNameOfTheCategoryIsTheNameOfTheGroup() {
        ImportStation station = station("Radio", "  Top   Vote ", "", "", "http://example.com");

        assertTrue(ImportStationFilter.matchesCategory(station, "Top Vote"));
        assertFalse(ImportStationFilter.matchesCategory(station, "Top"));
    }
}
