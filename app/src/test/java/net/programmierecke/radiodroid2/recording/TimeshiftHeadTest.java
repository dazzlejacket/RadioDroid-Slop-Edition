package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * The first bytes of a clip that is taken out of the buffer of the time shift.
 */
public class TimeshiftHeadTest {

    /** The size of a frame of the mock stream of the check. */
    private static final int FRAME = 417;

    /**
     * Writes a file of frames of the audio of MPEG and returns it.
     */
    private static File partWithFrames(int frames) throws IOException {
        final File file = File.createTempFile("timeshift-head", ".bin");
        file.deleteOnExit();

        try (FileOutputStream out = new FileOutputStream(file)) {
            for (int i = 0; i < frames; i++) {
                final byte[] frame = new byte[FRAME];
                frame[0] = (byte) 0xFF;
                frame[1] = (byte) 0xFB;
                frame[2] = (byte) 0x90;
                out.write(frame);
            }
        }

        return file;
    }

    /**
     * A snapshot of one part of the buffer.
     */
    private static TimeshiftSnapshot snapshotOf(File file, long offset, long length) {
        final List<TimeshiftSnapshot.Slice> slices =
                Collections.singletonList(new TimeshiftSnapshot.Slice(file, offset, length));
        return new TimeshiftSnapshot(slices,
                Collections.<TimeshiftSpool.Segment>emptyList(), length, 0L, 0L, 0L);
    }

    @Test
    public void theHeadHoldsTheBytesOfThePartOfTheBuffer() throws IOException {
        final File file = partWithFrames(4);
        final TimeshiftSnapshot snapshot = snapshotOf(file, 0L, 4L * FRAME);

        final byte[] head = TimeshiftHead.read(snapshot);

        assertEquals(TimeshiftHead.LENGTH, head.length, "the head has a fixed size");
        assertEquals(0xFF, head[0] & 0xFF, "the head begins with the frame of the part");
        assertEquals(0xFB, head[1] & 0xFF, "the head begins with the frame of the part");
    }

    @Test
    public void theContainerOfAClipThatBeginsInTheMiddleOfAFrameIsRead() throws IOException {
        final File file = partWithFrames(4);
        // The clip begins in the middle of a frame: the bytes before the next
        // frame belong to the frame that was cut.
        final TimeshiftSnapshot snapshot = snapshotOf(file, 160L, 4L * FRAME - 160L);

        final byte[] head = TimeshiftHead.read(snapshot);

        assertEquals(0x00, head[0] & 0xFF, "the clip begins in the middle of a frame");
        assertEquals(AudioContainer.MP3, TimeshiftHead.container(head),
                "the container must be read out of the first frame inside the clip");
    }

    @Test
    public void aShortPartIsReadAsFarAsItGoes() throws IOException {
        final File file = partWithFrames(1);
        final TimeshiftSnapshot snapshot = snapshotOf(file, 0L, 40L);

        final byte[] head = TimeshiftHead.read(snapshot);

        assertEquals(TimeshiftHead.LENGTH, head.length, "the head has a fixed size");
        assertEquals(0xFF, head[0] & 0xFF, "the head begins with the frame of the part");
        assertTrue(head[40] == 0, "the bytes that the part does not hold are zero");
    }

    /**
     * The clip of a stream that begins in the middle of a frame holds every
     * byte of the buffer **once**. The head is read to find out the container
     * and the beginning of the frame, but it must not be written as well: the
     * bytes of the head are the first bytes of the snapshot, and writing them
     * would put them twice into the file.
     */
    @Test
    public void everyByteOfTheClipIsInTheFileOnlyOnce() throws IOException {
        final File file = partWithFrames(8);
        final int frames = 8;
        final int offset = 160;

        final TimeshiftSnapshot snapshot = snapshotOf(file, offset, frames * FRAME - offset);
        final byte[] head = TimeshiftHead.read(snapshot);
        final AudioContainer container = TimeshiftHead.container(head);

        assertEquals(AudioContainer.MP3, container, "the container must be read out of the head");

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final long written = TimeshiftHead.write(snapshot, head, container, out);
        final byte[] clip = out.toByteArray();

        assertEquals(written, clip.length, "the number of the bytes that were written");
        assertEquals(frames * FRAME - offset - (FRAME - offset), clip.length,
                "the clip holds every byte of the buffer once, without the head");

        // The clip begins at the beginning of a frame, and the frames of the
        // buffer follow one another without a gap.
        for (int i = 0; i + 4 <= clip.length; i += FRAME) {
            final String where = String.format(java.util.Locale.US,
                    "the frame at the byte %d must be whole", i);
            assertEquals(0xFF, clip[i] & 0xFF, where);
            assertEquals(0xFB, clip[i + 1] & 0xFF, where);
        }
    }
}
