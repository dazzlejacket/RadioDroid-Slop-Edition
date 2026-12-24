package net.programmierecke.radiodroid2.backup.portable;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.HistoryManager;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.StationSaveManager;
import net.programmierecke.radiodroid2.backup.SettingsBackupHelper;
import net.programmierecke.radiodroid2.database.RadioDroidDatabase;
import net.programmierecke.radiodroid2.database.station.StationDao;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.database.station.StationFolderDao;
import net.programmierecke.radiodroid2.database.station.StationFts;
import net.programmierecke.radiodroid2.history.TrackHistoryDao;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecordingDao;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.utils.AppPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Writes and restores the complete portable backup of the app.
 *
 * <p>The backup is deliberately local: it is a file that the user chooses,
 * and the automatic copies stay in the app-specific storage of the phone. No
 * server and no account is involved.</p>
 *
 * <p>The restore is prepared completely before anything is written: the zip,
 * the JSON, every section, the settings and the encrypted credentials are
 * read and checked first. The database rows are then written in one Room
 * transaction, so a failure there leaves the database unchanged. Before the
 * first write a safety copy of the current data is made, so even a failure
 * outside the database can be recovered from.</p>
 */
public final class PortableBackupManager {

    private static final String TAG = "PortableBackup";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int HISTORY_LIMIT = 25;

    private PortableBackupManager() {
    }

    /**
     * Writes a portable backup into the stream the user chose.
     *
     * @param includeCredentials whether account names, keys and tokens are
     *                           encrypted into the backup.
     * @param passphrase         the passphrase of the credential section. It is
     *                           only needed when credentials are included.
     * @param includeSongHistory whether the timed song history is included.
     */
    @NonNull
    public static PortableBackupResult exportBackup(@NonNull Context context,
                                                    @NonNull OutputStream output,
                                                    boolean includeCredentials,
                                                    @Nullable char[] passphrase,
                                                    boolean includeSongHistory)
            throws IOException, PortableBackupException {
        try {
            RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
            RadioDroidDatabase database = RadioDroidDatabase.getDatabase(context);

            JSONArray favourites = stationsToJson(app.getFavouriteManager().getList());
            JSONArray listeningHistory = stationsToJson(app.getHistoryManager().getList());

            List<StationEntity> userStations = new ArrayList<>();
            for (StationEntity station : database.stationDao().getAll()) {
                if (PortableBackupFormat.isUserStation(station)) {
                    userStations.add(station);
                }
            }
            List<StationFolder> folders = database.stationFolderDao().getAll();
            List<TrackHistoryEntry> songHistory = includeSongHistory
                    ? database.songHistoryDao().getAllHistoryList()
                    : new ArrayList<>();
            List<ScheduledRecording> schedules = database.scheduledRecordingDao().getAll();

            JSONObject allSettings = exportSettings(context);
            JSONObject plainSettings = PortableBackupPolicy.plainSettings(allSettings);
            JSONObject sensitiveSettings = PortableBackupPolicy.sensitiveSettings(allSettings);
            JSONObject encryptedCredentials = null;
            boolean credentialsIncluded = false;
            if (includeCredentials && passphrase != null && passphrase.length > 0 && sensitiveSettings.length() > 0) {
                encryptedCredentials = PortableBackupCrypto.encryptSettings(sensitiveSettings, passphrase);
                credentialsIncluded = true;
            }

            JSONObject root = PortableBackupFormat.createRoot(BuildConfig.VERSION_NAME,
                    favourites, listeningHistory, userStations, folders, songHistory,
                    schedules, plainSettings, encryptedCredentials);
            PortableBackupZip.writeBackupJson(output, root.toString(2));

            PortableBackupResult result = new PortableBackupResult();
            result.settingsCount = plainSettings.length()
                    + (credentialsIncluded ? sensitiveSettings.length() : 0);
            result.favouritesAdded = favourites.length();
            result.listeningHistoryAdded = listeningHistory.length();
            result.stationsAdded = userStations.size();
            result.foldersAdded = folders.size();
            result.songHistoryAdded = songHistory.size();
            result.recordingSchedulesAdded = schedules.size();
            result.credentialsIncluded = credentialsIncluded;
            return result;
        } catch (JSONException e) {
            throw new PortableBackupException("The backup could not be written.", e);
        }
    }

