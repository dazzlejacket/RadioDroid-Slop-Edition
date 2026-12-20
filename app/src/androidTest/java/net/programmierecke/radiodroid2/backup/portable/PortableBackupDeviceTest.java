package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.HistoryManager;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.database.DatabaseSelection;
import net.programmierecke.radiodroid2.database.RadioDroidDatabase;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleKind;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.utils.AppPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Exercises the portable backup on a real Android runtime.
 *
 * <p>The test is deliberately driven in two separate invocations. The first
 * one seeds the isolated check data of one phone and exports a backup. The
 * file is then copied to a second phone, where the second invocation imports
 * it and checks the rows, the lists, the settings and the duplicate rules.
 * The user data is never touched: the invocation is only valid while the
 * marker of the checks is present.</p>
 */
@RunWith(AndroidJUnit4.class)
public class PortableBackupDeviceTest {

    private static final String EXPORT = "export";
    private static final String IMPORT = "import";
    private static final char[] PASSPHRASE = "portable-backup-qa-passphrase".toCharArray();

    @Test
    public void portableBackupAcrossDevices() throws Exception {
        Context context = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        assertTrue("The portable backup device test may only run in the data of the checks.",
                new File(context.getFilesDir(), DatabaseSelection.MARKER_FILE_OF_THE_CHECKS).exists());

        Bundle arguments = InstrumentationRegistry.getArguments();
        String mode = arguments.getString("portableBackupMode", "");
        String run = arguments.getString("portableBackupRun", "");
        assertTrue("portableBackupRun must be an alphanumeric run id.", run.matches("[A-Za-z0-9]+"));

        if (EXPORT.equals(mode)) {
            exportOnSourceDevice(context, run);
        } else if (IMPORT.equals(mode)) {
            importOnTargetDevice(context, run);
        } else {
            fail("portableBackupMode must be export or import.");
        }
    }

    private void exportOnSourceDevice(Context context, String run) throws Exception {
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        String uuid = uuid(run);
        seedSettings(context, run, uuid);
        seedStationLists(app, run, uuid);
        seedDatabase(context, run, uuid);

        File file = backupFile(context, run);
        File parent = file.getParentFile();
        assertNotNull(parent);
        assertTrue(parent.exists() || parent.mkdirs());
        FileOutputStream output = new FileOutputStream(file);
        PortableBackupResult result;
        try {
            result = PortableBackupManager.exportBackup(context, output, true, PASSPHRASE, true);
        } finally {
            output.close();
        }

        assertTrue(result.favouritesAdded >= 1);
        assertTrue(result.listeningHistoryAdded >= 1);
        assertTrue(result.stationsAdded >= 1);
        assertTrue(result.foldersAdded >= 1);
        assertTrue(result.songHistoryAdded >= 1);
        assertTrue(result.recordingSchedulesAdded >= 1);
        assertTrue(result.credentialsIncluded);
        assertTrue(file.length() > 0);

        String json;
        FileInputStream input = new FileInputStream(file);
        try {
            json = PortableBackupZip.readBackupJsonText(input);
        } finally {
            input.close();
        }
        assertTrue(json.contains(uuid));
        assertTrue(json.contains("station_metadata_config_" + uuid));
        assertTrue(json.contains("encryptedCredentials"));
        assertFalse("The session key must never be plain text in the backup.",
                json.contains(sessionValue(run)));
        assertFalse("The scrobbling account name must never be plain text in the backup.",
                json.contains(accountValue(run)));

        File automatic = PortableBackupManager.writeAutomaticBackup(context);
        assertTrue(automatic.isFile());
        assertTrue(automatic.length() > 0);
        String automaticJson;
        FileInputStream automaticInput = new FileInputStream(automatic);
        try {
            automaticJson = PortableBackupZip.readBackupJsonText(automaticInput);
        } finally {
            automaticInput.close();
        }
        assertFalse("An automatic backup must not carry credentials.",
                automaticJson.contains("encryptedCredentials"));
        assertFalse(automaticJson.contains(sessionValue(run)));
    }

