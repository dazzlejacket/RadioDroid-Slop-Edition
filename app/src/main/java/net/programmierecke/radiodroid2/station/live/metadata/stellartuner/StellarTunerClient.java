package net.programmierecke.radiodroid2.station.live.metadata.stellartuner;

import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Talks to the StellarTunerLog service.
 *
 * <p>The service knows the channels of the SiriusXM service and the track
 * that plays on them right now. It is used to show the name of the track,
 * because the streams of the channels do not report it.</p>
 *
 * <p>The addresses of the service are:</p>
 *
 * <pre>
 * GET https://api.stellartunerlog.com/v1/channels     the list of the channels
 * GET https://api.stellartunerlog.com/v1/nowplaying   the track of every channel
 * </pre>
 *
 * <p>The service needs a key of the user, which is sent in the header
 * {@code X-API-Key}. The key is a credential: it is never written into the
 * log, and it is never sent to another address than the one of the service.</p>
 *
 * <p>Every call is written into the log of the app, so that it can be seen
 * that the lookup ran at all and what the service answered. The key is not
 * part of those lines.</p>
 */
public class StellarTunerClient {

    private static final String TAG = "StellarTunerClient";

    /** The address of the service. */
    public static final String BASE_URL = "https://api.stellartunerlog.com/v1/";

    /** The name of the header that carries the key of the user. */
    public static final String API_KEY_HEADER = "X-API-Key";

    /** The format of the time stamps in the answers. */
    private static final String TIMESTAMP_FORMAT = "yyyy-MM-dd'T'HH:mm:ss'Z'";

    private final OkHttpClient httpClient;

    public StellarTunerClient(@NonNull OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * The answer of the service about the list of the channels.
     */
    public static final class ChannelListResult {

        /** Whether the service answered with a list that could be read. */
        public final boolean successful;

        /** Whether the service refused the key (answer 401 or 403). */
        public final boolean unauthorized;

        /** Whether the service says that there were too many calls (429). */
        public final boolean rateLimited;

        /** The answer of the service. */
        public final int statusCode;

        /** The channels of the service, or null when the answer was no list. */
        @Nullable
        public final List<StellarTunerChannel> channels;

        ChannelListResult(boolean successful, boolean unauthorized, boolean rateLimited,
                          int statusCode, @Nullable List<StellarTunerChannel> channels) {
            this.successful = successful;
            this.unauthorized = unauthorized;
            this.rateLimited = rateLimited;
            this.statusCode = statusCode;
            this.channels = channels;
        }
    }

    /**
     * The answer of the service about the track that plays on the channels.
     */
    public static final class NowPlayingResult {

        /** Whether the service answered with a list that could be read. */
        public final boolean successful;

        /** Whether the service refused the key (answer 401 or 403). */
        public final boolean unauthorized;

        /** Whether the service says that there were too many calls (429). */
        public final boolean rateLimited;

        /** The answer of the service. */
        public final int statusCode;

        /** The track of every channel, by the key of the channel. */
        @NonNull
        public final Map<String, StellarTunerTrack> tracks;

        /** The time the service built the answer, in milliseconds. */
        public final long updatedMillis;

        /** How often the service wants the answer to be fetched, in seconds. */
        public final int pollIntervalSeconds;

        NowPlayingResult(boolean successful, boolean unauthorized, boolean rateLimited,
                          int statusCode, @NonNull Map<String, StellarTunerTrack> tracks,
                          long updatedMillis, int pollIntervalSeconds) {
            this.successful = successful;
            this.unauthorized = unauthorized;
            this.rateLimited = rateLimited;
            this.statusCode = statusCode;
            this.tracks = tracks;
            this.updatedMillis = updatedMillis;
            this.pollIntervalSeconds = pollIntervalSeconds;
        }
    }

    /**
     * Asks the service for the list of the channels.
     *
     * @param apiKey the key of the user.
     * @return the answer of the service.
     */
    @NonNull
    public ChannelListResult fetchChannels(@NonNull String apiKey) {
        Answer answer = get("channels", apiKey);
        if (!answer.isSuccessful()) {
            logFailure(answer);
            return new ChannelListResult(false, answer.isUnauthorized(), answer.isRateLimited(),
                    answer.statusCode, null);
        }

        List<StellarTunerChannel> channels;
        try {
            channels = parseChannels(answer.body);
        } catch (JSONException e) {
            AppLog.w(TAG, "GET " + answer.url + " -> " + answer.statusCode
                    + ", the answer could not be read: " + e.getMessage());
            return new ChannelListResult(false, false, false, answer.statusCode, null);
        }

        AppLog.i(TAG, "GET " + answer.url + " -> " + answer.statusCode + ", " + channels.size() + " channels");
        return new ChannelListResult(true, false, false, answer.statusCode, channels);
    }

    /**
     * Asks the service for the track that plays on every channel.
     *
     * @param apiKey the key of the user.
     * @return the answer of the service.
     */
    @NonNull
    public NowPlayingResult fetchNowPlaying(@NonNull String apiKey) {
        Answer answer = get("nowplaying", apiKey);
        if (!answer.isSuccessful()) {
            logFailure(answer);
            return new NowPlayingResult(false, answer.isUnauthorized(), answer.isRateLimited(),
                    answer.statusCode, Collections.emptyMap(), 0L, 0);
        }

        Map<String, StellarTunerTrack> tracks;
        long updatedMillis;
        int pollIntervalSeconds;
        try {
            JSONObject root = new JSONObject(answer.body);
            tracks = parseNowPlaying(root);
            updatedMillis = parseTimestamp(root.optString("updated_utc", ""));
            pollIntervalSeconds = root.optInt("poll_interval_seconds", 0);
        } catch (JSONException e) {
            AppLog.w(TAG, "GET " + answer.url + " -> " + answer.statusCode
                    + ", the answer could not be read: " + e.getMessage());
            return new NowPlayingResult(false, false, false, answer.statusCode,
                    Collections.emptyMap(), 0L, 0);
        }

        AppLog.i(TAG, "GET " + answer.url + " -> " + answer.statusCode + ", " + tracks.size() + " channels");
        return new NowPlayingResult(true, false, false, answer.statusCode, tracks,
                updatedMillis, pollIntervalSeconds);
    }

    /**
     * Reads the list of the channels out of an answer of the service.
     *
     * @param json the text of the answer.
     * @return the channels of the service.
     * @throws JSONException when the answer is not a list of channels.
     */
    @NonNull
    static List<StellarTunerChannel> parseChannels(@NonNull String json) throws JSONException {
        List<StellarTunerChannel> channels = new ArrayList<>();

        JSONObject root = new JSONObject(json);
        JSONObject byKey = root.optJSONObject("channels");
        if (byKey == null) {
            return channels;
        }
        Iterator<String> keys = byKey.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject item = byKey.optJSONObject(key);
            if (item == null) {
                continue;
            }
            String id = item.optString("id", key);
            String guid = item.optString("guid", "");
            String name = item.optString("name", "");
            String number = item.optString("channel_number", "");
            channels.add(new StellarTunerChannel(id, guid, name, number));
        }
        return channels;
    }

