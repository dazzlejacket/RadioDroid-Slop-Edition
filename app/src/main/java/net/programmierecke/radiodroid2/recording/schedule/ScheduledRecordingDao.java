package net.programmierecke.radiodroid2.recording.schedule;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

/**
 * The schedules of the recording in the database of the app.
 */
@Dao
public interface ScheduledRecordingDao {

    @Query("SELECT * FROM scheduled_recordings ORDER BY startMinuteOfDay, uid")
    List<ScheduledRecording> getAll();

    @Query("SELECT * FROM scheduled_recordings WHERE uid = :uid")
    ScheduledRecording getById(int uid);

    @Query("SELECT * FROM scheduled_recordings WHERE enabled = 1")
    List<ScheduledRecording> getEnabled();

    /**
     * Clears the flag of the schedules that say that a recording runs.
     *
     * <p>The flag is set when a recording begins and cleared when it ends.
     * When the service of a recording is killed and the process with it, the
     * flag stays as it is - and then every schedule of the user is put back
     * every five minutes and never records again. The flag is therefore
     * cleared when the app starts, when the phone was started and when the
     * time of the phone changed: at those moments no recording of a schedule
     * can run, because a recording that runs keeps the process of the app
     * alive.</p>
     */
    @Query("UPDATE scheduled_recordings SET inProgress = 0 WHERE inProgress != 0")
    int clearTheFlagsOfTheRecordingsThatDoNotRun();

    @Insert
    long insert(@NonNull ScheduledRecording recording);

    @Update
    void update(@NonNull ScheduledRecording recording);

    @Delete
    void delete(@NonNull ScheduledRecording recording);
}
