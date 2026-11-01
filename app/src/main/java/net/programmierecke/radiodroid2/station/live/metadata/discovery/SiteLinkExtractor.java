package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/**
 * Finds the places of a station that may name the songs that it plays.
 *
 * <p>The site of a station is written by the people of the station, and it
 * names the songs that they play in a place of their own: a list in a frame
 * of the page, a page of the songs of the last hours, or a small interface
 * that the page asks for its list. The reader looks for those places in the
 * text of the page, without knowing the station, and it only follows places
 * of the site itself.</p>
 *
 * <p>Only the places that a page really points at are read. A page of a
 * website carries many links that have nothing to do with the songs of the
 * station, like the stylesheets, the icons and the address of the
 * application of the web. They are told apart by the relation that the link
 * carries and by the name of the place, and the places that name a list of
 * songs come first.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that it can be
 * checked in a unit test.</p>
 */
public final class SiteLinkExtractor {

    /** The words that name a place with the songs of a station. */
    private static final String[] SONG_PLACE_WORDS = {
            "playlist", "play-list", "nowplaying", "now-playing", "now_playing", "songlist",
            "song-list", "tracklist", "currentsong", "current-song", "current_song", "reproduccion",
            "reproducción", "canciones", "cancion", "canción", "sonido", "ahora", "en-directo",
            "en_directo", "musica", "música", "musik", "jetzt", "aktuell", "titel", "jetzt-liste",
            "cancao", "canção", "tocando", "tocando-agora", "as-colt", "lied", "melodia", "melodía",
            "recientes", "reciente", "recent", "recently", "history", "historial", "historico",
            "programacion", "programación", "now-on-air", "on-air", "titulo", "título"};

    /** The words that name a place with data of a station. */
    private static final String[] DATA_PLACE_WORDS = {
            "playlist", "nowplaying", "now-playing", "now_playing", "songlist", "song-list",
            "tracklist", "currentsong", "current-song", "current_song", "admin-ajax", "ajax",
            "api", "json", "xml", "reproduccion", "canciones", "cancion", "sonido", "ahora",
            "metadata", "playing", "titulo", "título", "cancao", "tocando", "song", "track"};

    /** The relations of a link that have nothing to do with the songs. */
    private static final String[] SKIPPED_RELATIONS = {
            "alternate", "pingback", "edituri", "shortlink", "canonical", "icon", "manifest",
            "preload", "prefetch", "preconnect", "dns-prefetch", "stylesheet", "help", "search",
            "next", "prev", "author", "license", "index", "apple-touch-icon", "mask-icon",
            "bookmark", "external", "nofollow", "noreferrer", "me", "profile", "tag", "category",
            "attachment", "wp-attachment", "sidebar", "footer", "nav", "menu"};

    /** The tag of a link of a page. */
    private static final Pattern LINK_TAG = Pattern.compile("(?is)<link\\b[^>]*>");

    /** The tag of a link of a page that the reader may follow. */
    private static final Pattern ANCHOR_TAG = Pattern.compile("(?is)<a\\b[^>]*>");

    /** A piece of text in a script of a page. */
    private static final Pattern SCRIPT_BLOCK = Pattern.compile("(?is)<script\\b[^>]*>(.*?)</script>");

    /** An address in a piece of text of a script. */
    private static final Pattern SCRIPT_URL = Pattern.compile(
            "[\"']((?:https?:)?//[^\"'\\s<>]+|/[^\"'\\s<>]*)[\"']");

    /** The name of an attribute of a tag. */
    private static final Pattern ATTRIBUTE = Pattern.compile(
            "(?i)([a-zA-Z-]+)\\s*=\\s*[\"']([^\"']*)[\"']");

    /** The words of the address of a place. */
    private static final Pattern ADDRESS_WORD = Pattern.compile("[a-z0-9]+");

    private SiteLinkExtractor() {
    }

    /**
     * The places of the site that may hold the songs, the best first.
     *
     * @param html  the text of the page of the station
     * @param base  the address of the page
     * @param limit how many places are returned at most
     * @return the places, the best first.
     */
    @NonNull
    public static List<HttpUrl> songPlaces(String html, @NonNull HttpUrl base, int limit) {
        return rank(collect(html, base), base, true, limit);
    }

