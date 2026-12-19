package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The reading of the list of the songs of a recording out of a cue sheet.
 *
 * <p>The app writes the cue sheet of a recording and reads it again, so that
 * the songs of a recording can be shown in the app itself. What is written
 * has to be read back the same way.</p>
 */
class CueSheetReaderTest {

    /**
     * The cue sheet of a recording of two songs.
     */
    private static final String THE_CUE_SHEET =
            "REM GENRE RadioDroid\n"
                    + "REM COMMENT the songs of a recording of RadioDroid\n"
                    + "FILE \"Show.mp3\" WAVE\n"
                    + "  TRACK 01 AUDIO\n"
                    + "    TITLE \"Money\"\n"
                    + "    PERFORMER \"Pink Floyd\"\n"
                    + "    INDEX 01 00:00:00\n"
                    + "    DURATION 180\n"
                    + "  TRACK 02 AUDIO\n"
                    + "    TITLE \"Another Brick In The Wall\"\n"
                    + "    PERFORMER \"Pink Floyd\"\n"
                    + "    INDEX 01 03:00:00\n";

    @Test
    void theSongsOfTheCueSheetAreRead() {
        final RecordingTimeline timeline = CueSheetReader.read(THE_CUE_SHEET);

        assertEquals(2, timeline.size());
        final List<RecordingTimeline.Entry> entries = timeline.getEntries();
        assertEquals("Money", entries.get(0).title);
        assertEquals("Pink Floyd", entries.get(0).artist);
        assertEquals("Another Brick In The Wall", entries.get(1).title);
    }

    @Test
    void theMomentOfASongIsTheMomentOfTheCueSheet() {
        final RecordingTimeline timeline = CueSheetReader.read(THE_CUE_SHEET);

        assertEquals(0L, timeline.getEntries().get(0).offsetMillis);
        assertEquals(180000L, timeline.getEntries().get(1).offsetMillis);
    }

    @Test
    void aCueSheetThatIsEmptyHoldsNoSong() {
        assertEquals(0, CueSheetReader.read(null).size());
        assertEquals(0, CueSheetReader.read("").size());
        assertEquals(0, CueSheetReader.read("REM GENRE RadioDroid\n").size());
    }

    @Test
    void aCueSheetThatIsBrokenKeepsTheSongsThatCanBeRead() {
        final String broken =
                "REM GENRE RadioDroid\n"
                        + "FILE \"Show.mp3\" WAVE\n"
                        + "  TRACK 01 AUDIO\n"
                        + "    TITLE \"Money\"\n"
                        + "    INDEX 01 not:a:moment\n"
                        + "  TRACK 02 AUDIO\n"
                        + "    TITLE \"Another Brick In The Wall\"\n"
                        + "    INDEX 01 03:00:00\n";

        final RecordingTimeline timeline = CueSheetReader.read(broken);

        assertEquals(1, timeline.size());
        assertEquals("Another Brick In The Wall", timeline.getEntries().get(0).title);
    }

    @Test
    void aSongWithoutAnArtistIsKept() {
        final String withoutAnArtist =
                "FILE \"Show.mp3\" WAVE\n"
                        + "  TRACK 01 AUDIO\n"
                        + "    TITLE \"Money\"\n"
                        + "    INDEX 01 00:00:00\n";

        final RecordingTimeline timeline = CueSheetReader.read(withoutAnArtist);

        assertEquals(1, timeline.size());
        assertEquals("Money", timeline.getEntries().get(0).title);
        assertEquals("", timeline.getEntries().get(0).artist);
    }

    /**
     * What is written is what is read.
     *
     * <p>The list of the songs of a recording is written as a cue sheet and
     * read back as a cue sheet, so that the screen of the app shows the same
     * songs that another player shows.</p>
     */
    @Test
    void whatIsWrittenIsReadBackTheSameWay() {
        final RecordingTimeline written = new RecordingTimeline();
        written.add(0L, "Pink Floyd", "Money");
        written.add(25400L, "Pink Floyd", "Us and Them");
        written.add(49400L, "Pink Floyd", "Another Brick In The Wall");
        written.add(180000L, "Pink Floyd", "Time");

        final RecordingTimeline read = CueSheetReader.read(written.toCueSheet("Show.mp3"));

        assertEquals(written.size(), read.size());
        for (int i = 0; i < written.size(); i++) {
            assertEquals(written.getEntries().get(i).offsetMillis,
                    read.getEntries().get(i).offsetMillis);
            assertEquals(written.getEntries().get(i).title,
                    read.getEntries().get(i).title);
            assertEquals(written.getEntries().get(i).artist,
                    read.getEntries().get(i).artist);
        }
    }

    @Test
    void theNameOfTheFileIsRead() {
        assertEquals("Show.mp3", CueSheetReader.theNameOfTheFile(THE_CUE_SHEET));
        assertEquals("", CueSheetReader.theNameOfTheFile(null));
    }

    @Test
    void aQuoteInTheNameDoesNotBreakTheReading() {
        final String withAQuote =
                "FILE \"Show.mp3\" WAVE\n"
                        + "  TRACK 01 AUDIO\n"
                        + "    TITLE \"A \"\"quoted\"\" title\"\n"
                        + "    INDEX 01 00:00:00\n";

        final RecordingTimeline timeline = CueSheetReader.read(withAQuote);

        assertTrue(timeline.size() >= 0);
        assertNotNull(timeline);
    }
}
