package net.programmierecke.radiodroid2.recording.schedule;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.logging.AppLog;

import java.util.List;
import java.util.concurrent.Executor;

/**
 * The receiver of the alarm of a scheduled recording.
 *
 * <p>The receiver wakes up when the alarm fires and hands the work over to
 * the thread of the database, because the work of a broadcast must not take
 * long: the system gives a receiver only a few seconds, and a query of the
 * database needs more.</p>
 */
public class ScheduleAlarmReceiver extends BroadcastReceiver {

    private static final String TAG = "ScheduleAlarm";

    @Override
    public void onReceive(Context context, Intent intent) {
        final int uid = (intent != null)
                ? intent.getIntExtra(RecordingScheduleManager.EXTRA_SCHEDULE_UID, -1) : -1;
        final long startAt = (intent != null)
                ? intent.getLongExtra(RecordingScheduleManager.EXTRA_REQUESTED_AT, 0L) : 0L;
        final long alarmAt = (intent != null)
                ? intent.getLongExtra(RecordingScheduleManager.EXTRA_ALARM_AT, 0L) : 0L;
        if (uid < 0) {
            return;
        }

        final PendingResult pending = goAsync();
        final RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        final Executor executor = app.getScheduledRecordingRepository().getExecutor();
        executor.execute(() -> {
            try {
                handle(app, uid, startAt, alarmAt);
            } catch (Exception failure) {
                AppLog.w(TAG, "The alarm of the schedule " + uid + " could not be handled: "
                        + failure.getMessage());
            } finally {
                pending.finish();
            }
        });
    }

    /**
     * The work of the alarm: the decision and the beginning of the
     * recording.
     *
     * @param startAt the moment the show was supposed to begin at.
     * @param alarmAt the moment the alarm was armed for.
     */
    private void handle(@NonNull RadioDroidApp app, int uid, long startAt, long alarmAt) {
        final ScheduledRecordingRepository repository = app.getScheduledRecordingRepository();
        final ScheduledRecording schedule = repository.getById(uid);
        if (schedule == null) {
            AppLog.d(TAG, "The schedule " + uid + " is not there any more.");
            return;
        }
        if (!schedule.enabled) {
            AppLog.d(TAG, "The schedule " + uid + " is switched off.");
            return;
        }

        final long now = System.currentTimeMillis();
        final boolean recordingRuns = aRecordingRuns(repository);
        final ScheduleStartPolicy.Decision decision =
                ScheduleStartPolicy.decide(startAt, now, recordingRuns);
        final long late = now - ((alarmAt > 0L) ? alarmAt : startAt);

        switch (decision) {
            case DEFER: {
                final long nextTry = ScheduleStartPolicy.nextTryAt(startAt, now);
                AppLog.i(TAG, "A recording runs, and the schedule " + uid
                        + " is put back to " + nextTry);
                schedule.setLastResult(ScheduleResult.DEFERRED);
                repository.update(schedule);
                app.getRecordingScheduleManager().arm(schedule, nextTry);
                return;
            }
            case SKIP: {
                AppLog.i(TAG, "The schedule " + uid + " came too late, and it is skipped.");
                schedule.setLastResult(ScheduleResult.SKIPPED_TOO_LATE);
                if (schedule.getKind() == ScheduleKind.ONE_TIME) {
                    schedule.enabled = false;
                }
                repository.update(schedule);
                armTheNextOccurrence(app, repository, schedule, now);
                return;
            }
            case START:
            default: {
                AppLog.i(TAG, "The schedule " + uid + " begins, the alarm came "
                        + (late / 1000L) + " s late.");
                // The result of the last time is thrown away, so that the
                // screen does not show the result of the recording before it
                // while the new recording has not begun yet.
                schedule.setLastResult(ScheduleResult.NONE);
                repository.update(schedule);

                final long duration = (long) schedule.durationMinutes * 60L * 1000L
                        + (long) (schedule.paddingBeforeSeconds + schedule.paddingAfterSeconds)
                        * 1000L;
                String replacement = net.programmierecke.radiodroid2.station.StationStreamOverride
                        .get(app, schedule.stationUuid);
                ScheduledRecordingService.startRecording(app, uid, schedule.stationName,
                        replacement == null ? schedule.streamUrl : replacement, duration);

                if (schedule.getKind() == ScheduleKind.ONE_TIME) {
                    schedule.enabled = false;
                    repository.update(schedule);
                } else {
                    armTheNextOccurrence(app, repository, schedule, now);
                }
                break;
            }
        }
    }

    /**
     * Whether a recording runs at the moment.
     */
    private boolean aRecordingRuns(@NonNull ScheduledRecordingRepository repository) {
        final List<ScheduledRecording> all = repository.getAll();
        for (ScheduledRecording schedule : all) {
            if (schedule.inProgress) {
                return true;
            }
        }
        return false;
    }

    /**
     * Arms the alarm of the next occurrence of a schedule.
     */
    private void armTheNextOccurrence(@NonNull RadioDroidApp app,
                                      @NonNull ScheduledRecordingRepository repository,
                                      @NonNull ScheduledRecording schedule, long now) {
        if (!schedule.enabled) {
            return;
        }
        final long next = app.getRecordingScheduleManager().nextFireAt(schedule, now);
        if (next <= 0L) {
            return;
        }
        app.getRecordingScheduleManager().arm(schedule, next);
        AppLog.d(TAG, "The schedule " + schedule.uid + " fires next at " + next);
    }
}
