package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

/**
 * Regression tests for the parser of the SHOUTcast / ICY metadata block.
 */
class IcyMetadataParserTest {

    @Test
    @DisplayName("A normal metadata block is parsed")
    void normalBlockIsParsed() {
        Map<String, String> metadata = IcyMetadataParser.parse(
                "StreamTitle='Pink Floyd - Time';StreamUrl='http://example.org/stream';");

        assertEquals("Pink Floyd - Time", metadata.get(IcyMetadataParser.KEY_STREAM_TITLE));
        assertEquals("http://example.org/stream", metadata.get(IcyMetadataParser.KEY_STREAM_URL));
    }

    @Test
    @DisplayName("The NUL padding of the block is removed")
    void nulPaddingIsRemoved() {
        Map<String, String> metadata = IcyMetadataParser.parse(
                "StreamTitle='Pink Floyd - Time';\0\0\0\0\0\0\0\0");

        assertEquals("Pink Floyd - Time", metadata.get(IcyMetadataParser.KEY_STREAM_TITLE));
    }

    @Test
    @DisplayName("A value that is not closed is still readable")
    void unterminatedValueIsStillReadable() {
        Map<String, String> metadata = IcyMetadataParser.parse("StreamTitle='Pink Floyd - Time");

        assertEquals("Pink Floyd - Time", metadata.get(IcyMetadataParser.KEY_STREAM_TITLE));
    }

    @Test
    @DisplayName("A value without quotes is parsed")
    void unquotedValueIsParsed() {
        Map<String, String> metadata = IcyMetadataParser.parse("StreamTitle=Pink Floyd - Time;");

        assertEquals("Pink Floyd - Time", metadata.get(IcyMetadataParser.KEY_STREAM_TITLE));
    }

    @Test
    @DisplayName("An empty or broken block does not throw")
    void brokenBlockDoesNotThrow() {
        assertTrue(IcyMetadataParser.parse(null).isEmpty());
        assertTrue(IcyMetadataParser.parse("").isEmpty());
        assertTrue(IcyMetadataParser.parse("\0\0\0").isEmpty());
        assertTrue(IcyMetadataParser.parse("=;").isEmpty());
    }

    @Test
    @DisplayName("The stream title of a block without a title is empty")
    void missingStreamTitleIsEmpty() {
        assertEquals("", IcyMetadataParser.streamTitle(IcyMetadataParser.parse("StreamUrl='x';")));
        assertEquals("", IcyMetadataParser.streamTitle(null));
    }
}
