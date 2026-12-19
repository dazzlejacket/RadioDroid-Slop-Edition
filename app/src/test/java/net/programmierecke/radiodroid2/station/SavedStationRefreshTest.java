package net.programmierecke.radiodroid2.station;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SavedStationRefreshTest {
    private DataRadioStation station(String id, boolean imported) {
        DataRadioStation station = new DataRadioStation();
        station.StationUuid = id;
        station.Name = "Grateful Dead";
        station.HomePageUrl = "";
        station.IconUrl = "";
        station.Country = "";
        station.CountryCode = "";
        station.State = "";
        station.Language = "";
        station.Codec = "";
        station.StreamUrl = "https://example.test/live/account/old/32.ts";
        station.setImported(imported);
        return station;
    }

    @Test void privateImportsAreNeverSentToThePublicDirectory() {
        assertEquals(Collections.singletonList("public"), SavedStationRefresh.directoryUuids(
                Arrays.asList(station("private", true), station("public", false))));
    }

    @Test void anEmptyDirectoryResponseCannotDeleteAnImport() {
        DataRadioStation saved = station("private", true);
        saved.DeletedOnServer = true;
        List<DataRadioStation> result = SavedStationRefresh.merge(Collections.singletonList(saved),
                Collections.emptyList(), Collections.emptyList());
        assertEquals(1, result.size());
        assertFalse(result.get(0).DeletedOnServer);
        assertEquals("private", result.get(0).StationUuid);
    }

    @Test void localRowRepairsOldSavedFlagAndRefreshesTheAddressWithoutChangingIdentity() {
        DataRadioStation saved = station("legacy", false);
        saved.DeletedOnServer = true;
        DataRadioStation local = station("legacy", true);
        local.StreamUrl = "https://example.test/live/account/new/32.m3u8";
        DataRadioStation result = SavedStationRefresh.merge(Collections.singletonList(saved),
                Collections.singletonList(local), Collections.emptyList()).get(0);
        assertTrue(result.isImported());
        assertFalse(result.DeletedOnServer);
        assertEquals(local.StreamUrl, result.StreamUrl);
        assertEquals("legacy", result.StationUuid);
    }

    @Test void directoryOutageDoesNotDeletePublicStations() {
        assertFalse(SavedStationRefresh.merge(Collections.singletonList(station("public", false)),
                Collections.emptyList(), null).get(0).DeletedOnServer);
    }

    @Test void omittedRowsKeepLegacyUrlsAndLoseFalseDeletionFlags() {
        DataRadioStation missing = station("missing", false);
        missing.DeletedOnServer = true;
        missing.StreamUrl = "https://example.org/saved-stream";
        List<DataRadioStation> result = SavedStationRefresh.merge(
                Arrays.asList(missing, station("found", false)), Collections.emptyList(),
                Collections.singletonList(station("found", false)));
        assertEquals(2, result.size());
        assertSame(missing, result.get(0));
        assertEquals("https://example.org/saved-stream", result.get(0).StreamUrl);
        assertFalse(result.get(0).DeletedOnServer);
    }

    @Test void optionalFieldsAndLegacyIdsDoNotDropSavedRows() {
        List<DataRadioStation> decoded = DataRadioStation.DecodeJson(
                "[{\"name\":\"Saved\",\"url\":\"https://example.org/legacy\",\"DeletedOnServer\":1}]");
        assertEquals(1, decoded.size());
        assertEquals("https://example.org/legacy", decoded.get(0).StreamUrl);
        assertFalse(decoded.get(0).DeletedOnServer);
    }

    @Test void duplicateNamesDoNotJoinDifferentIdentitiesAndOrderIsPreserved() {
        List<DataRadioStation> result = SavedStationRefresh.merge(Arrays.asList(
                station("one", true), station("two", true)), Collections.emptyList(), Collections.emptyList());
        assertEquals("one", result.get(0).StationUuid);
        assertEquals("two", result.get(1).StationUuid);
    }

    @Test void repairedSnapshotSurvivesSerializationAndAnotherRefresh() {
        DataRadioStation saved = station("private", true);
        saved.DeletedOnServer = true;
        saved.Hls = true;
        DataRadioStation repaired = SavedStationRefresh.merge(Collections.singletonList(saved),
                Collections.emptyList(), Collections.emptyList()).get(0);
        List<DataRadioStation> restored = DataRadioStation.DecodeJson("[" + repaired.toJson() + "]");
        assertFalse(SavedStationRefresh.merge(restored, Collections.emptyList(),
                Collections.emptyList()).get(0).DeletedOnServer);
        assertEquals("private", restored.get(0).StationUuid);
        assertTrue(restored.get(0).Hls);
    }
}
