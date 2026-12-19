package net.programmierecke.radiodroid2.station.live.metadata.custom;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig.Format.*;

class CustomMetadataParserTest {
    private static StationMetadataConfig format(StationMetadataConfig.Format format, String artist, String title) {
        return new StationMetadataConfig(StationMetadataConfig.Mode.CUSTOM, format, "", artist, title);
    }

    @Test void nestedJsonAndArray() throws Exception {
        CustomMetadataParser.Track track = CustomMetadataParser.parse(
                "{\"songs\":[{\"artist\":\"A\",\"name\":\"T\"}]}",
                format(JSON, "songs.0.artist", "songs.0.name"));
        assertEquals("A", track.artist);
        assertEquals("T", track.title);
    }

    @Test void xmlFieldsAndDoctypeRejection() throws Exception {
        assertEquals("T", CustomMetadataParser.parse("<root><song><title>T</title></song></root>",
                format(XML, "", "song.title")).title);
        assertThrows(Exception.class, () -> CustomMetadataParser.parse(
                "<!DOCTYPE root><root/>", format(XML, "", "title")));
    }

    @Test void textSupportsReversedFieldsAndTitleOnly() throws Exception {
        assertEquals("T", CustomMetadataParser.parse("T | A", format(TEXT, " | ", "1")).title);
        assertEquals("T", CustomMetadataParser.parse("T", format(TEXT, "", "")).title);
        assertThrows(IllegalArgumentException.class, () ->
                CustomMetadataParser.parse("A | ", format(TEXT, " | ", "2")));
    }
}
