package net.programmierecke.radiodroid2.updater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The decision whether an update is available.
 */
class UpdateCheckerTest {

    private static final String MANIFEST =
            "{\"versionCode\": 102, \"versionName\": \"0.90.0\","
                    + "\"url\": \"https://example.org/RadioDroid.apk\","
                    + "\"sha256\":\"" + "a".repeat(64) + "\","
                    + "\"notes\": \"What changed\"}";

    @Test
    void aNewerVersionIsAnUpdate() {
        UpdateInfo update = UpdateChecker.evaluate(MANIFEST, 101);

        assertNotNull(update);
        assertEquals(102, update.versionCode);
        assertEquals("0.90.0", update.versionName);
        assertEquals("https://example.org/RadioDroid.apk", update.downloadUrl);
        assertEquals("What changed", update.releaseNotes);
    }

    @Test
    void theSameVersionIsNoUpdate() {
        assertNull(UpdateChecker.evaluate(MANIFEST, 102));
    }

    @Test
    void anOlderVersionIsNoUpdate() {
        assertNull(UpdateChecker.evaluate(MANIFEST, 103));
    }

    @Test
    void aBrokenManifestIsNoUpdate() {
        assertNull(UpdateChecker.evaluate("not json", 101));
        assertNull(UpdateChecker.evaluate("", 101));
        assertNull(UpdateChecker.evaluate(null, 101));
    }

    @Test
    void aManifestWithoutTheRequiredFieldsIsNoUpdate() {
        assertNull(UpdateChecker.evaluate("{\"versionCode\": 102}", 101));
        assertNull(UpdateChecker.evaluate("{\"versionCode\": 0, \"versionName\": \"x\", \"url\": \"y\"}", 101));
        assertNull(UpdateChecker.evaluate("{\"versionCode\": 102, \"versionName\": \"x\"}", 101));
    }

    @Test
    void aManifestWithoutAChecksumIsAccepted() {
        UpdateInfo update = UpdateChecker.evaluate(
                "{\"versionCode\": 102, \"versionName\": \"0.90.0\", \"url\": \"https://example.org/a.apk\"}", 101);

        assertNotNull(update);
        assertFalse(update.hasChecksum());
    }

    @Test
    void aManifestWithAChecksumIsRecognised() {
        UpdateInfo update = UpdateChecker.evaluate(MANIFEST, 101);

        assertNotNull(update);
        assertTrue(update.hasChecksum());
    }
}
