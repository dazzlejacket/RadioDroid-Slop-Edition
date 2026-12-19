package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rules that decide when a track may be scrobbled.
 */
class LfmScrobblePolicyTest {

    private static final long START = 1_700_000_000_000L;

    @Test
    void aTrackWithoutMetadataIsNeverScrobbled() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("", "", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 60_000);

        assertEquals(LfmScrobblePolicy.Decision.NO_METADATA, policy.evaluate());
    }

    @Test
    void aTrackWithoutATitleIsNeverScrobbled() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "  ", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 60_000);

        assertEquals(LfmScrobblePolicy.Decision.NO_METADATA, policy.evaluate());
    }

    @Test
    void aTrackThatWasNotHeardLongEnoughIsNotScrobbled() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 10_000);

        assertEquals(LfmScrobblePolicy.Decision.NOT_LISTENED_LONG_ENOUGH, policy.evaluate());
    }

    @Test
    void aTrackThatWasHeardLongEnoughIsScrobbled() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 31_000);

        assertEquals(LfmScrobblePolicy.Decision.READY, policy.evaluate());
    }

    @Test
    void theTimeWhilePausedDoesNotCount() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 5_000);
        // The player was paused for a minute.
        policy.onPlaybackChanged(true, START + 65_000);
        policy.onPlaybackChanged(false, START + 70_000);

        assertEquals(10, policy.getListenedSeconds());
        assertEquals(LfmScrobblePolicy.Decision.NOT_LISTENED_LONG_ENOUGH, policy.evaluate());
    }

    @Test
    void aTrackIsOnlyScrobbledOnce() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 31_000);

        assertEquals(LfmScrobblePolicy.Decision.READY, policy.evaluate());
        policy.markScrobbled();

        assertEquals(LfmScrobblePolicy.Decision.ALREADY_SCROBBLED, policy.evaluate());
    }

    @Test
    void aReconnectOfTheSameTrackKeepsTheTimeThatWasHeard() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 20_000);

        // The stream died and the station reported the same track again.
        policy.onTrackChanged("Pink Floyd", "Money", START + 25_000);
        policy.onPlaybackChanged(true, START + 25_000);
        policy.onPlaybackChanged(false, START + 40_000);

        assertEquals(35, policy.getListenedSeconds());
        assertEquals(LfmScrobblePolicy.Decision.READY, policy.evaluate());
    }

    @Test
    void aReconnectDoesNotProduceASecondScrobble() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 31_000);
        policy.markScrobbled();

        policy.onTrackChanged("Pink Floyd", "Money", START + 40_000);
        policy.onPlaybackChanged(true, START + 40_000);
        policy.onPlaybackChanged(false, START + 80_000);

        assertEquals(LfmScrobblePolicy.Decision.ALREADY_SCROBBLED, policy.evaluate());
    }

    @Test
    void anotherTrackStartsFromZeroAgain() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 31_000);
        policy.markScrobbled();

        policy.onTrackChanged("Pink Floyd", "Time", START + 40_000);

        assertEquals("Time", policy.getCurrentTitle());
        assertEquals(0, policy.getListenedSeconds());
    }

    @Test
    void theThresholdIsConfigurable() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(120);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 60_000);

        assertEquals(120, policy.getMinimumListeningSeconds());
        assertEquals(LfmScrobblePolicy.Decision.NOT_LISTENED_LONG_ENOUGH, policy.evaluate());
    }

    @Test
    void theArtistAndTheTitleAreRemembered() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy();
        policy.onTrackChanged(" Pink Floyd ", " Money ", START);

        assertEquals("Pink Floyd", policy.getCurrentArtist());
        assertEquals("Money", policy.getCurrentTitle());
    }

    @Test
    void theCaseOfTheTrackDoesNotMatterForTheDuplicateCheck() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(false, START + 31_000);
        policy.markScrobbled();

        policy.onTrackChanged("PINK FLOYD", "MONEY", START + 40_000);

        assertEquals(LfmScrobblePolicy.Decision.ALREADY_SCROBBLED, policy.evaluate());
    }

    @Test
    void thePolicyCanBeReset() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(30);
        policy.onTrackChanged("Pink Floyd", "Money", START);
        policy.reset();

        assertTrue(policy.getCurrentArtist().isEmpty());
        assertTrue(policy.getCurrentTitle().isEmpty());
    }

    @Test
    void timestampedRepeatsAreDistinctBroadcasts() {
        LfmScrobblePolicy policy = new LfmScrobblePolicy(10);
        policy.onTrackChanged("Pink Floyd", "Money", "station:1", START);
        policy.onPlaybackChanged(true, START);
        policy.onPlaybackChanged(true, START + 12_000);
        assertEquals(LfmScrobblePolicy.Decision.READY, policy.evaluate());
        policy.markScrobbled();

        policy.onTrackChanged("Pink Floyd", "Money", "station:2", START + 14_000);
        assertEquals(LfmScrobblePolicy.Decision.NOT_LISTENED_LONG_ENOUGH, policy.evaluate());
        policy.onPlaybackChanged(true, START + 26_000);
        assertEquals(LfmScrobblePolicy.Decision.READY, policy.evaluate());

        policy.onTrackChanged("Pink Floyd", "Money", "station:1", START + 27_000);
        assertEquals(LfmScrobblePolicy.Decision.ALREADY_SCROBBLED, policy.evaluate());
    }
}
