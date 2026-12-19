package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The songs of a recording and the moment at which each of them begins.
 */
class RecordingTimelineTest {

    /**
     * A station that says nothing gives a recording without songs.
     */
    @Test
    void aStationThatSaysNothingGivesNoSong() {
        final RecordingTimeline timeline = new RecordingTimeline();
        assertTrue(timeline.isEmpty());
        assertEquals(0, timeline.size());
        assertFalse(timeline.add(1000L, "Artist", ""));
        assertFalse(timeline.add(1000L, "Artist", null));
        assertFalse(timeline.add(1000L, null, null));
        assertTrue(timeline.isEmpty());
    }

    /**
     * A song without an artist is kept - many stations send only the title.
     */
    @Test
    void aSongWithoutAnArtistIsKept() {
        final RecordingTimeline timeline = new RecordingTimeline();
        assertTrue(timeline.add(0L, null, "Money"));
        assertEquals(1, timeline.size());
        assertEquals("", timeline.getEntries().get(0).artist);
        assertEquals("Money", timeline.getEntries().get(0).title);
    }

    /**
     * The station says the name of the song again and again. Only the
     * change of the name is a new song.
     */
    @Test
    void theRepetitionOfANameIsNotANewSong() {
        final RecordingTimeline timeline = new RecordingTimeline();
        assertTrue(timeline.add(0L, "Pink Floyd", "Money"));
        assertFalse(timeline.add(1000L, "Pink Floyd", "Money"));
        assertFalse(timeline.add(1500L, "Pink Floyd", "Money"));
        // A station that repeats its tags every two or three seconds must
        // not create another row for the same song.
        assertFalse(timeline.add(3000L, "Pink Floyd", "Money"));
        assertFalse(timeline.add(10000L, "Pink Floyd", "Money"));
        assertEquals(1, timeline.size());

        // A different song is a new row.
        assertTrue(timeline.add(200000L, "Pink Floyd", "Us and Them"));
        assertEquals(2, timeline.size());
    }

    /**
     * The same song that comes back after a long time is a new song: the
     * station plays it twice.
     */
    @Test
    void theSameSongAfterALongTimeIsANewSong() {
        final RecordingTimeline timeline = new RecordingTimeline();
        assertTrue(timeline.add(0L, "Pink Floyd", "Money"));
        assertTrue(timeline.add(600000L, "Pink Floyd", "Money"));
        assertEquals(2, timeline.size());
    }

    /**
     * The first song begins at the beginning of the recording, even when the
     * station says its name a little later.
     */
    @Test
    void theFirstSongBeginsAtTheBeginningOfTheRecording() {
        final RecordingTimeline timeline = new RecordingTimeline();
        assertTrue(timeline.add(5000L, "Radio", "Show"));
        assertEquals(0L, timeline.getEntries().get(0).offsetMillis);
    }