    /**
     * The places of the site that hold data, the best first.
     *
     * <p>A place whose name carries a word for a list of songs may be a list
     * itself, and a place whose name carries a word for a list of songs and
     * ends in a name of a file of data is data. The reader tries both, so the
     * rule does not have to be right.</p>
     *
     * @param html  the text of the page of the station
     * @param base  the address of the page
     * @param limit how many places are returned at most
     * @return the places, the best first.
     */
    @NonNull
    public static List<HttpUrl> dataPlaces(String html, @NonNull HttpUrl base, int limit) {
        return rank(collect(html, base), base, false, limit);
    }

    /**
     * All the places that a page points at.
     */
    @NonNull
    private static List<HttpUrl> collect(String html, @NonNull HttpUrl base) {
        List<HttpUrl> found = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (html == null || html.isEmpty()) {
            return found;
        }
        Matcher links = LINK_TAG.matcher(html);
        while (links.find()) {
            String tag = links.group();
            String relation = attribute(tag, "rel");
            if (relation != null && isSkipped(relation)) {
                continue;
            }
            add(found, seen, base, attribute(tag, "href"));
        }
        Matcher anchors = ANCHOR_TAG.matcher(html);
        while (anchors.find()) {
            add(found, seen, base, attribute(anchors.group(), "href"));
        }
        Matcher scripts = SCRIPT_BLOCK.matcher(html);
        while (scripts.find()) {
            // A script of a website writes the addresses with the slashes
            // escaped, because the text is read as a string.
            Matcher urls = SCRIPT_URL.matcher(unescape(scripts.group(1)));
            while (urls.find()) {
                add(found, seen, base, urls.group(1));
            }
        }
        return found;
    }

    /**
     * Adds an address to the list, when it is an address of the web.
     */
    private static void add(List<HttpUrl> found, Set<String> seen, HttpUrl base, @Nullable String raw) {
        if (raw == null) {
            return;
        }
        String text = raw.trim();
        if (text.isEmpty() || text.startsWith("data:") || text.startsWith("mailto:")
                || text.startsWith("tel:") || text.startsWith("javascript:") || text.startsWith("#")) {
            return;
        }
        if (text.startsWith("//")) {
            text = "https:" + text;
        }
        HttpUrl url;
        try {
            url = HttpUrl.parse(text);
            if (url == null) {
                url = base.resolve(text);
            }
        } catch (IllegalArgumentException notAnAddress) {
            return;
        }
        if (url == null) {
            return;
        }
        if (seen.add(url.toString())) {
            found.add(url);
        }
    }

    /**
     * The value of an attribute of a tag.
     */
    @Nullable
    private static String attribute(String tag, String name) {
        Matcher matcher = ATTRIBUTE.matcher(tag);
        while (matcher.find()) {
            if (matcher.group(1).equalsIgnoreCase(name)) {
                return matcher.group(2);
            }
        }
        return null;
    }

