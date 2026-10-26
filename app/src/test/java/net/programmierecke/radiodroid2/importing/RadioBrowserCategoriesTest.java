package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

/**
 * The import of the top categories of the radio browser.
 *
 * <p>The stations of the categories become stations of an import, and every
 * one of them gets the name of its category as its group, so that the
 * import puts it into the folder of that category.</p>
 */
class RadioBrowserCategoriesTest {

    @Test
    void theCategoriesAreTheOnesOfTheTabs() {
        assertEquals(ImportCategories.TOP_VOTE, RadioBrowserCategories.CATEGORIES.get(0).name);
        assertEquals(ImportCategories.CHANGED_LATELY, RadioBrowserCategories.CATEGORIES.get(1).name);
        assertEquals(ImportCategories.TOP_CLICK, RadioBrowserCategories.CATEGORIES.get(2).name);
        assertEquals(ImportCategories.CURRENTLY_HEARD, RadioBrowserCategories.CATEGORIES.get(3).name);
    }

    @Test
    void everyCategoryHasItsOwnList() {
        assertEquals("json/stations/topvote/100", RadioBrowserCategories.CATEGORIES.get(0).path);
        assertEquals("json/stations/lastchange/100", RadioBrowserCategories.CATEGORIES.get(1).path);
        assertEquals("json/stations/topclick/100", RadioBrowserCategories.CATEGORIES.get(2).path);
        assertEquals("json/stations/lastclick/100", RadioBrowserCategories.CATEGORIES.get(3).path);
    }

    @Test
    void aStationGetsTheNameOfItsCategory() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "Sirius One";
        station.StreamUrl = "http://example.com/stream";
        station.StationUuid = "uuid-1";
        station.TagsAll = "pop";

        List<ImportStation> stations = RadioBrowserCategories.toImportStations(
                Collections.singletonList(station), ImportCategories.TOP_VOTE);

        assertEquals(1, stations.size());
        assertEquals(ImportCategories.TOP_VOTE, stations.get(0).group);
        assertEquals("Sirius One", stations.get(0).name);
        assertEquals("http://example.com/stream", stations.get(0).streamUrl);
        assertEquals("uuid-1", stations.get(0).stationUuid);
    }

    @Test
    void aStationWithoutAnAddressIsNotImported() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "Without An Address";

        List<ImportStation> stations = RadioBrowserCategories.toImportStations(
                Collections.singletonList(station), ImportCategories.TOP_VOTE);

        assertTrue(stations.isEmpty());
    }

    @Test
    void aStationWithoutGenresHasNoGenres() {
        DataRadioStation station = new DataRadioStation();
        station.Name = "Without Genres";
        station.StreamUrl = "http://example.com/stream";

        List<ImportStation> stations = RadioBrowserCategories.toImportStations(
                Collections.singletonList(station), ImportCategories.TOP_CLICK);

        assertEquals(1, stations.size());
        assertEquals("", stations.get(0).tags);
    }
}
