package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

/**
 * The timeline of an outside platform and the delay of a station.
 */
class ExternalSongTimelineTest {

    @Test void theTimelineKeepsTheSongsInOrder() {
        ExternalSongTimeline timeline = new ExternalSongTimeline();
        timeline.observe("first", 1000, 100000);
        timeline.observe("second", 2000, 150000);
        timeline.observe("third", 3000, 250000);
        List<ExternalSongTimeline.Entry> entries = timeline.entries();
        assertEquals(3, entries.size());
        assertEquals("first", entries.get(0).key);
        assertEquals("second", entries.get(1).key);
        assertEquals("third", entries.get(2).key);
        assertEquals(1000, entries.get(0).exactStart);
        assertTrue(entries.get(0).hasExactStart());
    }

    @Test void aPlatformWithoutATimeGivesABracket() {
        ExternalSongTimeline timeline = new ExternalSongTimeline();
        timeline.observe("first", 0, 100000);
        timeline.observe("second", 0, 130000);
        ExternalSongTimeline.Entry second = timeline.entries().get(1);
        assertFalse(second.hasExactStart());
        assertEquals(100000, second.startFrom);
        assertEquals(130000, second.startUntil);
        assertEquals(30000, second.uncertainty());
    }

    @Test void theDelayIsFoundWhenThreeSongChangesAgree() {
        ExternalSongTimeline timeline = new ExternalSongTimeline();
        List<Long> positions = Arrays.asList(1000L, 200000L, 400000L);
        // The platform is 8000 milliseconds ahead of the audio: the song
        // started at 100000 + 1000 + 8000.
        timeline.observe("one", 109000, 100000);
        timeline.observe("two", 308000, 300000);
        timeline.observe("three", 508000, 500000);
        ExternalTimelineAligner.Alignment alignment = ExternalTimelineAligner.fit(timeline.entries(),
                positions, 100000, 2000);
        assertTrue(alignment.isReliable());
        assertEquals(8000, alignment.offsetMillis);
        assertEquals(3, alignment.matches);
    }

    @Test void twoSongChangesAreNotEnough() {
        ExternalSongTimeline timeline = new ExternalSongTimeline();
        timeline.observe("one", 9000, 100000);
        timeline.observe("two", 208000, 300000);
        ExternalTimelineAligner.Alignment alignment = ExternalTimelineAligner.fit(timeline.entries(),
                Arrays.asList(1000L, 200000L), 100000, 2000);
        assertFalse(alignment.isReliable());
    }

    @Test void aPlatformWithoutATimeCannotBeAligned() {
        ExternalSongTimeline timeline = new ExternalSongTimeline();
        timeline.observe("one", 0, 100000);
        timeline.observe("two", 0, 300000);
        timeline.observe("three", 0, 500000);
        ExternalTimelineAligner.Alignment alignment = ExternalTimelineAligner.fit(timeline.entries(),
                Arrays.asList(1000L, 200000L, 400000L), 100000, 2000);
        assertFalse(alignment.isReliable());
    }
}
