package net.programmierecke.radiodroid2.station.live;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Splits the title of the currently played track into the artist and the
 * track name.
 *
 * <p>Internet radio stations send the current track in the ICY metadata, the
 * ID3 tags of the stream or in the HLS playlist. The most common format is
 * {@code "Artist - Track"}, but the separator differs between stations, so it
 * is configurable.
 *
 * <p>The class deliberately does not guess: when the title does not contain a
 * known separator, the whole title is the track name and the artist stays
 * empty. Reporting the title as the artist would show "Title - Title" in the
 * notification and would scrobble the title as the artist.
 *
 * <p>No Android dependency, so the logic can be unit tested.
 */
public final class TrackTitleSplitter {

    /**
     * The separator that is used when nothing else is configured.
     */
    public static final String DEFAULT_SEPARATOR = " - ";

    /**
     * Separators in the preference are separated by this character, so a
     * separator itself can contain a comma.
     */
    public static final String SEPARATOR_LIST_DELIMITER = ";";

    /**
     * The default list of separators.
     */
    public static final List<String> DEFAULT_SEPARATORS =
            Collections.unmodifiableList(Collections.singletonList(DEFAULT_SEPARATOR));

    private TrackTitleSplitter() {
    }

    /**
     * The result of a split.
     */
    public static final class Result {
        private final String artist;
        private final String track;
        private final boolean hasArtist;

        Result(String artist, String track, boolean hasArtist) {
            this.artist = artist;
            this.track = track;
            this.hasArtist = hasArtist;
        }

        /**
         * @return the artist, empty when the title did not contain a separator
         */
        public String getArtist() {
            return artist;
        }

        /**
         * @return the track name; the whole title when no artist was found
         */
        public String getTrack() {
            return track;
        }

        /**
         * @return true when an artist could be determined
         */
        public boolean hasArtist() {
            return hasArtist;
        }
    }

    /**
     * Reads the separators from the value of the preference.
     *
     * <p>The value is a list of separators separated by a semicolon, for
     * example {@code " - ; – ; |"}. An empty or missing value falls back to
     * the default separator.
     */
    public static List<String> parseSeparators(String preferenceValue) {
        List<String> separators = new ArrayList<>();

        if (preferenceValue != null) {
            for (String part : preferenceValue.split(SEPARATOR_LIST_DELIMITER)) {
                String separator = part.trim();
                if (!separator.isEmpty() && !separators.contains(separator)) {
                    separators.add(separator);
                }
            }
        }

        if (separators.isEmpty()) {
            separators.add(DEFAULT_SEPARATOR);
        }

        return separators;
    }

    /**
     * Removes the characters that the stations pad the metadata with and
     * collapses repeated whitespace.
     */
    public static String normalize(String rawText) {
        if (rawText == null) {
            return "";
        }

        String text = rawText.replace("\0", "").trim();

        // Collapse repeated whitespace, but keep the text readable.
        StringBuilder builder = new StringBuilder(text.length());
        boolean previousWasSpace = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean isSpace = Character.isWhitespace(c);
            if (isSpace) {
                if (!previousWasSpace && builder.length() > 0) {
                    builder.append(' ');
                }
            } else {
                builder.append(c);
            }
            previousWasSpace = isSpace;
        }

        return builder.toString().trim();
    }

    /**
     * Splits the title into artist and track.
     *
     * @param rawTitle   the title as it was sent by the station
     * @param separators the separators to try, in order
     */
    public static Result split(String rawTitle, List<String> separators) {
        String title = normalize(rawTitle);
        if (title.isEmpty()) {
            return new Result("", "", false);
        }

        if (separators != null) {
            for (String separator : separators) {
                if (separator == null || separator.isEmpty()) {
                    continue;
                }
                int index = title.indexOf(separator);
                if (index < 0) {
                    continue;
                }

                String artist = normalize(title.substring(0, index));
                String track = normalize(title.substring(index + separator.length()));

                if (artist.isEmpty() || track.isEmpty()) {
                    // The separator is at the start or at the end of the title,
                    // so it does not separate an artist from a track.
                    continue;
                }

                if (!looksLikeArtist(artist)) {
                    // Something like "12. Song" would produce the artist
                    // "12.", which is a guess and not an artist.
                    continue;
                }

                return new Result(artist, track, true);
            }
        }

        // No usable separator was found: the whole title is the track and the
        // artist stays unknown.
        return new Result("", title, false);
    }

    /**
     * Splits the title with the default separators.
     */
    public static Result split(String rawTitle) {
        return split(rawTitle, DEFAULT_SEPARATORS);
    }

    /**
     * Builds the text that is shown as the title of the notification and of
     * the media session: "Track - Artist".
     *
     * @param track  the track name
     * @param artist the artist, may be empty
     */
    public static String formatTrackAndArtist(String track, String artist) {
        String normalizedTrack = normalize(track);
        String normalizedArtist = normalize(artist);

        if (normalizedArtist.isEmpty()) {
            return normalizedTrack;
        }
        if (normalizedTrack.isEmpty()) {
            return normalizedArtist;
        }
        return normalizedTrack + DEFAULT_SEPARATOR + normalizedArtist;
    }

    /**
     * A very rough check whether the part in front of the separator can be an
     * artist name. It only rejects values that cannot be an artist at all, so
     * that no wrong guess is made.
     */
    private static boolean looksLikeArtist(String artist) {
        boolean hasLetter = false;
        for (int i = 0; i < artist.length(); i++) {
            if (Character.isLetterOrDigit(artist.charAt(i))) {
                hasLetter = true;
                break;
            }
        }
        if (!hasLetter) {
            // Something like "***" or "..." is not an artist.
            return false;
        }

        // A value that only consists of digits and punctuation is most likely
        // a track number and not an artist.
        boolean onlyDigitsAndPunctuation = true;
        for (int i = 0; i < artist.length(); i++) {
            char c = artist.charAt(i);
            if (!Character.isDigit(c) && !Character.isWhitespace(c) && !isPunctuation(c)) {
                onlyDigitsAndPunctuation = false;
                break;
            }
        }
        return !onlyDigitsAndPunctuation;
    }

    private static boolean isPunctuation(char c) {
        return c == '.' || c == ',' || c == '-' || c == '_' || c == ':' || c == ';'
                || c == ')' || c == '(' || c == '/' || c == '\\' || c == '\'' || c == '"'
                || c == '!' || c == '?' || c == '#' || c == '*';
    }
}
