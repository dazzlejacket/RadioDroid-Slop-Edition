package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The time of the places of an audio file.
 *
 * <p>The time of a recording is the time of the frames of the file, and not
 * the time of the clock. This test builds the frames of an MPEG stream and
 * of an AAC stream and checks that the class knows the time of the places of
 * the file.</p>
 */
class AudioFrameTimingTest {

    /**
     * The header of a frame of the audio of MPEG: MPEG1, the layer III,
     * 128 kbit/s and 44100 Hz.
     */
    private static final byte[] MPEG_HEADER = {
            (byte) 0xFF, (byte) 0xFB, (byte) 0x90, (byte) 0x00
    };

    /** The length of a frame of the audio of MPEG with that header. */
    private static final int MPEG_FRAME_LENGTH = 417;

    /** The time of a frame of the audio of MPEG with that header. */
    private static final long MPEG_FRAME_MILLIS = (1152L * 1000L) / 44100L;

    /**
     * A frame of the audio of MPEG with the header and the given number of
     * bytes.
     */
    private static byte[] mpegFrame(int totalLength) {
        final byte[] frame = new byte[Math.max(4, totalLength)];
        System.arraycopy(MPEG_HEADER, 0, frame, 0, MPEG_HEADER.length);
        return frame;
    }

    /**
     * A frame of AAC with the header and the given number of bytes.
     */
    private static byte[] aacFrame(int totalLength) {
        final byte[] frame = new byte[Math.max(7, totalLength)];
        frame[0] = (byte) 0xFF;
        frame[1] = (byte) 0xF1;
        frame[2] = (byte) 0x51;
        frame[3] = (byte) 0x80;
        frame[4] = (byte) ((totalLength >> 3) & 0xFF);
        frame[5] = (byte) (((totalLength & 0x07) << 5) | 0x1F);
        frame[6] = (byte) 0xFC;
        return frame;
    }

    @Test
    void anEmptyClassKnowsNoTime() {
        final AudioFrameTiming timing = new AudioFrameTiming();

        assertFalse(timing.knowsTheTime());
        assertEquals(0L, timing.getTotalMillis());
        assertEquals(0L, timing.millisAt(1000L));
    }

    @Test
    void theTimeOfAMpegFileIsTheTimeOfItsFrames() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = mpegFrame(MPEG_FRAME_LENGTH);

        for (int i = 0; i < 10; i++) {
            timing.add(frame, 0, frame.length);
        }

        assertTrue(timing.knowsTheTime());
        assertEquals(AudioFrameTiming.Kind.MPEG, timing.getKind());
        assertEquals(10 * MPEG_FRAME_LENGTH, timing.getBytesSeen());
        assertEquals(10L * MPEG_FRAME_MILLIS, timing.getTotalMillis());
    }

    @Test
    void theBeginningOfTheFileIsTheBeginningOfTheRecording() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = mpegFrame(MPEG_FRAME_LENGTH);

        timing.add(frame, 0, frame.length);

        assertEquals(0L, timing.millisAt(0L));
        assertEquals(0L, timing.millisAt(10L));
    }

    @Test
    void thePlaceOfTheSecondFrameIsTheTimeOfTheFirstFrame() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = mpegFrame(MPEG_FRAME_LENGTH);

        timing.add(frame, 0, frame.length);
        timing.add(frame, 0, frame.length);

        assertEquals(MPEG_FRAME_MILLIS, timing.millisAt(MPEG_FRAME_LENGTH));
    }

    @Test
    void theTimeInsideAFrameIsBetweenTheTimesOfItsEnds() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = mpegFrame(MPEG_FRAME_LENGTH);

        timing.add(frame, 0, frame.length);

        final long middle = timing.millisAt(MPEG_FRAME_LENGTH / 2);
        assertTrue(middle > 0L, "the middle of a frame is not the beginning of the file");
        assertTrue(middle < MPEG_FRAME_MILLIS, "the middle of a frame is not the end of the frame");
    }

    @Test
    void aPlaceBehindTheFileIsTheEndOfTheFile() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = mpegFrame(MPEG_FRAME_LENGTH);

        timing.add(frame, 0, frame.length);

        assertEquals(MPEG_FRAME_MILLIS, timing.millisAt(100000L));
    }

    @Test
    void theBytesThatAreNotAFrameAreSkipped() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = mpegFrame(MPEG_FRAME_LENGTH);
        final byte[] withRubbish = new byte[frame.length + 10];
        System.arraycopy(frame, 0, withRubbish, 10, frame.length);

        timing.add(withRubbish, 0, withRubbish.length);

        assertTrue(timing.knowsTheTime(), "the frames are found even when the stream begins with rubbish");
        assertEquals(MPEG_FRAME_MILLIS, timing.getTotalMillis());
    }

    @Test
    void aFrameThatIsSplitOverTwoPiecesIsStillFound() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = mpegFrame(MPEG_FRAME_LENGTH);

        // The first piece holds the header and a part of the frame, the
        // second piece holds the rest.
        timing.add(frame, 0, 100);
        timing.add(frame, 100, frame.length - 100);

        assertTrue(timing.knowsTheTime());
        assertEquals(MPEG_FRAME_MILLIS, timing.getTotalMillis());
    }

    @Test
    void theTimeOfAnAacFileIsTheTimeOfItsFrames() {
        final AudioFrameTiming timing = new AudioFrameTiming();
        final byte[] frame = aacFrame(100);

        for (int i = 0; i < 5; i++) {
            timing.add(frame, 0, frame.length);
        }

        assertTrue(timing.knowsTheTime());
        assertEquals(AudioFrameTiming.Kind.ADTS, timing.getKind());
        assertEquals(5L * ((1024L * 1000L) / 44100L), timing.getTotalMillis());
        assertEquals(5L * 100L, timing.getBytesSeen());
    }

    @Test
    void theKindOfTheFramesOfAContainerIsKnown() {
        assertEquals(AudioFrameTiming.Kind.MPEG,
                AudioFrameTiming.kindOf(AudioContainer.MP3));
        assertEquals(AudioFrameTiming.Kind.ADTS,
                AudioFrameTiming.kindOf(AudioContainer.AAC));
        assertEquals(AudioFrameTiming.Kind.NONE,
                AudioFrameTiming.kindOf(AudioContainer.OGG));
        assertEquals(AudioFrameTiming.Kind.NONE, AudioFrameTiming.kindOf(null));
    }

    @Test
    void aTimeThatIsNotKnownIsTheTimeOfTheClock() {
        final AudioFrameTiming timing = AudioFrameTiming.unknown();

        assertEquals(4711L, timing.millisAt(1000L, 4711L));
    }
}