    /**
     * Reads the tracks out of an answer of the service.
     *
     * @param root the answer of the service.
     * @return the track of every channel, by the key of the channel.
     * @throws JSONException when the answer is not a list of tracks.
     */
    @NonNull
    static Map<String, StellarTunerTrack> parseNowPlaying(@NonNull JSONObject root) throws JSONException {
        Map<String, StellarTunerTrack> tracks = new HashMap<>();

        JSONObject byKey = root.optJSONObject("stations");
        if (byKey == null) {
            return tracks;
        }
        Iterator<String> keys = byKey.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject item = byKey.optJSONObject(key);
            if (item == null) {
                continue;
            }
            String id = item.optString("id", key);
            String name = item.optString("name", "");
            String number = item.optString("channel_number", "");
            String artist = item.optString("artist", "");
            String title = item.optString("title", "");
            String album = item.optString("album", "");
            String cutType = item.optString("cut_type", "");
            tracks.put(id, new StellarTunerTrack(id, name, number, artist, title, album, cutType));
        }
        return tracks;
    }

    /**
     * Reads the time of an answer of the service.
     *
     * @param text the time as the service writes it.
     * @return the time in milliseconds, or 0 when the text could not be read.
     */
    static long parseTimestamp(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return 0L;
        }
        SimpleDateFormat format = new SimpleDateFormat(TIMESTAMP_FORMAT, Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            Date date = format.parse(text);
            return (date == null) ? 0L : date.getTime();
        } catch (ParseException e) {
            return 0L;
        }
    }

    /**
     * The answer of the service to one call.
     */
    private static final class Answer {

        final int statusCode;
        final String body;
        final String url;

        Answer(int statusCode, String body, String url) {
            this.statusCode = statusCode;
            this.body = body;
            this.url = url;
        }

        boolean isSuccessful() {
            return statusCode >= 200 && statusCode < 300;
        }

        boolean isUnauthorized() {
            return statusCode == 401 || statusCode == 403;
        }

        boolean isRateLimited() {
            return statusCode == 429;
        }
    }

    /**
     * Does one call of the service.
     *
     * @param path the path behind the address of the service.
     * @param apiKey the key of the user.
     * @return the answer of the service.
     */
    @NonNull
    private Answer get(@NonNull String path, @NonNull String apiKey) {
        String url = BASE_URL + path;
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header(API_KEY_HEADER, apiKey)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            String text = (body == null) ? "" : body.string();
            return new Answer(response.code(), text, url);
        } catch (IOException e) {
            AppLog.w(TAG, "GET " + url + " failed: " + e.getMessage());
            return new Answer(0, "", url);
        }
    }

    /**
     * Writes a call that did not succeed into the log.
     *
     * <p>The key of the user is not part of the line, because the log of the
     * app may be read by somebody else.</p>
     */
    private void logFailure(@NonNull Answer answer) {
        if (answer.isUnauthorized()) {
            AppLog.w(TAG, "GET " + answer.url + " -> " + answer.statusCode
                    + ", the service refused the key");
        } else if (answer.isRateLimited()) {
            AppLog.w(TAG, "GET " + answer.url + " -> " + answer.statusCode
                    + ", too many calls, the app will wait longer");
        } else {
            AppLog.w(TAG, "GET " + answer.url + " -> " + answer.statusCode);
        }
    }
}
