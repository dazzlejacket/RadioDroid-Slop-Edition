package net.programmierecke.radiodroid2.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

/**
 * The tag that names a recording in a file of audio.
 *
 * <p>The tag is written in front of the audio, and the audio itself is not
 * touched. Every byte of the broadcast of the station has to stay in the
 * file, and the tag has to be a tag that a player understands.</p>
 */
class Id3v2TagTest {

    @Test
    void theTagBeginsWithTheNameOfTheFormat() {
        final byte[] bytes = new Id3v2Tag("Money", "Pink Floyd", "RadioDroid", "x").toBytes();

        assertEquals('I', bytes[0]);
        assertEquals('D', bytes[1]);
        assertEquals('3', bytes[2]);
    }

    @Test
    void theSizeOfTheTagIsTheSizeOfItsBody() {
        final byte[] bytes = new Id3v2Tag("Money", "Pink Floyd", "RadioDroid", "x").toBytes();

        final int size = ((bytes[6] & 0x7F) << 21) | ((bytes[7] & 0x7F) << 14)
                | ((bytes[8] & 0x7F) << 7) | (bytes[9] & 0x7F);

        assertEquals(bytes.length - 10, size);
    }

    @Test
    void theTagHoldsTheNameOfTheRecording() {
        final byte[] bytes = new Id3v2Tag("Money", "Pink Floyd", "RadioDroid", "x").toBytes();
        final String text = new String(bytes, StandardCharsets.UTF_8);

        assertTrue(text.contains("TIT2"), "the tag has to hold the name of the recording");
        assertTrue(text.contains("TPE1"), "the tag has to hold the name of the artist");
        assertTrue(text.contains("TALB"), "the tag has to hold the name of the album");
        assertTrue(text.contains("Money"), "the tag has to hold the name of the recording");
        assertTrue(text.contains("Pink Floyd"), "the tag has to hold the name of the artist");
    }

    @Test
    void aTagThatSaysNothingIsEmpty() {
        final Id3v2Tag tag = new Id3v2Tag("", "", "", "");

        assertFalse(tag.saysSomething());
        assertEquals(10, tag.toBytes().length, "a tag without a text has only its head");
    }

    @Test
    void theNameOfTheStationIsTheNameOfTheArtist() {
        assertEquals("Radio 90.9", Id3v2Tag.theArtistOf("Radio 90.9"));
        assertEquals(Id3v2Tag.THE_ALBUM, Id3v2Tag.theArtistOf(""));
        assertEquals(Id3v2Tag.THE_ALBUM, Id3v2Tag.theArtistOf(null));
    }

    @Test
    void theSizeOfTheTagIsKnown() {
        final int size = Id3v2Tag.theSizeOf("Money", "Pink Floyd", "RadioDroid", "x");

        assertEquals(size, new Id3v2Tag("Money", "Pink Floyd", "RadioDroid", "x").toBytes().length);
    }

    @Test
    void theTextsOfTheTagAreInUtf8() {
        final byte[] bytes = new Id3v2Tag("Motörhead", "Pink Floyd", "RadioDroid", "x").toBytes();
        final String text = new String(bytes, StandardCharsets.UTF_8);

        assertTrue(text.contains("Motörhead"), "the texts of the tag are in UTF-8");
    }
}
