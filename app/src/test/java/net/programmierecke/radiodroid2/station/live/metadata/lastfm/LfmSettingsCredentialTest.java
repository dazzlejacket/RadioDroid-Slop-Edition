package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LfmSettingsCredentialTest {

    @Test
    void preferenceOverridesBuildConfigDefault() {
        assertEquals("user-key", LfmSettings.resolveCredential(" user-key ", "build-key"));
    }

    @Test
    void emptyPreferenceFallsBackToBuildConfigDefault() {
        assertEquals("build-key", LfmSettings.resolveCredential("", " build-key "));
        assertEquals("build-key", LfmSettings.resolveCredential("   ", "build-key"));
        assertEquals("build-key", LfmSettings.resolveCredential(null, "build-key"));
    }

    @Test
    void emptyPreferenceAndEmptyDefaultReturnsEmpty() {
        assertEquals("", LfmSettings.resolveCredential("", ""));
        assertEquals("", LfmSettings.resolveCredential(null, null));
    }
}
