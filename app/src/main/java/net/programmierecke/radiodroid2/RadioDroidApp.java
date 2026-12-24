package net.programmierecke.radiodroid2;


import net.programmierecke.radiodroid2.utils.AppPreferences;
import android.app.UiModeManager;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.widget.Toast;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import com.bumptech.glide.Glide;
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader;
import com.bumptech.glide.load.model.GlideUrl;

import net.programmierecke.radiodroid2.alarm.RadioAlarmManager;
import net.programmierecke.radiodroid2.archives.ArchiveShowRepository;
import net.programmierecke.radiodroid2.history.TrackHistoryRepository;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.players.mpd.MPDClient;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher;
import net.programmierecke.radiodroid2.proxy.ProxySettings;
import net.programmierecke.radiodroid2.recording.RecordingsManager;
import net.programmierecke.radiodroid2.recording.TimeshiftManager;
import net.programmierecke.radiodroid2.recording.schedule.RecordingScheduleManager;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecordingRepository;
import net.programmierecke.radiodroid2.service.PortableBackupWorker;
import net.programmierecke.radiodroid2.utils.AppEqualizer;
import net.programmierecke.radiodroid2.utils.TvChannelManager;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Cache;
import okhttp3.ConnectionPool;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class RadioDroidApp extends Application implements androidx.work.Configuration.Provider {

    private HistoryManager historyManager;
    private FavouriteManager favouriteManager;
    private RecordingsManager recordingsManager;
    private TimeshiftManager timeshiftManager;
    private FallbackStationsManager fallbackStationsManager;
    private RadioAlarmManager alarmManager;
    private TvChannelManager tvChannelManager;

    private ScheduledRecordingRepository scheduledRecordingRepository;
    private RecordingScheduleManager recordingScheduleManager;

    private TrackHistoryRepository trackHistoryRepository;

    private ArchiveShowRepository archiveShowRepository;

    private MPDClient mpdClient;

    private CastHandler castHandler;

    private TrackMetadataSearcher trackMetadataSearcher;

    private ConnectionPool connectionPool;
    private OkHttpClient httpClient;

    /**
     * The client of the radio browser, built from the client of the app.
     */
    private OkHttpClient radioBrowserHttpClient;

    /**
     * The deadline of one question to the radio browser.
     */
    private static final long RADIO_BROWSER_CALL_TIMEOUT_SECONDS = 30L;

    private Interceptor testsInterceptor;

    public class UserAgentInterceptor implements Interceptor {

        private final String userAgent;

        public UserAgentInterceptor(String userAgent) {
            this.userAgent = userAgent;
        }

        @Override
        public Response intercept(Chain chain) throws IOException {
            Request originalRequest = chain.request();
            Request requestWithUserAgent = originalRequest.newBuilder()
                    .header("User-Agent", userAgent)
                    .build();
            return chain.proceed(requestWithUserAgent);
        }
    }

    static {
        AppCompatDelegate.setCompatVectorFromResourcesEnabled(true);
    }

    @Override
    public void onCreate() {
        super.onCreate();

        // The file of the settings is chosen before anything reads it. While
        // the checks of the workspace run, the settings live in a file of
        // their own, so that a check cannot change the settings of the user.
        AppPreferences.prepare(this);

        // The log is prepared first, so the lines of the start of the app
        // are in it as well.
        AppLog.init(this);

        // The theme of the app follows the setting of the system, unless the
        // user has chosen a theme of his own. It has to be set before the
        // first activity is created, so that the app starts in the right
        // look and the activity is recreated when the system switches.
        AppCompatDelegate.setDefaultNightMode(Utils.getNightMode(this));

        GoogleProviderHelper.use(getBaseContext());

        connectionPool = new ConnectionPool();

        rebuildHttpClient();

        // The equalizer belongs to the app, so it is put back into the state
        // the user chose as soon as the app starts.
        AppEqualizer.getInstance().applyStoredState(this);

        // Configure Glide with custom OkHttp client
        Glide.get(this).getRegistry().replace(GlideUrl.class, java.io.InputStream.class, new OkHttpUrlLoader.Factory(newHttpClientForGlide()));

        net.programmierecke.radiodroid2.utils.StationArtworkUrl.register(Glide.get(this).getRegistry(), httpClient);

        CountryCodeDictionary.getInstance().load(this);
        CountryFlagsLoader.getInstance();

        historyManager = new HistoryManager(this);
        favouriteManager = new FavouriteManager(this);
        fallbackStationsManager = new FallbackStationsManager(this);
        recordingsManager = new RecordingsManager(this);
        timeshiftManager = new TimeshiftManager(this);
        alarmManager = new RadioAlarmManager(this);
        scheduledRecordingRepository = new ScheduledRecordingRepository(this);
        recordingScheduleManager = new RecordingScheduleManager(this);

        UiModeManager uiModeManager = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        if (uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) {
            tvChannelManager = new TvChannelManager(this);
            favouriteManager.addObserver(tvChannelManager);
        }

        trackHistoryRepository = new TrackHistoryRepository(this);

        archiveShowRepository = new ArchiveShowRepository(this);

        mpdClient = new MPDClient(this);

        castHandler = new CastHandler();

        trackMetadataSearcher = new TrackMetadataSearcher(httpClient,
                new java.io.File(getCacheDir(), "artwork-cache"));

        net.programmierecke.radiodroid2.station.curated.CuratedStationsSeeder.seedAsync(this);

        // A recording that was interrupted by the system leaves the flag of
        // its schedule behind, and every schedule of the user would then be
        // put back every five minutes and never record again. The flag is
        // cleared here: a recording that runs keeps the process of the app
        // alive, so at the moment the app starts no recording of a schedule
        // can run.
        scheduledRecordingRepository.getExecutor().execute(() -> {
            try {
                final int cleared = scheduledRecordingRepository
                        .clearTheFlagsOfTheRecordingsThatDoNotRun();
                if (cleared > 0) {
                    AppLog.i("RadioDroidApp", "The flags of " + cleared
                            + " schedules of the recording were left behind and are cleared.");
                }
            } catch (Exception failure) {
                AppLog.w("RadioDroidApp", "The flags of the schedules of the recording "
                        + "could not be cleared: " + failure.getMessage());
            }
        });

        // The automatic backup is local and needs no network. It is applied
        // at every start, so an upgrade that adds the work also schedules it
        // when the user had switched it on.
        PortableBackupWorker.applySetting(this);

        recordingsManager.updateRecordingsList();
    }

    @NonNull
    @Override
    public androidx.work.Configuration getWorkManagerConfiguration() {
        return new androidx.work.Configuration.Builder().build();
    }

    public void setTestsInterceptor(Interceptor testsInterceptor) {
        this.testsInterceptor = testsInterceptor;
    }

    /**
     * The requests of the app go to the network of the phone.
     *
     * <p>While the checks of the workspace run, the requests of the app go to
     * a server of the checks. A check that needs the real network - a check
     * of the streams of the radio stations - says so, and the requests go out
     * again.</p>
     */
    public void useTheRealNetwork() {
        this.testsInterceptor = null;
        rebuildHttpClient();
    }

    public void rebuildHttpClient() {
        OkHttpClient.Builder builder = newHttpClient()
                .connectTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .addInterceptor(new UserAgentInterceptor(userAgent()));

        httpClient = builder.build();
        // The client of the radio browser is built from the client of the
        // app, so it has to be built again as well.
        radioBrowserHttpClient = null;
    }

    /**
     * The client of the radio browser.
     *
     * <p>The questions of the radio browser are short: a list of stations or
     * the information about one station. A question that takes longer than
     * that is a question to a server that is in trouble, and the client of
     * the radio browser gets a deadline for the whole question, so that such
     * a question cannot hold the app for ever.</p>
     *
     * <p>The deadline is not put into the client of the app itself: the
     * client of the app is also the client of the streams, and a stream is
     * read for hours. A deadline there would end every stream.</p>
     *
     * @return the client of the radio browser.
     */
    public OkHttpClient getRadioBrowserHttpClient() {
        if (radioBrowserHttpClient == null) {
            radioBrowserHttpClient = httpClient.newBuilder()
                    .callTimeout(RADIO_BROWSER_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .build();
        }
        return radioBrowserHttpClient;
    }

    /**
     * The name that the app tells the servers of the internet.
     *
     * <p>The name is the name that the app has: "RadioDroid" is the name in
     * the resources of the app, in its README and in the name of its
     * package. The name of the package has to stay as it is, so that the
     * installations of the users can be updated in place, but the name in the
     * header does not have to carry the old "2".</p>
     *
     * <p>The name matters more than it looks. Some servers of streams keep a
     * list of the clients they do not serve, and the name of the older
     * RadioDroid is on that list: those servers closed the connection of
     * every question of the app, so that a station of the internet could not
     * be added and could not be read at all. The player was not affected,
     * because it does not speak with the client of the app.</p>
     *
     * @return the name of the app for the servers of the internet.
     */
    @NonNull
    public static String userAgent() {
        return "RadioDroid/" + BuildConfig.VERSION_NAME;
    }

    public FallbackStationsManager getFallbackStationsManager() {
        return fallbackStationsManager;
    }

    public HistoryManager getHistoryManager() {
        return historyManager;
    }

    public FavouriteManager getFavouriteManager() {
        return favouriteManager;
    }

    public RecordingsManager getRecordingsManager() {
        return recordingsManager;
    }

    /**
     * The buffer of the time shift, which holds the last minutes of the
     * stream that is played.
     */
    public TimeshiftManager getTimeshiftManager() {
        return timeshiftManager;
    }

    public RadioAlarmManager getAlarmManager() {
        return alarmManager;
    }

    /**
     * The schedules of the recording, in the database of the app.
     */
    public ScheduledRecordingRepository getScheduledRecordingRepository() {
        return scheduledRecordingRepository;
    }

    /**
     * The alarms of the scheduled recordings.
     */
    public RecordingScheduleManager getRecordingScheduleManager() {
        return recordingScheduleManager;
    }

    public TrackHistoryRepository getTrackHistoryRepository() {
        return trackHistoryRepository;
    }

    public ArchiveShowRepository getArchiveShowRepository() {
        return archiveShowRepository;
    }

    public MPDClient getMpdClient() {
        return mpdClient;
    }

    public CastHandler getCastHandler() {
        return castHandler;
    }

    public TrackMetadataSearcher getTrackMetadataSearcher() {
        return trackMetadataSearcher;
    }

    public OkHttpClient getHttpClient() {
        return httpClient;
    }

    public OkHttpClient.Builder newHttpClient() {
        OkHttpClient.Builder builder = new OkHttpClient.Builder().connectionPool(connectionPool);

        if (testsInterceptor != null) {
            builder.addInterceptor(testsInterceptor);
        }

        if (!setCurrentOkHttpProxy(builder)) {
            Toast toast = Toast.makeText(this, getResources().getString(R.string.ignore_proxy_settings_invalid), Toast.LENGTH_SHORT);
            toast.show();
        }
        return Utils.enableTls12OnPreLollipop(builder);
    }

    public OkHttpClient.Builder newHttpClientWithoutProxy() {
        OkHttpClient.Builder builder = new OkHttpClient.Builder().connectionPool(connectionPool);

        if (testsInterceptor != null) {
            builder.addInterceptor(testsInterceptor);
        }

        return Utils.enableTls12OnPreLollipop(builder);
    }

    public boolean setCurrentOkHttpProxy(@NonNull OkHttpClient.Builder builder) {
        SharedPreferences sharedPref = AppPreferences.of(this);
        ProxySettings proxySettings = ProxySettings.fromPreferences(sharedPref);
        if (proxySettings != null) {
            // proxy settings are not valid
            return Utils.setOkHttpProxy(builder, proxySettings);
        }
        return true;
    }

    private OkHttpClient newHttpClientForGlide() {
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .addInterceptor(new UserAgentInterceptor(userAgent()));

        if (testsInterceptor != null) {
            builder.addInterceptor(testsInterceptor);
        }

        setCurrentOkHttpProxy(builder);

        return builder.build();
    }
}
