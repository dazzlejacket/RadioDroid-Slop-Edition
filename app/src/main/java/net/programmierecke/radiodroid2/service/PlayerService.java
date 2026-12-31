package net.programmierecke.radiodroid2.service;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import java.io.File;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;
import net.programmierecke.radiodroid2.station.live.metadata.custom.CustomMetadataClient;
import net.programmierecke.radiodroid2.http.MetadataHttpClient;

import net.programmierecke.radiodroid2.station.live.metadata.recognition.MusicRecognitionManager;
import net.programmierecke.radiodroid2.station.live.metadata.recognition.MusicRecognitionProvider;
import net.programmierecke.radiodroid2.station.live.metadata.recognition.RecognitionProviderSettings;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmAudioTap;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation;
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmProvider;
import net.programmierecke.radiodroid2.players.exoplayer.ExoPlayerWrapper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothHeadset;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.media.audiofx.AudioEffect;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcelable;
import android.os.PowerManager;
import android.os.RemoteException;
import android.support.v4.media.MediaMetadataCompat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media.app.NotificationCompat.MediaStyle;
import androidx.media.session.MediaButtonReceiver;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveEpisodeJson;
import net.programmierecke.radiodroid2.archives.ArchiveHttp;
import net.programmierecke.radiodroid2.archives.ArchiveShowRepository;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;
import net.programmierecke.radiodroid2.archives.ArchiveTrackJson;
import net.programmierecke.radiodroid2.archives.ArchiveTracklist;
import net.programmierecke.radiodroid2.archives.ia.InternetArchiveClient;
import net.programmierecke.radiodroid2.archives.ia.InternetArchiveJson;
import net.programmierecke.radiodroid2.archives.kexp.KexpArchiveClient;
import net.programmierecke.radiodroid2.archives.koop.KoopArchiveClient;
import net.programmierecke.radiodroid2.archives.wfmu.WfmuClient;
import net.programmierecke.radiodroid2.archives.wfmu.WfmuHtml;
import net.programmierecke.radiodroid2.database.archive.ArchiveShow;

import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.text.TextUtils;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.logging.Diagnostics;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.media3.common.util.UnstableApi;
import androidx.core.graphics.drawable.RoundedBitmapDrawable;
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import net.programmierecke.radiodroid2.utils.ImageLoader;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.HistoryManager;
import net.programmierecke.radiodroid2.IPlayerService;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.history.TrackHistoryRepository;
import net.programmierecke.radiodroid2.players.PlayState;
import net.programmierecke.radiodroid2.players.selector.PlayerType;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.utils.StationArtworkUrl;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import java.util.concurrent.Future;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataProvider;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataProviderChoice;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataProviderSettings;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.ProviderTrack;
import net.programmierecke.radiodroid2.station.live.metadata.TrackArtworkIdentity;
import net.programmierecke.radiodroid2.station.live.metadata.TrackEventTracker;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataUpdateGate;
import net.programmierecke.radiodroid2.station.live.metadata.ExternalTimingVerifier;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryRegistry;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryTrack;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.MetadataDiscovery;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.SourceBindingStore;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.SourceTimeResolver;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.StationFacts;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobbler;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmSettings;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzScrobbler;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzSettings;
import net.programmierecke.radiodroid2.station.live.metadata.stellartuner.StellarTunerNowPlaying;
import net.programmierecke.radiodroid2.station.live.metadata.stellartuner.StellarTunerSettings;
import net.programmierecke.radiodroid2.station.live.metadata.stellartuner.StellarTunerTrack;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.ChannelIdentity;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistChannel;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistNowPlaying;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistSettings;
import net.programmierecke.radiodroid2.station.live.metadata.xmplaylist.XmPlaylistTrack;
import net.programmierecke.radiodroid2.players.RadioPlayer;
import net.programmierecke.radiodroid2.recording.RecordingsManager;
import net.programmierecke.radiodroid2.recording.RunningRecordingInfo;
import net.programmierecke.radiodroid2.utils.AudioFocusHelper;

import static android.content.Intent.ACTION_MEDIA_BUTTON;

@UnstableApi
public class PlayerService extends Service implements RadioPlayer.PlayerListener {
    protected static final int NOTIFY_ID = 1;
    private static final String NOTIFICATION_CHANNEL_ID = "default";

    public static final String METERED_CONNECTION_WARNING_KEY = "warn_no_wifi";

    public static final String PLAYER_SERVICE_NO_NOTIFICATION_EXTRA = "no_notification";

    public static final String PLAYER_SERVICE_TIMER_UPDATE = "net.programmierecke.radiodroid2.timerupdate";
    public static final String PLAYER_SERVICE_META_UPDATE = "net.programmierecke.radiodroid2.metaupdate";

    public static final String PLAYER_SERVICE_STATE_CHANGE = "net.programmierecke.radiodroid2.statechange";
    public static final String PLAYER_SERVICE_STATE_EXTRA_KEY = "state";

    public static final String PLAYER_SERVICE_METERED_CONNECTION = "net.programmierecke.radiodroid2.metered_connection";
    public static final String PLAYER_SERVICE_METERED_CONNECTION_PLAYER_TYPE = "PLAYER_TYPE";

    public static final String PLAYER_SERVICE_BOUND = "net.programmierecke.radiodroid2.playerservicebound";

    private final String TAG = "PLAY";

    private final String ACTION_PAUSE = "pause";
    private final String ACTION_RESUME = "resume";
    private final String ACTION_SKIP_TO_NEXT = "next";
    private final String ACTION_SKIP_TO_PREVIOUS = "previous";
    private final String ACTION_REWIND = "rewind";
    private final String ACTION_RECONNECT = "reconnect";
    // Rewind feature: notification rewind step. Matches the in-app button default.
    private static final long NOTIFICATION_REWIND_STEP_MS = 15000;
    // MediaSession custom action ids for the -15s rewind / go-live buttons (Android 13+ media UI).
    public static final String CUSTOM_ACTION_REWIND = "net.programmierecke.radiodroid2.CUSTOM_REWIND";
    public static final String CUSTOM_ACTION_GO_LIVE = "net.programmierecke.radiodroid2.CUSTOM_GO_LIVE";
    private final String ACTION_STOP = "stop";

    private static final float FULL_VOLUME = 100f;
    private static final float DUCK_VOLUME = 40f;

    private static final int METERED_CONNECTION_WARNING_COOLDOWN = 20 * 1000; // 20 seconds

    private static final int AUDIO_WARNING_DURATION = 2000;

    private SharedPreferences sharedPref;

    private TrackHistoryRepository trackHistoryRepository;

    private Context itsContext;
    private Handler handler;

    private DataRadioStation currentStation;

    private BitmapDrawable radioIcon;
    private final java.util.concurrent.ExecutorService artworkExecutor = Executors.newSingleThreadExecutor();
    private Future<?> artworkLookup;
    private CustomTarget<Bitmap> artworkTarget;
    private TrackMetadataSearcher.Cover currentCover;
    private Bitmap coverBitmap;
    private long artworkGeneration;
    private long artworkHistoryId;
    private final android.util.LruCache<String, Long> failedArtwork = new android.util.LruCache<>(64);

    private RadioPlayer radioPlayer;

    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private MediaSessionCompat mediaSession;
    private PowerManager powerManager;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;

    private final BecomingNoisyReceiver becomingNoisyReceiver = new BecomingNoisyReceiver();
    private final HeadsetConnectionReceiver headsetConnectionReceiver = new HeadsetConnectionReceiver();
    private final ConnectivityChecker connectivityChecker = new ConnectivityChecker();


    private PauseReason pauseReason = PauseReason.NONE;

    private int lastErrorFromPlayer = -1;

    private long lastMeteredConnectionWarningTime;

    private ToneGenerator toneGenerator;
    private Runnable toneGeneratorStopRunnable;

    private CountDownTimer timer;
    private long seconds = 0;

    private StreamLiveInfo liveInfo = new StreamLiveInfo(null);

    /**
     * The metadata of the track that is playing, in the shape that the whole
     * app uses it. It is made once, when the metadata of the stream arrives,
     * and it is then given to the notification, to the media session, to the
     * screens and to the scrobbler.
     */
    private NormalizedTrackMetadata currentMetadata = null;

    /**
     * Tells the app whether the metadata that just arrived is a new song or
     * the song that it already knows.
     */
    private MetadataDiscovery metadataDiscovery;
    private DiscoveryTrack discoveredTrack;
    private volatile long latestBufferedMs = 0L;
    /**
     * A track that was found, but that may not say that it plays now.
     *
     * <p>A service outside of the station may follow another channel of the
     * same station, so its name of a track is only a hint. The hint is kept
     * and shown in the app, but it never becomes the song that plays now,
     * and it never reaches the notification, the media session or the
     * scrobbler.</p>
     */
    private DiscoveryTrack discoveryHintTrack;
    private final ExternalTimingVerifier externalTiming = new ExternalTimingVerifier();
    /**
     * The proof that let the song that was published last be called verified.
     *
     * <p>It goes into the log, so that a reader can tell whether a song was
     * shown because the stream itself named it or because the timing of the
     * station proved it.</p>
     */
    private ExternalTimingVerifier.Proof lastProof = ExternalTimingVerifier.Proof.NONE;
    private long audioProgressAt;
    private long discoveredAt;
    private boolean discoverySaysNoCurrentSong;
    private String discoveryState = "";
    private final MetadataUpdateGate streamInfoGate = new MetadataUpdateGate();
    private final MetadataUpdateGate sessionMetadataGate = new MetadataUpdateGate();
    private NormalizedTrackMetadata embeddedMetadata;
    private Map<String, String> embeddedRawMetadata;
    private volatile long stationGeneration;
    private StationMetadataConfig stationMetadataConfig = StationMetadataConfig.DEFAULT;
    private okhttp3.OkHttpClient customMetadataClient;
    private okhttp3.Call customMetadataCall;
    private NormalizedTrackMetadata customTrack;
    private String customTrackArtwork = "";
    private long customTrackExpires;
    private long nextCustomLookup;
    private int customFailures;
    private long customGeneration;
    private ExecutorService srmExecutor;
    private MusicRecognitionManager srmManager;
    private SrmConfirmation srmConfirmation = new SrmConfirmation();
    private long srmGeneration, srmWindowId, nextSrmWindow;
    private int srmFailures;

    private void resetSrm() {
        srmGeneration++;
        if (srmManager != null) srmManager.cancel();
        srmManager = null;
        srmConfirmation = new SrmConfirmation();
        nextSrmWindow = 0;
        srmFailures = 0;
        ExoPlayerWrapper player = radioPlayer == null ? null : radioPlayer.srmPlayer();
        if (player != null) player.srmTap.cancel();
        if (currentMetadata != null && currentMetadata.getSource() == MetadataSource.SRM) {
            resetScrobblers();
            clearTrackMetadata();
        }
    }

