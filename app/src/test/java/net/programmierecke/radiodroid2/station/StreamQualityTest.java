package net.programmierecke.radiodroid2.station;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StreamQualityTest {

    @Test
    void reportedVsVerifiedDistinctionAndNoInventedFigures() {
        StreamQuality reported = StreamQuality.reported("AAC", 128, false);
        assertFalse(reported.verified);
        assertEquals("AAC 128 kbps", reported.conciseLabel());
        assertEquals("Reported · AAC 128 kbps", reported.nowPlayingLabel());

        StreamQuality unknown = StreamQuality.reported("", 0, false);
        assertTrue(unknown.isEmpty());
        assertEquals("", unknown.conciseLabel());
        assertEquals("", unknown.nowPlayingLabel());

        StreamQuality verified = StreamQuality.verified("audio/mp4a-latm", "mp4a.40.2",
                128_000, 44_100, 2, false);
        assertTrue(verified.verified);
        assertEquals("AAC", verified.codec);
        assertEquals(128, verified.bitrateKbps);
        assertEquals("AAC 128 kbps", verified.conciseLabel());
        assertEquals("AAC 128 kbps · 44.1 kHz · Stereo", verified.detailedLabel());
        assertEquals("Verified · AAC 128 kbps · 44.1 kHz · Stereo", verified.nowPlayingLabel());
    }

    @Test
    void hlsAdaptiveAndCodecNormalization() {
        StreamQuality hls = StreamQuality.verified("audio/mp4a-latm", "mp4a.40.5",
                64_000, 48_000, 1, true);
        assertEquals("AAC+", hls.codec);
        assertEquals("Verified · Adaptive HLS · AAC+ 64 kbps · 48 kHz · Mono", hls.nowPlayingLabel());
        assertEquals("OPUS", StreamQuality.normalizeCodec("audio/opus", null));
        assertEquals("FLAC", StreamQuality.normalizeCodec("audio/flac", null));
        assertEquals("MP3", StreamQuality.normalizeCodec("audio/mpeg", null));
    }

    @Test
    void preferredQualityScoringAndGroupingAndFiltering() {
        StreamQuality low = StreamQuality.reported("AAC", 64, false);
        StreamQuality high = StreamQuality.reported("MP3", 320, false);
        assertTrue(StreamQuality.PreferredQuality.HIGHEST.score(high)
                > StreamQuality.PreferredQuality.HIGHEST.score(low));
        assertTrue(StreamQuality.PreferredQuality.DATA_SAVER.score(low)
                > StreamQuality.PreferredQuality.DATA_SAVER.score(high));
        assertEquals(96_000, StreamQuality.PreferredQuality.DATA_SAVER.maxAudioBitrateBps);
        assertEquals(192_000, StreamQuality.PreferredQuality.BALANCED.maxAudioBitrateBps);

        assertEquals("kexp 90.3 fm", StreamQuality.normalizeStationGroupName("KEXP 90.3 FM (128k)"));
        assertEquals("kexp 90.3 fm", StreamQuality.normalizeStationGroupName("KEXP 90.3 FM - AAC"));

        assertTrue(StreamQuality.matchesFilter("AAC+", 128, false, "AAC", 128));
        assertFalse(StreamQuality.matchesFilter("AAC+", 96, false, "AAC", 128));
        assertTrue(StreamQuality.matchesFilter("OPUS", 128, false, "OGG", 64));
        assertTrue(StreamQuality.matchesFilter("AAC", 0, true, "HLS", 0));
        assertFalse(StreamQuality.matchesFilter("AAC", 128, false, "HLS", 0));
    }

    @Test
    void verifiedCacheStoresAndRetrievesByStationKey() {
        StreamQuality q = StreamQuality.verified("audio/mpeg", null, 192_000, 44_100, 2, false);
        StreamQuality.rememberVerified("test-station-uuid-1", q);
        assertEquals(q, StreamQuality.getVerified("test-station-uuid-1"));
        assertNull(StreamQuality.getVerified("non-existent-uuid"));
    }
}
