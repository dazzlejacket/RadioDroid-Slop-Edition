package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.media3.common.Metadata;
import androidx.media3.extractor.metadata.vorbis.VorbisComment;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VorbisMetadataParserTest {
    @Test void readsSeparateFieldsAndIgnoresEmptyAndUnrelatedValues() {
        java.util.Map<String, String> result = VorbisMetadataParser.parse(new Metadata(
                new VorbisComment("TITLE", " "), new VorbisComment("title", " Song "),
                new VorbisComment("Artist", "Artist"), new VorbisComment("ALBUM", " Album "),
                new VorbisComment("COMMENT", " unrelated ")));
        assertEquals(3, result.size());
        assertEquals("Song", result.get(Id3MetadataParser.KEY_TITLE));
        assertEquals("Artist", result.get(Id3MetadataParser.KEY_ARTIST));
        assertEquals("Album", result.get(Id3MetadataParser.KEY_ALBUM));
    }
}
