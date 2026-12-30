package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

import org.junit.jupiter.api.Test;

/**
 * The rule that decides whether a track that was found may be shown as the
 * song that plays now.
 */
class DiscoveryTrackTest {

    private static final long NOW = 1_762_000_000_000L;

    private static DiscoveryTrack track(MetadataSourceTier tier, MetadataIdentityProof proof,
                                        long stamp) {
        return new DiscoveryTrack("Artist", "Song", stamp).withSource(tier, proof, stamp);
    }

    @Test void aSourceOfTheStationMayNameTheSongThatPlaysNow() {
        DiscoveryTrack found = track(MetadataSourceTier.STATION_API, MetadataIdentityProof.STREAM_ECHO, NOW - 1000);

        assertTrue(found.mayBeShownAsNowPlaying(NOW, NOW - 1000));
    }

    @Test void aSourceOutsideOfTheStationOnlyEverHints() {
        DiscoveryTrack found = track(MetadataSourceTier.THIRD_PARTY,
                MetadataIdentityProof.THIRD_PARTY_NAME, NOW - 1000);

        assertFalse(found.mayBeShownAsNowPlaying(NOW, NOW - 1000),
                "a third party may follow another channel of the same station");
        assertFalse(found.mayClaimNowPlaying());
    }

    @Test void anUndatedTrackThatWasFoundTooLongAgoIsNotShown() {
        DiscoveryTrack found = track(MetadataSourceTier.PLATFORM,
                MetadataIdentityProof.PLATFORM_MOUNT, 0);

        assertFalse(found.mayBeShownAsNowPlaying(NOW, NOW - 120_000),
                "an undated track needs continuous confirmation because it has no lifetime of its own");
    }

    @Test void aDatedTrackIsNotThrownAwayBecauseTheLastPollIsOld() {
        DiscoveryTrack found = track(MetadataSourceTier.PLATFORM,
                MetadataIdentityProof.PLATFORM_MOUNT, NOW - 1000);

        assertTrue(found.mayBeShownAsNowPlaying(NOW, NOW - 120_000),
                "the timestamp of the song, not the time of the last poll, carries the lifetime");
    }

    @Test void aCurrentSongIntervalMayOutliveOneMinute() {
        DiscoveryTrack found = new DiscoveryTrack("Artist", "Song", NOW - 5 * 60_000,
                false, NOW + 5 * 60_000)
                .withSource(MetadataSourceTier.PLATFORM, MetadataIdentityProof.PLATFORM_MOUNT,
                        NOW - 5 * 60_000);

        assertTrue(found.mayBeShownAsNowPlaying(NOW, NOW - 120_000),
                "a long song remains current for the interval the station published");
    }

    @Test void theAuthoritativeStructuredMarkSurvivesTheCopyingMethods() {
        DiscoveryTrack found = track(MetadataSourceTier.PLATFORM,
                MetadataIdentityProof.PLATFORM_MOUNT, 0).withAuthoritativeNowPlaying();

        assertTrue(found.withBindingKey("source").authoritativeNowPlaying);
        assertTrue(found.withSource(MetadataSourceTier.PLATFORM,
                MetadataIdentityProof.PLATFORM_MOUNT, 0).authoritativeNowPlaying);
    }

    @Test void authoritativeStructuredCurrentnessMayBePublishedWithoutAFakeStartTime() {
        DiscoveryTrack found = track(MetadataSourceTier.PLATFORM,
                MetadataIdentityProof.PLATFORM_MOUNT, 0).withAuthoritativeNowPlaying();

        assertEquals(TrackFreshness.RECENT, found.publicationFreshnessAt(NOW, NOW - 30_000));
        assertEquals(TrackFreshness.UNKNOWN, found.publicationFreshnessAt(NOW, NOW - 120_000),
                "an authoritative answer still needs continuous confirmation");
        assertEquals(0, found.stamp);

        DiscoveryTrack hint = track(MetadataSourceTier.PLATFORM,
                MetadataIdentityProof.PLATFORM_MOUNT, 0);
        assertEquals(TrackFreshness.UNKNOWN, hint.publicationFreshnessAt(NOW, NOW - 30_000));
    }

    @Test void aTrackThatNeedsTheAudioIsNotShownWithoutIt() {
        DiscoveryTrack found = new DiscoveryTrack("Artist", "Song", NOW - 1000, true);

        assertFalse(found.mayBeShownAsNowPlaying(NOW, NOW - 1000),
                "a track that has to be heard in the audio needs the audio");
    }

    @Test void aTrackThatIsNotFreshAnyMoreIsNotShown() {
        DiscoveryTrack found = track(MetadataSourceTier.PLATFORM,
                MetadataIdentityProof.PLATFORM_MOUNT, NOW - 3600_000);

        assertFalse(found.mayBeShownAsNowPlaying(NOW, NOW - 1000),
                "a track of an hour ago is not the song that plays now");
    }
}
