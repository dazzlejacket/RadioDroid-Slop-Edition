package net.programmierecke.radiodroid2.station.live.metadata.custom;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrackFormatRuleTest {

    @Test
    void trackThenArtistFixesTheCurrentNoSpaceHyphen() {
        TrackFormatRule.Parsed p = TrackFormatRule.apply(
                TrackFormatRule.Format.TRACK_THEN_ARTIST, "", "",
                "Rock Me-Sister Rosetta Tharpe", "");
        assertNotNull(p);
        assertEquals("Rock Me", p.title);
        assertEquals("Sister Rosetta Tharpe", p.artist);
    }

    @Test
    void customSeparatorAndStripTextWorkWithoutRegex() {
        TrackFormatRule.Parsed p = TrackFormatRule.apply(
                TrackFormatRule.Format.TRACK_THEN_ARTIST, ":", "on WFMU, [Live]",
                "Marquee Moon:Television on WFMU [Live]", "");
        assertNotNull(p);
        assertEquals("Marquee Moon", p.title);
        assertEquals("Television", p.artist);
    }

    @Test
    void trackByArtistStripsQuotesAndSplitsCleanly() {
        TrackFormatRule.Parsed p = TrackFormatRule.apply(
                TrackFormatRule.Format.TRACK_BY_ARTIST, "", "on Transpacific Sound Paradise on WFMU",
                "\"Mofé\" by Kaleta and Super Yamba Band on Transpacific Sound Paradise on WFMU", "");
        assertNotNull(p);
        assertEquals("Mofé", p.title);
        assertEquals("Kaleta and Super Yamba Band", p.artist);
    }

    @Test
    void titleOnlyKeepsFullTextWithoutSplitting() {
        TrackFormatRule.Parsed p = TrackFormatRule.apply(
                TrackFormatRule.Format.TITLE_ONLY, "", "",
                "Symphony No. 5 - Allegro", "");
        assertNotNull(p);
        assertEquals("Symphony No. 5 - Allegro", p.title);
        assertEquals("", p.artist);
    }

    @Test
    void autoWithNoCustomOptionsReturnsNull() {
        assertNull(TrackFormatRule.apply(TrackFormatRule.Format.AUTO, "", "", "Artist - Song", ""));
    }

    @Test
    void stationMetadataConfigPersistsTrackFormatRoundTrip() throws Exception {
        StationMetadataConfig cfg = new StationMetadataConfig(
                StationMetadataConfig.Mode.AUTOMATIC,
                StationMetadataConfig.Format.JSON,
                "", "artist", "title", "", "", "",
                60, 90, true,
                TrackFormatRule.Format.TRACK_THEN_ARTIST, "-", "on 89.3");
        assertTrue(cfg.hasSimpleTrackRule());
        String json = cfg.toStoredJson();
        StationMetadataConfig restored = StationMetadataConfig.fromStoredJson(json);
        assertEquals(TrackFormatRule.Format.TRACK_THEN_ARTIST, restored.trackFormat);
        assertEquals("-", restored.trackSeparator);
        assertEquals("on 89.3", restored.stripText);
        assertFalse(StationMetadataConfig.DEFAULT.hasSimpleTrackRule());
    }
}