    private void pollSrm() {
        if (currentStation == null || radioPlayer == null) return;
        RecognitionProviderSettings recSettings = RecognitionProviderSettings.fromPreferences(sharedPref);
        if (!recSettings.anyProviderEnabled()) return;
        boolean explicitSrmMode = stationMetadataConfig.mode == StationMetadataConfig.Mode.SRM_ONLY;
        boolean fallbackMode = stationMetadataConfig.mode == StationMetadataConfig.Mode.AUTOMATIC
                && recSettings.fallbackWhenAuthoritativeUnavailable
                && (currentMetadata == null || !currentMetadata.hasSong());
        if (!explicitSrmMode && !fallbackMode) return;
        ExoPlayerWrapper player = radioPlayer.srmPlayer();
        if (player == null) return;
        if (!player.srmAudible() || radioPlayer.isBehindLive()) {
            resetSrm();
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (srmManager != null || now < nextSrmWindow) return;
        SrmAudioTap.Window window = player.srmTap.take();
        if (window == null) {
            player.srmTap.arm();
            return;
        }
        AppLog.i(TAG, "DIAG what=srm window=ready samples=" + window.pcm.length
                + " rate=" + window.rate);
        if (srmExecutor == null) srmExecutor = Executors.newSingleThreadExecutor();
        if (customMetadataClient == null) {
            customMetadataClient = MetadataHttpClient.build(((RadioDroidApp) getApplication()).getHttpClient());
        }
        java.util.List<MusicRecognitionProvider> providers = recSettings.buildEnabledProviders(
                customMetadataClient, SrmProvider.supported(this));
        if (providers.isEmpty()) {
            java.util.Arrays.fill(window.pcm, (short) 0);
            nextSrmWindow = now + 30_000L;
            return;
        }
        MusicRecognitionManager manager = new MusicRecognitionManager(providers);
        srmManager = manager;
        long generation = srmGeneration;
        long id = ++srmWindowId;
        srmExecutor.execute(() -> {
            MusicRecognitionManager.Outcome outcome =
                    manager.recognize(window.pcm, window.rate, System.currentTimeMillis());
            SrmConfirmation.Match result = outcome.match;
            boolean failed = outcome.allFailed();
            if (!outcome.errors.isEmpty()) {
                for (MusicRecognitionManager.ProviderError err : outcome.errors) {
                    AppLog.w(TAG, "DIAG what=srm provider=" + err.providerId
                            + " provider_exception=" + err.reason);
                }
            }
            handler.post(() -> {
                if (generation != srmGeneration) return;
                srmManager = null;
                srmFailures = failed ? Math.min(4, srmFailures + 1) : 0;
                nextSrmWindow = android.os.SystemClock.elapsedRealtime()
                        + Math.max(10_000L << srmFailures, outcome.suggestedRetryAfterMs);
                AppLog.i(TAG, "DIAG what=srm result=" + (failed ? "provider_error"
                        : result == null ? "no_match" : "match")
                        + " provider=" + outcome.matchedProviderId
                        + " id=" + id);
                if (!player.srmAudible() || radioPlayer.isBehindLive()
                        || !RecognitionProviderSettings.fromPreferences(sharedPref).anyProviderEnabled()) return;
                SrmConfirmation.Match confirmed = srmConfirmation.observe(id, window.start, window.end, result);
                if (confirmed == null) {
                    if (result != null) AppLog.i(TAG, "DIAG what=srm candidate_waiting id=" + id);
                    return;
                }
                AppLog.i(TAG, "DIAG what=srm confirmed id=" + id + " provider=" + outcome.matchedProviderId);
                acceptMetadata(TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                        .stationId(currentStation.StationUuid).stationName(currentStation.Name)
                        .rawTitle(confirmed.title).rawArtist(confirmed.artist)
                        .source(MetadataSource.SRM).freshness(TrackFreshness.VERIFIED)
                        .timestamp(System.currentTimeMillis())), null);
            });
        });
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener discoveryPreferenceListener =
            (preferences, key) -> {
                if ("settings_srm_enabled".equals(key)) {
                    handler.post(this::resetSrm);
                } else if (key != null && (key.startsWith("lastfm_") || key.equals("last_fm_api_key")
                        || key.startsWith("listenbrainz_"))) {
                    handler.post(() -> reloadScrobblerSettings((RadioDroidApp) getApplication()));
                } else if (key != null && key.startsWith(StationMetadataConfig.PREFIX)) {
                    handler.post(() -> {
                        if (currentStation != null
                                && key.equals(StationMetadataConfig.PREFIX + currentStation.StationUuid)) {
                            reloadStationMetadataConfig(currentStation);
                            showBestTrack();
                            refreshDiscovery();
                            applyStellarTunerSettings();
                            if (this.xmPlaylistNowPlaying != null) {
                                this.xmPlaylistNowPlaying.setEnabled(channelMetadataAllowed()
                                        && XmPlaylistSettings.isEnabled(this));
                                this.xmPlaylistNowPlaying.onStationChanged(currentStation);
                            }
                        }
                    });
                } else if (key != null && key.startsWith("metadata_discovery_")) {
                    handler.post(() -> {
                        discoveredTrack = null;
                        refreshDiscovery();
                        showBestTrack();
                    });
                }
            };
    private final Runnable discoveryTick = new Runnable() {
        @Override public void run() {
            refreshDiscovery();
            pollCustomMetadata();
            pollSrm();
            showBestTrack();
            handler.postDelayed(this, 5000);
        }
    };

    private final TrackEventTracker trackEventTracker = new TrackEventTracker();

    private ShoutcastInfo streamInfo;

    private boolean isHls = false;

    private long lastPlayStartTime = 0;

    private boolean notificationIsActive = false;

    // The Last.fm scrobbling. The policy decides when a track may be sent and
    // the network calls run on their own thread, so a slow network never
    // blocks the playback.
    private LfmScrobbler lfmScrobbler;
    private ListenBrainzScrobbler listenBrainzScrobbler;
    private ExecutorService lfmExecutor;
    private final Runnable lfmTickRunnable = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            if (lfmScrobbler != null) {
                lfmScrobbler.tick(now);
            }
            if (listenBrainzScrobbler != null) {
                listenBrainzScrobbler.tick(now);
            }
            handler.postDelayed(this, LFM_TICK_INTERVAL_MS);
        }
    };

    private void resetScrobblers() {
        if (lfmScrobbler != null) lfmScrobbler.reset();
        if (listenBrainzScrobbler != null) listenBrainzScrobbler.reset();
    }

    private void onScrobblePlaybackChanged(boolean playing, long now) {
        if (lfmScrobbler != null) lfmScrobbler.onPlaybackChanged(playing, now);
        if (listenBrainzScrobbler != null) listenBrainzScrobbler.onPlaybackChanged(playing, now);
    }

    private void onScrobbleTrackChanged(NormalizedTrackMetadata metadata, String album, long now) {
        if (!StationMetadataConfig.scrobblingAllowed(stationMetadataConfig)) {
            resetScrobblers();
            return;
        }
        long startedAt = metadata.getEventStamp();
        if (startedAt <= 0 || startedAt > now + 30_000L || now - startedAt > 15 * 60_000L) {
            startedAt = now;
        }
        String broadcast = metadata.getEventStamp() <= 0 ? ""
                : metadata.getStationId() + ':' + metadata.getEventStamp();
        String title = TrackMetadataNormalizer.scrobbleTitle(metadata);
        if (lfmScrobbler != null) {
            lfmScrobbler.onTrackChanged(metadata.getSongArtist(), title, album, broadcast,
                    startedAt, now);
            lfmScrobbler.onPlaybackChanged(true, now);
        }
        if (listenBrainzScrobbler != null) {
            listenBrainzScrobbler.onTrackChanged(metadata.getSongArtist(), title, album, broadcast,
                    startedAt, now);
            listenBrainzScrobbler.onPlaybackChanged(true, now);
        }
    }

    // The name of the track of the channels. The streams do not
    // report it, so it is looked up at the xmplaylist service.
    private XmPlaylistNowPlaying xmPlaylistNowPlaying;
    private final Runnable xmPlaylistPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (xmPlaylistNowPlaying != null) {
                xmPlaylistNowPlaying.poll();
            }
            handler.postDelayed(this, XM_PLAYLIST_POLL_INTERVAL_MS);
        }
    };

    // The name of the track of the channels, from the StellarTunerLog service.
    // The service needs a key that belongs to the user, so it is only used when
    // the user has entered one.
    private StellarTunerNowPlaying stellarTunerNowPlaying;
    private final Runnable stellarTunerPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (stellarTunerNowPlaying != null) {
                DataRadioStation station = currentStation;
                stellarTunerNowPlaying.poll(
                        station == null ? "" : station.XmPlaylistChannelId,
                        station == null ? "" : station.XmPlaylistChannelNumber);
            }
            handler.postDelayed(this, XM_PLAYLIST_POLL_INTERVAL_MS);
        }
    };

    // The track that each service named. The service that the user put first
    // is asked first, and the other one is only a way out.
    @Nullable
    private ProviderTrack xmPlaylistTrack;

    @Nullable
    private ProviderTrack stellarTunerTrack;

    /** Whether the user was already told that the key of the service was refused. */
    private boolean stellarTunerKeyRefused;

    // How often the scrobbling is checked. The track has to be heard for the
    // minimum time, so checking every few seconds is enough.
    private static final long LFM_TICK_INTERVAL_MS = 10_000L;

    // How often the name of the track of a channel is looked up.
    private static final long XM_PLAYLIST_POLL_INTERVAL_MS = 30_000L;

    /** The key of the setting that switches the lookup of the track on. */
    private static final String PREF_XMPLAYLIST_ENABLED = XmPlaylistSettings.PREF_ENABLED;

    // The keys under which the state of the player is published for the home
    // screen widget. The widget cannot hold a connection of its own, so it
    // reads the state from here.
    public static final String WIDGET_PREF_STATION_NAME = "widget_current_station_name";
    public static final String WIDGET_PREF_STATION_UUID = "widget_current_station_uuid";
    public static final String WIDGET_PREF_IS_PLAYING = "widget_is_playing";
    public static final String WIDGET_PREF_HAS_STATION = "widget_has_station";

    final int pendingIntentFlag =  Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0;

    void sendBroadCast(String action) {
        Intent local = new Intent();
        local.setAction(action);
        LocalBroadcastManager.getInstance(itsContext).sendBroadcast(local);
    }

    private final IPlayerService.Stub itsBinder = new IPlayerService.Stub() {
        // This method exist because we need to set information about current radio station
        // and then use it in playerFragment when MPD player is working.
        public void SetStation(DataRadioStation station) {
            PlayerService.this.setStation(station);
        }

        public void SkipToNext() throws RemoteException {
            PlayerService.this.next();
        }

        public void SkipToPrevious() throws RemoteException {
            PlayerService.this.previous();
        }

        public void SeekBackward(long ms) throws RemoteException {
            if (radioPlayer != null) {
                externalTiming.reset();
                radioPlayer.seekBackward(ms);
                refreshRewindControlsSoon();
            }
        }

        public boolean canSeekBackward() throws RemoteException {
            return radioPlayer != null && radioPlayer.canSeekBackward();
        }

        public void SeekToLive() throws RemoteException {
            if (radioPlayer != null) {
                radioPlayer.seekToLive();
                refreshRewindControlsSoon();
            }
        }

        public boolean isBehindLive() throws RemoteException {
            return radioPlayer != null && radioPlayer.isBehindLive();
        }

        public void Play(boolean isAlarm) throws RemoteException {
            PlayerService.this.playCurrentStation(isAlarm);
        }

        public void Pause(PauseReason pauseReason) throws RemoteException {
            PlayerService.this.pause(pauseReason);
        }

        public void Resume() throws RemoteException {
            PlayerService.this.resume();
        }

        public void Reconnect() throws RemoteException {
            PlayerService.this.reconnect();
        }

        public boolean isReconnectPossible() throws RemoteException {
            return PlayerService.this.isReconnectPossible();
        }

        public void Stop() throws RemoteException {
            PlayerService.this.stop();
        }

        @Override
        public void addTimer(int secondsAdd) throws RemoteException {
            PlayerService.this.addTimer(secondsAdd);
        }

        @Override
        public void clearTimer() throws RemoteException {
            PlayerService.this.clearTimer();
        }

        @Override
        public long getTimerSeconds() throws RemoteException {
            return PlayerService.this.getTimerSeconds();
        }

        @Override
        public String getCurrentStationID() throws RemoteException {
            return currentStation != null ? currentStation.StationUuid : null;
        }

        @Override
        public DataRadioStation getCurrentStation() throws RemoteException {
            return currentStation;
        }

        @Override
        public StreamLiveInfo getMetadataLive() throws RemoteException {
            return PlayerService.this.liveInfo;
        }

        @Override
        public ShoutcastInfo getShoutcastInfo() throws RemoteException {
            return streamInfo;
        }

        @Override
        public MediaSessionCompat.Token getMediaSessionToken() throws RemoteException {
            return PlayerService.this.mediaSession.getSessionToken();
        }

        @Override
        public boolean getIsHls() throws RemoteException {
            return isHls;
        }

        @Override
        public boolean isPlaying() throws RemoteException {
            if (archiveEpisode != null) {
                return archiveIsPlayingCache;
            }
            return radioPlayer.isPlaying();
        }

        @Override
        public PlayState getPlayerState() throws RemoteException {
            if (archiveEpisode != null) {
                return archivePlayStateCache;
            }
            return radioPlayer.getPlayState();
        }

        @Override
        public void startRecording() throws RemoteException {
            if (radioPlayer != null) {
                RadioDroidApp radioDroidApp = (RadioDroidApp) getApplication();
                RecordingsManager recordingsManager = radioDroidApp.getRecordingsManager();

                recordingsManager.record(PlayerService.this, radioPlayer);

                sendBroadCast(PLAYER_SERVICE_META_UPDATE);
            }
        }

        @Override
        public void stopRecording() throws RemoteException {
            if (radioPlayer != null) {
                RadioDroidApp radioDroidApp = (RadioDroidApp) getApplication();
                RecordingsManager recordingsManager = radioDroidApp.getRecordingsManager();

                recordingsManager.stopRecording(radioPlayer);

                sendBroadCast(PLAYER_SERVICE_META_UPDATE);
            }
        }

        @Override
        public boolean isRecording() throws RemoteException {
            return radioPlayer != null && radioPlayer.isRecording();
        }

        @Override
        public String getCurrentRecordFileName() throws RemoteException {
            if (radioPlayer != null) {
                RadioDroidApp radioDroidApp = (RadioDroidApp) getApplication();
                RecordingsManager recordingsManager = radioDroidApp.getRecordingsManager();

                RunningRecordingInfo info = recordingsManager.getRecordingInfo(radioPlayer);
                if (info != null) {
                    return info.getFileName();
                }
            }
            return null;
        }

        @Override
        public long getTransferredBytes() throws RemoteException {
            if (radioPlayer != null) {
                return radioPlayer.getCurrentPlaybackTransferredBytes();
            }
            return 0;
        }

        @Override
        public long getBufferedSeconds() throws RemoteException {
            if (radioPlayer != null) {
                return radioPlayer.getBufferedSeconds();
            }
            return 0;
        }

        @Override
        public long getLastPlayStartTime() throws RemoteException {
            return lastPlayStartTime;
        }

        @Override
        public PauseReason getPauseReason() throws RemoteException {
            return PlayerService.this.pauseReason;
        }

        @Override
        public void enableMPD(String hostname, int port) throws RemoteException {
            if (radioPlayer != null) {
                // radioPlayer.enableMPDPlayer(hostname, port);
            }
        }

        @Override
        public void disableMPD() throws RemoteException {
            if (radioPlayer != null) {
                // radioPlayer.disableMPDPlayer();
            }
        }

        @Override
        public void warnAboutMeteredConnection(PlayerType playerType) throws RemoteException {
            PlayerService.this.warnAboutMeteredConnection(playerType);
        }

        @Override
        public boolean isNotificationActive() throws RemoteException {
            return PlayerService.this.notificationIsActive;
        }

        @Override
        public void playArchive(String episodeJson, long resumePositionMs) throws RemoteException {
            PlayerService.this.playArchiveFromJson(episodeJson, resumePositionMs);
        }

        @Override
        public void seekArchive(long positionMs) throws RemoteException {
            PlayerService.this.seekArchiveShow(positionMs);
        }

        @Override
        public void seekArchiveBy(long deltaMs) throws RemoteException {
            PlayerService.this.seekArchiveShowBy(deltaMs);
        }

        @Override
        public void seekArchiveTrack(int index) throws RemoteException {
            PlayerService.this.seekArchiveTrackIndex(index);
        }

        @Override
        public void restartArchive() throws RemoteException {
            PlayerService.this.restartArchiveShow();
        }

        @Override
        public boolean isArchivePlayback() throws RemoteException {
            return archiveEpisode != null;
        }

        @Override
        public String getArchiveEpisodeJson() throws RemoteException {
            ArchiveEpisode ep = archiveEpisode;
            return ep != null ? ArchiveEpisodeJson.pack(ep) : "";
        }

        @Override
        public long getArchivePositionMs() throws RemoteException {
            return archiveShowPositionMsCache;
        }

        @Override
        public long getArchiveDurationMs() throws RemoteException {
            return archiveShowDurationMsCache;
        }

        @Override
        public long getArchiveOffsetMs() throws RemoteException {
            return archiveOffsetMs;
        }

        @Override
        public String getArchiveTracksJson() throws RemoteException {
            return archiveTracksJsonCache;
        }

        @Override
        public int getArchiveActiveTrackIndex() throws RemoteException {
            return archiveActiveTrackIndex;
        }

        @Override
        public String getArchiveActiveSongText() throws RemoteException {
            return PlayerService.this.currentArchiveSongText();
        }
    };

    // ---- Central Archive Playback State ----
    private volatile ArchiveEpisode archiveEpisode;
    private ExoPlayer archivePlayer;
    private final java.util.List<ArchiveTrack> archiveTracks = new java.util.ArrayList<>();
    private volatile String archiveTracksJsonCache = "[]";
    private volatile long archiveOffsetMs = 0L;
    private volatile boolean archiveMultiFile = false;
    private volatile int archiveActiveTrackIndex = -1;
    private volatile ArchiveTrack archiveActiveTrack = null;
    private volatile long archiveLastSavedAtMs = 0L;
    private volatile long archiveGeneration = 0L;
    private volatile boolean archivePreparing = false;
    private volatile boolean archiveIsPlayingCache = false;
    private volatile PlayState archivePlayStateCache = PlayState.Idle;
    private volatile long archiveShowPositionMsCache = 0L;
    private volatile long archiveShowDurationMsCache = 0L;
    private final ExecutorService archiveExecutor = Executors.newSingleThreadExecutor(
            r -> new Thread(r, "PlayerServiceArchive"));

    private final Runnable archiveTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (archiveEpisode == null || archivePlayer == null) {
                return;
            }
            updateArchivePlaybackProgress(false);
            handler.postDelayed(this, 1000L);
        }
    };

    private MediaSessionCallback mediaSessionCallback = null;

    private final AudioManager.OnAudioFocusChangeListener afChangeListener =
            new AudioManager.OnAudioFocusChangeListener() {
                public void onAudioFocusChange(int focusChange) {
                    // The focus is handled for every local player. The previous
                    // implementation skipped the handling completely for
                    // non-local players, which left the playback running when
                    // another app took the focus.
                    AudioFocusHelper.FocusAction action = AudioFocusHelper.actionFor(focusChange,
                            pauseReason == PauseReason.FOCUS_LOSS_TRANSIENT);

                    // A phone that loses the focus often pauses the playback
                    // without the user doing it, so the focus is always
                    // written into the log.
                    AppLog.i(TAG, "The audio focus changed. Change: " + focusChange
                            + ", action: " + action.name()
                            + ", isPlaying: " + radioPlayer.isPlaying());

                    switch (action) {
                        case RESUME:
                            AppLog.i(TAG, "The audio focus is gained, the playback continues.");

                            enableMediaSession();
                            resume();
                            break;
                        case RESTORE_VOLUME:
                            AppLog.i(TAG, "The audio focus is gained, the volume is restored.");

                            radioPlayer.setVolume(FULL_VOLUME);
                            break;
                        case PAUSE:
                            AppLog.i(TAG, "The audio focus is lost, the playback is paused.");

                            if (radioPlayer.isPlaying()) {
                                pause(PauseReason.FOCUS_LOSS);
                            }
                            break;
                        case PAUSE_TRANSIENT:
                            AppLog.i(TAG, "The audio focus is lost for a moment, the playback is paused.");

                            if (radioPlayer.isPlaying()) {
                                pause(PauseReason.FOCUS_LOSS_TRANSIENT);
                            }
                            break;
                        case DUCK:
                            AppLog.i(TAG, "The audio focus is lost for a moment, the volume is turned down.");

                            radioPlayer.setVolume(DUCK_VOLUME);
                            break;
                        case NONE:
                        default:
                            break;
                    }
                }
            };

    private final ConnectivityChecker.ConnectivityCallback connectivityCallback = new ConnectivityChecker.ConnectivityCallback() {
        @Override
        public void onConnectivityChanged(boolean connected, ConnectivityChecker.ConnectionType connectionType) {
            if (connectionType == ConnectivityChecker.ConnectionType.METERED && sharedPref.getBoolean(METERED_CONNECTION_WARNING_KEY, false)) {
                warnAboutMeteredConnection(PlayerType.RADIODROID);
            }
        }
    };

    private long getTimerSeconds() {
        return seconds;
    }

    private void clearTimer() {
        if (timer != null) {
            timer.cancel();
            timer = null;

            seconds = 0;

            sendBroadCast(PLAYER_SERVICE_TIMER_UPDATE);
        }
    }

    private void addTimer(int secondsAdd) {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }

        seconds += secondsAdd;

        timer = new CountDownTimer(seconds * 1000, 1000) {
            public void onTick(long millisUntilFinished) {
                seconds = millisUntilFinished / 1000;
                if (BuildConfig.DEBUG) AppLog.d(TAG, "" + seconds);

                sendBroadCast(PLAYER_SERVICE_TIMER_UPDATE);
            }

            public void onFinish() {
                stop();
                timer = null;
            }
        }.start();
    }

    @Override
    public IBinder onBind(Intent arg0) {
        return itsBinder;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        sharedPref = AppPreferences.of(this);

        handler = new Handler(getMainLooper());

        itsContext = this;
        timer = null;
        powerManager = (PowerManager) itsContext.getSystemService(Context.POWER_SERVICE);
        audioManager = (AudioManager) itsContext.getSystemService(Context.AUDIO_SERVICE);
        radioIcon = defaultRadioIcon();

        radioPlayer = new RadioPlayer(PlayerService.this);
        radioPlayer.setPlayerListener(this);

        mediaSessionCallback = new MediaSessionCallback(this, itsBinder);

        mediaSession = new MediaSessionCompat(getBaseContext(), getBaseContext().getPackageName());
        mediaSession.setCallback(mediaSessionCallback);

        Intent startActivityIntent = new Intent(itsContext.getApplicationContext(), ActivityMain.class);
        mediaSession.setSessionActivity(PendingIntent.getActivity(itsContext.getApplicationContext(), 0, startActivityIntent, PendingIntent.FLAG_UPDATE_CURRENT | pendingIntentFlag));

        setMediaPlaybackState(PlaybackStateCompat.STATE_NONE);
        RadioDroidApp radioDroidApp = (RadioDroidApp) getApplication();
        trackHistoryRepository = radioDroidApp.getTrackHistoryRepository();

        final IntentFilter headsetConnectionFilter = new IntentFilter();
        headsetConnectionFilter.addAction(Intent.ACTION_HEADSET_PLUG);
        headsetConnectionFilter.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        headsetConnectionFilter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);

        registerReceiverCompat(headsetConnectionReceiver, headsetConnectionFilter);

        NotificationManager notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel notificationChannel = new NotificationChannel(NOTIFICATION_CHANNEL_ID, "RadioDroid2 Player", NotificationManager.IMPORTANCE_LOW);

            // Configure the notification channel.
            notificationChannel.setDescription("Channel description");
            notificationChannel.enableLights(false);
            notificationChannel.enableVibration(false);
            notificationManager.createNotificationChannel(notificationChannel);
        }

        setupLastFmScrobbler(radioDroidApp);
        setupXmPlaylist(radioDroidApp);
        setupStellarTuner(radioDroidApp);
        setupDiscovery(radioDroidApp);
    }

    private void setupDiscovery(RadioDroidApp app) {
        try (java.io.InputStream input = getAssets().open("metadata_sources.json")) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int length;
            while ((length = input.read(buffer)) != -1) bytes.write(buffer, 0, length);
            DiscoveryRegistry registry = new DiscoveryRegistry(new String(bytes.toByteArray(),
                    java.nio.charset.StandardCharsets.UTF_8));
            metadataDiscovery = new MetadataDiscovery(app.getHttpClient(), registry,
                    new SourceBindingStore(app), (token, track, authoritativeEmpty) ->
                    handler.post(() -> {
                        if (!metadataDiscovery.isCurrent(token)) return;
                        long now = System.currentTimeMillis();
                        DiscoveryTrack kept = track;
                        if (kept == null && !authoritativeEmpty && discoveredTrack != null
                                && discoveredTrack.mayBeShownAsNowPlaying(now, discoveredAt)) {
                            // A failed lookup is not the same answer as a source
                            // saying that no song is playing. Keep the current
                            // station-owned song for the rest of its own interval
                            // instead of dropping a correct title and its artwork
                            // whenever one poll does not answer.
                            kept = discoveredTrack;
                        }
                        String state = track == null
                                ? (authoritativeEmpty ? "no-current-song"
                                : kept != null ? "lookup-failed-kept-current" : "no-fresh-exact-match")
                                : track.requiresAudioIdentity
                                ? "candidate-needs-audio-identity" : track.stamp == 0 ? "matched-undated" : "matched-recent";
                        if (!state.equals(discoveryState)) {
                            AppLog.i(TAG, "METADATA_DISCOVERY result=" + state);
                            discoveryState = state;
                        }
                        discoveredTrack = kept;
                        discoverySaysNoCurrentSong = authoritativeEmpty && kept == null;
                        if (track != null) {
                            discoveredAt = now;
                        }
                        updateDiscoveryHint(kept);
                        if (kept != null) {
                            NormalizedTrackMetadata platformSong = normalizeProviderTrack(kept.asProviderTrack());
                            externalTiming.observePlatformSong(platformSong.getSongArtist(),
                                    platformSong.getSongTitle(), kept.stamp, now);
                            AppLog.i(TAG, "METADATA_DISCOVERY source=" + kept.tier.getShortName()
                                    + " proof=" + kept.proof.getShortName()
                                    + " start=" + SourceTimeResolver.describe(kept.songStartMillis));
                        }
                        showBestTrack();
                    }),
                    () -> latestBufferedMs);
            sharedPref.registerOnSharedPreferenceChangeListener(discoveryPreferenceListener);
            handler.post(discoveryTick);
        } catch (java.io.IOException | org.json.JSONException | IllegalArgumentException invalidRegistry) {
            AppLog.w(TAG, "Metadata discovery registry unavailable");
        }
    }

    private boolean channelMetadataAllowed() {
        return stationMetadataConfig.mode == StationMetadataConfig.Mode.AUTOMATIC;
    }

    private void reloadStationMetadataConfig(DataRadioStation station) {
        cancelCustomLookup();
        resetSrm();
        customTrack = null;
        customTrackArtwork = "";
        customFailures = 0;
        nextCustomLookup = 0;
        stationMetadataConfig = station == null ? StationMetadataConfig.DEFAULT
                : StationMetadataConfig.load(this, station.StationUuid);
        StreamLiveInfo previousLive = liveInfo;
        embeddedMetadata = null;
        embeddedRawMetadata = null;
        discoveredTrack = null;
        discoverySaysNoCurrentSong = false;
        latestBufferedMs = 0L;
        if (station != null && previousLive != null && previousLive.getRawTitle() != null
                && !previousLive.getRawTitle().trim().isEmpty()) {
            embeddedMetadata = normalizeMetadata(previousLive, sourceOfStreamInfo(previousLive));
            embeddedRawMetadata = previousLive.getRawMetadata();
        }
        xmPlaylistTrack = null;
        stellarTunerTrack = null;
        externalTiming.reset();
        lastProof = ExternalTimingVerifier.Proof.NONE;
        resetScrobblers();
        clearTrackMetadata();
        pollCustomMetadata();
    }

    private void cancelCustomLookup() {
        customGeneration++;
        if (customMetadataCall != null) customMetadataCall.cancel();
        customMetadataCall = null;
    }

    private void pollCustomMetadata() {
        if (stationMetadataConfig.mode != StationMetadataConfig.Mode.CUSTOM
                || currentStation == null || radioPlayer == null || !radioPlayer.isPlaying()
                || radioPlayer.isBehindLive() || customMetadataCall != null) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (now < nextCustomLookup || CustomMetadataClient.url(stationMetadataConfig.url) == null) return;
        if (customMetadataClient == null) {
            customMetadataClient = MetadataHttpClient.build(((RadioDroidApp) getApplication()).getHttpClient());
        }
        long generation = customGeneration;
        customMetadataCall = CustomMetadataClient.fetch(customMetadataClient, stationMetadataConfig,
                (track, error) -> handler.post(() -> {
                    if (generation != customGeneration) return;
                    customMetadataCall = null;
                    long completed = android.os.SystemClock.elapsedRealtime();
                    long wallTime = System.currentTimeMillis();
                    TrackFreshness freshness = track == null ? TrackFreshness.UNKNOWN
                            : net.programmierecke.radiodroid2.station.live.metadata.custom.CustomMetadataFreshness
                                    .classify(track.timestamp, stationMetadataConfig.maxAgeSeconds, wallTime);
                    if (track != null && freshness == TrackFreshness.STALE) {
                        customTrack = null;
                        customTrackArtwork = "";
                    }
                    if (track == null || freshness == TrackFreshness.STALE) {
                        customFailures = Math.min(customFailures + 1, 4);
                        nextCustomLookup = completed + (15_000L << customFailures);
                    } else {
                        customFailures = 0;
                        nextCustomLookup = completed
                                + stationMetadataConfig.refreshSeconds * 1000L;
                        long lease = net.programmierecke.radiodroid2.station.live.metadata.custom
                                .CustomMetadataFreshness.publishLeaseMillis(track.timestamp,
                                        stationMetadataConfig.maxAgeSeconds, wallTime);
                        customTrackExpires = completed + Math.max(1_000L, lease);
                        customTrackArtwork = StationArtworkUrl.fromFeed(track.artwork);
                        customTrack = TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                                .stationId(currentStation.StationUuid).stationName(currentStation.Name)
                                .rawTitle(track.title).rawArtist(track.artist)
                                .album(track.album).eventStamp(track.timestamp)
                                .source(MetadataSource.CUSTOM_URL)
                                .freshness(TrackFreshness.RECENT)
                                .timestamp(System.currentTimeMillis()));
                    }
                    showBestTrack();
                }));
    }

    private void refreshDiscovery() {
        if (metadataDiscovery == null) return;
        DataRadioStation station = currentStation;
        boolean enabled = channelMetadataAllowed() && station != null && radioPlayer != null && radioPlayer.isPlaying() && !radioPlayer.isBehindLive();
        StationFacts facts = new StationFacts(
                station == null || station.StreamUrl == null ? null : okhttp3.HttpUrl.parse(station.StreamUrl),
                station == null || station.HomePageUrl == null ? null : okhttp3.HttpUrl.parse(station.HomePageUrl),
                station == null ? "" : station.Name);
        metadataDiscovery.selectStation(facts,
                sharedPref.getString("metadata_discovery_mode", "automatic"),
                sharedPref.getString("metadata_discovery_manual_id", ""), enabled);
    }

    /**
     * Sets up the lookup of the track of the channels.
     *
     * <p>The lookup only happens when the user switched it on, because it
     * sends the name of the station to another service.</p>
     */
    private void setupXmPlaylist(RadioDroidApp radioDroidApp) {
        xmPlaylistNowPlaying = new XmPlaylistNowPlaying(radioDroidApp.getHttpClient(), lfmExecutor,
                new XmPlaylistNowPlaying.Listener() {
                    @Override
                    public void onNowPlaying(@NonNull XmPlaylistTrack track,
                                             @NonNull XmPlaylistChannel channel) {
                        long token = stationGeneration;
                        handler.post(() -> {
                            if (token == stationGeneration) applyXmPlaylistTrack(track, channel);
                        });
                    }

                    @Override
                    public void onChannelResolved(@NonNull XmPlaylistChannel channel, boolean certain) {
                        // The stable number of the channel is kept on the
                        // station, so that the channel is found by it the next
                        // time and not by its name.
                        DataRadioStation station = currentStation;
                        if (station == null || channel.id.isEmpty()) {
                            return;
                        }

                        ChannelIdentity known = new ChannelIdentity(station.XmPlaylistChannelId,
                                station.XmPlaylistChannelNumber);
                        ChannelIdentity found = new ChannelIdentity(channel.id, channel.number);
                        ChannelIdentity merged = ChannelIdentity.decide(known, found);

                        if (!merged.differsFrom(known)) {
                            return;
                        }

                        station.XmPlaylistChannelId = merged.getChannelId();
                        station.XmPlaylistChannelNumber = merged.getChannelNumber();

                        if (BuildConfig.DEBUG) {
                            AppLog.i(TAG, "XMPLAYLIST channel=" + merged.getChannelId()
                                    + " deeplink=" + channel.deeplink);
                        }

                        if (certain) {
                            // The answer was not a guess, so it may be kept in
                            // the database. A guess must not be kept, because
                            // it cannot be taken back.
                            storeChannelIdentity(station, merged);
                        }
                    }
                });

        boolean enabled = XmPlaylistSettings.isEnabled(this);
        xmPlaylistNowPlaying.setEnabled(enabled);

        handler.postDelayed(xmPlaylistPollRunnable, XM_PLAYLIST_POLL_INTERVAL_MS);
    }

    /**
     * Sets up the lookup of the track at the StellarTunerLog service.
     *
     * <p>The service needs a key that belongs to the user, so the lookup only
     * happens when the user has entered one. The key stays on the device, it
     * is only sent to the address of the service, and it never goes into the
     * log.</p>
     *
     * <p>The list of the channels is kept in the cache of the app, and not in
     * the database of the stations, so that the data of the service does not
     * become part of the data of the user.</p>
     */
    private void setupStellarTuner(RadioDroidApp radioDroidApp) {
        File channelMapFile = new File(itsContext.getCacheDir(), "stellartuner-channels.txt");

        stellarTunerNowPlaying = new StellarTunerNowPlaying(
                radioDroidApp.getHttpClient(), lfmExecutor,
                new StellarTunerNowPlaying.Listener() {
                    @Override
                    public void onNowPlaying(@NonNull StellarTunerTrack track) {
                        long token = stationGeneration;
                        handler.post(() -> {
                            if (token != stationGeneration) return;
                            stellarTunerTrack = new ProviderTrack(MetadataSource.STELLARTUNER,
                                    track.artist, track.title,
                                    stellarTunerNowPlaying.getTracksUpdated(),
                                    track.channelId, track.channelNumber);
                            showBestTrack();
                        });
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        handler.post(() -> {
                            stellarTunerTrack = null;
                            if (!stellarTunerKeyRefused) {
                                // The user is told once, and not again for
                                // every try.
                                stellarTunerKeyRefused = true;
                                toastOnUi(R.string.stellartuner_key_refused);
                            }
                        });
                    }
                }, channelMapFile);

        applyStellarTunerSettings();

        handler.postDelayed(stellarTunerPollRunnable, XM_PLAYLIST_POLL_INTERVAL_MS);
    }

    /**
     * Reads the settings of the StellarTunerLog service.
     *
     * <p>The settings are read again, so that a change in the settings takes
     * effect without restarting the playback.</p>
     */
    private void applyStellarTunerSettings() {
        if (stellarTunerNowPlaying == null) {
            return;
        }
        boolean usable = StellarTunerSettings.isUsable(this);
        stellarTunerNowPlaying.setEnabled(usable && channelMetadataAllowed());
        stellarTunerNowPlaying.setApiKey(StellarTunerSettings.getApiKey(this));
        if (!usable) {
            stellarTunerTrack = null;
        }
    }

    /**
     * Writes the identity of the channel of a station into the database.
     *
     * <p>The work runs on the thread of the database, so that the player does
     * not wait for it. The identity belongs to the channel and not to the user.
     * Only the two fields of the channel are written, so the favourite flag, the
     * folder and the history of the station stay as they are.</p>
     *
     * @param station the station that plays the channel.
     * @param identity the identity of the channel.
     */
    private void storeChannelIdentity(@NonNull DataRadioStation station, @NonNull ChannelIdentity identity) {
        final String stationUuid = station.StationUuid;
        if (stationUuid == null || stationUuid.isEmpty()) {
            return;
        }
        try {
            final StationRepository repository = new StationRepository(this);
            repository.getExecutor().execute(() -> {
                if (!repository.storeChannelIdentity(stationUuid, identity.getChannelId(),
                        identity.getChannelNumber())) {
                    AppLog.w(TAG, "the channel of the station was not written into the database");
                }
            });
        } catch (RuntimeException e) {
            AppLog.w(TAG, "the channel of the station could not be written: " + e.getMessage());
        }
    }

    /**
     * Shows the track that the xmplaylist service found.
     *
     * <p>The information of the stream is replaced, because the stream of a
     * channel does not report anything.</p>
     *
     * <p>The service names the track that it was told about. The audio of a
     * third party stream is not always in step with it, so the app does not
     * claim that the track plays right now: it shows how fresh the
     * information is.</p>
     */
    private void applyXmPlaylistTrack(XmPlaylistTrack track, XmPlaylistChannel channel) {
        if (!track.isUsable()) {
            return;
        }

        xmPlaylistTrack = new ProviderTrack(MetadataSource.XMPLAYLIST,
                track.getArtistText(), track.title, track.timestampMillis,
                channel == null ? "" : channel.id, channel == null ? "" : channel.number);

        showBestTrack();
    }

    /**
 * Keeps the hint of a track that may not say that a song plays now.
 *
 * <p>A service outside of the station may follow another channel of the
 * same station, and a list of a station may be older than the song that
 * plays now. Both are shown in the app as a hint, and neither of them
 * becomes the song that plays now, and neither of them reaches the
 * notification, the media session or the scrobbler.</p>
 *
 * @param track the track that was found, may be null.
 */
