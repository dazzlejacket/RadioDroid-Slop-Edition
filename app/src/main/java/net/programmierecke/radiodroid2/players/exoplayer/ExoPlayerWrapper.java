package net.programmierecke.radiodroid2.players.exoplayer;



import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.logging.Diagnostics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.Metadata;
import androidx.media3.extractor.metadata.icy.IcyHeaders;
import androidx.media3.extractor.metadata.icy.IcyInfo;
import androidx.media3.extractor.metadata.id3.Id3Frame;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.datasource.DataSource;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory;
import androidx.media3.extractor.ts.TsExtractor;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.common.util.UnstableApi;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.players.PlayState;
import net.programmierecke.radiodroid2.players.PlayerWrapper;
import net.programmierecke.radiodroid2.recording.RecordableListener;
import net.programmierecke.radiodroid2.recording.TimeshiftManager;
import net.programmierecke.radiodroid2.utils.PreferenceValues;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.station.live.metadata.Id3MetadataParser;
import net.programmierecke.radiodroid2.station.live.metadata.IcyMetadataParser;
import net.programmierecke.radiodroid2.utils.NetworkMonitor;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

@UnstableApi
public class ExoPlayerWrapper implements PlayerWrapper, IcyDataSource.IcyDataSourceListener, Player.Listener {

    final private String TAG = "ExoPlayerWrapper";

    // Rewind feature: this is a single 15s live <-> -15s toggle, so we only need to retain a
    // little more than one 15s step. The extra headroom covers ICY segment-boundary snapping
    // and byte-rate estimation variance so a full 15s is always available. Keeping this small
    // (vs. a long time-shift window) keeps the memory and any battery cost negligible.
    // The ExoPlayer LoadControl back-buffer keeps decoded samples so the seek is accepted;
    // the RingBufferDataSource retains the corresponding raw stream bytes to serve the rewind.
    private static final int REWIND_BACK_BUFFER_MS = 20_000;

    // Raw byte capacity of the time-shift ring buffer. Sized for REWIND_BACK_BUFFER_MS at a
    // generous ~192 kbps (24 KB/s) so typical talk/news streams fit comfortably (~470 KB).
    private static final int REWIND_RING_BUFFER_BYTES = (REWIND_BACK_BUFFER_MS / 1000) * 24 * 1024;

    // How often the playback is checked for a stream that stopped delivering
    // audio.
    private static final long STALL_CHECK_INTERVAL_MS = 2_000L;

    // How long the stream may be silent before the read is given up. The
    // stream is opened again then. The value comes from the delivery policy,
    // because it has to be longer than the silence of a live feed.
    private static final int STREAM_READ_TIMEOUT_SECONDS = StreamDeliveryPolicy.READ_TIMEOUT_SECONDS;

    // How long the player may wait for data before the stream is opened
    // again. A player that buffers is waiting for data, and that is normal
    // while a station starts. But a player that waits for ever gets no data,
    // because the connection is gone, and then the radio would be silent
    // without a word. The time is generous, so that a slow station is not
    // taken for a broken one.
    private static final long STUCK_BUFFERING_TIMEOUT_MS = 60_000L;

    private ExoPlayer player;
    private PlayListener stateListener;

    private String streamUrl;

    //private DefaultBandwidthMeter bandwidthMeter;

    private RecordableListener recordableListener;

    // The live information of the stream, so that the name of a recording file
    // can carry the artist and the title of the track.
    private volatile StreamLiveInfo lastLiveInfo;

    private long totalTransferredBytes;
    private long currentPlaybackTransferredBytes;

    private boolean isHls;
    private boolean isPlayingFlag;

    // The state of the player and the time of the last change, so the log
    // can say how long the stream was buffering.
    private int lastPlaybackState = -1;
    private boolean lastPlayWhenReady;
    private long bufferingStartedAt;

    private Handler playerThreadHandler;
    private long lastObservedAudioPosition = -1;

    /** The song the stream named last, empty when the stream named none. */
    private String lastAnnouncedTitle = "";

    private Context context;
    private MediaSource audioSource;
    private RadioDataSourceFactory radioDataSourceFactory;
    private boolean rewindEnabled;

    private Runnable fullStopTask;

    // The single authority for every "should the stream be tried again"
    // decision. The load error policy, the stall detector and the network
    // monitor all ask it, so there is only one attempt budget and only one
    // backoff.
    private final ReconnectController reconnectController = new ReconnectController(new RetryPolicy());

    // Detects a stream that stopped delivering audio while the player still
    // believes it is playing. The threshold comes from the delivery policy:
    // it has to be longer than the silence of a live feed, so that a feed
    // that pauses is not taken for a broken one.
    private final PlaybackStallDetector stallDetector = new PlaybackStallDetector(
            StreamDeliveryPolicy.STALL_THRESHOLD_MILLIS,
            PlaybackStallDetector.DEFAULT_STARTUP_GRACE_MILLIS);

    // Notices a stream that the player cannot play: the player goes back to
    // buffering again and again, because the bytes arrive but cannot be
    // decoded. The decision to open the stream again is not made here, it
    // belongs to the reconnect controller.
    private final PlaybackLoopDetector loopDetector = new PlaybackLoopDetector();

    // The numbers that say how the playback went. They are written into the
    // log, so that a stream that does not sound right can be looked at.
    private final PlaybackMetrics metrics = new PlaybackMetrics();

    // When the numbers were written into the log the last time.
    private long metricsWrittenAtMillis = 0;

    // How often the numbers of a running playback are written into the log.
    private static final long METRICS_INTERVAL_MILLIS = 60_000L;

    private Runnable stallWatchdogTask;

    // The pending automatic reconnect, if any.
    private Runnable pendingReconnect;

    // Whether the user was already told that the stream is broken and that
    // the app keeps trying. The message is shown only once per stream.
    private boolean periodicRecoveryReported = false;

    // Keeps the bytes of the pre recording and the bytes of the live stream
    // in the right order in the recorded file.
    private final Object recordingLock = new Object();

    private final NetworkMonitor networkMonitor = new NetworkMonitor();
    private volatile net.programmierecke.radiodroid2.station.StreamQuality verifiedQuality;
    private volatile boolean playingHls;

    private final NetworkMonitor.Callback networkCallback = new NetworkMonitor.Callback() {
        @Override
        public void onNetworkAvailable() {
            if (fullStopTask != null && player != null && audioSource != null && Utils.hasAnyConnection(context)) {
                AppLog.i(TAG, "Regained connection. Resuming playback.");

                cancelStopTask();
                cancelReconnect();

                // The stream was only broken because the network was gone, so
                // it gets a fresh attempt budget.
                reconnectController.onNetworkRestored();

                reopenStream();
            }
        }
    };


