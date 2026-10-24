package net.programmierecke.radiodroid2.station.live.metadata;

import java.util.HashMap;
import java.util.Map;

/**
 * Parses the key / value block of the SHOUTcast / ICY metadata.
 *
 * <p>The block looks like
 * {@code StreamTitle='Artist - Track';StreamUrl='http://example.org';} and is
 * padded with NUL characters to the length of the metadata block. The padding
 * can end up inside the last value, so it has to be removed before the values
 * are read.
 *
 * <p>No Android dependency, so the logic can be unit tested.
 */
public final class IcyMetadataParser {

    /**
     * The key of the current track.
     */
    public static final String KEY_STREAM_TITLE = "StreamTitle";

    /**
     * The key of the stream url.
     */
    public static final String KEY_STREAM_URL = "StreamUrl";

    private IcyMetadataParser() {
    }

    /**
     * Parses the metadata block.
     *
     * @param rawBlock the raw block, may contain the NUL padding
     * @return the key / value pairs, never null
     */
    public static Map<String, String> parse(String rawBlock) {
        Map<String, String> metadata = new HashMap<>();

        if (rawBlock == null) {
            return metadata;
        }

        // The block is padded with NUL characters, they belong to the last value.
        String block = rawBlock.replace("\0", "").trim();
        if (block.isEmpty()) {
            return metadata;
        }

        for (String entry : block.split(";")) {
            int separator = entry.indexOf('=');
            if (separator < 1) {
                continue;
            }

            String key = entry.substring(0, separator).trim();
            if (key.isEmpty()) {
                continue;
            }

            String value = entry.substring(separator + 1).trim();

            // The values are usually quoted with a single quote.
            if (value.length() >= 2 && value.charAt(0) == '\'' && value.charAt(value.length() - 1) == '\'') {
                value = value.substring(1, value.length() - 1);
            } else if (value.length() >= 1 && value.charAt(0) == '\'') {
                // An unterminated quote, the value was cut off.
                value = value.substring(1);
            }

            metadata.put(key, value.trim());
        }

        return metadata;
    }

    /**
     * @return the current track of the metadata block, empty when the block
     * does not contain one
     */
    public static String streamTitle(Map<String, String> metadata) {
        if (metadata == null) {
            return "";
        }
        String title = metadata.get(KEY_STREAM_TITLE);
        return title == null ? "" : title.trim();
    }
}
