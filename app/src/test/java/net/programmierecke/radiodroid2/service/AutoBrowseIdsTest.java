package net.programmierecke.radiodroid2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for the identifiers of the browse tree of the car.
 *
 * <p>The identifiers are what the car sends back for every node that the user
 * opens and for every station that the user taps. A collision between them
 * means that the car plays the wrong station, or nothing at all.</p>
 */
class AutoBrowseIdsTest {

    @Test
    @DisplayName("A station carries its uuid")
    void stationCarriesItsUuid() {
        String mediaId = AutoBrowseIds.station("96a3d7c1-1234-4a5b-8c9d-000000000001");

        assertEquals("96a3d7c1-1234-4a5b-8c9d-000000000001", AutoBrowseIds.stationUuid(mediaId));
        assertTrue(AutoBrowseIds.isStation(mediaId));
    }

    @Test
    @DisplayName("The station of a list is not the station of another list")
    void stationOfAListIsUnique() {
        String favourite = AutoBrowseIds.station("uuid-1");
        String genre = AutoBrowseIds.station("uuid-2");

        assertFalse(favourite.equals(genre));
        assertEquals("uuid-1", AutoBrowseIds.stationUuid(favourite));
        assertEquals("uuid-2", AutoBrowseIds.stationUuid(genre));
    }

    @Test
    @DisplayName("A node of the tree is not a station")
    void nodeIsNotAStation() {
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.ROOT));
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.FAVORITES));
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.HISTORY));
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.RECENT));
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.TOP));
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.GENRES));
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.FOLDERS));
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.genre("Rock")));
        assertNull(AutoBrowseIds.stationUuid(AutoBrowseIds.folder("folder-1")));
        assertNull(AutoBrowseIds.stationUuid(null));
    }

    @Test
    @DisplayName("The station of an older version of the app is still understood")
    void legacyStationIsStillUnderstood() {
        assertEquals("uuid-1", AutoBrowseIds.stationUuid(AutoBrowseIds.HISTORY + "|uuid-1"));
    }

    @Test
    @DisplayName("The first page of a list is the list itself")
    void firstPageIsTheList() {
        String base = AutoBrowseIds.genre("Rock");

        assertEquals(base, AutoBrowseIds.page(base, 0));
        assertEquals(0, AutoBrowseIds.pageOf(base));
        assertEquals(base, AutoBrowseIds.baseOf(base));
    }

    @Test
    @DisplayName("A page knows the list that it belongs to")
    void pageKnowsItsList() {
        String base = AutoBrowseIds.genre("Rock");
        String page = AutoBrowseIds.page(base, 2);

        assertEquals(2, AutoBrowseIds.pageOf(page));
        assertEquals(base, AutoBrowseIds.baseOf(page));
        assertEquals("Rock", AutoBrowseIds.genreName(page));
    }

    @Test
    @DisplayName("The pages of the top list are told apart as well")
    void topListHasPages() {
        String page = AutoBrowseIds.page(AutoBrowseIds.TOP, 3);

        assertEquals(3, AutoBrowseIds.pageOf(page));
        assertEquals(AutoBrowseIds.TOP, AutoBrowseIds.baseOf(page));
    }

    @Test
    @DisplayName("A genre whose name looks like a page is still a genre")
    void genreThatLooksLikeAPage() {
        String base = AutoBrowseIds.genre("p1");

        assertEquals(0, AutoBrowseIds.pageOf(base));
        assertEquals("p1", AutoBrowseIds.genreName(base));
    }

    @Test
    @DisplayName("A genre with a separator in its name stays one genre")
    void genreWithSeparator() {
        String base = AutoBrowseIds.genre("Jazz|Bebop");

        assertEquals("Jazz|Bebop", AutoBrowseIds.genreName(base));
        assertEquals("Jazz|Bebop", AutoBrowseIds.genreName(AutoBrowseIds.page(base, 1)));
        assertNull(AutoBrowseIds.stationUuid(base));
    }

    @Test
    @DisplayName("A folder keeps its id")
    void folderKeepsItsId() {
        String mediaId = AutoBrowseIds.folder("folder 42|with|separators");

        assertEquals("folder 42|with|separators", AutoBrowseIds.folderId(mediaId));
        assertNull(AutoBrowseIds.folderId(AutoBrowseIds.ROOT));
    }

    @Test
    @DisplayName("A more node leads to the next page")
    void moreNodeLeadsToTheNextPage() {
        String nextPage = AutoBrowseIds.page(AutoBrowseIds.genre("Rock"), 1);
        String more = AutoBrowseIds.more(nextPage);

        assertEquals(nextPage, AutoBrowseIds.moreTarget(more));
        assertNull(AutoBrowseIds.moreTarget(AutoBrowseIds.ROOT));
        assertNull(AutoBrowseIds.moreTarget(null));
    }

    @Test
    @DisplayName("An encoded name survives the round trip")
    void encodedNameSurvivesTheRoundTrip() {
        for (String name : new String[]{"Rock", "Jazz & Blues", "80er", "Ünïcode", "a+b c"}) {
            assertEquals(name, AutoBrowseIds.decode(AutoBrowseIds.encode(name)));
        }
    }
}
