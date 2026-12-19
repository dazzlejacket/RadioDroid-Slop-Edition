package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Reads the now-playing record of a station connector described by a JSON
 * field mapping (the scalable catalogue inspired by ScrobbleRadio, MIT).
 */
final class JsonPathStationParser {
    private static final String[] LOCAL_TIME_PATTERNS = {
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss.SSS",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy/MM/dd HH:mm:ss",
            "MM/dd/yyyy HH:mm:ss",
            "MM-dd-yyyy HH:mm:ss",
            "dd/MM/yyyy HH:mm:ss"
    };

    private JsonPathStationParser() {
    }

    @Nullable
    static DiscoveryTrack parse(@NonNull JSONObject config, @Nullable String body, long now) {
        if (body == null || body.length() > 524_288) return null;
        try {
            String text = body.trim();
            boolean jsonString = config.optBoolean("jsonString", false);
            Object root;
            try {
                root = new JSONTokener(text).nextValue();
                if (jsonString && !(root instanceof JSONObject) && !(root instanceof JSONArray)) {
                    int first = text.indexOf('{');
                    int last = text.lastIndexOf('}');
                    if (first < 0 || last <= first) return null;
                    root = new JSONTokener(text.substring(first, last + 1)).nextValue();
                }
            } catch (Exception notJson) {
                if (!jsonString) return null;
                int first = text.indexOf('{');
                int last = text.lastIndexOf('}');
                if (first < 0 || last <= first) return null;
                root = new JSONTokener(text.substring(first, last + 1)).nextValue();
            }
            String artist = clean(ScrobbleTextCleaner.cleanArtist(
                    readString(root, config.optString("artistPath", ""))));
            String title = clean(ScrobbleTextCleaner.cleanTitle(
                    readString(root, config.optString("titlePath", ""))));
            String album = clean(ScrobbleTextCleaner.cleanAlbum(
                    readString(root, config.optString("albumPath", ""))));
            if (artist.isEmpty() || title.isEmpty()) return null;
            if (ScrobbleTextCleaner.isNonMusicRecord(title, artist, album)) return null;
            JSONArray filters = config.optJSONArray("filters");
            if (matchesFilter(artist, title, album, filters)) return null;

            String timestampRaw = readString(root, config.optString("timestampPath", ""));
            long stamp = 0;
            boolean hasTimestampPath = !config.optString("timestampPath", "").isEmpty();
            if (hasTimestampPath && !timestampRaw.trim().isEmpty()) {
                stamp = parseTimestamp(timestampRaw, config.optString("timezone", ""));
                if (stamp <= 0) return null;
                long age = now - stamp;
                if (age < -30_000L || age > 6 * 60 * 1000L) return null;
            }
            String artwork = readString(root, config.optString("artworkPath", "")).trim();
            if (!artwork.matches("https://[^\\s]+")) artwork = "";
            DiscoveryTrack track = new DiscoveryTrack(artist, title, stamp);
            return track.withAlbum(album, artwork);
        } catch (Exception malformed) {
            return null;
        }
    }

    private static String readString(Object root, String path) {
        if (root == null || path == null || path.isEmpty()) return "";
        Object value = root;
        String cleanPath = path.startsWith("$.") ? path.substring(2) : path;
        for (String part : cleanPath.split("\\.")) {
            if (value instanceof JSONObject) {
                value = ((JSONObject) value).opt(part);
            } else if (value instanceof JSONArray && part.matches("[0-9]{1,8}")) {
                value = ((JSONArray) value).opt(Integer.parseInt(part));
            } else if (value instanceof JSONArray && part.matches("[0-9]{1,8}")) {
                value = ((JSONArray) value).opt(Integer.parseInt(part));
            } else {
                return "";
            }
            if (value == null || value == JSONObject.NULL) return "";
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return "";
    }

    private static boolean matchesFilter(String artist, String title, String album, JSONArray filters) {
        if (filters == null) return false;
        String all = (artist + "\n" + title + "\n" + album).toLowerCase(Locale.ROOT);
        for (int i = 0; i < filters.length(); i++) {
            String filter = filters.optString(i, "").trim().toLowerCase(Locale.ROOT);
            if (!filter.isEmpty() && all.contains(filter)) return true;
        }
        return false;
    }

    static long parseTimestamp(String text, String timezone) {
        String value = text.trim();
        if (value.isEmpty()) return 0;
        if (value.matches("[0-9]{1,13}(?:\\.[0-9]+)?")) {
            try {
                double number = Double.parseDouble(value);
                long raw = (long) number;
                if (raw > 100_000_000_000L) return raw;
                if (raw > 1_000_000_000L) return raw * 1000L;
                return 0;
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        long direct = DiscoveryParsers.timestamp(value);
        if (direct > 0) return direct;
        for (String format : new String[]{
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'"}) {
            long parsed = parseWith(format, value, "UTC");
            if (parsed > 0) return parsed;
        }
        TimeZone zone = timezone.isEmpty() ? TimeZone.getDefault() : TimeZone.getTimeZone(timezone);
        for (String format : LOCAL_TIME_PATTERNS) {
            long parsed = parseWith(format, value, null, zone);
            if (parsed > 0) return parsed;
        }
        return 0;
    }

    private static long parseWith(String format, String value, String utc) {
        return parseWith(format, value, utc, TimeZone.getTimeZone("UTC"));
    }

    private static long parseWith(String format, String value, String ignored, TimeZone zone) {
        SimpleDateFormat parser = new SimpleDateFormat(format, Locale.US);
        parser.setLenient(false);
        parser.setTimeZone(zone);
        ParsePosition position = new ParsePosition(0);
        Date result = parser.parse(value, position);
        return result != null && position.getIndex() == value.length() ? result.getTime() : 0;
    }

    private static String clean(String text) {
        String result = text.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        return result.length() > 300 ? result.substring(0, 300) : result;
    }
}
