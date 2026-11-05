package net.programmierecke.radiodroid2.recording.capture;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.players.exoplayer.IcyFrameStripper;
import net.programmierecke.radiodroid2.players.exoplayer.ReconnectController;
import net.programmierecke.radiodroid2.players.exoplayer.RetryPolicy;
import net.programmierecke.radiodroid2.recording.Recordable;
import net.programmierecke.radiodroid2.recording.RecordableListener;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.station.live.metadata.IcyMetadataParser;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * A recording of a radio stream that nobody hears.
 *
 * <p>The capture opens the stream of the station by itself and writes the
 * audio of the stream into the file of the recording. It does not play
 * anything: there is no audio output, no audio focus and no media session,
 * so a recording that runs in the background does not interrupt the music
 * of the user, does not silence a podcast and does not take the bluetooth
 * speaker of the user away from the phone that is talking on it.</p>
 *
 * <p>The bytes of the stream are the same bytes that the player of the app
 * would read: the metadata of the stream is taken out and the audio is
 * given to the recorder. The rules of the retry are the rules of the app:
 * the {@link ReconnectController} decides whether a broken stream is opened
 * again, so that the capture and the playback do not have two different
 * ideas about it.</p>
 *
 * <p>The class knows nothing of Android - the reading of the stream and the
 * retry live here, and the service that owns the capture lives beside it.
 * The state of the capture is told to a listener, so that the service can
 * show it.</p>
 */
public class SilentStreamCapture implements Recordable {

    private static final String TAG = "SilentStreamCapture";

    /** The state of the capture. */
    public enum State {
        /** The capture does not run. */
        IDLE,
        /** The stream is being opened. */
        CONNECTING,
        /** The stream runs and the audio is written into the file. */
        RECORDING,
        /** The stream failed and is opened again. */
        RECONNECTING,
        /** The capture was stopped. */
        STOPPED,
        /** The capture failed and cannot go on. */
        FAILED
    }

    /** What the capture tells the one that owns it. */
    public interface Listener {
        /**
         * The state of the capture has changed.
         *
         * @param state the new state.
         */
        void onCaptureState(@NonNull State state);

        /**
         * The stream of the station sent the metadata of a song.
         *
         * @param metadata the metadata of the stream, as the keys and values
         *                 that the station sent.
         * @param atMillis the moment of the system when the metadata arrived.
         * @param bytesBefore the place in the stream at which the song began.
         *                   The place is counted in the bytes of the audio,
         *                   from the beginning of the stream.
         */
        void onCaptureMetadata(@NonNull Map<String, String> metadata, long atMillis,
                               long bytesBefore);

        /**
         * The stream broke and is opened again. The recording goes on and
         * holds a gap.
         *
         * @param gapMillis how long the gap is likely to be.
         */
        void onCaptureGap(long gapMillis);

        /**
         * The capture cannot go on. The reason is for the log and for the
         * screen of the schedules.
         *
         * @param reason why the capture failed, in the words of the user.
         */
        void onCaptureFailure(@NonNull String reason);
    }

    /**
     * The station sends a playlist of HLS and not a stream of audio.
     *
     * <p>The failure of this kind is not worth a retry: the address of the
     * station does not change, and a recording of a playlist is not a
     * recording of a station.</p>
     */
    private static class PlaylistException extends IOException {
        PlaylistException() {
            super("The station sends a playlist of HLS, which cannot be recorded yet.");
        }
    }

    /** How many bytes are read at a time. */
    private static final int READ_BUFFER = 32 * 1024;

    /** The name of the file of a recording of a stream without metadata. */
    private static final String DEFAULT_EXTENSION = "mp3";

    private final String streamUrl;
    private final String stationName;
    private final OkHttpClient httpClient;
    private final ReconnectController reconnectController;

    /** The name of the programme that the user gave to the recording. */
    private volatile String programName = "";

    private volatile boolean stopped;
    private volatile boolean running;
    private volatile State state = State.IDLE;
    private volatile long bytesCaptured;
    private volatile long gaps;

