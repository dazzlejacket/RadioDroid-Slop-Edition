package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Makes the address that the user typed into an address that can be asked.
 *
 * <p>The user writes the address of a station the way they know it. Often
 * without a name of the scheme, sometimes with the name of the scheme in a
 * wrong case, sometimes with spaces around it. A station that refuses the
 * user politely because they left out the letters of a scheme is a bad
 * first experience.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that every
 * rule can be checked in a unit test.</p>
 */
public final class StationUrlNormalizer {

    /** The address of a stream that the app understands. */
    public static final String[] STREAM_SCHEMES = {
            "http://", "https://", "rtsp://", "rtmp://", "rtmps://", "udp://", "mms://"
    };

    /** The names of the kinds of the files that never name a station. */
    private static final String[] FORMAT_WORDS = {
            "mp3", "aac", "ogg", "oga", "opus", "flac", "wav", "m3u", "m3u8", "pls", "xspf",
            "asx", "mp4", "m4a", "aacp", "ts", "webm", "vorbis"
    };

    private StationUrlNormalizer() {
    }

    /**
     * Makes the address that the user typed into an address that can be
     * asked.
     *
     * <p>An address without a name of the scheme is given the name of the
     * scheme of the web. An address that already names a scheme that the app
     * understands keeps it. An address that names a scheme that the app does
     * not understand is given up, because it is not a radio station that the
     * app could play.</p>
     *
     * @param input the address as the user wrote it, may be null.
     * @return the address to ask, or an empty string when there is none.
     */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String text = input.trim();
        if (text.isEmpty()) {
            return "";
        }
        // The spaces inside an address are not part of it.
        text = text.replaceAll("\\s+", "");
        if (text.isEmpty()) {
            return "";
        }