    @Override
    public void playRemote(@NonNull OkHttpClient httpClient, @NonNull String streamUrl, @NonNull Context context, boolean isAlarm) {
        // I don't know why, but it is still possible that streamUrl is null,
        // I still get exceptions from this from google
        if (!streamUrl.equals(this.streamUrl)) {
            currentPlaybackTransferredBytes = 0;

            // Another station is played. A recording that runs belongs to the
            // station that is played now, so it is ended here. Without this,
            // the file of the recording would carry the audio of two
            // stations.
            stopRecording();

            // The source of the stream that played until now is retired
            // before the buffer of the time shift is emptied. The reader of
            // the old stream lives in a thread of its own and it can be in the
            // middle of a read at this moment: without the retirement its
            // last bytes would land in the buffer of the station that plays
            // now, and the buffer would carry two stations.
            retireDataSource();

            // The buffer of the time shift belongs to one station as well.
            final TimeshiftManager timeshift = TimeshiftManager.get(context);
            if (timeshift != null) {
                timeshift.reset();
            }
        }

        this.context = context;
        this.streamUrl = streamUrl;
        this.verifiedQuality = null;
        this.playingHls = Utils.urlIndicatesHlsStream(streamUrl);
        lastObservedAudioPosition = -1;
        lastAnnouncedTitle = "";

        boolean newPlayer = false;

        cancelStopTask();
        cancelReconnect();

        // A new stream starts with a full attempt budget.
        reconnectController.onPlaybackStarted();
        periodicRecoveryReported = false;
        stallDetector.onStreamStarted(System.currentTimeMillis());
        loopDetector.onStreamStarted(System.currentTimeMillis());
        metrics.onStreamStarted(System.currentTimeMillis());
        metricsWrittenAtMillis = 0;

        stateListener.onStateChanged(PlayState.PrePlaying);

        // Rewind feature: on by default, opt-out via settings. When disabled, no back-buffer
        // and no ring buffer are kept, so there is zero extra memory/CPU.
        rewindEnabled = AppPreferences.of(context.getApplicationContext())
                .getBoolean("enable_rewind", true);

        if (player != null) {
            player.stop();
            String prefKey = AppPreferences.of(context.getApplicationContext())
                    .getString("settings_preferred_quality", "auto");
            int maxAudioBitrate = net.programmierecke.radiodroid2.station.StreamQuality.PreferredQuality
                    .fromKey(prefKey).maxAudioBitrateBps;
            player.setTrackSelectionParameters(
                    player.getTrackSelectionParameters().buildUpon()
                            .setMaxAudioBitrate(maxAudioBitrate)
                            .build());
        }

        if (player == null) {
            ExoPlayer.Builder playerBuilder = new ExoPlayer.Builder(context);
            if (AppPreferences.of(context).getBoolean("settings_srm_enabled", false)
                    && net.programmierecke.radiodroid2.station.live.metadata.srm.SrmProvider.supported(context)) {
                playerBuilder.setRenderersFactory(new SrmRenderersFactory(context, srmTap));
            }
            // The buffer of a live stream has to bridge the silence of the
            // feed. The values come from the delivery policy, so that the
            // buffer and the timers of the stream cannot drift apart.
            DefaultLoadControl.Builder loadControlBuilder = new DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                            StreamDeliveryPolicy.MIN_BUFFER_MS,
                            StreamDeliveryPolicy.MAX_BUFFER_MS,
                            StreamDeliveryPolicy.BUFFER_FOR_PLAYBACK_MS,
                            StreamDeliveryPolicy.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS);
            if (rewindEnabled) {
                // Ask ExoPlayer to retain already-played audio so backward seeks are accepted,
                // retained from the last keyframe so they land on a decodable position. The
                // RingBufferDataSource holds the corresponding raw bytes for the actual rewind.
                loadControlBuilder.setBackBuffer(REWIND_BACK_BUFFER_MS, /* retainBackBufferFromKeyframe= */ true);
            }
            playerBuilder.setLoadControl(loadControlBuilder.build());
            player = playerBuilder.build();

            player.addListener(this);
            player.addAnalyticsListener(new AnalyticEventListener());
            newPlayer = true;
        }