    /**
     * Restores a portable backup.
     *
     * <p>The restore merges into the data of the device. It does not delete
     * existing favourites, stations, folders, songs, schedules or settings
     * that the backup does not know. Duplicates are skipped by their stable
     * identity.</p>
     *
     * @param passphrase the passphrase of the credential section, or null to
     *                   skip that section. A wrong passphrase aborts the whole
     *                   restore before anything is written.
     */
    @NonNull
    public static PortableBackupResult importBackup(@NonNull Context context,
                                                    @NonNull InputStream input,
                                                    @Nullable char[] passphrase)
            throws IOException, PortableBackupException {
        String json = PortableBackupZip.readBackupJsonText(input);
        PortableBackupData data = PortableBackupFormat.parse(json);

        // Everything that can be decoded or decrypted is prepared before the
        // first write. A broken backup therefore changes nothing at all.
        List<DataRadioStation> backupFavourites = DataRadioStation.DecodeJson(data.favourites.toString());
        List<DataRadioStation> backupListeningHistory = DataRadioStation.DecodeJson(data.listeningHistory.toString());

        JSONObject sensitiveSettings = decryptCredentials(data, passphrase);
        JSONObject settings = prepareSettings(data.settings, sensitiveSettings);

        try {
            // The safety copy is a complete backup of the state before the
            // restore. If it cannot be written, the restore is not started:
            // recovery would otherwise depend on data that was never saved.
            writeAutomaticBackup(context);
        } catch (Exception e) {
            throw new PortableBackupException(
                    "The safety copy before the restore could not be written, so nothing was restored.", e);
        }

        PortableBackupResult result = new PortableBackupResult();
        RadioDroidDatabase database = RadioDroidDatabase.getDatabase(context);
        restoreDatabase(database, data, result);

        result.settingsCount = importSettings(context, settings);
        result.credentialsRestored = sensitiveSettings != null;

        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        restoreStationList(app.getFavouriteManager(), backupFavourites, result, true);
        restoreStationList(app.getHistoryManager(), backupListeningHistory, result, false);

        // The row numbers of the schedules are new on this device. Their
        // alarms therefore have to be armed again after the transaction.
        List<ScheduledRecording> schedules = database.scheduledRecordingDao().getAll();
        app.getRecordingScheduleManager().armAll(schedules, System.currentTimeMillis());

        AppLog.i(TAG, "Portable backup restored: " + result.totalAdded() + " entries added, "
                + result.settingsCount + " settings written.");
        return result;
    }

