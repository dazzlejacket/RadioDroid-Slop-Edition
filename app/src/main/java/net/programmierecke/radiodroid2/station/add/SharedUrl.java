package net.programmierecke.radiodroid2.station.add;

/**
 * Finds the web address in the text that another app shared.
 *
 * <p>Another app sends its text in many ways. Sometimes the whole text is
 * the address, sometimes the address stands in a sentence together with a
 * title and a note. The app takes the first address of the text, so that the
 * user does not have to cut it out by hand.</p>
 *
 * <p>The class does not need Android, so that the rule of the app can be
 * checked in a unit test.</p>
 */
public final class SharedUrl {

    private SharedUrl() {
    }

    /**
     * Takes the first web address out of a text.
     *
     * @param text the text that was shared, may be null.
     * @return the address, or null when the text holds no address.
     */
    public static String fromText(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        int start = indexOfAddress(trimmed, 0);
        if (start < 0) {
            return null;
        }

        int end = start;
        while (end < trimmed.length() && !isSeparator(trimmed.charAt(end))) {
            end++;
        }
        String address = trimmed.substring(start, end);
        address = trimTrailingPunctuation(address);
        return isWebAddress(address) ? address : null;
    }

    /**
     * Tells whether the text is the address of a page of the web.
     *
     * <p>Only the addresses of the web are accepted. Other schemes, such as
     * the ones of the files of the device, are not stations.</p>
     *
     * @param address the text to look at, may be null.
     * @return true when the text is an address of the web.
     */
    public static boolean isWebAddress(String address) {
        if (address == null) {
            return false;
        }
        String lower = address.trim().toLowerCase(java.util.Locale.US);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    /**
     * The place of the first address in the text.
     *
     * @param text the text to look at.
     * @param from the place to start the search at.
     * @return the place of the address, or -1 when there is none.
     */
    private static int indexOfAddress(String text, int from) {
        String lower = text.toLowerCase(java.util.Locale.US);
        int http = lower.indexOf("http://", from);
        int https = lower.indexOf("https://", from);
        if (http < 0) {
            return https;
        }
        if (https < 0) {
            return http;
        }
        return Math.min(http, https);
    }

    /**
     * Tells whether the character ends the address.
     */
    private static boolean isSeparator(char c) {
        return Character.isWhitespace(c) || c == '"' || c == '\'' || c == '<' || c == '>';
    }

    /**
     * Takes away the punctuation that belongs to the sentence and not to the
     * address.
     */
    private static String trimTrailingPunctuation(String address) {
        String result = address;
        while (!result.isEmpty()) {
            char last = result.charAt(result.length() - 1);
            if (last == '.' || last == ',' || last == ';' || last == ':'
                    || last == ')' || last == ']' || last == '!' || last == '?') {
                result = result.substring(0, result.length() - 1);
            } else {
                break;
            }
        }
        return result;
    }
}
