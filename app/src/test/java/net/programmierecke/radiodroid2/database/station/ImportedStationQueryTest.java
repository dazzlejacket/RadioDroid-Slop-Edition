package net.programmierecke.radiodroid2.database.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The SQL that finds the imported stations of the local database.
 *
 * <p>The stations of a playlist live in the local database only. The global
 * search of the app asks the radio browser as well, and the stations of the
 * local database have to be found there with the same rule that the radio
 * browser uses for its own stations.</p>
 */
class ImportedStationQueryTest {

    @Test
    void theSearchLooksAtImportedAndManuallyAddedFavouriteStations() {
        String sql = StationQueryBuilder.buildImportedQuery(ImportedSearchField.NAME, 50);

        assertTrue(sql.contains("imported = 1"));
        assertTrue(sql.contains("favourite = 1"));
        assertTrue(sql.contains("LOWER(name) LIKE ?"));
        assertTrue(sql.endsWith("LIMIT 50"));
    }

    @Test
    void theNameIsSearchedLikeTheRadioBrowserSearchesIt() {
        assertEquals("%grateful%", StationQueryBuilder.buildImportedPattern(
                ImportedSearchField.NAME, "grateful"));
    }

    @Test
    void theCountryCodeIsSearchedExactly() {
        String sql = StationQueryBuilder.buildImportedQuery(ImportedSearchField.COUNTRY_CODE, 0);

        assertTrue(sql.contains("LOWER(countryCode) = ?"));
        assertEquals("de", StationQueryBuilder.buildImportedPattern(
                ImportedSearchField.COUNTRY_CODE, "DE"));
    }

    @Test
    void theLanguageIsSearchedExactly() {
        String sql = StationQueryBuilder.buildImportedQuery(ImportedSearchField.LANGUAGE, 0);

        assertTrue(sql.contains("LOWER(language) = ?"));
        assertEquals("german", StationQueryBuilder.buildImportedPattern(
                ImportedSearchField.LANGUAGE, "German"));
    }

    @Test
    void theGenresAreSearchedAsAWholeList() {
        String sql = StationQueryBuilder.buildImportedQuery(ImportedSearchField.TAGS, 0);

        assertTrue(sql.contains("(',' || LOWER(tags) || ',') LIKE ?"));
        assertEquals("%,rock,%", StationQueryBuilder.buildImportedPattern(
                ImportedSearchField.TAGS, "Rock"));
    }

    @Test
    void aWildcardInTheTermIsSearchedForLiterally() {
        assertEquals("%100\\%%", StationQueryBuilder.buildImportedPattern(
                ImportedSearchField.NAME, "100%"));
        assertEquals("%a\\_b%", StationQueryBuilder.buildImportedPattern(
                ImportedSearchField.NAME, "a_b"));
    }

    @Test
    void aBackslashInTheTermIsEscapedAsWell() {
        assertEquals("%a\\\\b%", StationQueryBuilder.buildImportedPattern(
                ImportedSearchField.NAME, "a\\b"));
    }

    @Test
    void anEmptyTermSearchesForNothing() {
        assertEquals("", StationQueryBuilder.buildImportedPattern(ImportedSearchField.NAME, ""));
        assertEquals("", StationQueryBuilder.buildImportedPattern(ImportedSearchField.NAME, null));
    }

    @Test
    void aSearchWithoutALimitHasNoLimit() {
        String sql = StationQueryBuilder.buildImportedQuery(ImportedSearchField.NAME, 0);

        assertFalse(sql.contains("LIMIT"));
    }
}
