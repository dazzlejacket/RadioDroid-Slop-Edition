package net.programmierecke.radiodroid2.station.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Regression tests for the split of the track title into artist and track.
 */
class TrackTitleSplitterTest {

    @Test
    @DisplayName("A title with the default separator is split")
    void defaultSeparatorIsSplit() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split("Pink Floyd - Time");

        assertTrue(result.hasArtist());
        assertEquals("Pink Floyd", result.getArtist());
        assertEquals("Time", result.getTrack());
    }

    @Test
    @DisplayName("A title without a separator has no artist and keeps the whole title as the track")
    void titleWithoutSeparatorHasNoArtist() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split("Just A Song");

        assertFalse(result.hasArtist());
        assertEquals("", result.getArtist());
        assertEquals("Just A Song", result.getTrack());
    }

    @Test
    @DisplayName("The title is split at the first separator")
    void titleIsSplitAtTheFirstSeparator() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split("A - B - C");

        assertEquals("A", result.getArtist());
        assertEquals("B - C", result.getTrack());
    }

    @Test
    @DisplayName("A separator at the start or at the end does not split")
    void separatorAtTheBorderDoesNotSplit() {
        TrackTitleSplitter.Result atStart = TrackTitleSplitter.split("- Song");
        assertFalse(atStart.hasArtist());
        assertEquals("- Song", atStart.getTrack());

        TrackTitleSplitter.Result atEnd = TrackTitleSplitter.split("Artist -");
        assertFalse(atEnd.hasArtist());
        assertEquals("Artist -", atEnd.getTrack());
    }

    @Test
    @DisplayName("A track number is not reported as an artist")
    void trackNumberIsNotAnArtist() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split("12. Some Song");

        assertFalse(result.hasArtist());
        assertEquals("12. Some Song", result.getTrack());
    }

    @Test
    @DisplayName("Several separators can be configured")
    void severalSeparatorsCanBeConfigured() {
        List<String> separators = TrackTitleSplitter.parseSeparators(" - ; | ; –");

        // The separators are used as they are written, the spaces belong to
        // them - a hyphen without spaces would split "Jazz-Soul".
        assertEquals(Arrays.asList(" - ", " | ", " –"), separators);

        TrackTitleSplitter.Result result = TrackTitleSplitter.split("Artist | Song", separators);
        assertEquals("Artist", result.getArtist());
        assertEquals("Song", result.getTrack());
    }

    @Test
    @DisplayName("An empty configuration falls back to the default separators")
    void emptyConfigurationFallsBackToTheDefault() {
        assertEquals(TrackTitleSplitter.DEFAULT_SEPARATORS, TrackTitleSplitter.parseSeparators(null));
        assertEquals(TrackTitleSplitter.DEFAULT_SEPARATORS, TrackTitleSplitter.parseSeparators("  "));
    }

    @Test
    @DisplayName("The NUL padding of the metadata is removed")
    void nulPaddingIsRemoved() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split("Artist - Song\0\0\0");

        assertEquals("Artist", result.getArtist());
        assertEquals("Song", result.getTrack());
    }

    @Test
    @DisplayName("Repeated whitespace is collapsed")
    void repeatedWhitespaceIsCollapsed() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split("  Artist   -   Song  ");

        assertEquals("Artist", result.getArtist());
        assertEquals("Song", result.getTrack());
    }

    @Test
    @DisplayName("An empty title produces an empty result")
    void emptyTitleProducesAnEmptyResult() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split("   ");

        assertFalse(result.hasArtist());
        assertEquals("", result.getTrack());
    }

    @Test
    @DisplayName("The notification text is the track and the artist")
    void notificationTextIsTrackAndArtist() {
        assertEquals("Time - Pink Floyd", TrackTitleSplitter.formatTrackAndArtist("Time", "Pink Floyd"));
        assertEquals("Time", TrackTitleSplitter.formatTrackAndArtist("Time", ""));
        assertEquals("Pink Floyd", TrackTitleSplitter.formatTrackAndArtist("", "Pink Floyd"));
        assertEquals("", TrackTitleSplitter.formatTrackAndArtist("", ""));
    }

    @Test
    @DisplayName("The separators that the stations of the different countries use are tried")
    void theCommonSeparatorsAreTried() {
        assertEquals("Pink Floyd", TrackTitleSplitter.split("Pink Floyd – Time").getArtist());
        assertEquals("Pink Floyd", TrackTitleSplitter.split("Pink Floyd — Time").getArtist());
        assertEquals("Pink Floyd", TrackTitleSplitter.split("Pink Floyd | Time").getArtist());
        assertEquals("Pink Floyd", TrackTitleSplitter.split("Pink Floyd :: Time").getArtist());
        assertEquals("Pink Floyd", TrackTitleSplitter.split("Pink Floyd _ Time").getArtist());
    }

    @Test
    @DisplayName("A hyphen without spaces is not a separator")
    void aHyphenWithoutSpacesIsNotASeparator() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split("Jazz-Soul Radio");

        assertFalse(result.hasArtist());
        assertEquals("Jazz-Soul Radio", result.getTrack());
    }

    @Test
    @DisplayName("The name of the station is not reported as the artist")
    void theNameOfTheStationIsNotTheArtist() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split(
                "BBC Radio 4 - Time", TrackTitleSplitter.DEFAULT_SEPARATORS, "BBC Radio 4");

        assertFalse(result.hasArtist());
        assertEquals("Time", result.getTrack());
    }

    @Test
    @DisplayName("The name of the station and the artist are both removed")
    void theNameOfTheStationAndTheArtistAreRemoved() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split(
                "BBC Radio 4 - Pink Floyd - Time", TrackTitleSplitter.DEFAULT_SEPARATORS, "BBC Radio 4");

        assertTrue(result.hasArtist());
        assertEquals("Pink Floyd", result.getArtist());
        assertEquals("Time", result.getTrack());
    }

    @Test
    @DisplayName("A title that only starts like the name of the station is left alone")
    void aTitleThatOnlyStartsLikeTheStationIsLeftAlone() {
        TrackTitleSplitter.Result result = TrackTitleSplitter.split(
                "BBC Radio 4 Extra - Time", TrackTitleSplitter.DEFAULT_SEPARATORS, "BBC Radio 4");

        assertTrue(result.hasArtist());
        assertEquals("BBC Radio 4 Extra", result.getArtist());
        assertEquals("Time", result.getTrack());
    }
}
