package net.programmierecke.radiodroid2.backup.portable;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.Locale;

/**
 * Decides which preference keys belong into a portable backup.
 *
 * <p>The lists of the stations are not settings: they are exported in the
 * sections of their own, so they are never copied into the settings section.
 * Account names, passwords, tokens and session keys are separated as well.
 * They are either left out completely or carried in the encrypted credential
 * section, never in the plain settings.</p>
 */
public final class PortableBackupPolicy {

    private PortableBackupPolicy() {
    }

    /** True when the key is a list or a piece of runtime state, not a setting. */
    public static boolean isStructuralKey(String key) {
        if (key == null) {
            return true;
        }
        return key.equals("favourites")
                || key.equals("history")
                || key.equals("default")
                || key.equals("settings_database_favourites_migrated")
                || key.equals("settings_database_last_sync");
    }

    /** True when the key names an account, a password or a token. */
    public static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String lower = key.toLowerCase(Locale.US);
        return lower.equals("lastfm_username")
                || lower.equals("listenbrainz_username")
                || lower.equals("mpd_servers")
                || lower.equals("settings_webdav_username")
                || lower.contains("xtream")
                || lower.contains("password")
                || lower.contains("secret")
                || lower.contains("token")
                || lower.contains("session_key")
                || lower.contains("api_key");
    }

    /** True when the key may live in the plain settings section. */
    public static boolean mayExportPlain(String key) {
        return !isStructuralKey(key) && !isSensitiveKey(key);
    }

    /** True when the key may be restored from the plain settings section. */
    public static boolean mayImportPlain(String key) {
        return mayExportPlain(key);
    }

    /**
     * Copies the settings that are neither structural nor sensitive.
     *
     * @param settings the settings in the format of {@code SettingsBackupHelper}.
     * @return a copy that can be written into a backup without protection.
     */
    public static JSONObject plainSettings(JSONObject settings) throws JSONException {
        JSONObject out = new JSONObject();
        if (settings == null) {
            return out;
        }
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (mayExportPlain(key)) {
                out.put(key, settings.get(key));
            }
        }
        return out;
    }

    /**
     * Copies the settings that name an account or hold a secret.
     *
     * @param settings the settings in the format of {@code SettingsBackupHelper}.
     * @return a copy that has to be encrypted before it is written down.
     */
    public static JSONObject sensitiveSettings(JSONObject settings) throws JSONException {
        JSONObject out = new JSONObject();
        if (settings == null) {
            return out;
        }
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!isStructuralKey(key) && isSensitiveKey(key)) {
                out.put(key, settings.get(key));
            }
        }
        return out;
    }

    /**
     * Removes keys that must not be restored, even when a hand written backup
     * carries them.
     */
    public static JSONObject cleanForImport(JSONObject settings, boolean includeSensitive) throws JSONException {
        JSONObject out = new JSONObject();
        if (settings == null) {
            return out;
        }
        Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            boolean allowed = includeSensitive
                    ? !isStructuralKey(key)
                    : mayImportPlain(key);
            if (allowed) {
                out.put(key, settings.get(key));
            }
        }
        return out;
    }

    /** Merges two settings objects. Values of {@code overlay} win. */
    public static JSONObject merge(JSONObject base, JSONObject overlay) throws JSONException {
        JSONObject out = base == null ? new JSONObject() : new JSONObject(base.toString());
        if (overlay == null) {
            return out;
        }
        Iterator<String> keys = overlay.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            out.put(key, overlay.get(key));
        }
        return out;
    }
}
