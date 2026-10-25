/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.webdav;

import android.content.Context;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.StationSaveManager;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.backup.SettingsBackupHelper;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import okhttp3.OkHttpClient;

/**
 * Backs the favourites and the settings up to a WebDAV server and restores
 * them again.
 *
 * <p>The favourites keep the extended M3U format that the app already
 * exports, so the backup file stays readable for other tools. On restore the
 * stations are refreshed from the radio browser when the server is reachable,
 * and the entries of the file are used as a fallback when it is not.</p>
 */
public class WebDavBackupManager {

    private static final String TAG = "WebDavBackup";

    private final Context context;
    private final WebDavClient client;

    public WebDavBackupManager(@NonNull Context context, @NonNull WebDavSettings settings) {
        this.context = context.getApplicationContext();
        this.client = new WebDavClient(settings);
    }

    public WebDavBackupManager(@NonNull Context context, @NonNull WebDavClient client) {
        this.context = context.getApplicationContext();
        this.client = client;
    }

    /** Checks that the server can be reached with the configured settings. */
    public void checkConnection() throws WebDavException {
        client.ensureConnection();
    }

    /**
     * Uploads the favourites.
     *
     * @return the number of stations that were written.
     */
    public int backupFavorites(@NonNull StationSaveManager manager) throws WebDavException {
        StringWriter writer = new StringWriter();
        if (!manager.SaveM3UWriter(writer)) {
            throw new WebDavException(WebDavException.Kind.INVALID_DATA, "Could not serialise the favourites");
        }
        byte[] payload = writer.toString().getBytes(StandardCharsets.UTF_8);
        client.upload(WebDavBackupType.FAVORITES, payload);
        return countStations(payload);
    }

    /** Uploads the application settings. */
    public int backupSettings() throws WebDavException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int count;
        try {
            count = SettingsBackupHelper.export(context, buffer);
        } catch (IOException e) {
            throw new WebDavException(WebDavException.Kind.INVALID_DATA, "Could not serialise the settings", e);
        }
        client.upload(WebDavBackupType.SETTINGS, buffer.toByteArray());
        return count;
    }

    /** Uploads the favourites and the settings in one go. */
    public void backupAll(@NonNull StationSaveManager manager) throws WebDavException {
        backupFavorites(manager);
        backupSettings();
    }

    /**
     * Downloads the favourites and replaces the current list with them.
     *
     * <p>The current favourites are only replaced when the backup could be
     * read and parsed, so a broken or empty backup never destroys the
     * existing list.</p>
     *
     * @return the number of restored stations.
     */
    public int restoreFavorites(@NonNull StationSaveManager manager) throws WebDavException {
        File downloaded = client.download(WebDavBackupType.FAVORITES, context.getCacheDir());
        List<DataRadioStation> parsed;
        try {
            parsed = M3uBackupParser.parse(readAllBytes(downloaded));
        } catch (IOException e) {
            throw new WebDavException(WebDavException.Kind.INVALID_DATA, "The favourites backup is not readable", e);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            downloaded.delete();
        }

        if (parsed.isEmpty()) {
            throw new WebDavException(WebDavException.Kind.INVALID_DATA, "The favourites backup is empty");
        }

        List<DataRadioStation> resolved = resolveStations(parsed);
        manager.replaceList(resolved);
        return resolved.size();
    }

    /** Downloads the settings and writes them back into the preferences. */
    public int restoreSettings() throws WebDavException {
        File downloaded = client.download(WebDavBackupType.SETTINGS, context.getCacheDir());
        try (java.io.InputStream in = new java.io.FileInputStream(downloaded)) {
            return SettingsBackupHelper.importFrom(context, in);
        } catch (IOException e) {
            throw new WebDavException(WebDavException.Kind.INVALID_DATA, "The settings backup is not readable", e);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            downloaded.delete();
        }
    }

    /**
     * Refreshes the stations of a backup from the radio browser.
     *
     * <p>A station that the server does not know any more keeps the name and
     * the URL of the backup file, so the restore still produces a usable
     * list when the radio browser is unreachable.</p>
     */
    @NonNull
    private List<DataRadioStation> resolveStations(@NonNull List<DataRadioStation> parsed) {
        List<String> uuids = new ArrayList<>();
        for (DataRadioStation station : parsed) {
            String uuid = M3uBackupParser.uuidOf(station);
            if (!uuid.isEmpty() && !uuids.contains(uuid)) {
                uuids.add(uuid);
            }
        }

        List<DataRadioStation> refreshed = new ArrayList<>();
        if (!uuids.isEmpty()) {
            try {
                RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
                OkHttpClient httpClient = app.getHttpClient();
                List<DataRadioStation> fromServer = Utils.getStationsByUuid(httpClient, context, uuids);
                if (fromServer != null) {
                    for (String uuid : uuids) {
                        for (DataRadioStation candidate : fromServer) {
                            if (uuid.equals(candidate.StationUuid)) {
                                refreshed.add(candidate);
                                break;
                            }
                        }
                    }
                }
            } catch (Exception e) {
                AppLog.w(TAG, "Could not refresh the stations from the server: " + e);
            }
        }

        // Keep the order of the backup and fall back to the file entries.
        List<DataRadioStation> result = new ArrayList<>();
        for (DataRadioStation station : parsed) {
            DataRadioStation match = null;
            for (DataRadioStation candidate : refreshed) {
                if (M3uBackupParser.uuidOf(candidate).equals(M3uBackupParser.uuidOf(station))) {
                    match = candidate;
                    break;
                }
            }
            result.add(match != null ? match : station);
        }
        return result;
    }

    /** Reads a file into memory. */
    @NonNull
    private static byte[] readAllBytes(@NonNull File file) throws IOException {
        try (java.io.InputStream in = new java.io.FileInputStream(file)) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
            return buffer.toByteArray();
        }
    }

    private int countStations(@NonNull byte[] payload) {
        try {
            return M3uBackupParser.parse(payload).size();
        } catch (IOException e) {
            return 0;
        }
    }

    /**
     * The favourites manager of the app, used by the UI layer.
     */
    @Nullable
    public static FavouriteManager favouritesOf(@NonNull Context context) {
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        return app.getFavouriteManager();
    }
}
