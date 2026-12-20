package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;

class PortableBackupFormatTest {

    @Test
    void everySectionSurvivesTheRoundTrip() throws Exception {
        StationEntity station = station();
        StationFolder folder = folder();
        TrackHistoryEntry track = track();
        ScheduledRecording schedule = schedule();
        JSONArray favourites = new JSONArray().put(new JSONObject().put("name", "Favourite"));
        JSONArray history = new JSONArray().put(new JSONObject().put("name", "History"));

        JSONObject root = PortableBackupFormat.createRoot("1.2.3", favourites, history,
                Collections.singletonList(station), Collections.singletonList(folder),
                Collections.singletonList(track), Collections.singletonList(schedule),
                validSettings(), null);
        PortableBackupData data = PortableBackupFormat.parse(root.toString());

        assertEquals(PortableBackupFormat.VERSION, data.version);
        assertEquals("1.2.3", data.appVersion);
        assertEquals(1, data.favourites.length());
        assertEquals(1, data.listeningHistory.length());
        assertEquals(1, data.stations.size());
        assertEquals("station-uuid", data.stations.get(0).stationUuid);
        assertEquals("folder-1", data.stations.get(0).folderId);
        assertEquals(1, data.folders.size());
        assertEquals("folder-1", data.folders.get(0).id);
        assertEquals(1, data.songHistory.size());
        assertEquals("Artist", data.songHistory.get(0).artist);
        assertEquals(1, data.recordingSchedules.size());
        assertEquals("Morning show", data.recordingSchedules.get(0).title);
        assertFalse(data.recordingSchedules.get(0).inProgress);
        assertEquals(1, data.settings.length());
    }

    @Test
    void duplicateRowsInsideTheBackupAreRemovedByTheirStableIdentity() throws Exception {
        StationEntity station = station();
        TrackHistoryEntry track = track();
        ScheduledRecording schedule = schedule();
        JSONObject root = PortableBackupFormat.createRoot("1", new JSONArray(), new JSONArray(),
                Arrays.asList(station, station()), Arrays.asList(folder(), folder()),
                Arrays.asList(track, track()), Arrays.asList(schedule, schedule()),
                validSettings(), null);

        PortableBackupData data = PortableBackupFormat.parse(root.toString());

        assertEquals(1, data.stations.size());
        assertEquals(1, data.folders.size());
        assertEquals(1, data.songHistory.size());
        assertEquals(1, data.recordingSchedules.size());
    }

    @Test
    void theOfflineRadioBrowserCacheIsNotUserData() {
        StationEntity cached = station();
        cached.favourite = false;
        cached.imported = false;
        cached.folderId = null;
        assertFalse(PortableBackupFormat.isUserStation(cached));

        cached.favourite = true;
        assertTrue(PortableBackupFormat.isUserStation(cached));
        cached.favourite = false;
        cached.imported = true;
        assertTrue(PortableBackupFormat.isUserStation(cached));
        cached.imported = false;
        cached.folderId = "folder-1";
        assertTrue(PortableBackupFormat.isUserStation(cached));
    }

    @Test
    void aBackupOfANewerVersionIsRejected() throws Exception {
        JSONObject root = PortableBackupFormat.createRoot("1", new JSONArray(), new JSONArray(),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), validSettings(), null);
        root.put("version", PortableBackupFormat.VERSION + 1);

        assertThrows(PortableBackupException.class, () -> PortableBackupFormat.parse(root.toString()));
    }

    @Test
    void brokenSettingsAreRejectedBeforeAnythingIsWritten() throws Exception {
        JSONObject settings = validSettings();
        settings.put("broken", new JSONObject().put("type", "boolean").put("value", "not-a-boolean"));
        JSONObject root = PortableBackupFormat.createRoot("1", new JSONArray(), new JSONArray(),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), settings, null);

        assertThrows(PortableBackupException.class, () -> PortableBackupFormat.parse(root.toString()));
    }

    @Test
    void scheduleIdentityIgnoresRuntimeState() {
        ScheduledRecording first = schedule();
        ScheduledRecording second = schedule();
        second.enabled = false;
        second.lastStartedAt = 9999L;
        second.lastRecordingName = "old.mp3";

        assertEquals(PortableBackupFormat.scheduleIdentity(first),
                PortableBackupFormat.scheduleIdentity(second));
    }

    private static StationEntity station() {
        StationEntity station = new StationEntity();
        station.stationUuid = "station-uuid";
        station.name = "Station";
        station.streamUrl = "https://example.org/stream";
        station.homePageUrl = "https://example.org";
        station.iconUrl = "https://example.org/icon.png";
        station.country = "Germany";
        station.countryCode = "DE";
        station.state = "Bavaria";
        station.tags = "rock";
        station.language = "English";
        station.codec = "MP3";
        station.bitrate = 128;
        station.favourite = true;
        station.folderId = "folder-1";
        station.sortOrder = 3;
        station.imported = false;
        return station;
    }

    private static StationFolder folder() {
        StationFolder folder = new StationFolder();
        folder.id = "folder-1";
        folder.name = "Folder";
        folder.parentId = null;
        folder.sortOrder = 2;
        folder.createdAt = 1234L;
        return folder;
    }

    private static TrackHistoryEntry track() {
        TrackHistoryEntry entry = new TrackHistoryEntry();
        entry.stationUuid = "station-uuid";
        entry.stationIconUrl = "icon";
        entry.track = "Artist - Title";
        entry.artist = "Artist";
        entry.title = "Title";
        entry.artUrl = "art";
        entry.startTime = new Date(1000L);
        entry.endTime = new Date(2000L);
        return entry;
    }

    private static ScheduledRecording schedule() {
        ScheduledRecording schedule = new ScheduledRecording();
        schedule.stationUuid = "station-uuid";
        schedule.stationName = "Station";
        schedule.streamUrl = "https://example.org/stream";
        schedule.title = "Morning show";
        schedule.startMinuteOfDay = 8 * 60;
        schedule.durationMinutes = 30;
        schedule.enabled = true;
        schedule.inProgress = true;
        return schedule;
    }

    private static JSONObject validSettings() throws Exception {
        JSONObject value = new JSONObject();
        value.put("type", "string");
        value.put("value", "dark");
        JSONObject settings = new JSONObject();
        settings.put("theme_name", value);
        return settings;
    }
}