        // The usage of the audio belongs to every start and not only to the
        // start of a new player. An alarm that was played before must not
        // leave the alarm usage on the player for the next station.
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(isAlarm ? C.USAGE_ALARM : C.USAGE_MEDIA).build(), false);

        if (playerThreadHandler == null) {
            playerThreadHandler = new Handler(Looper.getMainLooper());
        }

        isHls = Utils.urlIndicatesHlsStream(streamUrl);

        SharedPreferences prefs = AppPreferences.of(context.getApplicationContext());
        final int retryTimeout = prefs.getInt("settings_retry_timeout", 10);
        final int retryDelay = prefs.getInt("settings_retry_delay", 1000);

        // The backoff of the automatic recovery follows the settings of the
        // user. The first attempt waits for the base delay, every following
        // attempt waits twice as long, and no attempt waits longer than the
        // maximum delay. The base delay has a lower bound, so that a station
        // which is down is not hammered with requests.
        long baseDelayMillis = Math.max(retryDelay, 1_000L);
        long maxDelayMillis = Math.max(baseDelayMillis,
                prefs.getInt("settings_retry_max_delay", (int) RetryPolicy.DEFAULT_MAX_DELAY_MILLIS));
        reconnectController.setPolicy(new RetryPolicy(RetryPolicy.DEFAULT_MAX_ATTEMPTS,
                baseDelayMillis, maxDelayMillis));

        // Enable the time-shift ring buffer only when rewind is enabled and for progressive
        // (ICY) streams; HLS has its own live window and a different seek path.
        final int rewindBufferBytes = (rewindEnabled && !isHls) ? REWIND_RING_BUFFER_BYTES : 0;

        // The ring buffer of the stream that plays now is closed before the
        // new one is built. Without that, the reader thread of the old stream
        // and its connection to the server stay alive, because the factory
        // of the new stream does not know the old ring buffer any more.
        releaseRingBuffer();

        radioDataSourceFactory = new RadioDataSourceFactory(streamHttpClient(httpClient), new DefaultBandwidthMeter.Builder(context).build(), this, retryTimeout, retryDelay, rewindBufferBytes);
        DataSource.Factory dataSourceFactory = radioDataSourceFactory;

        audioSource = createAudioSource(dataSourceFactory, streamUrl, isHls);
        player.setMediaSource(audioSource);
        player.prepare();

        player.setPlayWhenReady(true);

        // The log says what the playback costs, so a slow start can be told
        // apart from a slow network.
        AppLog.i(TAG, "The stream is opened. url=" + streamUrl
                + " hls=" + isHls
                + " newPlayer=" + newPlayer
                + " rewindBuffer=" + (rewindBufferBytes > 0)
                + " retryTimeout=" + retryTimeout + "s"
                + " retryDelay=" + retryDelay + "ms");

        networkMonitor.register(context, networkCallback);

        startStallWatchdog();

        // State changed will be called when audio session id is available.
    }

    /**
     * Builds the media source for the stream.
     *
     * <p>The source is built again for every reconnect, so a broken stream is
     * opened with a fresh extractor and a fresh loader instead of reusing the
     * exhausted one.</p>
     */
    private MediaSource createAudioSource(DataSource.Factory dataSourceFactory, String url, boolean hls) {
        MediaItem mediaItem = MediaItem.fromUri(Uri.parse(url));
        if (!hls) {
            return new ProgressiveMediaSource.Factory(dataSourceFactory, createProgressiveExtractorsFactory())
                    .setLoadErrorHandlingPolicy(new CustomLoadErrorHandlingPolicy())
                    .createMediaSource(mediaItem);
        }
        return new HlsMediaSource.Factory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(new CustomLoadErrorHandlingPolicy())
                .createMediaSource(mediaItem);
    }

    /**
     * The extractor for the streams that are not HLS.
     *
     * <p>The extractor is told to use a single program map table, because a
     * live stream has no end and therefore no place where the table could
     * be looked up again. Without it the extractor keeps looking for a new
     * table and the playback never starts.</p>
     *
     * <p>The two flags make the extractor leave the streams alone that a
     * radio stream carries but that are not played: the splice information,
     * which is only used for the markers of the advertisements, and the
     * video track, which some channels send along with the audio.</p>
     */
    private static DefaultExtractorsFactory createProgressiveExtractorsFactory() {
        return new DefaultExtractorsFactory()
                .setTsExtractorMode(TsExtractor.MODE_SINGLE_PMT)
                .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
                        | DefaultTsPayloadReaderFactory.FLAG_IGNORE_H264_STREAM);
    }

    /**
     * The client that reads the stream.
     *
     * <p>The shared client of the app has a short read timeout, because it
     * is used for the requests of the lists. A stream is read for hours, and
     * a server that stops sending data without closing the connection has to
     * be noticed. So the stream gets its own client with a longer read
     * timeout: after it passed, the read fails and the stream is opened
     * again.</p>
     */
    private static OkHttpClient streamHttpClient(OkHttpClient httpClient) {
        return httpClient.newBuilder()
                .readTimeout(STREAM_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build();
    }

    /**
     * Opens the stream again with the current settings.
     *
     * <p>Used by the automatic recovery, by the network monitor and by the
     * manual reconnect.</p>
     */
    private void reopenStream() {
        if (player == null || radioDataSourceFactory == null) {
            return;
        }

        AppLog.i(TAG, "The stream is opened again. url=" + streamUrl);

        // The new stream needs a new silence clock. Otherwise a stream that
        // was silent before the reconnect would be reported as stalled right
        // away.
        stallDetector.onStreamStarted(System.currentTimeMillis());
        loopDetector.onStreamStarted(System.currentTimeMillis());
        metrics.onReconnectAttempt(System.currentTimeMillis());

        // The factory builds a fresh data source for every stream, so the
        // broken connection is not used again. The ring buffer of the broken
        // stream is closed first, so that its reader thread and its
        // connection to the server do not stay alive.
        releaseRingBuffer();

        DataSource.Factory dataSourceFactory = radioDataSourceFactory;

        audioSource = createAudioSource(dataSourceFactory, streamUrl, isHls);

        player.setMediaSource(audioSource);
        player.prepare();
        player.setPlayWhenReady(true);
    }

    // Rewind feature: how many ms of audio are currently retained and rewindable, or 0 if
    // there is no ring buffer (HLS / disabled) or not enough buffered yet.
    public long getRewindableMs() {
        RingBufferDataSource ringBuffer =
                (radioDataSourceFactory != null) ? radioDataSourceFactory.getRingBuffer() : null;
        if (ringBuffer == null) {
            return 0;
        }
        return ringBuffer.getRewindableMs();
    }

    // Rewind feature: whether rewind is possible for the current stream (enabled, non-HLS,
    // ring buffer present). True from the moment playback starts, before any audio is
    // buffered, so the UI can show the rewind button immediately (a rewind simply no-ops
    // until a little audio has accumulated).
    public boolean isRewindPossible() {
        return radioDataSourceFactory != null && radioDataSourceFactory.getRingBuffer() != null;
    }

    // Rewind feature: fully tear down the time-shift ring buffer (background reader +
    // live connection). close() is reused by media3 for seeks, so teardown is explicit.
    private void releaseRingBuffer() {
        if (radioDataSourceFactory != null) {
            radioDataSourceFactory.releaseRingBuffer();
        }
    }

    /**
     * Retires the source of the stream that plays now.
     *
     * <p>A retired source gives no bytes any more. The player retires the
     * source of the stream of the old station before the buffer of the time
     * shift is emptied, so that the last bytes of the old stream cannot land
     * in the buffer of the station that plays now.</p>
     */
    private void retireDataSource() {
        if (radioDataSourceFactory != null) {
            radioDataSourceFactory.retire();
        }
    }

    /**
     * Writes the state of the player into the log.
     *
     * <p>The changes of the state are the interesting part when the playback
     * does not behave. They tell whether the stream is buffering and how
     * long it was buffering.</p>
     *
     * @param playWhenReady whether the player should play when it can
     * @param playbackState the state of the player
     */
    private void logPlaybackState(boolean playWhenReady, int playbackState) {
        long now = System.currentTimeMillis();
        boolean changed = lastPlaybackState != playbackState || lastPlayWhenReady != playWhenReady;
        lastPlaybackState = playbackState;
        lastPlayWhenReady = playWhenReady;
        if (!changed) {
            return;
        }

        switch (playbackState) {
            case Player.STATE_BUFFERING:
                bufferingStartedAt = now;
                loopDetector.onStateChanged(now, false);
                metrics.onBufferingStarted(now);
                AppLog.i(TAG, "Buffering started. playWhenReady=" + playWhenReady);
                break;
            case Player.STATE_READY:
                loopDetector.onStateChanged(now, true);
                if (bufferingStartedAt > 0) {
                    AppLog.i(TAG, "Buffering ended after " + (now - bufferingStartedAt)
                            + " ms. playWhenReady=" + playWhenReady);
                    bufferingStartedAt = 0;
                } else {
                    AppLog.i(TAG, "Player is ready. playWhenReady=" + playWhenReady);
                }
                metrics.onBufferingEnded(now);
                break;
            case Player.STATE_IDLE:
                bufferingStartedAt = 0;
                metrics.onBufferingEnded(now);
                AppLog.i(TAG, "Player is idle. playWhenReady=" + playWhenReady);
                break;
            case Player.STATE_ENDED:
                bufferingStartedAt = 0;
                metrics.onBufferingEnded(now);
                metrics.onUnexpectedStop(now);
                AppLog.i(TAG, "Playback ended. playWhenReady=" + playWhenReady);
                break;
            default:
                break;
        }
    }

    @Override
    public void pause() {
        AppLog.i(TAG, "Pause: the player is stopped and released. The stream has to be opened again when the playback continues.");

        cancelStopTask();
        cancelReconnect();
        stopStallWatchdog();
        networkMonitor.unregister(context);

        // The user paused on purpose, so a stream failure must not restart
        // the playback behind their back.
        reconnectController.onUserPaused();
        stallDetector.onPlaybackPaused();

        if (player != null) {
            player.stop();
            player.release();
            player = null;
            releaseRingBuffer();
        }
    }

    /**
     * Pauses the playback for a moment, because another app took the audio
     * focus.
     *
     * <p>Unlike the pause of the user, the player stays alive. The stream is
     * not closed, the buffer of the rewind is kept, and the playback
     * continues at the same place when the focus comes back. A stream that is
     * thrown away and opened again starts at the live edge of the station
     * again, and the place of the playback is lost.</p>
     */
    public void pauseForFocusLoss() {
        AppLog.i(TAG, "Pause for a moment: the player stays alive, so the playback continues at the same place.");

        cancelStopTask();
        cancelReconnect();
        stopStallWatchdog();

        // The pause is not of the user, so a stream failure must not restart
        // the playback behind their back.
        reconnectController.onUserPaused();
        stallDetector.onPlaybackPaused();

        if (player != null) {
            player.pause();
        }
    }

    /**
     * The playback continues after the audio focus came back.
     *
     * <p>The player was not closed during the pause, so the playback
     * continues at the same place and the buffer of the rewind is still
     * there.</p>
     */
    public void resumeAfterFocusLoss() {
        if (player == null) {
            return;
        }
        AppLog.i(TAG, "The audio focus is back, the playback continues at the same place.");
        startStallWatchdog();
        stallDetector.onPlaybackResumed(System.currentTimeMillis());
        player.play();
    }

    /**
     * Is the player still alive, so that the playback can continue where it
     * stopped?
     *
     * @return true when the player is alive.
     */
    public boolean isStreamAlive() {
        return player != null;
    }

    @Override
    public void stop() {
        AppLog.i(TAG, "Stop: the player is stopped and released.");

        cancelStopTask();
        cancelReconnect();
        stopStallWatchdog();
        networkMonitor.unregister(context);

        // The user stopped on purpose, so nothing may restart the stream.
        reconnectController.onUserStopped();
        stallDetector.reset();

        // The numbers of the stream that just ended are written into the log.
        writeMetrics("stopped");

        if (player != null) {
            player.stop();
            player.release();
            player = null;
            releaseRingBuffer();
        }

        stopRecording();
    }

    /**
     * Opens the stream again on the user's request.
     *
     * <p>A manual reconnect always gets a fresh attempt budget, even when the
     * automatic attempts were already used up.</p>
     */
    @Override
    public void reconnect() {
        if (playerThreadHandler == null) {
            return;
        }
        playerThreadHandler.post(() -> {
            if (player == null || streamUrl == null) {
                return;
            }

            AppLog.i(TAG, "Manual reconnect requested.");

            cancelStopTask();
            cancelReconnect();
            reconnectController.onManualReconnectRequested();
            stallDetector.onStreamStarted(System.currentTimeMillis());

            reopenStream();
        });
    }

    @Override
    public boolean isReconnectPossible() {
        return player != null && streamUrl != null;
    }

    @Override
    public boolean isPlaying() {
        return player != null && isPlayingFlag;
    }

    @Override
    public long getBufferedMs() {
        if (player != null) {
            return (int) (player.getBufferedPosition() - player.getCurrentPosition());
        }

        return 0;
    }

    // Rewind feature: jump back by the given amount within the retained time-shift buffer.
    // Returns how many ms we actually moved back (0 if nothing was available).
    @Override
    public long seekBackward(long ms) {
        if (player == null) {
            return 0;
        }
        RingBufferDataSource ringBuffer =
                (radioDataSourceFactory != null) ? radioDataSourceFactory.getRingBuffer() : null;
        if (ringBuffer == null) {
            AppLog.w(TAG, "seekBackward: no ring buffer (HLS or disabled), cannot rewind");
            return 0;
        }

        // The live stream is unseekable (SeekMap), so we cannot use a positioned seekTo.
        // Instead: tell the ring buffer to move its read cursor back, then force ExoPlayer
        // to restart reading (seekTo(0) triggers a re-open, which our open() honours via the
        // pending rewind position).
        long movedMs = ringBuffer.rewindBy(ms);
        if (movedMs > 0) {
            player.seekTo(0);
            player.setPlayWhenReady(true);
        }
        AppLog.d(TAG, "seekBackward: requested=" + ms + " movedMs=" + movedMs);
        return movedMs;
    }

    // Rewind feature: jump forward to the live edge, undoing a rewind.
    public long seekToLive() {
        if (player == null) {
            return 0;
        }
        RingBufferDataSource ringBuffer =
                (radioDataSourceFactory != null) ? radioDataSourceFactory.getRingBuffer() : null;
        if (ringBuffer == null) {
            return 0;
        }
        long movedMs = ringBuffer.seekToLive();
        if (movedMs > 0) {
            player.seekTo(0);
            player.setPlayWhenReady(true);
        }
        AppLog.d(TAG, "seekToLive: movedMs=" + movedMs);
        return movedMs;
    }

    // Rewind feature: whether playback is currently behind the live edge (rewound).
    public boolean isBehindLive() {
        RingBufferDataSource ringBuffer =
                (radioDataSourceFactory != null) ? radioDataSourceFactory.getRingBuffer() : null;
        return ringBuffer != null && ringBuffer.isBehindLive();
    }

    @Override
    public int getAudioSessionId() {
        if (player != null) {
            return player.getAudioSessionId();
        }
        return 0;
    }

    @Override
    public long getTotalTransferredBytes() {
        return totalTransferredBytes;
    }

    @Override
    public long getCurrentPlaybackTransferredBytes() {
        return currentPlaybackTransferredBytes;
    }

    @Override
    public boolean isLocal() {
        return true;
    }

    public final net.programmierecke.radiodroid2.station.live.metadata.srm.SrmAudioTap srmTap =
            new net.programmierecke.radiodroid2.station.live.metadata.srm.SrmAudioTap();

    public boolean srmAudible() {
        return player != null && player.isPlaying() && player.getVolume() > 0f;
    }

    @Override
    public void setVolume(float newVolume) {
        if (player != null) {
            player.setVolume(newVolume);
        }
    }

    @Override
    public void setStateListener(PlayListener listener) {
        stateListener = listener;
    }

    @Override
    public void onDataSourceConnected() {

    }

    @Override
    public void onDataSourceConnectionLost() {

    }

    @Override
    public void onMetadata(@NonNull Metadata metadata) {
        final int length = metadata.length();
        if (length > 0) {
            for (int i = 0; i < length; i++) {
                final Metadata.Entry entry = metadata.get(i);
                if (entry == null) {
                    continue;
                }
                if (entry instanceof IcyInfo icyInfo) {
                    Map<String, String> rawMetadata = IcyMetadataParser.parse(
                            icyInfo.rawMetadata, icyInfo.title);
                    if (rawMetadata.containsKey(StreamLiveInfo.KEY_STREAM_TITLE)) {
                        StreamLiveInfo streamLiveInfo = new StreamLiveInfo(rawMetadata,
                                Utils.getMetadataSeparators(context));
                        onDataSourceStreamLiveInfo(streamLiveInfo);
                        announceStreamSong(rawMetadata.get(StreamLiveInfo.KEY_STREAM_TITLE));
                    }
                } else if (entry instanceof IcyHeaders icyHeaders) {
                    AppLog.d(TAG, "IcyHeaders: " + icyHeaders);
                    onDataSourceShoutcastInfo(new ShoutcastInfo(icyHeaders));
                } else if (entry instanceof androidx.media3.extractor.metadata.vorbis.VorbisComment) {
                    Map<String, String> tags = net.programmierecke.radiodroid2.station.live.metadata
                            .VorbisMetadataParser.parse(metadata);
                    publishStructuredTags(tags);
                    break;
                } else if (entry instanceof Id3Frame) {
                    onId3Metadata(metadata);
                    break; // The parser reads all ID3 frames in this metadata batch.
                }
            }
        }
    }

    /**
     * Reports the song that the stream itself named.
     *
     * <p>A station that names its songs in the stream does it for a moment
     * and then is quiet again. The name and the place of the name in the
     * audio are what show that an outside service is in step with this
     * station, so both are reported. A name that did not change is not
     * reported again.</p>
     */
    private void announceStreamSong(String rawTitle) {
        if (rawTitle == null) {
            return;
        }
        String title = rawTitle.trim();
        if (title.isEmpty()) {
            // The stream went quiet again. The song it named last is still
            // the song that plays, so the name is remembered.
            return;
        }
        if (title.equals(lastAnnouncedTitle)) {
            return;
        }
        lastAnnouncedTitle = title;
        long position = player == null ? 0 : player.getCurrentPosition();
        stateListener.onStreamSongAnnounced(title, position);
    }

    /**
     * Reads the artist and the title from the ID3 tags of the stream.
     *
     * <p>Stations that send ID3 tags instead of the ICY metadata are the only
     * source of metadata for a HLS stream, so the tags are used when they
     * carry a title.
     */
    private void onId3Metadata(Metadata metadata) {
        publishStructuredTags(Id3MetadataParser.parse(metadata));
    }

    private void publishStructuredTags(Map<String, String> tags) {
        String title = tags.get(Id3MetadataParser.KEY_TITLE);
        if (title == null || title.isEmpty()) {
            return;
        }

        String artist = tags.get(Id3MetadataParser.KEY_ARTIST);
        if (artist == null) {
            artist = "";
        }

        Map<String, String> rawMetadata = new HashMap<>();
        rawMetadata.put(StreamLiveInfo.KEY_STREAM_TITLE, title);
        if (!artist.isEmpty()) {
            rawMetadata.put(Id3MetadataParser.KEY_ARTIST, artist);
        }

        String album = tags.get(Id3MetadataParser.KEY_ALBUM);
        if (album != null && !album.isEmpty()) rawMetadata.put(Id3MetadataParser.KEY_ALBUM, album);
        StreamLiveInfo streamLiveInfo = StreamLiveInfo.fromArtistAndTitle(rawMetadata, artist, title);
        onDataSourceStreamLiveInfo(streamLiveInfo);
    }

    @Override
    public void onDataSourceConnectionLostIrrecoverably() {
        AppLog.i(TAG, "Connection lost irrecoverably.");

        // The data source gave up on the connection, so the stream is opened
        // again by the recovery.
        recoverFromFailure();
    }

    void resumeWhenNetworkConnected() {
        playerThreadHandler.post(() -> {
            SharedPreferences sharedPref = AppPreferences.of(context);
            int resumeWithin = sharedPref.getInt("settings_resume_within", 60);
            if (resumeWithin > 0) {
                AppLog.d(TAG, "Trying to resume playback within " + resumeWithin + "s.");

                // The deadline is armed only once. Otherwise every retry
                // while the network is down would postpone the moment when
                // the playback gives up, and the stream would be retried for
                // ever.
                if (fullStopTask == null) {
                    fullStopTask = () -> {
                        stop();
                        stateListener.onPlayerError(R.string.giving_up_resume);

                        ExoPlayerWrapper.this.fullStopTask = null;
                    };
                    playerThreadHandler.postDelayed(fullStopTask, resumeWithin * 1000L);
                }

                stateListener.onPlayerWarning(R.string.warning_no_network_trying_resume);
            } else {
                stop();

                stateListener.onPlayerError(R.string.error_stream_reconnect_timeout);
            }
        });
    }

    @Override
    public void onDataSourceShoutcastInfo(@Nullable ShoutcastInfo shoutcastInfo) {
        stateListener.onDataSourceShoutcastInfo(shoutcastInfo, false);

        // Rewind feature: give the ring buffer the ICY metadata interval so it can align
        // rewind targets to audio-segment boundaries (avoids clicks/garbage after rewind).
        if (radioDataSourceFactory != null) {
            RingBufferDataSource ringBuffer = radioDataSourceFactory.getRingBuffer();
            if (ringBuffer != null && shoutcastInfo != null) {
                ringBuffer.setMetaint(shoutcastInfo.metadataOffset);
            }
        }
    }

    @Override
    public void onDataSourceStreamLiveInfo(StreamLiveInfo streamLiveInfo) {
        lastLiveInfo = streamLiveInfo;
        stateListener.onDataSourceStreamLiveInfo(streamLiveInfo);
    }

    @Override
    public void onDataSourceBytesRead(byte[] buffer, int offset, int length) {
        totalTransferredBytes += length;
        currentPlaybackTransferredBytes += length;

        // Data is arriving, so the stream is not stalled.
        stallDetector.onBytesRead(System.currentTimeMillis());
        metrics.onBytesRead(length);

        // The buffer of the time shift holds the bytes of the stream, so
        // that a part of the stream can be saved later. It is fed on every
        // byte of the stream, also when nothing is being recorded.
        feedTimeshift(buffer, offset, length);

        // The lock keeps the bytes of the pre recording and the bytes of the
        // live stream in the right order in the file.
        synchronized (recordingLock) {
            if (recordableListener != null) {
                // Create a copy of the buffer to avoid race conditions with buffer reuse
                final byte[] recordingBuffer = new byte[length];
                System.arraycopy(buffer, offset, recordingBuffer, 0, length);

                recordableListener.onBytesAvailable(recordingBuffer, 0, length);
            }
        }
    }

    /**
     * Puts the bytes of the stream into the buffer of the time shift.
     *
     * <p>The bytes that go in are the bytes of the audio, without the
     * metadata of the stream. They are therefore the same bytes that a
     * recording writes into its file, and a part of the buffer can be saved
     * as a file without being changed.</p>
     */
    private void feedTimeshift(byte[] buffer, int offset, int length) {
        final TimeshiftManager timeshift = TimeshiftManager.get(context);
        if (timeshift == null) {
            return;
        }

        try {
            timeshift.append(buffer, offset, length);
        } catch (IOException e) {
            // The buffer of the time shift is a comfort of the user, not the
            // playback itself. When the disk says no, the playback goes on.
            AppLog.w(TAG, "The bytes of the stream could not be put into the time shift buffer: "
                    + e.getMessage());
        }
    }

    @Override
    public boolean canRecord() {
        return player != null;
    }

    @Override
    public void startRecording(@NonNull RecordableListener recordableListener) {
        // How many seconds before the start of the recording are written into
        // the file. Zero means that the recording starts with the stream.
        int preRecordSeconds = 0;
        if (context != null) {
            SharedPreferences prefs = AppPreferences.of(context.getApplicationContext());
            // The setting is written by a preference that writes a text, so
            // the number can be a text as well.
            preRecordSeconds = PreferenceValues.getInt(prefs, "settings_prerecord_seconds", 0);
        }

        synchronized (recordingLock) {
            this.recordableListener = recordableListener;

            if (preRecordSeconds <= 0 || radioDataSourceFactory == null) {
                return;
            }

            // The ring buffer keeps the bytes that came in before the
            // recording was started, so the song does not miss its beginning.
            RingBufferDataSource ringBuffer = radioDataSourceFactory.getRingBuffer();
            if (ringBuffer == null) {
                // The ring buffer is only there when the rewind is switched
                // on, so there is nothing to write before the recording.
                return;
            }

            try {
                // The ring buffer holds the raw bytes of the stream, and the
                // raw bytes carry the metadata of the stream between the
                // audio. The metadata is not audio, so it has to be taken out
                // before the bytes go into the file. A file with the
                // metadata in it is a file that no player reads.
                ringBuffer.copyRecentAudioBytes(preRecordSeconds * 1000L,
                        (data, dataLength) -> recordableListener.onBytesAvailable(data, 0, dataLength));
            } catch (Exception e) {
                AppLog.w(TAG, "The bytes before the recording could not be written: " + e.getMessage());
            }
        }
    }

    @Override
    public void stopRecording() {
        if (recordableListener != null) {
            recordableListener.onRecordingEnded();
            recordableListener = null;
        }
    }

    @Override
    public boolean isRecording() {
        return recordableListener != null;
    }

    @Override
    public Map<String, String> getRecordNameFormattingArgs() {
        return null;
    }

    @Override
    public String getExtension() {
        return isHls ? "ts" : "mp3";
    }

    /**
     * The live information of the stream, so that the name of a recording file
     * can carry the artist and the title of the track.
     */
    @Override
    @Nullable
    public StreamLiveInfo getRecordLiveInfo() {
        return lastLiveInfo;
    }

    private void cancelStopTask() {
        if (fullStopTask != null) {
            playerThreadHandler.removeCallbacks(fullStopTask);
            fullStopTask = null;
        }
    }

    /**
     * Starts the periodic check for a stream that stopped delivering audio.
     *
     * <p>The check runs on the player thread. It looks at a player that
     * believes it is playing, and at a player that waits for data for so
     * long that it will never get any. A player that the user paused is
     * never reported.</p>
     */
    private void startStallWatchdog() {
        stopStallWatchdog();

        if (playerThreadHandler == null) {
            return;
        }

        stallWatchdogTask = new Runnable() {
            @Override
            public void run() {
                checkForStall();

                if (stallWatchdogTask != null) {
                    playerThreadHandler.postDelayed(this, STALL_CHECK_INTERVAL_MS);
                }
            }
        };
        playerThreadHandler.postDelayed(stallWatchdogTask, STALL_CHECK_INTERVAL_MS);
    }

    private void stopStallWatchdog() {
        if (stallWatchdogTask != null && playerThreadHandler != null) {
            playerThreadHandler.removeCallbacks(stallWatchdogTask);
        }
        stallWatchdogTask = null;
    }

    /**
     * Checks whether the stream is silent and recovers it when it is.
     */
    private void checkForStall() {
        if (player == null) {
            return;
        }

        long position = player.getCurrentPosition();
        if (player.isPlaying() && lastObservedAudioPosition >= 0 && position > lastObservedAudioPosition) {
            reconnectController.onAudioProgress(android.os.SystemClock.elapsedRealtime());
            stateListener.onAudioPositionAdvancing(System.currentTimeMillis());
        } else {
            reconnectController.onAudioInterrupted();
        }
        lastObservedAudioPosition = position;
        metrics.onPositionSample(System.currentTimeMillis(), position, player.isPlaying());

        // A stream that the player cannot play is noticed before the other
        // checks, because the player keeps being ready in that case and none
        // of them fires.
        if (checkForPlaybackLoop()) {
            return;
        }

        // Only a player that believes it is playing can stall. A buffering
        // player is waiting for data, which is not a stall - unless it waits
        // for ever, which is handled by the check below.
        if (player.getPlaybackState() != Player.STATE_READY || !player.getPlayWhenReady()) {
            if (checkForStuckBuffering()) {
                return;
            }
            stallDetector.onPlaybackResumed(System.currentTimeMillis());
            return;
        }

        long now = System.currentTimeMillis();
        stallDetector.onPositionChanged(now, player.getCurrentPosition());

        // The numbers of a running playback are written into the log from
        // time to time, so that a stream that misbehaves later on still has
        // the numbers of the time before.
        if (metricsWrittenAtMillis == 0) {
            metricsWrittenAtMillis = now;
        } else if (now - metricsWrittenAtMillis >= METRICS_INTERVAL_MILLIS) {
            metricsWrittenAtMillis = now;
            writeMetrics("running");
        }

        if (!stallDetector.isStalled(now)) {
            return;
        }

        long stalledFor = stallDetector.getStalledForMillis(now);
        AppLog.w(TAG, "The stream is silent for " + stalledFor + " ms, recovering.");
        metrics.onStall(now, stalledFor);

        // The detector forgets the silence, so the recovery is not reported
        // again and again while the recovery itself is running.
        stallDetector.onStreamStarted(now);

        recoverFromFailure();
    }

    /**
     * Whether the player goes back to buffering again and again without ever
     * playing the stream.
     *
     * <p>A stream can deliver bytes that the decoder cannot use. The player
     * becomes ready again every hundred milliseconds and goes back to
     * buffering every time, and the user hears gaps instead of the station.
     * None of the other checks notices it: there is no error, the bytes do
     * arrive, and the player is ready now and then, so it never waits long
     * enough for the check of a stuck buffer to fire. The playback would stay
     * in that loop for ever.</p>
     *
     * <p>The stream is opened again here. How often that happens is decided
     * by the reconnect controller, which owns the attempt budget and the
     * backoff, so the loop cannot run for ever.</p>
     *
     * @return true when the recovery was started.
     */
    private boolean checkForPlaybackLoop() {
        long now = System.currentTimeMillis();
        if (!loopDetector.isLooping(now)) {
            return false;
        }

        if (loopDetector.isBufferingLoop(now)) {
            AppLog.w(TAG, "The player goes back to buffering again and again. The stream cannot be played.");
        }
        if (loopDetector.isUnderrunLoop(now)) {
            AppLog.w(TAG, "The audio output runs dry again and again. The stream cannot be played.");
        }
        metrics.onPlaybackLoop(now);

        // The loop is forgotten, so that the recovery is not reported over
        // and over while the recovery itself is running. The new stream gets
        // a fresh slate when it is opened.
        loopDetector.onStreamStarted(now);
        recoverFromFailure();
        return true;
    }

    /**
     * Whether the player waits for data for so long that the stream has to
     * be opened again.
     *
     * <p>A player that buffers is waiting for data, and that is not a stall.
     * But a player that waits for data for ever gets no data, because the
     * connection to the station is gone. Such a player has to be rescued,
     * otherwise the radio stays silent and the user does not learn why.</p>
     *
     * @return true when the recovery was started.
     */
    private boolean checkForStuckBuffering() {
        if (player.getPlaybackState() != Player.STATE_BUFFERING || !player.getPlayWhenReady()) {
            return false;
        }

        long now = System.currentTimeMillis();
        if (bufferingStartedAt <= 0) {
            bufferingStartedAt = now;
            return false;
        }

        long waiting = now - bufferingStartedAt;
        if (waiting < STUCK_BUFFERING_TIMEOUT_MS) {
            return false;
        }

        AppLog.w(TAG, "The player waits " + waiting + " ms for data of the stream. Opening it again.");

        // The clock starts again, so that the recovery is not reported over
        // and over while it is running. The recovery itself is protected by
        // the reconnect controller, which ignores a failure while another
        // recovery is already running.
        bufferingStartedAt = 0;

        // The detector forgets the silence, so the recovery is not reported
        // again and again while the recovery itself is running.
        stallDetector.onStreamStarted(now);

        recoverFromFailure();
        return true;
    }

    /**
     * Handles a stream failure: either the stream is opened again, or the
     * playback waits for the network, or the playback gives up.
     *
     * <p>Every path goes through the reconnect controller, so there is only
     * one attempt budget for all of them.</p>
     */
    private void recoverFromFailure() {
        Handler handler = playerThreadHandler;
        if (handler == null) {
            return;
        }

        // A failure is reported by the player and by the loader, so the
        // decision is made on the player thread. This also makes sure that a
        // failure which arrives while the user stops the playback is ignored.
        handler.post(this::recoverFromFailureOnPlayerThread);
    }

    /**
     * The part of the recovery that runs on the player thread.
     */
    private void recoverFromFailureOnPlayerThread() {
        if (player == null) {
            // The playback was stopped while the failure was on its way.
            AppLog.i(TAG, "The stream failed, but the playback is already stopped. Not recovering.");
            return;
        }

        if (pendingReconnect != null) {
            // A recovery is already running. The same failure is usually
            // reported more than once - the data source gives up and the
            // player reports the error - and such a second report must not
            // use up another attempt.
            AppLog.d(TAG, "A recovery is already running. The failure is ignored.");
            return;
        }

        boolean networkAvailable = (context != null) && Utils.hasAnyConnection(context);

        ReconnectController.Decision decision = reconnectController.onStreamFailure(networkAvailable);

        switch (decision) {
            case IGNORE:
                // The user paused or stopped, so the failure is expected.
                AppLog.i(TAG, "The stream failed, but the user stopped the playback. Not recovering.");
                break;
            case RETRY_PERIODIC:
                // The normal attempts are used up. The stream is not
                // abandoned: it is tried again later, so that a station that
                // comes back is picked up again. The user is told about it
                // once, so that a station that stays down does not fill the
                // screen with messages.
                AppLog.w(TAG, "The stream failed and the attempts are used up. Trying again later.");
                reportPeriodicRecovery();
                scheduleReconnect(reconnectController.getDelayMillis());
                break;
            case WAIT_FOR_NETWORK:
                AppLog.i(TAG, "The stream failed and there is no network. Waiting for the network.");
                // The method warns the user itself.
                resumeWhenNetworkConnected();
                break;
            case RECONNECT:
            default:
                reportReconnecting();
                scheduleReconnect(reconnectController.getDelayMillis());
                break;
        }
    }

    /**
     * Tells the user that the stream is broken and that the app keeps
     * trying.
     *
     * <p>The message is shown once per stream, so that a station that stays
     * down does not fill the screen with messages.</p>
     */
    private void reportPeriodicRecovery() {
        if (periodicRecoveryReported) {
            return;
        }
        periodicRecoveryReported = true;
        stateListener.onPlayerWarning(R.string.warning_reconnecting_later);
    }

    /**
     * Tells the user that the stream is opened again.
     *
     * <p>The message is shown once per recovery, so a stream that stays
     * broken does not fill the screen with toasts.</p>
     */
    private void reportReconnecting() {
        if (reconnectController.getAttempt() != 1) {
            return;
        }
        stateListener.onPlayerWarning(R.string.warning_reconnecting);
    }

    /**
     * Schedules the next attempt to open the stream.
     */
    private void scheduleReconnect(long delayMillis) {
        if (playerThreadHandler == null || player == null) {
            return;
        }

        cancelReconnect();

        final long delay = Math.max(0, delayMillis);
        if (reconnectController.isInPeriodicPhase()) {
            AppLog.i(TAG, "Trying again in " + delay + " ms (attempt "
                    + reconnectController.getAttempt() + ").");
        } else {
            AppLog.i(TAG, "Reconnecting in " + delay + " ms (attempt "
                    + reconnectController.getAttempt() + " of " + reconnectController.getMaxAttempts() + ").");
        }

        pendingReconnect = new Runnable() {
            @Override
            public void run() {
                pendingReconnect = null;

                if (player == null) {
                    return;
                }

                reopenStream();
            }
        };
        playerThreadHandler.postDelayed(pendingReconnect, delay);
    }

    private void cancelReconnect() {
        if (pendingReconnect != null && playerThreadHandler != null) {
            playerThreadHandler.removeCallbacks(pendingReconnect);
        }
        pendingReconnect = null;
    }

    @Override
    public void onRepeatModeChanged(int repeatMode) {
        // Do nothing
    }

    @Override
    public void onPlayerErrorChanged(PlaybackException error) {
        // Media3 also calls this when an error is cleared. That is not a new failure.
        if (error == null) return;
        AppLog.d(TAG, "Player error: ", error);

        long now = System.currentTimeMillis();
        metrics.onError(now, kindOf(error));

        // The error is not reported to the user right away. The reconnect
        // controller decides whether the stream is opened again, whether the
        // playback waits for the network, or whether the playback gives up.
        // Only the last case reports the error, so the user gets exactly one
        // message per failed stream.
        recoverFromFailure();

        // The numbers of the failed stream are written into the log, so that
        // the failure can be looked at afterwards.
        writeMetrics("error");
    }

    /**
     * The kind of a failure, so that the numbers say whether the connection,
     * the extractor or the decoder was the problem.
     *
     * @param error the failure of the player.
     * @return the kind of the failure.
     */
    private static PlaybackMetrics.ErrorKind kindOf(PlaybackException error) {
        if (error == null) {
            return PlaybackMetrics.ErrorKind.OTHER;
        }
        switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
            case PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE:
            case PlaybackException.ERROR_CODE_IO_NO_PERMISSION:
            case PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED:
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
            case PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND:
                return PlaybackMetrics.ErrorKind.TRANSPORT;
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED:
                return PlaybackMetrics.ErrorKind.EXTRACTOR;
            case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
            case PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES:
            case PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED:
            case PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED:
                return PlaybackMetrics.ErrorKind.DECODER;
            default:
                return PlaybackMetrics.ErrorKind.OTHER;
        }
    }

    /**
     * Writes the numbers of the playback into the log.
     *
     * @param reason what happened, so that the line can be found again.
     */
    private void writeMetrics(String reason) {
        Diagnostics.summary(TAG, "playback_metrics", metrics.asMap(System.currentTimeMillis()));
        AppLog.i(TAG, "The playback numbers (" + reason + ") are in the log.");
    }

    @Override
    public void onPlaybackParametersChanged(@NonNull PlaybackParameters playbackParameters) {
        // Do nothing
    }

    final class CustomLoadErrorHandlingPolicy extends DefaultLoadErrorHandlingPolicy {
        // A retry must not hammer the server of the station, so the delay has
        // a sensible minimum even when the user sets a very small value.
        final int MIN_RETRY_DELAY_MS = 500;
        final SharedPreferences sharedPrefs = AppPreferences.of(context);

        // We need to read the retry delay here on each error again because the user might change
        // this value between retries and experiment with different vales to get the best result for
        // the specific situation. We also need to make sure that a sensible minimum value is chosen.
        int getSanitizedRetryDelaySettingsMs() {
            return Math.max(sharedPrefs.getInt("settings_retry_delay", 1000), MIN_RETRY_DELAY_MS);
        }

        @Override
        public long getRetryDelayMsFor(LoadErrorInfo loadErrorInfo) {
            IOException exception = loadErrorInfo.exception;

            if (exception instanceof HttpDataSource.InvalidContentTypeException) {
                // The content type is wrong, so the stream cannot play at all.
                // The error is reported by the recovery.
                return C.TIME_UNSET; // Immediately surface error if we cannot play content type
            }

            if (!InPlaceRetryPolicy.allowsInPlaceRetry(isHls, loadErrorInfo.errorCount)) {
                // A live stream must not be retried in place. Media3 restarts
                // the extractor of a progressive stream when it retries, which
                // throws the buffered audio away and leaves the playback
                // silent. The reconnect controller opens the stream again
                // instead, and it waits between the attempts.
                //
                // The attempt budget belongs to the reconnect controller, so
                // this policy must not spend any of it.
                return C.TIME_UNSET;
            }

            // An HLS stream is a list of segments, so the player can ask for
            // the next segment again without throwing the decoder away.
            int retryDelay = getSanitizedRetryDelaySettingsMs();

            if (BuildConfig.DEBUG) {
                AppLog.d(TAG, "Providing retry delay of " + retryDelay + "ms " +
                        "error count: " + loadErrorInfo.errorCount + ", " +
                        "exception " + exception.getClass() + ", " +
                        "message: " + exception.getMessage());
            }
            return retryDelay;
        }

        @Override
        public int getMinimumLoadableRetryCount(int dataType) {
            // The in place retries of an HLS stream are few, and they do not
            // use the budget of the reconnect controller. Every other stream
            // is opened again by the controller.
            return InPlaceRetryPolicy.minimumLoadableRetryCount(isHls);
        }
    }

    private class AnalyticEventListener implements AnalyticsListener {
        @Override
        public void onPlayerStateChanged(EventTime eventTime, boolean playWhenReady, int playbackState) {
            isPlayingFlag = playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING;

            logPlaybackState(playWhenReady, playbackState);

            // READY plus play intent measures state time, not audible output.
            // Renderer advancement is recorded separately below.
            metrics.onPlayingStateChanged(System.currentTimeMillis(),
                    playbackState == Player.STATE_READY && playWhenReady);

            switch (playbackState) {
                case Player.STATE_READY:
                    cancelStopTask();
                    // The player is playing again, so the silence clock starts
                    // over. Otherwise a stream that was buffering for a while
                    // would be reported as stalled right away.
                    stallDetector.onPlaybackResumed(System.currentTimeMillis());
                    stateListener.onStateChanged(PlayState.Playing);
                    break;
                case Player.STATE_BUFFERING:
                    stateListener.onStateChanged(PlayState.PrePlaying);
                    break;
            }

            if (LiveStreamState.isDead(playbackState)) {
                // A live stream has no end. When the player reports that the
                // stream ended, the connection was closed by the server, a
                // proxy or the network, and the stream has to be opened again.
                // Nothing else reports the end of a live stream, so without
                // this rule the radio would stay silent while the player
                // still believes that it is playing.
                AppLog.w(TAG, "The stream ended. Recovering.");
                recoverFromFailure();
            }
        }

        @Override
        public void onAudioPositionAdvancing(@NonNull EventTime eventTime, long playoutStartSystemTimeMs) {
            // The position only moves when the player hands samples to the
            // audio output, so it is the honest signal for "the audio is
            // playing".
            // Media3's callback argument is a wall-clock timestamp, not media position.
            metrics.onAudioAdvancing(System.currentTimeMillis(), player == null ? 0 : player.getCurrentPosition());
            stateListener.onAudioPositionAdvancing(System.currentTimeMillis());
        }

        @Override
        public void onAudioUnderrun(@NonNull EventTime eventTime, int targetPlaybackTimeUs,
                                    long actualPlaybackTimeUs, long mediaTimeUs) {
            AppLog.w(TAG, "The audio output ran dry.");
            metrics.onAudioUnderrun();
            // The output running dry again and again is a sign that the
            // player cannot play the stream, even when it does not go back
            // to buffering often.
            loopDetector.onAudioUnderrun(System.currentTimeMillis());
        }

        @Override
        public void onAudioSinkError(@NonNull EventTime eventTime, @NonNull Exception error) {
            AppLog.w(TAG, "The audio output failed: " + error.getClass().getSimpleName());
            if (error instanceof androidx.media3.exoplayer.audio.AudioSink.UnexpectedDiscontinuityException) {
                androidx.media3.exoplayer.audio.AudioSink.UnexpectedDiscontinuityException jump =
                        (androidx.media3.exoplayer.audio.AudioSink.UnexpectedDiscontinuityException) error;
                Map<String, Object> values = new HashMap<>();
                values.put("actual_us", jump.actualPresentationTimeUs);
                values.put("expected_us", jump.expectedPresentationTimeUs);
                values.put("delta_ms", (jump.actualPresentationTimeUs - jump.expectedPresentationTimeUs) / 1000);
                Diagnostics.summary(TAG, "audio_timestamp_discontinuity", values);
                metrics.onError(System.currentTimeMillis(), PlaybackMetrics.ErrorKind.TIMESTAMP_DISCONTINUITY);
            } else {
                metrics.onError(System.currentTimeMillis(), PlaybackMetrics.ErrorKind.DECODER);
            }
        }

        @Override
        public void onAudioCodecError(@NonNull EventTime eventTime, @NonNull Exception error) {
            AppLog.w(TAG, "The audio decoder failed: " + error.getClass().getSimpleName());
            metrics.onError(System.currentTimeMillis(), PlaybackMetrics.ErrorKind.DECODER);
        }

        @Override
        public void onAudioInputFormatChanged(@NonNull EventTime eventTime, @NonNull androidx.media3.common.Format format,
                                              @Nullable androidx.media3.exoplayer.DecoderReuseEvaluation decoderReuseEvaluation) {
            reportVerifiedFormat(format);
        }

        @Override
        public void onTracksChanged(@NonNull EventTime eventTime, @NonNull androidx.media3.common.Tracks tracks) {
            for (androidx.media3.common.Tracks.Group group : tracks.getGroups()) {
                if (group.getType() == androidx.media3.common.C.TRACK_TYPE_AUDIO && group.isSelected()) {
                    for (int i = 0; i < group.length; i++) {
                        if (group.isTrackSelected(i)) {
                            reportVerifiedFormat(group.getTrackFormat(i));
                            return;
                        }
                    }
                }
            }
        }

        private void reportVerifiedFormat(@NonNull androidx.media3.common.Format format) {
            net.programmierecke.radiodroid2.station.StreamQuality prev = verifiedQuality;
            String codec = net.programmierecke.radiodroid2.station.StreamQuality.normalizeCodec(
                    format.sampleMimeType, format.codecs);
            if (codec.isEmpty() && prev != null) codec = prev.codec;
            int bitrateBps = format.bitrate > 0 ? format.bitrate
                    : (format.averageBitrate > 0 ? format.averageBitrate
                    : (format.peakBitrate > 0 ? format.peakBitrate : 0));
            int kbps = bitrateBps > 0 ? Math.round(bitrateBps / 1000f)
                    : (prev != null ? prev.bitrateKbps : 0);
            int sampleRate = format.sampleRate > 0 ? format.sampleRate
                    : (prev != null ? prev.sampleRateHz : 0);
            int channels = format.channelCount > 0 ? format.channelCount
                    : (prev != null ? prev.channelCount : 0);
            net.programmierecke.radiodroid2.station.StreamQuality next =
                    new net.programmierecke.radiodroid2.station.StreamQuality(
                            codec, kbps, sampleRate, channels, true, playingHls);
            if (!next.isEmpty() && !next.equals(prev)) {
                verifiedQuality = next;
                if (stateListener != null) {
                    stateListener.onStreamQualityVerified(next);
                }
            }
        }

        @Override
        public void onTimelineChanged(@NonNull EventTime eventTime, int reason) {

        }

        @Override
        public void onPlaybackParametersChanged(@NonNull EventTime eventTime, @NonNull PlaybackParameters playbackParameters) {

        }

        @Override
        public void onRepeatModeChanged(@NonNull EventTime eventTime, int repeatMode) {

        }

        @Override
        public void onShuffleModeChanged(@NonNull EventTime eventTime, boolean shuffleModeEnabled) {

        }

        @Override
        public void onBandwidthEstimate(@NonNull EventTime eventTime, int totalLoadTimeMs, long totalBytesLoaded, long bitrateEstimate) {

        }

        @Override
        public void onSurfaceSizeChanged(@NonNull EventTime eventTime, int width, int height) {

        }

        @Override
        public void onMetadata(@NonNull EventTime eventTime, @NonNull Metadata metadata) {

        }

        @Override
        public void onAudioAttributesChanged(@NonNull EventTime eventTime, @NonNull AudioAttributes audioAttributes) {

        }

        @Override
        public void onVolumeChanged(@NonNull EventTime eventTime, float volume) {

        }

        @Override
        public void onDroppedVideoFrames(@NonNull EventTime eventTime, int droppedFrames, long elapsedMs) {

        }

        @Override
        public void onDrmKeysLoaded(@NonNull EventTime eventTime) {

        }

        @Override
        public void onDrmSessionManagerError(@NonNull EventTime eventTime, @NonNull Exception error) {

        }

        @Override
        public void onDrmKeysRestored(@NonNull EventTime eventTime) {

        }

        @Override
        public void onDrmKeysRemoved(@NonNull EventTime eventTime) {

        }

        @Override
        public void onDrmSessionReleased(@NonNull EventTime eventTime) {

        }
    }
}