    /**
     * The number of the bytes of the audio between two blocks of the
     * metadata.
     *
     * <p>The station says the name of the song that is playing in every block
     * of the metadata, and the blocks sit in the stream every so many bytes.
     * A song that begins between two blocks is therefore only noticed at the
     * block that follows it, and the place of the song is known to within one
     * block.</p>
     */
    private volatile int metadataIntervalBytes;

    private RecordableListener recordableListener;
    private StreamLiveInfo liveInfo;
    private Listener listener;
    private Thread thread;

    /** The context of the app, for the question whether the network is there. */
    private android.content.Context appContext;

    public SilentStreamCapture(@NonNull String streamUrl, @NonNull String stationName,
                               @NonNull OkHttpClient httpClient) {
        this.streamUrl = streamUrl;
        this.stationName = stationName;
        this.httpClient = httpClient;
        this.reconnectController = new ReconnectController(new RetryPolicy());
    }

    /** Gives the capture the context of the app. */
    public void setAppContext(@NonNull android.content.Context context) {
        this.appContext = context.getApplicationContext();
    }

    /**
     * Gives the capture the name of the programme that the user gave.
     *
     * <p>The name belongs in the name of the file of the recording, so that
     * the file of a show can be found again by the name of the show.</p>
     */
    public void setProgramName(@Nullable String name) {
        this.programName = (name == null) ? "" : name;
    }

