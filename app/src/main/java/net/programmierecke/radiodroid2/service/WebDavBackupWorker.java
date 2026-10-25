/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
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
import net.programmierecke.radiodroid2.webdav.WebDavBackupManager;
import net.programmierecke.radiodroid2.webdav.WebDavSettings;
import net.programmierecke.radiodroid2.webdav.WebDavSettingsStore;

import java.util.concurrent.TimeUnit;

/**
 * Pushes the favourites and the settings to the configured WebDAV server.
 *
 * <p>The work is done by WorkManager, so it survives a reboot and is run
 * under the system constraints: it only runs when the device has a network
 * connection and is not in battery saver mode.</p>
 */
public class WebDavBackupWorker extends Worker {

    private static final String TAG = "WebDavBackupWorker";

    /** The unique name of the periodic work. */
    public static final String WORK_NAME = "radiodroid-webdav-backup";

    /** How often the backup runs. */
    public static final long INTERVAL_MINUTES = 6 * 60; // WorkManager's minimum is 15 minutes.

    public WebDavBackupWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();

        if (!WebDavSettingsStore.isEnabled(context) || !WebDavSettingsStore.isAutoBackupEnabled(context)) {
            AppLog.d(TAG, "The WebDAV backup is switched off.");
            return Result.success();
        }

        WebDavSettings settings = WebDavSettingsStore.load(context);
        if (settings == null) {
            AppLog.w(TAG, "The WebDAV settings are incomplete.");
            return Result.failure();
        }

        try {
            WebDavBackupManager manager = new WebDavBackupManager(context, settings);
            RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
            int stations = manager.backupFavorites(app.getFavouriteManager());
            manager.backupSettings();
            AppLog.d(TAG, "Backed up " + stations + " stations.");
            return Result.success();
        } catch (Exception e) {
            AppLog.w(TAG, "The WebDAV backup failed: " + e);
            // The work is retried later; a failed backup must not spin.
            return Result.retry();
        }
    }

    /**
     * Schedules the periodic backup.
     *
     * <p>Calling this more than once is safe: the existing work is kept.</p>
     */
    public static void schedule(@NonNull Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                WebDavBackupWorker.class, INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build();

        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    /** Removes the periodic backup. */
    public static void cancel(@NonNull Context context) {
        WorkManager.getInstance(context.getApplicationContext())
                .cancelUniqueWork(WORK_NAME);
    }
}
