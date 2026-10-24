/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.backup;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Serialises the application settings between the default
 * {@link SharedPreferences} and a JSON document.
 *
 * <p>The local "export / import settings" action and the WebDAV settings
 * backup share this class, so both produce and read exactly the same
 * format. Every value carries an explicit type marker, because JSON cannot
 * distinguish an {@code int} from a {@code long} or a {@code float}, nor a
 * {@code String} from a {@code Set<String>}.</p>
 */
public final class SettingsBackupHelper {

    /** The version of the file format written by this class. */
    public static final int FORMAT_VERSION = 1;

    public static final String FILE_EXTENSION = "json";

    private static final Charset UTF8 = Charset.forName("UTF-8");

    /**
     * Runtime state that is never exported and never imported.
     *
     * <p>Importing it would carry stale state - such as an update watermark
     * that belongs to another database - onto the new device.</p>
     */
    private static final Set<String> EXCLUDED_KEYS = new HashSet<>(Arrays.asList(
            "local_database_last_status",
            "local_database_last_error",
            "local_database_last_update",
            "local_database_station_count",
            "database_status_summary",
            "incremental_lastchange_time",
            "last_selectedMenuItem",
            "auto_check_update_last_time",
            "record_num",
            "station_notes"));

    private SettingsBackupHelper() {
    }

    /** The number of settings that would be exported. */
    public static int countExportableKeys(@NonNull Context context) {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
        int count = 0;
        for (String key : preferences.getAll().keySet()) {
            if (!EXCLUDED_KEYS.contains(key)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Writes all application settings as JSON into {@code out}.
     *
     * @return the number of exported keys.
     */
    public static int export(@NonNull Context context, @NonNull OutputStream out) throws IOException {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
        Map<String, ?> all = preferences.getAll();

        JSONObject settings = new JSONObject();
        int count = 0;
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String key = entry.getKey();
            if (EXCLUDED_KEYS.contains(key)) {
                continue;
            }
            Object value = entry.getValue();
            JSONObject item = new JSONObject();
            try {
                if (value instanceof Boolean) {
                    item.put("type", "boolean");
                    item.put("value", value);
                } else if (value instanceof Integer) {
                    item.put("type", "int");
                    item.put("value", value);
                } else if (value instanceof Long) {
                    item.put("type", "long");
                    item.put("value", value);
                } else if (value instanceof Float) {
                    item.put("type", "float");
                    item.put("value", value);
                } else if (value instanceof String) {
                    item.put("type", "string");
                    item.put("value", value);
                } else if (value instanceof Set) {
                    item.put("type", "stringset");
                    JSONArray array = new JSONArray();
                    for (Object element : (Set<?>) value) {
                        array.put(String.valueOf(element));
                    }
                    item.put("value", array);
                } else {
                    // An unknown type is skipped rather than guessed.
                    continue;
                }
                settings.put(key, item);
                count++;
            } catch (JSONException e) {
                // A single key that cannot be serialised must not abort the export.
            }
        }

        JSONObject root = new JSONObject();
        try {
            root.put("version", FORMAT_VERSION);
            root.put("exported_at", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(new Date()));
            root.put("settings", settings);
        } catch (JSONException e) {
            throw new IOException("Unable to build settings JSON", e);
        }

        try {
            out.write(root.toString(2).getBytes(UTF8));
        } catch (JSONException e) {
            throw new IOException("Unable to serialize settings JSON", e);
        }
        out.flush();
        return count;
    }

    /**
     * Reads settings from a JSON stream and writes them back into the
     * default {@link SharedPreferences}.
     *
     * <p>The write is done with {@code commit()} and not with
     * {@code apply()}: the import is an explicit action of the user, and
     * the settings have to be on the disk before the app reports the
     * import as finished.</p>
     *
     * @return the number of imported keys.
     */
    @android.annotation.SuppressLint("ApplySharedPref")
    public static int importFrom(@NonNull Context context, @NonNull InputStream in) throws IOException {
        JSONObject root;
        try {
            root = new JSONObject(readAll(in));
        } catch (JSONException e) {
            throw new IOException("Invalid settings file", e);
        }

        int version = root.optInt("version", -1);
        if (version != FORMAT_VERSION) {
            throw new IOException("Unsupported settings file version: " + version);
        }
        JSONObject settings = root.optJSONObject("settings");
        if (settings == null) {
            throw new IOException("Missing settings section");
        }

        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
        SharedPreferences.Editor editor = preferences.edit();
        int count = 0;
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (EXCLUDED_KEYS.contains(key)) {
                continue;
            }
            JSONObject item = settings.optJSONObject(key);
            if (item == null) {
                continue;
            }
            String type = item.optString("type", "");
            try {
                switch (type) {
                    case "boolean":
                        editor.putBoolean(key, item.getBoolean("value"));
                        break;
                    case "int":
                        editor.putInt(key, item.getInt("value"));
                        break;
                    case "long":
                        editor.putLong(key, item.getLong("value"));
                        break;
                    case "float":
                        editor.putFloat(key, (float) item.getDouble("value"));
                        break;
                    case "string":
                        editor.putString(key, item.getString("value"));
                        break;
                    case "stringset": {
                        JSONArray array = item.optJSONArray("value");
                        Set<String> set = new HashSet<>();
                        if (array != null) {
                            for (int i = 0; i < array.length(); i++) {
                                set.add(array.getString(i));
                            }
                        }
                        editor.putStringSet(key, set);
                        break;
                    }
                    default:
                        continue;
                }
                count++;
            } catch (JSONException e) {
                // Skip a damaged entry and keep the rest of the import going.
            }
        }
        editor.commit();
        return count;
    }

    @NonNull
    private static String readAll(@NonNull InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        while ((read = in.read(chunk)) != -1) {
            buffer.write(chunk, 0, read);
        }
        return buffer.toString("UTF-8");
    }
}
