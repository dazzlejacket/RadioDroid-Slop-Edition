package net.programmierecke.radiodroid2.recording.schedule;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.recording.Recordable;
import net.programmierecke.radiodroid2.recording.capture.SilentStreamCapture;

import java.util.Map;
import java.util.concurrent.Executor;

/**
 * The service that makes a recording of a schedule.
 *
 * <p>The service owns the capture of the stream and the file of the
 * recording. It runs in the foreground, because a recording that lasts
 * hours must not be stopped by the system, and it shows a notification with
 * the name of the station and a button that stops the recording.</p>
 *
 * <p>Nothing of the service plays anything: there is no audio output and no
 * audio focus, so the recording does not interrupt the music of the user.</p>
 *
 * <p>The service is started by the alarm of the schedule. When the system
 * kills it and starts it again, the same intent comes back - the service
 * returns {@link #START_STICKY} - and the recording goes on.</p>
 */
public class ScheduledRecordingService extends Service {

    private static final String TAG = "ScheduledRecording";

    /** The channel of the notification of the recording. */
    public static final String NOTIFICATION_CHANNEL_ID = "scheduled_recordings";

    /** The number of the notification of the recording. */
    public static final int NOTIFICATION_ID = 4711;

    /** Start a recording of a schedule. */
    public static final String ACTION_START =
            "net.programmierecke.radiodroid2.action.START_SCHEDULED_RECORDING";

    /** Stop the recording that runs. */
    public static final String ACTION_STOP =
            "net.programmierecke.radiodroid2.action.STOP_SCHEDULED_RECORDING";

    /** The number of the schedule that is recorded. */
    public static final String EXTRA_SCHEDULE_UID = "scheduleUid";

    /** The name of the station that is recorded. */
    public static final String EXTRA_STATION_NAME = "stationName";

    /** The address of the stream of the station. */
    public static final String EXTRA_STREAM_URL = "streamUrl";

    /** How long the recording runs, in milliseconds. */
    public static final String EXTRA_DURATION_MILLIS = "durationMillis";

    /** The name that the user gave to the recording, if any. */
    public static final String EXTRA_TITLE = "title";

    /** The number of the schedule that is recorded, or -1 for a recording
     *  that the user starts by hand. */
    public static final int NO_SCHEDULE = -1;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private SilentStreamCapture capture;
    private int scheduleUid = -1;
    private volatile boolean stopping;
    private volatile boolean failed;
    private String stationName = "";
    private String programName = "";
    private long endsAt;

    /**
     * Starts a recording of a schedule.
     *
     * @param context         the context of the app.
     * @param scheduleUid     the number of the schedule, or
     *                        {@link #NO_SCHEDULE} for a recording that the
     *                        user starts by hand.
     * @param stationName     the name of the station.
     * @param streamUrl       the address of the stream of the station.
     * @param durationMillis  how long the recording runs.
     */
    public static void startRecording(@NonNull Context context, int scheduleUid,
                                      @NonNull String stationName, @NonNull String streamUrl,
                                      long durationMillis) {
        startRecording(context, scheduleUid, stationName, streamUrl, durationMillis, "");
    }

    /**
     * Starts a recording of a schedule, with the name that the user gave to
     * it.
     *
     * @param context         the context of the app.
     * @param scheduleUid     the number of the schedule, or
     *                        {@link #NO_SCHEDULE} for a recording that the
     *                        user starts by hand.
     * @param stationName     the name of the station.
     * @param streamUrl       the address of the stream of the station.
     * @param durationMillis  how long the recording runs.
     * @param title           the name of the recording, may be empty.
     */
    public static void startRecording(@NonNull Context context, int scheduleUid,
                                      @NonNull String stationName, @NonNull String streamUrl,
                                      long durationMillis, @NonNull String title) {
        final Intent intent = new Intent(context, ScheduledRecordingService.class);
        intent.setAction(ACTION_START);
        intent.putExtra(EXTRA_SCHEDULE_UID, scheduleUid);
        intent.putExtra(EXTRA_STATION_NAME, stationName);
        intent.putExtra(EXTRA_STREAM_URL, streamUrl);
        intent.putExtra(EXTRA_DURATION_MILLIS, durationMillis);
        intent.putExtra(EXTRA_TITLE, title);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    /** Stops the recording that runs. */
    public static void stopRecording(@NonNull Context context) {
        final Intent intent = new Intent(context, ScheduledRecordingService.class);
        intent.setAction(ACTION_STOP);
        context.startService(intent);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        createNotificationChannel();

        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopTheRecording();
            return START_NOT_STICKY;
        }

        final int uid = (intent != null) ? intent.getIntExtra(EXTRA_SCHEDULE_UID, NO_SCHEDULE) : NO_SCHEDULE;
        final String stationName = (intent != null)
                ? intent.getStringExtra(EXTRA_STATION_NAME) : null;
        final String streamUrl = (intent != null)
                ? intent.getStringExtra(EXTRA_STREAM_URL) : null;
        final long duration = (intent != null)
                ? intent.getLongExtra(EXTRA_DURATION_MILLIS, 0L) : 0L;
        final String title = (intent != null) ? intent.getStringExtra(EXTRA_TITLE) : null;

        if (stationName == null || streamUrl == null || streamUrl.isEmpty()) {
            AppLog.w(TAG, "The recording was started without a station.");
            stopSelf();
            return START_NOT_STICKY;
        }

        this.stationName = stationName;
        this.programName = (title == null) ? "" : title;
        this.endsAt = System.currentTimeMillis() + Math.max(0L, duration);

        startForeground(NOTIFICATION_ID, buildNotification());
        handler.postDelayed(this::refreshTheNotification, 15000L);
        beginRecording(uid, stationName, streamUrl, duration);
        return START_STICKY;
    }

