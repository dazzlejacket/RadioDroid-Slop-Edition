package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.media3.common.Metadata;
import androidx.media3.extractor.metadata.vorbis.VorbisComment;
import java.util.HashMap;
import java.util.Map;

/** Vorbis and Opus comments, an interoperability improvement identified in xueshi86/RadioDroid. */
public final class VorbisMetadataParser {
    private VorbisMetadataParser() {}

    public static Map<String, String> parse(Metadata metadata) {
        Map<String, String> result = new HashMap<>();
        for (int i = 0; i < metadata.length(); i++) {
            if (!(metadata.get(i) instanceof VorbisComment)) continue;
            VorbisComment tag = (VorbisComment) metadata.get(i);
            if (tag.value.trim().isEmpty()) continue;
            if ("TITLE".equalsIgnoreCase(tag.key) && !result.containsKey(Id3MetadataParser.KEY_TITLE)) {
                result.put(Id3MetadataParser.KEY_TITLE, tag.value.trim());
            } else if ("ARTIST".equalsIgnoreCase(tag.key) && !result.containsKey(Id3MetadataParser.KEY_ARTIST)) {
                result.put(Id3MetadataParser.KEY_ARTIST, tag.value.trim());
            } else if ("ALBUM".equalsIgnoreCase(tag.key) && !result.containsKey(Id3MetadataParser.KEY_ALBUM)) {
                result.put(Id3MetadataParser.KEY_ALBUM, tag.value.trim());
            }
        }
        return result;
    }
}
