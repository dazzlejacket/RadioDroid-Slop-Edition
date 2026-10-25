package net.programmierecke.radiodroid2.importing;

import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Talks to an Xtream Codes server.
 *
 * <p>The server offers the list of the live channels, the categories they
 * belong to and the address of every stream. Only the live channels are
 * used, because the app is a radio player.</p>
 */
public class XtreamClient {

    private static final String TAG = "XtreamClient";

    /** The categories of the channels of the account. */
    public static class Category {
        public final String id;
        public final String name;

        public Category(@NonNull String id, @NonNull String name) {
            this.id = id;
            this.name = name;
        }

        @NonNull
        @Override
        public String toString() {
            return name;
        }
    }

    private final OkHttpClient httpClient;
    private final XtreamCredentials credentials;

    public XtreamClient(@NonNull OkHttpClient httpClient, @NonNull XtreamCredentials credentials) {
        this.httpClient = httpClient;
        this.credentials = credentials;
    }

    /**
     * Checks the address and the account.
     *
     * @return true when the server accepted the account.
     * @throws IOException when the server cannot be reached.
     */
    public boolean authenticate() throws IOException {
        String response = get(null);
        if (response == null) {
            return false;
        }

        try {
            JSONObject root = new JSONObject(response);
            JSONObject userInfo = root.optJSONObject("user_info");
            if (userInfo != null) {
                if (userInfo.has("auth")) {
                    return userInfo.optInt("auth", 0) > 0;
                }
                // Some servers do not write the auth flag, but they do write
                // the name of the account.
                return !userInfo.optString("username", "").isEmpty();
            }
            // Some servers answer with an empty object when the account is
            // wrong. A list means that the server answered without asking
            // for the account, which is not what we expect here.
            return false;
        } catch (JSONException e) {
            AppLog.w(TAG, "The answer of the server could not be read: " + e.getMessage());
            return false;
        }
    }

    /**
     * The categories of the live channels.
     *
     * @return the categories, or an empty list when there are none.
     * @throws IOException when the server cannot be reached.
     */
    @NonNull
    public List<Category> getCategories() throws IOException {
        List<Category> categories = new ArrayList<>();

        String response = get("get_live_categories");
        if (response == null) {
            return categories;
        }

        try {
            JSONArray array = new JSONArray(response);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String id = item.optString("category_id", "");
                String name = item.optString("category_name", "");
                if (!name.isEmpty()) {
                    categories.add(new Category(id, name));
                }
            }
        } catch (JSONException e) {
            AppLog.w(TAG, "The categories could not be read: " + e.getMessage());
        }

        return categories;
    }

    /**
     * The live channels of the account.
     *
     * @param categoryId the category to ask for, or {@code null} for all of
     *                   them.
     * @return the channels.
     * @throws IOException when the server cannot be reached.
     */
    @NonNull
    public List<ImportStation> getLiveStreams(@Nullable String categoryId) throws IOException {
        List<ImportStation> stations = new ArrayList<>();

        String response = get("get_live_streams", categoryId);
        if (response == null) {
            return stations;
        }

        try {
            JSONArray array = new JSONArray(response);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                ImportStation station = toStation(item);
                if (station != null) {
                    stations.add(station);
                }
            }
        } catch (JSONException e) {
            AppLog.w(TAG, "The channels could not be read: " + e.getMessage());
        }

        return stations;
    }

    /**
     * Turns one channel of the server into a station.
     */
    @Nullable
    private ImportStation toStation(@NonNull JSONObject item) {
        String streamId = item.optString("stream_id", "");
        if (streamId.isEmpty()) {
            streamId = item.optString("num", "");
        }
        if (streamId.isEmpty()) {
            return null;
        }

        ImportStation station = new ImportStation();
        station.name = item.optString("name", "");
        station.group = item.optString("category_name", "");
        station.logoUrl = item.optString("stream_icon", "");
        station.channelId = streamId;
        // The identifier of the stream only means something at this server.
        // It is not the identifier of a channel at the xmplaylist service and
        // must never be written into that field.
        station.xtreamStreamId = item.optString("stream_id", "");
        station.bitrate = item.optInt("bitrate", 0);

        String extension = item.optString("container_extension", "");
        String directSource = item.optString("direct_source", "");
        if (!directSource.isEmpty()) {
            station.streamUrl = directSource;
        } else {
            station.streamUrl = credentials.getLiveStreamUrl(streamId, extension);
        }
        station.hls = M3uImportParser.isHlsUrl(station.streamUrl);

        // The name of the group is not always written. The id of the
        // category is, so it is used as a second name.
        if (station.group.isEmpty()) {
            String categoryId = item.optString("category_id", "");
            if (!categoryId.isEmpty()) {
                station.group = categoryId;
            }
        }

        station.ensureUuid();
        return station;
    }

    /**
     * Performs a call of the API.
     *
     * @param action the action to call, or {@code null} for the information
     *               about the account.
     * @return the answer of the server, or {@code null} when the call
     *         failed.
     */
    @Nullable
    private String get(@Nullable String action) {
        return get(action, null);
    }

    /**
     * Performs a call of the API.
     *
     * @param action      the action to call, or {@code null} for the
     *                    information about the account.
     * @param categoryId  the category to ask for, may be {@code null}.
     * @return the answer of the server, or {@code null} when the call
     *         failed.
     */
    @Nullable
    private String get(@Nullable String action, @Nullable String categoryId) {
        if (!credentials.isComplete()) {
            return null;
        }

        HttpUrl.Builder urlBuilder = HttpUrl.parse(credentials.getPlayerApiUrl()).newBuilder();
        urlBuilder.addQueryParameter("username", credentials.username);
        urlBuilder.addQueryParameter("password", credentials.password);
        if (action != null) {
            urlBuilder.addQueryParameter("action", action);
        }
        if (categoryId != null && !categoryId.isEmpty()) {
            urlBuilder.addQueryParameter("category_id", categoryId);
        }

        Request request = new Request.Builder()
                .url(urlBuilder.build())
                .header("Accept", "application/json")
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                AppLog.w(TAG, "The server answered with " + response.code());
                return null;
            }
            return body.string();
        } catch (IOException e) {
            AppLog.w(TAG, "The server could not be reached: " + e.getMessage());
            return null;
        }
    }

    /**
     * A client that does not wait for ever, so a wrong address does not
     * freeze the import.
     */
    @NonNull
    public static OkHttpClient withTimeouts(@NonNull OkHttpClient client) {
        return client.newBuilder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();
    }
}
