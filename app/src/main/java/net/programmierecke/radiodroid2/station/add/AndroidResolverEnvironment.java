package net.programmierecke.radiodroid2.station.add;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The things that the search for a stream needs from the outside, as the
 * app gives them.
 *
 * <p>The class reads the web and asks the directory of the radio browser.
 * The search itself is written against {@link ResolverEnvironment} and does
 * not know this class, so that the search can be checked in a unit test
 * without a network.</p>
 */
public class AndroidResolverEnvironment implements ResolverEnvironment {

    private static final String TAG = "ResolverEnvironment";

    /** The largest document that is read, so that a huge file cannot fill
     *  the memory of the device. */
    public static final int MAX_DOCUMENT_BYTES = 512 * 1024;

    private final OkHttpClient client;
    private final StreamProber prober;
    private final android.content.Context context;

    /**
     * The world of the app.
     *
     * @param context the context of the app.
     * @param client  the client of the app.
     */
    public AndroidResolverEnvironment(@NonNull android.content.Context context, @NonNull OkHttpClient client) {
        this.context = context.getApplicationContext();
        this.client = client;
        // The search asks many addresses in a row. A server that does not
        // answer must not hold the search for minutes.
        this.prober = new StreamProber(StreamProber.withProbeTimeouts(client));
    }

    @NonNull
    @Override
    public StreamProber.ProbeResult probe(@NonNull String url) {
        return prober.probe(url);
    }

    @Nullable
    @Override
    public Document read(@NonNull String url) {
        Request request;
        try {
            request = new Request.Builder().url(url).get().build();
        } catch (IllegalArgumentException e) {
            AppLog.w(TAG, "the address could not be read: " + e.getMessage());
            return null;
        }
        Response response = null;
        try {
            response = client.newCall(request).execute();
            if (!response.isSuccessful()) {
                return null;
            }
            String type = response.header("Content-Type");
            ResponseBody body = response.body();
            if (body == null) {
                return null;
            }
            // Only the beginning of the document is read. A page of a
            // station is small, but a file that is offered instead of one
            // may be of any size.
            byte[] bytes = readAtMost(body.byteStream(), MAX_DOCUMENT_BYTES);
            String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            return new Document(url, type, text);
        } catch (IOException e) {
            AppLog.w(TAG, "the document could not be read: " + e.getMessage());
            return null;
        } catch (Exception e) {
            AppLog.w(TAG, "the document could not be read: " + e.getMessage());
            return null;
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    @NonNull
    @Override
    public List<DirectoryStation> searchDirectory(@NonNull String keywords, int limit) {
        List<DirectoryStation> found = new ArrayList<>();
        if (keywords.isEmpty()) {
            return found;
        }
        try {
            RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
            List<DataRadioStation> stations = net.programmierecke.radiodroid2.Utils.getStationsByName(
                    app.getHttpClient(), context, keywords, limit);
            if (stations == null) {
                return found;
            }
            for (DataRadioStation station : stations) {
                found.add(new DirectoryStation(station.StationUuid, station.Name, station.StreamUrl,
                        station.HomePageUrl, station.IconUrl, station.Country, station.Language,
                        station.TagsAll));
            }
        } catch (Exception e) {
            AppLog.w(TAG, "the directory could not be asked: " + e.getMessage());
        }
        return found;
    }

    /**
     * Reads the beginning of a stream, at most a given number of bytes.
     *
     * <p>The method exists because the method of the stream that reads a
     * given number of bytes is only there since Android 13, and the app
     * runs on Android 6 and newer.</p>
     *
     * @param input  the stream to read.
     * @param limit  the number of bytes to read at most.
     * @return the bytes that were read.
     * @throws IOException when the stream could not be read.
     */
    @NonNull
    private static byte[] readAtMost(@NonNull InputStream input, int limit) throws IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int total = 0;
        while (total < limit) {
            int wanted = Math.min(chunk.length, limit - total);
            int read = input.read(chunk, 0, wanted);
            if (read < 0) {
                break;
            }
            buffer.write(chunk, 0, read);
            total += read;
        }
        return buffer.toByteArray();
    }

    /**
     * The name of the kind of the answer of the server, in small letters.
     *
     * @param contentType the name of the kind, may be null.
     * @return the name of the kind in small letters.
     */
    @NonNull
    static String normalizeContentType(@Nullable String contentType) {
        return contentType == null ? "" : contentType.trim().toLowerCase(Locale.US);
    }
}
