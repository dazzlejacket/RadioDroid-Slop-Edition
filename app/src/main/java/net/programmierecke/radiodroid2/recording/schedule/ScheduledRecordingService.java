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
import android.os.PowerManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.logging.AppLog;
import net.programmierecke.radiodroid2.recording.Recordable;
import net.programmierecke.radiodroid2.recording.RecordingSideCar;
import net.programmierecke.radiodroid2.recording.RecordingStorage;
import net.programmierecke.radiodroid2.recording.RecordingTimeline;
import net.programmierecke.radiodroid2.recording.RunningRecordingInfo;
import net.programmierecke.radiodroid2.recording.capture.SilentStreamCapture;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;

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

    /**
     * The name of the lock that keeps the processor of the phone awake.
     */
    private static final String WAKE_LOCK_NAME = "RadioDroid:ScheduledRecording";

    /**
     * The time after which the lock lets go of the processor by itself.
     *
     * <p>The recording ends by itself, and the lock is let go of when it
     * ends. The time is only a safety net, so that a recording that is
     * never stopped cannot hold the processor of the phone awake for ever.
     * </p>
     */
    private static final long SAFETY_NET_OF_THE_WAKE_LOCK_MILLIS = 24L * 60L * 60L * 1000L;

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
    private volatile boolean cancelledByUser;
    private volatile long endsAt;
    private volatile long recordingStartedAt;
    private String stationName = "";
    private String programName = "";

    /** The songs of the recording, and the moment at which each of them begins. */
    private final RecordingTimeline timeline = new RecordingTimeline();

    /**
     * The lock that keeps the processor of the phone awake while the
     * recording runs.
     *
     * <p>A recording that runs while the screen is off needs the processor of
     * the phone. Without the lock, the phone goes to sleep in the doze, and
     * the stream of the station is not read any more. The recording would
     * then hold a gap of minutes, and the songs of the recording would not
     * be at the place where they are heard.</p>
     */
    private PowerManager.WakeLock wakeLock;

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
            try {
                context.startForegroundService(intent);
            } catch (Exception failure) {
                // Android 12 and later do not let the app start a service in
                // the background, and the alarm of the schedule is not always
                // one of the cases that are allowed. The recording would be
                // lost without a word, so the schedule is told that it
                // failed and the user sees it.
                AppLog.e(TAG, "The recording of the schedule " + scheduleUid
                        + " could not be started: " + failure.getMessage());
                markTheScheduleAsFailed(context, scheduleUid, stationName, title);
            }
        } else {
            context.startService(intent);
        }
    }

    /**
     * Tells the schedule that its recording could not be started at all.
     *
     * <p>The work runs on the thread of the database, so that the screen of
     * the schedules does not wait for it.</p>
     */
    private static void markTheScheduleAsFailed(@NonNull Context context, int scheduleUid,
                                                @NonNull String stationName, @NonNull String title) {
        if (scheduleUid < 0) {
            return;
        }
        final RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        app.getScheduledRecordingRepository().getExecutor().execute(() -> {
            final ScheduledRecording schedule =
                    app.getScheduledRecordingRepository().getById(scheduleUid);
            if (schedule == null) {
                return;
            }
            schedule.inProgress = false;
            schedule.setLastResult(ScheduleResult.FAILED);
            schedule.lastStartedAt = System.currentTimeMillis();
            app.getScheduledRecordingRepository().update(schedule);
            app.getScheduledRecordingRepository().addRun(aRun(schedule, ScheduleResult.FAILED,
                    System.currentTimeMillis(), ""));
        });
    }

    /**
     * A row of the history of the schedules.
     */
    @NonNull
    private static ScheduledRecordingRun aRun(@NonNull ScheduledRecording schedule,
                                              @NonNull ScheduleResult result,
                                              long endedAt, @NonNull String recordingName) {
        final ScheduledRecordingRun run = new ScheduledRecordingRun();
        run.scheduleUid = schedule.uid;
        run.stationName = schedule.stationName;
        run.title = schedule.title;
        run.setKind(schedule.getKind());
        run.setResult(result);
        run.startedAt = schedule.lastStartedAt;
        run.endedAt = endedAt;
        run.recordingName = recordingName;
        return run;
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
            cancelledByUser = true;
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

        // The notification is shown at once. After startForegroundService the
        // system gives the app only a few seconds to call startForeground, and
        // the recording has to be prepared on another thread.
        startForeground(NOTIFICATION_ID, buildNotification());
        handler.postDelayed(this::refreshTheNotification, 15000L);
        takeTheWakeLock();
        beginRecording(uid, stationName, streamUrl, duration);

        // The intent is given back when the system starts the service again.
        // The service then takes the recording up where it stopped, instead
        // of beginning it a second time.
        return START_REDELIVER_INTENT;
    }

    /**
     * Begins the recording of a station.
     *
     * <p>When the system killed the service and starts it again, the
     * recording is taken up where it stopped: the flag of the schedule says
     * that a recording runs, and the moment at which it began says how much
     * of it is left. Without that, the recording would run for the whole
     * time a second time.</p>
     */
    private void beginRecording(int uid, @NonNull String stationName,
                                @NonNull String streamUrl, long durationMillis) {
        final RadioDroidApp app = (RadioDroidApp) getApplication();
        final Executor executor = app.getScheduledRecordingRepository().getExecutor();
        executor.execute(() -> {
            final ScheduledRecordingRepository repository = app.getScheduledRecordingRepository();
            final ScheduledRecording schedule = (uid >= 0) ? repository.getById(uid) : null;

            final boolean resuming = (schedule != null) && schedule.inProgress;
            final long now = System.currentTimeMillis();
            final long anchor = resuming ? schedule.lastStartedAt : now;
            final long remaining = RecordingRunTiming.remainingMillis(anchor, durationMillis, now);

            if (remaining <= 0L) {
                // The recording was over while the service was away.
                AppLog.w(TAG, "The recording of the schedule " + uid
                        + " was over before the service came back.");
                handler.post(() -> stopTheRecording());
                return;
            }

            this.endsAt = RecordingRunTiming.endsAtMillis(anchor, durationMillis);
            this.recordingStartedAt = anchor;
            markTheRecordingBegins(uid, anchor, resuming);

            synchronized (ScheduledRecordingService.this) {
                if (stopping) {
                    // The recording was stopped while it was being prepared.
                    return;
                }
            }

            final SilentStreamCapture newCapture = new SilentStreamCapture(streamUrl,
                    stationName, app.getHttpClient());
            newCapture.setAppContext(ScheduledRecordingService.this);
            newCapture.setProgramName(programName);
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
                                              long atMillis, long bytesBefore) {
                    // The station says the name of the song again and again.
                    // Only the change of the name is a new song, and the
                    // timeline keeps one row per song.
                    final StreamLiveInfo info = new StreamLiveInfo(metadata,
                            Utils.getMetadataSeparators(ScheduledRecordingService.this));
                    final long offset = atMillis - recordingStartedAt;
                    if (timeline.add(offset, bytesBefore, info.getArtist(), info.getTrack())) {
                        AppLog.d(TAG, "The recording has a new song: " + info.getTrack());
                    }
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
                if (stopping) {
                    // The recording was stopped while it was being prepared.
                    // The capture that was made in the meantime is thrown
                    // away, so that it does not go on in the background.
                    newCapture.stop();
                    return;
                }
                scheduleUid = uid;
                capture = newCapture;
            }

            final Recordable recordable = newCapture;
            app.getRecordingsManager().record(ScheduledRecordingService.this, recordable);

            handler.postDelayed(() -> stopTheRecording(), remaining);
        });
    }

    /**
     * Keeps the processor of the phone awake while the recording runs.
     */
    private void takeTheWakeLock() {
        if (wakeLock != null) {
            return;
        }
        try {
            final PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (powerManager == null) {
                return;
            }
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_NAME);
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(SAFETY_NET_OF_THE_WAKE_LOCK_MILLIS);
            AppLog.d(TAG, "The processor of the phone stays awake while the recording runs.");
        } catch (Exception failure) {
            // A phone that does not give the lock is a phone that goes to
            // sleep. The recording goes on with a gap, and the gap is told
            // in the result of the schedule.
            AppLog.w(TAG, "The processor of the phone could not be kept awake: "
                    + failure.getMessage());
            wakeLock = null;
        }
    }

    /**
     * Lets the processor of the phone sleep again.
     */
    private void releaseTheWakeLock() {
        if (wakeLock == null) {
            return;
        }
        try {
            if (wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Exception failure) {
            AppLog.w(TAG, "The lock of the processor could not be let go of: "
                    + failure.getMessage());
        }
        wakeLock = null;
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
            // The state of the recording is asked for before the recording is
            // stopped, because the manager forgets it at that moment. The
            // times of the songs are read out of the frames of the file, and
            // the frames are only known while the recording runs.
            final RunningRecordingInfo info = theInfoOfTheRecording(app, current);
            final String recordingName = (info != null && info.getFileName() != null)
                    ? info.getFileName() : "";
            final RecordingTimeline aligned = (info != null)
                    ? timeline.withTheTimesOfTheAudio(info.getTiming(),
                    info.getBytesBeforeTheAudio())
                    : timeline;
            app.getRecordingsManager().stopRecording(current);
            current.stop();
            writeTheTimelineOfTheRecording(recordingName, aligned);
            final ScheduleResult result;
            if (cancelledByUser) {
                result = ScheduleResult.CANCELLED;
            } else if (failed) {
                result = ScheduleResult.FAILED;
            } else if (current.getGapCount() > 0) {
                result = ScheduleResult.INCOMPLETE;
            } else {
                result = ScheduleResult.RECORDED;
            }
            markTheRecordingEnded(uid, result, recordingName);
        }
        releaseTheWakeLock();
        stopForeground(true);
        stopSelf();
    }

    /**
     * The name of the file that the recording is written into.
     *
     * @return the name of the file, or an empty string when the recording
     *         did not make a file.
     */
    /**
     * The state of the recording that runs.
     *
     * @return the state, or null when the recording has no file yet.
     */
    @Nullable
    private static RunningRecordingInfo theInfoOfTheRecording(@NonNull RadioDroidApp app,
                                                               @NonNull SilentStreamCapture recordable) {
        try {
            return app.getRecordingsManager().getRecordingInfo(recordable);
        } catch (Exception failure) {
            AppLog.w(TAG, "The state of the recording is not known: "
                    + failure.getMessage());
            return null;
        }
    }

    /**
     * Writes the flag of the schedule that says that a recording runs.
     */
    private void markTheRecordingBegins(int uid, long startedAt, boolean resuming) {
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
            schedule.inProgress = true;
            if (!resuming) {
                // A recording that is taken up again keeps the moment at
                // which it began the first time.
                schedule.lastStartedAt = startedAt;
            }
            schedule.setLastResult(ScheduleResult.NONE);
            app.getScheduledRecordingRepository().update(schedule);
        });
    }

    /**
     * Writes the list of the songs of the recording next to the recording.
     *
     * <p>The list is written as a cue sheet, the way that a player that
     * knows the songs of a file is told about them. The file of the
     * recording stays as it is, and the songs are in a file of their own
     * next to it.</p>
     *
     * <p>A recording without a song has no cue sheet: there is nothing to
     * write. A station that sends no metadata is not a fault of the
     * recording.</p>
     *
     * @param recordingName the name of the file of the recording.
     */
    private void writeTheTimelineOfTheRecording(@NonNull String recordingName,
                                                   @NonNull RecordingTimeline theTimeline) {
        if (theTimeline.isEmpty() || recordingName.isEmpty()) {
            return;
        }
        final String name = RecordingSideCar.fileNameFor(recordingName);
        final boolean written = RecordingStorage.writeASideCarFile(this, name,
                RecordingSideCar.MIME_TYPE, theTimeline.toCueSheet(recordingName));
        if (written) {
            AppLog.d(TAG, "The list of the songs of the recording is written into " + name);
        }
    }

    /**
     * Writes what came of the recording into the schedule and into the
     * history of the schedules.
     */
    private void markTheRecordingEnded(int uid, @NonNull ScheduleResult result,
                                       @NonNull String recordingName) {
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
            schedule.inProgress = false;
            schedule.setLastResult(result);
            schedule.lastRecordingName = recordingName;
            app.getScheduledRecordingRepository().update(schedule);
            app.getScheduledRecordingRepository().addRun(aRun(schedule, result,
                    System.currentTimeMillis(), recordingName));
        });
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        releaseTheWakeLock();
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
