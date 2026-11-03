package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * The removal of the metadata frames out of the bytes of an icy stream.
 */
class IcyFrameStripperTest {

    private static byte[] bytes(int... values) {
        final byte[] data = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            data[i] = (byte) values[i];
        }
        return data;
    }

    /**
     * Builds a stream of four bytes of audio, then a metadata frame of one
     * block, then four bytes of audio again.
     */
    private static byte[] stream() {
        return bytes(
                1, 2, 3, 4,
                1, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31,
                5, 6, 7, 8);
    }

    @Test
    void theMetadataIsTakenOutAndTheAudioStays() throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final IcyFrameStripper stripper = new IcyFrameStripper(4);

        final int written = stripper.strip(stream(), 0, stream().length, out);

        assertEquals(8, written);
        assertArrayEquals(bytes(1, 2, 3, 4, 5, 6, 7, 8), out.toByteArray());
    }

    @Test
    void aStreamThatIsCutInPiecesGivesTheSameAudio() throws IOException {
        final byte[] data = stream();

        final ByteArrayOutputStream whole = new ByteArrayOutputStream();
        new IcyFrameStripper(4).strip(data, 0, data.length, whole);

        // The same stream, read in pieces of three bytes.
        final ByteArrayOutputStream pieces = new ByteArrayOutputStream();
        final IcyFrameStripper stripper = new IcyFrameStripper(4);
        for (int offset = 0; offset < data.length; offset += 3) {
            final int length = Math.min(3, data.length - offset);
            stripper.strip(data, offset, length, pieces);
        }

        assertArrayEquals(whole.toByteArray(), pieces.toByteArray());
    }

    @Test
    void aStreamWithoutMetadataKeepsEveryByte() throws IOException {
        final byte[] data = bytes(1, 2, 3, 4, 5, 6, 7, 8);

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final IcyFrameStripper stripper = new IcyFrameStripper(0);

        assertEquals(8, stripper.strip(data, 0, data.length, out));
        assertArrayEquals(data, out.toByteArray());
    }

    @Test
    void aMetadataFrameOfNoLengthIsSkippedAsWell() throws IOException {
        // Four bytes of audio, then a length byte of 0, then four bytes of
        // audio. The length byte itself is not audio.
        final byte[] data = bytes(1, 2, 3, 4, 0, 5, 6, 7, 8);

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        new IcyFrameStripper(4).strip(data, 0, data.length, out);

        assertArrayEquals(bytes(1, 2, 3, 4, 5, 6, 7, 8), out.toByteArray());
    }

    @Test
    void aBigMetadataFrameIsSkippedWhole() throws IOException {
        // Two blocks of metadata are 32 bytes.
        final byte[] data = new byte[2 + 1 + 32 + 2];
        data[0] = 1;
        data[1] = 2;
        data[2] = 2;
        data[35] = 9;
        data[36] = 10;

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        new IcyFrameStripper(2).strip(data, 0, data.length, out);

        assertArrayEquals(bytes(1, 2, 9, 10), out.toByteArray());
    }

    @Test
    void aStreamWithMetadataIsToldSo() {
        assertTrue(new IcyFrameStripper(4).hasMetadata());
        assertFalse(new IcyFrameStripper(0).hasMetadata());
    }

    @Test
    void aFreshMachineStandsAtTheStartOfAnAudioSegment() {
        assertTrue(new IcyFrameStripper(4).atAudioSegmentStart());
    }

    @Test
    void theAudioIsGivenInPiecesToTheSink() throws IOException {
        final byte[] data = stream();

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final IcyFrameStripper stripper = new IcyFrameStripper(4);

        final int written = stripper.strip(data, 0, data.length,
                (bytes, offset, length) -> out.write(bytes, offset, length));

        assertEquals(8, written);
        assertArrayEquals(bytes(1, 2, 3, 4, 5, 6, 7, 8), out.toByteArray());
    }

    /**
     * Builds a stream of eight segments of sixteen bytes of audio, where
     * every segment is followed by a metadata frame of one block.
     *
     * @return the stream and the audio that it carries.
     */
    private static byte[][] longStream() {
        final int segments = 8;
        final int audioOfSegment = 16;
        final byte[] stream = new byte[segments * (audioOfSegment + 1 + 16)];
        final byte[] audio = new byte[segments * audioOfSegment];

        int at = 0;
        for (int segment = 0; segment < segments; segment++) {
            for (int i = 0; i < audioOfSegment; i++) {
                stream[at++] = (byte) (segment * 31 + i);
                audio[segment * audioOfSegment + i] = (byte) (segment * 31 + i);
            }
            // The length byte says that the metadata has one block of
            // sixteen bytes.
            stream[at++] = 1;
            for (int i = 0; i < 16; i++) {
                stream[at++] = (byte) 0x80;
            }
        }

        return new byte[][]{stream, audio};
    }

    @Test
    void everyWayOfCuttingTheStreamGivesTheSameAudio() throws IOException {
        final byte[][] built = longStream();
        final byte[] stream = built[0];
        final byte[] audio = built[1];

        // The stream is cut in pieces of every size, and in pieces of mixed
        // sizes. The audio that comes out has to be the same every time: a
        // byte that is left out makes a recording that no player reads.
        for (int piece = 1; piece <= stream.length; piece++) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final IcyFrameStripper stripper = new IcyFrameStripper(16);

            for (int offset = 0; offset < stream.length; offset += piece) {
                final int length = Math.min(piece, stream.length - offset);
                stripper.strip(stream, offset, length, out);
            }

            assertArrayEquals(audio, out.toByteArray(),
                    "the audio is wrong when the stream is cut in pieces of " + piece);
        }
    }

    @Test
    void aShortPieceInsideTheMetadataDoesNotCostAudio() throws IOException {
        final byte[][] built = longStream();
        final byte[] stream = built[0];
        final byte[] audio = built[1];

        // The stream arrives in pieces that end inside the metadata, so that
        // the machine has to remember how much of the metadata is left.
        final int[] pieces = {16, 1, 2, 3, 17, 1, 40, 1, 1, 1, 60, 5, 7, 1};

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final IcyFrameStripper stripper = new IcyFrameStripper(16);

        int offset = 0;
        int number = 0;
        while (offset < stream.length) {
            final int length = Math.min(pieces[number % pieces.length], stream.length - offset);
            stripper.strip(stream, offset, length, out);
            offset += length;
            number++;
        }

        assertArrayEquals(audio, out.toByteArray());
    }
}
