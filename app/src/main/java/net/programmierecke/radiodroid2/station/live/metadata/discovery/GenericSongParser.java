package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a list of songs out of a document that the app does not know.
 *
 * <p>Many stations publish the songs that they play in a document of their
 * own, and every one of them writes the names of the fields in its own way.
 * A station in Mexico writes "cancion" and "artista", a station in Germany
 * writes "Titel" and "Interpret", and a station that follows the shape of a
 * directory writes "title" and "artist". The reader therefore knows the
 * names of the fields in several languages and looks for a list of entries
 * that carry a name of a song and, next to it, either a name of an artist or
 * the moment at which the song started.</p>
 *
 * <p>A document of the platform of a stream is not read here. Those have
 * their own readers, which know the difference between the mount of this
 * stream and the mount of another stream.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that it can be
 * checked in a unit test.</p>
 */
public final class GenericSongParser {

    /** The names that a source may use for the name of the song. */
    private static final String[] TITLE_KEYS = {
            "title", "song", "songtitle", "track", "tracktitle", "name", "cancion", "canción",
            "titel", "titolo", "titre", "cancao", "canção", "musica", "música", "nombre",
            "piezatrabajo", "lied", "melodia", "melodía", "brano", "utwor"};

    /** The names that a source may use for the name of the artist. */
    private static final String[] ARTIST_KEYS = {
            "artist", "artista", "author", "autor", "performer", "interprete", "intérprete",
            "grupo", "band", "sanger", "sänger", "artiste", "cantante", "dj", "albumartist",
            "artistname", "grupoartista", "banda"};

    /** The names that a source may use for the moment at which a song started. */
    private static final String[] TIME_KEYS = {
            "date", "time", "start", "started", "starttime", "played_at", "playedat", "playtime",
            "timestamp", "fecha", "hora", "datum", "heure", "inicio", "beginn", "datetime",
            "when", "onair", "airtime", "scheduled", "dateplayed", "lastplayed", "timeplayed",
            "horadelanzamiento", "start_date", "startdate", "hora_inicio"};

    /** The heads of a table that hold the moment of a song. */
    private static final String[] TIME_HEADERS = {
            "played", "time", "when", "hora", "fecha", "datum", "heure", "zeit", "started",
            "inicio", "start", "airtime", "date"};

    /** The heads of a table that hold the name of an artist. */
    private static final String[] ARTIST_HEADERS = {
            "artist", "artista", "performer", "interprete", "intérprete", "band", "gruppe",
            "sänger", "sanger", "artiste", "cantante", "grupo", "author", "autor", "dj"};

    /** The heads of a table that hold the name of a song. */
    private static final String[] TITLE_HEADERS = {
            "song", "title", "track", "cancion", "canción", "titel", "titolo", "titre", "lied",
            "melodia", "melodía", "brano", "piece", "stuck", "stueck"};

    private GenericSongParser() {
    }

    /**
     * Reads the songs of a document.
     *
     * @param body              the text of the document
     * @param observedAtMillis  the moment at which the document was read
     * @return the songs, the newest first, or an empty list.
     */
    @NonNull
    public static List<DiscoveredSong> parse(String body, long observedAtMillis) {
        if (body == null || body.isEmpty()) {
            return Collections.emptyList();
        }
        String text = body.trim();
        if (text.startsWith("{") || text.startsWith("[")) {
            List<DiscoveredSong> songs = parseJson(text, observedAtMillis);
            if (!songs.isEmpty()) {
                return songs;
            }
        }
        List<DiscoveredSong> songs = parseHtml(body, observedAtMillis);
        if (!songs.isEmpty()) {
            return songs;
        }
        // A page that keeps the songs of the last hours in a table has no
        // fields of the standard of the web, and is read as a table.
        return parseTable(body, observedAtMillis);
    }

    /**
     * Reads the songs of a document in the form of a tree of objects.
     */
    private static List<DiscoveredSong> parseJson(String text, long observedAtMillis) {
        try {
            Object root = new org.json.JSONTokener(text).nextValue();
            // Every entry of the document that names a song is collected, so
            // that a source that names the song that plays now apart from the
            // list of the songs before it is read as well.
            List<Object> entries = new ArrayList<>();
            collectSongs(root, entries, 0);
            if (entries.isEmpty()) {
                return Collections.emptyList();
            }
            JSONArray array = new JSONArray();
            for (Object entry : entries) {
                array.put(entry);
            }
            return order(readArray(array, observedAtMillis));
        } catch (JSONException malformed) {
            return Collections.emptyList();
        }
    }