    /**
     * Begins the recording of a station.
     */
    private void beginRecording(int uid, @NonNull String stationName,
                                @NonNull String streamUrl, long durationMillis) {
        final RadioDroidApp app = (RadioDroidApp) getApplication();
        final Executor executor = app.getScheduledRecordingRepository().getExecutor();
        executor.execute(() -> {
            final SilentStreamCapture newCapture = new SilentStreamCapture(streamUrl,
                    stationName, app.getHttpClient());
            newCapture.setAppContext(ScheduledRecordingService.this);
            newCapture.setListener(new SilentStreamCapture.Listener() {
                @Override
                public void onCaptureState(@NonNull SilentStreamCapture.State state) {
                    AppLog.d(TAG, "The capture of the recording is " + state);
                    if (state == SilentStreamCapture.State.FAILED) {
                        failed = true;
                        // The stop is posted, so that it does not run inside
                        // the call that begins the recording.
                        handler.post(() -> stopTheRecording());
                    }
                }

                @Override
                public void onCaptureMetadata(@NonNull Map<String, String> metadata,
                                              long atMillis) {
                    AppLog.d(TAG, "The station sent the metadata of the recording.");
                }

                @Override
                public void onCaptureGap(long gapMillis) {
                    AppLog.w(TAG, "The stream of the recording broke, and it is opened again.");
                }

                @Override
                public void onCaptureFailure(@NonNull String reason) {
                    AppLog.w(TAG, "The recording of the schedule " + uid
                            + " failed: " + reason);
                }
            });

            synchronized (ScheduledRecordingService.this) {
                scheduleUid = uid;
                capture = newCapture;
            }
            markTheSchedule(uid, true, ScheduleResult.NONE);

            final Recordable recordable = newCapture;
            app.getRecordingsManager().record(ScheduledRecordingService.this, recordable);

            handler.postDelayed(() -> stopTheRecording(), Math.max(1000L, durationMillis));
        });
    }

    /**
     * Stops the recording and the service.
     */
    private void stopTheRecording() {
        if (stopping) {
            return;
        }
        stopping = true;
        final SilentStreamCapture current;
        synchronized (this) {
            current = capture;
            capture = null;
        }
        final int uid = scheduleUid;
        if (current != null) {
            final RadioDroidApp app = (RadioDroidApp) getApplication();
            app.getRecordingsManager().stopRecording(current);
            current.stop();
            final ScheduleResult result;
            if (failed) {
                result = ScheduleResult.FAILED;
            } else if (current.getGapCount() > 0) {
                result = ScheduleResult.INCOMPLETE;
            } else {
                result = ScheduleResult.RECORDED;
            }
            markTheSchedule(uid, false, result);
        }
        stopForeground(true);
        stopSelf();
    }

    /**
     * Writes the flag of the schedule that says that a recording runs, and
     * what the recording was.
     */
    private void markTheSchedule(int uid, boolean running, @NonNull ScheduleResult result) {
        if (uid < 0) {
            return;
        }
        final RadioDroidApp app = (RadioDroidApp) getApplication();
        app.getScheduledRecordingRepository().getExecutor().execute(() -> {
            final ScheduledRecording schedule =
                    app.getScheduledRecordingRepository().getById(uid);
            if (schedule == null) {
                return;
            }
            schedule.inProgress = running;
            if (running) {
                schedule.lastStartedAt = System.currentTimeMillis();
                schedule.setLastResult(ScheduleResult.NONE);
            } else {
                schedule.setLastResult(result);
            }
            app.getScheduledRecordingRepository().update(schedule);
        });
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /**
     * The notification of the recording.
     *
     * <p>The notification says how much of the recording is left, so that
     * the user knows that the phone is busy and how long it will be.</p>
     */
    private Notification buildNotification() {
        final Intent stop = new Intent(this, ScheduledRecordingService.class);
        stop.setAction(ACTION_STOP);
        final PendingIntent stopIntent = PendingIntent.getService(this, 0, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        final String title = programName.isEmpty()
                ? getString(R.string.schedule_recording_notification_title) : programName;

        return new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(stationName + " · " + theRemainingTime())
                .setSmallIcon(R.drawable.ic_play_arrow_white_24dp)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, getString(R.string.schedule_recording_notification_stop),
                        stopIntent)
                .build();
    }

    /**
     * How much of the recording is left, as the user reads it.
     */
    @NonNull
    private String theRemainingTime() {
        final long left = endsAt - System.currentTimeMillis();
        if (left <= 0L) {
            return getString(R.string.schedule_recording_notification_ending);
        }
        final long seconds = (left + 999L) / 1000L;
        final long minutes = seconds / 60L;
        return getString(R.string.schedule_recording_notification_left,
                Long.toString(minutes), Long.toString(seconds % 60L));
    }

    /**
     * Writes the notification again, so that it shows the time that is
     * left.
     */
    private void refreshTheNotification() {
        if (stopping) {
            return;
        }
        final NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification());
        }
        handler.postDelayed(this::refreshTheNotification, 15000L);
    }

    /**
     * Creates the channel of the notification of the recording.
     */
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        final NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        final NotificationChannel channel = new NotificationChannel(NOTIFICATION_CHANNEL_ID,
                getString(R.string.schedule_recording_channel),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.schedule_recording_channel_description));
        channel.enableLights(false);
        channel.enableVibration(false);
        manager.createNotificationChannel(channel);
    }
}
