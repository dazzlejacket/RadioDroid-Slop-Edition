package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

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

    @Test
    void theNameStaysInsideTheLimitOfTheBytes() {
        // A Chinese character is three bytes, so a name of 120 characters can
        // be 360 bytes long. The file system refuses such a name, and the
        // recording would be lost.
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longName.append('\u5B57');
        }
        String name = RecordingFileNaming.buildName(longName.toString(), null, null, 0);

        assertTrue(name.getBytes(StandardCharsets.UTF_8).length
                <= RecordingFileNaming.MAX_NAME_BYTES);
    }

    @Test
    void theNameOfManyCharactersStaysInsideTheLimitOfTheBytes() {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longName.append("\uD83C\uDFB5");
        }
        String name = RecordingFileNaming.buildName(longName.toString(), null, null, 0);

        assertTrue(name.getBytes(StandardCharsets.UTF_8).length
                <= RecordingFileNaming.MAX_NAME_BYTES);
    }

    @Test
    void aCharacterIsNeverCutInHalf() {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longName.append("\uD83C\uDFB5");
        }
        String name = RecordingFileNaming.buildName(longName.toString(), null, null, 0);

        assertNoCharacterIsCutInHalf(name);
    }

    @Test
    void aCharacterIsNotCutInHalfWhenTheNameIsCutInTheMiddle() {
        // The name of the artist makes the place of the cut fall between two
        // characters of one character, so the character must not be cut.
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longName.append("\uD83C\uDFB5");
        }
        String name = RecordingFileNaming.buildName(null, "AB", longName.toString(), 0);

        assertNoCharacterIsCutInHalf(name);
    }

    private static void assertNoCharacterIsCutInHalf(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isHighSurrogate(c)) {
                assertTrue(i + 1 < name.length() && Character.isLowSurrogate(name.charAt(i + 1)),
                        "the name must not carry half a character");
            }
            if (Character.isLowSurrogate(c)) {
                assertTrue(i > 0 && Character.isHighSurrogate(name.charAt(i - 1)),
                        "the name must not carry half a character");
            }
        }
    }

    @Test
    void aShortNameIsNotChanged() {
        String name = RecordingFileNaming.buildName("Radio Example", "Pink Floyd", "Money", 0);

        assertTrue(name.startsWith("Pink Floyd - Money"));
        assertTrue(name.getBytes(StandardCharsets.UTF_8).length
                <= RecordingFileNaming.MAX_NAME_BYTES);
    }
}
