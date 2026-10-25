package net.programmierecke.radiodroid2.station.live.metadata.xmplaylist;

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
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Talks to the xmplaylist service.
 *
 * <p>The service knows the channels of the SiriusXM service and the tracks
 * that were played on them. It is used to show the name of the track that
 * plays right now, because the streams themselves do not report it.</p>
 *
 * <p>The addresses of the service are:</p>
 *
 * <pre>
 * GET https://xmplaylist.com/api/station              the list of the channels
 * GET https://xmplaylist.com/api/station/{deeplink}   the tracks of a channel
 * </pre>
 *
 * <p>Every call is written into the log of the app, so it can be seen that
 * the lookup ran at all and what the service answered.</p>
 */
public class XmPlaylistClient {

    private static final String TAG = "XmPlaylistClient";

    /** The address of the service. */
    public static final String BASE_URL = "https://xmplaylist.com/api/";

    /** The format of the time stamps in the answers. */
    private static final String TIMESTAMP_FORMAT = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";

    private final OkHttpClient httpClient;

    public XmPlaylistClient(@NonNull OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * The answer of the service about the list of the channels.
     */
    public static final class ChannelListResult {

        /** Whether the service answered with a list that could be read. */
        public final boolean successful;

        /** Whether the service does not know the address (answer 404). */
        public final boolean notFound;

        /** The number of the answer, 0 when the service could not be reached. */
        public final int statusCode;

        /** The channels of the service. */
        @NonNull
        public final List<XmPlaylistChannel> channels;

        public ChannelListResult(boolean successful, boolean notFound, int statusCode,
                                 @Nullable List<XmPlaylistChannel> channels) {
            this.successful = successful;
            this.notFound = notFound;
            this.statusCode = statusCode;
            this.channels = (channels == null) ? Collections.<XmPlaylistChannel>emptyList() : channels;
        }
    }

    /**
     * The answer of the service about the tracks of a channel.
     */
    public static final class TrackListResult {

        /** Whether the service answered with a list that could be read. */
        public final boolean successful;

        /** Whether the service does not know the channel (answer 404). */
        public final boolean notFound;

        /** The number of the answer, 0 when the service could not be reached. */
        public final int statusCode;

        /** The tracks of the channel, newest first. */
        @NonNull
        public final List<XmPlaylistTrack> tracks;

        public TrackListResult(boolean successful, boolean notFound, int statusCode,
                               @Nullable List<XmPlaylistTrack> tracks) {
            this.successful = successful;
            this.notFound = notFound;
            this.statusCode = statusCode;
            this.tracks = (tracks == null) ? Collections.<XmPlaylistTrack>emptyList() : tracks;
        }
    }

    /**
     * The answer of one call of the service.
     */
    private static final class Answer {

        /** The address that was asked for. */
        @NonNull
        final String url;

        /** The number of the answer, 0 when the service could not be reached. */
        final int statusCode;

        /** The text of the answer, null when there is none. */
        @Nullable
        final String body;

        /** The reason of the failure, null when there is none. */
        @Nullable
        final String error;

        Answer(@NonNull String url, int statusCode, @Nullable String body, @Nullable String error) {
            this.url = url;
            this.statusCode = statusCode;
            this.body = body;
            this.error = error;
        }

        boolean isSuccessful() {
            return statusCode >= 200 && statusCode < 300 && body != null;
        }
    }

    /**
     * Asks the service for the list of the channels.
     *
     * @return the answer of the service, with the list of the channels.
     */
    @NonNull
    public ChannelListResult fetchChannels() {
        Answer answer = get("station");
        if (!answer.isSuccessful()) {
            logFailure(answer);
            return new ChannelListResult(false, answer.statusCode == 404, answer.statusCode, null);
        }

        List<XmPlaylistChannel> channels;
        try {
            channels = parseChannels(answer.body);
        } catch (JSONException e) {
            AppLog.w(TAG, "GET " + answer.url + " -> " + answer.statusCode
                    + ", the answer could not be read: " + e.getMessage());
            return new ChannelListResult(false, false, answer.statusCode, null);
        }

        AppLog.i(TAG, "GET " + answer.url + " -> " + answer.statusCode + ", " + channels.size() + " channels");
        return new ChannelListResult(true, false, answer.statusCode, channels);
    }

    /**
     * Asks the service for the tracks of a channel.
     *
     * @param deeplink the short name of the channel.
     * @return the answer of the service, with the tracks of the channel.
     */
    @NonNull
    public TrackListResult fetchTracks(@NonNull String deeplink) {
        if (deeplink.trim().isEmpty()) {
            return new TrackListResult(false, false, 0, null);
        }

        Answer answer = get("station/" + deeplink.trim());
        if (!answer.isSuccessful()) {
            logFailure(answer);
            return new TrackListResult(false, answer.statusCode == 404, answer.statusCode, null);
        }

        List<XmPlaylistTrack> tracks;
        try {
            tracks = parseTracks(answer.body);
        } catch (JSONException e) {
            AppLog.w(TAG, "GET " + answer.url + " -> " + answer.statusCode
                    + ", the answer could not be read: " + e.getMessage());
            return new TrackListResult(false, false, answer.statusCode, null);
        }

        AppLog.i(TAG, "GET " + answer.url + " -> " + answer.statusCode + ", " + tracks.size() + " tracks");
        return new TrackListResult(true, false, answer.statusCode, tracks);
    }

    /**
     * The channels of the service.
     *
     * @return the channels, or an empty list when the service cannot be
     *         reached.
     */
    @NonNull
    public List<XmPlaylistChannel> getChannels() {
        return fetchChannels().channels;
    }

    /**
     * The tracks that were played on a channel.
     *
     * @param deeplink the short name of the channel.
     * @return the tracks, newest first, or an empty list when the service
     *         cannot be reached.
     */
    @NonNull
    public List<XmPlaylistTrack> getTracks(@NonNull String deeplink) {
        return fetchTracks(deeplink).tracks;
    }

    /**
     * Reads the list of the channels out of an answer of the service.
     *
     * @param json the text of the answer.
     * @return the channels of the service.
     * @throws JSONException when the answer is not a list of channels.
     */
    @NonNull
    static List<XmPlaylistChannel> parseChannels(@NonNull String json) throws JSONException {
        List<XmPlaylistChannel> channels = new ArrayList<>();

        JSONObject root = new JSONObject(json);
        JSONArray results = root.optJSONArray("results");
        if (results == null) {
            return channels;
        }
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) {
                continue;
            }
            channels.add(toChannel(item));
        }

