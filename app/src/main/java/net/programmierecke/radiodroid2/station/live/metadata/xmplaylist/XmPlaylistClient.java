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
     * The channels of the service.
     *
     * @return the channels, or an empty list when the service cannot be
     *         reached.
     */
    @NonNull
    public List<XmPlaylistChannel> getChannels() {
        List<XmPlaylistChannel> channels = new ArrayList<>();

        String response = get("station");
        if (response == null) {
            return channels;
        }

        try {
            JSONObject root = new JSONObject(response);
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
        } catch (JSONException e) {
            AppLog.w(TAG, "The channels could not be read: " + e.getMessage());
        }

        return channels;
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
        List<XmPlaylistTrack> tracks = new ArrayList<>();

        if (deeplink.trim().isEmpty()) {
            return tracks;
        }

        String response = get("station/" + deeplink.trim());
        if (response == null) {
            return tracks;
        }

        try {
            JSONObject root = new JSONObject(response);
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
        } catch (JSONException e) {
            AppLog.w(TAG, "The tracks could not be read: " + e.getMessage());
        }

        return tracks;
    }

    /**
     * Turns one entry of the channel list into a channel.
     */
    @NonNull
    private XmPlaylistChannel toChannel(@NonNull JSONObject item) {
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
    private XmPlaylistTrack toTrack(@NonNull JSONObject item) {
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
     * @return the answer of the service, or {@code null} when the call
     *         failed.
     */
    @Nullable
    private String get(@NonNull String path) {
        Request request = new Request.Builder()
                .url(BASE_URL + path)
                .header("Accept", "application/json")
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                AppLog.w(TAG, "The service answered with " + response.code());
                return null;
            }
            return body.string();
        } catch (IOException e) {
            AppLog.w(TAG, "The service could not be reached: " + e.getMessage());
            return null;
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
