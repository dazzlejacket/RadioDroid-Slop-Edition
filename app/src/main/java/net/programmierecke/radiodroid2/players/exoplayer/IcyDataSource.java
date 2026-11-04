package net.programmierecke.radiodroid2.players.exoplayer;


import static androidx.media3.common.util.Util.closeQuietly;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;
import androidx.media3.common.util.UnstableApi;

import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.recording.StreamFeedGate;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static net.programmierecke.radiodroid2.Utils.getMimeType;


/**
 * An {@link HttpDataSource} that uses {@link OkHttpClient},
 * retrieves stream's {@link ShoutcastInfo} and {@link StreamLiveInfo} if any,
 * attempts to reconnect if connection is lost. These distinguishes it from {@link DefaultHttpDataSource}.
 * <p>
 * When connection is lost attempts to reconnect will made alongside with calling
 * {@link IcyDataSourceListener#onDataSourceConnectionLost()}.
 * After reconnecting time has passed
 * {@link IcyDataSourceListener#onDataSourceConnectionLostIrrecoverably()} will be called.
 **/
@UnstableApi
public class IcyDataSource implements HttpDataSource {

    public static final long DEFAULT_TIME_UNTIL_STOP_RECONNECTING = 2 * 60 * 1000; // 2 minutes

    public static final long DEFAULT_DELAY_BETWEEN_RECONNECTIONS = 0;

    public interface IcyDataSourceListener {
        /**
         * Called on first connection and after successful reconnection.
         */
        void onDataSourceConnected();

        /**
         * Called when connection is lost and reconnection attempts will be made.
         */
        void onDataSourceConnectionLost();

        /**
         * Called when data source gives up reconnecting.
         */
        void onDataSourceConnectionLostIrrecoverably();

        void onDataSourceShoutcastInfo(@Nullable ShoutcastInfo shoutcastInfo);

        void onDataSourceStreamLiveInfo(StreamLiveInfo streamLiveInfo);

        void onDataSourceBytesRead(byte[] buffer, int offset, int length);
    }

    private static final String TAG = "IcyDataSource";

    private DataSpec dataSpec;

    private final OkHttpClient httpClient;
    private final TransferListener transferListener;
    private final IcyDataSourceListener dataSourceListener;

    private Request request;

    private volatile ResponseBody responseBody;
    private Uri responseUri;
    private int responseCode = -1;
    private Map<String, List<String>> responseHeaders;

    private boolean opened;

    /**
     * The machine that takes the metadata out of the bytes of the stream.
     *
     * <p>It keeps its place between the reads, so that the audio of the
     * stream is the same as the audio that the player hears, no matter how
     * the bytes arrive.</p>
     */
    private IcyFrameStripper frameStripper = new IcyFrameStripper(0);

    /**
     * Says whether the bytes of this stream may still be given on.
     *
     * <p>The gate is closed when the station changes: the bytes of the old
     * stream must not go into the file of the next station and must not go
     * into the buffer of the time shift.</p>
     */
    private final StreamFeedGate feedGate = new StreamFeedGate();

    /**
     * Sets the machine that takes the metadata out.
     *
     * <p>The machine is made when the connection is opened. The setter is
     * there for the tests, which cannot open a connection.</p>
     *
     * @param stripper the machine.
     */
    void setFrameStripper(@NonNull IcyFrameStripper stripper) {
        this.frameStripper = stripper;
    }

    /**
     * Retires the source of a stream that does not play any more.
     *
     * <p>The source gives no bytes any more: the bytes of the old stream
     * must not go into the file of the next station and must not go into the
     * buffer of the time shift. The reader of the stream lives in a thread of
     * its own and it can be in the middle of a read when the station
     * changes, so the retirement is the only thing that holds the line.</p>
     */
    public void retire() {
        feedGate.retire();
    }

    /**
     * Whether the connection carries a playlist instead of audio.
     *
     * <p>The player reads the playlist of an HLS stream over the same kind of
     * connection. The text of the playlist is not audio, and it must not go
     * into a recording or into the buffer of the time shift.</p>
     */
    private boolean isPlaylistSource;

    ShoutcastInfo shoutcastInfo;
    private StreamLiveInfo streamLiveInfo;

    public IcyDataSource(@NonNull OkHttpClient httpClient,
                         @NonNull TransferListener listener,
                         @NonNull IcyDataSourceListener dataSourceListener) {
        this.httpClient = httpClient;
        this.transferListener = listener;
        this.dataSourceListener = dataSourceListener;
    }

    @Override
    public long open(DataSpec dataSpec) throws HttpDataSourceException {
        close();

        this.dataSpec = dataSpec;

        final boolean allowGzip = (dataSpec.flags & DataSpec.FLAG_ALLOW_GZIP) != 0;

        HttpUrl url = HttpUrl.parse(dataSpec.uri.toString());
        Request.Builder builder = new Request.Builder().url(url)
                .addHeader("Icy-MetaData", "1");

        if (!allowGzip) {
            builder.addHeader("Accept-Encoding", "identity");
        }

        request = builder.build();

        try {
            return connect();
        } catch (IOException e) {
            close();
            if (e instanceof HttpDataSourceException) throw (HttpDataSourceException) e;
            throw new HttpDataSourceException(e, dataSpec, HttpDataSourceException.TYPE_OPEN);
        }
    }

