package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The player hides internal verification states and keeps only useful cautions. */
class MetadataSourceNoteTest {

    @Test
    void exactSongInformationNeedsNoTechnicalSourceNote() {
        assertEquals(MetadataSourceNote.Kind.NONE,
                MetadataSourceNote.kind(false, null,
                        MetadataSource.DISCOVERY, TrackFreshness.VERIFIED));
        assertEquals(MetadataSourceNote.Kind.NONE,
                MetadataSourceNote.kind(false, null,
                        MetadataSource.SRM, TrackFreshness.VERIFIED));
        assertEquals(MetadataSourceNote.Kind.NONE,
                MetadataSourceNote.kind(false, null,
                        MetadataSource.STREAM, TrackFreshness.VERIFIED));
    }

    @Test
    void approximatePublicInformationGetsAPlainCaution() {
        assertEquals(MetadataSourceNote.Kind.APPROXIMATE,
                MetadataSourceNote.kind(false, null,
                        MetadataSource.DISCOVERY, TrackFreshness.RECENT));
        assertEquals(MetadataSourceNote.Kind.APPROXIMATE,
                MetadataSourceNote.kind(false, null,
                        MetadataSource.DISCOVERY, TrackFreshness.UNKNOWN));
    }

    @Test
    void staleGuidesKeepTheirConsumerFacingStaleNote() {
        assertEquals(MetadataSourceNote.Kind.XMPLAYLIST_STALE,
                MetadataSourceNote.kind(false, null,
                        MetadataSource.XMPLAYLIST, TrackFreshness.STALE));
        assertEquals(MetadataSourceNote.Kind.STELLARTUNER_STALE,
                MetadataSourceNote.kind(false, null,
                        MetadataSource.STELLARTUNER, TrackFreshness.STALE));
    }

    @Test
    void hintsStaySeparateFromTheSongThatPlaysNow() {
        assertEquals(MetadataSourceNote.Kind.HINT,
                MetadataSourceNote.kind(true, "third-party",
                        MetadataSource.DISCOVERY, TrackFreshness.RECENT));
        assertEquals(MetadataSourceNote.Kind.OUTDATED,
                MetadataSourceNote.kind(true, "outdated",
                        MetadataSource.DISCOVERY, TrackFreshness.STALE));
    }
}