    /**
     * The length of a song is the time until the next one.
     */
    @Test
    void theLengthOfASongIsTheTimeUntilTheNextOne() {
        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, "A", "One");
        timeline.add(180000L, "B", "Two");
        assertEquals(180000L,
                timeline.getEntries().get(0).getDurationMillis(180000L));
        assertEquals(0L, timeline.getEntries().get(1).getDurationMillis(180000L));
    }

    /**
     * The cue sheet names the file and every song with its moment.
     */
    @Test
    void theCueSheetNamesTheFileAndEverySong() {
        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, "Pink Floyd", "Money");
        timeline.add(180000L, "Pink Floyd", "Us and Them");

        final String cue = timeline.toCueSheet("Show.mp3");
        assertTrue(cue.contains("FILE \"Show.mp3\" WAVE"), cue);
        assertTrue(cue.contains("TRACK 01 AUDIO"), cue);
        assertTrue(cue.contains("TRACK 02 AUDIO"), cue);
        assertTrue(cue.contains("TITLE \"Money\""), cue);
        assertTrue(cue.contains("PERFORMER \"Pink Floyd\""), cue);
        assertTrue(cue.contains("INDEX 01 00:00:00"), cue);
        assertTrue(cue.contains("INDEX 01 03:00:00"), cue);
    }

    /**
     * A quote in the name of a song must not break the cue sheet.
     */
    @Test
    void aQuoteInTheNameDoesNotBreakTheCueSheet() {
        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, "AC/DC", "Back \"in\" Black");
        final String cue = timeline.toCueSheet("Show.mp3");
        assertTrue(cue.contains("TITLE \"Back 'in' Black\""), cue);
    }

    /**
     * The list for a person to read carries the moment and the length.
     */
    @Test
    void theListCarriesTheMomentAndTheLength() {
        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, "Pink Floyd", "Money");
        timeline.add(180000L, "Pink Floyd", "Us and Them");

        final String text = timeline.toPlainText();
        assertTrue(text.contains("00:00  Pink Floyd - Money  (03:00)"), text);
        assertTrue(text.contains("03:00  Pink Floyd - Us and Them"), text);
    }

    /**
     * A moment is written as the minutes and the seconds, and as the hours,
     * the minutes and the seconds of a cue sheet.
     */
    @Test
    void theMomentIsWrittenInBothWays() {
        assertEquals("00:00", RecordingTimeline.formatTheTime(0L));
        assertEquals("03:00", RecordingTimeline.formatTheTime(180000L));
        assertEquals("1:00:00", RecordingTimeline.formatTheTime(3600000L));
        assertEquals("03:00:00", RecordingTimeline.formatForACueSheet(180000L));
        assertEquals("60:00:00", RecordingTimeline.formatForACueSheet(3600000L));
        assertEquals("00:25:00", RecordingTimeline.formatForACueSheet(25000L));
        assertEquals("00:49:22", RecordingTimeline.formatForACueSheet(49300L));
    }

    /**
     * The list of the songs cannot be changed from the outside.
     */
    @Test
    void theListOfTheSongsCannotBeChanged() {
        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, "A", "One");
        try {
            timeline.getEntries().add(new RecordingTimeline.Entry(1L, RecordingTimeline.NO_BYTE_OFFSET, "B", "Two"));
            throw new IllegalStateException("the list was changed");
        } catch (UnsupportedOperationException expected) {
            // The list is a picture of the timeline, not the timeline itself.
        }
        assertEquals(1, timeline.size());
    }

    /**
     * The place of a song in the file is kept.
     */
    @Test
    void thePlaceOfASongInTheFileIsKept() {
        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, 1234L, "Pink Floyd", "Money");
        timeline.add(5000L, 5678L, "Pink Floyd", "Us and Them");

        assertEquals(1234L, timeline.getEntries().get(0).byteOffset);
        assertEquals(5678L, timeline.getEntries().get(1).byteOffset);
    }

    /**
     * A song whose place is not known says so.
     */
    @Test
    void thePlaceOfASongCanBeUnknown() {
        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, "Pink Floyd", "Money");

        assertEquals(RecordingTimeline.NO_BYTE_OFFSET,
                timeline.getEntries().get(0).byteOffset);
    }

    /**
     * The times of the songs are the times of the audio.
     *
     * <p>The clock counts the seconds that a stream that broke is missing
     * from the file. The frames of the file do not miss them, and the time of
     * a song has to be the moment at which the song is really heard.</p>
     */
    @Test
    void theTimesOfTheSongsAreTheTimesOfTheAudio() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = new byte[417];
        frame[0] = (byte) 0xFF;
        frame[1] = (byte) 0xFB;
        frame[2] = (byte) 0x90;
        frame[3] = (byte) 0x00;
        for (int i = 0; i < 100; i++) {
            timing.add(frame, 0, frame.length);
        }
        final long millisOfAFrame = (1152L * 1000L) / 44100L;

        final RecordingTimeline timeline = new RecordingTimeline();
        // The clock says that the second song begins after ten seconds, but
        // the file says that it begins at the sixtieth frame.
        timeline.add(0L, 0L, "Pink Floyd", "Money");
        timeline.add(10000L, 60L * 417L, "Pink Floyd", "Us and Them");

        final RecordingTimeline aligned = timeline.withTheTimesOfTheAudio(timing, 0L);

        assertEquals(2, aligned.size());
        assertEquals(0L, aligned.getEntries().get(0).offsetMillis);
        assertEquals(60L * millisOfAFrame, aligned.getEntries().get(1).offsetMillis);
    }

    /**
     * The bytes that stand in front of the audio are taken into account.
     */
    @Test
    void theBytesThatStandInFrontOfTheAudioAreTakenIntoAccount() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = new byte[417];
        frame[0] = (byte) 0xFF;
        frame[1] = (byte) 0xFB;
        frame[2] = (byte) 0x90;
        frame[3] = (byte) 0x00;
        for (int i = 0; i < 10; i++) {
            timing.add(frame, 0, frame.length);
        }

        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, 0L, "Pink Floyd", "Money");

        // The file begins with a tag of 100 bytes, so the first frame of the
        // audio begins at the hundredth byte.
        final RecordingTimeline aligned = timeline.withTheTimesOfTheAudio(timing, 100L);

        assertEquals(0L, aligned.getEntries().get(0).offsetMillis);
    }

    /**
     * When the frames of the file are not known, the time of the clock is
     * kept. A time that is not known is better than a time that is wrong.
     */
    @Test
    void aTimeThatIsNotKnownIsTheTimeOfTheClock() {
        final RecordingTimeline timeline = new RecordingTimeline();
        timeline.add(0L, 100L, "Pink Floyd", "Money");
        timeline.add(10000L, 200L, "Pink Floyd", "Us and Them");

        final RecordingTimeline aligned =
                timeline.withTheTimesOfTheAudio(AudioFrameTiming.unknown(), 0L);

        assertEquals(10000L, aligned.getEntries().get(1).offsetMillis);
    }
}
