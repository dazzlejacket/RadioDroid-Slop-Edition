package net.programmierecke.radiodroid2.station.live.metadata.custom;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONArray;
import org.junit.jupiter.api.Test;

class StationMetadataConfigTest {

    @Test
    void scrobblingDefaultsOnAndCanBeDisabledPerStation() {
        assertTrue(StationMetadataConfig.DEFAULT.scrobbleEnabled);
        assertTrue(StationMetadataConfig.scrobblingAllowed(StationMetadataConfig.DEFAULT));
        assertTrue(StationMetadataConfig.scrobblingAllowed(null));

        StationMetadataConfig disabled = new StationMetadataConfig(
                StationMetadataConfig.Mode.AUTOMATIC, StationMetadataConfig.Format.JSON,
                "", "artist", "title", "", "", "",
                StationMetadataConfig.DEFAULT_REFRESH_SECONDS,
                StationMetadataConfig.DEFAULT_MAX_AGE_SECONDS, false);

        assertFalse(disabled.scrobbleEnabled);
        assertFalse(StationMetadataConfig.scrobblingAllowed(disabled));
    }

    @Test
    void legacyStoredConfigurationStillScrobbles() throws Exception {
        String legacy = new JSONArray()
                .put("AUTOMATIC").put("JSON").put("https://example.invalid/now")
                .put("artist").put("title").put("album").put("artwork").put("timestamp")
                .put(60).put(90).toString();

        StationMetadataConfig config = StationMetadataConfig.fromStoredJson(legacy);

        assertTrue(config.scrobbleEnabled);
        assertTrue(StationMetadataConfig.scrobblingAllowed(config));
    }

    @Test
    void scrobbleChoiceSurvivesStorage() throws Exception {
        StationMetadataConfig disabled = new StationMetadataConfig(
                StationMetadataConfig.Mode.CUSTOM, StationMetadataConfig.Format.JSON,
                "https://example.invalid/now", "artist", "title", "album", "artwork", "timestamp",
                30, 120, false);

        StationMetadataConfig restored = StationMetadataConfig.fromStoredJson(disabled.toStoredJson());

        assertFalse(restored.scrobbleEnabled);
    }

    @Test
    void enabledChoiceSurvivesStorage() throws Exception {
        StationMetadataConfig enabled = new StationMetadataConfig(
                StationMetadataConfig.Mode.CUSTOM, StationMetadataConfig.Format.JSON,
                "https://example.invalid/now", "artist", "title", "album", "artwork", "timestamp",
                30, 120, true);

        StationMetadataConfig restored = StationMetadataConfig.fromStoredJson(enabled.toStoredJson());

        assertTrue(restored.scrobbleEnabled);
    }
}
