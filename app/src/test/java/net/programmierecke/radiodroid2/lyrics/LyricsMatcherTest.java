package net.programmierecke.radiodroid2.lyrics;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rules that decide whether a candidate really is the track that is
 * playing.
 */
class LyricsMatcherTest {

    @Test
    void anIdenticalArtistMatches() {
        assertTrue(LyricsMatcher.artistMatches("Pink Floyd", "Pink Floyd"));
        assertTrue(LyricsMatcher.artistMatches("pink floyd", "PINK FLOYD"));
    }

    @Test
    void aDifferentArtistDoesNotMatch() {
        assertFalse(LyricsMatcher.artistMatches("Pink Floyd", "Deep Purple"));
    }

    @Test
    void anArtistWithAFeatureMatchesThePlainArtist() {
        assertTrue(LyricsMatcher.artistMatches("Pink Floyd", "Pink Floyd feat. Someone"));
    }

    @Test
    void anEmptyArtistNeverMatches() {
        assertFalse(LyricsMatcher.artistMatches("", "Pink Floyd"));
        assertFalse(LyricsMatcher.artistMatches("Pink Floyd", ""));
        assertFalse(LyricsMatcher.artistMatches(null, "Pink Floyd"));
    }

    @Test
    void anIdenticalTitleMatches() {
        assertTrue(LyricsMatcher.titleMatches("Money", "Money"));
        assertTrue(LyricsMatcher.titleMatches("Money", "money"));
    }

    @Test
    void aTitleWithARemasterSuffixMatches() {
        assertTrue(LyricsMatcher.titleMatches("Money", "Money (Remastered)"));
        assertTrue(LyricsMatcher.titleMatches("Money", "Money - Remastered 2011"));
    }

    @Test
    void aDifferentTitleDoesNotMatch() {
        assertFalse(LyricsMatcher.titleMatches("Money", "Money Time"));
        assertFalse(LyricsMatcher.titleMatches("Money", "Mooney"));
    }

    @Test
    void anEmptyTitleNeverMatches() {
        assertFalse(LyricsMatcher.titleMatches("", "Money"));
        assertFalse(LyricsMatcher.titleMatches("Money", null));
    }

    @Test
    void theNormalisationRemovesPunctuationAndCase() {
        assertTrue(LyricsMatcher.normalize("Hello, World!").equals("hello world"));
        assertTrue(LyricsMatcher.normalize(null).isEmpty());
    }
}
