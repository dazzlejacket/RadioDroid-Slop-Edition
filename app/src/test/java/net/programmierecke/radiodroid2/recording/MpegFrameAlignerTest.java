package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The search for the beginning of a frame of audio.
 */
class MpegFrameAlignerTest {

    private static byte[] bytes(int... values) {
        final byte[] data = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            data[i] = (byte) values[i];
        }
        return data;
    }

    /** A frame of the audio of MPEG, layer 3, 128 kbit/s, 44100 Hz. */
    private static byte[] mpegFrame() {
        return bytes(0xFF, 0xFB, 0x90, 0x00);
    }

    @Test
    void theBeginningOfTheStreamIsFound() {
        final byte[] data = mpegFrame();
        assertEquals(0, MpegFrameAligner.findFrameStart(data, 0, data.length));
    }

    @Test
    void theBeginningOfAFrameBehindSomeOtherBytesIsFound() {
        final byte[] data = bytes(0x11, 0x22, 0x33, 0x44, 0x55, 0xFF, 0xFB, 0x90, 0x00);
        assertEquals(5, MpegFrameAligner.findFrameStart(data, 0, data.length));
    }

    @Test
    void bytesThatOnlyLookLikeAFrameAreNotTakenForOne() {
        // The version 01 is not allowed, so this is not a frame of MPEG.
        final byte[] data = bytes(0xFF, 0xEB, 0x90, 0x00);
        assertFalse(MpegFrameAligner.isMpegAudioFrame(data, 0));
        assertEquals(-1, MpegFrameAligner.findFrameStart(data, 0, data.length));
    }

    @Test
    void aBrokenRateIsNotAFrame() {
        // The rate 1111 means that the header is broken.
        final byte[] data = bytes(0xFF, 0xFB, 0xF0, 0x00);
        assertFalse(MpegFrameAligner.isMpegAudioFrame(data, 0));
    }

    @Test
    void aReservedRateOfTheSamplesIsNotAFrame() {
        // The rate of the samples 11 is not allowed.
        final byte[] data = bytes(0xFF, 0xFB, 0x9C, 0x00);
        assertFalse(MpegFrameAligner.isMpegAudioFrame(data, 0));
    }

    @Test
    void aFrameOfAacIsFound() {
        final byte[] data = bytes(0x11, 0x22, 0xFF, 0xF1, 0x50, 0x80, 0x01, 0xFC, 0x00);
        assertEquals(2, MpegFrameAligner.findFrameStart(data, 0, data.length));
    }
    @Test
    void aFrameOfAacWithTooShortALengthIsNotAFrame() {
        final byte[] data = bytes(0xFF, 0xF1, 0x50, 0x80, 0x00, 0x00, 0x00);
        assertFalse(MpegFrameAligner.isAdtsFrame(data, 0, data.length));
    }

    @Test
    void aStreamWithoutAFrameGivesNothing() {
        final byte[] data = bytes(1, 2, 3, 4, 5, 6, 7, 8);
        assertEquals(-1, MpegFrameAligner.findFrameStart(data, 0, data.length));
    }

    @Test
    void nothingGivesNothing() {
        assertEquals(-1, MpegFrameAligner.findFrameStart(null, 0, 0));
        assertEquals(-1, MpegFrameAligner.findFrameStart(new byte[0], 0, 0));
    }

    @Test
    void aFrameIsOnlyFoundInsideTheGivenLength() {
        final byte[] data = bytes(0xFF, 0xFB, 0x90, 0x00);
        assertEquals(-1, MpegFrameAligner.findFrameStart(data, 0, 2));
    }

    @Test
    void theSearchIsBounded() {
        // A stream with a sync byte far away is not searched through the
        // whole stream.
        final byte[] data = new byte[MpegFrameAligner.SEARCH_LIMIT + 100];
        data[MpegFrameAligner.SEARCH_LIMIT + 50] = (byte) 0xFF;
        assertEquals(-1, MpegFrameAligner.findFrameStart(data, 0, data.length));
        assertTrue(MpegFrameAligner.SEARCH_LIMIT < data.length);
    }
}
