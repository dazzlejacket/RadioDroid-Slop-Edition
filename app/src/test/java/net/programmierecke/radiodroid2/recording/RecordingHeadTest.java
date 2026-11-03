package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

/**
 * The first bytes of a recording, held back until the container of the
 * stream is known.
 */
class RecordingHeadTest {

    private static byte[] filled(int count, int value) {
        final byte[] data = new byte[count];
        java.util.Arrays.fill(data, (byte) value);
        return data;
    }

    @Test
    void theHeadIsNotFullBeforeItHasEnoughBytes() {
        final RecordingHead head = new RecordingHead();

        assertFalse(head.isFull());
        assertEquals(0, head.length());

        head.take(filled(100, 1), 0, 100);

        assertFalse(head.isFull());
        assertEquals(100, head.length());
    }

    @Test
    void theHeadIsFullAfterEnoughBytes() {
        final RecordingHead head = new RecordingHead();

        head.take(filled(RecordingHead.LENGTH, 1), 0, RecordingHead.LENGTH);

        assertTrue(head.isFull());
        assertEquals(RecordingHead.LENGTH, head.length());
    }

    @Test
    void theHeadTakesOnlyWhatIsMissing() {
        final RecordingHead head = new RecordingHead();

        // The head takes what it has room for, and no more.
        assertEquals(400, head.take(filled(400, 1), 0, 400));
        assertEquals(400, head.length());

        // The rest of the piece fills the head.
        assertEquals(RecordingHead.LENGTH - 400, head.take(filled(400, 1), 0, 400));
        assertEquals(RecordingHead.LENGTH, head.length());

        // The head is full, so it takes nothing more.
        assertEquals(0, head.take(filled(400, 2), 0, 400));
        assertEquals(RecordingHead.LENGTH, head.length());
    }

    @Test
    void theBytesThatAreNotTakenAreNotLost() {
        // This is the rule that was broken: the bytes behind the head were
        // written a second time, and the file was broken.
        final RecordingHead head = new RecordingHead();
        final byte[] piece = filled(2000, 7);

        final int taken = head.take(piece, 0, piece.length);

        assertEquals(RecordingHead.LENGTH, taken);
        assertEquals(RecordingHead.LENGTH, head.length());

        // The file is the head, and then the bytes behind the head.
        final ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.write(head.bytes(), 0, head.length());
        file.write(piece, taken, piece.length - taken);

        final byte[] expected = new byte[piece.length];
        System.arraycopy(piece, 0, expected, 0, piece.length);
        assertArrayEquals(expected, file.toByteArray());
    }

    @Test
    void theBytesOfTheHeadAreTheBytesOfTheStream() {
        final RecordingHead head = new RecordingHead();
        final byte[] piece = filled(600, 3);

        head.take(piece, 0, 600);

        assertArrayEquals(filled(RecordingHead.LENGTH, 3), head.bytes());
    }

    @Test
    void theFirstFrameOfTheAudioIsFound() {
        final RecordingHead head = new RecordingHead();

        // Ninety-five bytes that are not a frame, and then a frame of the
        // audio of MPEG.
        final byte[] piece = new byte[95 + 4];
        final byte[] frame = new byte[] { (byte) 0xFF, (byte) 0xFB, (byte) 0x90, 0x00 };
        System.arraycopy(frame, 0, piece, 95, 4);

        head.take(piece, 0, piece.length);

        assertEquals(95, head.firstFrameStart());
    }

    @Test
    void theSearchForTheFrameBeginsBehindATagOfTheId3Kind() {
        final RecordingHead head = new RecordingHead();

        // A tag of the id3 kind: ten bytes of a header, ten bytes of content.
        // Inside the content stands something that looks like a frame of the
        // audio of MPEG, so that the search has something to walk over.
        final byte[] tag = new byte[20];
        tag[0] = 'I';
        tag[1] = 'D';
        tag[2] = '3';
        tag[9] = 10;
        final byte[] frame = new byte[] { (byte) 0xFF, (byte) 0xFB, (byte) 0x90, 0x00 };
        System.arraycopy(frame, 0, tag, 10, 4);

        // The real frame stands behind the tag.
        final byte[] piece = new byte[20 + 4];
        System.arraycopy(tag, 0, piece, 0, tag.length);
        System.arraycopy(frame, 0, piece, 20, 4);

        head.take(piece, 0, piece.length);

        assertEquals(20, head.firstFrameStart());
    }

    @Test
    void aHeadWithoutAFrameHasNoFirstFrame() {
        final RecordingHead head = new RecordingHead();

        head.take(filled(600, 0), 0, 600);

        assertEquals(-1, head.firstFrameStart());
    }
}
