package net.programmierecke.radiodroid2.importing;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the stations out of a JSON list of stations.
 *
 * <p>The shape is the one of the radio browser and the one a backup of the
 * app uses:</p>
 *
 * <pre>
 * [{"name":"Station One","url":"http://example.com/stream1",
 *   "homepage":"http://example.com","favicon":"http://example.com/logo.png",
 *   "country":"Germany","countrycode":"de","language":"german",
 *   "tags":"pop","bitrate":128,"codec":"MP3","hls":0}]
 * </pre>
 *
 * <p>The rules that the reader follows:</p>
 *
 * <ul>
 * <li>The list of the stations is either the text itself or the array in
 *     the field "stations". The fields "data" and "items" are read as well,
 *     because the providers do not agree on the name of the field.</li>
 * <li>The name of the station is the field "name" or, when it is missing,
 *     the field "title".</li>
 * <li>The address of the stream is the field "url" or, when it is missing,
 *     the field "stream_url". An address that is relative is resolved
 *     against the address of the playlist, the same way the reader of the
 *     M3U format does it.</li>
 * <li>The logo of the station is the field "favicon" or, when it is
 *     missing, the field "logo".</li>
 * <li>The country of the station is the field "country". The code of the
 *     country is only used when the name is not written, because the
 *     station of the import has one field for the country.</li>
 * <li>The genres of the station are the field "tags". They are written
 *     either as a text with commas or as a list of names.</li>
 * <li>The identifier of the station in the radio browser is the field
 *     "stationuuid". It is kept apart from the uuid of the station in the
 *     app, which is built from the address of the stream.</li>
 * <li>An entry without an address, or with an address that the app can not
 *     play, is left out of the import.</li>
 * </ul>
 *
 * <p>A text that is not JSON is not a list of stations. The import gets no
 * stations in that case, instead of an error that the user can not do
 * anything about.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class JsonStationParser {

    /** The names of the field that may hold the list of the stations. */
    private static final String[] LIST_FIELDS = {"stations", "data", "items"};

    private JsonStationParser() {
    }

    /**
     * Reads the stations out of a JSON list of stations.
     *
     * @param content the text of the list.
     * @param baseUrl the address the list came from, used to resolve the
     *                relative addresses. May be {@code null}.
     * @return the stations, in the order of the list.
     */
    @NonNull
    public static List<ImportStation> parse(@Nullable String content, @Nullable String baseUrl) {
        List<ImportStation> stations = new ArrayList<>();
        if (content == null) {
            return stations;
        }
        String text = content.trim();
        if (text.isEmpty()) {
            return stations;
        }

        try {
            JSONArray array;
            if (text.startsWith("[")) {
                array = new JSONArray(text);
            } else {
                JSONObject root = new JSONObject(text);
                array = null;
                for (String field : LIST_FIELDS) {
                    JSONArray candidate = root.optJSONArray(field);
                    if (candidate != null) {
                        array = candidate;
                        break;
                    }
                }
                if (array == null) {
                    // The text is JSON, but it does not hold a list of
                    // stations.
                    return stations;
                }
            }

            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) {
                    continue;
                }
                ImportStation station = stationOf(object, baseUrl);
                if (station != null) {
                    stations.add(station);
                }
            }
        } catch (JSONException e) {
            // The text is not JSON, so it is not a list of stations. The
            // import gets no stations instead of an error.
            return new ArrayList<>();
        }
        return stations;
    }

    /**
     * Reads the station of an entry of the list.
     *
     * @param object  the entry of the list.
     * @param baseUrl the address the list came from.
     * @return the station, or {@code null} when the entry does not hold a
     *         station that the app can play.
     */
    @Nullable
    private static ImportStation stationOf(@NonNull JSONObject object, @Nullable String baseUrl) {
        String address = firstOf(object, "url", "stream_url", "streamUrl");
        if (address.isEmpty()) {
            // An entry without an address can not be played.
            return null;
        }
        String streamUrl = M3uImportParser.resolve(address, baseUrl);
        if (streamUrl.isEmpty()) {
            return null;
        }

        ImportStation station = new ImportStation();
        station.streamUrl = streamUrl;
        String name = firstOf(object, "name", "title");
        station.name = name.isEmpty() ? PlsImportParser.nameFromUrl(streamUrl) : name;
        station.logoUrl = firstOf(object, "favicon", "logo", "logoUrl", "image");
        station.country = countryOf(object);
        station.language = firstOf(object, "language");
        station.tags = tagsOf(object);
        station.bitrate = object.optInt("bitrate", 0);
        station.codec = firstOf(object, "codec");
        station.hls = isHls(object);
        // The identifier in the radio browser is not the uuid of the station
        // in the app. The uuid of the app is built from the address of the
        // stream, so that the same station is not imported twice.
        station.radioBrowserUuid = firstOf(object, "stationuuid", "stationUuid", "radioBrowserUuid");
        if (!station.isUsable()) {
            // An address that the app does not know how to open can not be
            // played, so the station is left out of the import.
            return null;
        }
        station.ensureUuid();
        return station;
    }

    /**
     * The country of a station.
     *
     * <p>The name of the country is used. The code of the country is only
     * used when the name is not written, because the station of the import
     * has one field for the country.</p>
     *
     * @param object the entry of the list.
     * @return the country of the station, or an empty string.
     */
    @NonNull
    private static String countryOf(@NonNull JSONObject object) {
        String country = firstOf(object, "country");
        if (!country.isEmpty()) {
            return country;
        }
        return firstOf(object, "countrycode", "country_code");
    }

    /**
     * The genres of a station.
     *
     * <p>The genres are written either as a text with commas or as a list
     * of names. The list is written as a text with commas as well, so that
     * the field of the station is the same in both cases.</p>
     *
     * @param object the entry of the list.
     * @return the genres of the station, comma separated.
     */
    @NonNull
    private static String tagsOf(@NonNull JSONObject object) {
        JSONArray array = object.optJSONArray("tags");
        if (array == null) {
            return firstOf(object, "tags");
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < array.length(); i++) {
            String tag = array.isNull(i) ? "" : array.optString(i, "").trim();
            if (tag.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(",");
            }
            builder.append(tag);
        }
        return builder.toString();
    }

    /**
     * Whether the stream of the station is an HLS stream.
     *
     * <p>The providers write the flag as the number one or as the number
     * zero.</p>
     *
     * @param object the entry of the list.
     * @return true when the stream is an HLS stream.
     */
    private static boolean isHls(@NonNull JSONObject object) {
        Object value = object.opt("hls");
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        if (value instanceof String) {
            String text = ((String) value).trim();
            return text.equals("1") || text.equalsIgnoreCase("true");
        }
        return false;
    }

    /**
     * Reads the first field of the entry that is not empty.
     *
     * @param object the entry of the list.
     * @param names  the names of the fields, in the order they are tried.
     * @return the value of the field, or an empty string.
     */
    @NonNull
    private static String firstOf(@NonNull JSONObject object, @NonNull String... names) {
        for (String name : names) {
            if (object.isNull(name)) {
                // A field that holds nothing is the same as a field that is
                // not there. Without this the word "null" would end up in
                // the name of the station.
                continue;
            }
            String value = object.optString(name, "");
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }
}
