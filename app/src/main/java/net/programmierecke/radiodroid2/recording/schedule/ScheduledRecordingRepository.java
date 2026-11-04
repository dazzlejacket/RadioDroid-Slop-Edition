package net.programmierecke.radiodroid2.recording.schedule;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.database.RadioDroidDatabase;

import java.util.List;
import java.util.concurrent.Executor;

/**
 * The schedules of the recording in the database of the app.
 *
 * <p>The repository is the only place that knows how the schedules are
 * stored. The queries of Room run on the thread of the caller, so the
 * callers that are not on a thread of their own - the screen and the
 * receiver of the alarm - use {@link #getExecutor()}.</p>
 */
public class ScheduledRecordingRepository {

    private final RadioDroidDatabase database;
    private final Executor executor;

    public ScheduledRecordingRepository(@NonNull Context context) {
        this(RadioDroidDatabase.getDatabase(context.getApplicationContext()));
    }

    public ScheduledRecordingRepository(@NonNull RadioDroidDatabase database) {
        this.database = database;
        this.executor = database.getQueryExecutor();
    }

    /** Every schedule of the user, in the order of the day. */
    @NonNull
    public List<ScheduledRecording> getAll() {
        return database.scheduledRecordingDao().getAll();
    }

    /** The schedules that are armed. */
    @NonNull
    public List<ScheduledRecording> getEnabled() {
        return database.scheduledRecordingDao().getEnabled();
    }

    /** One schedule, or {@code null} when it is not there any more. */
    @Nullable
    public ScheduledRecording getById(int uid) {
        return database.scheduledRecordingDao().getById(uid);
    }

    /** Adds a schedule and gives back its number. */
    public long insert(@NonNull ScheduledRecording recording) {
        return database.scheduledRecordingDao().insert(recording);
    }

    /** Writes a schedule back. */
    public void update(@NonNull ScheduledRecording recording) {
        database.scheduledRecordingDao().update(recording);
    }

    /** Throws a schedule away. */
    public void delete(@NonNull ScheduledRecording recording) {
        database.scheduledRecordingDao().delete(recording);
    }

    /**
     * Clears the flag of the schedules that say that a recording runs.
     *
     * <p>See {@link ScheduledRecordingDao#clearTheFlagsOfTheRecordingsThatDoNotRun()}.
     * The call is made when the app starts, when the phone was started and
     * when the time of the phone changed.</p>
     *
     * @return the number of the flags that were cleared.
     */
    public int clearTheFlagsOfTheRecordingsThatDoNotRun() {
        return database.scheduledRecordingDao().clearTheFlagsOfTheRecordingsThatDoNotRun();
    }

    /** Every firing of every schedule, the newest first. */
    @NonNull
    public List<ScheduledRecordingRun> getRuns() {
        return database.scheduledRecordingRunDao().getAll();
    }

    /** The firings of one schedule, the newest first. */
    @NonNull
    public List<ScheduledRecordingRun> getRuns(int scheduleUid) {
        return database.scheduledRecordingRunDao().getBySchedule(scheduleUid);
    }

    /**
     * Writes a firing into the history of the schedules.
     *
     * @param run the firing.
     */
    public void addRun(@NonNull ScheduledRecordingRun run) {
        database.scheduledRecordingRunDao().insert(run);
    }

    /** The executor that the queries of the database run on. */
    @NonNull
    public Executor getExecutor() {
        return executor;
    }
}