    private long connect() throws IOException {
        Response response;
        try {
            response = httpClient.newCall(request).execute();
        } catch (IOException e) {
            throw new HttpDataSourceException("Unable to connect to " + dataSpec.uri, e,
                    dataSpec, HttpDataSourceException.TYPE_OPEN);
        }

        responseCode = response.code();

        if (!response.isSuccessful()) {
            final Map<String, List<String>> headers = response.headers().toMultimap();
            String message = response.message();
            response.close();
            throw new InvalidResponseCodeException(responseCode, message, null, headers, dataSpec, new byte[0]);
        }

        // Media3 resolves relative HLS segments against getUri(), which must
        // be the final URL after redirects, not the address originally requested.
        responseUri = Uri.parse(response.request().url().toString());
        responseBody = response.body();
        assert responseBody != null;

        responseHeaders = response.headers().toMultimap();

        final MediaType contentType = responseBody.contentType();

        final String type = contentType == null ? getMimeType(dataSpec.uri.toString(), "audio/mpeg") : contentType.toString().toLowerCase();

        if (!REJECT_PAYWALL_TYPES.apply(type)) {
            close();
            throw new InvalidContentTypeException(type, dataSpec);
        }

        opened = true;

        dataSourceListener.onDataSourceConnected();
        transferListener.onTransferStart(this, dataSpec, true);

        if (type.equals("application/vnd.apple.mpegurl") || type.equals("application/x-mpegurl")) {
            // This connection carries the playlist of an HLS stream. The text
            // of the playlist is not audio.
            isPlaylistSource = true;
            return responseBody.contentLength();
        } else {
            isPlaylistSource = false;

            // try to get shoutcast information from stream connection
            shoutcastInfo = ShoutcastInfo.Decode(response);
            dataSourceListener.onDataSourceShoutcastInfo(shoutcastInfo);

            if (shoutcastInfo != null) {
                // A new connection begins with a new stream, so the machine
                // that takes the metadata out begins anew as well.
                frameStripper = new IcyFrameStripper(shoutcastInfo.metadataOffset);
            } else {
                frameStripper = new IcyFrameStripper(0);
            }

            return responseBody.contentLength();
        }
    }

    @Override
    public void close() throws HttpDataSourceException {
        responseUri = null;
        if (opened) {
            opened = false;
            transferListener.onTransferEnd(this, dataSpec, true);
        }

        if (responseBody != null) {
            closeQuietly(responseBody);
            responseBody = null;
        }
    }

    /**
     * Closes the connection of the stream without telling the listener.
     *
     * <p>The method is used when the reader of the stream is blocked in a
     * read of the socket and the connection has to be closed from another
     * thread, so that the read ends at once. The listener is not told,
     * because the reader itself tells the listener when the read fails.</p>
     *
     * <p>The close is written down in the log, so that the life of the
     * connection of a stream can be followed in the log of the app: the line
     * of the close and the line of the open belong to the same stream, and a
     * stream that is left behind can be seen to be closed. The lines carry no
     * name, no address and no secret of the user.</p>
     */
    public void closeConnection() {
        ResponseBody body = responseBody;
        if (body != null) {
            AppLog.i(TAG, "The connection of the stream is closed by the app.");
            closeQuietly(body);
            if (responseBody == body) {
                responseBody = null;
            }
        } else {
            AppLog.i(TAG, "There is no connection of the stream to close.");
        }
    }

    @Override
    public int read(byte[] buffer, int offset, int readLength) throws HttpDataSourceException {
        try {
            final int bytesTransferred = readInternal(buffer, offset, readLength);
            if (bytesTransferred > 0) transferListener.onBytesTransferred(this, dataSpec, true, bytesTransferred);
            return bytesTransferred;
        } catch (HttpDataSourceException readError) {
            dataSourceListener.onDataSourceConnectionLost();
            throw readError;
        }
    }

    void sendToDataSourceListenersWithoutMetadata(byte[] buffer, int offset, int bytesAvailable) {
        if (isPlaylistSource) {
            // The connection carries the text of a playlist. The text is not
            // audio, so it is not given to the recorder and not put into the
            // buffer of the time shift.
            return;
        }

        // The source of a stream that does not play any more gives no bytes:
        // a recording belongs to one station, and so does every part of the
        // buffer of the time shift.
        if (!feedGate.accepts()) {
            return;
        }

        if (bytesAvailable <= 0) {
            return;
        }

        try {
            // The machine that takes the metadata out keeps its place between
            // the reads, so that the audio of the stream is the same as the
            // audio that the player hears, no matter how the bytes arrive.
            frameStripper.strip(buffer, offset, bytesAvailable,
                    (data, start, count) -> dataSourceListener.onDataSourceBytesRead(data, start, count));
        } catch (IOException e) {
            // The listener does not write to a file, so this cannot happen.
            AppLog.e(TAG, "The bytes of the stream could not be read: " + e.getMessage());
        }
    }

    private int readInternal(byte[] buffer, int offset, int readLength) throws HttpDataSourceException {
        if (responseBody == null) {
            throw new HttpDataSourceException(dataSpec, HttpDataSourceException.TYPE_READ);
        }

        InputStream stream = responseBody.byteStream();

        int bytesRead = 0;
        try {
            bytesRead = stream.read(buffer, offset, readLength);
        } catch (IOException e) {
            throw new HttpDataSourceException(e, dataSpec, HttpDataSourceException.TYPE_READ);
        }

        sendToDataSourceListenersWithoutMetadata(buffer, offset, bytesRead);

        return bytesRead;
    }

    @Override
    public Uri getUri() {
        return responseUri;
    }

    @Override
    public void setRequestProperty(String name, String value) {
        // Ignored
    }

    @Override
    public void clearRequestProperty(String name) {
        // Ignored
    }

    @Override
    public void clearAllRequestProperties() {
        // Ignored
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return responseHeaders == null ? java.util.Collections.emptyMap() : responseHeaders;
    }

    @Override
    public int getResponseCode() {
        return responseCode;
    }

    @Override
    public void addTransferListener(TransferListener transferListener) {

    }
}
