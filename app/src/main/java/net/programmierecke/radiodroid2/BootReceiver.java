package net.programmierecke.radiodroid2;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import net.programmierecke.radiodroid2.alarm.RadioAlarmManager;
import net.programmierecke.radiodroid2.logging.AppLog;

import java.util.concurrent.Executor;

/**
 * The receiver that puts the alarms of the app back after the phone was
 * started.
 *
 * <p>The alarms of the alarm clock of the app and the alarms of the
 * scheduled recordings are lost when the phone was off, so they are armed
 * again. The same happens when the clock of the phone or the time zone
 * changes: the schedules of the recording are in the time of the wall
 * clock of the user, so the moment at which they fire changes with it.</p>
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        final RadioDroidApp radioDroidApp = (RadioDroidApp) context.getApplicationContext();
        radioDroidApp.getAlarmManager().resetAllAlarms();

        final Executor executor = radioDroidApp.getScheduledRecordingRepository().getExecutor();
        executor.execute(() -> {
            try {
                // A recording that was running when the phone was stopped
                // left the flag of its schedule behind. The flag is cleared,
                // so that the schedule is not put back every five minutes
                // and never records again.
                radioDroidApp.getScheduledRecordingRepository()
                        .clearTheFlagsOfTheRecordingsThatDoNotRun();
                radioDroidApp.getRecordingScheduleManager().armAll(
                        radioDroidApp.getScheduledRecordingRepository().getAll(),
                        System.currentTimeMillis());
            } catch (Exception failure) {
                AppLog.w("BootReceiver", "The schedules could not be armed again: "
                        + failure.getMessage());
            }
        });
    }
}