    /**
     * Whether the relation of a link says that it has nothing to do with the
     * songs of the station.
     */
    private static boolean isSkipped(String relation) {
        String lower = relation.toLowerCase(Locale.ROOT);
        for (String skipped : SKIPPED_RELATIONS) {
            if (lower.contains(skipped)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Puts the places in the order of how likely they are to name the songs,
     * and leaves out the places that have nothing to do with them.
     */
    @NonNull
    private static List<HttpUrl> rank(List<HttpUrl> candidates, HttpUrl base, boolean wantSongs, int limit) {
        List<HttpUrl> kept = new ArrayList<>();
        List<Integer> scores = new ArrayList<>();
        for (HttpUrl url : candidates) {
            int score = score(url, base, wantSongs);
            if (score <= 0) {
                continue;
            }
            kept.add(url);
            scores.add(score);
        }
        Integer[] order = new Integer[kept.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        final List<Integer> values = scores;
        java.util.Arrays.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer left, Integer right) {
                return values.get(right) - values.get(left);
            }
        });
        List<HttpUrl> sorted = new ArrayList<>();
        for (Integer index : order) {
            sorted.add(kept.get(index));
        }
        if (sorted.size() > limit) {
            return new ArrayList<>(sorted.subList(0, limit));
        }
        return sorted;
    }

    /**
     * How likely it is that a place names the songs of the station.
     *
     * @param url  the address of the place
     * @param base the address of the page the place was found on
     * @return the number, the bigger the better.
     */
    public static int scoreOf(HttpUrl url, HttpUrl base) {
        return score(url, base, false);
    }

    /**
     * How likely it is that a place names the songs of the station.
     */
    private static int score(HttpUrl url, HttpUrl base, boolean wantSongs) {
        if (!sameOrigin(url, base)) {
            // A place of another host is only read when it names a file of
            // data, and never when it is a page.
            if (wantSongs || !isDataAddress(url)) {
                return 0;
            }
        }
        String path = url.encodedPath().toLowerCase(Locale.ROOT);
        String query = url.encodedQuery();
        String words = path + (query == null ? "" : "?" + query.toLowerCase(Locale.ROOT));
        boolean song = containsAny(words, SONG_PLACE_WORDS);
        boolean data = containsAny(words, DATA_PLACE_WORDS);
        if (!song && !data) {
            return 0;
        }
        int score = 0;
        if (song) {
            score += 100;
        }
        if (data) {
            score += 40;
        }
        // A place whose name is the name of a list of songs is the best
        // guess of all.
        if (path.contains("playlist") || path.contains("nowplaying") || path.contains("now-playing")
                || path.contains("songlist") || path.contains("tracklist")) {
            score += 60;
        }
        if (path.endsWith(".json") || path.endsWith(".xml")) {
            score += 20;
        }
        if (path.contains("/wp-content/") || path.contains("/wp-includes/") || path.contains("/themes/")) {
            score -= 80;
        }
        if (!sameOrigin(url, base)) {
            score -= 60;
        }
        if (url.encodedQuery() != null) {
            score += 10;
        }
        return score <= 0 ? 0 : score;
    }

    /**
     * Whether the address names a place with the songs of a station.
     */
    public static boolean mentionsSong(HttpUrl url) {
        String path = url.encodedPath().toLowerCase(Locale.ROOT);
        String query = url.encodedQuery();
        return containsAny(path + (query == null ? "" : "?" + query.toLowerCase(Locale.ROOT)),
                SONG_PLACE_WORDS);
    }

    /**
     * Whether the address names a place with data.
     */
    public static boolean mentionsData(HttpUrl url) {
        String path = url.encodedPath().toLowerCase(Locale.ROOT);
        String query = url.encodedQuery();
        return containsAny(path + (query == null ? "" : "?" + query.toLowerCase(Locale.ROOT)),
                DATA_PLACE_WORDS);
    }

    /**
     * Whether the address names a file of data.
     *
     * <p>An address of another host is only read when it names a file of
     * data, and not a page. A page of another host may be the page of
     * another station, and a place that names a list of songs is exactly
     * what a page of another station has.</p>
     */
    public static boolean isDataAddress(HttpUrl url) {
        String path = url.encodedPath().toLowerCase(Locale.ROOT);
        return path.endsWith(".json") || path.endsWith(".xml") || path.contains("/api/")
                || path.contains("admin-ajax") || path.contains("/ajax");
    }

    /**
     * Whether the text of a page names the address of the stream.
     *
     * <p>The site of a station names the stream that it plays, in the player
     * of the page or in the text around it. That is the proof that the site
     * belongs to the stream.</p>
     *
     * @param text   the text of the page
     * @param stream the address of the stream
     * @return true when the address stands in the text.
     */
    public static boolean mentionsStream(@Nullable String text, @Nullable HttpUrl stream) {
        if (text == null || stream == null) {
            return false;
        }
        String haystack = unescape(text).toLowerCase(Locale.ROOT);
        String needle = normalizeStream(stream);
        if (needle.isEmpty()) {
            return false;
        }
        if (haystack.contains(needle)) {
            return true;
        }
        // The site may name the stream without the port.
        String withoutPort = needle.contains(":") ? needle.substring(0, needle.indexOf(':')) : needle;
        return withoutPort.length() > 6 && haystack.contains(withoutPort);
    }

    /**
     * The address of a stream without the name of the scheme, in lower case.
     *
     * @param stream the address of the stream
     * @return the short form of the address, or an empty text.
     */
    @NonNull
    public static String normalizeStream(@Nullable HttpUrl stream) {
        if (stream == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        out.append(stream.host().toLowerCase(Locale.ROOT));
        int port = stream.port();
        boolean defaultPort = (stream.isHttps() && port == 443) || (!stream.isHttps() && port == 80);
        if (!defaultPort) {
            out.append(':').append(port);
        }
        String path = stream.encodedPath();
        if (path != null && !path.isEmpty() && !path.equals("/")) {
            out.append(path);
        }
        return out.toString().toLowerCase(Locale.ROOT);
    }

    private static String unescape(String text) {
        return text.replace("\\/", "/").replace("\\u002F", "/").replace("&amp;", "&");
    }

    private static boolean sameOrigin(HttpUrl url, HttpUrl base) {
        return url.host().equalsIgnoreCase(base.host()) && url.port() == base.port()
                && url.scheme().equals(base.scheme());
    }

    private static boolean containsAny(String text, String[] words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }
}
