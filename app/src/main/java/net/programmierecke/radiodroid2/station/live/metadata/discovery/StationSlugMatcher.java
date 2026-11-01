package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;

import java.util.Locale;

/**
 * Tells whether the name of a station of a service is the name of the
 * station that the app listens to.
 *
 * <p>A service outside of the station names its stations by a short name that
 * it made up, like "ibero-90-9". The name of the station in the directory of
 * the stations is long and says much more, like "IBERO 90.9 (CDMX) - 90.9 FM
 * - XHUIA-FM - Universidad Iberoamericana - Ciudad de Mexico". The two names
 * have the small words in common, and the words that every radio station has,
 * like "radio" or "fm", say nothing and are left out.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that it can be
 * checked in a unit test.</p>
 */
public final class StationSlugMatcher {

    /** The words that every radio station has and that say nothing. */
    private static final String[] COMMON_WORDS = {
            "radio", "fm", "am", "hd", "tv", "live", "online", "stream", "the", "de", "del",
            "la", "el", "los", "las", "un", "una", "y", "and", "mhz", "khz", "x", "www",
            "com", "net", "org", "http", "https", "station", "stations", "emisora", "estacion",
            "sonido", "musica"};

    private StationSlugMatcher() {
    }

    /**
     * Whether the short name of a station names the station of the app.
     *
     * @param slug        the short name that the service uses
     * @param stationName the name of the station in the directory
     * @return true when the names name the same station.
     */
    public static boolean matches(String slug, String stationName) {
        if (slug == null || stationName == null) {
            return false;
        }
        String[] slugWords = words(slug, false);
        String[] nameWords = words(stationName, true);
        if (slugWords.length == 0 || nameWords.length == 0) {
            return false;
        }
        int shared = 0;
        int meaningful = 0;
        for (String word : slugWords) {
            if (word.length() >= 3) {
                meaningful++;
            }
            boolean found = false;
            for (String other : nameWords) {
                if (word.equals(other)) {
                    found = true;
                    break;
                }
            }
            if (found) {
                shared++;
            }
        }
        if (meaningful == 0) {
            // A name of only small words says nothing.
            return false;
        }
        // Every word of the short name has to be in the name of the station,
        // and at least one word of it has to be a word with a meaning.
        return shared == slugWords.length && meaningful >= 1;
    }

    /**
     * The words of a name.
     *
     * @param text         the name
     * @param dropCommon   whether the words that every station has are left out
     * @return the words in lower case.
     */
    private static String[] words(String text, boolean dropCommon) {
        String lower = text.toLowerCase(Locale.ROOT);
        String[] parts = lower.split("[^\\p{L}\\p{N}]+");
        java.util.List<String> words = new java.util.ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (dropCommon && isCommon(part)) {
                continue;
            }
            words.add(part);
        }
        return words.toArray(new String[0]);
    }

    private static boolean isCommon(String word) {
        for (String common : COMMON_WORDS) {
            if (common.equals(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The name of a provider for the log.
     *
     * @param name the name of the provider
     * @return a short name in English.
     */
    @NonNull
    public static String describe(String name) {
        return name == null ? "third-party" : name.toLowerCase(Locale.ROOT);
    }
}