    /**
     * Collects the entries of a document that name a song.
     */
    private static void collectSongs(Object value, List<Object> out, int depth) {
        if (value == null || depth > 6) {
            return;
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) {
                collectSongs(array.opt(i), out, depth + 1);
            }
        } else if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            if (isSong(object)) {
                out.add(object);
                return;
            }
            for (java.util.Iterator<String> keys = object.keys(); keys.hasNext(); ) {
                collectSongs(object.opt(keys.next()), out, depth + 1);
            }
        }
    }

    /**
     * Whether an object of a document names a song.
     */
    private static boolean isSong(JSONObject object) {
        if (firstText(object, TITLE_KEYS).isEmpty()) {
            return false;
        }
        return !firstText(object, ARTIST_KEYS).isEmpty() || !firstText(object, TIME_KEYS).isEmpty();
    }

    private static List<DiscoveredSong> readArray(JSONArray array, long observedAtMillis) {
        List<String> titles = new ArrayList<>();
        List<String> artists = new ArrayList<>();
        List<String> times = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            Object entry = array.opt(i);
            if (!(entry instanceof JSONObject)) {
                continue;
            }
            JSONObject object = (JSONObject) entry;
            String title = firstText(object, TITLE_KEYS);
            if (title.isEmpty()) {
                continue;
            }
            String artist = firstText(object, ARTIST_KEYS);
            String rawTime = firstText(object, TIME_KEYS);
            // A song without an artist and without a moment is a row of
            // something else, and not a song of the station.
            if (artist.isEmpty() && rawTime.isEmpty()) {
                continue;
            }
            titles.add(title);
            artists.add(artist);
            times.add(rawTime);
        }
        // The times are read as one list, because the list itself says in
        // which order the songs were played.
        long[] starts = SourceTimeResolver.resolveSequence(times, observedAtMillis);
        List<DiscoveredSong> songs = new ArrayList<>();
        for (int i = 0; i < titles.size(); i++) {
            songs.add(new DiscoveredSong(artists.get(i), titles.get(i), starts[i], songs.size()));
        }
        return songs;
    }

    private static String firstText(JSONObject object, String[] keys) {
        for (String key : keys) {
            Object value = object.opt(key);
            if (value instanceof String) {
                String text = ((String) value).trim();
                if (!text.isEmpty() && !text.equalsIgnoreCase("null") && !text.equalsIgnoreCase("undefined")) {
                    return text;
                }
            } else if (value instanceof Number) {
                return String.valueOf(value);
            }
        }
        return "";
    }

    /**
     * Puts the songs in the order of their age: the newest song first.
     *
     * <p>A source that names the moment of a song is read in that order. A
     * source that does not name the moment is read in the order in which it
     * wrote them, because that is the order that such a list is written in
     * everywhere.</p>
     */
    private static List<DiscoveredSong> order(List<DiscoveredSong> songs) {
        if (songs.size() < 2) {
            return songs;
        }
        boolean anyTime = false;
        for (DiscoveredSong song : songs) {
            if (song.hasStart()) {
                anyTime = true;
                break;
            }
        }
        if (!anyTime) {
            return songs;
        }
        List<DiscoveredSong> sorted = new ArrayList<>(songs);
        Collections.sort(sorted, new Comparator<DiscoveredSong>() {
            @Override
            public int compare(DiscoveredSong left, DiscoveredSong right) {
                long a = left.startMillis;
                long b = right.startMillis;
                if (a == 0 && b == 0) {
                    return 0;
                }
                if (a == 0) {
                    return 1;
                }
                if (b == 0) {
                    return -1;
                }
                return (a < b) ? 1 : ((a > b) ? -1 : 0);
            }
        });
        return sorted;
    }

    /**
     * Reads the songs of a page that lists them in a table.
     *
     * <p>A page of a station that keeps the songs of the last hours lists
     * them in a table, and the head of the table says what every column
     * holds: the moment the song was played, the name of the artist and the
     * name of the song. The reader uses that head, and falls back to the
     * order of the columns when the table has no head.</p>
     */
    private static List<DiscoveredSong> parseTable(String body, long observedAtMillis) {
        Matcher tables = Pattern.compile("(?is)<table\\b[^>]*>(.*?)</table>").matcher(body);
        while (tables.find()) {
            List<DiscoveredSong> songs = readTable(tables.group(1), observedAtMillis);
            if (!songs.isEmpty()) {
                return songs;
            }
        }
        return Collections.emptyList();
    }

    /**
     * Reads the rows of a table.
     */
    private static List<DiscoveredSong> readTable(String table, long observedAtMillis) {
        List<List<String>> rows = new ArrayList<>();
        Matcher rowMatcher = Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr>").matcher(table);
        while (rowMatcher.find()) {
            List<String> cells = new ArrayList<>();
            Matcher cellMatcher = Pattern.compile("(?is)<t[dh]\\b[^>]*>(.*?)</t[dh]>")
                    .matcher(rowMatcher.group(1));
            while (cellMatcher.find()) {
                cells.add(clean(cellMatcher.group(1)));
            }
            if (!cells.isEmpty()) {
                rows.add(cells);
            }
        }
        if (rows.size() < 2) {
            return Collections.emptyList();
        }
        int timeColumn = -1;
        int artistColumn = -1;
        int titleColumn = -1;
        int headRow = -1;
        // The head of the table says what the columns hold. A head is a row
        // of short words; a row of long texts is a row of the table, and not
        // its head, even when a word of a head lies in it.
        for (int index = 0; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (row.size() < 2 || looksLikeTime(row.get(0)) || !isShort(row)) {
                continue;
            }
            for (int column = 0; column < row.size(); column++) {
                String head = row.get(column).toLowerCase(Locale.ROOT);
                if (timeColumn < 0 && isHeader(head, TIME_HEADERS)) {
                    timeColumn = column;
                } else if (artistColumn < 0 && isHeader(head, ARTIST_HEADERS)) {
                    artistColumn = column;
                } else if (titleColumn < 0 && isHeader(head, TITLE_HEADERS)) {
                    titleColumn = column;
                }
            }
            headRow = index;
            break;
        }
        if (timeColumn < 0 && artistColumn < 0 && titleColumn < 0) {
            // A table without a head: the time comes first, then the artist
            // and then the song.
            timeColumn = 0;
            artistColumn = 1;
            titleColumn = 2;
            headRow = -1;
        }
        List<String> rawTimes = new ArrayList<>();
        List<String> artists = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        List<Boolean> live = new ArrayList<>();
        for (int index = 0; index < rows.size(); index++) {
            if (index == headRow) {
                // The head of the table is not a song.
                continue;
            }
            List<String> row = rows.get(index);
            int needed = Math.max(Math.max(timeColumn, artistColumn), titleColumn);
            if (row.size() <= needed || needed < 0) {
                continue;
            }
            String time = timeColumn >= 0 ? row.get(timeColumn) : "";
            String artist = artistColumn >= 0 ? row.get(artistColumn) : "";
            String title = titleColumn >= 0 ? row.get(titleColumn) : "";
            if (title.isEmpty() && artist.isEmpty()) {
                continue;
            }
            // A row of a list of channels, of a list of files or of any other
            // list is not a list of songs: it has no moment, and its texts
            // are long.
            if (!looksLikeTime(time) && !(time.isEmpty() && !artist.isEmpty() && !title.isEmpty())) {
                continue;
            }
            rawTimes.add(time);
            artists.add(artist);
            titles.add(title);
            // The source may mark the song that plays now in the cell of the
            // moment, like "20:46:38 (Now)".
            String moment = timeColumn >= 0 && timeColumn < row.size() ? row.get(timeColumn) : "";
            live.add(moment.toLowerCase(Locale.ROOT).contains("now"));
        }
        if (titles.isEmpty()) {
            return Collections.emptyList();
        }
        long[] starts = SourceTimeResolver.resolveSequence(rawTimes, observedAtMillis);
        List<DiscoveredSong> songs = new ArrayList<>();
        for (int i = 0; i < titles.size(); i++) {
            songs.add(new DiscoveredSong(artists.get(i), titles.get(i), starts[i], songs.size(), live.get(i)));
        }
        return order(songs);
    }

    /**
     * Whether the head of a column says that it holds the moment of a song.
     */
    private static boolean isHeader(String head, String[] words) {
        for (String word : words) {
            if (head.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a row of a table is a row of short words.
     *
     * <p>The head of a table names its columns in a few words. A row of long
     * texts is a row of the table and not its head, even when a word of a
     * head lies in it.</p>
     */
    private static boolean isShort(List<String> row) {
        for (String cell : row) {
            if (cell.length() > 40) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether a cell holds the moment of a song.
     */
    private static boolean looksLikeTime(String cell) {
        String text = cell.trim();
        return text.matches("[0-9]{1,2}:[0-9]{2}(:[0-9]{2})?.*")
                || text.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}.*");
    }

    /**
     * Reads the songs of a page of a station.
     *
     * <p>The page is read in the way of the standard of the web: every song
     * is a row that carries the moment at which the song started, the name of
     * the artist and the name of the song. The rows are read one by one, so
     * that the names of one row do not run into the names of the next one.</p>
     */
    private static List<DiscoveredSong> parseHtml(String body, long observedAtMillis) {
        List<DiscoveredSong> songs = new ArrayList<>();
        List<String> rawTimes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        List<String> artists = new ArrayList<>();
        List<Boolean> live = new ArrayList<>();

        List<String> rows = splitRows(body);
        for (String row : rows) {
            String time = firstAttribute(row, "startDate");
            if (time.isEmpty()) {
                continue;
            }
            String name = firstText(row, "name");
            String artist = firstText(row, "byArtist");
            if (name.isEmpty() && artist.isEmpty()) {
                continue;
            }
            rawTimes.add(time);
            names.add(name);
            artists.add(artist);
            live.add(isLiveRow(row));
        }
        long[] starts = SourceTimeResolver.resolveSequence(rawTimes, observedAtMillis);
        for (int i = 0; i < names.size(); i++) {
            songs.add(new DiscoveredSong(artists.get(i), names.get(i), starts[i], songs.size(), live.get(i)));
        }
        return order(songs);
    }

    /**
     * The rows of the list of the songs of a page.
     */
    private static List<String> splitRows(String body) {
        List<String> rows = new ArrayList<>();
        String[] parts = body.split("itemprop=\"track\"");
        if (parts.length > 1) {
            for (int i = 1; i < parts.length; i++) {
                rows.add(parts[i]);
            }
            return rows;
        }
        rows.add(body);
        return rows;
    }

    /**
     * The value of a field of the standard of the web in a row.
     */
    private static String firstAttribute(String row, String property) {
        Matcher matcher = Pattern.compile("itemprop=\"" + property + "\"[^>]*content=\"([^\"]+)\"",
                Pattern.CASE_INSENSITIVE).matcher(row);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        matcher = Pattern.compile("content=\"([^\"]+)\"[^>]*itemprop=\"" + property + "\"",
                Pattern.CASE_INSENSITIVE).matcher(row);
        return matcher.find() ? matcher.group(1).trim() : "";
    }

    /**
     * The text of a field of the standard of the web in a row.
     */
    private static String firstText(String row, String property) {
        Matcher matcher = Pattern.compile("itemprop=\"" + property + "\"[^>]*>(.*?)</span>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(row);
        return matcher.find() ? clean(matcher.group(1)) : "";
    }

    /**
     * Whether the source marks the row as the song that plays now.
     */
    private static boolean isLiveRow(String row) {
        String head = row.length() > 400 ? row.substring(0, 400) : row;
        return head.contains("live-link") || head.contains(">LIVE");
    }

    private static String clean(String html) {
        String text = html.replaceAll("<[^>]*>", " ");
        text = text.replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'")
                .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">");
        return String.join(" ", text.split("\\s+")).trim();
    }

    /**
     * The name of the kind of a source, for the log.
     *
     * @return a short name in English.
     */
    @NonNull
    public static String describeKind(String kind) {
        return kind == null ? "generic" : kind.toLowerCase(Locale.ROOT);
    }
}
