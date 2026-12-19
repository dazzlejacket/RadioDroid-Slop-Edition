package net.programmierecke.radiodroid2.station.live.metadata;

import androidx.annotation.Nullable;
import androidx.media3.common.Metadata;
import androidx.media3.extractor.metadata.id3.CommentFrame;
import androidx.media3.extractor.metadata.id3.Id3Frame;
import androidx.media3.extractor.metadata.id3.TextInformationFrame;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the artist and the track name from the ID3 tags of a stream.
 *
 * <p>Many stations send ID3 tags instead of the ICY metadata, and the ID3 tags
 * of an HLS segment are the only metadata source for a HLS stream. The artist
 * and the title are separate in the tags, so no guessing is needed.
 */
public final class Id3MetadataParser {

    /**
     * The key of the artist in the resulting metadata map.
     */
    public static final String KEY_ARTIST = "artist";

    /**
     * The key of the current track in the resulting metadata map.
     */
    public static final String KEY_TITLE = "title";
    public static final String KEY_ALBUM = "album";

    /**
     * The ID3v2 frame that holds the title.
     */
    public static final String FRAME_TITLE = "TIT2";

    /**
     * The ID3v2 frame that holds the artist.
     */
    public static final String FRAME_ARTIST = "TPE1";

    /**
     * The ID3v2 frame that holds the album artist.
     */
    public static final String FRAME_ALBUM_ARTIST = "TPE2";

    /**
     * The ID3v2 frame that holds a user defined text.
     */
    public static final String FRAME_USER_TEXT = "TXXX";

    private Id3MetadataParser() {
    }

    /**
     * Reads the artist and the title from the metadata of the player.
     *
     * @param metadata the metadata of the player, may be null
     * @return a map with the keys {@link #KEY_ARTIST} and {@link #KEY_TITLE},
     * empty when the metadata does not contain any ID3 tag
     */
    public static Map<String, String> parse(@Nullable Metadata metadata) {
        Map<String, String> result = new HashMap<>();
        if (metadata == null) {
            return result;
        }

        for (int i = 0; i < metadata.length(); i++) {
            Metadata.Entry entry = metadata.get(i);
            if (!(entry instanceof Id3Frame)) {
                continue;
            }

            Id3Frame frame = (Id3Frame) entry;
            String value;
            String description = null;
            if (frame instanceof CommentFrame) {
                CommentFrame comment = (CommentFrame) frame;
                value = comment.text;
                description = comment.description;
            } else {
                value = textOf(frame);
                if (frame instanceof TextInformationFrame) {
                    description = ((TextInformationFrame) frame).description;
                }
            }
            if (value == null || value.trim().isEmpty()) {
                continue;
            }

            if (FRAME_ARTIST.equals(frame.id) || FRAME_ALBUM_ARTIST.equals(frame.id)) {
                putIfAbsent(result, KEY_ARTIST, value.trim());
            } else if (FRAME_TITLE.equals(frame.id)) {
                putIfAbsent(result, KEY_TITLE, value.trim());
            } else if ("TALB".equals(frame.id)) {
                putIfAbsent(result, KEY_ALBUM, value.trim());
            } else if (FRAME_USER_TEXT.equals(frame.id) || "COMM".equals(frame.id)) {
                // Some stations use a user text or comment frame with the
                // description "artist", "title" or a structured payload.
                String normalized = description == null ? "" : description.trim().toLowerCase(Locale.US);
                boolean direct = "artist".equals(normalized) || "title".equals(normalized)
                        || "album".equals(normalized);
                if (direct) {
                    if ("artist".equals(normalized)) putIfAbsent(result, KEY_ARTIST, value.trim());
                    else if ("title".equals(normalized)) putIfAbsent(result, KEY_TITLE, value.trim());
                    else putIfAbsent(result, KEY_ALBUM, value.trim());
                } else {
                    Map<String, String> structured = StructuredMetadataParser.parse(value);
                    for (Map.Entry<String, String> item : structured.entrySet()) {
                        putIfAbsent(result, item.getKey(), item.getValue());
                    }
                }
            }
        }

        return result;
    }

    /**
     * Puts the value into the map when the key is not used yet.
     *
     * <p>Map.putIfAbsent needs API 24, the app supports API 23.
     */
    private static void putIfAbsent(Map<String, String> map, String key, String value) {
        if (!map.containsKey(key)) {
            map.put(key, value);
        }
    }

    /**
     * @return the text of the frame, null when the frame does not carry text
     */
    @Nullable
    public static String textOf(@Nullable Id3Frame frame) {
        if (frame instanceof TextInformationFrame) {
            return ((TextInformationFrame) frame).value;
        }
        return null;
    }
}
