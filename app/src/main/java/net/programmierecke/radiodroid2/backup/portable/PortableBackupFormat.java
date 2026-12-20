package net.programmierecke.radiodroid2.backup.portable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationFolder;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The portable backup format of RadioDroid.
 *
 * <p>The format is a zip file with one JSON document in it. The JSON document
 * carries the favourites and the listening history in the format that the app
 * already uses in its preferences, and the database rows in a stable field by
 * field representation. Database row numbers are deliberately not part of the
 * format: they mean nothing on another device. Stations, folders and songs are
 * identified by their stable content instead.</p>
 *
 * <p>The class has no Android dependency beyond the plain row classes, so the
 * whole format can be checked in a unit test.</p>
 */
public final class PortableBackupFormat {

    public static final String FORMAT = "radiodroid-portable-backup";
    public static final int VERSION = 1;

    public static final int MAX_FAVOURITES = 20000;
    public static final int MAX_LISTENING_HISTORY = 1000;
    public static final int MAX_STATIONS = 50000;
    public static final int MAX_FOLDERS = 5000;
    public static final int MAX_SONG_HISTORY = 2000;
    public static final int MAX_RECORDING_SCHEDULES = 1000;
    public static final int MAX_SETTINGS_KEYS = 1000;

    private PortableBackupFormat() {
    }

    /** Builds the root document of a backup. */
    @NonNull
    public static JSONObject createRoot(@Nullable String appVersion,
                                        @NonNull JSONArray favourites,
                                        @NonNull JSONArray listeningHistory,
                                        @NonNull List<StationEntity> stations,
                                        @NonNull List<StationFolder> folders,
                                        @NonNull List<TrackHistoryEntry> songHistory,
                                        @NonNull List<ScheduledRecording> recordingSchedules,
                                        @NonNull JSONObject settings,
                                        @Nullable JSONObject encryptedCredentials) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("version", VERSION);
        root.put("createdAt", System.currentTimeMillis());
        root.put("appVersion", appVersion == null ? "" : appVersion);
        root.put("favourites", favourites);
        root.put("listeningHistory", listeningHistory);

        JSONArray stationArray = new JSONArray();
        for (StationEntity station : stations) {
            stationArray.put(stationToJson(station));
        }
        root.put("stations", stationArray);

        JSONArray folderArray = new JSONArray();
        for (StationFolder folder : folders) {
            folderArray.put(folderToJson(folder));
        }
        root.put("folders", folderArray);

        JSONArray songArray = new JSONArray();
        for (TrackHistoryEntry entry : songHistory) {
            songArray.put(trackToJson(entry));
        }
        root.put("songHistory", songArray);

        JSONArray scheduleArray = new JSONArray();
        for (ScheduledRecording schedule : recordingSchedules) {
            scheduleArray.put(scheduleToJson(schedule));
        }
        root.put("recordingSchedules", scheduleArray);