        return channels;
    }

    /**
     * Reads the list of the tracks out of an answer of the service.
     *
     * @param json the text of the answer.
     * @return the tracks of the channel, newest first.
     * @throws JSONException when the answer is not a list of tracks.
     */
    @NonNull
    static List<XmPlaylistTrack> parseTracks(@NonNull String json) throws JSONException {
        List<XmPlaylistTrack> tracks = new ArrayList<>();

        JSONObject root = new JSONObject(json);
        JSONArray results = root.optJSONArray("results");
        if (results == null) {
            return tracks;
        }
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) {
                continue;
            }
            XmPlaylistTrack track = toTrack(item);
            if (track != null) {
                tracks.add(track);
            }
        }

        return tracks;
    }

    /**
     * Turns one entry of the channel list into a channel.
     */
    @NonNull
    static XmPlaylistChannel toChannel(@NonNull JSONObject item) {
        List<String> genres = new ArrayList<>();
        JSONArray genreArray = item.optJSONArray("genres");
        if (genreArray != null) {
            for (int i = 0; i < genreArray.length(); i++) {
                String genre = genreArray.optString(i, "");
                if (!genre.isEmpty()) {
                    genres.add(genre);
                }
            }
        }

        return new XmPlaylistChannel(
                item.optString("id", ""),
                item.optString("name", ""),
                item.optString("number", ""),
                item.optString("deeplink", ""),
                genres,
                item.optString("imageUrl", ""),
                item.optString("shortDescription", ""));
    }

    /**
     * Turns one entry of the track list into a track.
     */
    @Nullable
    static XmPlaylistTrack toTrack(@NonNull JSONObject item) {
        JSONObject trackObject = item.optJSONObject("track");
        if (trackObject == null) {
            return null;
        }

        List<String> artists = new ArrayList<>();
        JSONArray artistArray = trackObject.optJSONArray("artists");
        if (artistArray != null) {
            for (int i = 0; i < artistArray.length(); i++) {
                String artist = artistArray.optString(i, "");
                if (!artist.isEmpty()) {
                    artists.add(artist);
                }
            }
        }

        String albumImage = "";
        JSONObject spotify = item.optJSONObject("spotify");
        if (spotify != null) {
            albumImage = spotify.optString("albumImageMedium", "");
            if (albumImage.isEmpty()) {
                albumImage = spotify.optString("albumImageSmall", "");
            }
        }

        return new XmPlaylistTrack(trackObject.optString("title", ""), artists,
                parseTimestamp(item.optString("timestamp", "")), albumImage);
    }

    /**
     * Reads a time stamp of the service.
     *
     * @return the time in milliseconds since the epoch, or 0 when the time
     *         could not be read.
     */
    static long parseTimestamp(@Nullable String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }

        SimpleDateFormat format = new SimpleDateFormat(TIMESTAMP_FORMAT, Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            Date date = format.parse(value);
            if (date == null) {
                return 0;
            }
            return date.getTime();
        } catch (ParseException e) {
            return 0;
        }
    }

    /**
     * Performs a call of the service.
     *
     * @param path the path behind the address of the service.
     * @return the answer of the service.
     */
    @NonNull
    private Answer get(@NonNull String path) {
        String url = BASE_URL + path;
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return new Answer(url, response.code(), null, null);
            }
            return new Answer(url, response.code(), body.string(), null);
        } catch (IOException e) {
            return new Answer(url, 0, null, (e.getMessage() == null) ? e.toString() : e.getMessage());
        }
    }

    /**
     * Writes the failure of a call into the log.
     */
    private void logFailure(@NonNull Answer answer) {
        if (answer.error != null) {
            AppLog.w(TAG, "GET " + answer.url + " -> failed: " + answer.error);
        } else {
            AppLog.w(TAG, "GET " + answer.url + " -> " + answer.statusCode);
        }
    }

    /**
     * A client that does not wait for ever, so a slow service does not block
     * the playback.
     */
    @NonNull
    public static OkHttpClient withTimeouts(@NonNull OkHttpClient client) {
        return client.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build();
    }
}
