package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rule that tells a new song from the same song that is told again.
 */
public class TrackEventTrackerTest {

    private static NormalizedTrackMetadata track(String stationId,
                                                 String title,
                                                 String artist,
                                                 long eventStamp) {
        return new NormalizedTrackMetadata.Builder()
                .stationId(stationId)
                .stationName("A Station")
                .rawTitle(title)
                .rawArtist(artist)
                .songTitle(title)
                .songArtist(artist)
                .source(MetadataSource.XMPLAYLIST)
                .timestamp(1_700_000_000_000L)
                .eventStamp(eventStamp)
                .build();
    }

    @Test
    public void theFirstTrackIsANewEvent() {
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 1000L)));
    }

    @Test
    public void theSameTrackWithTheSameTimeIsNoNewEvent() {
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 1000L)));
        assertFalse(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 1000L)));
        assertFalse(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 1000L)));
    }

    @Test
    public void anotherSongIsANewEvent() {
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 1000L)));
        assertTrue(tracker.isNewEvent(track("station-1", "Better Man", "Pearl Jam", 2000L)));
    }

    @Test
    public void theSameSongAtAnotherTimeIsANewEvent() {
        // The channel plays the song a second time, so the service writes a
        // new time into the entry.
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 1000L)));
        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 2000L)));
    }

    @Test
    public void theSameSongOnAnotherStationIsANewEvent() {
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 1000L)));
        assertTrue(tracker.isNewEvent(track("station-2", "Yellow Ledbetter", "Pearl Jam", 1000L)));
    }

    @Test
    public void theSameSongWithoutATimeIsNoNewEvent() {
        // The tags of a stream repeat themselves every few seconds and do not
        // say when the song was started.
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 0L)));
        assertFalse(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 0L)));
    }

    @Test
    public void theSameSongAfterAnotherOneIsANewEvent() {
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 0L)));
        assertTrue(tracker.isNewEvent(track("station-1", "Better Man", "Pearl Jam", 0L)));
        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 0L)));
    }

    @Test
    public void aForgottenTrackIsANewEventAgain() {
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 0L)));
        tracker.reset();
        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 0L)));
    }

    @Test
    public void nothingIsNoNewEvent() {
        TrackEventTracker tracker = new TrackEventTracker();

        assertFalse(tracker.isNewEvent(null));
    }

    @Test
    public void aDifferentCaseIsTheSameSong() {
        TrackEventTracker tracker = new TrackEventTracker();

        assertTrue(tracker.isNewEvent(track("station-1", "Yellow Ledbetter", "Pearl Jam", 0L)));
        assertFalse(tracker.isNewEvent(track("station-1", "yellow ledbetter", "pearl jam", 0L)));
    }
}
