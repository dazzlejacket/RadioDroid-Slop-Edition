package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RecordingSideCarTest {
    @Test
    void cueSheetNameAddsTheExtensionOnce() {
        assertEquals("show.mp3.cue.txt", RecordingSideCar.fileNameFor("show.mp3"));
        assertEquals("show.mp3.cue.txt", RecordingSideCar.fileNameFor("show.mp3.cue"));
        assertEquals("show.mp3.cue.txt", RecordingSideCar.fileNameFor("show.mp3.cue.txt"));
        assertEquals("text/plain", RecordingSideCar.MIME_TYPE);
    }
}