    /**
     * The listener that is told about the state of the capture.
     */
    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    /**
     * Starts the capture.
     *
     * @param recordableListener where the audio of the stream is written.
     */
    public void start(@NonNull RecordableListener recordableListener) {
        if (running) {
            return;
        }
        this.recordableListener = recordableListener;
        this.stopped = false;
        this.running = true;

        if (isAPlaylist(streamUrl)) {
            // The station sends a playlist and not a stream of audio. There is
            // nothing to read, and a retry would not help.
            fail(new PlaylistException().getMessage());
            return;
        }

        setState(State.CONNECTING);
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                readUntilStopped();
            }
        }, "radio-capture");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Stops the capture. The file of the recording is closed by the one
     * that owns the capture.
     */
    public void stop() {
        stopped = true;
        running = false;
        Thread current = thread;
        if (current != null) {
            current.interrupt();
        }
        if (state != State.FAILED) {
            setState(State.STOPPED);
        }
    }

    /**
     * The capture cannot go on.
     *
     * <p>The failure of this kind is the end of the recording: the state
     * stays {@link State#FAILED}, so that the one that owns the capture knows
     * that the file it waits for is not the file of a recording.</p>
     *
     * @param reason why the capture failed.
     */
    private void fail(@NonNull String reason) {
        stopped = true;
        running = false;
        state = State.FAILED;
        AppLog.w(TAG, "The capture of the recording failed: " + reason);
        final Listener target = listener;
        if (target != null) {
            target.onCaptureState(State.FAILED);
            target.onCaptureFailure(reason);
        }
    }

    /** Whether the capture runs at the moment. */
    public boolean isRunning() {
        return running && !stopped;
    }

    /** The state of the capture. */
    @NonNull
    public State getState() {
        return state;
    }

    /** How many bytes of audio the capture has written. */
    public long getBytesCaptured() {
        return bytesCaptured;
    }

    /** How many times the stream broke while the capture ran. */
    public long getGapCount() {
        return gaps;
    }

    /**
     * The reading of the stream, with the retry of the app.
     */
    private void readUntilStopped() {
        while (!stopped) {
            try {
                readOnce();
            } catch (PlaylistException playlist) {
                // The station cannot be recorded at all. The capture stops
                // here, and the schedule says that the recording failed.
                fail(playlist.getMessage());
                return;
            } catch (IOException failure) {
                if (stopped) {
                    break;
                }
                AppLog.w(TAG, "The stream of the recording failed: " + failure.getMessage());
            }
            if (stopped) {
                break;
            }
            handleFailure();
        }
        setState(State.STOPPED);
    }

    /**
     * Whether the address of a station is the address of a playlist of HLS.
     *
     * @param url the address of the station.
     * @return true when the station sends a playlist.
     */
    public static boolean isAPlaylist(@NonNull String url) {
        return url.toLowerCase(java.util.Locale.ROOT).contains(".m3u8");
    }

    /**
     * Opens the stream and reads it until it ends or the capture is stopped.
     */
    private void readOnce() throws IOException {
        final Request request = new Request.Builder()
                .url(streamUrl)
                .addHeader("Icy-MetaData", "1")
                .addHeader("User-Agent", "RadioDroid")
                .build();

        final Response response = httpClient.newCall(request).execute();
        try {
            if (!response.isSuccessful()) {
                throw new IOException("The station answered with " + response.code());
            }
            final String contentType = response.header("Content-Type");
            if (contentType != null
                    && contentType.toLowerCase(java.util.Locale.ROOT).contains("mpegurl")) {
                throw new PlaylistException();
            }
            final ResponseBody body = response.body();
            if (body == null) {
                throw new IOException("The station sent no stream");
            }

            final int metaint = metaintOf(response);
            metadataIntervalBytes = metaint;
            final IcyFrameStripper stripper = new IcyFrameStripper(metaint,
                    new IcyFrameStripper.MetadataSink() {
                        @Override
                        public void onMetadata(@NonNull byte[] data, int length) {
                            onMetadataBlock(data, length);
                        }
                    });

            final InputStream input = body.byteStream();
            final byte[] buffer = new byte[READ_BUFFER];
            setState(State.RECORDING);
            reconnectController.onPlaybackStarted();

            while (!stopped) {
                final int read = input.read(buffer);
                if (read < 0) {
                    // The stream ended. A stream of a radio does not end by
                    // itself, so this is a failure of the station.
                    throw new IOException("The stream ended");
                }
                stripper.strip(buffer, 0, read, new IcyFrameStripper.AudioSink() {
                    @Override
                    public void onAudio(@NonNull byte[] data, int offset, int length)
                            throws IOException {
                        writeAudio(data, offset, length);
                    }
                });
            }
        } finally {
            response.close();
        }
    }

    /**
     * The length of the metadata interval of the stream, from the head of the
     * answer of the station.
     */
    private static int metaintOf(@NonNull Response response) {
        final String header = response.header("icy-metaint");
        if (header == null) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(header.trim()));
        } catch (NumberFormatException notANumber) {
            return 0;
        }
    }

    /**
     * Writes a piece of the audio of the stream into the file of the
     * recording.
     */
    private void writeAudio(@NonNull byte[] data, int offset, int length) {
        final RecordableListener target = recordableListener;
        if (target == null || length <= 0) {
            return;
        }
        // The buffer of the reading is used again, so the bytes are copied
        // before they are given away.
        final byte[] copy = new byte[length];
        System.arraycopy(data, offset, copy, 0, length);
        target.onBytesAvailable(copy, 0, length);
        bytesCaptured += length;
    }

    /**
     * The metadata block of the stream became a song of the station.
     */
    private void onMetadataBlock(@NonNull byte[] data, int length) {
        final Map<String, String> metadata = IcyMetadataParser.parse(data, null);
        if (metadata.isEmpty()) {
            return;
        }
        // The separators of the user are the separators of the app, so that
        // the song of a recording is split the same way as the song of the
        // playback.
        liveInfo = (appContext != null)
                ? new StreamLiveInfo(metadata, Utils.getMetadataSeparators(appContext))
                : new StreamLiveInfo(metadata);
        final Listener target = listener;
        if (target != null) {
            target.onCaptureMetadata(metadata, System.currentTimeMillis(),
                    thePlaceOfTheSongInTheStream());
        }
    }

    /**
     * The place in the stream at which the song that was just announced
     * began.
     *
     * <p>The station says the name of the song in every block of the
     * metadata, and the blocks sit in the stream every {@code icy-metaint}
     * bytes. A song that begins between two blocks is only noticed at the
     * block that follows it, and the place of the song is known to within
     * one block. The middle of the block is the best guess: the error is at
     * most half a block, and the block is short.</p>
     *
     * @return the place in the stream, counted in the bytes of the audio.
     */
    private long thePlaceOfTheSongInTheStream() {
        final int interval = metadataIntervalBytes;
        if (interval <= 0) {
            return bytesCaptured;
        }
        return Math.max(0L, bytesCaptured - (interval / 2L));
    }

    /**
     * The number of the bytes of the audio between two blocks of the
     * metadata of the stream.
     *
     * @return the number of the bytes, or 0 when the station does not send
     *         metadata.
     */
    public int getMetadataIntervalBytes() {
        return metadataIntervalBytes;
    }

    /**
     * The stream broke. The rules of the app decide what happens now.
     */
    private void handleFailure() {
        gaps++;
        final boolean networkAvailable = hasNetwork();
        final ReconnectController.Decision decision =
                reconnectController.onStreamFailure(networkAvailable);

        final Listener target = listener;
        switch (decision) {
            case IGNORE:
                AppLog.i(TAG, "The stream of the recording failed, but the capture was stopped.");
                stopped = true;
                return;
            case WAIT_FOR_NETWORK:
                AppLog.i(TAG, "The stream of the recording failed, and there is no network.");
                setState(State.RECONNECTING);
                waitForTheNetwork();
                return;
            case RETRY_PERIODIC:
                AppLog.i(TAG, "The stream of the recording failed, and it is tried again later.");
                setState(State.RECONNECTING);
                sleep(reconnectController.getDelayMillis());
                return;
            case RECONNECT:
            default:
                AppLog.i(TAG, "The stream of the recording failed, and it is opened again.");
                setState(State.RECONNECTING);
                if (target != null) {
                    target.onCaptureGap(reconnectController.getDelayMillis());
                }
                sleep(reconnectController.getDelayMillis());
                break;
        }
    }

    /**
     * Waits until the network is back.
     */
    private void waitForTheNetwork() {
        while (!stopped) {
            if (hasNetwork()) {
                reconnectController.onNetworkRestored();
                return;
            }
            sleep(1000L);
        }
    }

    /**
     * Whether the phone has a network at the moment.
     */
    private boolean hasNetwork() {
        return appContext != null && Utils.hasAnyConnection(appContext);
    }

    /**
     * Waits, and wakes up at once when the capture is stopped.
     */
    private void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            stopped = true;
        }
    }

    private void setState(@NonNull State newState) {
        state = newState;
        final Listener target = listener;
        if (target != null) {
            target.onCaptureState(newState);
        }
    }

    // --- the recordable ---

    @Override
    public boolean canRecord() {
        return streamUrl != null && !streamUrl.isEmpty();
    }

    @Override
    public void startRecording(@NonNull RecordableListener recordableListener) {
        start(recordableListener);
    }

    @Override
    public void stopRecording() {
        stop();
    }

    @Override
    public boolean isRecording() {
        return isRunning();
    }

    /**
     * The words that the name of the file of the recording is built of.
     *
     * <p>The name of the file is written when the recording begins, and the
     * station has usually not said anything at that moment. The name
     * therefore carries the station and the time, and the song of the
     * recording is in the timeline of the recording - not in its name.</p>
     */
    @Override
    public Map<String, String> getRecordNameFormattingArgs() {
        final Map<String, String> args = new HashMap<>();
        args.put("station", stationName);
        args.put("program", programName);
        final StreamLiveInfo info = liveInfo;
        args.put("artist", (info != null && info.getArtist() != null) ? info.getArtist() : "");
        args.put("track", (info != null && info.getTrack() != null) ? info.getTrack() : "");
        return args;
    }

    @Override
    public String getExtension() {
        return DEFAULT_EXTENSION;
    }

    @Nullable
    @Override
    public StreamLiveInfo getRecordLiveInfo() {
        return liveInfo;
    }

    /** The name of the station that is recorded. */
    @NonNull
    public String getStationName() {
        return stationName;
    }

    /** The address of the stream of the station. */
    @NonNull
    public String getStreamUrl() {
        return streamUrl;
    }
}
