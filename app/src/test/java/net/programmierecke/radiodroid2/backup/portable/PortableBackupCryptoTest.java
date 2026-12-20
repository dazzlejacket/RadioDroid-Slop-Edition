package net.programmierecke.radiodroid2.backup.portable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class PortableBackupCryptoTest {

    @Test
    void credentialsSurviveTheEncryptedRoundTrip() throws Exception {
        JSONObject settings = new JSONObject();
        settings.put("lastfm_session_key", entry("string", "secret-session"));
        settings.put("settings_webdav_password", entry("string", "secret-password"));

        JSONObject encrypted = PortableBackupCrypto.encryptSettings(settings, "correct horse".toCharArray());
        JSONObject decrypted = PortableBackupCrypto.decryptSettings(encrypted, "correct horse".toCharArray());

        assertEquals("secret-session", decrypted.getJSONObject("lastfm_session_key").getString("value"));
        assertEquals("secret-password", decrypted.getJSONObject("settings_webdav_password").getString("value"));
    }

    @Test
    void aWrongPassphraseRestoresNothing() throws Exception {
        JSONObject settings = new JSONObject();
        settings.put("listenbrainz_token", entry("string", "token"));
        JSONObject encrypted = PortableBackupCrypto.encryptSettings(settings, "right".toCharArray());

        assertThrows(PortableBackupException.class,
                () -> PortableBackupCrypto.decryptSettings(encrypted, "wrong".toCharArray()));
    }

    @Test
    void changedCiphertextRestoresNothing() throws Exception {
        JSONObject settings = new JSONObject();
        settings.put("listenbrainz_token", entry("string", "token"));
        JSONObject encrypted = PortableBackupCrypto.encryptSettings(settings, "right".toCharArray());
        String data = encrypted.getString("data");
        char replacement = data.charAt(0) == 'A' ? 'B' : 'A';
        encrypted.put("data", replacement + data.substring(1));

        assertThrows(PortableBackupException.class,
                () -> PortableBackupCrypto.decryptSettings(encrypted, "right".toCharArray()));
    }

    private static JSONObject entry(String type, Object value) throws Exception {
        JSONObject object = new JSONObject();
        object.put("type", type);
        object.put("value", value);
        return object;
    }
}
