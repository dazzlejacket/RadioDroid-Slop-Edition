package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The names of the recording files.
 */
class RecordingFileNamingTest {

    @Test
    void theArtistAndTheTitleAreUsedWhenTheyAreKnown() {
        String name = RecordingFileNaming.buildName("Radio Example", "Pink Floyd", "Money", 0);

        assertTrue(name.startsWith("Pink Floyd - Money"));
    }

    @Test
    void theStationIsUsedWhenTheTrackIsUnknown() {
        String name = RecordingFileNaming.buildName("Radio Example", null, null, 0);

        assertTrue(name.startsWith("Radio Example"));
    }

    @Test
    void theArtistIsUsedWhenTheTitleIsUnknown() {
        String name = RecordingFileNaming.buildName("Radio Example", "Pink Floyd", null, 0);

        assertTrue(name.startsWith("Pink Floyd"));
    }

    @Test
    void aNameWithoutAnyInformationStillHasOne() {
        String name = RecordingFileNaming.buildName(null, null, null, 0);

        assertTrue(name.startsWith("RadioDroid"));
    }

    @Test
    void theIllegalCharactersAreReplaced() {
        String name = RecordingFileNaming.buildName("a/b\\c:d*e?f\"g<h>i|j", null, null, 0);

        assertFalse(name.contains("/"));
        assertFalse(name.contains(":"));
        assertFalse(name.contains("*"));
        assertFalse(name.contains("?"));
        assertFalse(name.contains("\""));
        assertFalse(name.contains("<"));
        assertFalse(name.contains(">"));
        assertFalse(name.contains("|"));
    }

    @Test
    void theNameStaysInsideTheLimit() {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longName.append('x');
        }
        String name = RecordingFileNaming.buildName(longName.toString(), null, null, 0);

        assertTrue(name.length() <= RecordingFileNaming.MAX_NAME_LENGTH);
    }

    @Test
    void theNameCarriesTheTimeOfTheRecording() {
        String name = RecordingFileNaming.buildName("Radio", null, null, 0);

        assertTrue(name.contains("("));
        assertTrue(name.contains(")"));
    }

    @Test
    void theCleanMethodTrimsTheValue() {
        assertTrue("abc".equals(RecordingFileNaming.clean("  abc  ")));
        assertTrue("".equals(RecordingFileNaming.clean(null)));
    }
}
