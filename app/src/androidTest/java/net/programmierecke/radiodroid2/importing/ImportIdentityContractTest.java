package net.programmierecke.radiodroid2.importing;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import net.programmierecke.radiodroid2.database.RadioDroidDatabase;
import net.programmierecke.radiodroid2.database.station.FolderManager;
import net.programmierecke.radiodroid2.database.station.ImportedSearchField;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.SavedStationRefresh;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.util.Collections;
import java.util.UUID;
import static org.junit.Assert.*;

/** Uses a unique isolated database; never touches the app's real station or preference data. */
public class ImportIdentityContractTest {
    private Context context;
    private String databaseName;
    private RadioDroidDatabase database;
    private StationRepository repository;
    private StationImporter importer;

    @Before public void open() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        databaseName = "forensic-contract-" + UUID.randomUUID() + ".db";
        reopen();
    }

    private void reopen() {
        database = RadioDroidDatabase.builder(context, databaseName).build();
        repository = new StationRepository(database);
        importer = new StationImporter(repository, new FolderManager(database));
    }

    @After public void close() {
        database.close();
        context.deleteDatabase(databaseName);
    }

    private ImportStation channel(String server, String id, String password) {
        ImportStation station = new ImportStation();
        station.name = "Radio: Grateful Dead";
        station.xtreamBaseUrl = server;
        station.xtreamStreamId = id;
        station.streamUrl = new XtreamCredentials(server, "example", password).getLiveStreamUrl(id, "m3u8");
        station.hls = true;
        station.ensureUuid();
        return station;
    }

    private ImportSummary run(ImportStation station) {
        return importer.importStations(Collections.singletonList(station),
                ImportSource.ofXtream(station.xtreamBaseUrl, "example"), 1);
    }

    @Test public void legacyIdentityFavoriteHistoryAndNewAddressSurviveReimportAndReopen() {
        StationEntity legacy = new StationEntity();
        legacy.name = "Radio: Grateful Dead";
        legacy.streamUrl = "https://provider.test/live/example/old/32.ts";
        legacy.stationUuid = DataRadioStation.deriveImportedUuid(legacy.streamUrl);
        legacy.xtreamStreamId = "32";
        legacy.xmPlaylistChannelId = "service-channel";
        legacy.xmPlaylistChannelNumber = "23";
        legacy.imported = true;
        legacy.favourite = true;
        legacy.lastPlayedAt = 123456;
        long originalId = repository.insertImported(legacy);
        DataRadioStation saved = legacy.toStation();
        saved.DeletedOnServer = true;
        ImportStation next = channel("https://provider.test", "32", "new");
        assertEquals(1, run(next).updated);
        StationEntity current = repository.findByUuid(legacy.stationUuid);
        assertEquals(originalId, current.id);
        assertEquals(next.streamUrl, current.streamUrl);
        assertTrue(current.favourite);
        assertEquals("service-channel", current.xmPlaylistChannelId);
        assertEquals("23", current.xmPlaylistChannelNumber);
        assertEquals(123456, current.lastPlayedAt);
        repository.migrateFavourites(Collections.singletonList(saved));
        assertEquals(next.streamUrl, repository.findByUuid(legacy.stationUuid).streamUrl);
        DataRadioStation repaired = SavedStationRefresh.merge(Collections.singletonList(saved),
                Collections.singletonList(current.toStation()), Collections.emptyList()).get(0);
        assertFalse(repaired.DeletedOnServer);
        assertEquals(legacy.stationUuid, repaired.StationUuid);
        database.close();
        reopen();
        assertEquals(1, run(next).existing);
        assertEquals(1, repository.count());
        assertEquals(originalId, repository.findByUuid(legacy.stationUuid).id);
        assertEquals(1, repository.searchImported("Grateful", ImportedSearchField.NAME, 100).size());
    }

    @Test public void equalNamesAndEqualStreamIdsAtDifferentProvidersDoNotCollide() {
        assertEquals(1, run(channel("https://one.test", "32", "example")).added);
        assertEquals(1, run(channel("https://one.test", "33", "example")).added);
        assertEquals(1, run(channel("https://two.test", "32", "example")).added);
        assertEquals(3, repository.count());
    }

    @Test public void specificQueriesFindImportsBeyondAPreviousHundredResultPage() {
        for (int i = 0; i < 110; i++) {
            ImportStation station = channel("https://one.test", Integer.toString(i), "example");
            station.name = "Radio " + i;
            run(station);
        }
        ImportStation target = channel("https://one.test", "target", "example");
        target.name = "Radio Pearl Jam";
        run(target);
        assertEquals(100, repository.searchImported("Radio", ImportedSearchField.NAME, 100).size());
        assertEquals("Radio Pearl Jam", repository.searchImported("Radio Pearl", ImportedSearchField.NAME, 100).get(0).Name);
    }
    @Test public void publicFavoriteMetadataStillRefreshesWithoutLosingItsHistory() {
        StationEntity publicStation = new StationEntity();
        publicStation.stationUuid = "public-directory-uuid";
        publicStation.name = "Public old name";
        publicStation.streamUrl = "https://public.example/stream";
        publicStation.lastPlayedAt = 123456;
        publicStation.addedAt = 654321;
        long originalId = repository.upsert(publicStation);
        DataRadioStation refreshed = publicStation.toStation();
        refreshed.Name = "Public new name";
        repository.migrateFavourites(Collections.singletonList(refreshed));
        StationEntity current = repository.findByUuid(publicStation.stationUuid);
        assertEquals("Public new name", current.name);
        assertEquals(originalId, current.id);
        assertEquals(123456, current.lastPlayedAt);
        assertEquals(654321, current.addedAt);
        assertFalse(current.imported);
    }

}
