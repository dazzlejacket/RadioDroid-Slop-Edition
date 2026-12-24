package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class PortableBackupPolicyTest {

    @Test
    void structuralAndSensitiveKeysAreSeparated() throws Exception {
        JSONObject settings = new JSONObject();
        settings.put("theme_name", entry("dark"));
        settings.put("favourites", entry("[]"));
        settings.put("lastfm_session_key", entry("session"));
        settings.put("settings_webdav_password", entry("password"));
        settings.put("listenbrainz_username", entry("user"));
        settings.put("mpd_servers", entry("server-with-password"));
        settings.put("xtream_account", entry("https://panel.example.com"));
        settings.put("settings_xtream_username", entry("xtuser"));

        JSONObject plain = PortableBackupPolicy.plainSettings(settings);
        JSONObject sensitive = PortableBackupPolicy.sensitiveSettings(settings);

        assertTrue(plain.has("theme_name"));
        assertFalse(plain.has("favourites"));
        assertFalse(plain.has("lastfm_session_key"));
        assertFalse(plain.has("settings_webdav_password"));
        assertFalse(plain.has("listenbrainz_username"));
        assertFalse(plain.has("mpd_servers"));
        assertFalse(plain.has("xtream_account"));
        assertFalse(plain.has("settings_xtream_username"));
        assertTrue(sensitive.has("lastfm_session_key"));
        assertTrue(sensitive.has("settings_webdav_password"));
        assertTrue(sensitive.has("listenbrainz_username"));
        assertTrue(sensitive.has("mpd_servers"));
        assertTrue(sensitive.has("xtream_account"));
        assertTrue(sensitive.has("settings_xtream_username"));
        assertFalse(sensitive.has("theme_name"));
    }

    @Test
    void aHandWrittenPlainBackupCannotSmuggleSecretsOrListsIntoTheSettings() throws Exception {
        JSONObject settings = new JSONObject();
        settings.put("theme_name", entry("dark"));
        settings.put("favourites", entry("[]"));
        settings.put("listenbrainz_token", entry("token"));

        JSONObject clean = PortableBackupPolicy.cleanForImport(settings, false);

        assertTrue(clean.has("theme_name"));
        assertFalse(clean.has("favourites"));
        assertFalse(clean.has("listenbrainz_token"));
    }

    private static JSONObject entry(Object value) throws Exception {
        JSONObject object = new JSONObject();
        object.put("type", "string");
        object.put("value", value);
        return object;
    }
}