    private void importOnTargetDevice(Context context, String run) throws Exception {
        String uuid = uuid(run);
        RadioDroidDatabase database = RadioDroidDatabase.getDatabase(context);
        assertEquals(null, database.stationDao().findByUuid(uuid));

        File file = backupFile(context, run);
        assertTrue("The backup file must be pushed into the isolated files of the app first: "
                + file.getAbsolutePath(), file.isFile());

        File automaticDirectory = PortableBackupManager.automaticBackupDirectory(context);
        int automaticBefore = automaticDirectory == null || !automaticDirectory.isDirectory()
                ? 0 : automaticDirectory.list().length;

        try {
            FileInputStream wrongInput = new FileInputStream(file);
            try {
                PortableBackupManager.importBackup(context, wrongInput,
                        "the-wrong-passphrase".toCharArray());
                fail("A wrong passphrase must abort the restore.");
            } finally {
                wrongInput.close();
            }
        } catch (PortableBackupException expected) {
            // The failure is part of the check: nothing may have been written.
        }
        assertEquals("A failed restore must not write database rows.",
                null, database.stationDao().findByUuid(uuid));
        assertFalse("A failed restore must not write settings.",
                accountValue(run).equals(AppPreferences.of(context).getString("lastfm_username", "")));

        FileInputStream input = new FileInputStream(file);
        PortableBackupResult result;
        try {
            result = PortableBackupManager.importBackup(context, input, PASSPHRASE);
        } finally {
            input.close();
        }

        assertEquals(1, result.favouritesAdded);
        assertEquals(1, result.listeningHistoryAdded);
        assertEquals(1, result.stationsAdded);
        assertEquals(1, result.foldersAdded);
        assertEquals(1, result.songHistoryAdded);
        assertEquals(1, result.recordingSchedulesAdded);
        assertTrue(result.credentialsRestored);
        assertTrue(result.settingsCount > 0);

        SharedPreferences settings = AppPreferences.of(context);
        assertEquals("plain-value-" + run,
                settings.getString("portable_backup_qa_" + run, ""));
        assertEquals(metadataConfigValue(run),
                settings.getString("station_metadata_config_" + uuid, ""));
        assertEquals(accountValue(run), settings.getString("lastfm_username", ""));
        assertEquals(sessionValue(run), settings.getString("lastfm_session_key", ""));

        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        assertNotNull(app.getFavouriteManager().getById(uuid));
        assertNotNull(app.getHistoryManager().getById(uuid));
        assertNotNull(database.stationDao().findByUuid(uuid));
        assertNotNull(database.stationFolderDao().findById(folderId(run)));

        TrackHistoryEntry seed = trackEntry(run, uuid);
        assertEquals(1, database.songHistoryDao().countMatching(
                seed.stationUuid, seed.track, seed.startTime, seed.endTime));
        assertEquals(1, schedulesWithIdentity(database.scheduledRecordingDao().getAll(),
                scheduleIdentity(run, uuid)));

        int automaticAfter = automaticDirectory == null || !automaticDirectory.isDirectory()
                ? 0 : automaticDirectory.list().length;
        assertTrue("The restore must write a local safety copy first.",
                automaticAfter > automaticBefore);

        FileInputStream againInput = new FileInputStream(file);
        PortableBackupResult again;
        try {
            again = PortableBackupManager.importBackup(context, againInput, PASSPHRASE);
        } finally {
            againInput.close();
        }
        assertEquals(0, again.favouritesAdded);
        assertEquals(0, again.listeningHistoryAdded);
        assertEquals(0, again.stationsAdded);
        assertEquals(0, again.foldersAdded);
        assertEquals(0, again.songHistoryAdded);
        assertEquals(0, again.recordingSchedulesAdded);
        assertEquals(1, countInList(app.getFavouriteManager().getList(), uuid));
        assertEquals(1, countInList(app.getHistoryManager().getList(), uuid));
        assertEquals(1, database.songHistoryDao().countMatching(
                seed.stationUuid, seed.track, seed.startTime, seed.endTime));
        assertEquals(1, schedulesWithIdentity(database.scheduledRecordingDao().getAll(),
                scheduleIdentity(run, uuid)));
    }

    private void seedSettings(Context context, String run, String uuid) {
        SharedPreferences.Editor editor = AppPreferences.of(context).edit();
        editor.putString("portable_backup_qa_" + run, "plain-value-" + run);
        editor.putString("station_metadata_config_" + uuid, metadataConfigValue(run));
        editor.putString("lastfm_username", accountValue(run));
        editor.putString("lastfm_session_key", sessionValue(run));
        assertTrue(editor.commit());
    }

    private void seedStationLists(RadioDroidApp app, String run, String uuid) {
        DataRadioStation favourite = station(run, uuid, "Favourite");
        List<DataRadioStation> favourites = new ArrayList<>(app.getFavouriteManager().getList());
        removeStation(favourites, uuid);
        favourites.add(favourite);
        app.getFavouriteManager().replaceTheListAndWriteNow(favourites);

        DataRadioStation played = station(run, uuid, "Played");
        List<DataRadioStation> history = new ArrayList<>(app.getHistoryManager().getList());
        removeStation(history, uuid);
        history.add(played);
        app.getHistoryManager().replaceTheListAndWriteNow(history);
    }

