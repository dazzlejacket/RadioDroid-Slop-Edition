package net.programmierecke.radiodroid2.service;

import android.content.Context;
import net.programmierecke.radiodroid2.logging.AppLog;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.station.StationEntity;
import net.programmierecke.radiodroid2.database.station.StationRepository;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

/**
 * Keeps the local station database up to date.
 *
 * <p>The worker pages through the station list of the radio browser and
 * writes the result into the local database, so that the search, the filters
 * and the genre list work without a connection.</p>
 *
 * <p>The work only runs on an unmetered network, because the full list is
 * several megabytes large.</p>
 */
public class DatabaseSyncWorker extends Worker {

    private static final String TAG = "DatabaseSyncWorker";

    public static final String WORK_NAME = "radiodroid-database-sync";

    /** How often the database is refreshed. */
    public static final long INTERVAL_HOURS = 12;

    /** The number of stations that are fetched per request. */
    public static final int PAGE_SIZE = 10000;

    /** The maximum number of pages of a single run. */
    public static final int MAX_PAGES = 20;

    public static final String PREF_SYNC_ENABLED = "settings_database_sync_enabled";
    public static final String PREF_LAST_SYNC = "settings_database_last_sync";
    public static final String PREF_FAVOURITES_MIGRATED = "settings_database_favourites_migrated";

    public DatabaseSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();

        try {
            migrateFavourites(context);
        } catch (Exception e) {
            AppLog.w(TAG, "The favourites could not be migrated: " + e);
        }

        if (!isSyncEnabled(context)) {
            AppLog.d(TAG, "The database synchronisation is switched off.");
            return Result.success();
        }

        try {
            int count = synchronise(context);
            AppLog.d(TAG, "The local database holds " + count + " stations now.");
            context.getSharedPreferences("radiodroid_sync", Context.MODE_PRIVATE)
                    .edit().putLong(PREF_LAST_SYNC, System.currentTimeMillis()).apply();
            return Result.success();
        } catch (Exception e) {
            AppLog.w(TAG, "The database synchronisation failed: " + e);
            return Result.retry();
        }
    }

    /**
     * Copies the favourites of the user into the local database.
     *
     * <p>The favourites stay in the preferences, so this never removes
     * anything. It only runs once, and it runs again when the user adds a
     * favourite in the meantime.</p>
     */
    public static void migrateFavourites(@NonNull Context context) {
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        List<DataRadioStation> favourites = app.getFavouriteManager().getList();
        if (favourites.isEmpty()) {
            return;
        }
        StationRepository repository = new StationRepository(context);
        int migrated = repository.migrateFavourites(favourites);
        AppLog.d(TAG, "Migrated " + migrated + " favourites into the local database.");
    }

    /**
     * Downloads the station list of the radio browser into the local
     * database.
     *
     * @return the number of stations in the database afterwards.
     */
    public static int synchronise(@NonNull Context context) throws IOException {
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        OkHttpClient httpClient = app.getHttpClient();

        StationRepository repository = new StationRepository(context);
        List<StationEntity> collected = new ArrayList<>();

        for (int page = 0; page < MAX_PAGES; page++) {
            List<DataRadioStation> stations = fetchPage(httpClient, context, page);
            if (stations == null || stations.isEmpty()) {
                break;
            }
            for (DataRadioStation station : stations) {
                collected.add(StationEntity.from(station));
            }
            if (stations.size() < PAGE_SIZE) {
                break;
            }
        }

        if (!collected.isEmpty()) {
            repository.upsertAll(collected);
        }
        return repository.count();
    }

    /**
     * Downloads one page of the station list.
     */
    @NonNull
    private static List<DataRadioStation> fetchPage(@NonNull OkHttpClient httpClient,
                                                    @NonNull Context context, int page) {
        Map<String, String> params = new java.util.HashMap<>();
        params.put("limit", String.valueOf(PAGE_SIZE));
        params.put("offset", String.valueOf(page * PAGE_SIZE));
        params.put("hidebroken", "true");
        params.put("order", "clickcount");
        params.put("reverse", "true");

        String result = Utils.downloadFeedRelative(httpClient, context, "json/stations/search", true, params);
        if (result == null) {
            return new ArrayList<>();
        }
        return DataRadioStation.DecodeJson(result);
    }

    /** True when the user wants the local database to be refreshed. */
    public static boolean isSyncEnabled(@NonNull Context context) {
        return context.getSharedPreferences("radiodroid_sync", Context.MODE_PRIVATE)
                .getBoolean(PREF_SYNC_ENABLED, true);
    }

    /** Switches the synchronisation on or off. */
    public static void setSyncEnabled(@NonNull Context context, boolean enabled) {
        context.getSharedPreferences("radiodroid_sync", Context.MODE_PRIVATE)
                .edit().putBoolean(PREF_SYNC_ENABLED, enabled).apply();
    }

    /**
     * Schedules the periodic synchronisation.
     *
     * <p>Calling this more than once is safe: the existing work is kept.</p>
     */
    public static void schedule(@NonNull Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build();

        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                DatabaseSyncWorker.class, INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build();

        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    /** Removes the periodic synchronisation. */
    public static void cancel(@NonNull Context context) {
        WorkManager.getInstance(context.getApplicationContext())
                .cancelUniqueWork(WORK_NAME);
    }
}