        root.put("settings", settings);
        if (encryptedCredentials != null) {
            root.put("encryptedCredentials", encryptedCredentials);
        }
        return root;
    }

    /** Parses and validates the root document of a backup. */
    @NonNull
    public static PortableBackupData parse(@NonNull String json) throws PortableBackupException {
        try {
            return parse(new JSONObject(json));
        } catch (PortableBackupException e) {
            throw e;
        } catch (Exception e) {
            throw new PortableBackupException("The backup is not valid JSON.", e);
        }
    }

    /** Parses and validates the root document of a backup. */
    @NonNull
    public static PortableBackupData parse(@NonNull JSONObject root) throws PortableBackupException {
        String format = root.optString("format", "");
        if (!FORMAT.equals(format)) {
            throw new PortableBackupException("The file is not a RadioDroid portable backup.");
        }
        int version = root.optInt("version", -1);
        if (version < 1) {
            throw new PortableBackupException("The backup has no readable version.");
        }
        if (version > VERSION) {
            throw new PortableBackupException("The backup was written by a newer version of RadioDroid.");
        }

        try {
            PortableBackupData data = new PortableBackupData();
            data.version = version;
            data.createdAt = root.optLong("createdAt", 0L);
            data.appVersion = root.optString("appVersion", "");
            data.favourites = arrayField(root, "favourites", MAX_FAVOURITES);
            data.listeningHistory = arrayField(root, "listeningHistory", MAX_LISTENING_HISTORY);
            validateObjectArray(data.favourites, "favourites");
            validateObjectArray(data.listeningHistory, "listeningHistory");

            JSONArray stations = arrayField(root, "stations", MAX_STATIONS);
            Set<String> stationKeys = new HashSet<>();
            for (int i = 0; i < stations.length(); i++) {
                JSONObject object = objectAt(stations, i, "stations");
                StationEntity station = stationFromJson(object);
                String identity = stationIdentity(station);
                if (!identity.isEmpty() && stationKeys.add(identity)) {
                    data.stations.add(station);
                }
            }

            JSONArray folders = arrayField(root, "folders", MAX_FOLDERS);
            Set<String> folderKeys = new HashSet<>();
            for (int i = 0; i < folders.length(); i++) {
                StationFolder folder = folderFromJson(objectAt(folders, i, "folders"));
                if (!folder.id.isEmpty() && folderKeys.add(folder.id)) {
                    data.folders.add(folder);
                }
            }

            JSONArray songs = arrayField(root, "songHistory", MAX_SONG_HISTORY);
            Set<String> songKeys = new HashSet<>();
            for (int i = 0; i < songs.length(); i++) {
                TrackHistoryEntry entry = trackFromJson(objectAt(songs, i, "songHistory"));
                String identity = trackIdentity(entry);
                if (!identity.isEmpty() && songKeys.add(identity)) {
                    data.songHistory.add(entry);
                }
            }

            JSONArray schedules = arrayField(root, "recordingSchedules", MAX_RECORDING_SCHEDULES);
            Set<String> scheduleKeys = new HashSet<>();
            for (int i = 0; i < schedules.length(); i++) {
                ScheduledRecording schedule = scheduleFromJson(objectAt(schedules, i, "recordingSchedules"));
                String identity = scheduleIdentity(schedule);
                if (!identity.isEmpty() && scheduleKeys.add(identity)) {
                    data.recordingSchedules.add(schedule);
                }
            }

            data.settings = objectField(root, "settings");
            validateSettings(data.settings);

            if (root.has("encryptedCredentials") && !root.isNull("encryptedCredentials")) {
                JSONObject credentials = root.optJSONObject("encryptedCredentials");
                if (credentials == null) {
                    throw new PortableBackupException("The credential section of the backup is broken.");
                }
                data.encryptedCredentials = credentials;
            }
            return data;
        } catch (PortableBackupException e) {
            throw e;
        } catch (Exception e) {
            throw new PortableBackupException("The backup is broken.", e);
        }
    }

    @NonNull
    public static JSONObject stationToJson(@NonNull StationEntity station) throws JSONException {
        JSONObject object = new JSONObject();
        object.put("stationUuid", station.stationUuid);
        object.put("name", station.name);
        object.put("streamUrl", station.streamUrl);
        object.put("homePageUrl", station.homePageUrl);
        object.put("iconUrl", station.iconUrl);
        object.put("country", station.country);
        object.put("countryCode", station.countryCode);
        object.put("state", station.state);
        object.put("tags", station.tags);
        object.put("language", station.language);
        object.put("codec", station.codec);
        object.put("bitrate", station.bitrate);
        object.put("clickCount", station.clickCount);
        object.put("votes", station.votes);
        object.put("working", station.working);
        object.put("hls", station.hls);
        object.put("latitude", station.latitude);
        object.put("longitude", station.longitude);
        object.put("hasGeoInfo", station.hasGeoInfo);
        object.put("lastPlayedAt", station.lastPlayedAt);
        object.put("addedAt", station.addedAt);
        object.put("favourite", station.favourite);
        object.put("folderId", station.folderId == null ? JSONObject.NULL : station.folderId);
        object.put("sortOrder", station.sortOrder);
        object.put("group", station.group);
        object.put("xmPlaylistChannelId", station.xmPlaylistChannelId);
        object.put("xmPlaylistChannelNumber", station.xmPlaylistChannelNumber);
        object.put("xtreamStreamId", station.xtreamStreamId);
        object.put("imported", station.imported);
        return object;
    }

    @NonNull
    public static StationEntity stationFromJson(@NonNull JSONObject object) {
        StationEntity station = new StationEntity();
        station.stationUuid = stringField(object, "stationUuid");
        station.name = stringField(object, "name");
        station.streamUrl = stringField(object, "streamUrl");
        station.homePageUrl = stringField(object, "homePageUrl");
        station.iconUrl = stringField(object, "iconUrl");
        station.country = stringField(object, "country");
        station.countryCode = stringField(object, "countryCode");
        station.state = stringField(object, "state");
        station.tags = stringField(object, "tags");
        station.language = stringField(object, "language");
        station.codec = stringField(object, "codec");
        station.bitrate = object.optInt("bitrate", 0);
        station.clickCount = object.optInt("clickCount", 0);
        station.votes = object.optInt("votes", 0);
        station.working = object.optBoolean("working", true);
        station.hls = object.optBoolean("hls", false);
        station.latitude = object.optDouble("latitude", 0.0);
        station.longitude = object.optDouble("longitude", 0.0);
        station.hasGeoInfo = object.optBoolean("hasGeoInfo", false);
        station.lastPlayedAt = object.optLong("lastPlayedAt", 0L);
        station.addedAt = object.optLong("addedAt", 0L);
        station.favourite = object.optBoolean("favourite", false);
        station.folderId = nullableStringField(object, "folderId");
        station.sortOrder = object.optInt("sortOrder", 0);
        station.group = stringField(object, "group");
        station.xmPlaylistChannelId = stringField(object, "xmPlaylistChannelId");
        station.xmPlaylistChannelNumber = stringField(object, "xmPlaylistChannelNumber");
        station.xtreamStreamId = stringField(object, "xtreamStreamId");
        station.imported = object.optBoolean("imported", false);
        station.id = 0L;
        return station;
    }

    @NonNull
    public static JSONObject folderToJson(@NonNull StationFolder folder) throws JSONException {
        JSONObject object = new JSONObject();
        object.put("id", folder.id);
        object.put("name", folder.name);
        object.put("parentId", folder.parentId == null ? JSONObject.NULL : folder.parentId);
        object.put("sortOrder", folder.sortOrder);
        object.put("createdAt", folder.createdAt);
        return object;
    }

    @NonNull
    public static StationFolder folderFromJson(@NonNull JSONObject object) {
        StationFolder folder = new StationFolder();
        folder.id = stringField(object, "id");
        folder.name = stringField(object, "name");
        folder.parentId = nullableStringField(object, "parentId");
        folder.sortOrder = object.optInt("sortOrder", 0);
        folder.createdAt = object.optLong("createdAt", 0L);
        return folder;
    }

    @NonNull
    public static JSONObject trackToJson(@NonNull TrackHistoryEntry entry) throws JSONException {
        JSONObject object = new JSONObject();
        object.put("stationUuid", entry.stationUuid == null ? "" : entry.stationUuid);
        object.put("stationIconUrl", entry.stationIconUrl == null ? "" : entry.stationIconUrl);
        object.put("track", entry.track == null ? "" : entry.track);
        object.put("artist", entry.artist == null ? "" : entry.artist);
        object.put("title", entry.title == null ? "" : entry.title);
        object.put("artUrl", entry.artUrl == null ? JSONObject.NULL : entry.artUrl);
        object.put("startTime", entry.startTime == null ? 0L : entry.startTime.getTime());
        object.put("endTime", entry.endTime == null ? 0L : entry.endTime.getTime());
        return object;
    }

    @NonNull
    public static TrackHistoryEntry trackFromJson(@NonNull JSONObject object) {
        TrackHistoryEntry entry = new TrackHistoryEntry();
        entry.uid = 0;
        entry.stationUuid = stringField(object, "stationUuid");
        entry.stationIconUrl = stringField(object, "stationIconUrl");
        entry.track = stringField(object, "track");
        entry.artist = stringField(object, "artist");
        entry.title = stringField(object, "title");
        entry.artUrl = nullableStringField(object, "artUrl");
        entry.startTime = new java.util.Date(object.optLong("startTime", 0L));
        entry.endTime = new java.util.Date(object.optLong("endTime", 0L));
        return entry;
    }

    @NonNull
    public static JSONObject scheduleToJson(@NonNull ScheduledRecording schedule) throws JSONException {
        JSONObject object = new JSONObject();
        object.put("stationUuid", schedule.stationUuid);
        object.put("stationName", schedule.stationName);
        object.put("streamUrl", schedule.streamUrl);
        object.put("title", schedule.title);
        object.put("kind", schedule.kind);
        object.put("startMinuteOfDay", schedule.startMinuteOfDay);
        object.put("durationMinutes", schedule.durationMinutes);
        object.put("daysOfWeek", schedule.daysOfWeek);
        object.put("oneTimeAt", schedule.oneTimeAt);
        object.put("enabled", schedule.enabled);
        object.put("paddingBeforeSeconds", schedule.paddingBeforeSeconds);
        object.put("paddingAfterSeconds", schedule.paddingAfterSeconds);
        object.put("createdAt", schedule.createdAt);
        object.put("lastResult", schedule.lastResult);
        object.put("lastStartedAt", schedule.lastStartedAt);
        object.put("lastRecordingName", schedule.lastRecordingName);
        return object;
    }

    @NonNull
    public static ScheduledRecording scheduleFromJson(@NonNull JSONObject object) {
        ScheduledRecording schedule = new ScheduledRecording();
        schedule.uid = 0;
        schedule.stationUuid = stringField(object, "stationUuid");
        schedule.stationName = stringField(object, "stationName");
        schedule.streamUrl = stringField(object, "streamUrl");
        schedule.title = stringField(object, "title");
        schedule.kind = object.optInt("kind", schedule.kind);
        schedule.startMinuteOfDay = object.optInt("startMinuteOfDay", 0);
        schedule.durationMinutes = object.optInt("durationMinutes", 60);
        schedule.daysOfWeek = object.optInt("daysOfWeek", schedule.daysOfWeek);
        schedule.oneTimeAt = object.optLong("oneTimeAt", 0L);
        schedule.enabled = object.optBoolean("enabled", true);
        schedule.paddingBeforeSeconds = object.optInt("paddingBeforeSeconds", 0);
        schedule.paddingAfterSeconds = object.optInt("paddingAfterSeconds", 0);
        schedule.createdAt = object.optLong("createdAt", 0L);
        schedule.lastResult = object.optInt("lastResult", schedule.lastResult);
        schedule.lastStartedAt = object.optLong("lastStartedAt", 0L);
        schedule.lastRecordingName = stringField(object, "lastRecordingName");
        schedule.inProgress = false;
        return schedule;
    }

    /**
     * True when a station row is data of the user and not only a row of the
     * offline copy of the radio browser.
     *
     * <p>The offline copy can be downloaded again and can hold tens of
     * thousands of stations. It is therefore never written into a backup.
     * Favourites, stations imported from playlists and stations that the user
     * put into a folder are data of the user.</p>
     */
    public static boolean isUserStation(@NonNull StationEntity station) {
        return station.favourite || station.imported || station.folderId != null;
    }

    /** The stable identity of a station row in a backup. */
    @NonNull
    public static String stationIdentity(@NonNull StationEntity station) {
        if (station.stationUuid != null && !station.stationUuid.trim().isEmpty()) {
            return "uuid:" + station.stationUuid.trim().toLowerCase(Locale.US);
        }
        if (station.streamUrl != null && !station.streamUrl.trim().isEmpty()) {
            return "url:" + station.streamUrl.trim().toLowerCase(Locale.US);
        }
        return "";
    }

    /** The stable identity of a timed song. */
    @NonNull
    public static String trackIdentity(@NonNull TrackHistoryEntry entry) {
        if (entry.track == null || entry.track.isEmpty() || entry.startTime == null) {
            return "";
        }
        long end = entry.endTime == null ? 0L : entry.endTime.getTime();
        return (entry.stationUuid == null ? "" : entry.stationUuid) + "\u001f"
                + entry.track + "\u001f" + entry.startTime.getTime() + "\u001f" + end;
    }

    /** The identity of the definition of a schedule, without its runtime state. */
    @NonNull
    public static String scheduleIdentity(@NonNull ScheduledRecording schedule) {
        if ((schedule.stationUuid == null || schedule.stationUuid.isEmpty())
                && (schedule.streamUrl == null || schedule.streamUrl.isEmpty())) {
            return "";
        }
        return nullToEmpty(schedule.stationUuid) + "\u001f" + nullToEmpty(schedule.streamUrl) + "\u001f"
                + nullToEmpty(schedule.title) + "\u001f" + schedule.kind + "\u001f"
                + schedule.startMinuteOfDay + "\u001f" + schedule.durationMinutes + "\u001f"
                + schedule.daysOfWeek + "\u001f" + schedule.oneTimeAt + "\u001f"
                + schedule.paddingBeforeSeconds + "\u001f" + schedule.paddingAfterSeconds;
    }

    @NonNull
    private static JSONArray arrayField(@NonNull JSONObject root, @NonNull String key, int maximum)
            throws PortableBackupException {
        if (!root.has(key) || root.isNull(key)) {
            return new JSONArray();
        }
        JSONArray array = root.optJSONArray(key);
        if (array == null) {
            throw new PortableBackupException("The section " + key + " of the backup is broken.");
        }
        if (array.length() > maximum) {
            throw new PortableBackupException("The section " + key + " of the backup is too large.");
        }
        return array;
    }

    @NonNull
    private static JSONObject objectField(@NonNull JSONObject root, @NonNull String key)
            throws PortableBackupException {
        if (!root.has(key) || root.isNull(key)) {
            return new JSONObject();
        }
        JSONObject object = root.optJSONObject(key);
        if (object == null) {
            throw new PortableBackupException("The section " + key + " of the backup is broken.");
        }
        return object;
    }

    private static void validateObjectArray(@NonNull JSONArray array, @NonNull String section)
            throws PortableBackupException {
        for (int i = 0; i < array.length(); i++) {
            objectAt(array, i, section);
        }
    }

    @NonNull
    private static JSONObject objectAt(@NonNull JSONArray array, int index, @NonNull String section)
            throws PortableBackupException {
        JSONObject object = array.optJSONObject(index);
        if (object == null) {
            throw new PortableBackupException("An entry of the section " + section + " is broken.");
        }
        return object;
    }

    /**
     * Validates every settings entry before anything is written.
     *
     * <p>The settings importer of the app skips a broken entry while it writes
     * the others. That is fine for the small settings-only file, but a portable
     * restore must know before it starts that the section is readable as a
     * whole. Otherwise a hand written file could restore half of the settings
     * and then fail.</p>
     */
    public static void validateSettings(@NonNull JSONObject settings) throws PortableBackupException {
        int count = 0;
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            count++;
            if (count > MAX_SETTINGS_KEYS) {
                throw new PortableBackupException("The settings section of the backup is too large.");
            }
            JSONObject item = settings.optJSONObject(key);
            if (item == null) {
                throw new PortableBackupException("A settings entry of the backup is broken.");
            }
            String type = item.optString("type", "");
            if (!item.has("value")) {
                throw new PortableBackupException("A settings entry of the backup has no value.");
            }
            Object value = item.opt("value");
            boolean valid;
            switch (type) {
                case "boolean":
                    valid = value instanceof Boolean;
                    break;
                case "int":
                case "long":
                case "float":
                    valid = value instanceof Number;
                    break;
                case "string":
                    valid = value instanceof String || value == JSONObject.NULL;
                    break;
                case "stringset":
                    valid = value instanceof JSONArray;
                    break;
                default:
                    valid = false;
                    break;
            }
            if (!valid) {
                throw new PortableBackupException("A settings entry of the backup has the wrong type.");
            }
        }
    }

    @NonNull
    private static String stringField(@NonNull JSONObject object, @NonNull String key) {
        if (!object.has(key) || object.isNull(key)) {
            return "";
        }
        return object.optString(key, "");
    }

    @Nullable
    private static String nullableStringField(@NonNull JSONObject object, @NonNull String key) {
        if (!object.has(key) || object.isNull(key)) {
            return null;
        }
        return object.optString(key, null);
    }

    @NonNull
    private static String nullToEmpty(@Nullable String text) {
        return text == null ? "" : text;
    }
}
