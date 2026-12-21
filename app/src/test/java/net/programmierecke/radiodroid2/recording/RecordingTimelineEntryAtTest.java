package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RecordingTimelineEntryAtTest {

    @Test
    void resolvesActiveSongAtPlaybackPosition() {
        RecordingTimeline timeline = new RecordingTimeline();
        assertNull(timeline.entryAt(0L));

        timeline.add(0L, "Chemical Sun", "Calm");
        timeline.add(180_000L, "Laurie Anderson", "O Superman");
        timeline.add(420_000L, "Boards of Canada", "Roygbiv");

        assertNull(timeline.entryAt(-1L));
        assertEquals("Calm", timeline.entryAt(0L).title);
        assertEquals("Calm", timeline.entryAt(179_999L).title);
        assertEquals("O Superman", timeline.entryAt(180_000L).title);
        assertEquals("O Superman", timeline.entryAt(300_000L).title);
        assertEquals("Roygbiv", timeline.entryAt(420_000L).title);
        assertEquals("Roygbiv", timeline.entryAt(900_000L).title);
    }
}