    private void seedDatabase(Context context, String run, String uuid) {
        RadioDroidDatabase database = RadioDroidDatabase.getDatabase(context);

        StationFolder folder = new StationFolder(folderId(run), "Portable backup folder " + run);
        folder.createdAt = 1700000000000L;
        database.stationFolderDao().insert(folder);

        StationEntity station = new StationEntity();
        station.stationUuid = uuid;
        station.name = "Portable backup custom station " + run;
        station.streamUrl = streamUrl(run);
        station.homePageUrl = "https://station.example.test/" + run;
        station.iconUrl = "https://station.example.test/" + run + ".png";
        station.country = "Portableland";
        station.countryCode = "PB";
        station.tags = "portable,backup";
        station.language = "English";
        station.codec = "MP3";
        station.bitrate = 128;
        station.imported = true;
        station.folderId = folderId(run);
        database.stationDao().insertIfAbsent(station);

        database.songHistoryDao().insert(trackEntry(run, uuid));

        ScheduledRecording schedule = new ScheduledRecording();
        schedule.stationUuid = uuid;
        schedule.stationName = station.name;
        schedule.streamUrl = streamUrl(run);
        schedule.title = "Portable backup programme " + run;
        schedule.setKind(ScheduleKind.ONE_TIME);
        schedule.oneTimeAt = 4102444800000L;
        schedule.durationMinutes = 42;
        schedule.enabled = false;
        schedule.createdAt = 1700000000000L;
        database.scheduledRecordingDao().insert(schedule);
    }

    private static DataRadioStation station(String run, String uuid, String kind) {
        DataRadioStation station = new DataRadioStation();
        station.StationUuid = uuid;
        station.Name = "Portable backup " + kind + " " + run;
        station.StreamUrl = streamUrl(run);
        station.HomePageUrl = "https://station.example.test/" + run;
        station.IconUrl = "https://station.example.test/" + run + ".png";
        station.Country = "Portableland";
        station.CountryCode = "PB";
        station.TagsAll = "portable,backup";
        station.Language = "English";
        station.Codec = "MP3";
        station.Bitrate = 128;
        return station;
    }

    private static TrackHistoryEntry trackEntry(String run, String uuid) {
        TrackHistoryEntry entry = new TrackHistoryEntry();
        entry.stationUuid = uuid;
        entry.stationIconUrl = "https://station.example.test/" + run + ".png";
        entry.track = "Portable Artist " + run + " - Portable Song " + run;
        entry.artist = "Portable Artist " + run;
        entry.title = "Portable Song " + run;
        entry.artUrl = "https://artwork.example.test/" + run + ".jpg";
        entry.startTime = new Date(1700000000000L);
        entry.endTime = new Date(1700000180000L);
        return entry;
    }

    private static String uuid(String run) {
        return "portable-backup-" + run;
    }

    private static String folderId(String run) {
        return "portable-folder-" + run;
    }

    private static String streamUrl(String run) {
        return "http://stream.example.test/" + run + "/stream.mp3";
    }

    private static String metadataConfigValue(String run) {
        return "[{\"url\":\"https://metadata.example.test/" + run + ".json\",\"type\":\"json\"}]";
    }

    private static String accountValue(String run) {
        return "qa-user-" + run;
    }

    private static String sessionValue(String run) {
        return "qa-session-" + run;
    }

    private static String scheduleIdentity(String run, String uuid) {
        ScheduledRecording schedule = new ScheduledRecording();
        schedule.stationUuid = uuid;
        schedule.streamUrl = streamUrl(run);
        schedule.title = "Portable backup programme " + run;
        schedule.setKind(ScheduleKind.ONE_TIME);
        schedule.startMinuteOfDay = 0;
        schedule.daysOfWeek = ScheduleOccurrence.EVERY_DAY;
        schedule.oneTimeAt = 4102444800000L;
        schedule.durationMinutes = 42;
        return PortableBackupFormat.scheduleIdentity(schedule);
    }

    private static int schedulesWithIdentity(List<ScheduledRecording> schedules, String identity) {
        int count = 0;
        for (ScheduledRecording schedule : schedules) {
            if (identity.equals(PortableBackupFormat.scheduleIdentity(schedule))) {
                count++;
            }
        }
        return count;
    }

    private static int countInList(List<DataRadioStation> stations, String uuid) {
        int count = 0;
        for (DataRadioStation station : stations) {
            if (uuid.equals(station.StationUuid)) {
                count++;
            }
        }
        return count;
    }

    private static void removeStation(List<DataRadioStation> stations, String uuid) {
        for (int i = stations.size() - 1; i >= 0; i--) {
            if (uuid.equals(stations.get(i).StationUuid)) {
                stations.remove(i);
            }
        }
    }

    private static File backupFile(Context context, String run) {
        return new File(new File(context.getFilesDir(), "portable-backup-device-test"),
                run + ".zip");
    }
}