    /**
     * Writes an automatic local backup and prunes the old ones.
     *
     * <p>Automatic copies never carry credentials: there is no user present
     * to type the passphrase that protects them. A manual export can carry
     * them when the user explicitly chooses it.</p>
     *
     * @return the file that was written.
     */
    @NonNull
    public static File writeAutomaticBackup(@NonNull Context context)
            throws IOException, PortableBackupException {
        File base = context.getExternalFilesDir(null);
        if (base == null) {
            base = context.getFilesDir();
        }
        File directory = PortableBackupStore.directory(base);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("The backup directory could not be created.");
        }
        File file = new File(directory, PortableBackupStore.fileNameFor(System.currentTimeMillis()));
        SharedPreferences preferences = AppPreferences.of(context.getApplicationContext());
        boolean includeSongHistory = preferences.getBoolean(
                PortableBackupSettings.PREF_INCLUDE_SONG_HISTORY, true);
        PortableBackupAtomicFile.writeAtomically(file, temporary -> {
            FileOutputStream output = new FileOutputStream(temporary);
            try {
                exportBackup(context, output, false, null, includeSongHistory);
                try {
                    output.getFD().sync();
                } catch (java.io.SyncFailedException failure) {
                    // Some Android devices expose the app-specific external
                    // directory through a filesystem that cannot sync a file
                    // descriptor. The write is still complete for the restore
                    // once close() succeeds, and the rename below is the part
                    // that keeps a partial backup from becoming visible.
                    AppLog.w(TAG, "The backup storage could not be synchronized: "
                            + failure.getMessage());
                }
            } finally {
                output.close();
            }
        });
        int keep = PortableBackupSettings.retentionOf(preferences.getString(
                PortableBackupSettings.PREF_RETENTION, PortableBackupSettings.DEFAULT_RETENTION));
        PortableBackupStore.prune(directory, keep);
        return file;
    }

    /** The directory of the automatic backups, or null when storage is unavailable. */
    @Nullable
    public static File automaticBackupDirectory(@NonNull Context context) {
        File base = context.getExternalFilesDir(null);
        if (base == null) {
            base = context.getFilesDir();
        }
        return base == null ? null : PortableBackupStore.directory(base);
    }

    @NonNull
    private static JSONArray stationsToJson(@NonNull List<DataRadioStation> stations) {
        JSONArray array = new JSONArray();
        for (DataRadioStation station : stations) {
            JSONObject object = station.toJson();
            if (object != null) {
                array.put(object);
            }
        }
        return array;
    }

    @NonNull
    private static JSONObject exportSettings(@NonNull Context context)
            throws IOException, JSONException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SettingsBackupHelper.export(context, out);
        JSONObject root = new JSONObject(new String(out.toByteArray(), UTF8));
        JSONObject settings = root.optJSONObject("settings");
        return settings == null ? new JSONObject() : settings;
    }

    @Nullable
    private static JSONObject decryptCredentials(@NonNull PortableBackupData data,
                                                 @Nullable char[] passphrase)
            throws PortableBackupException {
        if (!data.hasEncryptedCredentials() || passphrase == null || passphrase.length == 0) {
            return null;
        }
        try {
            JSONObject sensitiveSettings = PortableBackupCrypto.decryptSettings(
                    data.encryptedCredentials, passphrase);
            PortableBackupFormat.validateSettings(sensitiveSettings);
            return PortableBackupPolicy.cleanForImport(sensitiveSettings, true);
        } catch (JSONException e) {
            throw new PortableBackupException("The encrypted settings of the backup are broken.", e);
        }
    }

    @NonNull
    private static JSONObject prepareSettings(@NonNull JSONObject plainBackupSettings,
                                              @Nullable JSONObject sensitiveSettings)
            throws PortableBackupException {
        try {
            JSONObject plainSettings = PortableBackupPolicy.cleanForImport(plainBackupSettings, false);
            JSONObject settings = PortableBackupPolicy.merge(plainSettings, sensitiveSettings);
            settings = PortableBackupPolicy.cleanForImport(settings, true);
            PortableBackupFormat.validateSettings(settings);
            return settings;
        } catch (JSONException e) {
            throw new PortableBackupException("The settings of the backup are broken.", e);
        }
    }

    private static int importSettings(@NonNull Context context, @NonNull JSONObject settings)
            throws IOException, PortableBackupException {
        try {
            JSONObject root = new JSONObject();
            root.put("version", SettingsBackupHelper.FORMAT_VERSION);
            root.put("settings", settings);
            byte[] bytes = root.toString().getBytes(UTF8);
            return SettingsBackupHelper.importFrom(context, new ByteArrayInputStream(bytes));
        } catch (JSONException e) {
            throw new PortableBackupException("The settings of the backup could not be restored.", e);
        }
    }

    private static void restoreDatabase(@NonNull RadioDroidDatabase database,
                                        @NonNull PortableBackupData data,
                                        @NonNull PortableBackupResult result)
            throws PortableBackupException {
        final int[] counts = new int[8];
        try {
            database.runInTransaction(() -> {
                StationFolderDao folderDao = database.stationFolderDao();
                for (StationFolder folder : data.folders) {
                    if (folder.id == null || folder.id.isEmpty()) {
                        counts[1]++;
                        continue;
                    }
                    if (folderDao.findById(folder.id) == null) {
                        folderDao.insert(folder);
                        counts[0]++;
                    } else {
                        counts[1]++;
                    }
                }

                StationDao stationDao = database.stationDao();
                for (StationEntity station : data.stations) {
                    StationEntity existing = null;
                    if (station.stationUuid != null && !station.stationUuid.trim().isEmpty()) {
                        existing = stationDao.findByUuid(station.stationUuid);
                    }
                    if (existing == null && station.streamUrl != null
                            && !station.streamUrl.trim().isEmpty()) {
                        existing = stationDao.findByNormalizedUrl(
                                DataRadioStation.normalizeStreamUrl(station.streamUrl));
                    }
                    if (existing != null) {
                        counts[3]++;
                        continue;
                    }
                    station.id = 0L;
                    long id = stationDao.insertIfAbsent(station);
                    if (id > 0) {
                        counts[2]++;
                    } else {
                        counts[3]++;
                    }
                }

                TrackHistoryDao trackDao = database.songHistoryDao();
                for (TrackHistoryEntry entry : data.songHistory) {
                    entry.uid = 0;
                    int matches = trackDao.countMatching(entry.stationUuid, entry.track,
                            entry.startTime, entry.endTime);
                    if (matches == 0) {
                        trackDao.insert(entry);
                        counts[4]++;
                    } else {
                        counts[5]++;
                    }
                }

                restoreSchedules(database.scheduledRecordingDao(), data.recordingSchedules, counts);

                // The full text index is not a Room entity. It is rebuilt in
                // the same transaction, so the database can never hold the
                // restored rows without being searchable.
                database.getOpenHelper().getWritableDatabase().execSQL(StationFts.DELETE_ALL);
                database.getOpenHelper().getWritableDatabase().execSQL(StationFts.INSERT_ALL);
            });
        } catch (RuntimeException e) {
            throw new PortableBackupException(
                    "The database of the backup could not be restored; the database was left unchanged.", e);
        }
        result.foldersAdded = counts[0];
        result.foldersSkipped = counts[1];
        result.stationsAdded = counts[2];
        result.stationsSkipped = counts[3];
        result.songHistoryAdded = counts[4];
        result.songHistorySkipped = counts[5];
        result.recordingSchedulesAdded = counts[6];
        result.recordingSchedulesSkipped = counts[7];
    }

    private static void restoreSchedules(@NonNull ScheduledRecordingDao dao,
                                         @NonNull List<ScheduledRecording> schedules,
                                         @NonNull int[] counts) {
        Set<String> existingKeys = new HashSet<>();
        for (ScheduledRecording existing : dao.getAll()) {
            existingKeys.add(PortableBackupFormat.scheduleIdentity(existing));
        }
        int added = 0;
        int skipped = 0;
        for (ScheduledRecording schedule : schedules) {
            String identity = PortableBackupFormat.scheduleIdentity(schedule);
            if (identity.isEmpty() || existingKeys.contains(identity)) {
                skipped++;
                continue;
            }
            schedule.uid = 0;
            schedule.inProgress = false;
            dao.insert(schedule);
            existingKeys.add(identity);
            added++;
        }
        counts[6] = added;
        counts[7] = skipped;
    }

    private static void restoreStationList(@NonNull StationSaveManager target,
                                           @NonNull List<DataRadioStation> incoming,
                                           @NonNull PortableBackupResult result,
                                           boolean favourites) {
        if (incoming.isEmpty()) {
            return;
        }
        PortableBackupMerger.StationMerge merge =
                PortableBackupMerger.mergeStations(target.getList(), incoming);
        List<DataRadioStation> merged = merge.stations;
        if (!favourites && merged.size() > HISTORY_LIMIT) {
            merged = new ArrayList<>(merged.subList(0, HISTORY_LIMIT));
        }
        if (merge.added > 0) {
            target.replaceTheListAndWriteNow(merged);
        }
        if (favourites) {
            result.favouritesAdded = merge.added;
            result.favouritesSkipped = merge.skipped;
        } else {
            result.listeningHistoryAdded = merge.added;
            result.listeningHistorySkipped = merge.skipped;
        }
    }

}
