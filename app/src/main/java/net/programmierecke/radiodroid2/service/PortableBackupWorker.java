package net.programmierecke.radiodroid2.service;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import net.programmierecke.radiodroid2.backup.portable.PortableBackupManager;
import net.programmierecke.radiodroid2.backup.portable.PortableBackupSettings;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.utils.AppPreferences;

import java.io.File;
import java.util.concurrent.TimeUnit;

/**
 * Writes the automatic local portable backups.
 *
 * <p>The backup is entirely on the device. The work therefore has no network
 * constraint; it only waits for a battery that is not low. Automatic copies
 * never carry credentials, because nobody is present to type the passphrase
 * that protects them.</p>
 */
public class PortableBackupWorker extends Worker {

    private static final String TAG = "PortableBackupWorker";

    public static final String WORK_NAME = "radiodroid-portable-backup";
    public static final long INTERVAL_HOURS = 24;

    public PortableBackupWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        if (!AppPreferences.of(context).getBoolean(PortableBackupSettings.PREF_AUTO_BACKUP, false)) {
            AppLog.d(TAG, "The automatic portable backup is switched off.");
            return Result.success();
        }
        try {
            File file = PortableBackupManager.writeAutomaticBackup(context);
            AppLog.i(TAG, "The automatic portable backup was written to " + file.getName() + ".");
            return Result.success();
        } catch (Exception e) {
            AppLog.w(TAG, "The automatic portable backup failed: " + e);
            return Result.retry();
        }
    }

    /** Schedules the daily backup. Calling this more than once is safe. */
    public static void schedule(@NonNull Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                PortableBackupWorker.class, INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    /** Removes the daily backup. */
    public static void cancel(@NonNull Context context) {
        WorkManager.getInstance(context.getApplicationContext())
                .cancelUniqueWork(WORK_NAME);
    }

    /** Applies the setting: schedules or removes the daily backup. */
    public static void applySetting(@NonNull Context context) {
        if (AppPreferences.of(context).getBoolean(PortableBackupSettings.PREF_AUTO_BACKUP, false)) {
            schedule(context);
        } else {
            cancel(context);
        }
    }
}
