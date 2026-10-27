package net.programmierecke.radiodroid2.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The merge of the stations of the radio browser and the imported stations.
 *
 * <p>The radio browser does not know the stations of a playlist, so a search
 * has to ask the local database as well and has to put the two lists
 * together. A station that is in both lists must be shown only once, but it
 * has to keep the channel of the playlist, so that the lookup of the song of
 * a SiriusXM channel still works.</p>
 */
class ImportedStationMergeTest {

    private static DataRadioStation station(String name, String uuid, String streamUrl) {
        DataRadioStation station = new DataRadioStation();
        station.Name = name;
        station.StationUuid = uuid;
        station.StreamUrl = streamUrl;
        return station;
    }

    @Test
    void theStationsOfTheRadioBrowserKeepTheirOrder() {
        List<DataRadioStation> remote = Arrays.asList(
                station("BBC Radio 4", "uuid-1", "http://example.com/1"),
                station("BBC Radio 6", "uuid-2", "http://example.com/2"));

        List<DataRadioStation> merged = ImportedStationMerge.merge(remote, Collections.emptyList());

        assertEquals(2, merged.size());
        assertEquals("BBC Radio 4", merged.get(0).Name);
        assertEquals("BBC Radio 6", merged.get(1).Name);
    }

    @Test
    void theImportedStationsAreAddedBehindTheRadioBrowser() {
        List<DataRadioStation> remote = Collections.singletonList(
                station("BBC Radio 4", "uuid-1", "http://example.com/1"));
        List<DataRadioStation> imported = Collections.singletonList(
                station("Grateful Dead", "uuid-x", "http://example.com/x"));

        List<DataRadioStation> merged = ImportedStationMerge.merge(remote, imported);

        assertEquals(2, merged.size());
        assertEquals("BBC Radio 4", merged.get(0).Name);
        assertEquals("Grateful Dead", merged.get(1).Name);
    }

    @Test
    void aStationThatIsInBothListsIsShownOnlyOnce() {
        DataRadioStation fromBrowser = station("Grateful Dead", "uuid-1", "http://example.com/1");
        DataRadioStation imported = station("Grateful Dead", "uuid-1", "http://example.com/1");

        List<DataRadioStation> merged = ImportedStationMerge.merge(
                Collections.singletonList(fromBrowser), Collections.singletonList(imported));

        assertEquals(1, merged.size());
        assertSame(fromBrowser, merged.get(0));
    }

    @Test
    void aStationIsRecognisedByItsAddressEvenWhenTheUuidIsDifferent() {
        // A station that was imported before its uuid was built from its
        // address carries a different uuid than the radio browser knows.
        DataRadioStation fromBrowser = station("Grateful Dead", "uuid-1", "http://example.com/1");
        DataRadioStation imported = station("Grateful Dead", "uuid-2", "http://example.com/1");

        List<DataRadioStation> merged = ImportedStationMerge.merge(
                Collections.singletonList(fromBrowser), Collections.singletonList(imported));

        assertEquals(1, merged.size());
    }

    @Test
    void theChannelOfThePlaylistSurvivesOnTheStationOfTheRadioBrowser() {
        DataRadioStation fromBrowser = station("Grateful Dead", "uuid-1", "http://example.com/1");
        DataRadioStation imported = station("Grateful Dead", "uuid-1", "http://example.com/1");
        imported.XmPlaylistChannelId = "sxm.gratefuldead";
        imported.XmPlaylistChannelNumber = "42";
        imported.XtreamStreamId = "4711";

        List<DataRadioStation> merged = ImportedStationMerge.merge(
                Collections.singletonList(fromBrowser), Collections.singletonList(imported));

        assertEquals(1, merged.size());
        assertEquals("sxm.gratefuldead", merged.get(0).XmPlaylistChannelId);
        assertEquals("42", merged.get(0).XmPlaylistChannelNumber);
        assertEquals("4711", merged.get(0).XtreamStreamId);
    }

    @Test
    void theChannelOfTheRadioBrowserIsNotThrownAway() {
        DataRadioStation fromBrowser = station("Grateful Dead", "uuid-1", "http://example.com/1");
        fromBrowser.XmPlaylistChannelId = "sxm.frombrowser";
        DataRadioStation imported = station("Grateful Dead", "uuid-1", "http://example.com/1");
        imported.XmPlaylistChannelId = "sxm.fromplaylist";

        List<DataRadioStation> merged = ImportedStationMerge.merge(
                Collections.singletonList(fromBrowser), Collections.singletonList(imported));

        assertEquals("sxm.frombrowser", merged.get(0).XmPlaylistChannelId);
    }

    @Test
    void theListOfTheRadioBrowserIsNotChanged() {
        List<DataRadioStation> remote = new ArrayList<>(Collections.singletonList(
                station("BBC Radio 4", "uuid-1", "http://example.com/1")));
        List<DataRadioStation> imported = Collections.singletonList(
                station("Grateful Dead", "uuid-x", "http://example.com/x"));

        ImportedStationMerge.merge(remote, imported);

        assertEquals(1, remote.size());
    }

    @Test
    void aSearchWithoutAnImportedStationGivesTheStationsOfTheRadioBrowser() {
        List<DataRadioStation> remote = Collections.singletonList(
                station("BBC Radio 4", "uuid-1", "http://example.com/1"));

        List<DataRadioStation> merged = ImportedStationMerge.merge(remote, null);

        assertEquals(1, merged.size());
    }

    @Test
    void anImportedStationIsFoundEvenWhenTheRadioBrowserKnowsNothing() {
        List<DataRadioStation> imported = Collections.singletonList(
                station("Grateful Dead", "uuid-x", "http://example.com/x"));

        List<DataRadioStation> merged = ImportedStationMerge.merge(Collections.emptyList(), imported);

        assertEquals(1, merged.size());
        assertEquals("Grateful Dead", merged.get(0).Name);
        assertTrue(merged.get(0).Name.contains("Grateful"));
    }
}
