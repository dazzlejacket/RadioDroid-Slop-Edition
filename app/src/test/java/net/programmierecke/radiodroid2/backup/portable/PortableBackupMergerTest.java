package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.programmierecke.radiodroid2.station.DataRadioStation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

class PortableBackupMergerTest {

    @Test
    void aBackupRestoredOntoAnEmptyDeviceKeepsItsOrder() {
        List<DataRadioStation> incoming = Arrays.asList(station("one", "https://one.test/stream"),
                station("two", "https://two.test/stream"));

        PortableBackupMerger.StationMerge merge =
                PortableBackupMerger.mergeStations(Collections.emptyList(), incoming);

        assertEquals(2, merge.added);
        assertEquals(0, merge.skipped);
        assertEquals("one", merge.stations.get(0).StationUuid);
        assertEquals("two", merge.stations.get(1).StationUuid);
    }

    @Test
    void theSameStationIsNeverAddedTwice() {
        DataRadioStation existing = station("one", "https://one.test/stream");
        List<DataRadioStation> incoming = Arrays.asList(
                station("one", "https://one.test/stream"),
                station("different-uuid", "https://one.test/stream"),
                station("two", "https://two.test/stream"));

        PortableBackupMerger.StationMerge merge =
                PortableBackupMerger.mergeStations(Collections.singletonList(existing), incoming);

        assertEquals(1, merge.added);
        assertEquals(2, merge.skipped);
        assertEquals(2, merge.stations.size());
        assertEquals("two", merge.stations.get(1).StationUuid);
    }

    @Test
    void duplicatesInsideTheBackupItselfAreSkipped() {
        List<DataRadioStation> incoming = new ArrayList<>(Arrays.asList(
                station("one", "https://one.test/stream"),
                station("one-copy", "HTTPS://one.test/stream"),
                station("one-copy-2", "https://one.test/stream  ")));

        PortableBackupMerger.StationMerge merge =
                PortableBackupMerger.mergeStations(Collections.emptyList(), incoming);

        assertEquals(1, merge.added);
        assertEquals(2, merge.skipped);
        assertEquals(1, merge.stations.size());
    }

    private static DataRadioStation station(String uuid, String streamUrl) {
        DataRadioStation station = new DataRadioStation();
        station.StationUuid = uuid;
        station.Name = uuid;
        station.StreamUrl = streamUrl;
        return station;
    }
}
