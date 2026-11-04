package net.programmierecke.radiodroid2.recording.schedule;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.logging.AppLog;

import java.util.List;
import java.util.TimeZone;

/**
 * The alarms of the scheduled recordings.
 *
 * <p>The manager arms one alarm for every schedule that is on. The alarm
 * wakes the phone up, even when the phone sleeps, so that a recording
 * begins at the minute the user named.</p>
 *
 * <p>The exactness of the alarm depends on the rights of the app: an app
 * that may set exact alarms gets an alarm at the minute, and an app that
 * may not gets an alarm that can be late. The manager tells which of the
 * two it is, so that the screen can say it.</p>
 */
public class RecordingScheduleManager {

    private static final String TAG = "RecordingSchedule";

    /** The action of the broadcast that the alarm sends. */
    public static final String ACTION_SCHEDULE_FIRED =
            "net.programmierecke.radiodroid2.action.SCHEDULE_FIRED";

    /** The number of the schedule in the intent of the alarm. */
    public static final String EXTRA_SCHEDULE_UID = "scheduleUid";

    /**
     * The moment the show was supposed to begin at, in the intent of the
     * alarm.
     *
     * <p>The moment is the time of the day that the user named, without the
     * padding before it: the grace of ten minutes is counted from the
     * beginning of the show and not from the moment the alarm was armed.</p>
     */
    public static final String EXTRA_REQUESTED_AT = "requestedAt";

    /**
     * The moment the alarm fires, in the intent of the alarm.
     *
     * <p>The alarm fires before the show begins, when the schedule has a
     * padding. The lateness of the alarm is counted from this moment.</p>
     */
    public static final String EXTRA_ALARM_AT = "alarmAt";

    private final Context context;
    private final AlarmManager alarmManager;

    public RecordingScheduleManager(@NonNull Context context) {
        this.context = context.getApplicationContext();
        this.alarmManager = (AlarmManager) this.context.getSystemService(Context.ALARM_SERVICE);
    }

    /**
     * Whether the app may set an alarm at the exact minute.
     *
     * @return true when the alarms may be exact.
     */
    public boolean canScheduleExactly() {
        if (alarmManager == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return alarmManager.canScheduleExactAlarms();
        }
        return true;
    }

    /**
     * The moment at which the alarm of a schedule shall fire.
     *
     * <p>The alarm fires before the show begins, when the schedule has a
     * padding, so that the beginning of the show is in the recording.</p>
     *
     * @param schedule the schedule.
     * @param now      the moment of the question.
     * @return the moment, or {@link ScheduleOccurrence#NONE} when the
     *         schedule has no next firing.
     */
    public long nextFireAt(@NonNull ScheduledRecording schedule, long now) {
        final long next = ScheduleOccurrence.nextFireAt(schedule.getKind(),
                schedule.startMinuteOfDay, schedule.daysOfWeek, schedule.oneTimeAt,
                now, TimeZone.getDefault());
        if (next == ScheduleOccurrence.NONE) {
            return next;
        }
        return next - (long) schedule.paddingBeforeSeconds * 1000L;
    }

    /**
     * Arms the alarm of a schedule.
     *
     * @param schedule the schedule.
     * @param at       the moment at which the alarm shall fire.
     */
    public void arm(@NonNull ScheduledRecording schedule, long at) {
        if (alarmManager == null) {
            AppLog.w(TAG, "There is no alarm manager, the schedule cannot be armed.");
            return;
        }
        if (at <= 0L) {
            cancel(schedule);
            return;
        }
        final PendingIntent intent = pendingIntent(schedule.uid, at,
                at + (long) schedule.paddingBeforeSeconds * 1000L);
        try {
            if (canScheduleExactly()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent);
                AppLog.d(TAG, "The alarm of the schedule " + schedule.uid
                        + " is exact, at " + at);
            } else {
                // The app may not set exact alarms. The alarm is then inexact
                // and can be late by a few minutes, and the screen says so.
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent);
                AppLog.w(TAG, "The alarm of the schedule " + schedule.uid
                        + " is inexact, the app may not set exact alarms.");
            }
        } catch (SecurityException denied) {
            // The right was taken away while the app was running.
            AppLog.w(TAG, "The alarm of the schedule " + schedule.uid + " was denied: "
                    + denied.getMessage());
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent);
        }
    }

    /**
     * Arms the alarm of every schedule that is on, and throws the alarm of
     * every schedule that is off away.
     *
     * <p>The alarms are armed again when the phone starts and when the time
     * zone of the phone changes. A schedule that is switched off must not
     * keep its alarm then: the alarm would wake the phone in the middle of
     * the night for a recording that nobody wants.</p>
     *
     * @param schedules the schedules of the user, the ones that are on and
     *                   the ones that are off.
     * @param now       the moment of the question.
     */
    public void armAll(@NonNull List<ScheduledRecording> schedules, long now) {
        for (ScheduledRecording schedule : schedules) {
            if (!schedule.enabled || !schedule.isUsable()) {
                cancel(schedule);
                continue;
            }
            arm(schedule, nextFireAt(schedule, now));
        }
    }

    /**
     * Throws the alarm of a schedule away.
     */
    public void cancel(@NonNull ScheduledRecording schedule) {
        if (alarmManager == null) {
            return;
        }
        final PendingIntent intent = pendingIntent(schedule.uid, 0L, 0L);
        alarmManager.cancel(intent);
        intent.cancel();
    }

    /**
     * The intent of the alarm of a schedule.
     *
     * @param scheduleUid the number of the schedule.
     * @param alarmAt     the moment the alarm fires.
     * @param startAt     the moment the show begins.
     */
    @NonNull
    private PendingIntent pendingIntent(int scheduleUid, long alarmAt, long startAt) {
        final Intent intent = new Intent(context, ScheduleAlarmReceiver.class);
        intent.setAction(ACTION_SCHEDULE_FIRED);
        intent.putExtra(EXTRA_SCHEDULE_UID, scheduleUid);
        intent.putExtra(EXTRA_REQUESTED_AT, startAt);
        intent.putExtra(EXTRA_ALARM_AT, alarmAt);
        return PendingIntent.getBroadcast(context, scheduleUid, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
