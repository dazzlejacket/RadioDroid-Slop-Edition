package net.programmierecke.radiodroid2.database.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The SQL that the station queries are built from.
 */
class StationQueryBuilderTest {

    @Test
    void aFilterWithoutAnyConditionHasNoWhereClause() {
        StationFilter filter = new StationFilter();

        assertTrue(filter.isEmpty());
        assertEquals("", StationQueryBuilder.buildWhereClause(filter));
        assertTrue(StationQueryBuilder.buildArguments(filter).isEmpty());
    }

    @Test
    void theConditionsAreCombinedWithAnd() {
        StationFilter filter = new StationFilter();
        filter.setCountry("Germany");
        filter.setLanguage("german");

        assertEquals("country = ? AND language = ?", StationQueryBuilder.buildWhereClause(filter));
    }

    @Test
    void theValuesAreBindArgumentsAndNotSqlText() {
        StationFilter filter = new StationFilter();
        filter.setCountry("Germany");

        List<Object> args = StationQueryBuilder.buildArguments(filter);

        assertEquals(1, args.size());
        assertEquals("Germany", args.get(0));
    }

    @Test
    void theGenreIsMatchedAgainstTheWholeTagList() {
        StationFilter filter = new StationFilter();
        filter.setGenre("pop");

        assertEquals("(',' || tags || ',') LIKE ?", StationQueryBuilder.buildWhereClause(filter));
        assertEquals("%,pop,%", StationQueryBuilder.buildArguments(filter).get(0));
    }

    @Test
    void theBitrateLimitsBecomeTwoConditions() {
        StationFilter filter = new StationFilter();
        filter.setMinBitrate(64);
        filter.setMaxBitrate(320);

        assertEquals("bitrate >= ? AND bitrate <= ?", StationQueryBuilder.buildWhereClause(filter));
        assertEquals(2, StationQueryBuilder.buildArguments(filter).size());
    }

    @Test
    void aFavouriteFilterHasNoArgument() {
        StationFilter filter = new StationFilter();
        filter.setFavouritesOnly(true);

        assertEquals("favourite = 1", StationQueryBuilder.buildWhereClause(filter));
        assertTrue(StationQueryBuilder.buildArguments(filter).isEmpty());
    }

    /**
     * The imported stations are marked with a flag in the database, so the
     * filter has no bind argument either.
     */
    @Test
    void anImportedFilterHasNoArgument() {
        StationFilter filter = new StationFilter();
        filter.setImportedOnly(true);

        assertEquals("imported = 1", StationQueryBuilder.buildWhereClause(filter));
        assertTrue(StationQueryBuilder.buildArguments(filter).isEmpty());
    }

    @Test
    void theImportedFilterIsNotAnEmptyFilter() {
        StationFilter filter = new StationFilter();
        filter.setImportedOnly(true);

        assertFalse(filter.isEmpty());
    }

    @Test
    void aCopyKeepsTheImportedFilter() {
        StationFilter filter = new StationFilter();
        filter.setImportedOnly(true);

        StationFilter copy = filter.copy();

        assertTrue(copy.isImportedOnly());
    }

    @Test
    void anEmptyValueIsTheSameAsNoFilter() {
        StationFilter filter = new StationFilter();
        filter.setCountry("   ");

        assertNull(filter.getCountry());
        assertTrue(filter.isEmpty());
    }

    @Test
    void theOrderIsAlwaysPartOfTheStatement() {
        StationFilter filter = new StationFilter();
        filter.setCountry("Germany");

        String sql = StationQueryBuilder.buildQuery(filter, StationSort.POPULARITY, 10);

        assertTrue(sql.startsWith("SELECT * FROM stations WHERE country = ?"));
        assertTrue(sql.contains("ORDER BY clickCount DESC"));
        assertTrue(sql.endsWith("LIMIT 10"));
    }

    @Test
    void aStatementWithoutALimitHasNoLimitClause() {
        String sql = StationQueryBuilder.buildQuery(new StationFilter(), StationSort.NAME, 0);

        assertTrue(sql.equals("SELECT * FROM stations ORDER BY name ASC"));
    }

    @Test
    void theOrderIsReadFromItsKey() {
        assertEquals(StationSort.RECENT, StationSort.fromKey("recent"));
        assertEquals(StationSort.FAVORITES, StationSort.fromKey("favorites"));
        assertEquals(StationSort.NAME, StationSort.fromKey("something else"));
        assertEquals(StationSort.NAME, StationSort.fromKey(null));
    }

    @Test
    void aSearchTermIsQuoted() {
        assertEquals("\"radio\"", StationQueryBuilder.buildMatchExpression("radio"));
    }

    /**
     * The words of a search term are joined by a space and not by the word
     * "AND": FTS4 has no AND operator, the word "AND" would be searched for
     * like any other word and a search with two words would never find
     * anything.
     */
    @Test
    void theWordsOfASearchTermAreJoinedByASpace() {
        assertEquals("\"radio\" \"station\"", StationQueryBuilder.buildMatchExpression("radio station"));
    }

    @Test
    void anOperatorInTheSearchTermIsQuoted() {
        assertEquals("\"a:b\"", StationQueryBuilder.buildMatchExpression("a:b"));
        assertEquals("\"a*b\"", StationQueryBuilder.buildMatchExpression("a*b"));
    }

    /**
     * FTS4 only knows a prefix for a bareword, so the star belongs to the
     * word and not to the quotes around it.
     */
    @Test
    void aTrailingStarKeepsThePrefixSearch() {
        assertEquals("radio*", StationQueryBuilder.buildMatchExpression("radio*"));
        assertEquals("\"radio\" station*", StationQueryBuilder.buildMatchExpression("radio station*"));
    }

    /**
     * A word that has no characters a bareword may hold is searched for
     * exactly, so that it cannot break the match expression.
     */
    @Test
    void aWordThatCannotBeABarewordIsQuoted() {
        assertEquals("\"++\"", StationQueryBuilder.buildMatchExpression("++*"));
        assertEquals("\"a:b\"", StationQueryBuilder.buildMatchExpression("a:b*"));
    }

    @Test
    void anEmptySearchTermHasNoMatchExpression() {
        assertNull(StationQueryBuilder.buildMatchExpression(""));
        assertNull(StationQueryBuilder.buildMatchExpression("   "));
        assertNull(StationQueryBuilder.buildMatchExpression(null));
    }

    @Test
    void theSearchStatementJoinsTheIndex() {
        String sql = StationQueryBuilder.buildSearchQuery(StationSort.NAME, 25);

        assertTrue(sql.contains("JOIN station_fts ON stations.id = station_fts.rowid"));
        assertTrue(sql.contains("station_fts MATCH ?"));
        assertTrue(sql.endsWith("LIMIT 25"));
    }

    /**
     * The global search must not hide the imported stations. They live in the
     * same table as every other station, so the search finds them like every
     * other station.
     */
    @Test
    void theSearchStatementDoesNotHideTheImportedStations() {
        String sql = StationQueryBuilder.buildSearchQuery(StationSort.NAME, 25);

        assertFalse(sql.contains("imported"),
                "the search must find the imported stations as well");
    }
}
