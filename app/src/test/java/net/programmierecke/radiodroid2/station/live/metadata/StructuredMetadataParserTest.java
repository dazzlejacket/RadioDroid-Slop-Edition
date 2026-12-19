package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Map;

class StructuredMetadataParserTest {

    @Test
    void jsonAndKeyValuePayloadsYieldArtistTitleAndAlbum() {
        Map<String, String> json = StructuredMetadataParser.parse(
                "{\"artist\":\"Grateful Dead\",\"title\":\"Morning Dew\",\"album\":\"Europe '72\"}");
        assertEquals("Grateful Dead", json.get(Id3MetadataParser.KEY_ARTIST));
        assertEquals("Morning Dew", json.get(Id3MetadataParser.KEY_TITLE));
        assertEquals("Europe '72", json.get(Id3MetadataParser.KEY_ALBUM));

        Map<String, String> lines = StructuredMetadataParser.parse(
                "artist=Aphex Twin\ntitle=Alberto Balsalm\nalbum=I Care Because You Do");
        assertEquals("Aphex Twin", lines.get(Id3MetadataParser.KEY_ARTIST));
        assertEquals("Alberto Balsalm", lines.get(Id3MetadataParser.KEY_TITLE));
    }

    @Test
    void futureAndCommercialContainersAreIgnored() {
        assertTrue(StructuredMetadataParser.parse(
                "{\"artist\":\"A\",\"title\":\"T\",\"container\":\"future\"}").isEmpty());
        assertTrue(StructuredMetadataParser.parse(
                "{\"artist\":\"A\",\"title\":\"T\",\"type\":\"commercial\"}").isEmpty());
        assertTrue(StructuredMetadataParser.parse(
                "artist=A\ntitle=T\nclass=jingle").isEmpty());
        assertFalse(StructuredMetadataParser.parse(
                "{\"artist\":\"A\",\"title\":\"T\"}").isEmpty());
    }

    @Test
    void oversizedAndMalformedPayloadsAreIgnored() {
        assertTrue(StructuredMetadataParser.parse("{bad").isEmpty());
        assertTrue(StructuredMetadataParser.parse(" ".repeat(9000)).isEmpty());
        assertTrue(StructuredMetadataParser.parse("{\"title\":\"" + "x".repeat(400) + "\"}").isEmpty());
    }
}
