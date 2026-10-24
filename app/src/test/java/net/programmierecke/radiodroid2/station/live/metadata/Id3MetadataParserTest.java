package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import androidx.media3.common.Metadata;
import androidx.media3.extractor.metadata.id3.TextInformationFrame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

/**
 * Regression tests for the reader of the ID3 tags of a stream.
 */
class Id3MetadataParserTest {

    private static Metadata metadataOf(TextInformationFrame... frames) {
        return new Metadata(frames);
    }

    @Test
    @DisplayName("The title and the artist are read from the ID3 tags")
    void titleAndArtistAreRead() {
        Metadata metadata = metadataOf(
                new TextInformationFrame(Id3MetadataParser.FRAME_ARTIST, null, "Pink Floyd"),
                new TextInformationFrame(Id3MetadataParser.FRAME_TITLE, null, "Time"));

        Map<String, String> result = Id3MetadataParser.parse(metadata);

        assertEquals("Pink Floyd", result.get(Id3MetadataParser.KEY_ARTIST));
        assertEquals("Time", result.get(Id3MetadataParser.KEY_TITLE));
    }

    @Test
    @DisplayName("The album artist is used when there is no artist")
    void albumArtistIsUsedAsFallback() {
        Metadata metadata = metadataOf(
                new TextInformationFrame(Id3MetadataParser.FRAME_ALBUM_ARTIST, null, "Various Artists"),
                new TextInformationFrame(Id3MetadataParser.FRAME_TITLE, null, "Time"));

        Map<String, String> result = Id3MetadataParser.parse(metadata);

        assertEquals("Various Artists", result.get(Id3MetadataParser.KEY_ARTIST));
    }

    @Test
    @DisplayName("A user text frame with the description artist is used")
    void userTextFrameIsUsed() {
        Metadata metadata = metadataOf(
                new TextInformationFrame(Id3MetadataParser.FRAME_USER_TEXT, "artist", "Pink Floyd"),
                new TextInformationFrame(Id3MetadataParser.FRAME_TITLE, null, "Time"));

        Map<String, String> result = Id3MetadataParser.parse(metadata);

        assertEquals("Pink Floyd", result.get(Id3MetadataParser.KEY_ARTIST));
        assertEquals("Time", result.get(Id3MetadataParser.KEY_TITLE));
    }

    @Test
    @DisplayName("Metadata without ID3 tags produces an empty result")
    void metadataWithoutId3IsEmpty() {
        assertTrue(Id3MetadataParser.parse(null).isEmpty());
        assertTrue(Id3MetadataParser.parse(new Metadata()).isEmpty());
    }

    @Test
    @DisplayName("An empty ID3 value is ignored")
    void emptyValueIsIgnored() {
        Metadata metadata = metadataOf(
                new TextInformationFrame(Id3MetadataParser.FRAME_ARTIST, null, "   "),
                new TextInformationFrame(Id3MetadataParser.FRAME_TITLE, null, "Time"));

        Map<String, String> result = Id3MetadataParser.parse(metadata);

        assertTrue(!result.containsKey(Id3MetadataParser.KEY_ARTIST));
        assertEquals("Time", result.get(Id3MetadataParser.KEY_TITLE));
    }
}