private void updateDiscoveryHint(@Nullable DiscoveryTrack track) {
        DiscoveryTrack hint = null;
        String reason = "";
        if (track != null) {
            if (!track.mayClaimNowPlaying()) {
                hint = track;
                reason = "third-party";
            } else if (!track.fresh(System.currentTimeMillis())) {
                hint = track;
                reason = "outdated";
            }
        }
        boolean changed = (hint == null) != (discoveryHintTrack == null)
                || (hint != null && discoveryHintTrack != null
                && (!hint.title.equals(discoveryHintTrack.title)
                || !hint.artist.equals(discoveryHintTrack.artist)));
        discoveryHintTrack = hint;
        if (!changed) {
            return;
        }
        applyHintToLiveInfo();
        sendBroadCast(PLAYER_SERVICE_META_UPDATE);
    }

    /**
     * Puts the hint into the information that the app shows.
     */
    private void applyHintToLiveInfo() {
        if (!channelMetadataAllowed()) return;
        if (liveInfo == null) {
            return;
        }
        if (discoveryHintTrack == null) {
            liveInfo.withHint(null, null, null);
        } else {
            liveInfo.withHint(discoveryHintTrack.artist, discoveryHintTrack.title,
                    discoveryHintTrack.mayClaimNowPlaying() ? "outdated" : "third-party");
        }
    }

    /**
     * Shows the track of the service that the user put first.
     *
     * <p>The other service is only a way out: when the first one has nothing
     * to say, the other one is used. So a service that is down, or a service
     * whose key is wrong, does not leave the player without the name of the
     * track.</p>
     */
    private void showBestTrack() {
        if (liveStreamAudioActive() && embeddedMetadata != null && embeddedMetadata.hasSong()) {
            // The latest tag of a live stream is current evidence for as long
            // as the stream keeps it published; it is not a one-shot event
            // that expires while the same song is still playing. Reobserving
            // it here keeps the native-tag proof anchored to the current
            // stream tag whenever the player asks which track should win.
            externalTiming.observeAudio(embeddedMetadata, System.currentTimeMillis());
        }
        if (!channelMetadataAllowed()) {
            if (stationMetadataConfig.mode == StationMetadataConfig.Mode.CUSTOM && customTrack != null
                    && android.os.SystemClock.elapsedRealtime() < customTrackExpires
                    && radioPlayer != null && !radioPlayer.isBehindLive()) {
                acceptMetadata(customTrack, null);
            } else if (currentMetadata != null
                    && !(stationMetadataConfig.mode == StationMetadataConfig.Mode.SRM_ONLY
                         && currentMetadata.getSource() == MetadataSource.SRM)) {
                resetScrobblers();
                clearTrackMetadata();
            }
            return;
        }
        if (discoverySaysNoCurrentSong) {
            if (currentMetadata != null) {
                resetScrobblers();
                clearTrackMetadata();
            }
            return;
        }
        boolean authoritativeSourceSelected = metadataDiscovery != null
                && metadataDiscovery.selectedStationHasAuthoritativeNowPlaying();
        if (embeddedMetadata != null && !authoritativeSourceSelected
                && TrackMetadataNormalizer.RULE_NON_MUSIC.equals(embeddedMetadata.getRuleId())) {
            acceptMetadata(embeddedMetadata, embeddedRawMetadata);
            return;
        }
        boolean authoritativeDiscovery = discoveredTrack != null && discoveredTrack.authoritativeNowPlaying
                && discoveredTrack.mayBeShownAsNowPlaying(System.currentTimeMillis(), discoveredAt);
        if (MetadataProviderChoice.preferEmbedded(embeddedMetadata) && !authoritativeDiscovery
                && !authoritativeSourceSelected) {
            if (discoveredTrack != null
                    && discoveredTrack.mayBeShownAsNowPlaying(System.currentTimeMillis(), discoveredAt)) {
                NormalizedTrackMetadata external = normalizeProviderTrack(discoveredTrack.asProviderTrack());
                ExternalTimingVerifier.Proof proof = externalSongProof(external, System.currentTimeMillis(),
                        discoveredTrack);
                if (ExternalTimingVerifier.mayUseProof(proof, audioTimingActive(), liveStreamAudioActive())) {
                    lastProof = proof;
                    acceptMetadata(external.withFreshness(TrackFreshness.VERIFIED), null);
                    return;
                }
            }
            lastProof = ExternalTimingVerifier.Proof.NONE;
            acceptMetadata(embeddedMetadata, embeddedRawMetadata);
            return;
        }
        long now = System.currentTimeMillis();
        MetadataProvider preferred = MetadataProviderSettings.getPriority(this);
        ProviderTrack chosen = MetadataProviderChoice.choose(preferred,
                MetadataProviderChoice.freshTrack(MetadataProviderChoice.preferredTrack(preferred,
                        xmPlaylistTrack, stellarTunerTrack), now),
                MetadataProviderChoice.freshTrack(MetadataProviderChoice.otherTrack(preferred,
                        xmPlaylistTrack, stellarTunerTrack), now));
        if (chosen == null && discoveredTrack != null
                && discoveredTrack.mayBeShownAsNowPlaying(now, discoveredAt)) {
            chosen = discoveredTrack.asProviderTrack();
        }
        if (chosen != null) {
            applyProviderTrack(chosen);
        } else if (embeddedMetadata != null && !authoritativeSourceSelected) {
            lastProof = ExternalTimingVerifier.Proof.NONE;
            acceptMetadata(embeddedMetadata, embeddedRawMetadata);
        } else if (authoritativeSourceSelected) {
            if (currentMetadata != null) {
                resetScrobblers();
                clearTrackMetadata();
            }
        } else if (currentMetadata != null && currentMetadata.getSource().isExternalService()) {
            currentMetadata = null;
            clearArtwork();
            liveInfo = new StreamLiveInfo(null);
            trackEventTracker.reset();
            resetScrobblers();
            sendBroadCast(PLAYER_SERVICE_META_UPDATE);
            updateNotification();
        }
    }

    /**
     * Shows the track that a service named.
     *
     * <p>The information of the stream is replaced, because the stream of a
     * channel does not report anything.</p>
     *
     * <p>The service names the track that it was told about. The audio of a
     * third party stream is not always in step with it, so the app does not
     * claim that the track plays right now: it shows how fresh the
     * information is.</p>
     *
     * @param track the track that the service named.
     */
    private void applyProviderTrack(@NonNull ProviderTrack track) {
        NormalizedTrackMetadata metadata = normalizeProviderTrack(track);
        lastProof = ExternalTimingVerifier.Proof.NONE;
        if (track.source == MetadataSource.DISCOVERY && discoveredTrack != null) {
            ExternalTimingVerifier.Proof proof = externalSongProof(metadata, System.currentTimeMillis(), discoveredTrack);
            if (ExternalTimingVerifier.mayUseProof(proof, audioTimingActive(), liveStreamAudioActive())) {
                lastProof = proof;
                metadata = metadata.withFreshness(TrackFreshness.VERIFIED);
            }
        }
        acceptMetadata(metadata, null);
    }

    /**
     * Which proof says that the song of an outside service is the song that
     * plays now.
     *
     * <p>There are three proofs. The first one needs the tags of the stream:
     * the service has to name exactly the artist and the title that the audio
     * of this player is showing. The second one needs no tag at the moment of
     * the question: the stream announces its songs from time to time, and
     * every announcement says at which place in the audio the song changed. If
     * the service names the song that the stream announced last, and the two
     * have agreed at two song changes of the station before, the service is
     * in step with the audio. The third one needs a service that gives the
     * time the song started: the measured delay of the station puts that time
     * on the place in the audio where the stream announced a song.</p>
     *
     * @param external the song of the outside service
     * @param now      the moment the question is asked
     * @param track    what the discovery found
     * @return the proof that holds, {@code NONE} when none holds
     */
    @NonNull
    private ExternalTimingVerifier.Proof externalSongProof(@NonNull NormalizedTrackMetadata external, long now,
                                                           @NonNull DiscoveryTrack track) {
        if (!external.hasSong()) {
            return ExternalTimingVerifier.Proof.NONE;
        }
        return externalTiming.proof(external, now, track.bindingKey, track.stamp, track.requiresAudioIdentity);
    }

    private NormalizedTrackMetadata normalizeProviderTrack(ProviderTrack track) {
        DataRadioStation station = currentStation;
        return TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationId(station == null ? "" : station.StationUuid)
                        .stationName(station == null ? "" : station.Name)
                        .rawTitle(track.title)
                        .rawArtist(track.artist)
                        .album(track.source == MetadataSource.DISCOVERY && discoveredTrack != null
                                && !discoveredTrack.album.isEmpty() ? discoveredTrack.album
                                : !track.album.isEmpty() ? track.album
                                : station == null ? "" : station.Name)
                        .showName(track.showName)
                        .hostName(track.hostName)
                        .source(track.source)
                        .timestamp(System.currentTimeMillis())
                        .separators(Utils.getMetadataSeparators(itsContext))
                        .xmPlaylistChannelId(track.channelId)
                        .channelNumber(track.channelNumber)
                        .eventStamp(track.timestampMillis)
                        .freshness(track.source == MetadataSource.DISCOVERY && discoveredTrack != null
                                ? discoveredTrack.publicationFreshnessAt(System.currentTimeMillis(), discoveredAt)
                                : freshnessOfTimestamp(track.timestampMillis)));

    }

    /**
     * How fresh the track of a service is.
     *
     * <p>The service writes the time into its answer, so the age of the entry
     * says how long ago the song was seen. A song of a few minutes is the
     * song that plays now. An older song is the last known song, and the app
     * says so instead of claiming that it plays now.</p>
     *
     * @param stamp the time the service saw the track, in milliseconds.
     * @return how sure the app is that the track plays right now.
     */
    @NonNull
    private TrackFreshness freshnessOfTimestamp(long stamp) {
        return MetadataFreshness.classify(stamp, System.currentTimeMillis());
    }

    /**
     * Writes the decision of the normalisation into the log.
     *
     * <p>The line carries the text that the source sent, the values that the
     * normalisation found, the rule that was used and the state of the
     * mapping of the station to the xmplaylist service. That is everything that
     * is needed to see why a track looks the way it looks.</p>
     *
     * @param source    where the information came from
     * @param metadata  the metadata that the normalisation made
     * @param eventStamp the time the song was started, 0 when unknown
     */
    private void logMetadataDecision(@NonNull String source,
                                     @NonNull NormalizedTrackMetadata metadata,
                                     long eventStamp) {
        Map<String, Object> values = new HashMap<>();
        values.put("source", source);
        values.put("rule", metadata.getRuleDescription());
        values.put("confidence", metadata.getConfidence().name().toLowerCase(Locale.ROOT));
        values.put("freshness", metadata.getFreshness().getShortName());
        values.put("raw_title", metadata.getRawTitle());
        values.put("raw_artist", metadata.getRawArtist());
        values.put("title", metadata.getSongTitle());
        values.put("artist", metadata.getSongArtist());
        values.put("album", metadata.getAlbum());
        values.put("mapping", metadata.getMappingStatus());
        values.put("event", eventStamp > 0 ? Long.toString(eventStamp) : "-");
        values.put("proof", lastProof.name().toLowerCase(Locale.ROOT));
        Diagnostics.summary(TAG, "metadata", values);
    }

    /**
     * Sets up the Last.fm scrobbling.
     *
     * <p>Without an API key or without a session there is nothing to send,
     * so the scrobbler stays switched off. The user is told about it in the
     * settings.</p>
     */
    private void setupLastFmScrobbler(RadioDroidApp radioDroidApp) {
        lfmExecutor = Executors.newSingleThreadExecutor();
        lfmScrobbler = new LfmScrobbler(lfmExecutor, LfmSettings.getMinimumListeningSeconds(itsContext));

        if (LfmSettings.hasApiKey(itsContext)) {
            lfmScrobbler.setClient(new LfmApiClient(radioDroidApp.getHttpClient(),
                    LfmSettings.getApiKey(itsContext), LfmSettings.getApiSecret(itsContext),
                    LfmSettings.getApiBase(itsContext)));
        }

        lfmScrobbler.setSessionKey(LfmSettings.getSessionKey(itsContext));
        lfmScrobbler.setEnabled(LfmSettings.isEnabled(itsContext));

        listenBrainzScrobbler = new ListenBrainzScrobbler(lfmExecutor,
                ListenBrainzSettings.getMinimumListeningSeconds(itsContext));
        reloadScrobblerSettings(radioDroidApp);

        handler.postDelayed(lfmTickRunnable, LFM_TICK_INTERVAL_MS);
    }

    private void reloadScrobblerSettings(RadioDroidApp radioDroidApp) {
        if (lfmScrobbler != null) {
            if (LfmSettings.hasApiKey(itsContext)) {
                lfmScrobbler.setClient(new LfmApiClient(radioDroidApp.getHttpClient(),
                        LfmSettings.getApiKey(itsContext), LfmSettings.getApiSecret(itsContext),
                        LfmSettings.getApiBase(itsContext)));
            } else {
                lfmScrobbler.setClient(null);
            }
            lfmScrobbler.setSessionKey(LfmSettings.getSessionKey(itsContext));
            lfmScrobbler.setEnabled(LfmSettings.isEnabled(itsContext));
        }
        if (listenBrainzScrobbler != null) {
            String token = ListenBrainzSettings.getToken(itsContext);
            if (!token.isEmpty()) {
                listenBrainzScrobbler.setClient(new ListenBrainzApiClient(
                        radioDroidApp.getHttpClient(), token, ListenBrainzSettings.getApiBase(itsContext)));
            } else {
                listenBrainzScrobbler.setClient(null);
            }
            listenBrainzScrobbler.setToken(token);
            listenBrainzScrobbler.setEnabled(ListenBrainzSettings.isEnabled(itsContext));
        }
    }

    @Override
    public void onDestroy() {
        if (BuildConfig.DEBUG) AppLog.d(TAG, "PlayService should be destroyed.");

        stop();
        releaseArchivePlayer();
        archiveExecutor.shutdownNow();
        clearArtwork();
        artworkExecutor.shutdownNow();

        handler.removeCallbacks(discoveryTick);
        cancelCustomLookup();
        resetSrm();
        if (srmExecutor != null) srmExecutor.shutdown();
        handler.removeCallbacks(stellarTunerPollRunnable);
        sharedPref.unregisterOnSharedPreferenceChangeListener(discoveryPreferenceListener);
        if (metadataDiscovery != null) metadataDiscovery.close();
        handler.removeCallbacks(lfmTickRunnable);
        handler.removeCallbacks(xmPlaylistPollRunnable);
        if (lfmExecutor != null) {
            lfmExecutor.shutdownNow();
        }

        mediaSession.release();

        if (mediaSessionCallback != null) {
            mediaSessionCallback.release();
        }

        radioPlayer.destroy();

        unregisterReceiver(headsetConnectionReceiver);

        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Service could be started by external forces, e.g. when we had the last media session
        // and user presses play/pause media button.
        PlayerServiceUtil.bindService(itsContext.getApplicationContext());

        if (currentStation == null) {
            RadioDroidApp radioDroidApp = (RadioDroidApp) getApplication();
            HistoryManager historyManager = radioDroidApp.getHistoryManager();
            currentStation = historyManager.getFirst();
        }

        if (currentStation == null) {
            RadioDroidApp radioDroidApp = (RadioDroidApp) getApplication();
            FavouriteManager favouriteManager = radioDroidApp.getFavouriteManager();
            currentStation = favouriteManager.getFirst();
        }

        boolean showNotification = true;

        if (intent != null) {
            String action = intent.getAction();
            if (action != null) {
                switch (action) {
                    case ACTION_SKIP_TO_PREVIOUS:
                        previous();
                        break;
                    case ACTION_SKIP_TO_NEXT:
                        next();
                        break;
                    case ACTION_STOP:
                        stop();
                        return START_NOT_STICKY;
                    case ACTION_PAUSE:
                        pause(PauseReason.USER);
                        break;
                    case ACTION_RESUME:
                        resume();
                        break;
                    case ACTION_REWIND:
                        if (radioPlayer != null) {
                            radioPlayer.seekBackward(NOTIFICATION_REWIND_STEP_MS);
                        }
                        break;
                    case ACTION_RECONNECT:
                        reconnect();
                        break;
                    case ACTION_MEDIA_BUTTON:
                        KeyEvent key = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                        if (key.getAction() == KeyEvent.ACTION_UP) {
                            int keycode = key.getKeyCode();
                            switch (keycode) {
                                case KeyEvent.KEYCODE_MEDIA_PLAY:
                                    resume();
                                    break;
                                case KeyEvent.KEYCODE_MEDIA_NEXT:
                                    next();
                                    break;
                                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                                    previous();
                                    break;
                            }
                        }
                        break;
                }
            }

            MediaButtonReceiver.handleIntent(mediaSession, intent);

            showNotification = !intent.getBooleanExtra(PLAYER_SERVICE_NO_NOTIFICATION_EXTRA, false);
        }

        // It is an error for service started via Context.startForegroundService not to create
        // a notification since Android O. It must call startForeground within 5 seconds of being started.
        // Thus if we can show a notification - we always show it.
        if (showNotification && !notificationIsActive) {
            if (currentStation == null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    // On Android O+ we MUST show notification if started via startForegroundService

                    NotificationChannel channel = new NotificationChannel(NOTIFICATION_CHANNEL_ID,
                            "Temporary", NotificationManager.IMPORTANCE_DEFAULT);
                    ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(channel);
                    Notification notification = new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                            .setContentTitle("")
                            .setContentText("").build();
                    startForeground(NOTIFY_ID, notification);
                    stopForeground(true);
                } else {
                    stopSelf();
                    return START_NOT_STICKY;
                }
            } else {
                updateNotification(PlayState.Paused);
            }
        }

        // The service is restarted when the system kills it, which keeps the
        // media session and the notification alive. This is the behaviour the
        // service had while it was still based on JobIntentService.
        return START_STICKY;
    }

    private void playWithoutWarnings(DataRadioStation station) {
        setStation(station);
        playCurrentStation(false);
    }

    private void playAndWarnIfMetered(DataRadioStation station) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) getApplication();
        Utils.playAndWarnIfMetered(radioDroidApp, station, PlayerType.RADIODROID,
                () -> playWithoutWarnings(station),
                (station1, playerType) -> {
                    setStation(station1);
                    warnAboutMeteredConnection(playerType);
                });
    }

    public void setStation(DataRadioStation station) {
        boolean stationChanged = this.currentStation == null
                || station == null
                || this.currentStation.StationUuid == null
                || !this.currentStation.StationUuid.equals(station.StationUuid);

        this.currentStation = station;
        publishWidgetState();

        if (stationChanged) {
            reloadStationMetadataConfig(station);
            // The song of the station before must not be shown any more. The
            // song of the new station is only shown when it is known.
            streamInfoGate.reset();
            externalTiming.beginStation(station == null ? "" : station.StationUuid,
                    System.currentTimeMillis());
            lastProof = ExternalTimingVerifier.Proof.NONE;
            audioProgressAt = 0;
            stationGeneration++;
            discoveryState = "";
            if (metadataDiscovery != null) metadataDiscovery.select(null, "disabled", "", false);
            embeddedMetadata = null;
            embeddedRawMetadata = null;
            discoveredTrack = null;
            xmPlaylistTrack = null;
            stellarTunerTrack = null;
            resetScrobblers();
            clearTrackMetadata();
            // The song of the new station is a new song, even when it has the
            // same name as the song of the station before it.
            trackEventTracker.reset();
        }

        refreshDiscovery();

        if (xmPlaylistNowPlaying != null) {
            // The setting is read again, so that a change in the settings
            // takes effect without restarting the playback.
            xmPlaylistNowPlaying.setEnabled(channelMetadataAllowed() && XmPlaylistSettings.isEnabled(this));
            xmPlaylistNowPlaying.onStationChanged(station);
        }

        if (stellarTunerNowPlaying != null) {
            // The settings are read again, so that a change in the settings
            // takes effect without restarting the playback.
            applyStellarTunerSettings();
        }
    }

    /**
     * Forgets the song that was shown for the station before.
     */
    private void clearTrackMetadata() {
        clearArtwork();
        liveInfo = new StreamLiveInfo(null);
        currentMetadata = null;
        sendBroadCast(PLAYER_SERVICE_META_UPDATE);
        updateNotification();
    }

    /**
     * Publishes the state of the player for the home screen widget.
     *
     * <p>The widget cannot hold a connection of its own, so it reads the
     * state from here.</p>
     */
    private void publishWidgetState() {
        if (sharedPref == null) {
            return;
        }

        String name = "";
        String uuid = "";
        if (currentStation != null) {
            name = currentStation.Name == null ? "" : currentStation.Name;
            uuid = currentStation.StationUuid == null ? "" : currentStation.StationUuid;
        }

        boolean playing = (radioPlayer != null) && radioPlayer.isPlaying();

        sharedPref.edit()
                .putString(WIDGET_PREF_STATION_NAME, name)
                .putString(WIDGET_PREF_STATION_UUID, uuid)
                .putBoolean(WIDGET_PREF_IS_PLAYING, playing)
                .putBoolean(WIDGET_PREF_HAS_STATION, currentStation != null)
                .apply();
    }

    public void playCurrentStation(final boolean isAlarm) {
        if (archiveEpisode != null) {
            stopArchivePlayback(true);
        }
        if (Utils.shouldLoadIcons(itsContext))
            downloadRadioIcon();

        int result = acquireAudioFocus();
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            // Start playback.
            enableMediaSession();

            clearArtwork();
            liveInfo = new StreamLiveInfo(null);
            streamInfo = null;

            acquireWakeLockAndWifiLock();

            radioPlayer.play(currentStation, isAlarm);
        }
    }

    /**
     * Opens the current station again.
     *
     * <p>While the player is still alive, the stream is simply opened again,
     * which is the cheap recovery for a connection that dropped. When the
     * player is gone (after an error, for example), the station is started
     * from scratch, so the station link is resolved again.</p>
     */
    public void reconnect() {
        if (currentStation == null) {
            return;
        }

        forceStopAudioWarning();

        if (radioPlayer != null && radioPlayer.isReconnectPossible()) {
            radioPlayer.reconnect();
            return;
        }

        // The player is gone, so the station has to be started from scratch.
        playCurrentStation(false);
    }

    /** Whether the current station can be opened again. */
    public boolean isReconnectPossible() {
        return currentStation != null;
    }

    public void pause(PauseReason pauseReason) {
        // The reason of the pause is the most important part of the log when
        // the playback does not behave, so it is always written.
        AppLog.i(TAG, "The playback is paused. Reason: " + pauseReason.toString());

        this.pauseReason = pauseReason;

        forceStopAudioWarning();

        if (archiveEpisode != null) {
            releaseWakeLockAndWifiLock();
            if (pauseReason != PauseReason.FOCUS_LOSS_TRANSIENT) {
                releaseAudioFocus();
            }
            if (archivePlayer != null) {
                archivePlayer.pause();
            }
            saveArchivePositionNow(false);
            updateArchiveNotificationAndSession();
            sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
            return;
        }

        if (pauseReason == PauseReason.METERED_CONNECTION) {
            lastMeteredConnectionWarningTime = System.currentTimeMillis();
        }

        releaseWakeLockAndWifiLock();

        // Pausing due to focus loss means that we can gain it again
        // so we should keep the focus and the wait for callback.
        if (pauseReason != PauseReason.FOCUS_LOSS_TRANSIENT) {
            releaseAudioFocus();
        }

        externalTiming.reset();
        if (pauseReason == PauseReason.FOCUS_LOSS_TRANSIENT) {
            // The focus can come back, so the player stays alive and the
            // playback continues at the same place. A pause that throws the
            // stream away would start the station at the live edge again.
            radioPlayer.pauseForFocusLoss();
        } else {
            radioPlayer.pause();
        }
        if (metadataDiscovery != null) metadataDiscovery.select(null, "disabled", "", false);
    }

    public void next() {
        if (archiveEpisode != null) {
            if (archiveMultiFile && archivePlayer != null
                    && archiveActiveTrackIndex + 1 < archiveTracks.size()) {
                seekArchiveTrackIndex(archiveActiveTrackIndex + 1);
            } else {
                seekArchiveShowBy(30_000L);
            }
            return;
        }
        if (currentStation == null) {
            return;
        }

        setMediaPlaybackState(PlaybackStateCompat.STATE_SKIPPING_TO_NEXT);
        DataRadioStation station = currentStation.queue.getNextById(currentStation.StationUuid);

        if (station != null) {
            if (radioPlayer.isPlaying()) {
                // Since we are using data at the moment user doesn't need any notifications about
                // metered connection because he already received them if there were any.
                playWithoutWarnings(station);
            } else {
                playAndWarnIfMetered(station);
            }
        }
    }

    public void previous() {
        if (archiveEpisode != null) {
            if (archiveMultiFile && archivePlayer != null && archiveActiveTrackIndex > 0) {
                seekArchiveTrackIndex(archiveActiveTrackIndex - 1);
            } else {
                seekArchiveShowBy(-30_000L);
            }
            return;
        }
        if (currentStation == null) {
            return;
        }

        DataRadioStation station = currentStation.queue.getPreviousById(currentStation.StationUuid);
        if (station != null) {
            if (radioPlayer.isPlaying()) {
                playWithoutWarnings(station);
            } else {
                playAndWarnIfMetered(station);
            }
        }
    }

    public void resume() {
        AppLog.i(TAG, "The playback continues. The reason of the pause was '" + pauseReason.toString() + "'.");

        forceStopAudioWarning();

        if (archiveEpisode != null) {
            this.pauseReason = PauseReason.NONE;
            int result = acquireAudioFocus();
            if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                enableMediaSession();
                acquireWakeLockAndWifiLock();
                if (archivePlayer != null) {
                    if (archivePlayer.getPlaybackState() == Player.STATE_ENDED) {
                        archivePlayer.seekTo(archiveMultiFile ? 0 : archiveOffsetMs);
                    }
                    archivePlayer.play();
                }
                handler.removeCallbacks(archiveTickRunnable);
                handler.post(archiveTickRunnable);
                updateArchiveNotificationAndSession();
                sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
            }
            return;
        }

        boolean bypassMeteredConnectionWarning = false;

        if (pauseReason == PauseReason.METERED_CONNECTION) {
            long now = System.currentTimeMillis();
            long delta = now - lastMeteredConnectionWarningTime;

            bypassMeteredConnectionWarning = delta < METERED_CONNECTION_WARNING_COOLDOWN && delta > 0;
        }

        if (metadataDiscovery != null) metadataDiscovery.select(null, "disabled", "", false);
        externalTiming.reset();
        embeddedMetadata = null;
        embeddedRawMetadata = null;
        discoveredTrack = null;
        latestBufferedMs = 0L;
        currentMetadata = null;
        this.pauseReason = PauseReason.NONE;
        this.lastMeteredConnectionWarningTime = 0;

        if (!radioPlayer.isPlaying()) {
            RadioDroidApp radioDroidApp = (RadioDroidApp) getApplication();
            DataRadioStation station = currentStation;

            if (currentStation == null) {
                HistoryManager historyManager = radioDroidApp.getHistoryManager();
                station = historyManager.getFirst();
            }

            if (station != null && radioPlayer.isStreamAlive()) {
                // The player is still alive, so the playback continues at the
                // same place. The stream was not thrown away, and the buffer
                // of the rewind is still there.
                AppLog.i(TAG, "The player is still alive, so the playback continues at the same place.");

                radioPlayer.resumeAfterFocusLoss();
                refreshDiscovery();
            } else if (station != null) {
                // The player was stopped when the playback was paused, so the
                // station has to be started from the beginning. The link of
                // the station is looked up again and the stream is buffered
                // again.
                AppLog.i(TAG, "The player is not running, so the station '" + station.Name
                        + "' is started from the beginning. The stream has to be buffered again.");

                if (bypassMeteredConnectionWarning) {
                    startMeteredConnectionListener();
                    acquireAudioFocus();

                    playWithoutWarnings(station);
                } else {
                    playAndWarnIfMetered(station);
                }

            }
        }
    }

    public void stop() {
        if (BuildConfig.DEBUG) AppLog.d(TAG, "stopping playback.");

        if (archiveEpisode != null) {
            stopArchivePlayback(true);
        }

        this.pauseReason = PauseReason.NONE;
        this.lastMeteredConnectionWarningTime = 0;
        this.notificationIsActive = false;

        clearArtwork();
        liveInfo = new StreamLiveInfo(null);
        streamInfo = null;

        // The track that was playing is over, so it is not scrobbled later.
        resetScrobblers();

        forceStopAudioWarning();

        releaseAudioFocus();
        disableMediaSession();
        radioPlayer.stop();
        releaseWakeLockAndWifiLock();
        clearTimer();

        stopForeground(true);

        stopMeteredConnectionListener();

        //sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
    }

    private void setMediaPlaybackState(int state) {
        if (mediaSession == null) {
            return;
        }

        long actions = PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                | PlaybackStateCompat.ACTION_STOP
                | PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID
                | PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH
                | PlaybackStateCompat.ACTION_PLAY_PAUSE;

        if (state == PlaybackStateCompat.STATE_BUFFERING || state == PlaybackStateCompat.STATE_PLAYING) {
            actions |= PlaybackStateCompat.ACTION_PAUSE;
        } else {
            actions |= PlaybackStateCompat.ACTION_PLAY;
        }

        PlaybackStateCompat.Builder playbackStateBuilder = new PlaybackStateCompat.Builder();
        playbackStateBuilder.setActions(actions);

        // Rewind feature: on Android 13+ the system media notification renders explicit
        // buttons from MediaSession *custom actions* (the standard ACTION_REWIND transport
        // bit is not shown as a button). Mirror the in-app single-toggle behaviour with one
        // action that swaps: -15s at the live edge, go-live when rewound.
        boolean rewindAvailable = radioPlayer != null
                && (radioPlayer.canSeekBackward() || radioPlayer.isBehindLive());
        if (rewindAvailable && (state == PlaybackStateCompat.STATE_PLAYING
                || state == PlaybackStateCompat.STATE_BUFFERING)) {
            boolean behindLive = radioPlayer.isBehindLive();
            if (behindLive) {
                playbackStateBuilder.addCustomAction(
                        new PlaybackStateCompat.CustomAction.Builder(
                                CUSTOM_ACTION_GO_LIVE,
                                getString(R.string.description_btn_go_live),
                                R.drawable.ic_skip_to_live_white_24dp).build());
            } else {
                playbackStateBuilder.addCustomAction(
                        new PlaybackStateCompat.CustomAction.Builder(
                                CUSTOM_ACTION_REWIND,
                                getString(R.string.description_btn_rewind),
                                R.drawable.ic_replay_15_white_24dp).build());
            }
        }

        if (state == PlaybackStateCompat.STATE_ERROR) {
            String error = "";

            PlayState currentPlayerState = radioPlayer.getPlayState();
            if ((currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle)
                    && pauseReason == PauseReason.METERED_CONNECTION) {
                error = itsContext.getResources().getString(R.string.notify_metered_connection);
            } else {
                try {
                    error = itsContext.getResources().getString(lastErrorFromPlayer);
                } catch (Resources.NotFoundException ex) {
                    AppLog.e(TAG, String.format("Unknown play error: %d", lastErrorFromPlayer), ex);
                }
            }

            playbackStateBuilder.setErrorMessage(PlaybackStateCompat.ERROR_CODE_ACTION_ABORTED, error);
        }

        if (archiveEpisode != null) {
            actions |= PlaybackStateCompat.ACTION_SEEK_TO;
            long pos = currentArchiveShowPositionMs();
            float speed = (state == PlaybackStateCompat.STATE_PLAYING) ? 1.0f : 0.0f;
            playbackStateBuilder.setActions(actions);
            playbackStateBuilder.setState(state, pos, speed);
            mediaSession.setPlaybackState(playbackStateBuilder.build());
            return;
        }

        playbackStateBuilder.setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f);
        mediaSession.setPlaybackState(playbackStateBuilder.build());
    }

    private void enableMediaSession() {
        if (!mediaSession.isActive()) {
            if (BuildConfig.DEBUG) AppLog.d(TAG, "enabling media session.");

            IntentFilter becomingNoisyFilter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            registerReceiverCompat(becomingNoisyReceiver, becomingNoisyFilter);

            mediaSession.setActive(true);

            setMediaPlaybackState(PlaybackStateCompat.STATE_NONE);
        }
    }

    private void disableMediaSession() {

        if (mediaSession.isActive()) {
            if (BuildConfig.DEBUG) AppLog.d(TAG, "disabling media session.");

            mediaSession.setActive(false);

            unregisterReceiver(becomingNoisyReceiver);
        }
    }

    /**
     * Registers a runtime broadcast receiver.
     *
     * <p>Since Android 14 (API 34) a context registered receiver has to declare
     * whether it is exported. The receivers of this service only listen to
     * protected system broadcasts, so they must not be exported. The
     * {@code RECEIVER_NOT_EXPORTED} flag only exists from Android 13 on, the
     * overload that takes the flags needs Android 8.
     */
    private void registerReceiverCompat(BroadcastReceiver receiver, IntentFilter filter) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            registerReceiver(receiver, filter, 0);
        } else {
            registerReceiver(receiver, filter);
        }
    }

    private int acquireAudioFocus() {
        if (BuildConfig.DEBUG) AppLog.d(TAG, "acquiring audio focus.");

        int result;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // The AudioFocusRequest API is the modern way to request the focus.
            // The attributes describe the content as media, so the system can
            // apply the right routing and ducking behaviour.
            if (audioFocusRequest == null) {
                audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        // The app handles the ducking itself, see afChangeListener.
                        .setWillPauseWhenDucked(false)
                        .setOnAudioFocusChangeListener(afChangeListener)
                        .build();
            }
            result = audioManager.requestAudioFocus(audioFocusRequest);
        } else {
            result = audioManager.requestAudioFocus(afChangeListener,
                    // Use the music stream.
                    AudioManager.STREAM_MUSIC,
                    // Request permanent focus.
                    AudioManager.AUDIOFOCUS_GAIN);
        }

        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            AppLog.e(TAG, "acquiring audio focus failed!");
            toastOnUi(R.string.error_grant_audiofocus);
        }

        return result;
    }

    private void releaseAudioFocus() {
        if (BuildConfig.DEBUG) AppLog.d(TAG, "releasing audio focus.");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest != null) {
                audioManager.abandonAudioFocusRequest(audioFocusRequest);
            }
        } else {
            audioManager.abandonAudioFocus(afChangeListener);
        }
    }

    void acquireWakeLockAndWifiLock() {
        if (BuildConfig.DEBUG) AppLog.d(TAG, "acquiring wake lock and wifi lock.");

        if (wakeLock == null) {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PlayerService:");
        }
        if (!wakeLock.isHeld()) {
            wakeLock.acquire();
        } else {
            if (BuildConfig.DEBUG) AppLog.d(TAG, "wake lock is already acquired.");
        }

        WifiManager wm = (WifiManager) itsContext.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            if (wifiLock == null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB_MR1) {
                    wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "PlayerService");
                } else {
                    wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL, "PlayerService");
                }
            }
            if (!wifiLock.isHeld()) {
                wifiLock.acquire();
            } else {
                if (BuildConfig.DEBUG) AppLog.d(TAG, "wifi lock is already acquired.");
            }
        } else {
            AppLog.e(TAG, "could not acquire wifi lock, WifiManager does not exist!");
        }
    }

    private void releaseWakeLockAndWifiLock() {
        if (BuildConfig.DEBUG) AppLog.d(TAG, "releasing wake lock and wifi lock.");

        if (wakeLock != null) {
            if (wakeLock.isHeld()) {
                wakeLock.release();
            }
            wakeLock = null;
        }

        if (wifiLock != null) {
            if (wifiLock.isHeld()) {
                wifiLock.release();
            }
            wifiLock = null;
        }
    }

    private void sendMessage(String theTitle, String theMessage, String theTicker) {
        Intent notificationIntent;
        ArchiveEpisode activeArchive = archiveEpisode;
        if (activeArchive != null) {
            notificationIntent = new Intent(itsContext, net.programmierecke.radiodroid2.archives.ui.ActivityArchiveShow.class);
            notificationIntent.putExtra(net.programmierecke.radiodroid2.archives.ui.ActivityArchiveShow.EXTRA_EPISODE,
                    ArchiveEpisodeJson.pack(activeArchive));
            notificationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        } else {
            notificationIntent = new Intent(itsContext, ActivityMain.class);
            if (currentStation != null) {
                notificationIntent.putExtra("stationid", currentStation.StationUuid);
            }
            notificationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }

        Intent stopIntent = new Intent(itsContext, PlayerService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent pendingIntentStop = PendingIntent.getService(itsContext, 0, stopIntent, pendingIntentFlag);


        Intent nextIntent = new Intent(itsContext, PlayerService.class);
        nextIntent.setAction(ACTION_SKIP_TO_NEXT);
        PendingIntent pendingIntentNext = PendingIntent.getService(itsContext, 0, nextIntent, pendingIntentFlag);

        Intent previousIntent = new Intent(itsContext, PlayerService.class);
        previousIntent.setAction(ACTION_SKIP_TO_PREVIOUS);
        PendingIntent pendingIntentPrevious = PendingIntent.getService(itsContext, 0, previousIntent, pendingIntentFlag);

        PlayState currentPlayerState = activeArchive != null ? getArchivePlayState() : radioPlayer.getPlayState();

        if ((currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle)
                && pauseReason == PauseReason.METERED_CONNECTION) {
            theMessage = itsContext.getResources().getString(R.string.notify_metered_connection);
        } else if (lastErrorFromPlayer != -1) {
            try {
                theMessage = itsContext.getResources().getString(lastErrorFromPlayer);
            } catch (Resources.NotFoundException ex) {
                AppLog.e(TAG, String.format("Unknown play error: %d", lastErrorFromPlayer), ex);
            }
        }

        PendingIntent contentIntent = PendingIntent.getActivity(itsContext, 0, notificationIntent, PendingIntent.FLAG_UPDATE_CURRENT | pendingIntentFlag);
        NotificationCompat.Builder notificationBuilder = new NotificationCompat.Builder(itsContext, NOTIFICATION_CHANNEL_ID)
                .setContentIntent(contentIntent)
                .setContentTitle(theTitle)
                .setContentText(theMessage)
                .setWhen(System.currentTimeMillis())
                .setTicker(theTicker)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setSmallIcon(R.drawable.ic_play_arrow_white_24dp)
                .setLargeIcon(playbackArtwork())
                .addAction(R.drawable.ic_stop_white_24dp, getString(R.string.action_stop), pendingIntentStop)
                .addAction(R.drawable.ic_skip_previous_24dp, getString(R.string.action_skip_to_previous), pendingIntentPrevious);

        // Action indices for the compact view. Actions so far: [0]stop, [1]previous.
        // Rewind (if shown), then play/pause, then next follow.
        int actionIndex = 2;

        // Rewind feature: show a -15s action when playing a non-HLS (progressive) stream,
        // which is where the time-shift buffer applies. We intentionally don't gate on the
        // buffer being non-empty (which flickers and needs a rebuild) — the buffer fills
        // within a second or two and seekBackward safely no-ops until then.
        boolean rewindAvailable = (currentPlayerState == PlayState.Playing) && !isHls;
        if (rewindAvailable) {
            Intent rewindIntent = new Intent(itsContext, PlayerService.class);
            rewindIntent.setAction(ACTION_REWIND);
            PendingIntent pendingIntentRewind = PendingIntent.getService(itsContext, 0, rewindIntent, pendingIntentFlag);
            notificationBuilder.addAction(R.drawable.ic_replay_15_white_24dp, getString(R.string.description_btn_rewind), pendingIntentRewind);
            actionIndex++;
        }

        int playPauseIndex = actionIndex;
        if (currentPlayerState == PlayState.Playing || currentPlayerState == PlayState.PrePlaying) {
            Intent pauseIntent = new Intent(itsContext, PlayerService.class);
            pauseIntent.setAction(ACTION_PAUSE);
            PendingIntent pendingIntentPause = PendingIntent.getService(itsContext, 0, pauseIntent, pendingIntentFlag);

            notificationBuilder.addAction(R.drawable.ic_pause_white_24dp, getString(R.string.action_pause), pendingIntentPause);
            notificationBuilder.setUsesChronometer(true)
                    .setOngoing(true);
        } else if (currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle) {
            Intent resumeIntent = new Intent(itsContext, PlayerService.class);
            resumeIntent.setAction(ACTION_RESUME);
            PendingIntent pendingIntentResume = PendingIntent.getService(itsContext, 0, resumeIntent, pendingIntentFlag);

            notificationBuilder.addAction(R.drawable.ic_play_arrow_white_24dp, getString(R.string.action_resume), pendingIntentResume);
            notificationBuilder.setUsesChronometer(false)
                    .setDeleteIntent(pendingIntentStop)
                    .setOngoing(false);
        }
        int nextIndex = playPauseIndex + 1;

        notificationBuilder.addAction(R.drawable.ic_skip_next_24dp, getString(R.string.action_skip_to_next), pendingIntentNext);

        // The reconnect action is added last, so it does not shift the
        // indices of the actions that are shown in the compact view.
        if (currentStation != null) {
            Intent reconnectIntent = new Intent(itsContext, PlayerService.class);
            reconnectIntent.setAction(ACTION_RECONNECT);
            PendingIntent pendingIntentReconnect = PendingIntent.getService(itsContext, 0, reconnectIntent, pendingIntentFlag);
            notificationBuilder.addAction(R.drawable.ic_refresh_white_24dp, getString(R.string.action_reconnect), pendingIntentReconnect);
        }

        notificationBuilder.setStyle(new MediaStyle()
                        .setMediaSession(mediaSession.getSessionToken())
                        .setShowActionsInCompactView(playPauseIndex - 1, playPauseIndex, nextIndex)
                        .setCancelButtonIntent(pendingIntentStop)
                        .setShowCancelButton(true));
        Notification notification = notificationBuilder.build();

        startForeground(NOTIFY_ID, notification);
        notificationIsActive = true;

        if (currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle) {
            stopForeground(false); // necessary to make notification dismissible
        }
    }

    private void toastOnUi(final int messageId) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(itsContext, itsContext.getResources().getString(messageId), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateNotification() {
        updateNotification(radioPlayer.getPlayState());
    }

    // Rewind feature: after a rewind/go-live (which take effect on the player thread), refresh
    // the media session state + notification so the -15s / go-live buttons reflect the new
    // behind-live state.
    private void refreshRewindControlsSoon() {
        handler.postDelayed(() -> {
            if (radioPlayer != null && radioPlayer.isPlaying()) {
                setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING);
                if (notificationIsActive) {
                    updateNotification();
                }
            }
        }, 300);
    }

    private void updateNotification(PlayState playState) {
        switch (playState) {
            case Idle:
                NotificationManagerCompat notificationManager = NotificationManagerCompat.from(this);
                notificationManager.cancel(NOTIFY_ID);

                setMediaPlaybackState(PlaybackStateCompat.STATE_NONE);
                break;
            case PrePlaying:
                sendMessage(currentStation.Name, itsContext.getResources().getString(R.string.notify_pre_play), itsContext.getResources().getString(R.string.notify_pre_play));

                setMediaPlaybackState(PlaybackStateCompat.STATE_BUFFERING);
                break;
            case Playing:
                // The notification shows the name of the song as the title and
                // the artist of the song as the text. The name of the station
                // is not mixed into the song, and the artist is not shown
                // twice.
                NormalizedTrackMetadata metadata = currentMetadata;
                // The notification shows the same song as the media session.
                // A name that was looked up and not heard in the audio is
                // not shown as the song that plays now, because it may
                // belong to another channel of the same station.
                boolean stationScrobblingAllowed =
                        StationMetadataConfig.scrobblingAllowed(stationMetadataConfig);
                if (metadata != null && (!metadata.mayPublishSongTags() || !stationScrobblingAllowed)) {
                    metadata = null;
                }
                final String title = metadata != null ? metadata.getDisplayTitle() : "";
                final String subtitle = metadata != null ? metadata.getDisplaySubtitle() : "";

                if (!title.isEmpty()) {
                    if (BuildConfig.DEBUG) AppLog.d(TAG, "update message:" + title);
                    sendMessage(title,
                            subtitle.isEmpty() ? currentStation.Name : subtitle,
                            title);
                } else {
                    sendMessage(currentStation.Name, itsContext.getResources().getString(R.string.notify_play), currentStation.Name);
                }

                if (mediaSession != null) {
                    // The metadata is built with the Media3 model and then
                    // handed to the session. The title and the artist are
                    // separate values, so that the scrobblers (for example
                    // Pano Scrobbler) receive the correct values. The artist
                    // stays empty when the station does not send one - the
                    // title must not be reported as the artist.
                    MediaMetadata metadataModel = MediaMetadataFactory.buildMediaMetadata(
                            metadata != null ? metadata : emptyMetadata(), stationScrobblingAllowed);
                    if (metadata != null && currentCover != null && !currentCover.album.isEmpty()
                            && MediaMetadataFactory.shouldUseArtworkAlbum(metadata.getAlbum(),
                            metadata.getStationName())) {
                        metadataModel = metadataModel.buildUpon().setAlbumTitle(currentCover.album).build();
                    }
                    Bitmap artwork = playbackArtwork();

                    boolean sessionChanged = sessionMetadataGate.changed(metadataModel.title,
                            metadataModel.artist, metadataModel.albumTitle, metadataModel.displayTitle,
                            metadataModel.subtitle, artwork);
                    if (sessionChanged) {
                        mediaSession.setMetadata(MediaMetadataFactory.toMediaMetadataCompat(
                                metadataModel, artwork));
                    }

                    if (sessionChanged && BuildConfig.DEBUG) {
                        AppLog.i(TAG, "MEDIASESSION title=" + metadataModel.title
                                + " artist=" + metadataModel.artist
                                + " album=" + metadataModel.albumTitle
                                + " displayTitle=" + metadataModel.displayTitle
                                + " subtitle=" + metadataModel.subtitle);
                    }
                }

                setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING);

                break;
            case Paused:
                sendMessage(currentStation.Name, itsContext.getResources().getString(R.string.notify_paused), currentStation.Name);

                if (lastErrorFromPlayer != -1) {
                    setMediaPlaybackState(PlaybackStateCompat.STATE_ERROR);
                } else {
                    setMediaPlaybackState(PlaybackStateCompat.STATE_PAUSED);
                }

                break;
        }
    }

    private void downloadRadioIcon() {
        final float px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 70, getResources().getDisplayMetrics());

        long generation = stationGeneration;
        radioIcon = defaultRadioIcon();
        if (!currentStation.hasIcon()) {
            updateNotification();
            return;
        }

        ImageLoader.loadStationIconForBrowser(this, currentStation.IconUrl, (int) px, Utils.useCircularIcons(itsContext), new ImageLoader.BitmapTarget() {
            @Override
            public void onBitmapLoaded(Bitmap bitmap) {
                if (generation != stationGeneration) return;
                final boolean useCircularIcons = Utils.useCircularIcons(itsContext);
                if (!useCircularIcons)
                    radioIcon = new BitmapDrawable(getResources(), bitmap);
                else {
                    // Icon is not circular with this code. So we need to create custom notification view and then use RoundedBitmapDrawable there
                    RoundedBitmapDrawable rb = RoundedBitmapDrawableFactory.create(getResources(), bitmap);
                    rb.setCircular(true);
                    radioIcon = new BitmapDrawable(getResources(), rb.getBitmap());
                }
                updateNotification();
            }

            @Override
            public void onBitmapFailed(Drawable errorDrawable) {
                // Handle failure if needed
            }

            @Override
            public void onPrepareLoad(Drawable placeHolderDrawable) {
                // No action needed
            }
        });
    }

    private void warnAboutMeteredConnection(PlayerType playerType) {
        // The idea is to play a warning and give user some time frame to press the play media button
        // again to resume the playback. However media buttons may not work as expected and think
        // that current state is "playing" and send us "pause" regardless of our attempt to set state
        // to "paused".
        // FIXME: Make media buttons send correct events considering the above.

        stopMeteredConnectionListener();

        pause(PauseReason.METERED_CONNECTION);

        handler.post(() -> {
            setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING);

            toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, 100);
            toneGenerator.startTone(ToneGenerator.TONE_SUP_RADIO_NOTAVAIL, AUDIO_WARNING_DURATION);
        });

        toneGeneratorStopRunnable = () -> {
            if (toneGenerator != null) {
                toneGenerator.stopTone();
                toneGenerator.release();
                toneGenerator = null;
            }
            toneGeneratorStopRunnable = null;

            setMediaPlaybackState(PlaybackStateCompat.STATE_ERROR);
        };

        handler.postDelayed(toneGeneratorStopRunnable, AUDIO_WARNING_DURATION);

        Intent broadcast = new Intent();
        broadcast.setAction(PLAYER_SERVICE_METERED_CONNECTION);
        broadcast.putExtra(PLAYER_SERVICE_METERED_CONNECTION_PLAYER_TYPE, (Parcelable) playerType);
        LocalBroadcastManager.getInstance(itsContext).sendBroadcast(broadcast);

        updateNotification(PlayState.Paused);
    }

    private void forceStopAudioWarning() {
        if (toneGenerator != null) {
            handler.removeCallbacks(toneGeneratorStopRunnable);
            toneGeneratorStopRunnable = null;

            handler.post(() -> {
                if (toneGenerator != null) {
                    toneGenerator.stopTone();
                    toneGenerator.release();
                    toneGenerator = null;
                }
            });
        }
    }

    private void startMeteredConnectionListener() {
        if (sharedPref.getBoolean(METERED_CONNECTION_WARNING_KEY, false)) {
            connectivityChecker.startListening(PlayerService.this, connectivityCallback);
        }
    }

    private void stopMeteredConnectionListener() {
        connectivityChecker.stopListening(PlayerService.this);
    }

    @Override
    public void onStateChanged(final PlayState state, final int audioSessionId) {
        // State changed can be called from the player's thread.

        handler.post(new Runnable() {
            @Override
            public void run() {
                lastErrorFromPlayer = -1;
                if (state != PlayState.Playing) {
                    cancelCustomLookup();
                    resetSrm();
                }
                else pollCustomMetadata();
                if (state != PlayState.Playing) { externalTiming.reset(); audioProgressAt = 0; }

                // The scrobbling counts only the time that the player really
                // played, so it has to know about every state.
                onScrobblePlaybackChanged(state == PlayState.Playing, System.currentTimeMillis());

                publishWidgetState();

                switch (state) {
                    case Paused:
                        break;
                    case Playing: {
                        enableMediaSession();

                        if (BuildConfig.DEBUG) {
                            AppLog.d(TAG, "Open audio effect control session, session id=" + audioSessionId);
                        }

                        lastPlayStartTime = System.currentTimeMillis();

                        Intent i = new Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
                        i.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId);
                        i.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
                        itsContext.sendBroadcast(i);
                        break;
                    }
                    default: {
                        if (state != PlayState.PrePlaying) {
                            disableMediaSession();
                        }

                        if (audioSessionId > 0) {
                            if (BuildConfig.DEBUG) {
                                AppLog.d(TAG, "Close audio effect control session, session id=" + audioSessionId);
                            }

                            Intent i = new Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
                            i.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId);
                            i.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
                            itsContext.sendBroadcast(i);
                        }

                        if (state == PlayState.Idle) {
                            stop();
                        }

                        break;
                    }
                }

                if (state != PlayState.Paused && state != PlayState.Idle) {
                    startMeteredConnectionListener();
                } else {
                    stopMeteredConnectionListener();
                }

                updateNotification(state);

                final Intent intent = new Intent();
                intent.setAction(PLAYER_SERVICE_STATE_CHANGE);
                intent.putExtra(PLAYER_SERVICE_STATE_EXTRA_KEY, (Parcelable) state);
                LocalBroadcastManager.getInstance(itsContext).sendBroadcast(intent);
            }
        });
    }

    @Override
    public void onPlayerWarning(int messageId) {
        onPlayerError(messageId);
    }

    @Override
    public void onPlayerError(int messageId) {
        handler.post(() -> {
            PlayerService.this.lastErrorFromPlayer = messageId;

            toastOnUi(messageId);
            updateNotification();
        });
    }

    @Override
    public void onBufferedTimeUpdate(long bufferedMs) {
        latestBufferedMs = Math.max(0L, bufferedMs);
    }

    @Override
    public void foundShoutcastStream(ShoutcastInfo info, boolean isHls) {
        if (android.os.Looper.myLooper() != handler.getLooper()) {
            long token = stationGeneration;
            handler.post(() -> {
                if (token == stationGeneration) foundShoutcastStream(info, isHls);
            });
            return;
        }
        Object[] fields = info == null ? new Object[] {null} : new Object[] {
                info.metadataOffset, info.bitrate, info.audioInfo, info.audioDesc, info.audioGenre,
                info.audioName, info.audioHomePage, info.serverName, info.serverPublic,
                info.channels, info.sampleRate};
        if (!streamInfoGate.changed(isHls, fields)) return;
        this.streamInfo = info;
        this.isHls = isHls;
        if (info != null) {
//            if (info.audioName != null) {
//                if (!info.audioName.trim().equals("")) {
//                    currentStationName = info.audioName.trim();
//                }
//            }

            if (BuildConfig.DEBUG) {
                AppLog.d(TAG, "Metadata offset:" + info.metadataOffset);
                AppLog.d(TAG, "Bitrate:" + info.bitrate);
                AppLog.d(TAG, "Name:" + info.audioName);
                AppLog.d(TAG, "Hls:" + isHls);
                AppLog.d(TAG, "Server:" + info.serverName);
                AppLog.d(TAG, "AudioInfo:" + info.audioInfo);
            }
        }
        sendBroadCast(PLAYER_SERVICE_META_UPDATE);

        // Rewind feature: now that we know whether the stream is HLS, refresh the media
        // session state (Android 13+ renders the notification's media buttons from the
        // PlaybackState actions) and the notification, so the -15s button appears for
        // non-HLS streams or stays hidden for HLS.
        if (notificationIsActive) {
            if (radioPlayer != null && radioPlayer.isPlaying()) {
                setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING);
            }
            updateNotification();
        }
    }

    private boolean audioTimingActive() {
        return radioPlayer != null && ExternalTimingVerifier.audioTimingActive(
                radioPlayer.getPlayState() == PlayState.Playing, radioPlayer.isBehindLive(),
                audioProgressAt, System.currentTimeMillis());
    }

    /**
     * Whether live stream audio is the audio the listener hears. Renderer
     * progress reporting is deliberately not part of this test: several live
     * streams report position -1 even while their tags and audio are live.
     */
    private boolean liveStreamAudioActive() {
        return radioPlayer != null && radioPlayer.getPlayState() == PlayState.Playing
                && !radioPlayer.isBehindLive();
    }

    @Override public void onAudioPositionAdvancing(long observedAtMillis) {
        long token = stationGeneration;
        handler.post(() -> {
            if (token != stationGeneration) return;
            audioProgressAt = observedAtMillis;
            if (audioTimingActive() && embeddedMetadata != null
                    && ExternalTimingVerifier.pendingTagIsRecent(embeddedMetadata.getTimestamp(), System.currentTimeMillis())) {
                externalTiming.observeAudio(embeddedMetadata, System.currentTimeMillis());
            }
        });
    }

    /**
     * The stream named a song at this place in the audio.
     *
     * <p>The name and the place are the evidence of the audio that an outside
     * service can be lined up with. The name is normalised the same way as
     * every other name of a song, so that the two sides of the comparison
     * speak the same language.</p>
     */
    @Override public void onStreamQualityVerified(@NonNull net.programmierecke.radiodroid2.station.StreamQuality quality) {
        long token = stationGeneration;
        handler.post(() -> {
            if (token != stationGeneration) return;
            DataRadioStation station = currentStation;
            if (station != null && station.StationUuid != null && !station.StationUuid.isEmpty()) {
                net.programmierecke.radiodroid2.station.StreamQuality.rememberVerified(station.StationUuid, quality);
            }
            sendBroadCast(PLAYER_SERVICE_META_UPDATE);
        });
    }

    @Override public void onStreamSongAnnounced(String rawTitle, long positionMillis) {
        long token = stationGeneration;
        handler.post(() -> {
            if (token != stationGeneration || !channelMetadataAllowed()) return;
            DataRadioStation station = currentStation;
            NormalizedTrackMetadata song = TrackMetadataNormalizer.normalize(
                    new NormalizedTrackMetadata.Builder()
                            .stationId(station == null ? "" : station.StationUuid)
                            .stationName(station == null ? "" : station.Name)
                            .rawTitle(rawTitle)
                            .rawArtist("")
                            .album(station == null ? "" : station.Name)
                            .source(MetadataSource.STREAM)
                            .timestamp(System.currentTimeMillis())
                            .separators(Utils.getMetadataSeparators(itsContext)));
            if (!song.hasSong()) {
                return;
            }
            externalTiming.observeAnnouncement(song.getSongArtist(), song.getSongTitle(),
                    positionMillis, System.currentTimeMillis());
            AppLog.i(TAG, "The stream named a song. corroborated=" + externalTiming.corroborations()
                    + " title=" + song.getDisplayTitle());
            showBestTrack();
        });
    }

    @Override
    public void foundLiveStreamInfo(final StreamLiveInfo liveInfo) {
        if (android.os.Looper.myLooper() != handler.getLooper()) {
            long token = stationGeneration;
            handler.post(() -> {
                if (token == stationGeneration) foundLiveStreamInfo(liveInfo);
            });
            return;
        }
        if (!channelMetadataAllowed()) return;
        NormalizedTrackMetadata metadata = normalizeMetadata(liveInfo, sourceOfStreamInfo(liveInfo));
        if (liveStreamAudioActive()) {
            // Native stream tags are evidence by themselves. They must not be
            // thrown away when ExoPlayer merely stops reporting position
            // progress for a few seconds; doing that is what makes a proven
            // station-owned title flip back to the ambiguous stream text.
            externalTiming.observeAudio(metadata, System.currentTimeMillis());
        }
        embeddedMetadata = metadata;
        embeddedRawMetadata = liveInfo.getRawMetadata();
        refreshDiscovery();
        showBestTrack();
    }

    private BitmapDrawable defaultRadioIcon() {
        Drawable icon = androidx.appcompat.content.res.AppCompatResources.getDrawable(
                this, R.drawable.artwork_radio_fallback);
        Bitmap bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        if (icon != null) {
            icon.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
            icon.draw(new android.graphics.Canvas(bitmap));
        }
        return new BitmapDrawable(getResources(), bitmap);
    }

    private Bitmap playbackArtwork() {
        return coverBitmap == null ? radioIcon.getBitmap() : coverBitmap;
    }

    private void clearArtwork() {
        artworkGeneration++;
        artworkHistoryId = 0;
        currentCover = null;
        coverBitmap = null;
        if (artworkLookup != null) artworkLookup.cancel(true);
        if (artworkTarget != null) Glide.with(this).clear(artworkTarget);
        artworkTarget = null;
    }

    private boolean isSaveDataArtworkEnabled() {
        return AppPreferences.of(this).getBoolean("settings_save_data_artwork", false);
    }

    private void findArtwork(NormalizedTrackMetadata metadata, long generation, boolean lastFm) {
        if (metadata.getSongArtist().isEmpty() || metadata.getSongTitle().isEmpty()) return;
        String album = metadata.getAlbum().equals(metadata.getStationName()) ? "" : metadata.getAlbum();
        String apiKey = LfmSettings.getApiKey(this);
        boolean allowExternal = !isSaveDataArtworkEnabled();
        TrackMetadataSearcher searcher = ((RadioDroidApp) getApplication()).getTrackMetadataSearcher();
        artworkLookup = artworkExecutor.submit(() -> {
            TrackMetadataSearcher.Cover cover = searcher.findBestCover(metadata.getSongArtist(),
                    metadata.getSongTitle(), album, apiKey, lastFm, allowExternal);
            handler.post(() -> {
                if (generation != artworkGeneration) return;
                if (cover != null && !cover.url.isEmpty()) {
                    decodeArtwork(cover, generation, () -> {});
                }
            });
        });
    }

    private String discoveredArtwork(NormalizedTrackMetadata metadata) {
        if (metadata.getSource() != MetadataSource.DISCOVERY || discoveredTrack == null
                || !TrackArtworkIdentity.sameSong(metadata.getSongTitle(), metadata.getSongArtist(),
                        discoveredTrack.title, discoveredTrack.artist)) return "";
        String url = discoveredTrack.artworkUrl;
        if (url.matches("https://coverartarchive\\.org/(?:release-group/[0-9a-f-]{36}/front-500"
                + "|release/[0-9a-f-]{36}/[0-9]+-500\\.jpg)")) return url;
        return StationArtworkUrl.fromFeed(url);
    }

    private void decodeArtwork(TrackMetadataSearcher.Cover cover, long generation, Runnable fallback) {
        Long retryAt = failedArtwork.get(cover.url);
        if (retryAt != null && android.os.SystemClock.elapsedRealtime() < retryAt) {
            fallback.run();
            return;
        }
        artworkTarget = new CustomTarget<Bitmap>(384, 384) {
            @Override
            public void onResourceReady(@NonNull Bitmap bitmap, @Nullable Transition<? super Bitmap> transition) {
                if (generation != artworkGeneration) return;
                currentCover = cover;
                coverBitmap = bitmap;
                liveInfo.setArtwork(cover.url, cover.album);
                if (lfmScrobbler != null) lfmScrobbler.setAlbum(cover.album);
                if (listenBrainzScrobbler != null) listenBrainzScrobbler.setAlbum(cover.album);
                if (artworkHistoryId != 0) trackHistoryRepository.setTrackArtUrl(artworkHistoryId, cover.url);
                sendBroadCast(PLAYER_SERVICE_META_UPDATE);
                updateNotification();
            }

            @Override
            public void onLoadFailed(@Nullable Drawable errorDrawable) {
                if (generation != artworkGeneration) return;
                failedArtwork.put(cover.url, android.os.SystemClock.elapsedRealtime() + 120_000L);
                fallback.run();
            }

            @Override
            public void onLoadCleared(@Nullable Drawable placeholder) {
            }
        };
        com.bumptech.glide.RequestBuilder<Bitmap> request = Glide.with(this).asBitmap()
                .load(StationArtworkUrl.model(cover.url))
                .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.DATA)
                .fitCenter();
        if (isSaveDataArtworkEnabled()) {
            request = request.onlyRetrieveFromCache(true);
        }
        request.into(artworkTarget);
    }

    /** Single publication path: repeated tags do not trigger artwork, session, history or log work. */
    private void acceptMetadata(NormalizedTrackMetadata metadata, Map<String, String> raw) {
        if (!channelMetadataAllowed()
                && !(stationMetadataConfig.mode == StationMetadataConfig.Mode.CUSTOM
                     && metadata.getSource() == MetadataSource.CUSTOM_URL)
                && !(stationMetadataConfig.mode == StationMetadataConfig.Mode.SRM_ONLY
                     && metadata.getSource() == MetadataSource.SRM
                     && metadata.mayPublishSongTags())) return;
        NormalizedTrackMetadata previous = currentMetadata;
        this.liveInfo = StreamLiveInfo.fromNormalized(raw, metadata);
        applyHintToLiveInfo();
        this.currentMetadata = metadata;
        // The tags of a stream repeat themselves every few seconds, so the
        // scrobbler only hears about a song when it really is a new song.
        boolean eligibleEvent = metadata.shouldRecordEvent(radioPlayer.getPlayState() == PlayState.Playing);
        boolean isNewEvent = eligibleEvent && trackEventTracker.isNewEvent(metadata);

        boolean trackChanged = previous == null
                || !previous.getSongTitle().equals(metadata.getSongTitle())
                || !previous.getSongArtist().equals(metadata.getSongArtist())
                || !previous.getAlbum().equals(metadata.getAlbum())
                || previous.getSource() != metadata.getSource()
                || previous.getFreshness() != metadata.getFreshness();
        if (isNewEvent || trackChanged) logMetadataDecision(metadata.getSource().isExternalService()
                ? MetadataProvider.nameOf(metadata.getSource()) : "stream", metadata,
                metadata.getEventStamp());

        // Artwork belongs to the song, not to the provenance of one metadata
        // record. A source, freshness, proof or album refinement must not
        // throw away a valid cover for the same artist and title; doing so is
        // what makes a correct cover fall back to the station logo in the
        // middle of one uninterrupted song.
        boolean artworkSongChanged = !TrackArtworkIdentity.sameSong(previous, metadata);
        if ((trackChanged || isNewEvent) && artworkSongChanged) clearArtwork();
        if (currentCover != null) this.liveInfo.setArtwork(currentCover.url, currentCover.album);

        if (trackChanged || isNewEvent) {
            if (!eligibleEvent) {
                trackEventTracker.reset();
                resetScrobblers();
            }
            sendBroadCast(PLAYER_SERVICE_META_UPDATE);
            updateNotification();
        }

        if (isNewEvent && !metadata.getSongTitle().isEmpty()) {
            // The scrobbler needs to know about every new track, even when
            // the title is the same but the artist changed.
            if (lfmScrobbler != null || listenBrainzScrobbler != null) {
                long now = System.currentTimeMillis();
                String album = metadata.getAlbum().equals(metadata.getStationName()) ? "" : metadata.getAlbum();
                onScrobbleTrackChanged(metadata, album, now);
            }

            Calendar calendar = Calendar.getInstance();
            Date currentTime = calendar.getTime();

            final DataRadioStation eventStation = currentStation;
            if (eventStation == null) return;
            long artworkToken = artworkGeneration;
            boolean needArtwork = artworkSongChanged || currentCover == null;
            if (needArtwork) {
                if (metadata == customTrack && !customTrackArtwork.isEmpty()
                        && !metadata.getSongArtist().isEmpty()) {
                    decodeArtwork(new TrackMetadataSearcher.Cover(metadata.getAlbum(), customTrackArtwork),
                            artworkToken, () -> findArtwork(metadata, artworkToken, false));
                } else {
                    String stationCover = discoveredArtwork(metadata);
                    if (stationCover.isEmpty()) {
                        findArtwork(metadata, artworkToken, false);
                    } else {
                        decodeArtwork(new TrackMetadataSearcher.Cover(discoveredTrack.album, stationCover),
                                artworkToken, () -> findArtwork(metadata, artworkToken, false));
                    }
                }
            }
            trackHistoryRepository.getLastInsertedHistoryItem((trackHistoryEntry, dao) -> {
                long historyId;
                boolean distinctBroadcast = previous != null && previous.getEventStamp() > 0
                        && metadata.getEventStamp() > 0 && previous.getEventStamp() != metadata.getEventStamp();
                if (!distinctBroadcast && trackHistoryEntry != null
                        && trackHistoryEntry.title.equals(metadata.getSongTitle())
                        && java.util.Objects.equals(trackHistoryEntry.artist, metadata.getSongArtist())
                        && java.util.Objects.equals(trackHistoryEntry.stationUuid, metadata.getStationId())) {
                    // Prevent from generating several same entries when rapidly doing pause and resume.
                    trackHistoryEntry.endTime = new Date(0);
                    dao.update(trackHistoryEntry);
                    historyId = trackHistoryEntry.uid;
                } else {
                    dao.setCurrentPlayingTrackEndTime(currentTime);

                    TrackHistoryEntry newTrackHistoryEntry = new TrackHistoryEntry();
                    newTrackHistoryEntry.stationUuid = eventStation.StationUuid;
                    newTrackHistoryEntry.artist = metadata.getSongArtist();
                    newTrackHistoryEntry.title = metadata.getSongTitle();
                    newTrackHistoryEntry.track = metadata.getSongTitle();
                    newTrackHistoryEntry.stationIconUrl = eventStation.IconUrl;
                    newTrackHistoryEntry.startTime = currentTime;
                    newTrackHistoryEntry.endTime = new Date(0);

                    historyId = trackHistoryRepository.insertOnQueryExecutor(newTrackHistoryEntry, dao);
                }
                handler.post(() -> {
                    if (artworkToken != artworkGeneration) return;
                    artworkHistoryId = historyId;
                    if (currentCover != null) trackHistoryRepository.setTrackArtUrl(historyId, currentCover.url);
                });
            });
        }
    }

    /**
     * Turns the text of the station into the name of the song, the name of the
     * artist and the information about the concert.
     *
     * @param info   the information that the stream sent
     * @param source where the information came from
     */
    @NonNull
    private NormalizedTrackMetadata normalizeMetadata(@NonNull StreamLiveInfo info,
                                                      @NonNull MetadataSource source) {
        DataRadioStation station = currentStation;
        String stationName = station == null ? "" : station.Name;
        String stationId = station == null ? "" : station.StationUuid;

        Map<String, String> rawTags = info.getRawMetadata();
        String taggedAlbum = rawTags == null ? null : rawTags.get(
                net.programmierecke.radiodroid2.station.live.metadata.Id3MetadataParser.KEY_ALBUM);
        String rawTitle = info.getRawTitle();
        String rawArtist = info.getRawArtist();
        if (stationMetadataConfig != null && stationMetadataConfig.hasSimpleTrackRule()) {
            net.programmierecke.radiodroid2.station.live.metadata.custom.TrackFormatRule.Parsed parsed =
                    net.programmierecke.radiodroid2.station.live.metadata.custom.TrackFormatRule.apply(
                            stationMetadataConfig.trackFormat,
                            stationMetadataConfig.trackSeparator,
                            stationMetadataConfig.stripText,
                            rawTitle,
                            rawArtist);
            if (parsed != null) {
                rawTitle = parsed.title;
                rawArtist = parsed.artist;
            }
        }
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId(stationId)
                .stationName(stationName)
                .rawTitle(rawTitle)
                .rawArtist(rawArtist)
                .album(taggedAlbum == null ? stationName : taggedAlbum)
                .source(source)
                .timestamp(System.currentTimeMillis())
                .separators(Utils.getMetadataSeparators(itsContext))
                .xmPlaylistChannelId(station == null ? "" : station.XmPlaylistChannelId)
                .channelNumber(station == null ? "" : station.XmPlaylistChannelNumber)
                .freshness(freshnessOfSource(source)));
    }

    /**
     * Where the information of the stream came from.
     *
     * <p>The tags of an HLS stream carry the artist in a field of its own, so
     * the app knows that it is the artist of the song. The title of an ICY
     * stream is one text, and the app has to split it.</p>
     *
     * @param info the information that the stream sent
     * @return where the information came from
     */
    @NonNull
    private static MetadataSource sourceOfStreamInfo(@NonNull StreamLiveInfo info) {
        if (info.getSource() == MetadataSource.STREAM_ID3) {
            return MetadataSource.STREAM_ID3;
        }
        return MetadataSource.STREAM;
    }

    /**
     * How sure the app is that the track is the track that plays now, when
     * the track comes from the stream itself.
     *
     * <p>The tags of a stream come out of the audio that plays, so they
     * describe the audio that plays right now. Everything else is a name that
     * the app looked up, and that is not the same thing.</p>
     *
     * @param source where the information came from
     * @return how sure the app is
     */
    @NonNull
    private static TrackFreshness freshnessOfSource(@NonNull MetadataSource source) {
        if (source == MetadataSource.STREAM || source == MetadataSource.STREAM_ID3) {
            return TrackFreshness.VERIFIED;
        }
        return TrackFreshness.UNKNOWN;
    }

    /**
     * The metadata that is used when nothing is known about the song. The
     * name of the station is then the only thing that can be shown.
     */
    @NonNull
    private NormalizedTrackMetadata emptyMetadata() {
        DataRadioStation station = currentStation;
        return TrackMetadataNormalizer.normalize(new NormalizedTrackMetadata.Builder()
                .stationId(station == null ? "" : station.StationUuid)
                .stationName(station == null ? "" : station.Name)
                .album(station == null ? "" : station.Name)
                .source(MetadataSource.STATION_FALLBACK)
                .timestamp(System.currentTimeMillis())
                .separators(Utils.getMetadataSeparators(itsContext)));
    }

    // ---- Central Archive Playback Implementation ----

    private void playArchiveFromJson(@Nullable String episodeJson, final long requestedResumeMs) {
        final ArchiveEpisode episode = ArchiveEpisodeJson.unpack(episodeJson);
        if (episode == null || !episode.hasPlayableAudio()) {
            AppLog.w(TAG, "playArchiveFromJson: invalid or non-playable episode");
            return;
        }
        handler.post(() -> startArchivePlayback(episode, requestedResumeMs));
    }

    private void startArchivePlayback(@NonNull final ArchiveEpisode episode, final long requestedResumeMs) {
        final long gen = ++archiveGeneration;
        // Stop any previous archive (saving its position first) and any live radio.
        if (archiveEpisode != null) {
            saveArchivePositionNow(false);
            handler.removeCallbacks(archiveTickRunnable);
            if (archivePlayer != null) {
                archivePlayer.stop();
                archivePlayer.clearMediaItems();
            }
        }
        if (radioPlayer != null && (radioPlayer.isPlaying() || radioPlayer.isStreamAlive())) {
            radioPlayer.stop();
        }
        if (metadataDiscovery != null) {
            metadataDiscovery.select(null, "disabled", "", false);
        }
        resetScrobblers();
        clearArtwork();
        liveInfo = new StreamLiveInfo(null);
        streamInfo = null;
        this.pauseReason = PauseReason.NONE;

        archiveEpisode = episode;
        archiveTracks.clear();
        archiveTracksJsonCache = "[]";
        archiveOffsetMs = Math.max(0L, episode.offsetSeconds) * 1000L;
        archiveMultiFile = false;
        archiveActiveTrackIndex = -1;
        archiveActiveTrack = null;
        archiveLastSavedAtMs = System.currentTimeMillis();
        archivePreparing = true;

        int focusResult = acquireAudioFocus();
        if (focusResult != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            AppLog.w(TAG, "Archive playback could not acquire audio focus.");
            archivePreparing = false;
        archiveIsPlayingCache = false;
        archivePlayStateCache = PlayState.Idle;
        archiveShowPositionMsCache = 0L;
        archiveShowDurationMsCache = 0L;
            return;
        }
        enableMediaSession();
        acquireWakeLockAndWifiLock();
        loadArchiveArtwork(episode.artworkUrl, gen);
        updateArchiveNotificationAndSession();
        sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
        sendBroadCast(PLAYER_SERVICE_META_UPDATE);

        final RadioDroidApp app = (RadioDroidApp) getApplication();
        final ArchiveShowRepository repo = app.getArchiveShowRepository();
        final okhttp3.OkHttpClient http = app.getHttpClient();

        archiveExecutor.execute(() -> {
            long effectiveResumeMs = requestedResumeMs;
            if (effectiveResumeMs < 0L) {
                ArchiveShow saved = repo.bySavedId(episode.savedId());
                if (saved != null && !saved.played && saved.lastPositionMs > 0L) {
                    effectiveResumeMs = saved.lastPositionMs;
                } else {
                    effectiveResumeMs = 0L;
                }
            }
            repo.opened(episode, effectiveResumeMs);

            String resolvedUrl = episode.audioUrl;
            long resolvedOffsetSec = episode.offsetSeconds;
            java.util.List<ArchiveTrack> loadedTracks = new java.util.ArrayList<>();

            if (episode.source == ArchiveSource.WFMU) {
                WfmuClient wfmu = new WfmuClient(http);
                WfmuClient.Outcome<WfmuHtml.ResolvedAudio> resolved = wfmu.resolveArchiveAudio(episode.audioUrl);
                if (resolved.successful && resolved.value != null) {
                    resolvedUrl = resolved.value.audioUrl;
                    resolvedOffsetSec = resolved.value.offsetSeconds;
                }
                String showId = episode.id.contains("@")
                        ? episode.id.substring(0, episode.id.indexOf('@')) : episode.id;
                WfmuClient.Outcome<WfmuHtml.Playlist> pl = wfmu.playlist(showId);
                if (pl.successful && pl.value != null) {
                    loadedTracks.addAll(pl.value.tracks);
                }
            } else if (episode.source == ArchiveSource.KEXP) {
                KexpArchiveClient kexp = new KexpArchiveClient(http);
                long hourMs = episode.broadcastDateMs;
                long chunkStartMs = episode.broadcastDateMs - episode.offsetSeconds * 1000L;
                KexpArchiveClient.Outcome<java.util.List<ArchiveTrack>> plays =
                        kexp.playsBetween(hourMs, hourMs + 3_600_000L, chunkStartMs);
                if (plays.successful && plays.value != null) {
                    // KEXP plays have file-relative offsets; convert to show-relative offsets
                    // by subtracting episode.offsetSeconds so 0:00 is the start of the hour.
                    for (ArchiveTrack t : plays.value) {
                        Long relOffset = t.offsetSeconds != null
                                ? Math.max(0L, t.offsetSeconds - episode.offsetSeconds) : null;
                        loadedTracks.add(new ArchiveTrack(relOffset, t.artist, t.title,
                                t.album, t.label, t.year, t.artworkUrl, t.audioUrl, t.durationSeconds));
                    }
                }
            } else if (episode.source == ArchiveSource.KOOP) {
                KoopArchiveClient koop = new KoopArchiveClient(http);
                ArchiveHttp.Outcome<String> auth = koop.authorizedPlaybackUrl(episode.audioUrl);
                if (auth.successful && auth.value != null) {
                    resolvedUrl = auth.value;
                }
                long audioStartMs = episode.broadcastDateMs - episode.offsetSeconds * 1000L;
                ArchiveHttp.Outcome<java.util.List<ArchiveTrack>> kt = koop.tracks(episode.id, audioStartMs);
                if (kt.successful && kt.value != null) {
                    loadedTracks.addAll(kt.value);
                }
            } else if (episode.source == ArchiveSource.INTERNET_ARCHIVE) {
                InternetArchiveClient ia = new InternetArchiveClient(http);
                InternetArchiveClient.Outcome<InternetArchiveJson.ItemWithTracks> item =
                        ia.itemWithTracks(episode.id, episode.station);
                if (item.successful && item.value != null) {
                    resolvedUrl = item.value.episode.audioUrl;
                    loadedTracks.addAll(item.value.tracks);
                }
            }

            final String finalUrl = resolvedUrl;
            final long finalOffsetMs = Math.max(0L, resolvedOffsetSec) * 1000L;
            final long finalResumeMs = Math.max(0L, effectiveResumeMs);
            final java.util.List<ArchiveTrack> finalTracks = loadedTracks;

            handler.post(() -> {
                if (gen != archiveGeneration || archiveEpisode == null) {
                    return;
                }
                archiveOffsetMs = finalOffsetMs;
                archiveTracks.clear();
                archiveTracks.addAll(finalTracks);
                archiveTracksJsonCache = ArchiveTrackJson.pack(archiveTracks);
                archiveMultiFile = false;
                for (ArchiveTrack t : archiveTracks) {
                    if (t.hasAudioUrl()) {
                        archiveMultiFile = true;
                        break;
                    }
                }
                if (finalUrl == null || finalUrl.isEmpty()) {
                    archivePreparing = false;
                archiveIsPlayingCache = false;
                archivePlayStateCache = PlayState.Idle;
                archiveShowPositionMsCache = 0L;
                archiveShowDurationMsCache = 0L;
                    updateArchiveNotificationAndSession();
                    sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
                    return;
                }
                ensureArchivePlayer();
                if (archiveMultiFile) {
                    java.util.List<MediaItem> items = new java.util.ArrayList<>(archiveTracks.size());
                    for (ArchiveTrack t : archiveTracks) {
                        String u = t.hasAudioUrl() ? t.audioUrl : finalUrl;
                        items.add(MediaItem.fromUri(android.net.Uri.parse(u)));
                    }
                    archivePlayer.setMediaItems(items);
                } else {
                    archivePlayer.setMediaItem(MediaItem.fromUri(android.net.Uri.parse(finalUrl)));
                }
                archivePlayer.prepare();
                long startFileMs = archiveMultiFile ? finalResumeMs : (archiveOffsetMs + finalResumeMs);
                if (startFileMs > 0L) {
                    archivePlayer.seekTo(startFileMs);
                }
                archivePlayer.play();
                archivePreparing = false;
                archiveIsPlayingCache = false;
                archivePlayStateCache = PlayState.Idle;
                archiveShowPositionMsCache = 0L;
                archiveShowDurationMsCache = 0L;
                AppLog.i(TAG, "DIAG what=archive_service_play source=" + episode.source.key
                        + " id=" + episode.savedId()
                        + " offsetMs=" + archiveOffsetMs
                        + " resumeMs=" + finalResumeMs
                        + " tracks=" + archiveTracks.size());
                handler.removeCallbacks(archiveTickRunnable);
                handler.post(archiveTickRunnable);
                updateArchiveNotificationAndSession();
                sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
                sendBroadCast(PLAYER_SERVICE_META_UPDATE);
            });
        });
    }

    private void ensureArchivePlayer() {
        if (archivePlayer != null) {
            return;
        }
        archivePlayer = new ExoPlayer.Builder(this).build();
        archivePlayer.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (archiveEpisode == null) return;
                updateArchivePlaybackProgress(true);
                updateArchiveNotificationAndSession();
                sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (archiveEpisode == null) return;
                if (state == Player.STATE_ENDED) {
                    saveArchivePositionNow(true);
                    releaseWakeLockAndWifiLock();
                    updateArchiveNotificationAndSession();
                    sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
                } else if (state == Player.STATE_READY) {
                    updateArchivePlaybackProgress(true);
                    updateArchiveNotificationAndSession();
                    sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
                }
            }

            @Override
            public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
                if (archiveEpisode == null) return;
                updateArchivePlaybackProgress(true);
            }
        });
    }

    private void stopArchivePlayback(boolean savePosition) {
        archiveGeneration++;
        handler.removeCallbacks(archiveTickRunnable);
        if (savePosition && archiveEpisode != null) {
            saveArchivePositionNow(false);
        }
        archiveEpisode = null;
        archiveTracks.clear();
        archiveTracksJsonCache = "[]";
        archiveOffsetMs = 0L;
        archiveMultiFile = false;
        archiveActiveTrackIndex = -1;
        archiveActiveTrack = null;
        archivePreparing = false;
        archiveIsPlayingCache = false;
        archivePlayStateCache = PlayState.Idle;
        archiveShowPositionMsCache = 0L;
        archiveShowDurationMsCache = 0L;
        if (archivePlayer != null) {
            archivePlayer.stop();
            archivePlayer.clearMediaItems();
        }
        sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
        sendBroadCast(PLAYER_SERVICE_META_UPDATE);
    }

    private void releaseArchivePlayer() {
        handler.removeCallbacks(archiveTickRunnable);
        if (archivePlayer != null) {
            archivePlayer.release();
            archivePlayer = null;
        }
    }

    private void seekArchiveShow(final long showPositionMs) {
        handler.post(() -> {
            if (archiveEpisode == null || archivePlayer == null) return;
            long clampedShow = Math.max(0L, showPositionMs);
            long targetFileMs = archiveMultiFile ? clampedShow : (archiveOffsetMs + clampedShow);
            long fileDur = archivePlayer.getDuration();
            if (fileDur > 0L) {
                targetFileMs = Math.min(targetFileMs, fileDur);
            }
            archivePlayer.seekTo(targetFileMs);
            updateArchivePlaybackProgress(true);
            saveArchivePositionNow(false);
            updateArchiveNotificationAndSession();
            sendBroadCast(PLAYER_SERVICE_META_UPDATE);
        });
    }

    private void seekArchiveShowBy(final long deltaMs) {
        handler.post(() -> {
            if (archiveEpisode == null || archivePlayer == null) return;
            long currentShow = currentArchiveShowPositionMs();
            seekArchiveShow(Math.max(0L, currentShow + deltaMs));
        });
    }

    private void seekArchiveTrackIndex(final int index) {
        handler.post(() -> {
            if (archiveEpisode == null || archivePlayer == null) return;
            if (index < 0 || index >= archiveTracks.size()) return;
            ArchiveTrack track = archiveTracks.get(index);
            if (!track.isSelectable()) return;
            if (track.hasAudioUrl() && archiveMultiFile) {
                if (index < archivePlayer.getMediaItemCount()) {
                    AppLog.i(TAG, "DIAG what=archive_track_select index=" + index + " title=" + track.title);
                    archivePlayer.seekTo(index, 0L);
                    archivePlayer.play();
                }
            } else if (track.hasOffset()) {
                long targetFileMs = archiveOffsetMs + track.offsetSeconds * 1000L;
                AppLog.i(TAG, "DIAG what=archive_seek showOffsetSec=" + track.offsetSeconds
                        + " fileTargetMs=" + targetFileMs);
                archivePlayer.seekTo(targetFileMs);
                archivePlayer.play();
            }
            updateArchivePlaybackProgress(true);
            saveArchivePositionNow(false);
            updateArchiveNotificationAndSession();
            sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
            sendBroadCast(PLAYER_SERVICE_META_UPDATE);
        });
    }

    private void restartArchiveShow() {
        handler.post(() -> {
            ArchiveEpisode ep = archiveEpisode;
            if (ep == null || archivePlayer == null) return;
            RadioDroidApp app = (RadioDroidApp) getApplication();
            app.getArchiveShowRepository().resetPosition(ep.savedId());
            if (archiveMultiFile) {
                archivePlayer.seekTo(0, 0L);
            } else {
                archivePlayer.seekTo(archiveOffsetMs);
            }
            archivePlayer.play();
            updateArchivePlaybackProgress(true);
            updateArchiveNotificationAndSession();
            sendBroadCast(PLAYER_SERVICE_STATE_CHANGE);
            sendBroadCast(PLAYER_SERVICE_META_UPDATE);
        });
    }

    private void updateArchivePlaybackProgress(boolean forceBroadcast) {
        ArchiveEpisode ep = archiveEpisode;
        if (ep == null || archivePlayer == null) return;
        long showPosMs = currentArchiveShowPositionMs();
        long showDurMs = currentArchiveShowDurationMs();
        archiveShowPositionMsCache = showPosMs;
        archiveShowDurationMsCache = showDurMs;
        archiveIsPlayingCache = archivePlayer.isPlaying();
        archivePlayStateCache = getArchivePlayState();
        int newIdx;
        if (archiveMultiFile) {
            int idx = archivePlayer.getCurrentMediaItemIndex();
            newIdx = (idx >= 0 && idx < archiveTracks.size()) ? idx : -1;
        } else {
            newIdx = ArchiveTracklist.indexAt(archiveTracks, showPosMs);
        }
        boolean trackChanged = (newIdx != archiveActiveTrackIndex);
        if (trackChanged) {
            archiveActiveTrackIndex = newIdx;
            archiveActiveTrack = (newIdx >= 0 && newIdx < archiveTracks.size())
                    ? archiveTracks.get(newIdx) : null;
            if (archiveActiveTrack != null) {
                long now = System.currentTimeMillis();
                String key = archiveActiveTrack.hasOffset()
                        ? ep.savedId() + "#" + archiveActiveTrack.offsetSeconds
                        : ep.savedId() + "#track" + newIdx;
                if (lfmScrobbler != null) {
                    lfmScrobbler.onTrackChanged(archiveActiveTrack.artist, archiveActiveTrack.title,
                            archiveActiveTrack.album != null ? archiveActiveTrack.album : ep.showTitle,
                            key, now, now);
                    lfmScrobbler.onPlaybackChanged(archivePlayer.isPlaying(), now);
                }
                if (listenBrainzScrobbler != null) {
                    listenBrainzScrobbler.onTrackChanged(archiveActiveTrack.artist, archiveActiveTrack.title,
                            archiveActiveTrack.album != null ? archiveActiveTrack.album : ep.showTitle,
                            key, now, now);
                    listenBrainzScrobbler.onPlaybackChanged(archivePlayer.isPlaying(), now);
                }
            }
            updateArchiveNotificationAndSession();
        }
        if (archiveActiveTrack != null && archivePlayer.isPlaying()) {
            long now = System.currentTimeMillis();
            if (lfmScrobbler != null) lfmScrobbler.tick(now);
            if (listenBrainzScrobbler != null) listenBrainzScrobbler.tick(now);
        }
        long now = System.currentTimeMillis();
        if (archivePlayer.isPlaying() && now - archiveLastSavedAtMs >= 5_000L) {
            saveArchivePositionNow(false);
        }
        if (trackChanged || forceBroadcast) {
            sendBroadCast(PLAYER_SERVICE_META_UPDATE);
        }
    }

    private void saveArchivePositionNow(boolean markPlayed) {
        ArchiveEpisode ep = archiveEpisode;
        if (ep == null) return;
        long posMs = currentArchiveShowPositionMs();
        long durSec = currentArchiveShowDurationMs() / 1000L;
        archiveLastSavedAtMs = System.currentTimeMillis();
        RadioDroidApp app = (RadioDroidApp) getApplication();
        app.getArchiveShowRepository().saveProgress(ep.savedId(), posMs, durSec, markPlayed);
    }

    private void updateArchiveNotificationAndSession() {
        ArchiveEpisode ep = archiveEpisode;
        if (ep == null) return;
        archivePlayStateCache = getArchivePlayState();
        archiveIsPlayingCache = (archivePlayStateCache == PlayState.Playing);
        if (archivePlayer != null) {
            archiveShowPositionMsCache = currentArchiveShowPositionMs();
            archiveShowDurationMsCache = currentArchiveShowDurationMs();
        }
        String songText = currentArchiveSongText();
        String notifTitle = !songText.isEmpty() ? songText : ep.showTitle;
        String notifSub = !songText.isEmpty()
                ? ep.showTitle + " · " + ep.station
                : (ep.dj != null && !ep.dj.isEmpty() ? ep.station + " · " + ep.dj : ep.station);
        sendMessage(notifTitle, notifSub, notifTitle);

        if (mediaSession != null) {
            ArchiveTrack track = archiveActiveTrack;
            String title = track != null && !track.title.isEmpty() ? track.title : ep.showTitle;
            String artist = track != null && !track.artist.isEmpty()
                    ? track.artist : (ep.dj != null ? ep.dj : ep.station);
            String album = track != null && track.album != null && !track.album.isEmpty()
                    ? track.album : ep.showTitle;
            MediaMetadataCompat.Builder meta = new MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                    .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, album)
                    .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, title)
                    .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, artist);
            long durMs = currentArchiveShowDurationMs();
            if (durMs > 0L) {
                meta.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durMs);
            }
            Bitmap art = playbackArtwork();
            if (art != null) {
                meta.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art);
                meta.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, art);
            }
            mediaSession.setMetadata(meta.build());
        }

        int pbState;
        if (archivePreparing) {
            pbState = PlaybackStateCompat.STATE_BUFFERING;
        } else if (archivePlayer != null && archivePlayer.isPlaying()) {
            pbState = PlaybackStateCompat.STATE_PLAYING;
        } else if (archivePlayer != null && archivePlayer.getPlaybackState() == Player.STATE_BUFFERING) {
            pbState = PlaybackStateCompat.STATE_BUFFERING;
        } else {
            pbState = PlaybackStateCompat.STATE_PAUSED;
        }
        setMediaPlaybackState(pbState);
    }

    private void loadArchiveArtwork(@Nullable String artworkUrl, final long gen) {
        radioIcon = defaultRadioIcon();
        if (artworkUrl == null || artworkUrl.isEmpty() || !Utils.shouldLoadIcons(itsContext)) {
            return;
        }
        final float px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 70, getResources().getDisplayMetrics());
        ImageLoader.loadStationIconForBrowser(this, artworkUrl, (int) px, false, new ImageLoader.BitmapTarget() {
            @Override
            public void onBitmapLoaded(Bitmap bitmap) {
                if (gen != archiveGeneration || archiveEpisode == null) return;
                radioIcon = new BitmapDrawable(getResources(), bitmap);
                updateArchiveNotificationAndSession();
            }

            @Override
            public void onBitmapFailed(Drawable errorDrawable) {
            }

            @Override
            public void onPrepareLoad(Drawable placeHolderDrawable) {
            }
        });
    }

    private long currentArchiveShowPositionMs() {
        if (archivePlayer == null) return 0L;
        long raw = Math.max(0L, archivePlayer.getCurrentPosition());
        if (archiveMultiFile) return raw;
        return Math.max(0L, raw - archiveOffsetMs);
    }

    private long currentArchiveShowDurationMs() {
        if (archivePlayer != null) {
            long raw = archivePlayer.getDuration();
            if (raw > 0L) {
                return archiveMultiFile ? raw : Math.max(0L, raw - archiveOffsetMs);
            }
        }
        ArchiveEpisode ep = archiveEpisode;
        return ep != null && ep.durationSeconds > 0L ? ep.durationSeconds * 1000L : 0L;
    }

    @NonNull
    private String currentArchiveSongText() {
        ArchiveTrack track = archiveActiveTrack;
        if (track == null) return "";
        if (!track.artist.isEmpty() && !track.title.isEmpty()) {
            return track.title + " - " + track.artist;
        }
        return !track.title.isEmpty() ? track.title : track.artist;
    }

    @NonNull
    private PlayState getArchivePlayState() {
        if (archivePreparing) return PlayState.PrePlaying;
        if (archivePlayer == null) return PlayState.Idle;
        if (archivePlayer.isPlaying()) return PlayState.Playing;
        if (archivePlayer.getPlaybackState() == Player.STATE_BUFFERING) return PlayState.PrePlaying;
        return PlayState.Paused;
    }

}