        String lower = text.toLowerCase(Locale.US);
        for (String scheme : STREAM_SCHEMES) {
            if (lower.startsWith(scheme)) {
                return text;
            }
        }
        // An address that names some other scheme is not a radio station
        // that the app could play.
        int schemeEnd = text.indexOf("://");
        if (schemeEnd > 0) {
            return "";
        }
        // A name of the scheme that was written without the two slashes,
        // for example "mailto:someone@example.org".
        int colon = text.indexOf(':');
        if (colon > 0) {
            String maybeScheme = lower.substring(0, colon);
            if (maybeScheme.indexOf('/') < 0 && maybeScheme.indexOf('.') < 0
                    && !maybeScheme.matches("[0-9]+")) {
                // A port belongs to a host: "example.org:8000/stream". A name
                // of a scheme never holds a dot and is not only digits.
                return "";
            }
        }
        if (lower.startsWith("//")) {
            return "https:" + text;
        }
        return "https://" + text;
    }

    /**
     * Whether the address is one that the app can play directly.
     *
     * @param url the address to look at.
     * @return true when the address names a stream that the app plays.
     */
    public static boolean isDirectStreamUrl(String url) {
        if (url == null) {
            return false;
        }
        String lower = url.trim().toLowerCase(Locale.US);
        for (String scheme : STREAM_SCHEMES) {
            if (lower.startsWith(scheme)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The name of the host of an address, without the leading letters of the
     * scheme and without the port.
     *
     * @param url the address to look at.
     * @return the name of the host, or an empty string when there is none.
     */
    public static String hostOf(String url) {
        if (url == null) {
            return "";
        }
        String text = url.trim().toLowerCase(Locale.US);
        for (String scheme : STREAM_SCHEMES) {
            if (text.startsWith(scheme)) {
                text = text.substring(scheme.length());
                break;
            }
        }
        int slash = text.indexOf('/');
        if (slash >= 0) {
            text = text.substring(0, slash);
        }
        int question = text.indexOf('?');
        if (question >= 0) {
            text = text.substring(0, question);
        }
        int at = text.lastIndexOf('@');
        if (at >= 0) {
            text = text.substring(at + 1);
        }
        int colon = text.indexOf(':');
        if (colon >= 0) {
            text = text.substring(0, colon);
        }
        return text;
    }

    /**
     * The words of the name of a station, as the directory knows them.
     *
     * <p>The directory of the radio browser looks for all the words of the
     * name of a station at once, so every word that is added must really be
     * part of the name of the station. Three things are therefore left
     * away:</p>
     *
     * <ul>
     * <li>The first part of a host, when it says what the address is used
     * for and not what the station is called: "www", "stream", "listen",
     * "icecast" and the like.</li>
     * <li>The country of the domain, as in "co.uk" or in "fr". It says
     * nothing about the name of the station, and the directory finds nothing
     * at all when it is asked for a word that is not in the name.</li>
     * <li>The name of the kind of the file, as in "mp3" or in "m3u".</li>
     * </ul>
     *
     * <p>The parts of the host are separated by a point or a line. The
     * directory looks for the name of a station as it is written, so the
     * parts are joined by a space: the station "Classic FM" is found by the
     * words "classic fm" and not by the word "classicfm".</p>
     *
     * @param url the address to look at.
     * @return the words of the name of the station, in small letters.
     */
    @NonNull
    public static String nameKeywordsOf(@Nullable String url) {
        // The name of a station may stand in the name of the file of the
        // stream: "fip-midfi.mp3" names the station "fip".
        String fromFile = nameFromFileOf(url);
        if (!fromFile.isEmpty()) {
            return fromFile;
        }
        String host = hostOf(url);
        if (host.isEmpty()) {
            return "";
        }
        // A host without a point is a name inside the network of the user,
        // and the directory of the radio browser knows nothing about it.
        if (!host.contains(".")) {
            return "";
        }
        List<String> labels = new ArrayList<>(Arrays.asList(host.split("\\.")));
        dropPublicSuffix(labels);
        if (labels.isEmpty()) {
            return "";
        }
        StringBuilder words = new StringBuilder();
        for (int index = 0; index < labels.size(); index++) {
            String label = labels.get(index);
            if (label.isEmpty()) {
                continue;
            }
            // The first part of a host says what the address is used for and
            // not what the station is called. The other parts are the name
            // of the station itself and are all kept: the station "BBC
            // Radio 1" is found by the words "bbc radio 1" and not by the
            // words "bbc 1".
            boolean first = index == 0;
            for (String part : label.split("[\\-_]+")) {
                if (part.isEmpty()) {
                    continue;
                }
                if (first && isNoiseWord(part)) {
                    continue;
                }
                if (isFormatWord(part)) {
                    continue;
                }
                if (words.length() > 0) {
                    words.append(' ');
                }
                words.append(part);
            }
        }
        return words.toString();
    }

    /**
     * Takes the ending of a host away when it names the country and not the
     * station.
     *
     * <p>The name of the country at the end of a host, as in "co.uk" or in
     * "fr", says nothing about the name of the station. The directory of the
     * radio browser looks for all the words at once, so a word that is not
     * part of the name of the station makes the search find nothing at
     * all.</p>
     *
     * @param labels the parts of the host, the ending is taken away.
     */
    private static void dropPublicSuffix(List<String> labels) {
        if (labels.isEmpty()) {
            return;
        }
        String last = labels.get(labels.size() - 1);
        if (!isTopLevelDomain(last)) {
            return;
        }
        labels.remove(labels.size() - 1);
        if (labels.isEmpty()) {
            return;
        }
        // The name of the country may be written in two parts, as in "co.uk".
        String beforeLast = labels.get(labels.size() - 1);
        if (isCountryCode(last) && isSecondLevelWord(beforeLast)) {
            labels.remove(labels.size() - 1);
        }
    }

    /**
     * Whether the word is the name of a country.
     */
    private static boolean isCountryCode(String word) {
        return word.length() == 2 && word.matches("[a-z]{2}");
    }

    /**
     * Whether the word is the name of a kind of domain.
     */
    private static boolean isTopLevelDomain(String word) {
        return word.equals("com") || word.equals("net") || word.equals("org") || word.equals("info")
                || word.equals("biz") || word.equals("tv") || word.equals("fm") || word.equals("io")
                || word.equals("co") || word.equals("me") || word.equals("ly") || word.equals("cc")
                || word.equals("us") || word.equals("uk") || word.equals("de") || word.equals("fr")
                || word.equals("nl") || word.equals("it") || word.equals("es") || word.equals("pl")
                || word.equals("ru") || word.equals("br") || word.equals("ca") || word.equals("au")
                || word.equals("nz") || word.equals("ch") || word.equals("at") || word.equals("be")
                || word.equals("cz") || word.equals("dk") || word.equals("se") || word.equals("no")
                || word.equals("fi") || word.equals("hu") || word.equals("ie") || word.equals("in")
                || word.equals("jp") || word.equals("kr") || word.equals("mx") || word.equals("pt")
                || word.equals("ro") || word.equals("sk") || word.equals("tr") || word.equals("ua")
                || word.equals("za") || word.equals("eu") || word.equals("asia");
    }

    /**
     * Whether the word is the name of a kind of domain that is written
     * together with the name of a country.
     */
    private static boolean isSecondLevelWord(String word) {
        return word.equals("co") || word.equals("com") || word.equals("net") || word.equals("org")
                || word.equals("gov") || word.equals("edu") || word.equals("ac") || word.equals("or");
    }

    /**
     * The name of the station in the name of the file of the stream.
     *
     * <p>Many servers of streams carry the name of the station in the name
     * of the file: "fip-midfi.mp3" names the station "fip". The word is only
     * used when it is not the name of a kind of a file.</p>
     *
     * @param url the address to look at.
     * @return the name, or an empty string when the file does not name one.
     */
    @NonNull
    private static String nameFromFileOf(@Nullable String url) {
        if (url == null) {
            return "";
        }
        String text = url.trim().toLowerCase(Locale.US);
        for (String scheme : STREAM_SCHEMES) {
            if (text.startsWith(scheme)) {
                text = text.substring(scheme.length());
                break;
            }
        }
        int question = text.indexOf('?');
        if (question >= 0) {
            text = text.substring(0, question);
        }
        int slash = text.lastIndexOf('/');
        if (slash < 0) {
            return "";
        }
        String file = text.substring(slash + 1);
        int dot = file.indexOf('.');
        if (dot <= 0) {
            // A file without a name of a kind says nothing about the station.
            return "";
        }
        file = file.substring(0, dot);
        for (String part : file.split("[\\-_]+")) {
            if (part.isEmpty() || isNoiseWord(part) || isFormatWord(part)) {
                continue;
            }
            return part;
        }
        return "";
    }

    /**
     * Whether the word says what the address is used for and not what the
     * station is called.
     */
    private static boolean isNoiseWord(String word) {
        return word.equals("www") || word.equals("www2") || word.equals("www3") || word.equals("web")
                || word.equals("http") || word.equals("https") || word.equals("stream")
                || word.equals("streams") || word.equals("listen") || word.equals("live")
                || word.equals("player") || word.equals("icecast") || word.equals("shoutcast")
                || word.equals("azuracast") || word.equals("cast");
    }

    /**
     * Whether the word is the name of a kind of a file and never the name of
     * a station.
     */
    private static boolean isFormatWord(String word) {
        for (String format : FORMAT_WORDS) {
            if (word.equals(format)) {
                return true;
            }
        }
        return false;
    }
}
