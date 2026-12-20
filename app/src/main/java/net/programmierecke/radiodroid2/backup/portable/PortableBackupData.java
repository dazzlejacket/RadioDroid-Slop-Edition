package net.programmierecke.radiodroid2.backup.portable;

import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The content of a portable backup.
 *
 * <p>The class is a plain container. The rules of the format live in
 * {@link PortableBackupFormat}; this class only carries the result of the
 * parser from the reader to the writer of the database.</p>
 */
public final class PortableBackupData {

    public int version;
    public long createdAt;
    public String appVersion = "";

    /** The favourites in the order of the user, in the format of the app. */
    public JSONArray favourites = new JSONArray();

    /** The stations that were played, in the format of the app. */
    public JSONArray listeningHistory = new JSONArray();

    /** The rows of the local station database. */
    public final List<StationEntity> stations = new ArrayList<>();

    /** The folders of the stations. */
    public final List<StationFolder> folders = new ArrayList<>();

    /** The timed history of the songs. */
    public final List<TrackHistoryEntry> songHistory = new ArrayList<>();

    /** The recording schedules of the user. */
    public final List<ScheduledRecording> recordingSchedules = new ArrayList<>();

    /** The ordinary settings, in the format of {@code SettingsBackupHelper}. */
    public JSONObject settings = new JSONObject();

    /** The encrypted settings that hold accounts and tokens, or null. */
    public JSONObject encryptedCredentials;

    /** True when the backup carries encrypted credentials. */
    public boolean hasEncryptedCredentials() {
        return encryptedCredentials != null;
    }
}
